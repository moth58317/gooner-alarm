package com.gooner.alarm.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import java.io.File

/**
 * Short transient preview player for the sound menu. Uses a sonification usage so
 * previews never disturb the alarm stream, and stops any previous preview first.
 */
object SoundPreview {
    private var player: MediaPlayer? = null

    /** Plays a source: "raw:<name>", a content:// URI, or a file path. */
    fun play(context: Context, source: String) {
        stop()
        val appContext = context.applicationContext
        val mp = runCatching { createPreview(appContext, source) }.getOrNull() ?: return
        runCatching { mp.start() }
            .onSuccess { player = mp }
            .onFailure { runCatching { mp.release() } }
    }

    fun stop() {
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }

    private fun createPreview(context: Context, source: String): MediaPlayer {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(attributes)
            when {
                source.startsWith("raw:") -> {
                    val id = BuiltInTones.resId(context, source.substringAfter("raw:"))
                    if (id == 0) throw IllegalStateException("Built-in tone missing")
                    mp.setDataSource(context, Uri.parse("android.resource://${context.packageName}/$id"))
                }
                source.startsWith("content://") -> {
                    mp.setDataSource(context, Uri.parse(source))
                }
                else -> {
                    val file = File(source)
                    if (!file.exists()) throw IllegalStateException("Sound file missing")
                    mp.setDataSource(source)
                }
            }
            mp.prepare()
            return mp
        } catch (e: Exception) {
            runCatching { mp.release() }
            throw e
        }
    }
}