package com.gooner.alarm.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import com.gooner.alarm.ui.theme.ThemeStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gooner.alarm.AlarmApp
import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.DayMask
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.qr.QrCodeUtils
import com.gooner.alarm.qr.QrDismiss
import com.gooner.alarm.schedule.ScheduleCalculator
import com.gooner.alarm.util.TimeFormat
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

private const val DEFAULT_SOUND_NAME = "Sunrise chime"
private val INTERVAL_PRESETS = listOf(1, 2, 5, 10, 15, 30, 60)
private val SNOOZE_PRESETS = listOf(5, 10, 15, 30)
/** Shared with Settings' alarm defaults (same package). */
internal val VIBRATE_PATTERNS = listOf("Classic", "Steady", "Heartbeat", "Long buzz", "Rapid tap")

private enum class TimeTarget { START, END }

private data class EditorForm(
    val id: Long? = null,
    val label: String = "",
    val scheduleType: ScheduleType = ScheduleType.FIXED,
    val startMinute: Int = 7 * 60,
    val endMinute: Int = 8 * 60,
    val intervalMinutes: Int = 5,
    val daysMask: Int = 0,
    val soundPath: String? = null,
    val soundName: String? = null,
    val pendingSoundUri: Uri? = null,
    val pendingSoundName: String? = null,
    val volume: Int = 80,
    val vibrate: Boolean = true,
    val vibratePattern: Int = 0,
    val shakeDismiss: Boolean = false,
    val snoozeMinutes: Int = 5,
    val useDefaults: Boolean = false,
    val gentleWake: Boolean = false,
    val gentleRampSeconds: Int = 30,
    val speakTime: Boolean = false,
    val speakWeather: Boolean = false,
    val speakLabel: Boolean = false,
    val loudBurst: Boolean = false,
    val qrMode: QrMode = QrMode.OFF,
    val qrToken: String = UUID.randomUUID().toString(),
    val createdAt: Long = System.currentTimeMillis()
)

private fun Alarm.toForm() = EditorForm(
    id = id,
    label = label,
    scheduleType = scheduleType,
    startMinute = startMinute,
    endMinute = endMinute,
    intervalMinutes = intervalMinutes,
    daysMask = daysMask,
    soundPath = soundPath,
    soundName = soundName,
    volume = volume,
    vibrate = vibrate,
    vibratePattern = vibratePattern,
    shakeDismiss = shakeDismiss,
    snoozeMinutes = snoozeMinutes,
    useDefaults = useDefaults,
    gentleWake = gentleWake,
    gentleRampSeconds = gentleRampSeconds,
    speakTime = speakTime,
    speakWeather = speakWeather,
    speakLabel = speakLabel,
    loudBurst = loudBurst,
    qrMode = qrMode,
    qrToken = qrToken,
    createdAt = createdAt
)

