package com.gooner.alarm.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** Copies a user-picked audio file into app-private storage so alarms survive reboots and lost grants. */
class SoundStore(context: Context) {
    private val appContext = context.applicationContext
    private val soundsDir: File
        get() = File(appContext.filesDir, "sounds").apply { mkdirs() }

    data class ImportedSound(val absolutePath: String, val displayName: String)

    fun displayName(uri: Uri): String {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val value = cursor.getString(index)
                        if (!value.isNullOrBlank()) return value
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Custom sound"
    }

    suspend fun import(uri: Uri, displayNameHint: String? = null): ImportedSound = withContext(Dispatchers.IO) {
        val name = displayNameHint?.takeIf { it.isNotBlank() } ?: displayName(uri)
        val ext = name.substringAfterLast('.', "").lowercase()
            .takeIf { it in ALLOWED_EXTENSIONS } ?: "audio"
        val stem = name.substringBeforeLast('.').filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            .take(24).ifBlank { "sound" }
        val target = File(soundsDir, "${UUID.randomUUID()}_$stem.$ext")
        try {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open the selected file")
            input.use { source ->
                target.outputStream().use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) throw IOException("That file is too large (limit 50 MB)")
                        sink.write(buffer, 0, read)
                    }
                }
            }
            if (target.length() == 0L) throw IOException("The selected file is empty")
            ImportedSound(target.absolutePath, name)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    companion object {
        const val MAX_BYTES = 50L * 1024L * 1024L
        private val ALLOWED_EXTENSIONS = setOf(
            "mp3", "ogg", "oga", "opus", "wav", "m4a", "aac", "flac", "mid", "midi", "amr"
        )
    }
}
