package com.gooner.alarm.ring

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.qr.QrDismiss
import com.gooner.alarm.qr.QrScannerActivity
import com.gooner.alarm.ui.theme.AlarmTheme
import com.gooner.alarm.ui.theme.ThemeStore
import com.gooner.alarm.ui.theme.WallpaperStore
import kotlinx.coroutines.delay

/**
 * Full-screen ringing UI shown over the lock screen. It observes [RingController] so a
 * queued alarm seamlessly replaces the one that was just dismissed or snoozed.
 */
class RingActivity : ComponentActivity(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var lastShakeAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        ThemeStore.load(applicationContext)
        WallpaperStore.load(applicationContext)

        setContent {
            AlarmTheme(forceDark = true) {
                val context = LocalContext.current
                val active by RingController.active.collectAsStateWithLifecycle()
                val queuedCount by RingController.queuedCount.collectAsStateWithLifecycle()
                var hadActive by remember { mutableStateOf(false) }

                // A null state before the service has published anything is normal right
                // after launch, so wait briefly. Once an alarm has been shown and then
                // disappears from the controller, the service is done ringing.
                LaunchedEffect(active) {
                    if (active != null) {
                        hadActive = true
                    } else {
                        delay(if (hadActive) 900L else 2_500L)
                        if (RingController.active.value == null) finish()
                    }
                }

                val scannerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    val payload = result.data?.getStringExtra(QrScannerActivity.EXTRA_QR_PAYLOAD)
                    val ring = RingController.active.value
                    if (result.resultCode == RESULT_OK && payload != null && ring != null &&
                        QrDismiss.accepts(ring.qrMode, ring.qrToken, payload)
                    ) {
                        ContextCompat.startForegroundService(
                            context,
                            RingService.dismissIntent(context, payload)
                        )
                    }
                }

                // Shake-to-dismiss: only for alarms whose QR mode is off and the
                // shake option is on. The listener lives while that condition holds.
                val shakeEligible = active?.shakeDismiss == true && active?.qrMode == QrMode.OFF
                LaunchedEffect(shakeEligible) {
                    val sensors = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                    sensorManager = sensors
                    accelerometer = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                    if (shakeEligible && accelerometer != null) {
                        sensors?.registerListener(this@RingActivity, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
                    } else {
                        sensors?.unregisterListener(this@RingActivity)
                    }
                }

                // Gentle wake-up brightness ramp: the screen fades in from dim to
                // full over the ramp duration, mirroring the volume ramp. Restored
                // to system-auto when this screen goes away.
                val rampKey = active?.alarmId to active?.gentleWake
                LaunchedEffect(rampKey) {
                    val ring = active
                    if (ring != null && ring.gentleWake) {
                        val seconds = ring.gentleRampSeconds.coerceIn(5, 1800)
                        val steps = 60
                        val stepMs = (seconds * 1000L) / steps
                        for (i in 1..steps) {
                            val brightness = 0.2f + 0.8f * (i.toFloat() / steps)
                            runCatching {
                                val attrs = window.attributes
                                attrs.screenBrightness = brightness
                                window.attributes = attrs
                            }
                            delay(stepMs)
                        }
                    }
                }
                DisposableEffect(Unit) {
                    onDispose {
                        sensorManager?.unregisterListener(this@RingActivity)
                        runCatching {
                            val attrs = window.attributes
                            attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            window.attributes = attrs
                        }
                    }
                }

                val ring = active
                if (ring != null) {
                    RingScreen(
                        ring = ring,
                        queuedCount = queuedCount,
                        onDismiss = {
                            ContextCompat.startForegroundService(
                                context,
                                RingService.dismissIntent(context, null)
                            )
                        },
                        onSnooze = {
                            ContextCompat.startForegroundService(
                                context,
                                RingService.snoozeIntent(context)
                            )
                        },
                        onScanQr = {
                            scannerLauncher.launch(Intent(context, QrScannerActivity::class.java))
                        }
                    )
                }
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val ring = RingController.active.value ?: return
        if (!ring.shakeDismiss || ring.qrMode != QrMode.OFF) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = kotlin.math.sqrt(x * x + y * y + z * z)
        val now = SystemClock.elapsedRealtime()
        // 18 m/s² is well above anything the alarm vibrator produces, so only a
        // deliberate shake counts. The cooldown prevents double-dismiss.
        if (magnitude > SHAKE_THRESHOLD_MS2 && now - lastShakeAt > SHAKE_COOLDOWN_MS) {
            lastShakeAt = now
            Log.i(TAG, "Shake detected — dismissing alarm ${ring.alarmId}")
            ContextCompat.startForegroundService(this, RingService.dismissIntent(this, null))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    companion object {
        private const val TAG = "RingActivity"
        private const val SHAKE_THRESHOLD_MS2 = 18f
        private const val SHAKE_COOLDOWN_MS = 1_500L

        fun intentFor(context: Context): Intent = RingService.openRingIntent(context)
    }
}
