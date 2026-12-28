package com.gooner.alarm.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gooner.alarm.AlarmApp
import com.gooner.alarm.R
import com.gooner.alarm.data.SleepSession
import com.gooner.alarm.data.SleepStore
import com.gooner.alarm.sleep.SleepService
import com.gooner.alarm.sleep.SleepState
import java.text.DateFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.sin

/**
 * Sleep tab: quality dial, "Track my sleep" (requests RECORD_AUDIO, then starts
 * the foreground mic service), a mic-reactive wave while tracking, ambience
 * sounds with a volume slider, a first-run "plug in your phone" dialog and a
 * report of past sessions from the database.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepScreen(
    onOpenAmbiencePicker: () -> Unit,
    tabBar: @Composable (() -> Unit)? = null
) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as AlarmApp).container }

    val tracking by SleepState.tracking.collectAsStateWithLifecycle()
    val micLevel by SleepState.micLevel.collectAsStateWithLifecycle()
    val quality by SleepState.quality.collectAsStateWithLifecycle()
    val noiseEvents by SleepState.noiseEvents.collectAsStateWithLifecycle()
    val startedAt by SleepState.startedAt.collectAsStateWithLifecycle()

    val sessions by container.database.sleepSessionDao().observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showFirstRunDialog by remember { mutableStateOf(!SleepStore.firstRunDone.value) }
    var permissionPromptPending by remember { mutableStateOf(false) }

    // Request RECORD_AUDIO only when tracking starts; launch the service once granted.
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionPromptPending = false
        if (granted) SleepService.start(context)
    }

    LaunchedEffect(Unit) {
        // Service may already be tracking after a process restart; reflect that.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) {
            val active = runCatching { container.database.sleepSessionDao().getActive() }.getOrNull()
            if (active != null) SleepState.setTracking(true, active.startedAt)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = { tabBar?.invoke() },
        topBar = {
            TopAppBar(
                title = { Text("Sleep", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp)
        ) {
            item { QualityCard(tracking = tracking, quality = quality, noiseEvents = noiseEvents, startedAt = startedAt, micLevel = micLevel) }

            item {
                if (tracking) {
                    Button(
                        onClick = { SleepService.stop(context) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Quit tracking", fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = "Quitting stops the microphone and saves this session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    Button(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                                == PackageManager.PERMISSION_GRANTED) {
                                SleepService.start(context)
                            } else {
                                permissionPromptPending = true
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Track my sleep", fontWeight = FontWeight.SemiBold)
                    }
                    if (permissionPromptPending) {
                        Text(
                            text = "Waiting for microphone permission…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "Ambience sound",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(10.dp))
                        AmbienceRow(context)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Volume",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = SleepStore.ambienceVolume.value.toFloat(),
                            onValueChange = { SleepStore.setAmbienceVolume(context, it.toInt()) },
                            valueRange = 0f..100f,
                            steps = 19
                        )
                        val customName = SleepStore.customName.value
                        if (customName != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = customName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { SleepStore.setAmbience(context, SleepStore.ambience.value) }) {
                                    Text("Clear")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenAmbiencePicker,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                        ) {
                            Text("Pick audio file", fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = "Sounds play through the session while your phone listens.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = "Sleep report",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val completed = sessions.filter { it.endedAt != null }
                        if (completed.isEmpty()) {
                            Text(
                                text = "No tracked nights yet. Tap “Track my sleep” before bed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            completed.take(20).forEach { session -> SessionRow(session) }
                        }
                    }
                }
            }
        }

        if (showFirstRunDialog) {
            AlertDialog(
                onDismissRequest = {
                    SleepStore.markFirstRunDone(context)
                    showFirstRunDialog = false
                },
                title = { Text(context.getString(R.string.sleep_first_run_title)) },
                text = { Text(context.getString(R.string.sleep_first_run_text)) },
                confirmButton = {
                    TextButton(onClick = {
                        SleepStore.markFirstRunDone(context)
                        showFirstRunDialog = false
                    }) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(context.getString(R.string.sleep_first_run_ok), fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
    }
}

/** Big dial showing live quietness while tracking, plus a mic-reactive wave. */
@Composable
private fun QualityCard(
    tracking: Boolean,
    quality: Int,
    noiseEvents: Int,
    startedAt: Long?,
    micLevel: Float
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(180.dp),
                contentAlignment = Alignment.Center
            ) {
                QualityDial(quality = quality, tracking = tracking)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (tracking) "$quality" else "--",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (tracking) qualityColor(quality)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "sleep quality",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = when {
                    !tracking -> "Start tracking to measure how quiet your night was."
                    noiseEvents == 0 -> "Quiet so far — no noise events detected."
                    else -> "$noiseEvents noise event${if (noiseEvents == 1) "" else "s"} detected."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (startedAt != null) {
                Text(
                    text = "Since ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(startedAt))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            MicWave(active = tracking, level = micLevel, tint = qualityColor(quality))
        }
    }
}

/** Circular progress dial around the quality number. */
@Composable
private fun QualityDial(quality: Int, tracking: Boolean) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val progressColor = qualityColor(quality)
    Canvas(modifier = Modifier.size(180.dp)) {
        val stroke = 12.dp.toPx()
        val inset = stroke / 2
        drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round)
        )
        if (tracking) {
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 3.6f * quality.coerceIn(0, 100),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

private fun qualityColor(quality: Int): Color = when {
    quality >= 75 -> Color(0xFF4CAF50)
    quality >= 45 -> Color(0xFFC8A028)
    else -> Color(0xFFD9534F)
}

/** Sine waves whose amplitude follows the live mic level; idle when inactive. */
@Composable
private fun MicWave(active: Boolean, level: Float, tint: Color) {
    val animatedTint by animateColorAsState(if (active) tint else MaterialTheme.colorScheme.onSurfaceVariant, label = "waveTint")
    val amplitude = level.coerceIn(0f, 1f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
    ) {
        val baseY = size.height / 2f
        val waveCount = 3
        for (w in 0 until waveCount) {
            val phase = w * 0.9
            val amp = baseY * (0.12f + 0.55f * amplitude) * (1f - w * 0.25f)
            val path = Path()
            val steps = 64
            for (i in 0..steps) {
                val x = size.width * i / steps.toFloat()
                val y = (baseY + amp * sin(2.0 * PI * (i.toFloat() / steps) * (1.5f + w) + phase)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = animatedTint.copy(alpha = 0.9f - w * 0.25f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

/** Ambience chips: silent + the four synthesised sounds. */
@Composable
private fun AmbienceRow(context: android.content.Context) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SleepStore.Ambience.entries.forEach { option ->
            val selected = SleepStore.customPath.value == null && SleepStore.ambience.value == option
            FilterChip(
                selected = selected,
                onClick = { SleepStore.setAmbience(context, option) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                label = {
                    Text(text = option.label, style = MaterialTheme.typography.labelMedium)
                }
            )
        }
    }
}

private val SleepStore.Ambience.label: String
    get() = when (this) {
        SleepStore.Ambience.SILENT -> "Silent"
        SleepStore.Ambience.WHITE -> "White"
        SleepStore.Ambience.PINK -> "Pink"
        SleepStore.Ambience.RAIN -> "Rain"
        SleepStore.Ambience.OCEAN -> "Ocean"
        SleepStore.Ambience.FAN -> "Fan"
    }

@Composable
private fun SessionRow(session: SleepSession) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(session.startedAt)),
                    style = MaterialTheme.typography.titleSmall
                )
                val duration = session.endedAt?.minus(session.startedAt)
                val subtitle = buildString {
                    if (duration != null && duration > 0) {
                        val hours = duration / (1000 * 60 * 60)
                        val minutes = (duration / (1000 * 60)) % 60
                        append("${hours}h ${minutes}m")
                    } else {
                        append("Started ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(session.startedAt))}")
                    }
                    session.ambience?.let { append(" · $it") }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${session.quality}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = qualityColor(session.quality)
            )
            Spacer(Modifier.size(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${session.noiseEvents} noise",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
