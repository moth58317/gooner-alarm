package com.gooner.alarm.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Built-in file browser used to pick a wallpaper image or an ambience audio file.
 * Styled like a Files app: category chips, newest-first ordering, folder
 * drill-down, plus an option to open another gallery app instead. When
 * [acceptAudio] is set, audio files can be picked instead of images.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    onPicked: (Uri) -> Unit,
    onBack: () -> Unit,
    acceptAudio: Boolean = false
) {
    val context = LocalContext.current
    val snackbarHostState = SnackbarHostState()
    val scope = rememberCoroutineScope()
    val root = android.os.Environment.getExternalStorageDirectory()

    var currentDir by remember { mutableStateOf(root) }
    var category by remember { mutableStateOf(FileCategory.ALL) }
    val pickableCategories = remember(acceptAudio) {
        if (acceptAudio) listOf(FileCategory.ALL, FileCategory.AUDIO)
        else listOf(FileCategory.ALL, FileCategory.IMAGES)
    }

    // Ask only for what this browser can actually pick: images for a
    // wallpaper, images + audio for an ambience file.
    val storagePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        if (acceptAudio) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        }
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    var hasPermission by remember {
        mutableStateOf(
            storagePermissions.all {
                ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermission = result.values.all { it }
    }

    // GET_CONTENT needs no storage permission: the picked URI is granted to us.
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onPicked(uri)
    }

    BackHandler(onBack = onBack)

    val files by produceState(initialValue = emptyList<File>(), currentDir, category, hasPermission) {
        value = if (!hasPermission) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) { scan(context, currentDir, category) }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (acceptAudio) "Choose ambience sound" else "Choose wallpaper",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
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
        ) {
            if (!hasPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Storage access is needed to browse your files.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { permissionLauncher.launch(storagePermissions) },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Grant access", fontWeight = FontWeight.SemiBold)
                    }
                }
                return@Scaffold
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp
                )
            ) {
                items(pickableCategories) { option ->
                    FilterChip(
                        selected = category == option,
                        onClick = { category = option },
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val parent = currentDir.parentFile
                        if (parent != null && isUnder(root, parent)) currentDir = parent
                    },
                    enabled = currentDir.parentFile != null && isUnder(root, currentDir.parentFile!!)
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up one folder")
                }
                Text(
                    text = currentDir.absolutePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (files.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (category == FileCategory.ALL) "No files here" else "No ${category.label.lowercase()} files here",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 20.dp, end = 20.dp, bottom = 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(files) { file ->
                        FileRow(
                            file = file,
                            onClick = {
                                val category = FileCategory.of(file.name)
                                val acceptable = if (acceptAudio) category == FileCategory.AUDIO
                                else category.isImage
                                when {
                                    file.isDirectory -> currentDir = file
                                    acceptable -> onPicked(Uri.fromFile(file))
                                    else -> scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (acceptAudio) "Only audio files can be used as ambience"
                                            else "Only images can be used as wallpaper"
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .clickable {
                        val mime = if (acceptAudio) "audio/*" else "image/*"
                        runCatching { galleryLauncher.launch(mime) }
                            .onFailure {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (acceptAudio) "No audio app found" else "No gallery app found"
                                    )
                                }
                            }
                    }
            ) {
                Text(
                    text = if (acceptAudio) "Open another audio app" else "Open another gallery app",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                )
            }
        }
    }
}

enum class FileCategory(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    AUDIO("Audio"),
    VIDEOS("Videos"),
    DOCUMENTS("Documents");

    val isImage: Boolean get() = this == IMAGES

    companion object {
        private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
        private val AUDIO_EXT = setOf("mp3", "wav", "m4a", "ogg", "flac", "aac", "opus")
        private val VIDEO_EXT = setOf("mp4", "webm", "mkv", "3gp", "avi")
        private val DOC_EXT = setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "csv", "json", "md", "zip")

        fun of(fileName: String): FileCategory {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                ext in IMAGE_EXT -> IMAGES
                ext in AUDIO_EXT -> AUDIO
                ext in VIDEO_EXT -> VIDEOS
                ext in DOC_EXT -> DOCUMENTS
                else -> ALL
            }
        }
    }
}

private fun isUnder(root: File, candidate: File): Boolean =
    candidate.absolutePath == root.absolutePath ||
        candidate.absolutePath.startsWith(root.absolutePath + File.separator)

private fun scan(context: android.content.Context, dir: File, category: FileCategory): List<File> {
    val children = dir.listFiles()?.toList() ?: return emptyList()
    val filtered = if (category == FileCategory.ALL) {
        children
    } else {
        children.filter { !it.isDirectory && FileCategory.of(it.name) == category }
    }
    return filtered.sortedWith(
        compareByDescending<File> { it.isDirectory }.thenByDescending { it.lastModified() }
    )
}

@Composable
private fun FileRow(file: File, onClick: () -> Unit) {
    val category = if (file.isDirectory) FileCategory.ALL else FileCategory.of(file.name)
    val icon = when (category) {
        FileCategory.IMAGES -> Icons.Rounded.Image
        FileCategory.AUDIO -> Icons.Rounded.AudioFile
        FileCategory.VIDEOS -> Icons.Rounded.Movie
        FileCategory.DOCUMENTS -> Icons.Rounded.Description
        FileCategory.ALL -> if (file.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description
    }
    val subtitle = if (file.isDirectory) {
        "Folder"
    } else {
        "${humanSize(file.length())} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.lastModified()))}"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun humanSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
