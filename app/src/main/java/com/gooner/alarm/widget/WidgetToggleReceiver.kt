package com.gooner.alarm.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.gooner.alarm.AlarmApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Unexported receiver for the widget's power button: flips the given alarm's
 * on/off state, reschedules, and refreshes the widget. External apps cannot
 * reach it, so alarm state can only change from within the app.
 */
class WidgetToggleReceiver : BroadcastReceiver() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return
        val pending = goAsync()
        scope.launch {
            try {
                val container = (context.applicationContext as AlarmApp).container
                val alarm = container.database.alarmDao().getById(alarmId)
                if (alarm != null) {
                    container.repository.setEnabled(alarmId, !alarm.enabled)
                    // Reschedule; the scheduler's refresh broadcast covers all widgets too.
                    container.scheduler.scheduleNext()
                    WidgetUpdater.updateAll(context)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Widget toggle failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "WidgetToggle"
        const val EXTRA_ALARM_ID = "widget_alarm_id"
    }
}