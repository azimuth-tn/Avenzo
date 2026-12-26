package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.domain.RecapPhotoTransform
import com.example.recap.LocalPhotoDecoder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhotoDecoderRobolectricTest {

    @Test
    fun `local photo decoder estimates luminance, decodes bitmap, and maps crop transform without gaps`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val brightBmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val darkBmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(10, 12, 16))
        }
        val (brightTop, brightBottom) = LocalPhotoDecoder.estimateTopBottomLuminance(brightBmp)
        val (darkTop, darkBottom) = LocalPhotoDecoder.estimateTopBottomLuminance(darkBmp)
        assertTrue(brightTop > 0.95f && brightBottom > 0.95f)
        assertTrue(darkTop < 0.08f && darkBottom < 0.08f)
        brightBmp.recycle()
        darkBmp.recycle()

        // Verify crop matrix covers the full 1080x1920 target viewport across scale & offsets
        val matrix = LocalPhotoDecoder.computePhotoCropDrawMatrix(
            photoWidth = 1600f,
            photoHeight = 1200f,
            targetWidth = 1080f,
            targetHeight = 1920f,
            transform = RecapPhotoTransform(scale = 1.6f, offsetXFraction = -1f, offsetYFraction = 1f)
        )
        val rect = RectF(0f, 0f, 1600f, 1200f)
        matrix.mapRect(rect)
        assertTrue(rect.left <= 0.1f && rect.top <= 0.1f)
        assertTrue(rect.right >= 1079.9f && rect.bottom >= 1919.9f)

        // Write temp JPEG and verify decodeOrientedBitmap handles real file URIs cleanly
        val tempFile = File(context.cacheDir, "photo_decoder_test.jpg")
        try {
            val src = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(37, 99, 235))
            }
            FileOutputStream(tempFile).use { out ->
                src.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            src.recycle()

            val decoded = LocalPhotoDecoder.decodeOrientedBitmap(context, Uri.fromFile(tempFile), maxDimensionPx = 200)
            assertNotNull(decoded)
            assertTrue(decoded!!.width <= 200 && decoded.height <= 200)
            decoded.recycle()

            assertNull(LocalPhotoDecoder.decodeOrientedBitmap(context, Uri.fromFile(File(context.cacheDir, "missing.jpg"))))
        } finally {
            tempFile.delete()
        }
    }
}
