package com.gooner.alarm.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.gooner.alarm.ring.RingService

/** Receives the single system alarm and hands off to the ringing foreground service. */
class AlarmWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduledFor = intent.getLongExtra(
            AlarmScheduler.EXTRA_SCHEDULED_FOR,
            System.currentTimeMillis()
        )
        ContextCompat.startForegroundService(
            context,
            RingService.wakeIntent(context, scheduledFor)
        )
    }
}