private fun EditorForm.toDraft(original: Alarm?): Alarm = Alarm(
    id = original?.id ?: 0L,
    label = label,
    enabled = original?.enabled ?: true,
    scheduleType = scheduleType,
    startMinute = startMinute,
    endMinute = endMinute,
    intervalMinutes = intervalMinutes,
    daysMask = daysMask,
    soundPath = soundPath,
    soundName = soundName,
    volume = volume,
    vibrate = vibrate,
    vibratePattern = vibratePattern,
    shakeDismiss = shakeDismiss,
    snoozeMinutes = snoozeMinutes,
    useDefaults = useDefaults,
    gentleWake = gentleWake,
    gentleRampSeconds = gentleRampSeconds,
    speakTime = speakTime,
    speakWeather = speakWeather,
    speakLabel = speakLabel,
    loudBurst = loudBurst,
    qrMode = qrMode,
    qrToken = qrToken.ifBlank { UUID.randomUUID().toString() },
    createdAt = createdAt
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    viewModel: MainViewModel,
    alarmId: Long?,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val context = LocalContext.current
    val is24Hour = remember(ThemeStore.force12Hour.value) { TimeFormat.is24Hour(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var form by remember { mutableStateOf<EditorForm?>(null) }
    var original by remember { mutableStateOf<Alarm?>(null) }
    var customInterval by rememberSaveable { mutableStateOf(false) }
    var intervalText by rememberSaveable { mutableStateOf("5") }
    var timeTarget by remember { mutableStateOf<TimeTarget?>(null) }
    var showQr by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var activeSample by remember { mutableStateOf<String?>(null) }
    var showSoundMenu by remember { mutableStateOf(false) }

    val app = remember(context) { context.applicationContext as AlarmApp }
    DisposableEffect(app) {
        onDispose { app.container.speech.stopSpeaking() }
    }

    fun toggleSample(kind: String, play: () -> Unit) {
        if (activeSample == kind) {
            activeSample = null
            app.container.speech.stopSpeaking()
        } else {
            activeSample = kind
            play()
        }
    }

    LaunchedEffect(alarmId) {
        if (alarmId == null) {
            val fresh = viewModel.defaultNewAlarm()
            original = null
            form = fresh.toForm()
            customInterval = fresh.intervalMinutes !in INTERVAL_PRESETS
            intervalText = fresh.intervalMinutes.toString()
        } else {
            val loaded = viewModel.loadAlarm(alarmId)
            if (loaded == null) {
                onBack()
            } else {
                original = loaded
                form = loaded.toForm()
                customInterval = loaded.intervalMinutes !in INTERVAL_PRESETS
                intervalText = loaded.intervalMinutes.toString()
            }
        }
    }

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            form = form?.copy(pendingSoundUri = uri, pendingSoundName = null)
            viewModel.resolveSoundName(uri) { resolved ->
                val current = form
                if (current != null && current.pendingSoundUri == uri) {
                    form = current.copy(pendingSoundName = resolved)
                }
            }
        }
    }

    BackHandler(onBack = { if (!saving) onBack() })

    val currentForm = form
    if (currentForm == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val intervalValid = !customInterval || intervalText.toIntOrNull()?.let { it in 1..720 } == true
    val canSave = intervalValid && !saving
    val colors = MaterialTheme.colorScheme

    fun submit() {
        val f = form ?: return
        if (saving) return
        saving = true
        viewModel.saveAlarm(
            draft = f.toDraft(original),
            original = original,
            pendingSoundUri = f.pendingSoundUri,
            pendingSoundName = f.pendingSoundName
        ) { outcome ->
            saving = false
            when (outcome) {
                is SaveOutcome.Success -> onSaved(outcome.id)
                is SaveOutcome.Error -> scope.launch { snackbarHostState.showSnackbar(outcome.message) }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (original == null) "New alarm" else "Edit alarm",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (!saving) onBack() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    Button(
                        onClick = { submit() },
                        enabled = canSave,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 22.dp),
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .height(40.dp)
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.onPrimary
                            )
                        } else {
                            Text("Save", fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- Schedule type ----
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ScheduleType.entries.forEachIndexed { index, type ->
                    val selected = currentForm.scheduleType == type
                    SegmentedButton(
                        selected = selected,
                        onClick = { form = currentForm.copy(scheduleType = type) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                        label = {
                            Text(
                                text = if (type == ScheduleType.FIXED) "At a time" else "Time window",
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            if (currentForm.scheduleType == ScheduleType.FIXED) {
                FixedTimeCard(
                    minuteOfDay = currentForm.startMinute,
                    is24Hour = is24Hour,
                    onClick = { timeTarget = TimeTarget.START }
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WindowTimeTile(
                        label = "STARTS",
                        minuteOfDay = currentForm.startMinute,
                        is24Hour = is24Hour,
                        modifier = Modifier.weight(1f),
                        onClick = { timeTarget = TimeTarget.START }
                    )
                    WindowTimeTile(
                        label = "ENDS",
                        minuteOfDay = currentForm.endMinute,
                        is24Hour = is24Hour,
                        modifier = Modifier.weight(1f),
                        onClick = { timeTarget = TimeTarget.END }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("RING EVERY")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        INTERVAL_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = !customInterval && currentForm.intervalMinutes == preset,
                                onClick = {
                                    customInterval = false
                                    intervalText = preset.toString()
                                    form = currentForm.copy(intervalMinutes = preset)
                                },
                                label = { Text(if (preset == 60) "1 hr" else "$preset min") }
                            )
                        }
                        FilterChip(
                            selected = customInterval,
                            onClick = {
                                customInterval = true
                                intervalText = currentForm.intervalMinutes.toString()
                            },
                            label = { Text("Custom") }
                        )
                    }
                    if (customInterval) {
                        OutlinedTextField(
                            value = intervalText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                intervalText = digits
                                val parsed = digits.toIntOrNull()
                                if (parsed != null && parsed in 1..720) {
                                    form = form?.copy(intervalMinutes = parsed)
                                }
                            },
                            label = { Text("Minutes between rings") },
                            supportingText = {
                                Text(if (intervalValid) "Enter 1–720 minutes" else "Use a number from 1 to 720")
                            },
                            isError = !intervalValid,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.width(220.dp)
                        )
                    }
                }
            }

            // ---- Repeat ----
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("REPEAT")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (index in 0..6) {
                        DayCircle(
                            initial = DayMask.initial(index),
                            description = DayMask.shortName(index),
                            selected = DayMask.isSelected(currentForm.daysMask, index),
                            onClick = {
                                form = currentForm.copy(daysMask = DayMask.toggle(currentForm.daysMask, index))
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (currentForm.daysMask == 0) "Rings once" else "Repeats ${DayMask.summary(currentForm.daysMask).replaceFirstChar { it.lowercase() }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentForm.daysMask != 0) {
                        TextButton(
                            onClick = { form = currentForm.copy(daysMask = 0) },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Once only")
                        }
                    }
                }
            }

            // ---- Window preview ----
            if (currentForm.scheduleType == ScheduleType.WINDOW && intervalValid) {
                WindowPreviewCard(currentForm, is24Hour)
            }

            // ---- Label ----
            OutlinedTextField(
                value = currentForm.label,
                onValueChange = { form = form?.copy(label = it.take(60)) },
                label = { Text("Label") },
                placeholder = { Text("Wake up!") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors()
            )

            // ---- Sound & vibration ----
            SectionLabel("SOUND & VIBRATION")
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showSoundMenu = true }
                            .padding(vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sound",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                            val soundName = when {
                                currentForm.pendingSoundUri != null -> currentForm.pendingSoundName ?: "Selected file…"
                                currentForm.soundPath != null -> currentForm.soundName ?: "Custom sound"
                                else -> "$DEFAULT_SOUND_NAME · built in"
                            }
                            Text(
                                text = soundName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "›",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onSurfaceVariant
                        )
                    }

                    if (currentForm.pendingSoundUri != null || currentForm.soundPath != null) {
                        TextButton(
                            onClick = {
                                form = currentForm.copy(
                                    soundPath = null,
                                    soundName = null,
                                    pendingSoundUri = null,
                                    pendingSoundName = null
                                )
                            }
                        ) {
                            Text("Use default")
                        }
                        if (currentForm.pendingSoundUri != null) {
                            Text(
                                text = "Your file is copied into the app when you save, so it keeps working after a reboot.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Alarm volume",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${currentForm.volume}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = currentForm.volume.toFloat(),
                            onValueChange = { form = currentForm.copy(volume = it.roundToInt()) },
                            valueRange = 0f..100f
                        )
                        Text(
                            text = "Controls this alarm's playback on its own. Your phone's system volume is never changed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vibrate", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Buzz in a repeating pattern while ringing",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentForm.vibrate,
                            onCheckedChange = { form = currentForm.copy(vibrate = it) }
                        )
                    }

                    if (currentForm.vibrate) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Vibration pattern",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VIBRATE_PATTERNS.forEachIndexed { index, name ->
                                    FilterChip(
                                        selected = currentForm.vibratePattern == index,
                                        onClick = { form = currentForm.copy(vibratePattern = index) },
                                        label = { Text(name) }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Snooze length", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SNOOZE_PRESETS.forEach { minutes ->
                                FilterChip(
                                    selected = currentForm.snoozeMinutes == minutes,
                                    onClick = { form = currentForm.copy(snoozeMinutes = minutes) },
                                    label = { Text("$minutes min") }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shake to dismiss", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Shake the phone to dismiss while ringing. Works when QR dismissal is off.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentForm.shakeDismiss,
                            onCheckedChange = { form = currentForm.copy(shakeDismiss = it) }
                        )
                    }

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use alarm defaults", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Take volume, vibration, snooze and the ring effects below from Settings → Alarm defaults",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentForm.useDefaults,
                            onCheckedChange = { form = currentForm.copy(useDefaults = it) }
                        )
                    }

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Gentle wake-up", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Start at a whisper-quiet 15% and ramp up smoothly instead of blasting.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentForm.gentleWake,
                            onCheckedChange = { form = currentForm.copy(gentleWake = it) }
                        )
                    }
                    if (currentForm.gentleWake) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15 to "15s", 30 to "30s", 60 to "1 min", 300 to "5 min").forEach { (seconds, label) ->
                                FilterChip(
                                    selected = currentForm.gentleRampSeconds == seconds,
                                    onClick = { form = currentForm.copy(gentleRampSeconds = seconds) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Text("Spoken reminders", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Speak before the sound plays — useful if you sleep with earbuds in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    SpokenRow(
                        "Speak the time", currentForm.speakTime,
                        { form = currentForm.copy(speakTime = it) },
                        activeSample == "time",
                        {
                            toggleSample("time") {
                                val time = TimeFormat.formatMinute(currentForm.startMinute, is24Hour)
                                app.container.speech.previewLine("This is your alarm for $time.")
                            }
                        }
                    )
                    SpokenRow(
                        "Speak the weather", currentForm.speakWeather,
                        { form = currentForm.copy(speakWeather = it) },
                        activeSample == "weather",
                        {
                            toggleSample("weather") {
                                scope.launch {
                                    val sentence = app.container.weather.currentWeatherSentence()
                                        ?: "Sample: it's twenty degrees and clear outside."
                                    if (activeSample == "weather") {
                                        app.container.speech.previewLine(sentence)
                                    }
                                }
                            }
                        }
                    )
                    SpokenRow(
                        "Speak the alarm label", currentForm.speakLabel,
                        { form = currentForm.copy(speakLabel = it) },
                        activeSample == "label",
                        {
                            toggleSample("label") {
                                val name = currentForm.label.ifBlank { "Morning workout" }
                                app.container.speech.previewLine("Alarm label: $name")
                            }
                        }
                    )

                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Extra-loud burst", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Ring normally, then jump to 100% volume 30 seconds in and stay loud until dismissed",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentForm.loudBurst,
                            onCheckedChange = { form = currentForm.copy(loudBurst = it) }
                        )
                    }
                }
            }

            // ---- Dismissal ----
            SectionLabel("HOW TO TURN IT OFF")
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        QrMode.entries.forEachIndexed { index, mode ->
                            val selected = currentForm.qrMode == mode
                            SegmentedButton(
                                selected = selected,
                                onClick = { form = currentForm.copy(qrMode = mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                                label = {
                                    Text(
                                        text = when (mode) {
                                            QrMode.OFF -> "Off"
                                            QrMode.ANY -> "Any QR"
                                            QrMode.GENERATED -> "My QR"
                                        },
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = when (currentForm.qrMode) {
                            QrMode.OFF -> "Hold to dismiss on the ringing screen, or snooze. No QR code needed."
                            QrMode.ANY -> "Scan any QR code to dismiss — a sticker, a parcel, or a code on another screen. Snooze still works."
                            QrMode.GENERATED -> "Only this alarm's unique QR code dismisses it. Every other code is rejected. Keep a printed copy or show it on another screen."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )

                    if (currentForm.qrMode == QrMode.GENERATED) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { showQr = true },
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(
                                    Icons.Rounded.QrCode2,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Show my QR code")
                            }
                            OutlinedButton(
                                onClick = {
                                    val payload = QrDismiss.payloadFor(currentForm.qrToken)
                                    val bitmap = QrCodeUtils.generate(payload, 900)
                                    val fileName = QrCodeUtils.fileNameFor(currentForm.qrToken)
                                    val uri = QrCodeUtils.saveToDownloads(context, bitmap, fileName)
                                    val message = if (uri != null) {
                                        "Saved to Downloads/AlarmQR/$fileName"
                                    } else {
                                        "Direct saving needs Android 10+. Use Show → Share instead."
                                    }
                                    scope.launch { snackbarHostState.showSnackbar(message) }
                                },
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Download PNG")
                            }
                        }
                    }
                }
            }

            if (original != null) {
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Delete this alarm", color = colors.error)
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    // ---- Dialogs ----
    val target = timeTarget
    if (target != null) {
        TimePickerDialog(
            title = when (target) {
                TimeTarget.START -> if (currentForm.scheduleType == ScheduleType.WINDOW) "Window starts" else "Alarm time"
                TimeTarget.END -> "Window ends"
            },
            initialMinute = if (target == TimeTarget.START) currentForm.startMinute else currentForm.endMinute,
            is24Hour = is24Hour,
            onDismiss = { timeTarget = null },
            onConfirm = { minute ->
                form = if (target == TimeTarget.START) {
                    currentForm.copy(startMinute = minute)
                } else {
                    currentForm.copy(endMinute = minute)
                }
                timeTarget = null
            }
        )
    }

    if (showQr) {
        QrCodeDialog(token = currentForm.qrToken, onDismiss = { showQr = false })
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Delete this alarm?") },
            text = { Text("This removes the alarm and its custom sound. It can't be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        val id = original?.id
                        if (id != null) {
                            viewModel.deleteAlarm(id)
                        }
                        onBack()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = colors.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Keep") }
            }
        )
    }

    if (showSoundMenu) {
        SoundMenuSheet(
            currentSource = currentForm.soundPath,
            onDismiss = { showSoundMenu = false },
            onPick = { source, name ->
                showSoundMenu = false
                form = currentForm.copy(
                    soundPath = source,
                    soundName = name,
                    pendingSoundUri = null,
                    pendingSoundName = null
                )
            },
            onPickCustomFile = { soundPicker.launch(arrayOf("audio/*")) }
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    focusedBorderColor = MaterialTheme.colorScheme.primary
)

@Composable
private fun SpokenRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    samplePlaying: Boolean,
    onSample: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onSample,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (samplePlaying) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                )
        ) {
            Icon(
                imageVector = if (samplePlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (samplePlaying) "Stop sample" else "Play sample",
                tint = if (samplePlaying) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.1.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun FixedTimeCard(minuteOfDay: Int, is24Hour: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.linearGradient(colors = ThemeStore.palette.value.cardGradient)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 24.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "RINGS AT",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f),
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = TimeFormat.formatMinute(minuteOfDay, is24Hour),
                color = Color.White,
                fontSize = 52.sp,
                lineHeight = 58.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-1).sp
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.AccessTime,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Tap to change",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.86f)
                )
            }
        }
    }
}

@Composable
private fun WindowTimeTile(
    label: String,
    minuteOfDay: Int,
    is24Hour: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 17.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = TimeFormat.formatMinute(minuteOfDay, is24Hour),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Tap to change",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DayCircle(initial: String, description: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        modifier = Modifier.size(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initial,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun WindowPreviewCard(form: EditorForm, is24Hour: Boolean) {
    val colors = MaterialTheme.colorScheme
    val temp = form.toDraft(null).copy(scheduleType = ScheduleType.WINDOW, daysMask = form.daysMask)
    val count = ScheduleCalculator.ringCount(temp)
    val durationLabel = TimeFormat.windowLengthLabel(temp)
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colors.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val range = "${TimeFormat.formatMinute(form.startMinute, is24Hour)} – ${TimeFormat.formatMinute(form.endMinute, is24Hour)}"
                    Text(
                        text = range,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Every ${form.intervalMinutes} min · $count ${if (count == 1) "ring" else "rings"} · $durationLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
            Text(
                text = "RINGS AT",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                letterSpacing = 1.0.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = TimeFormat.formatSlotPreview(temp, is24Hour),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface
            )
            val note = when {
                form.daysMask == 0 && ScheduleCalculator.windowDurationMinutes(temp) == 1440 ->
                    "Rings once, through a full 24-hour window, then turns off."
                form.daysMask == 0 -> "Rings once, from start to end inclusive, then turns off."
                ScheduleCalculator.windowDurationMinutes(temp) == 1440 ->
                    "Repeats ${DayMask.summary(form.daysMask)} through a full 24-hour window."
                else -> "One alarm, not separate copies — every ring uses these same settings."
            }
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialMinute: Int,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = is24Hour
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, bottom = 10.dp)
                )
                TimePicker(state = state)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(state.hour * 60 + state.minute) },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Set")
                    }
                }
            }
        }
    }
}
