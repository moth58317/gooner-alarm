package com.gooner.alarm.util

import android.content.Context

/** Built-in alarm tones bundled in res/raw, with their display names. */
object BuiltInTones {
    data class Tone(val resName: String, val display: String)

    val tones: List<Tone> = listOf(
        Tone("default_alarm", "Sunrise chime"),
        Tone("tone_soft_chime", "Soft chime"),
        Tone("tone_rising_marimba", "Rising marimba"),
        Tone("tone_bird_chirp", "Bird chirp"),
        Tone("tone_clock_ring", "Clock ring"),
        Tone("tone_deep_bell", "Deep bell"),
        Tone("tone_gentle_arpeggio", "Gentle arpeggio"),
        Tone("tone_bright_ping", "Bright ping")
    )

    /** Resolves a built-in tone name to its raw resource id (0 when missing). */
    fun resId(context: Context, resName: String): Int =
        context.resources.getIdentifier(resName, "raw", context.packageName)
}