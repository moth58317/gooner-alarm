package com.gooner.alarm.ring

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
class RingActivity : ComponentActivity() {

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
        fun intentFor(context: Context): Intent = RingService.openRingIntent(context)
    }
}
