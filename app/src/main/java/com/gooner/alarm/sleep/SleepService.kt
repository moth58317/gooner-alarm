package com.gooner.alarm.sleep

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import android.media.MediaRecorder
import com.gooner.alarm.AlarmApp
import com.gooner.alarm.AppContainer
import com.gooner.alarm.R
import com.gooner.alarm.data.SleepSession
import com.gooner.alarm.data.SleepStore
import com.gooner.alarm.ring.RingNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt

/**
 * Foreground service that keeps the microphone alive while the screen is off.
 * Samples mic loudness in ~100 ms chunks, counts noise events (sustained RMS
 * above the threshold) and derives a 0..100 quietness score. The session row
 * is inserted on start and updated with the final score on stop.
 */
class SleepService : Service() {
    companion object {
        private const val TAG = "SleepService"
        const val ACTION_START = "com.gooner.alarm.sleep.action.START"
        const val ACTION_STOP = "com.gooner.alarm.sleep.action.STOP"
        private const val NOTIFICATION_ID = 4201

        /** RMS above this counts as noise; ~0.06 is roughly a quiet room floor. */
        private const val NOISE_THRESHOLD = 0.06f
        private const val SAMPLE_RATE = 16000
        private const val CHUNK_SAMPLES = 1600 // 100 ms

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, SleepService::class.java).setAction(ACTION_START)
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, SleepService::class.java).setAction(ACTION_STOP)
            )
        }
    }

    private lateinit var container: AppContainer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var ambiencePlayer: AmbiencePlayer
    private var trackingJob: Job? = null
    private var sessionId: Long = -1
    private var wakeLock: PowerManager.WakeLock? = null

    /** Average mic RMS per ~30-minute bucket, finalised into the session's stages. */
    private val bucketAverages = mutableListOf<Double>()
    /** In-progress bucket; flushed on quit so short sessions still get stage data. */
    private var bucketSum = 0.0
    private var bucketCount = 0

    override fun onCreate() {
        super.onCreate()
        container = (application as AlarmApp).container
        // Service context is only attached by the time onCreate runs.
        ambiencePlayer = AmbiencePlayer(this)
        SleepState.ambiencePlayer = ambiencePlayer
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                    Log.w(TAG, "RECORD_AUDIO not granted; ignoring start")
                    stopSelf()
                    return START_NOT_STICKY
                }
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
                startTracking()
            }
            ACTION_STOP -> {
                stopTracking()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            else -> stopSelf()
        }
        return START_STICKY
    }

    private fun startTracking() {
        if (trackingJob?.isActive == true) return // Already tracking; the UI applies settings live.
        trackingJob = scope.launch {
            // Resume the session if one was left active by a killed service
            // (reboot, app update) instead of starting a duplicate night.
            val existing = runCatching { container.database.sleepSessionDao().getActive() }.getOrNull()
            val startedAt = existing?.startedAt ?: System.currentTimeMillis()
            val ambienceName = existing?.ambience
                ?: SleepStore.activeCustomFile()?.let { "custom" }
                ?: SleepStore.ambience.value.name
            sessionId = existing?.id ?: -1
            SleepState.setTracking(true, startedAt)
            ambiencePlayer.play(
                SleepStore.ambience.value,
                SleepStore.activeCustomFile(),
                SleepStore.ambienceVolume.value
            )
            acquireWakeLock()
            if (existing == null) {
                sessionId = runCatching {
                    container.database.sleepSessionDao().insert(
                        SleepSession(startedAt = startedAt, ambience = ambienceName)
                    )
                }.getOrDefault(-1)
            }
            runMicLoop()
        }
    }

    private fun stopTracking() {
        trackingJob?.cancel()
        trackingJob = null
        ambiencePlayer.stop()
        releaseWakeLock()
        // Flush the in-progress bucket so sessions shorter than one bucket
        // still contribute stage data.
        if (bucketCount > 0) bucketAverages += bucketSum / bucketCount
        bucketSum = 0.0
        bucketCount = 0
        val id = sessionId
        sessionId = -1
        // Capture stats before resetting the observable state.
        val quality = SleepState.quality.value
        val events = SleepState.noiseEvents.value
        val stages = bucketAverages.joinToString(",").takeIf { it.isNotEmpty() }
        bucketAverages.clear()
        SleepState.setTracking(false, null)
        if (id >= 0) {
            // Use the app scope so the save survives this service's cancellation.
            container.appScope.launch {
                runCatching {
                    val session = container.database.sleepSessionDao().getById(id)
                    if (session != null) {
                        container.database.sleepSessionDao().update(
                            session.copy(
                                endedAt = System.currentTimeMillis(),
                                quality = quality,
                                noiseEvents = events,
                                stages = stages
                            )
                        )
                    }
                }.onFailure { Log.e(TAG, "Could not save sleep session", it) }
            }
        } else {
            // Safety net: a killed service can leave a row active without a
            // matching session id; close it so the night stops lingering.
            container.appScope.launch {
                runCatching {
                    val active = container.database.sleepSessionDao().getActive()
                    if (active != null) {
                        container.database.sleepSessionDao().update(
                            active.copy(endedAt = System.currentTimeMillis())
                        )
                    }
                }.onFailure { Log.e(TAG, "Could not close stale sleep session", it) }
            }
        }
    }

    /**
     * Reads mic chunks until cancelled. Smoothed RMS feeds the wave animation;
     * sustained loudness accumulates the noise score (more/louder noise = lower
     * quality) and each noise burst lasting at least half a second counts as
     * one event. Stats are published about once per second.
     */
    private suspend fun runMicLoop() {
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) {
            Log.e(TAG, "Mic buffer size unavailable; tracking stopped")
            stopTracking()
            return
        }
        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer * 2, CHUNK_SAMPLES * 2)
            )
        }.getOrNull()
        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "Mic unavailable; tracking stopped")
            runCatching { record?.release() }
            stopTracking()
            return
        }

        val chunk = ShortArray(CHUNK_SAMPLES)
        val bucketMs = 30 * 60 * 1000L
        var bucketStart = System.currentTimeMillis()
        var noiseScore = 0.0
        var noiseEvents = 0
        var inNoise = false
        var noiseChunks = 0
        var smoothed = 0f
        var chunksSincePublish = 0
        try {
            record.startRecording()
            val job = coroutineContext[Job]
            while (job != null && job.isActive) {
                val read = record.read(chunk, 0, chunk.size)
                if (read <= 0) continue

                var sumSquares = 0.0
                for (i in 0 until read) {
                    val sample = chunk[i] / 32768f
                    sumSquares += (sample.toDouble() * sample.toDouble())
                }
                val rms = sqrt(sumSquares / read).toFloat()
                smoothed = smoothed * 0.7f + rms * 0.3f
                SleepState.setMicLevel(smoothed)

                bucketSum += rms.toDouble()
                bucketCount++
                val now = System.currentTimeMillis()
                if (now - bucketStart >= bucketMs) {
                    bucketAverages += bucketSum / bucketCount
                    bucketStart = now
                    bucketSum = 0.0
                    bucketCount = 0
                }

                if (rms > NOISE_THRESHOLD) {
                    if (!inNoise) {
                        inNoise = true
                        noiseChunks = 0
                    }
                    noiseChunks++
                    // ~rms*12 points per second of noise at the threshold.
                    noiseScore += rms * 1.2
                    if (noiseChunks % 10 == 0 && noiseChunks > 5) noiseEvents++
                } else if (inNoise) {
                    if (noiseChunks >= 5) noiseEvents++
                    inNoise = false
                }

                chunksSincePublish++
                if (chunksSincePublish >= 10) {
                    chunksSincePublish = 0
                    SleepState.setStats((100.0 - noiseScore.coerceAtMost(100.0)).toInt(), noiseEvents)
                }
            }
        } catch (e: Exception) {
            if (trackingJob?.isActive == true) Log.e(TAG, "Mic loop failed", e)
        } finally {
            runCatching { record.stop() }
            runCatching { record.release() }
        }
    }

    private fun acquireWakeLock() {
        val manager = getSystemService<PowerManager>() ?: return
        wakeLock = manager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK, "gooner-alarm:SleepTracking"
        ).apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.release() }
        wakeLock = null
    }

    private fun buildNotification(): Notification {
        return Notification.Builder(this, RingNotifications.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle(getString(R.string.sleep_notification_title))
            .setContentText(getString(R.string.sleep_notification_text))
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        SleepState.ambiencePlayer = null
        stopTracking()
        scope.cancel()
    }
}
