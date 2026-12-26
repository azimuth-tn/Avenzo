package com.example.recap

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.domain.RecapFormat
import com.example.domain.WorkoutRecapData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

sealed interface SaveRecapResult {
    data class SavedToGallery(val uri: Uri, val displayLocation: String) : SaveRecapResult
    data object RequiresDocumentPicker : SaveRecapResult
    data class Failure(val message: String) : SaveRecapResult
}

object AvenzoRecapExporter {

    private const val CACHE_DIR_NAME = "shared_recaps"

    fun suggestedFileName(recap: WorkoutRecapData, format: RecapFormat): String {
        val cleanSlug = recap.programName
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "workout" }
        return "workout_${cleanSlug}_${format.fileSlug}.png"
    }

    suspend fun exportCacheFileUri(
        context: Context,
        bitmap: Bitmap,
        recap: WorkoutRecapData,
        format: RecapFormat
    ): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
        // Keep cache tidy by pruning older exported posters beyond latest few
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach { it.delete() }

        val file = File(dir, suggestedFileName(recap, format))
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                error("Could not encode PNG image.")
            }
            out.flush()
        }

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        recap: WorkoutRecapData,
        format: RecapFormat
    ): SaveRecapResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext SaveRecapResult.RequiresDocumentPicker
        }

        val fileName = suggestedFileName(recap, format)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Workouts")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val itemUri = resolver.insert(collection, values)
            ?: return@withContext SaveRecapResult.Failure("Unable to allocate gallery entry.")

        try {
            val stream: OutputStream = resolver.openOutputStream(itemUri)
                ?: return@withContext SaveRecapResult.Failure("Unable to open gallery output stream.")
            stream.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    error("PNG compression failed.")
                }
                out.flush()
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            SaveRecapResult.SavedToGallery(itemUri, "Pictures/Workouts")
        } catch (t: Throwable) {
            try {
                resolver.delete(itemUri, null, null)
            } catch (_: Exception) {
            }
            SaveRecapResult.Failure(t.message ?: "Could not save recap image.")
        }
    }

    suspend fun writeBitmapToUri(
        context: Context,
        bitmap: Bitmap,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(destinationUri)
                ?: error("Could not open selected destination.")
            stream.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    error("Could not write PNG image.")
                }
                out.flush()
            }
        }
    }

    fun buildNativeShareIntent(
        context: Context,
        imageUri: Uri,
        programName: String
    ): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            putExtra(Intent.EXTRA_SUBJECT, "$programName — Workout Recap")
            clipData = ClipData.newUri(context.contentResolver, "$programName Workout Recap", imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share $programName recap").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
