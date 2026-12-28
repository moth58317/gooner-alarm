package com.gooner.alarm.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService

data class PermissionStatus(
    val notifications: Boolean,
    val exactAlarm: Boolean,
    val fullScreen: Boolean,
    val battery: Boolean,
    val camera: Boolean,
    val mic: Boolean,
    val location: Boolean
) {
    val criticalOk: Boolean get() = notifications && exactAlarm && fullScreen
    val allOk: Boolean get() = criticalOk && battery && camera
}

object PermissionUtils {
    fun read(context: Context): PermissionStatus = PermissionStatus(
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        exactAlarm = canScheduleExactAlarms(context),
        fullScreen = canUseFullScreenIntent(context),
        battery = isIgnoringBatteryOptimizations(context),
        camera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        location = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    )

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService<AlarmManager>() ?: return false
        return manager.canScheduleExactAlarms()
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService<NotificationManager>() ?: return false
        return manager.canUseFullScreenIntent()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val manager = context.getSystemService<PowerManager>() ?: return false
        return manager.isIgnoringBatteryOptimizations(context.packageName)
    }
}
