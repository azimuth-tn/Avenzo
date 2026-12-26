package com.example.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.RecapPhotoTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure local image utilities for decoding gallery/camera photographs with EXIF orientation,
 * bounded memory usage, luminance estimation, and pixel-identical framing/crop math.
 */
object LocalPhotoDecoder {

    private const val CAMERA_DIR_NAME = "camera_captures"

    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, CAMERA_DIR_NAME).apply { mkdirs() }
        // Prune stale captures beyond the latest few
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.delete() }
        val file = File(dir, "workout_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun decodeOrientedBitmap(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 2160
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val orientation = try {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Throwable) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.preScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.preScale(-1f, 1f)
                }
            }

            if (matrix.isIdentity) {
                downscaleIfNeeded(raw, maxDimensionPx)
            } else {
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (rotated !== raw) raw.recycle()
                downscaleIfNeeded(rotated, maxDimensionPx)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var longest = max(width, height)
        while ((longest / 2) >= maxDim) {
            longest /= 2
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    /**
     * Computes exact crop + reposition matrix filling [targetWidth] x [targetHeight]
     * without leaving blank bars around the photo.
     */
    fun computePhotoCropDrawMatrix(
        photoWidth: Float,
        photoHeight: Float,
        targetWidth: Float,
        targetHeight: Float,
        transform: RecapPhotoTransform
    ): Matrix {
        val baseScale = max(targetWidth / photoWidth, targetHeight / photoHeight)
        val totalScale = baseScale * transform.scale.coerceIn(1f, 3.5f)
        val scaledW = photoWidth * totalScale
        val scaledH = photoHeight * totalScale

        val maxOffsetX = ((scaledW - targetWidth) / 2f).coerceAtLeast(0f)
        val maxOffsetY = ((scaledH - targetHeight) / 2f).coerceAtLeast(0f)

        val dx = (targetWidth - scaledW) / 2f + transform.offsetXFraction.coerceIn(-1f, 1f) * maxOffsetX
        val dy = (targetHeight - scaledH) / 2f + transform.offsetYFraction.coerceIn(-1f, 1f) * maxOffsetY

        return Matrix().apply {
            postScale(totalScale, totalScale)
            postTranslate(dx, dy)
        }
    }

    /**
     * Estimates perceived luminance [0f..1f] in top and bottom regions of the bitmap
     * so overlay scrims stay transparent on moody dark photos and deepen smoothly on bright photos.
     */
    fun estimateTopBottomLuminance(bitmap: Bitmap): Pair<Float, Float> {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val cols = 8
        val rowsPerBand = 4

        var topSum = 0f
        var topCount = 0
        for (r in 0 until rowsPerBand) {
            val y = ((r + 0.5f) / rowsPerBand.toFloat() * (h * 0.28f)).toInt().coerceIn(0, h - 1)
            for (c in 0 until cols) {
                val x = ((c + 0.5f) / cols.toFloat() * w).toInt().coerceIn(0, w - 1)
                topSum += pixelLuminance(bitmap.getPixel(x, y))
                topCount++
            }
        }

        var bottomSum = 0f
        var bottomCount = 0
        val bottomStart = (h * 0.65f).toInt().coerceIn(0, h - 1)
        val bottomSpan = (h - bottomStart).coerceAtLeast(1)
        for (r in 0 until rowsPerBand) {
            val y = (bottomStart + ((r + 0.5f) / rowsPerBand.toFloat() * bottomSpan)).toInt().coerceIn(0, h - 1)
            for (c in 0 until cols) {
                val x = ((c + 0.5f) / cols.toFloat() * w).toInt().coerceIn(0, w - 1)
                bottomSum += pixelLuminance(bitmap.getPixel(x, y))
                bottomCount++
            }
        }

        val topLum = if (topCount > 0) topSum / topCount else 0.5f
        val bottomLum = if (bottomCount > 0) bottomSum / bottomCount else 0.5f
        return topLum to bottomLum
    }

    /**
     * Samples perceived luminance [0f..1f] strictly within a normalized region of [bitmap]
     * so overlays (such as the AVENZO brand signature) adapt contrast directly to the pixels behind them.
     */
    fun sampleRegionLuminance(
        bitmap: Bitmap,
        centerXFrac: Float,
        centerYFrac: Float,
        halfWidthFrac: Float = 0.16f,
        halfHeightFrac: Float = 0.055f
    ): Float {
        if (bitmap.isRecycled) return 0.1f
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val left = ((centerXFrac - halfWidthFrac) * w).toInt().coerceIn(0, w - 1)
        val right = ((centerXFrac + halfWidthFrac) * w).toInt().coerceIn(left, w - 1)
        val top = ((centerYFrac - halfHeightFrac) * h).toInt().coerceIn(0, h - 1)
        val bottom = ((centerYFrac + halfHeightFrac) * h).toInt().coerceIn(top, h - 1)

        val xSteps = 7
        val ySteps = 5
        var sum = 0f
        var count = 0
        for (ry in 0 until ySteps) {
            val y = if (ySteps <= 1 || top == bottom) top else {
                (top + ((ry + 0.5f) / ySteps.toFloat()) * (bottom - top)).toInt().coerceIn(top, bottom)
            }
            for (rx in 0 until xSteps) {
                val x = if (xSteps <= 1 || left == right) left else {
                    (left + ((rx + 0.5f) / xSteps.toFloat()) * (right - left)).toInt().coerceIn(left, right)
                }
                sum += pixelLuminance(bitmap.getPixel(x, y))
                count++
            }
        }
        return if (count > 0) sum / count else 0.1f
    }

    internal fun pixelLuminance(color: Int): Float {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
    }
}
