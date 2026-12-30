package com.gooner.alarm.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.gooner.alarm.MainActivity
import com.gooner.alarm.data.AlarmDao
import com.gooner.alarm.widget.NextAlarmWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Registers exactly one system alarm: the earliest upcoming regular ring or snooze
 * across every alarm. After each wake the ringing service calls this again, so even
 * thousands of stored alarms only ever need one AlarmManager entry.
 */
class AlarmScheduler(
    context: Context,
    private val dao: AlarmDao
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("alarm_scheduler", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _nextTriggerAt = MutableStateFlow<Long?>(null)
    val nextTriggerAt: StateFlow<Long?> = _nextTriggerAt.asStateFlow()

    suspend fun scheduleNext(now: Long = System.currentTimeMillis()): Long? = mutex.withLock {
        val pending = dao.getPending()
        var earliest: Long? = null

        for (alarm in pending) {
            if (alarm.enabled) {
                val regular = ScheduleCalculator.nextOccurrenceAfter(alarm, now)
                if (regular != null && (earliest == null || regular < earliest)) earliest = regular
            }
            val snooze = alarm.snoozeUntil
            if (snooze != null) {
                // If a snooze became due while the service wasn't watching, ring it right away.
                val candidate = if (snooze > now) snooze else now + 500L
                if (earliest == null || candidate < earliest) earliest = candidate
            }
        }

        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        if (earliest == null) {
            PendingIntent.getBroadcast(
                appContext,
                WAKE_REQUEST_CODE,
                wakeIntent(appContext, 0L),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.let { old ->
                alarmManager.cancel(old)
                old.cancel()
            }
            prefs.edit().remove(KEY_NEXT_WAKE).apply()
            _nextTriggerAt.value = null
            refreshWidgets()
            return@withLock null
        }

        val triggerAt = earliest
        val operation = PendingIntent.getBroadcast(
            appContext,
            WAKE_REQUEST_CODE,
            wakeIntent(appContext, triggerAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            appContext,
            SHOW_REQUEST_CODE,
            Intent(appContext, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), operation)
        } catch (e: SecurityException) {
            // Exact-alarm access can be revoked by the user; still schedule something.
            Log.w(TAG, "Exact alarm access unavailable, falling back to inexact scheduling", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }

        prefs.edit().putLong(KEY_NEXT_WAKE, triggerAt).apply()
        _nextTriggerAt.value = triggerAt
        refreshWidgets()
        triggerAt
    }

    fun lastPersistedWake(): Long? = prefs.getLong(KEY_NEXT_WAKE, -1L).takeIf { it > 0L }

    /** Tells the home-screen widget to repaint after any alarm change. */
    private fun refreshWidgets() {
        val pi = PendingIntent.getBroadcast(
            appContext,
            WIDGET_REFRESH_REQUEST_CODE,
            Intent(appContext, NextAlarmWidgetProvider::class.java)
                .setAction(NextAlarmWidgetProvider.ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { pi.send() }
            .onFailure { Log.w(TAG, "Widget refresh broadcast failed", it) }
    }

    companion object {
        private const val TAG = "AlarmScheduler"
        const val WAKE_REQUEST_CODE = 4101
        const val SHOW_REQUEST_CODE = 4102
        const val WIDGET_REFRESH_REQUEST_CODE = 4103
        const val KEY_NEXT_WAKE = "next_wake_at"
        const val EXTRA_SCHEDULED_FOR = "scheduled_for"

        fun wakeIntent(context: Context, scheduledFor: Long): Intent =
            Intent(context, AlarmWakeReceiver::class.java)
                .setAction(ACTION_WAKE)
                .putExtra(EXTRA_SCHEDULED_FOR, scheduledFor)

        const val ACTION_WAKE = "com.gooner.alarm.action.WAKE"
    }
}
