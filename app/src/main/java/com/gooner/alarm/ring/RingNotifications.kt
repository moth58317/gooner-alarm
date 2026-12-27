package com.gooner.alarm.ring

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService
import com.gooner.alarm.R

object RingNotifications {
    const val CHANNEL_RINGING = "ringing_alarm"
    const val CHANNEL_SERVICE = "alarm_service"

    fun createChannels(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        val ringing = NotificationChannel(
            CHANNEL_RINGING,
            context.getString(R.string.notification_channel_ringing),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_ringing_description)
            // Sound and vibration come from AlarmPlayer so the in-app volume applies.
            // Keeping the channel silent also means the alert itself is never suppressed.
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        val service = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.notification_channel_service),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_service_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannels(listOf(ringing, service))
    }
}
