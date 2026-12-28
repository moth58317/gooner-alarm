package com.gooner.alarm.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Spoken reminders played before the alarm sound. Wraps Android TextToSpeech:
 * [speakAll] queues the given lines and suspends until the whole batch has been
 * spoken (or fails), so the ring path can simply await it.
 */
class SpeechAnnouncer(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = AtomicInteger(0)

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale.getDefault())
                ready = true
            } else {
                Log.w("SpeechAnnouncer", "TextToSpeech init failed: $status")
            }
        }
    }

    /** Stops any currently queued/playing utterances (used when the ring ends). */
    fun stopSpeaking() {
        pending.set(0)
        runCatching { tts?.stop() }
    }

    /**
     * Fire-and-forget preview of one line, used by the editor's sample buttons.
     * Flushes anything currently queued first so repeated presses replace it.
     */
    fun previewLine(line: String) {
        val engine = tts
        if (!ready || engine == null || line.isBlank()) return
        pending.set(0)
        runCatching {
            engine.stop()
            engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, "sample-preview")
        }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }

    /**
     * Speaks every non-blank line in order and suspends until done. Returns true
     * when speech was available; false when TTS is not ready (caller falls back
     * to just playing the sound).
     */
    suspend fun speakAll(lines: List<String>): Boolean {
        val engine = tts
        if (!ready || engine == null) return false
        val meaningful = lines.filter { it.isNotBlank() }
        if (meaningful.isEmpty()) return true
        return withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { continuation ->
                pending.set(meaningful.size)
                val lastListener = TextToSpeech.OnUtteranceCompletedListener { utteranceId ->
                    if (pending.decrementAndGet() <= 0 && continuation.isActive) {
                        continuation.resume(true)
                    }
                }
                engine.setOnUtteranceCompletedListener(lastListener)
                var failed = false
                for (line in meaningful) {
                    val result = engine.speak(line, TextToSpeech.QUEUE_ADD, null, "reminder-$line")
                    if (result != TextToSpeech.SUCCESS) {
                        failed = true
                        break
                    }
                }
                if (failed && continuation.isActive) {
                    // Some engines do not deliver the completion callback on failure.
                    continuation.resume(false)
                }
                continuation.invokeOnCancellation {
                    runCatching { engine.stop() }
                    if (pending.getAndSet(0) > 0 && continuation.isActive) continuation.resume(false)
                }
            }
        }
    }
}
