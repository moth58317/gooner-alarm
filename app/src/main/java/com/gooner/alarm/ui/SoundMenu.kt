package com.gooner.alarm.ui

import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gooner.alarm.util.BuiltInTones
import com.gooner.alarm.util.SoundPreview

/**
 * The alarm sound menu: bundled tones, every alarm ringtone installed on the
 * device, and a custom-file entry. Each row can be previewed and picked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundMenuSheet(
    currentSource: String?,
    onDismiss: () -> Unit,
    onPick: (source: String, name: String) -> Unit,
    onPickCustomFile: () -> Unit
) {
    val context = LocalContext.current
    var previewing by remember { mutableStateOf<String?>(null) }

    fun stopPreview() {
        SoundPreview.stop()
        previewing = null
    }

    ModalBottomSheet(onDismissRequest = { stopPreview(); onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Choose alarm sound", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))

            Text(
                "Built-in tones",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BuiltInTones.tones.forEach { tone ->
                val source = "raw:${tone.resName}"
                SoundRow(
                    name = tone.display,
                    selected = currentSource == source,
                    previewing = previewing == source,
                    onPreview = {
                        if (previewing == source) stopPreview()
                        else { SoundPreview.play(context, source); previewing = source }
                    },
                    onPick = { stopPreview(); onPick(source, tone.display) }
                )
            }

            val deviceSounds = remember(context) { deviceAlarmSounds(context) }
            if (deviceSounds.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sounds on this device",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                deviceSounds.forEach { (uri, title) ->
                    val source = uri.toString()
                    SoundRow(
                        name = title,
                        selected = currentSource == source,
                        previewing = previewing == source,
                        onPreview = {
                            if (previewing == source) stopPreview()
                            else { SoundPreview.play(context, source); previewing = source }
                        },
                        onPick = { stopPreview(); onPick(source, title) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            FilledTonalButton(
                onClick = { stopPreview(); onDismiss(); onPickCustomFile() },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Choose an audio file…")
            }
            Text(
                "A picked file is copied into the app when you save, so it keeps working after a reboot.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SoundRow(
    name: String,
    selected: Boolean,
    previewing: Boolean,
    onPreview: () -> Unit,
    onPick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
            .clickable { onPick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.onPrimaryContainer else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onPreview,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (previewing) colors.primaryContainer else colors.surfaceContainerHighest)
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = if (previewing) "Stop preview" else "Preview sound",
                tint = if (previewing) colors.onPrimaryContainer else colors.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Every alarm ringtone installed on the device, as (uri, title) pairs. */
private fun deviceAlarmSounds(context: android.content.Context): List<Pair<Uri, String>> {
    return runCatching {
        val manager = RingtoneManager(context)
        manager.setType(RingtoneManager.TYPE_ALARM)
        val pairs = ArrayList<Pair<Uri, String>>()
        manager.cursor?.use { cursor ->
            while (cursor.moveToNext()) {
                val uriText = cursor.getString(RingtoneManager.URI_COLUMN_INDEX)
                val uri = uriText?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Alarm sound"
                if (uri != null) pairs += uri to title
            }
        }
        pairs
    }.getOrNull().orEmpty()
}