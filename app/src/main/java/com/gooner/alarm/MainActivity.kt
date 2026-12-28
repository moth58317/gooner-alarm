package com.gooner.alarm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.data.SleepStore
import com.gooner.alarm.sleep.SleepState
import com.gooner.alarm.ui.AboutScreen
import com.gooner.alarm.ui.AppBackgroundLayer
import com.gooner.alarm.ui.DebugAlarmSpec
import com.gooner.alarm.ui.EditorScreen
import com.gooner.alarm.ui.FileBrowserScreen
import com.gooner.alarm.ui.HomeScreen
import com.gooner.alarm.ui.MainViewModel
import com.gooner.alarm.ui.PermissionsScreen
import com.gooner.alarm.ui.SettingsScreen
import com.gooner.alarm.ui.SleepScreen
import com.gooner.alarm.ui.theme.AlarmTheme
import com.gooner.alarm.ui.theme.ThemeStore
import com.gooner.alarm.ui.theme.ThemeMode
import com.gooner.alarm.ui.theme.WallpaperStore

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
        WallpaperStore.load(applicationContext)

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
private const val ROUTE_ABOUT = "about"
private const val ROUTE_SLEEP = "sleep"
private const val ROUTE_FILE_BROWSER = "file_browser"

/** What the file browser should hand its picked file to. */
private const val PICK_WALLPAPER = "wallpaper"
private const val PICK_AMBIENCE = "ambience"

@Composable
private fun AlarmAppRoot(
    debugLaunch: DebugLaunch? = null,
    viewModel: MainViewModel = viewModel()
) {
    var route by rememberSaveable { mutableStateOf(ROUTE_HOME) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    /** Which screen the file browser will hand its pick to. */
    var pickPurpose by rememberSaveable { mutableStateOf(PICK_WALLPAPER) }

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

    // Hardware/gesture back returns to Alarms from the taskbar routes.
    // Sub-routes (editor, permissions, about, file browser) handle their own back.
    BackHandler(enabled = route == ROUTE_SLEEP || route == ROUTE_SETTINGS) {
        route = ROUTE_HOME
    }

    val systemDark = isSystemInDarkTheme()
    val dark = when (val mode = ThemeStore.mode.value) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        AppBackgroundLayer(dark = dark)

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

            ROUTE_ABOUT -> AboutScreen(onBack = { route = ROUTE_SETTINGS })

            ROUTE_FILE_BROWSER -> FileBrowserScreen(
                acceptAudio = pickPurpose == PICK_AMBIENCE,
                onPicked = { uri ->
                    when (pickPurpose) {
                        PICK_AMBIENCE -> {
                            scope.launch {
                                val imported = SleepStore.importAudio(context, uri)
                                if (imported != null) {
                                    SleepStore.setCustom(context, imported.first, imported.second)
                                    // Play the new file live if a session is tracking.
                                    SleepState.applyAmbience()
                                }
                            }
                        }
                        else -> scope.launch {
                            val path = WallpaperStore.import(context, uri)
                            WallpaperStore.setWallpaper(context, path)
                        }
                    }
                    route = if (pickPurpose == PICK_AMBIENCE) ROUTE_SLEEP else ROUTE_SETTINGS
                },
                onBack = {
                    route = if (pickPurpose == PICK_AMBIENCE) ROUTE_SLEEP else ROUTE_SETTINGS
                }
            )

            ROUTE_SLEEP -> SleepScreen(
                onOpenAmbiencePicker = {
                    pickPurpose = PICK_AMBIENCE
                    route = ROUTE_FILE_BROWSER
                },
                tabBar = { BottomTaskbar(active = ROUTE_SLEEP, onTab = { route = it }) }
            )

            ROUTE_SETTINGS -> SettingsScreen(
                onBack = { route = ROUTE_HOME },
                onOpenPermissions = { route = ROUTE_PERMISSIONS },
                onOpenAbout = { route = ROUTE_ABOUT },
                onOpenFileBrowser = {
                    pickPurpose = PICK_WALLPAPER
                    route = ROUTE_FILE_BROWSER
                },
                tabBar = { BottomTaskbar(active = ROUTE_SETTINGS, onTab = { route = it }) }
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
                tabBar = { BottomTaskbar(active = ROUTE_HOME, onTab = { route = it }) }
            )
        }
    }
}

/** Bottom navigation: Alarms (left), Sleep (middle), Settings cogwheel (right). */
@Composable
private fun BottomTaskbar(
    active: String,
    onTab: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(vertical = 6.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TabButton(Icons.Rounded.Alarm, "Alarms", ROUTE_HOME, active, onTab)
            TabButton(Icons.Rounded.NightsStay, "Sleep", ROUTE_SLEEP, active, onTab)
            TabButton(Icons.Rounded.Settings, "Settings", ROUTE_SETTINGS, active, onTab)
        }
    }
}

@Composable
private fun TabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    route: String,
    active: String,
    onTab: (String) -> Unit
) {
    val selected = active == route
    val tint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clickable { if (route != active) onTab(route) }
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
