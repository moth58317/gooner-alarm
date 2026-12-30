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
import com.gooner.alarm.util.BuiltInTones
import java.io.File

/**
 * Plays the alarm through the alarm audio usage with an in-app gain, and runs the
 * vibration pattern. It never touches the device's system volume streams.
 */
class AlarmPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    fun start(soundPath: String?, volumePercent: Int, vibrate: Boolean, vibratePattern: Int = 0) {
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
        if (vibrate) startVibrator(vibratePattern)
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
            // Sources: null/blank = bundled default, "raw:<name>" = a built-in
            // tone, "content://" = a device ringtone, anything else = a copied
            // custom file. Genuine failures fall back to the default in start().
            when {
                soundPath.isNullOrBlank() -> {
                    val uri = Uri.parse("android.resource://${appContext.packageName}/${R.raw.default_alarm}")
                    mp.setDataSource(appContext, uri)
                }
                soundPath.startsWith("raw:") -> {
                    val id = BuiltInTones.resId(appContext, soundPath.substringAfter("raw:"))
                    if (id == 0) throw IllegalStateException("Built-in tone missing")
                    mp.setDataSource(appContext, Uri.parse("android.resource://${appContext.packageName}/$id"))
                }
                soundPath.startsWith("content://") -> {
                    mp.setDataSource(appContext, Uri.parse(soundPath))
                }
                else -> {
                    if (!File(soundPath).exists()) throw IllegalStateException("Sound file missing")
                    mp.setDataSource(soundPath)
                }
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

    private fun startVibrator(patternIndex: Int) {
        val device = getVibrator() ?: return
        if (!device.hasVibrator()) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val waveform = when (patternIndex.coerceIn(0, 4)) {
            1 -> longArrayOf(0L, 400L, 400L, 400L, 400L, 400L, 400L, 400L)   // steady pulse
            2 -> longArrayOf(0L, 200L, 150L, 200L, 150L, 200L, 800L)          // heartbeat
            3 -> longArrayOf(0L, 900L, 250L, 900L, 250L, 900L, 250L, 900L)    // long buzz
            4 -> longArrayOf(0L, 100L, 100L, 100L, 100L, 100L, 100L, 100L, 100L, 100L, 1000L) // rapid tap
            else -> longArrayOf(0L, 700L, 350L, 700L, 350L, 1000L)            // classic
        }
        runCatching {
            device.vibrate(VibrationEffect.createWaveform(waveform, 0), attributes)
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
