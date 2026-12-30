package com.gooner.alarm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.schedule.ScheduleCalculator
import com.gooner.alarm.ui.theme.ThemeStore
import com.gooner.alarm.util.PermissionUtils
import com.gooner.alarm.util.TimeFormat
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onNewAlarm: () -> Unit,
    onEditAlarm: (Long) -> Unit,
    onOpenPermissions: () -> Unit,
    tabBar: @Composable (() -> Unit)? = null
) {
    val context = LocalContext.current
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val next by viewModel.nextAlarm.collectAsStateWithLifecycle()
    val wakeStats by viewModel.wakeStats.collectAsStateWithLifecycle()
    val is24Hour = remember(ThemeStore.force12Hour.value) { TimeFormat.is24Hour(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var qrAlarm by remember { mutableStateOf<Alarm?>(null) }

    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(10_000L)
            value = System.currentTimeMillis()
        }
    }

    var permissionStatus by remember { mutableStateOf(PermissionUtils.read(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionStatus = PermissionUtils.read(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val visibleAlarms = remember(alarms, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) alarms
        else alarms.filter { alarm ->
            alarm.label.lowercase().contains(q) ||
                TimeFormat.alarmTitle(alarm, is24Hour).lowercase().contains(q) ||
                TimeFormat.alarmDetail(alarm).lowercase().contains(q) ||
                TimeFormat.formatSlotPreview(alarm, is24Hour).lowercase().contains(q)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = { tabBar?.invoke() },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewAlarm,
                shape = RoundedCornerShape(22.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New alarm", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberLazyListStateWithTop(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = innerPadding.calculateTopPadding() + 10.dp,
                bottom = innerPadding.calculateBottomPadding() + 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                HomeHeader(now = now)
            }

            item(key = "hero") {
                HeroCard(next = next, now = now, is24Hour = is24Hour)
            }

            if (!permissionStatus.criticalOk) {
                item(key = "setup_banner") {
                    SetupBanner(onClick = onOpenPermissions)
                }
            }

            if (wakeStats.total > 0) {
                item(key = "wake_stats") {
                    WakeStatsCard(stats = wakeStats)
                }
            }

            if (alarms.isNotEmpty()) {
                item(key = "list_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Your alarms",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (query.isBlank()) {
                                "${alarms.size} ${if (alarms.size == 1) "alarm" else "alarms"}"
                            } else {
                                "${visibleAlarms.size} of ${alarms.size}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (alarms.size > 5) {
                item(key = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search alarms") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            if (alarms.isEmpty()) {
                item(key = "empty") {
                    EmptyState()
                }
            } else if (visibleAlarms.isEmpty()) {
                item(key = "no_results") {
                    Text(
                        text = "No alarms match “${query.trim()}”.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp, horizontal = 4.dp)
                    )
                }
            } else {
                items(items = visibleAlarms, key = { it.id }) { alarm ->
                    AlarmCard(
                        alarm = alarm,
                        now = now,
                        is24Hour = is24Hour,
                        onClick = { onEditAlarm(alarm.id) },
                        onToggle = { enabled -> viewModel.setEnabled(alarm.id, enabled) },
                        onShowQr = { qrAlarm = alarm }
                    )
                }
            }
        }
    }

    qrAlarm?.let { alarm ->
        QrCodeDialog(token = alarm.qrToken, onDismiss = { qrAlarm = null })
    }
}

@Composable
private fun rememberLazyListStateWithTop() = androidx.compose.foundation.lazy.rememberLazyListState()

@Composable
private fun HomeHeader(now: Long) {
    val hour = remember(now) {
        java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).hour
    }
    val greeting = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Text(text = "Alarm", style = MaterialTheme.typography.headlineLarge)
        }
    }
}

@Composable
private fun HeroCard(next: NextAlarmInfo?, now: Long, is24Hour: Boolean) {
    val palette = ThemeStore.palette.value
    val accent = palette.accent
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.linearGradient(
                    colors = palette.heroGradient,
                    start = Offset.Zero,
                    end = Offset.Infinite
                )
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = accent.copy(alpha = 0.16f),
                radius = size.width * 0.46f,
                center = Offset(size.width * 0.96f, size.height * 0.02f)
            )
            drawCircle(
                color = accent.copy(alpha = 0.13f),
                radius = size.width * 0.34f,
                center = Offset(size.width * 0.86f, size.height * 1.04f)
            )
        }
        Column(modifier = Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (next == null) "SCHEDULE" else "NEXT ALARM",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.86f),
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (next != null) {
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = TimeFormat.formatCountdown(next.ringAt, now),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            if (next == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No alarm set",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Create an alarm or switch one on, and your next wake-up will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = TimeFormat.formatClock(next.ringAt, is24Hour),
                                color = Color.White,
                                fontSize = 54.sp,
                                lineHeight = 58.sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-1.2).sp,
                                maxLines = 1
                            )
                            val suffix = TimeFormat.formatClockSuffix(next.ringAt, is24Hour)
                            if (suffix.isNotEmpty()) {
                                Text(
                                    text = suffix,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(start = 7.dp, bottom = 9.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = TimeFormat.formatRelativeDay(next.ringAt, now, is24Hour),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.12f))
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = next.alarm.label.ifBlank { "Alarm" },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = TimeFormat.alarmDetail(next.alarm),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (next.alarm.qrMode != QrMode.OFF) {
                        Icon(
                            Icons.Rounded.QrCode2,
                            contentDescription = "QR dismissal on",
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WakeStatsCard(stats: WakeStats) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Wake stats",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = buildString {
                    if (stats.streakDays > 0) {
                        append("${stats.streakDays}-day clean streak")
                    } else {
                        append("No streak yet")
                    }
                    append(" · ")
                    append("${stats.cleanThisWeek} clean ${if (stats.cleanThisWeek == 1) "wake" else "wakes"} this week")
                    if (stats.snoozesThisWeek > 0) {
                        append(" · ")
                        append("${stats.snoozesThisWeek} ${if (stats.snoozesThisWeek == 1) "snooze" else "snoozes"}")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SetupBanner(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Finish alarm setup",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Allow notifications and full-screen alerts so alarms can reach you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun EmptyState() {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 26.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(text = "No alarms yet", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Set your first wake-up. Choose a single time, repeat on selected days, or ring every few minutes through a time window.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun AlarmCard(
    alarm: Alarm,
    now: Long,
    is24Hour: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onShowQr: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val title = TimeFormat.alarmTitle(alarm, is24Hour)
    val titleSize: TextUnit = when {
        alarm.scheduleType == ScheduleType.FIXED -> 38.sp
        title.length > 16 -> 24.sp
        title.length > 12 -> 28.sp
        else -> 32.sp
    }
    val nextAt = remember(alarm, now) {
        if (!alarm.enabled) null
        else listOfNotNull(
            ScheduleCalculator.nextOccurrenceAfter(alarm, now),
            alarm.snoozeUntil
        ).minOrNull()
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = if (alarm.enabled) colors.surfaceContainerLow else colors.surfaceContainerLow.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = titleSize,
                            lineHeight = (titleSize.value * 1.18f).sp,
                            letterSpacing = (-0.6).sp
                        ),
                        color = if (alarm.enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.50f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (alarm.label.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = alarm.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (alarm.enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = TimeFormat.alarmDetail(alarm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (alarm.enabled) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle
                )
            }

            if (alarm.enabled && nextAt != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Next ${TimeFormat.formatRelativeDay(nextAt, now, is24Hour)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (alarm.qrMode != QrMode.OFF) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "QR dismiss",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.primaryContainer,
                            modifier = Modifier.clickable(onClick = onShowQr)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = "Download the QR code",
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "QR PNG",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
