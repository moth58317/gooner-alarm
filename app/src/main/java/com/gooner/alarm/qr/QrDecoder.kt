package com.gooner.alarm.qr

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

object QrDecoder {
    private val hints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    /** Decodes the Y (luminance) plane of a CameraX frame, rotating it upright first. */
    fun decode(image: ImageProxy): String? {
        return runCatching {
            val plane = image.planes[0]
            val buffer = plane.buffer.duplicate()
            val data = ByteArray(buffer.remaining())
            buffer.get(data)
            val width = image.width
            val height = image.height
            val rowStride = plane.rowStride
            if (rowStride <= 0 || data.size < rowStride * height || width <= 0 || height <= 0) return@runCatching null
            var source: LuminanceSource = PlanarYUVLuminanceSource(
                data, rowStride, height, 0, 0, width, height, false
            )
            if (source.isRotateSupported) {
                var rotations = ((image.imageInfo.rotationDegrees % 360) + 360) % 360 / 90
                while (rotations-- > 0) {
                    source = source.rotateCounterClockwise()
                }
            }
            decodeSource(source)
        }.getOrNull()
    }

    /** Decodes a picked image (gallery fallback for testing / unavailable camera). */
    fun decodeBitmap(bitmap: Bitmap): String? {
        return runCatching {
            val scaled = if (maxOf(bitmap.width, bitmap.height) > 1600) {
                val ratio = 1600f / maxOf(bitmap.width, bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val width = scaled.width
            val height = scaled.height
            val pixels = IntArray(width * height)
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            decodeSource(source) ?: decodeSource(source.invert())
        }.getOrNull()
    }

    private fun decodeSource(source: LuminanceSource): String? {
        val reader = MultiFormatReader()
        reader.setHints(hints)
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }
}
