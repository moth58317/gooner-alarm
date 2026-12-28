package com.gooner.alarm.ring

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.gooner.alarm.R
import java.io.File

/**
 * Plays the alarm through the alarm audio usage with an in-app gain, and runs the
 * vibration pattern. It never touches the device's system volume streams.
 */
class AlarmPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    fun start(soundPath: String?, volumePercent: Int, vibrate: Boolean) {
        stop()
        val gain = volumePercent.coerceIn(0, 100) / 100f
        val mp = runCatching { createPlayer(soundPath, gain) }
            .recoverCatching { customError ->
                if (!soundPath.isNullOrBlank()) {
                    Log.w(TAG, "Custom sound failed, falling back to built-in chime", customError)
                    createPlayer(null, gain)
                } else {
                    throw customError
                }
            }
            .getOrNull()
        if (mp != null) {
            runCatching { mp.start() }
                .onSuccess { player = mp }
                .onFailure {
                    Log.e(TAG, "Could not start alarm playback", it)
                    runCatching { mp.release() }
                }
        } else {
            Log.e(TAG, "No playable alarm sound available")
        }
        if (vibrate) startVibrator()
    }

    /** Changes playback gain on the live player (gentle ramp / loud burst). */
    fun setVolumePercent(volumePercent: Int) {
        val mp = player ?: return
        val gain = volumePercent.coerceIn(0, 100) / 100f
        runCatching { mp.setVolume(gain, gain) }
            .onFailure { Log.w(TAG, "Could not adjust playback volume", it) }
    }

    fun stop() {
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
        vibrator?.let { v -> runCatching { v.cancel() } }
        vibrator = null
    }

    private fun createPlayer(soundPath: String?, gain: Float): MediaPlayer {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(attributes)
            mp.setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
            if (!soundPath.isNullOrBlank() && File(soundPath).exists()) {
                mp.setDataSource(soundPath)
            } else {
                val uri = Uri.parse("android.resource://${appContext.packageName}/${R.raw.default_alarm}")
                mp.setDataSource(appContext, uri)
            }
            mp.isLooping = true
            mp.setVolume(gain, gain)
            mp.prepare()
            return mp
        } catch (e: Exception) {
            runCatching { mp.release() }
            throw e
        }
    }

    private fun startVibrator() {
        val device = getVibrator() ?: return
        if (!device.hasVibrator()) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val pattern = longArrayOf(0L, 700L, 350L, 700L, 350L, 1000L)
        runCatching {
            device.vibrate(VibrationEffect.createWaveform(pattern, 0), attributes)
            vibrator = device
        }.onFailure { Log.w(TAG, "Vibration unavailable", it) }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Vibrator::class.java)
        }
    }

    companion object {
        private const val TAG = "AlarmPlayer"
    }
}
