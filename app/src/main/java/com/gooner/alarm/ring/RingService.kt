package com.gooner.alarm.ring

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import com.gooner.alarm.AlarmApp
import com.gooner.alarm.AppContainer
import com.gooner.alarm.R
import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.WakeEvent
import com.gooner.alarm.qr.QrDismiss
import com.gooner.alarm.schedule.ScheduleCalculator
import com.gooner.alarm.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/**
 * Single foreground service that owns alarm playback and the ringing queue.
 *
 * One wake may make several alarms due (for example two alarms at 07:00, or a delayed
 * wake that crossed a window slot). They are consumed immediately and played one after
 * another. Only the next future wake is registered with AlarmManager at any time.
 */
class RingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val actions = Mutex()
    private lateinit var container: AppContainer
    private lateinit var player: AlarmPlayer

    private var active: ActiveRing? = null
    private val queue = ArrayDeque<ActiveRing>()
    private var inForeground = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var rampJob: Job? = null
    private var burstJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        container = (application as AlarmApp).container
        player = AlarmPlayer(this)
        RingNotifications.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            // The ringing notification is posted by startNextFromQueue as soon as the due
            // alarms are known. Posting it once (instead of a placeholder first) makes sure
            // its full-screen intent is evaluated on the real, important notification.
            ACTION_WAKE -> {
                val scheduledFor = intent.getLongExtra(EXTRA_SCHEDULED_FOR, System.currentTimeMillis())
                scope.launch { actions.withLock { handleWake(scheduledFor) } }
            }
            ACTION_SNOOZE -> {
                if (!inForeground) ensureForeground(placeholderNotification())
                scope.launch { actions.withLock { handleSnooze() } }
            }
            ACTION_DISMISS -> {
                if (!inForeground) ensureForeground(placeholderNotification())
                val payload = intent.getStringExtra(EXTRA_QR_PAYLOAD)
                scope.launch { actions.withLock { handleDismiss(payload) } }
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        runCatching { container.speech.stopSpeaking() }
        player.stop()
        releaseWakeLock()
        if (active != null) RingController.clear()
        active = null
        queue.clear()
        super.onDestroy()
    }

    private suspend fun handleWake(scheduledFor: Long) {
        val now = System.currentTimeMillis()
        val to = maxOf(now, scheduledFor)
        val zone = ZoneId.systemDefault()
        val due = ArrayList<DueEvent>()

        runCatching {
            val pending = container.database.alarmDao().getPending()
            for (alarm in pending) {
                val occurrences = if (alarm.enabled) {
                    ScheduleCalculator.occurrencesBetween(alarm, scheduledFor, to, zone)
                        .filter { it > alarm.lastConsumedAt }
                } else {
                    emptyList()
                }
                if (occurrences.isNotEmpty()) {
                    due += DueEvent(occurrences.first(), alarm, occurrences.last())
                } else {
                    val snooze = alarm.snoozeUntil
                    if (snooze != null && snooze <= now) {
                        due += DueEvent(if (snooze > scheduledFor) snooze else scheduledFor, alarm, null)
                    }
                }
            }
            due.sortWith(compareBy<DueEvent> { it.at }.thenBy { it.alarm.id })

            for (event in due) {
                val id = event.alarm.id
                val snapshot: Alarm = if (event.regularLast != null) {
                    container.repository.consumeRegularOccurrence(id, event.regularLast, now) ?: continue
                } else {
                    val fresh = container.database.alarmDao().getById(id) ?: continue
                    container.repository.clearSnooze(id)
                    fresh.copy(snoozeUntil = null)
                }
                val alreadyPlaying = active?.alarmId == id || queue.any { it.alarmId == id }
                if (!alreadyPlaying) {
                    queue.addLast(snapshot.toActiveRing())
                }
            }
            container.scheduler.scheduleNext(now)
        }.onFailure { Log.e(TAG, "Failed while handling alarm wake", it) }

        if (active == null) {
            if (queue.isNotEmpty()) {
                startNextFromQueue()
            } else {
                // Nothing to ring (for example an alarm was disabled just before the wake).
                // Still satisfy the startForegroundService contract before stopping.
                if (!inForeground) ensureForeground(placeholderNotification())
                stopAllAndSelf()
            }
        } else {
            RingController.setQueuedCount(queue.size)
        }
    }

    private suspend fun handleSnooze() {
        val current = active
        if (current == null) {
            stopAllAndSelf()
            return
        }
        val now = System.currentTimeMillis()
        stopPlayback()
        active = null
        recordWakeEvent(current.alarmId, now, snoozed = true)
        runCatching {
            container.repository.setSnooze(current.alarmId, now + current.snoozeMinutes * 60_000L)
            container.scheduler.scheduleNext(now)
        }.onFailure { Log.e(TAG, "Could not schedule snooze", it) }

        if (queue.isNotEmpty()) {
            startNextFromQueue()
        } else {
            stopAllAndSelf()
        }
    }

    private suspend fun handleDismiss(payload: String?) {
        val current = active
        if (current == null) {
            stopAllAndSelf()
            return
        }
        if (current.qrMode != QrMode.OFF && !QrDismiss.accepts(current.qrMode, current.qrToken, payload.orEmpty())) {
            Log.w(TAG, "Rejected dismiss for alarm ${current.alarmId}: QR code did not match")
            return
        }
        val now = System.currentTimeMillis()
        stopPlayback()
        active = null
        recordWakeEvent(current.alarmId, now, snoozed = false)
        runCatching { container.scheduler.scheduleNext(now) }
            .onFailure { Log.e(TAG, "Could not schedule next alarm after dismiss", it) }

        if (queue.isNotEmpty()) {
            startNextFromQueue()
        } else {
            stopAllAndSelf()
        }
    }

    private suspend fun startNextFromQueue() {
        val next = queue.removeFirstOrNull()
        if (next == null) {
            stopAllAndSelf()
            return
        }
        active = next
        RingController.setActive(next)
        RingController.setQueuedCount(queue.size)
        ensureForeground(buildRingingNotification(next))
        speakReminders(next)
        player.start(next.soundPath, next.volume, next.vibrate, next.vibratePattern)
        applyRingEffects(next)
        acquireWakeLock()
        launchRingActivity()
    }

    /** Spoken time / weather / label reminders played before the sound. */
    private suspend fun speakReminders(ring: ActiveRing) {
        val lines = ArrayList<String>()
        if (ring.speakTime) {
            val time = TimeFormat.formatMinute(ring.startMinute, TimeFormat.is24Hour(this))
            lines.add("This is your alarm for $time.")
        }
        if (ring.speakWeather) {
            container.weather.currentWeatherSentence()?.let { lines.add(it) }
        }
        if (ring.speakLabel && ring.label.isNotBlank()) {
            lines.add("Wake up. ${ring.label}.")
        }
        if (lines.isEmpty()) return
        runCatching { container.speech.speakAll(lines) }
            .onFailure { Log.w(TAG, "Speech reminders failed; playing the sound anyway", it) }
    }

    /**
     * Gentle wake-up ramps the gain from a quiet floor up to the alarm volume over
     * the configured seconds. The extra-loud effect jumps to 100% thirty seconds
     * after the ring begins and stays loud for the rest of the ring.
     */
    private fun applyRingEffects(ring: ActiveRing) {
        rampJob?.cancel(); rampJob = null
        burstJob?.cancel(); burstJob = null

        if (ring.gentleWake) {
            val target = ring.volume.coerceIn(0, 100)
            val floor = 15
            val seconds = ring.gentleRampSeconds.coerceIn(5, 1800)
            val steps = 40
            val stepMs = (seconds * 1000L) / steps
            rampJob = scope.launch {
                for (i in 1..steps) {
                    val fraction = i.toFloat() / steps
                    player.setVolumePercent((floor + (target - floor) * fraction).toInt())
                    delay(stepMs)
                }
                player.setVolumePercent(target)
            }
        }

        if (ring.loudBurst) {
            burstJob = scope.launch {
                delay(30_000)
                rampJob?.cancel()
                rampJob = null
                player.setVolumePercent(100)
            }
        }
    }

    /** Logs how the user answered a ring, powering the wake-stats streak. */
    private suspend fun recordWakeEvent(alarmId: Long, at: Long, snoozed: Boolean) {
        runCatching { container.database.wakeEventDao().insert(WakeEvent(alarmId = alarmId, answeredAt = at, snoozed = snoozed)) }
            .onFailure { Log.w(TAG, "Could not record wake event", it) }
    }

    private fun stopPlayback() {
        rampJob?.cancel(); rampJob = null
        burstJob?.cancel(); burstJob = null
        runCatching { container.speech.stopSpeaking() }
        player.stop()
        releaseWakeLock()
    }

    private fun stopAllAndSelf() {
        stopPlayback()
        active = null
        queue.clear()
        RingController.clear()
        if (inForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            inForeground = false
        }
        stopSelf()
    }

    private fun ensureForeground(notification: Notification) {
        try {
            startForeground(NOTIFICATION_ID, notification)
            inForeground = true
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
        }
    }

    private fun placeholderNotification(): Notification {
        return NotificationCompat.Builder(this, RingNotifications.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle("Alarm")
            .setContentText("Checking your alarms…")
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun buildRingingNotification(ring: ActiveRing): Notification {
        val openIntent = RingActivity.intentFor(this)
        val contentIntent = PendingIntent.getActivity(
            this, REQUEST_OPEN, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeIntent = PendingIntent.getForegroundService(
            this, REQUEST_SNOOZE, snoozeIntent(this), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val qrRequired = ring.qrMode != QrMode.OFF
        val secondaryIntent = if (qrRequired) {
            contentIntent
        } else {
            PendingIntent.getForegroundService(
                this, REQUEST_DISMISS, dismissIntent(this, null),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val timeLabel = TimeFormat.formatMinute(ring.startMinute, TimeFormat.is24Hour(this))
        val text = when {
            qrRequired -> "Alarm ringing · Scan a QR code to dismiss"
            ring.label.isBlank() -> "Alarm ringing · Snooze or dismiss"
            else -> "Alarm ringing · $timeLabel"
        }
        return NotificationCompat.Builder(this, RingNotifications.CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle(ring.label.ifBlank { "Alarm" })
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setFullScreenIntent(contentIntent, true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Snooze ${ring.snoozeMinutes} min", snoozeIntent)
            .addAction(0, if (qrRequired) "Scan QR" else "Dismiss", secondaryIntent)
            .build()
    }

    private fun launchRingActivity() {
        val intent = RingActivity.intentFor(this).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        runCatching { startActivity(intent) }
            .onFailure { Log.w(TAG, "Direct ring screen launch was blocked; the full-screen notification will take over", it) }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService<PowerManager>() ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Alarm:ringing").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock -> if (lock.isHeld) runCatching { lock.release() } }
        wakeLock = null
    }

    private data class DueEvent(val at: Long, val alarm: Alarm, val regularLast: Long?)

    companion object {
        private const val TAG = "RingService"
        private const val NOTIFICATION_ID = 4200
        private const val REQUEST_OPEN = 5101
        private const val REQUEST_SNOOZE = 5102
        private const val REQUEST_DISMISS = 5103

        const val ACTION_WAKE = "com.gooner.alarm.action.RING_WAKE"
        const val ACTION_SNOOZE = "com.gooner.alarm.action.RING_SNOOZE"
        const val ACTION_DISMISS = "com.gooner.alarm.action.RING_DISMISS"
        const val EXTRA_SCHEDULED_FOR = "scheduled_for"
        const val EXTRA_QR_PAYLOAD = "qr_payload"

        fun wakeIntent(context: Context, scheduledFor: Long): Intent =
            Intent(context, RingService::class.java)
                .setAction(ACTION_WAKE)
                .putExtra(EXTRA_SCHEDULED_FOR, scheduledFor)

        fun snoozeIntent(context: Context): Intent =
            Intent(context, RingService::class.java).setAction(ACTION_SNOOZE)

        fun dismissIntent(context: Context, qrPayload: String?): Intent =
            Intent(context, RingService::class.java)
                .setAction(ACTION_DISMISS)
                .apply { if (qrPayload != null) putExtra(EXTRA_QR_PAYLOAD, qrPayload) }

        fun openRingIntent(context: Context): Intent =
            Intent(context, RingActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
    }
}
