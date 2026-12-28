package com.gooner.alarm.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

/**
 * Sleep tab preferences. Observable so the Sleep screen updates instantly.
 * The former ambience settings were removed; only the first-run flag remains.
 */
object SleepStore {
    private const val PREFS_NAME = "alarm_sleep"
    private const val KEY_FIRST_RUN_DONE = "first_run_done"

    /** True once the "plug in your phone" first-run dialog has been shown. */
    val firstRunDone = mutableStateOf(false)

    private var prefs: SharedPreferences? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val shared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = shared
        firstRunDone.value = shared.getBoolean(KEY_FIRST_RUN_DONE, false)
    }

    fun markFirstRunDone(context: Context) {
        firstRunDone.value = true
        prefs?.edit()?.putBoolean(KEY_FIRST_RUN_DONE, true)?.apply()
    }
}