package com.gooner.alarm.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.gooner.alarm.AlarmApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Re-registers the next wake after reboot, app update, or a clock/timezone change. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as? AlarmApp
        val scope = app?.container?.appScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                (context.applicationContext as AlarmApp).container.scheduler.scheduleNext()
            } catch (e: Exception) {
                Log.e("RescheduleReceiver", "Could not reschedule alarms", e)
            } finally {
                pending.finish()
            }
        }
    }
}
