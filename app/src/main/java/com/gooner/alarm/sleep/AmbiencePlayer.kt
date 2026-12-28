package com.gooner.alarm.sleep

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import com.gooner.alarm.data.SleepStore
import java.io.File
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plays the ambience sound for a sleep session. Built-in ambiences are
 * synthesised at runtime into an AudioTrack (no bundled audio assets): white,
 * pink, rain, ocean and fan noise generators. An imported file is played with a
 * looping MediaPlayer instead. Everything is gain-scaled by the ambience volume
 * preference and never touches system volume streams.
 */
class AmbiencePlayer(context: Context) {
    companion object {
        private const val TAG = "AmbiencePlayer"
        private const val SAMPLE_RATE = 22050
        private var sessionCounter = 0

        /** Unique session ids for AudioTrack instances. */
        private fun nextSessionId(): Int = synchronized(this) { ++sessionCounter }
    }

    private val appContext = context.applicationContext
    private val lock = Any()

    private var track: AudioTrack? = null
    private var generatorThread: Thread? = null
    private var media: MediaPlayer? = null

    @Volatile private var running = false
    @Volatile private var gain = 0.6f

    /** Starts the configured sound. SILENT always wins; otherwise a custom file wins over the enum. */
    fun play(ambience: SleepStore.Ambience, customFile: String?, volumePercent: Int) {
        synchronized(lock) {
            stopInternal()
            gain = volumePercent.coerceIn(0, 100) / 100f
            if (ambience == SleepStore.Ambience.SILENT) return
            val file = customFile?.takeIf { File(it).exists() }
            if (file != null) {
                playFile(file)
                return
            }
            startGenerator(ambience)
        }
    }

    fun setVolumePercent(volumePercent: Int) {
        gain = volumePercent.coerceIn(0, 100) / 100f
        synchronized(lock) {
            runCatching { media?.setVolume(gain, gain) }
        }
    }

    fun stop() {
        synchronized(lock) { stopInternal() }
    }

    private fun stopInternal() {
        running = false
        generatorThread = null
        track?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        track = null
        media?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        media = null
    }

    private fun playFile(path: String) {
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(path)
            mp.isLooping = true
            mp.setVolume(gain, gain)
            mp.prepare()
            mp.start()
            media = mp
        }.onFailure { Log.w(TAG, "Could not play ambience file", it) }
    }

    private fun startGenerator(ambience: SleepStore.Ambience) {
        val channelConfig = AudioFormat.CHANNEL_OUT_MONO
        val minBuffer = AudioTrack.getMinBufferSize(SAMPLE_RATE, channelConfig, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) {
            Log.w(TAG, "AudioTrack buffer size unavailable; ambience not started")
            return
        }
        val bufferBytes = maxOf(minBuffer * 2, 8192)
        val created: AudioTrack? = runCatching {
            AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(channelConfig)
                    .build(),
                bufferBytes,
                AudioTrack.MODE_STREAM,
                nextSessionId()
            )
        }.getOrNull()
        if (created == null) {
            Log.w(TAG, "Could not create AudioTrack; ambience not started")
            return
        }
        if (created.state != AudioTrack.STATE_INITIALIZED) {
            // Constructing without throwing doesn't guarantee initialization.
            Log.w(TAG, "AudioTrack not initialized; ambience not started")
            runCatching { created.release() }
            return
        }
        track = created
        running = true
        created.play()
        generatorThread = Thread({ generateLoop(ambience, created, bufferBytes) }, "ambience-gen")
        generatorThread?.start()
    }

    /** Fills and writes PCM buffers until [stop] flips the running flag. */
    private fun generateLoop(ambience: SleepStore.Ambience, track: AudioTrack, bufferBytes: Int) {
        val samples = bufferBytes / 2
        val buffer = ShortArray(samples)
        val gen = NoiseGenerator(ambience, SAMPLE_RATE)
        try {
            while (running) {
                for (i in buffer.indices) {
                    buffer[i] = (gen.next() * gain * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
                }
                track.write(buffer, 0, buffer.size)
            }
        } catch (e: IllegalStateException) {
            if (running) Log.w(TAG, "Ambience generator stopped", e)
        } finally {
            running = false
        }
    }
}

