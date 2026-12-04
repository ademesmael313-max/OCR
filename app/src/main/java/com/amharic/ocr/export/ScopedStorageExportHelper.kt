package com.amharic.ocr.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.amharic.ocr.model.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/**
 * Layer 3C: Modern Scoped Storage Saver & Share Sheet Dispatcher (API 29+)
 *
 * - Zero legacy `WRITE_EXTERNAL_STORAGE` or `MANAGE_EXTERNAL_STORAGE` permissions required.
 * - Saves exported `.docx` and `.pdf` books directly to `Downloads/AmharicOCR/` via `MediaStore.Downloads`
 *   with `IS_PENDING = 1 -> 0` atomic publication.
 * - Supports user-chosen custom SAF output destinations (`CreateDocument` URI).
 * - Launches Android's native Share Sheet via `FileProvider`.
 */
class ScopedStorageExportHelper(private val context: Context) {

    /**
     * Copies [exportedFile] into `Downloads/AmharicOCR/<displayName>` using `MediaStore.Downloads`.
     * Returns the public `content://` Uri of the saved file.
     */
    suspend fun saveToDownloadsFolder(
        exportedFile: File,
        displayName: String,
        format: ExportFormat
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, sanitizeFileName(displayName, format.extension))
            put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AmharicOCR")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val itemUri = resolver.insert(collection, contentValues)
            ?: throw IOException("Failed to create MediaStore Downloads entry.")

        try {
            resolver.openOutputStream(itemUri)?.use { output ->
                FileInputStream(exportedFile).use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IOException("Failed to open output stream for Downloads entry.")

            val publishValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)
            itemUri
        } catch (e: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw e
        }
    }

    /**
     * Copies [exportedFile] into a user-selected SAF destination URI (`ActivityResultContracts.CreateDocument`).
     */
    suspend fun copyToSafUri(exportedFile: File, destinationUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destinationUri)?.use { output ->
            FileInputStream(exportedFile).use { input ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IOException("Unable to write to the selected folder.")
    }

    /**
     * Builds and launches the Android Share Sheet (`ACTION_SEND`) for an exported `.docx` or `.pdf` file.
     */
    fun shareExportedFile(activityContext: Context, exportedFile: File, format: ExportFormat) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exportedFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, exportedFile.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${format.label}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(chooser)
    }

    fun sanitizeFileName(rawTitle: String, extension: String): String {
        val cleaned = rawTitle
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .ifBlank { "Amharic_Book_OCR" }
        return if (cleaned.endsWith(".$extension", ignoreCase = true)) {
            cleaned
        } else {
            "$cleaned.$extension"
        }
    }
}
