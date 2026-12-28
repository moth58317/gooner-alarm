package com.gooner.alarm.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.WindowInsets
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gooner.alarm.ui.theme.CropRect
import com.gooner.alarm.ui.theme.WallpaperStore
import java.io.File

/** Phone-proportioned crop frame: 9 : 19.5, a common modern phone aspect. */
private const val FRAME_ASPECT = 9f / 19.5f
/** Smallest visible crop, as a fraction of the image width. */
private const val MIN_WIDTH_FRACTION = 0.15f

/**
 * Height fraction that keeps a [FRAME_ASPECT] frame inside the image when the
 * frame is [widthFraction] of the image width.
 */
private fun frameHeight(widthFraction: Float, imgW: Float, imgH: Float): Float =
    (widthFraction * imgW / (FRAME_ASPECT * imgH)).coerceIn(MIN_WIDTH_FRACTION, 1f)

/**
 * Discord-style wallpaper crop editor: the image is shown fitted to the screen,
 * a phone-proportioned highlighted frame marks the visible region, everything
 * outside the frame is dimmed, and the frame is moved by dragging and resized
 * by pinching. Save stores the frame as a [CropRect]; Cancel leaves the
 * wallpaper untouched.
 */
@Composable
fun CropEditorDialog(path: String, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(path) { decodeForEditor(path) }
    DisposableEffect(bitmap) {
        onDispose { bitmap?.recycle() }
    }
    if (bitmap == null) {
        onDismiss()
        return
    }
    val imgW = bitmap.width.toFloat()
    val imgH = bitmap.height.toFloat()
    // Widest frame that still keeps the fixed phone aspect inside the image.
    // A landscape photo therefore gets a tall narrow strip, never a wide flat one.
    val maxWidth = minOf(1f, FRAME_ASPECT * imgH / imgW)

    // Frame state, in image fractions: width fraction plus center position.
    // The frame keeps a fixed phone aspect, so its height derives from width.
    val initial = WallpaperStore.crop.value
    val untouched = initial.left <= 0.001f && initial.right >= 0.999f &&
        initial.top <= 0.001f && initial.bottom >= 0.999f
    var widthFraction by remember(path) {
        mutableStateOf(
            if (untouched) maxWidth
            else initial.widthFraction.coerceIn(MIN_WIDTH_FRACTION, maxWidth)
        )
    }
    var centerX by remember(path) {
        mutableStateOf(if (untouched) 0.5f else (initial.left + initial.right) / 2f)
    }
    var centerY by remember(path) {
        mutableStateOf(if (untouched) 0.5f else (initial.top + initial.bottom) / 2f)
    }
    // Canvas size is needed to convert pixel gestures into image fractions.
    var canvasSize by remember { mutableStateOf(Size.Zero) }
    // Previous gesture centroid, so dragging moves the frame by its delta.
    var panAnchor by remember { mutableStateOf<Offset?>(null) }
    // The dialog window is framed between the status bar and the taskbar, yet
    // its content view is measured against the unclamped request, so the bottom
    // band would be hidden under the taskbar. Pad it away using the activity's
    // bottom navigation-bar inset (the taskbar counts as a navigation bar on
    // Android 12L+); it is zero on gesture navigation.
    val density = LocalDensity.current
    val bottomInsetPx = remember(context) { bottomNavInsetPx(context) }
    val bottomInsetDp = with(density) { bottomInsetPx.toDp() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .padding(bottom = bottomInsetDp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Crop wallpaper",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Drag to move the frame, pinch to resize it. " +
                        "Only the highlighted region stays visible.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val frameColor = MaterialTheme.colorScheme.primary
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(imgW, imgH, maxWidth) {
                                detectTransformGestures { centroid, _, zoom, _ ->
                                    // Image is drawn fitted; derive its display size.
                                    val cw = canvasSize.width
                                    val ch = canvasSize.height
                                    if (cw <= 0f || ch <= 0f) return@detectTransformGestures
                                    val dispW = minOf(cw, ch * imgW / imgH)
                                    val dispH = dispW * imgH / imgW
                                    if (dispW <= 0f || dispH <= 0f) return@detectTransformGestures
                                    val offX = (cw - dispW) / 2f
                                    val offY = (ch - dispH) / 2f
                                    val anchor = panAnchor ?: centroid
                                    // Movement of the gesture, in image fractions.
                                    val dx = (centroid.x - anchor.x) / dispW
                                    val dy = (centroid.y - anchor.y) / dispH
                                    panAnchor = centroid
                                    val newWidth = (widthFraction * zoom)
                                        .coerceIn(MIN_WIDTH_FRACTION, maxWidth)
                                    val newHeight = frameHeight(newWidth, imgW, imgH)
                                    widthFraction = newWidth
                                    centerX = (centerX + dx)
                                        .coerceIn(newWidth / 2f, 1f - newWidth / 2f)
                                    centerY = (centerY + dy)
                                        .coerceIn(newHeight / 2f, 1f - newHeight / 2f)
                                }
                            }
                    ) {
                        canvasSize = size
                        val dispW = minOf(size.width, size.height * imgW / imgH)
                        val dispH = dispW * imgH / imgW
                        val offX = (size.width - dispW) / 2f
                        val offY = (size.height - dispH) / 2f
                        drawImage(
                            bitmap.asImageBitmap(),
                            dstOffset = IntOffset(offX.toInt(), offY.toInt()),
                            dstSize = IntSize(dispW.toInt(), dispH.toInt())
                        )
                        // Height fraction implied by the fixed phone aspect.
                        val heightFraction = frameHeight(widthFraction, imgW, imgH)
                        // Frame rectangle in canvas coordinates.
                        val fx0 = offX + (centerX - widthFraction / 2f) * dispW
                        val fx1 = offX + (centerX + widthFraction / 2f) * dispW
                        val fy0 = offY + (centerY - heightFraction / 2f) * dispH
                        val fy1 = offY + (centerY + heightFraction / 2f) * dispH
                        // Dim everything outside the frame.
                        val dim = Color.Black.copy(alpha = 0.65f)
                        drawRect(color = dim, size = Size(size.width, fy0))
                        drawRect(
                            color = dim,
                            topLeft = Offset(0f, fy1),
                            size = Size(size.width, size.height - fy1)
                        )
                        drawRect(
                            color = dim,
                            topLeft = Offset(0f, fy0),
                            size = Size(fx0, fy1 - fy0)
                        )
                        drawRect(
                            color = dim,
                            topLeft = Offset(fx1, fy0),
                            size = Size(size.width - fx1, fy1 - fy0)
                        )
                        // Highlighted frame border.
                        drawRoundRect(
                            color = frameColor,
                            topLeft = Offset(fx0, fy0),
                            size = Size(fx1 - fx0, fy1 - fy0),
                            cornerRadius = CornerRadius(16.dp.toPx()),
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = {
                            val heightFraction = frameHeight(widthFraction, imgW, imgH)
                            WallpaperStore.setCrop(
                                context,
                                CropRect(
                                    left = centerX - widthFraction / 2f,
                                    top = centerY - heightFraction / 2f,
                                    right = centerX + widthFraction / 2f,
                                    bottom = centerY + heightFraction / 2f
                                ).normalized()
                            )
                            onSaved()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/**
 * Bottom navigation-bar inset of the hosting activity's window, in pixels.
 * The taskbar is reported as a navigation bar on Android 12L+, so this also
 * covers the taskbar band that would otherwise hide the dialog's bottom row.
 */
private fun bottomNavInsetPx(context: Context): Int {
    val window = (context as? Activity)?.window ?: return 0
    val decor = window.decorView ?: return 0
    val insets = decor.rootWindowInsets ?: return 0
    return insets.getInsets(WindowInsets.Type.navigationBars()).bottom
}

/** Decodes the wallpaper scaled to roughly screen size for editing. */
private fun decodeForEditor(path: String): Bitmap? {
    return runCatching {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options()
        var sample = 1
        while ((bounds.outWidth / (sample * 2)) >= 1440 || (bounds.outHeight / (sample * 2)) >= 2560) {
            sample *= 2
        }
        options.inSampleSize = sample
        BitmapFactory.decodeFile(path, options)
    }.getOrNull()
}