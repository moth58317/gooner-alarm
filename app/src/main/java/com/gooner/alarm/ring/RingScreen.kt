package com.gooner.alarm.ring

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gooner.alarm.data.DayMask
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.ui.WallpaperLayer
import com.gooner.alarm.ui.theme.ThemeStore
import com.gooner.alarm.ui.theme.WallpaperStore
import com.gooner.alarm.util.TimeFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RingScreen(
    ring: ActiveRing,
    queuedCount: Int,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
    onScanQr: () -> Unit
) {
    val context = LocalContext.current
    val is24Hour = remember(ThemeStore.force12Hour.value) { TimeFormat.is24Hour(context) }
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(1_000L)
            value = System.currentTimeMillis()
        }
    }
    val qrRequired = ring.qrMode != QrMode.OFF

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(colors = ThemeStore.palette.value.ringGradient)
            )
    ) {
        if (WallpaperStore.ringWallpaperEnabled.value) {
            WallpaperLayer(dark = true)
        }
        VioletBackdrop(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
        ) {
            RingTopBar(queuedCount = queuedCount)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                LiveClock(now = now, is24Hour = is24Hour)

                Spacer(Modifier.height(22.dp))

                RingInfoCard(ring = ring, is24Hour = is24Hour)

                if (qrRequired) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = when (ring.qrMode) {
                            QrMode.GENERATED -> "Your alarm keeps ringing until you scan its own QR code."
                            else -> "Your alarm keeps ringing until you scan a QR code."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (qrRequired) {
                    VioletButton(
                        onClick = onScanQr,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Scan QR to dismiss",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    HoldToDismissButton(
                        onDismiss = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onSnooze,
                    shape = RoundedCornerShape(30.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White.copy(alpha = 0.42f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White.copy(alpha = 0.06f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Icon(
                        Icons.Rounded.Snooze,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = "Snooze ${ring.snoozeMinutes} min",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = if (qrRequired) {
                        "Snooze is always available. The ring stops only after a valid scan."
                    } else {
                        "Hold the button for a moment so you don't silence it by accident."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.58f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun VioletBackdrop(modifier: Modifier = Modifier) {
    val accent = ThemeStore.palette.value.accent
    val transition = rememberInfiniteTransition(label = "ring_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )
    Canvas(modifier = modifier) {
        val center = Offset(size.width * 0.5f, size.height * 0.33f)
        val baseGlow = size.width * 0.42f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.22f),
                    accent.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = center,
                radius = baseGlow * 1.7f
            ),
            radius = baseGlow * 1.7f,
            center = center
        )
        for (index in 0 until 3) {
            val progress = (pulse + index / 3f) % 1f
            drawCircle(
                color = accent.copy(alpha = (1f - progress) * 0.18f),
                radius = baseGlow * (0.55f + progress * 0.9f),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
private fun RingTopBar(queuedCount: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.10f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = ThemeStore.palette.value.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "ALARM RINGING",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.92f),
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (queuedCount > 0) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ThemeStore.palette.value.accent.copy(alpha = 0.20f)
            ) {
                Text(
                    text = "$queuedCount more ${if (queuedCount == 1) "alarm" else "alarms"} waiting",
                    style = MaterialTheme.typography.labelSmall,
                    color = ThemeStore.palette.value.accent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun LiveClock(now: Long, is24Hour: Boolean) {
    val suffix = TimeFormat.formatClockSuffix(now, is24Hour)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = TimeFormat.formatClock(now, is24Hour),
            color = Color.White,
            fontSize = 88.sp,
            lineHeight = 92.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = (-2.4).sp,
            maxLines = 1
        )
        if (suffix.isNotEmpty()) {
            Text(
                text = suffix,
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 8.dp, bottom = 16.dp)
            )
        }
    }
    Text(
        text = TimeFormat.formatFullDate(now),
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.74f)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RingInfoCard(ring: ActiveRing, is24Hour: Boolean) {
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = Color.White.copy(alpha = 0.09f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = ring.label.ifBlank { "Alarm" },
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.AccessTime,
                    contentDescription = null,
                    tint = ThemeStore.palette.value.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                val timeLine = when (ring.scheduleType) {
                    ScheduleType.FIXED -> TimeFormat.formatMinute(ring.startMinute, is24Hour)
                    ScheduleType.WINDOW -> "${TimeFormat.formatWindowRange(ring.startMinute, ring.endMinute, is24Hour)} · every ${ring.intervalMinutes} min"
                }
                Text(
                    text = timeLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = DayMask.summary(ring.daysMask),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.62f)
            )

            Spacer(Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val qrLabel = when (ring.qrMode) {
                    QrMode.OFF -> "Hold to dismiss"
                    QrMode.ANY -> "Any QR code"
                    QrMode.GENERATED -> "My QR code only"
                }
                InfoChip(
                    icon = if (ring.qrMode == QrMode.OFF) Icons.Rounded.LockOpen else Icons.Rounded.QrCode2,
                    text = qrLabel,
                    highlighted = ring.qrMode != QrMode.OFF
                )
                if (ring.shakeDismiss && ring.qrMode == QrMode.OFF) {
                    InfoChip(
                        icon = Icons.Rounded.Vibration,
                        text = "Shake to dismiss",
                        highlighted = true
                    )
                }
                InfoChip(
                    icon = Icons.Rounded.VolumeUp,
                    text = "Volume ${ring.volume}%"
                )
                InfoChip(
                    icon = Icons.Rounded.Snooze,
                    text = "Snooze ${ring.snoozeMinutes} min"
                )
            }
        }
    }
}

@Composable
private fun InfoChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    highlighted: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlighted) ThemeStore.palette.value.accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.07f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) ThemeStore.palette.value.accent else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) ThemeStore.palette.value.accent else Color.White.copy(alpha = 0.86f),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun VioletButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.horizontalGradient(colors = ThemeStore.palette.value.buttonGradient)
            )
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(32.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = Color.White
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
                disabledElevation = 0.dp
            ),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                content()
            }
        }
    }
}

@Composable
private fun HoldToDismissButton(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val haptics = LocalHapticFeedback.current
    var completed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.horizontalGradient(colors = ThemeStore.palette.value.buttonGradient)
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        completed = false
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val holdJob = scope.launch {
                            progress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 1400, easing = LinearEasing)
                            )
                            if (!completed) {
                                completed = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnDismiss.value()
                            }
                        }
                        try {
                            tryAwaitRelease()
                        } finally {
                            holdJob.cancel()
                            scope.launch {
                                progress.animateTo(0f, tween(durationMillis = 200))
                                completed = false
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    scaleX = progress.value
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(Color.White.copy(alpha = 0.30f))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = when {
                    completed -> "Dismissing…"
                    progress.value > 0.03f -> "Keep holding…"
                    else -> "Hold to dismiss"
                },
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
