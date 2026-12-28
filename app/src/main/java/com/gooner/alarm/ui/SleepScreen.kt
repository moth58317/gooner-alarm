package com.gooner.alarm.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import kotlin.math.PI
import kotlin.math.sin

/**
 * Sleep tab: quality dial, "Track my sleep" (requests RECORD_AUDIO, then starts
 * the foreground mic service), a mic-reactive wave while tracking, a first-run
 * "plug in your phone" dialog and a report of past sessions from the database.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepScreen(
    tabBar: @Composable (() -> Unit)? = null
) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as AlarmApp).container }

    val tracking by SleepState.tracking.collectAsStateWithLifecycle()
    val micLevel by SleepState.micLevel.collectAsStateWithLifecycle()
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
        // A session may still be open after a process restart (update, reboot).
        // Reflect it and restart the service so the mic loop matches the UI.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) {
            val active = runCatching { container.database.sleepSessionDao().getActive() }.getOrNull()
            if (active != null) {
                if (!SleepState.tracking.value) SleepState.setTracking(true, active.startedAt)
                // No-op when the service is already tracking; resumes it otherwise.
                SleepService.start(context)
            }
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
            item { QualityCard(tracking = tracking, noiseEvents = noiseEvents, startedAt = startedAt, micLevel = micLevel) }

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

            item { SleepReportCard(sessions) }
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

/** Big dial with a mic-reactive wave; quality is scored only after the session ends. */
@Composable
private fun QualityCard(
    tracking: Boolean,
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
                QualityDial(tracking = tracking)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (tracking) "···" else "--",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (tracking) "scoring your night…" else "sleep quality",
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
            MicWave(
                active = tracking,
                level = micLevel,
                tint = if (tracking) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Neutral ring; the quality score is only revealed when tracking stops. */
@Composable
private fun QualityDial(tracking: Boolean) {
    val trackColor = if (tracking) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    else MaterialTheme.colorScheme.surfaceContainerHighest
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
    }
}

private fun qualityColor(quality: Int): Color = when {
    quality >= 75 -> Color(0xFF4CAF50)
    quality >= 45 -> Color(0xFFC8A028)
    else -> Color(0xFFD9534F)
}

/**
 * A trio of sine waves that travel across the canvas continuously and swell
 * with the live mic level. The level is smoothed so the wave rises and settles
 * instead of jittering, and sqrt keeps quiet rooms visibly reactive. When idle
 * the waves crawl slowly as a faint echo; while tracking they move faster and
 * the amplitude tracks the room's loudness.
 */
@Composable
private fun MicWave(active: Boolean, level: Float, tint: Color) {
    val animatedTint by animateColorAsState(if (active) tint else MaterialTheme.colorScheme.onSurfaceVariant, label = "waveTint")
    val smoothedLevel by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 250, easing = LinearOutSlowInEasing),
        label = "waveLevel"
    )
    // Continuous 0..1 phase; integer per-wave speeds make the loop seamless.
    val transition = rememberInfiniteTransition(label = "wavePhase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 2400 else 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val amplitude = kotlin.math.sqrt(smoothedLevel).coerceIn(0f, 1f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
    ) {
        val baseY = size.height / 2f
        val steps = 128
        // Amplitude share, cycles across the width, phase speed (integer speeds
        // keep the phase loop seamless), stroke width, alpha and static offset.
        val waves = listOf(
            MicWaveLayer(1f, 2.6f, 1f, 2.4f, 0.95f, 0f),
            MicWaveLayer(0.7f, 3.6f, -1f, 1.7f, 0.55f, 0.8f),
            MicWaveLayer(0.45f, 1.7f, 2f, 1.2f, 0.35f, 1.9f)
        )
        for (wave in waves) {
            val amp = baseY * (0.10f + 0.86f * wave.amplitudeShare * amplitude)
            val path = Path()
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = size.width * t
                val y = (baseY + amp * sin(2.0 * PI * (t * wave.frequency + phase * wave.speed + wave.offset))).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = animatedTint.copy(alpha = wave.alpha),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = wave.strokeWidth.dp.toPx(),
                    cap = StrokeCap.Round
                )
            )
        }
    }
}

/** One animated sine layer of [MicWave]. */
private data class MicWaveLayer(
    val amplitudeShare: Float,
    val frequency: Float,
    val speed: Float,
    val strokeWidth: Float,
    val alpha: Float,
    val offset: Float
)

