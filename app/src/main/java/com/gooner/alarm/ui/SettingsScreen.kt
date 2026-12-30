package com.gooner.alarm.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gooner.alarm.AlarmApp
import com.gooner.alarm.BuildConfig
import com.gooner.alarm.data.DefaultsStore
import com.gooner.alarm.data.WeatherStore
import com.gooner.alarm.ring.AlarmPlayer
import com.gooner.alarm.speech.CityMatch
import com.gooner.alarm.ui.theme.AlarmPalette
import com.gooner.alarm.ui.theme.AppFont
import com.gooner.alarm.ui.theme.BackgroundEffect
import com.gooner.alarm.ui.theme.ThemeMode
import com.gooner.alarm.ui.theme.ThemeStore
import com.gooner.alarm.ui.theme.WallpaperStore
import com.gooner.alarm.ui.theme.colorToHsl
import com.gooner.alarm.ui.theme.customSeedSet
import com.gooner.alarm.ui.theme.hslColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAbout: () -> Unit,
    tabBar: @Composable (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = ThemeStore.palette.value
    val mode = ThemeStore.mode.value
    val font = ThemeStore.font.value

    var showPickerSheet by remember { mutableStateOf(false) }
    var showCropEditor by remember { mutableStateOf(false) }
    // Copies the picked image into app storage and activates it as wallpaper.
    val importAndSetWallpaper: (android.net.Uri) -> Unit = { uri ->
        scope.launch {
            runCatching {
                val path = WallpaperStore.import(context, uri)
                WallpaperStore.setWallpaper(context, path)
            }
        }
    }
    // Android photo picker: curated image picking straight from the gallery.
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) importAndSetWallpaper(uri)
    }
    // System document picker, like Discord's file browsing: reaches Google
    // Drive, galleries and any other app that shares images.
    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importAndSetWallpaper(uri)
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = { tabBar?.invoke() },
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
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
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionLabel("Appearance")

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Theme mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { option ->
                            FilterChip(
                                selected = mode == option,
                                onClick = { ThemeStore.setMode(context, option) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                label = {
                                    Text(
                                        text = option.name.replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (mode == ThemeMode.SYSTEM) {
                            "Follows the device's light/dark setting."
                        } else {
                            "The app always uses the ${mode.name.lowercase()} appearance."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.DarkMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Pure-black dark mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Replaces dark surfaces with true black. Saves battery on OLED screens.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = ThemeStore.pureBlack.value,
                        onCheckedChange = { ThemeStore.setPureBlack(context, it) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "12-hour time format",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Show times like 7:30 PM instead of 19:30. Off follows the system setting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = ThemeStore.force12Hour.value,
                        onCheckedChange = { ThemeStore.setForce12Hour(context, it) }
                    )
                }
            }

            SectionLabel("Wallpaper & effects")
            Text(
                text = "Put an image behind every screen and add animated background effects.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Wallpaper,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Wallpaper",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPickerSheet = true }
                    ) {
                        Text(
                            text = "Choose wallpaper",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        )
                    }
                    if (WallpaperStore.wallpaper.value.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "A wallpaper is active. Clear it to go back to plain surfaces.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    WallpaperStore.setWallpaper(context, "")
                                }
                            )
                        }
                        if (ThemeStore.pureBlack.value) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Pure-black mode is on, so the wallpaper is currently inactive. " +
                                    "Turn pure-black off to see it again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Blur",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${(WallpaperStore.blur.value * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = WallpaperStore.blur.value,
                        onValueChange = { WallpaperStore.setBlur(context, it) },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Brightness",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${(WallpaperStore.brightness.value * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = WallpaperStore.brightness.value,
                        onValueChange = { WallpaperStore.setBrightness(context, it) },
                        valueRange = 0.05f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (WallpaperStore.wallpaper.value.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Crop",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Drag and pinch to choose which part stays visible.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(onClick = { showCropEditor = true }) {
                                Text("Edit crop")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Use wallpaper on the ring screen",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Switch(
                            checked = WallpaperStore.ringWallpaperEnabled.value,
                            onCheckedChange = { WallpaperStore.setRingWallpaperEnabled(context, it) }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Colorize,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Background effect",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "One animated effect can run over the wallpaper. Only one at a time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackgroundEffect.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { effect ->
                                    FilterChip(
                                        selected = WallpaperStore.effect.value == effect,
                                        onClick = { WallpaperStore.setEffect(context, effect) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(50),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        label = {
                                            Text(
                                                text = effect.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    if (WallpaperStore.effect.value != BackgroundEffect.NONE) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Animation speed",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = String.format("%.1f×", WallpaperStore.effectSpeed.value),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Slider(
                            value = WallpaperStore.effectSpeed.value,
                            onValueChange = { WallpaperStore.setEffectSpeed(context, it) },
                            valueRange = 0.25f..3f,
                            steps = 0,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            SectionLabel("Color theme")
            Text(
                text = "Pick a palette. Each one has matching light and dark variants, and the ring screen follows it too.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    end = 4.dp, top = 4.dp, bottom = 8.dp
                )
            ) {
                items(AlarmPalette.entries.filter { it != AlarmPalette.CUSTOM }) { option ->
                    ThemeGalleryCard(
                        palette = option,
                        selected = palette == option,
                        onClick = { ThemeStore.setPalette(context, option) }
                    )
                }
            }

            CustomColorCard()

            SectionLabel("Font")
            Text(
                text = "Choose the typeface used across the app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppFont.entries.forEach { option ->
                            FilterChip(
                                selected = font == option,
                                onClick = { ThemeStore.setFont(context, option) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                label = {
                                    Text(
                                        text = option.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "07:30 — The quick brown fox jumps.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            SectionLabel("Alarm defaults")
            Text(
                text = "Values applied to new alarms when “Use alarm defaults” is ticked in the editor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AlarmDefaultsCard(context, scope)

            SectionLabel("Setup")

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenPermissions)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Permissions",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Exact alarms, full-screen rings, notifications, battery and camera.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
                    .clickable(onClick = onOpenAbout)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "About",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} · GitHub · check for updates",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showCropEditor && WallpaperStore.wallpaper.value.isNotEmpty()) {
        CropEditorDialog(
            path = WallpaperStore.wallpaper.value,
            onDismiss = { showCropEditor = false },
            onSaved = { showCropEditor = false }
        )
    }

    if (showPickerSheet) {
        ModalBottomSheet(onDismissRequest = { showPickerSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Choose a wallpaper source",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showPickerSheet = false
                            photoPicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Pick from photos",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .clickable {
                            showPickerSheet = false
                            documentPicker.launch(arrayOf("image/*"))
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Browse files",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )
}

/** Default alarm settings; samples preview the chime effects and the spoken reminders. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmDefaultsCard(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope) {
    val volume = DefaultsStore.volume.value
    val vibrate = DefaultsStore.vibrate.value
    val snooze = DefaultsStore.snoozeMinutes.value
    val gentleWake = DefaultsStore.gentleWake.value
    val gentleSeconds = DefaultsStore.gentleRampSeconds.value
    val speakTime = DefaultsStore.speakTime.value
    val speakWeather = DefaultsStore.speakWeather.value
    val speakLabel = DefaultsStore.speakLabel.value
    val loudBurst = DefaultsStore.loudBurst.value

    var sampleJob by remember { mutableStateOf<Job?>(null) }
    var activeSample by remember { mutableStateOf<String?>(null) }
    val samplePlayer = remember { AlarmPlayer(context) }
    val app = remember(context) { context.applicationContext as AlarmApp }
    DisposableEffect(Unit) {
        onDispose {
            sampleJob?.cancel()
            samplePlayer.stop()
        }
    }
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

    fun playSample(kind: String) {
        sampleJob?.cancel()
        samplePlayer.stop()
        sampleJob = scope.launch {
            val target = DefaultsStore.volume.value
            when (kind) {
                "gentle" -> {
                    samplePlayer.start(null, 15, false)
                    val steps = 20
                    val seconds = DefaultsStore.gentleRampSeconds.value.coerceIn(5, 60)
                    val stepMs = (seconds * 1000L) / steps
                    for (i in 1..steps) {
                        val pct = 15 + (target - 15) * i / steps
                        samplePlayer.setVolumePercent(pct)
                        delay(stepMs)
                    }
                    delay(2500)
                    samplePlayer.stop()
                }
                "loud" -> {
                    samplePlayer.start(null, 35, false)
                    delay(3000)
                    samplePlayer.setVolumePercent(100)
                    delay(3000)
                    samplePlayer.stop()
                }
                "defaults" -> {
                    samplePlayer.start(null, target, DefaultsStore.vibrate.value, DefaultsStore.vibratePattern.value)
                    delay(4000)
                    samplePlayer.stop()
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "Volume: $volume%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = volume.toFloat(),
                onValueChange = { DefaultsStore.setVolume(context, it.toInt()) },
                valueRange = 0f..100f,
                steps = 19
            )
            DefaultsRow("Vibrate", vibrate, { DefaultsStore.setVibrate(context, it) })
            if (vibrate) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Text(
                        text = "Vibration pattern",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        VIBRATE_PATTERNS.forEachIndexed { index, name ->
                            FilterChip(
                                selected = DefaultsStore.vibratePattern.value == index,
                                onClick = { DefaultsStore.setVibratePattern(context, index) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                label = { Text(name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                Text(
                    text = "Snooze length",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 30).forEach { minutes ->
                        FilterChip(
                            selected = snooze == minutes,
                            onClick = { DefaultsStore.setSnoozeMinutes(context, minutes) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            label = { Text("${minutes}m", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            DefaultsRow("Gentle wake-up ramp", gentleWake, { DefaultsStore.setGentleWake(context, it) })
            if (gentleWake) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15 to "15s", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (seconds, label) ->
                        FilterChip(
                            selected = gentleSeconds == seconds,
                            onClick = { DefaultsStore.setGentleRampSeconds(context, seconds) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            DefaultsRow(
                "Speak the time before ringing", speakTime,
                { DefaultsStore.setSpeakTime(context, it) },
                activeSample == "time",
                {
                    toggleSample("time") {
                        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                            .format(java.util.Date())
                        app.container.speech.previewLine("This is your alarm for $time.")
                    }
                }
            )
            DefaultsRow(
                "Speak the weather before ringing", speakWeather,
                { DefaultsStore.setSpeakWeather(context, it) },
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
            WeatherCityRow(context)
            DefaultsRow(
                "Speak the alarm label before ringing", speakLabel,
                { DefaultsStore.setSpeakLabel(context, it) },
                activeSample == "label",
                {
                    toggleSample("label") {
                        app.container.speech.previewLine("Alarm label: Morning workout")
                    }
                }
            )
            DefaultsRow("Extra-loud burst after 30s", loudBurst, { DefaultsStore.setLoudBurst(context, it) })

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Samples",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Preview each effect with the built-in chime.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SampleButton(Icons.Rounded.VolumeUp, "Gentle", onClick = { playSample("gentle") }, modifier = Modifier.weight(1f))
                SampleButton(Icons.Rounded.Campaign, "Loud", onClick = { playSample("loud") }, modifier = Modifier.weight(1f))
                SampleButton(Icons.Rounded.Tune, "Default", onClick = { playSample("defaults") }, modifier = Modifier.weight(1f))
            }
            Text(
                text = "Spoken weather uses the city chosen above, or your device location " +
                    "(Setup → Permissions) when no city is set.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/** Shows the chosen weather city and opens the picker; location stays optional. */
@Composable
private fun WeatherCityRow(context: android.content.Context) {
    var showDialog by remember { mutableStateOf(false) }
    var showLocationRationale by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }
    val city = WeatherStore.city.value

    val scope = rememberCoroutineScope()
    val weather = remember(context) { (context.applicationContext as AlarmApp).container.weather }
    var pinning by remember { mutableStateOf(false) }

    fun locationPermissionGranted(): Boolean = weather.hasLocationPermission()

    // Pins the current device position as the weather city once, so spoken
    // weather keeps working afterwards without any ongoing location use.
    // Reuses the weather service's location logic: last-known fix first, then
    // a short one-shot request, with an honest message when neither lands.
    fun pinMyLocation() {
        scope.launch {
            pinning = true
            val loc = weather.deviceLocation()
            pinning = false
            if (loc != null) {
                locationError = null
                WeatherStore.setCity(context, "My location", loc.latitude, loc.longitude)
            } else {
                locationError = "Couldn't get a recent location — open Maps once to refresh it, or pick a city instead."
            }
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            pinMyLocation()
        } else {
            locationError = "Location permission was declined — spoken weather stays optional."
        }
    }

    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Weather city",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (city != null) "Using $city"
                    else "Using your device location (permission optional)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = { showDialog = true }, shape = RoundedCornerShape(50)) {
                Text(if (city != null) "Change" else "Choose city")
            }
            if (city != null) {
                TextButton(onClick = { WeatherStore.clearCity(context) }) {
                    Text("Use location")
                }
            } else {
                TextButton(onClick = {
                    // Already granted: pin straight away. Otherwise explain first.
                    if (locationPermissionGranted()) pinMyLocation() else showLocationRationale = true
                }) {
                    Text("Use my location")
                }
            }
        }
        if (pinning) {
            Text(
                text = "Finding your location…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        locationError?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
    if (showDialog) {
        CityPickerDialog(onDismiss = { showDialog = false })
    }
    if (showLocationRationale) {
        AlertDialog(
            onDismissRequest = { showLocationRationale = false },
            title = { Text("Use my location") },
            text = {
                Text(
                    "Alarm needs your approximate position once, to pin the weather coordinates " +
                        "for spoken reminders. After that, location is never used again. " +
                        "Coarse location is enough."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLocationRationale = false
                        locationLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                        )
                    },
                    shape = RoundedCornerShape(50)
                ) { Text("Allow") }
            },
            dismissButton = {
                TextButton(onClick = { showLocationRationale = false }) { Text("Not now") }
            }
        )
    }
}

/** Search a city by name (Open-Meteo geocoding) and pick one from the results. */
@Composable
private fun CityPickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val weather = (context.applicationContext as AlarmApp).container.weather
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CityMatch>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose your weather city") },
        text = {
            Column(Modifier.width(320.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("City name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            searching = true
                            scope.launch {
                                results = weather.searchCities(query)
                                searched = true
                                searching = false
                            }
                        },
                        enabled = query.isNotBlank() && !searching,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Search")
                    }
                    TextButton(onClick = {
                        WeatherStore.clearCity(context)
                        onDismiss()
                    }) {
                        Text("Use device location")
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    searching -> Text(
                        text = "Searching…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    searched && results.isEmpty() -> Text(
                        text = "No matches — try another spelling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> results.forEach { match ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable {
                                    WeatherStore.setCity(context, match.name, match.latitude, match.longitude)
                                    onDismiss()
                                }
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(match.name, style = MaterialTheme.typography.titleSmall)
                                if (match.detail.isNotEmpty()) {
                                    Text(
                                        text = match.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun DefaultsRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    samplePlaying: Boolean = false,
    onSample: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (onSample != null) {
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
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SampleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** A palette card: mini phone preview drawn with the palette's own gradients. */
@Composable
private fun ThemeGalleryCard(
    palette: AlarmPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isDark = ThemeStore.mode.value == ThemeMode.DARK ||
        (ThemeStore.mode.value == ThemeMode.SYSTEM && isSystemInDarkTheme())
    val previewScheme = if (isDark && ThemeStore.pureBlack.value) {
        palette.pureBlackScheme
    } else if (isDark) {
        palette.darkScheme
    } else {
        palette.lightScheme
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier
            .width(148.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(colors = palette.heroGradient))
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.35f),
                        radius = size.minDimension * 0.30f,
                        center = Offset(size.width * 0.78f, size.height * 0.22f)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "07:30",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Light
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "NEXT ALARM",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = palette.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                Dot(palette.primarySeed)
                Dot(palette.secondarySeed)
                Dot(palette.tertiarySeed)
            }
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/** Custom palette card: hue + saturation sliders over a rainbow track, live preview. */
@Composable
private fun CustomColorCard() {
    val context = LocalContext.current
    val seed = ThemeStore.customSeed.value
    val hsl = colorToHsl(seed)
    var hue by remember { mutableStateOf(hsl[0]) }
    var saturation by remember { mutableStateOf(hsl[1]) }

    fun apply(h: Float, s: Float) {
        val color = hslColor(h, s, 0.72f)
        ThemeStore.setCustomSeed(context, color)
        ThemeStore.setPalette(context, AlarmPalette.CUSTOM)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (ThemeStore.palette.value == AlarmPalette.CUSTOM) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Colorize,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Custom color",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Pick any hue and saturation; the whole theme derives from it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val seeds = customSeedSet(hslColor(hue, saturation, 0.72f))
                    seeds.forEach { Dot(it) }
                }
            }

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFFF0000), Color(0xFFFF9900), Color(0xFFFFEE00),
                                Color(0xFF66DD00), Color(0xFF00CC99), Color(0xFF0099FF),
                                Color(0xFF6633FF), Color(0xFFCC00CC), Color(0xFFFF0000)
                            )
                        )
                    )
                }
            }
            Slider(
                value = hue,
                onValueChange = {
                    hue = it
                    apply(it, saturation)
                },
                valueRange = 0f..360f,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Saturation",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = saturation,
                onValueChange = {
                    saturation = it
                    apply(hue, it)
                },
                valueRange = 0.15f..1f,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}