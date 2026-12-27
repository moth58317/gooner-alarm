package com.gooner.alarm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.ui.DebugAlarmSpec
import com.gooner.alarm.ui.EditorScreen
import com.gooner.alarm.ui.HomeScreen
import com.gooner.alarm.ui.MainViewModel
import com.gooner.alarm.ui.PermissionsScreen
import com.gooner.alarm.ui.SettingsScreen
import com.gooner.alarm.ui.theme.AlarmTheme
import com.gooner.alarm.ui.theme.ThemeStore

/** Debug-launch arguments for screenshots and end-to-end checks via adb. Stripped after use. */
data class DebugLaunch(
    val reset: Boolean,
    val demo: Boolean,
    val many: Int,
    val spec: DebugAlarmSpec?
) {
    companion object {
        private val KEYS = listOf(
            "seed_demo", "seed_many", "debug_reset", "debug_start", "debug_label",
            "debug_sched", "debug_end", "debug_interval", "debug_days", "debug_qr",
            "debug_snooze", "debug_volume", "debug_vibrate"
        )

        fun from(intent: Intent?): DebugLaunch? {
            if (intent == null) return null
            val hasAny = KEYS.any { intent.hasExtra(it) }
            if (!hasAny) return null
            val reset = intent.getBooleanExtra("debug_reset", false)
            val demo = intent.getBooleanExtra("seed_demo", false)
            val many = intent.getIntExtra("seed_many", 0)
            val spec = if (intent.hasExtra("debug_start")) {
                DebugAlarmSpec(
                    label = intent.getStringExtra("debug_label") ?: "Test alarm",
                    scheduleType = if (intent.getStringExtra("debug_sched") == "window") {
                        ScheduleType.WINDOW
                    } else {
                        ScheduleType.FIXED
                    },
                    startMinute = intent.getIntExtra("debug_start", 0),
                    endMinute = intent.getIntExtra("debug_end", 0),
                    intervalMinutes = intent.getIntExtra("debug_interval", 5),
                    daysMask = intent.getIntExtra("debug_days", 0),
                    qrMode = when (intent.getStringExtra("debug_qr")) {
                        "any" -> QrMode.ANY
                        "generated" -> QrMode.GENERATED
                        else -> QrMode.OFF
                    },
                    snoozeMinutes = intent.getIntExtra("debug_snooze", 5),
                    volume = intent.getIntExtra("debug_volume", 85),
                    vibrate = intent.getBooleanExtra("debug_vibrate", true)
                )
            } else {
                null
            }
            return DebugLaunch(reset = reset, demo = demo, many = many, spec = spec)
        }

        fun strip(intent: Intent?) {
            intent ?: return
            for (key in KEYS) intent.removeExtra(key)
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ThemeStore.load(applicationContext)

        val debugLaunch = if (savedInstanceState == null && BuildConfig.DEBUG) {
            DebugLaunch.from(intent).also { DebugLaunch.strip(intent) }
        } else {
            null
        }

        setContent {
            AlarmTheme {
                AlarmAppRoot(debugLaunch = debugLaunch)
            }
        }
    }
}

private const val ROUTE_HOME = "home"
private const val ROUTE_EDITOR = "editor"
private const val ROUTE_PERMISSIONS = "permissions"
private const val ROUTE_SETTINGS = "settings"

@Composable
private fun AlarmAppRoot(
    debugLaunch: DebugLaunch? = null,
    viewModel: MainViewModel = viewModel()
) {
    var route by rememberSaveable { mutableStateOf(ROUTE_HOME) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        if (debugLaunch != null) {
            viewModel.debugPopulate(
                reset = debugLaunch.reset,
                demo = debugLaunch.demo,
                many = debugLaunch.many,
                spec = debugLaunch.spec
            )
        }
    }

    when (route) {
        ROUTE_EDITOR -> EditorScreen(
            viewModel = viewModel,
            alarmId = editingId,
            onBack = { route = ROUTE_HOME },
            onSaved = { route = ROUTE_HOME }
        )

        ROUTE_PERMISSIONS -> PermissionsScreen(
            onBack = { route = ROUTE_SETTINGS }
        )

        ROUTE_SETTINGS -> SettingsScreen(
            onBack = { route = ROUTE_HOME },
            onOpenPermissions = { route = ROUTE_PERMISSIONS }
        )

        else -> HomeScreen(
            viewModel = viewModel,
            onNewAlarm = {
                editingId = null
                route = ROUTE_EDITOR
            },
            onEditAlarm = { id ->
                editingId = id
                route = ROUTE_EDITOR
            },
            onOpenPermissions = { route = ROUTE_PERMISSIONS },
            onOpenSettings = { route = ROUTE_SETTINGS }
        )
    }
}