/**
 * Calendar of tracked nights. Each night with a session is tinted by its
 * quality; tapping a night reveals that night's quality plus a rough
 * deep/REM/awake stage breakdown derived from the recorded quietness buckets.
 */
@Composable
private fun SleepReportCard(sessions: List<SleepSession>) {
    val completed = sessions.filter { it.endedAt != null }
    val zone = ZoneId.systemDefault()
    // Keep the best-quality session per night so an interrupted
    // session can't mask a real one tracked the same evening.
    val byDate = HashMap<LocalDate, SleepSession>()
    for (session in completed) {
        val date = Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDate()
        val existing = byDate[date]
        if (existing == null || session.quality > existing.quality) {
            byDate[date] = session
        }
    }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }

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
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                }
                Text(
                    text = month.monthName() + " " + month.year,
                    style = MaterialTheme.typography.bodyMedium
                )
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row {
                listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val offset = (month.atDay(1).dayOfWeek.value - 1) % 7
            val daysInMonth = month.lengthOfMonth()
            val weeks = (offset + daysInMonth + 6) / 7
            for (w in 0 until weeks) {
                Row(Modifier.padding(vertical = 2.dp)) {
                    for (i in 0 until 7) {
                        val dayIndex = w * 7 + i - offset + 1
                        val isBlank = dayIndex < 1 || dayIndex > daysInMonth
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!isBlank) {
                                val date = month.atDay(dayIndex)
                                val session = byDate[date]
                                val selected = selectedDay == date
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        session != null && selected ->
                                            qualityColor(session.quality).copy(alpha = 0.9f)
                                        session != null ->
                                            qualityColor(session.quality).copy(alpha = 0.28f)
                                        else -> Color.Transparent
                                    },
                                    border = if (session != null) {
                                        BorderStroke(1.dp, qualityColor(session.quality).copy(alpha = 0.6f))
                                    } else null,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clickable(enabled = session != null) {
                                            selectedDay = if (selected) null else date
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$dayIndex",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (session != null && selected) Color.White
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val selected = selectedDay?.let { byDate[it] }
            if (selected != null) {
                Spacer(Modifier.height(12.dp))
                NightDetail(selected)
            } else if (completed.isEmpty()) {
                Text(
                    text = "No tracked nights yet. Tap “Track my sleep” before bed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Tap a highlighted night to see its stages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

private fun YearMonth.monthName(): String =
    java.time.format.DateTimeFormatter.ofPattern("MMMM").withLocale(java.util.Locale.getDefault())
        .format(this.atDay(1))

/** Quality, duration and a rough deep/REM/awake breakdown for one night. */
@Composable
private fun NightDetail(session: SleepSession) {
    val duration = session.endedAt?.minus(session.startedAt)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = DateFormat.getDateInstance(DateFormat.MEDIUM)
                    .format(Date(session.startedAt)),
                style = MaterialTheme.typography.titleSmall
            )
            val subtitle = buildString {
                if (duration != null && duration > 0) {
                    append("${duration / (1000 * 60 * 60)}h ${(duration / (1000 * 60)) % 60}m · ")
                }
                append("${session.noiseEvents} noise events")
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            StageBreakdown(session.stages)
        }
    }
}

/** Rough stage proportions from the recorded RMS buckets (not clinical). */
@Composable
private fun StageBreakdown(stages: String?) {
    val buckets = stages?.split(",")?.mapNotNull { it.toDoubleOrNull() } ?: emptyList()
    if (buckets.isEmpty()) {
        Text(
            text = "No stage data for this night (tracked before this update).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    // Quiet buckets count as deep, mid as REM, noisy as awake.
    val deep = buckets.count { it < 0.03 }
    val rem = buckets.count { it in 0.03..0.06 }
    val awake = buckets.count { it > 0.06 }
    val total = buckets.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
    ) {
        // weight(0f) throws, so only draw stages that actually occurred.
        val segments = listOf(
            deep to Color(0xFF3D6FD6),
            rem to Color(0xFF7A5BD0),
            awake to Color(0xFFD98A3C)
        )
        for ((count, color) in segments) {
            if (count > 0) {
                Box(Modifier.weight(count.toFloat()).background(color))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        StageLegend("Deep", deep, total, Color(0xFF3D6FD6))
        StageLegend("REM", rem, total, Color(0xFF7A5BD0))
        StageLegend("Awake", awake, total, Color(0xFFD98A3C))
    }
}

@Composable
private fun StageLegend(label: String, count: Int, total: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = "$label ${(count * 100 / total.coerceAtLeast(1))}%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