/**
 * Per-sample noise generators. [next] returns roughly -1..1, already scaled by
 * the caller's gain. Each type shapes white noise differently: pink for a
 * flat spectrum, rain as low-passed noise with a slow swell, ocean as brown
 * noise with an 8-second wave cycle, fan as a low hum with slight flutter.
 */
private class NoiseGenerator(private val ambience: SleepStore.Ambience, private val sampleRate: Int) {
    private val random = Random(System.nanoTime())

    // Pink noise state (Paul Kellet's method).
    private var b0 = 0.0; private var b1 = 0.0; private var b2 = 0.0
    private var b3 = 0.0; private var b4 = 0.0; private var b5 = 0.0; private var b6 = 0.0

    // Filters for rain/ocean.
    private var lowPass = 0.0
    private var brown = 0.0
    private var highPass = 0.0
    private var dropEnv = 0.0 // envelope of the current droplet tick
    private var tick = 0.0 // sample index in seconds

    fun next(): Double {
        tick += 1.0 / sampleRate
        val white = random.nextDouble() * 2.0 - 1.0
        return when (ambience) {
            SleepStore.Ambience.WHITE -> white * 0.5

            SleepStore.Ambience.PINK -> {
                val w = white * 0.05
                b0 = 0.99886 * b0 + w * 0.05387
                b1 = 0.99332 * b1 + w * 0.08022
                b2 = 0.96900 * b2 + w * 0.13798
                b3 = 0.86650 * b3 + w * 0.27511
                b4 = 0.55000 * b4 + w * 0.46786
                b5 = -0.7616 * b5 - w * 0.07315
                b6 = white * 0.53657
                (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 2.15) * 0.14
            }

            SleepStore.Ambience.RAIN -> {
                // Soft low-passed hiss as the steady rain bed.
                lowPass += 0.18 * (white - lowPass)
                // Patter shimmer from a few slow incommensurate modulators,
                // which gives rain its characteristic flickering texture.
                val patter = 0.70 + 0.30 * (
                    0.5 * sin(2.0 * Math.PI * 3.1 * tick) +
                        0.5 * sin(2.0 * Math.PI * 5.7 * tick + 1.3)
                )
                // Occasional droplet ticks with a short decaying envelope.
                if (random.nextDouble() < 0.0004) dropEnv = 0.8 + random.nextDouble() * 0.4
                dropEnv *= 0.9994
                (lowPass * 2.0 * patter + white * dropEnv * 0.35).coerceIn(-1.0, 1.0)
            }

            SleepStore.Ambience.OCEAN -> {
                brown = (brown + white * 0.03) * 0.996
                // Asymmetric swell: quick rise, long decay — like a real wave set.
                val phase = (tick % 8.0) / 8.0
                val rise = if (phase < 0.3) phase / 0.3 else 1.0 - (phase - 0.3) / 0.7
                val swell = rise * rise
                // Surf hiss rides along with the wave peaks.
                highPass += 0.35 * (white - highPass)
                (brown * (0.3 + 1.5 * swell) + highPass * 0.45 * swell).coerceIn(-1.0, 1.0)
            }

            SleepStore.Ambience.FAN -> {
                val hum = sin(2.0 * Math.PI * 110.0 * tick) * 0.55 +
                    sin(2.0 * Math.PI * 220.0 * tick) * 0.2 +
                    sin(2.0 * Math.PI * 330.0 * tick) * 0.08
                val flutter = 1.0 + 0.06 * sin(2.0 * Math.PI * 2.7 * tick)
                (hum + white * 0.04) * flutter
            }

            SleepStore.Ambience.SILENT -> 0.0
        }.coerceIn(-1.0, 1.0)
    }
}
