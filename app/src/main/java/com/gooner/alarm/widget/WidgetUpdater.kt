package com.gooner.alarm.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.gooner.alarm.AlarmApp
import com.gooner.alarm.MainActivity
import com.gooner.alarm.R
import com.gooner.alarm.data.Alarm
import com.gooner.alarm.schedule.ScheduleCalculator
import com.gooner.alarm.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shared widget rendering: computes the next alarm and paints every placed widget.
 * Used by the provider (on add / refresh broadcasts) and the toggle receiver.
 */
object WidgetUpdater {

    private data class WidgetInfo(val alarmId: Long, val ringAt: Long, val label: String)

    /** Earliest upcoming regular ring or snooze across every alarm. */
    private fun computeNext(alarms: List<Alarm>, now: Long): WidgetInfo? {
        var best: WidgetInfo? = null
        for (alarm in alarms) {
            if (alarm.enabled) {
                val ringAt = ScheduleCalculator.nextOccurrenceAfter(alarm, now)
                if (ringAt != null && (best == null || ringAt < best!!.ringAt)) {
                    best = WidgetInfo(alarm.id, ringAt, alarm.label)
                }
            }
            val snooze = alarm.snoozeUntil
            if (snooze != null) {
                val candidate = if (snooze > now) snooze else now + 500L
                if (best == null || candidate < best!!.ringAt) {
                    best = WidgetInfo(alarm.id, candidate, alarm.label)
                }
            }
        }
        return best
    }

    /** Refreshes every placed widget from the current database state. Never throws. */
    suspend fun updateAll(context: Context) {
        val container = (context.applicationContext as AlarmApp).container
        val info = computeNext(container.database.alarmDao().getAll(), System.currentTimeMillis())
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, NextAlarmWidgetProvider::class.java))
        for (id in ids) {
            manager.updateAppWidget(id, buildViews(context, info))
        }
    }

    private fun buildViews(context: Context, info: WidgetInfo?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_next_alarm)
        val is24Hour = TimeFormat.is24Hour(context)
        if (info == null) {
            views.setTextViewText(R.id.widget_time, "—")
            views.setTextViewText(R.id.widget_sub, "No alarm set")
            views.setViewVisibility(R.id.widget_toggle, View.GONE)
        } else {
            views.setTextViewText(R.id.widget_time, TimeFormat.formatClock(info.ringAt, is24Hour))
            val day = TimeFormat.formatRelativeDayWord(info.ringAt, System.currentTimeMillis())
            val label = info.label.ifBlank { "Alarm" }
            views.setTextViewText(R.id.widget_sub, "$day · $label")
            // The toggle targets a non-exported receiver, so only this app can flip alarms.
            val toggleIntent = Intent(context, WidgetToggleReceiver::class.java)
                .putExtra(WidgetToggleReceiver.EXTRA_ALARM_ID, info.alarmId)
            val togglePi = PendingIntent.getBroadcast(
                context,
                info.alarmId.toInt(),
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_toggle, togglePi)
        }
        val openPi = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPi)
        return views
    }
}