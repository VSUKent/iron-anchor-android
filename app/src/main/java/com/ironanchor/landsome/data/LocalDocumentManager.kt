package com.ironanchor.landsome.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ImportedDocumentResult(
    val localPath: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

sealed class DocumentImportOutcome {
    data class Success(val document: ImportedDocumentResult) : DocumentImportOutcome()
    data class Error(val message: String) : DocumentImportOutcome()
}

/**
 * Imports supporting verification documents (PDF, JPEG, PNG up to 20 MB) into a
 * private, backup-excluded internal directory ready for upload to Supabase `listing-documents`.
 */
object LocalDocumentManager {
    private const val MAX_BYTES = 20L * 1024L * 1024L // 20 MB (matches Supabase bucket limit)
    private val ALLOWED_MIME_TYPES = mapOf(
        "application/pdf" to "pdf",
        "image/jpeg" to "jpg",
        "image/jpg" to "jpg",
        "image/png" to "png",
    )

    suspend fun importDocumentUri(context: Context, uri: Uri): DocumentImportOutcome =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val rawMime = resolver.getType(uri)?.lowercase()?.trim().orEmpty()
            val displayName = resolveDisplayName(context, uri)
            val extFromName = displayName.substringAfterLast('.', "").lowercase()
            val (mimeType, ext) = when {
                rawMime in ALLOWED_MIME_TYPES -> rawMime to ALLOWED_MIME_TYPES.getValue(rawMime)
                extFromName == "pdf" -> "application/pdf" to "pdf"
                extFromName == "jpg" || extFromName == "jpeg" -> "image/jpeg" to "jpg"
                extFromName == "png" -> "image/png" to "png"
                else -> return@withContext DocumentImportOutcome.Error(
                    "Only PDF, JPEG, or PNG documents are accepted for verification.",
                )
            }

            val outDir = File(context.filesDir, "listing_documents").apply { mkdirs() }
            val target = File(outDir, "doc_${UUID.randomUUID()}.$ext")
            try {
                var totalBytes = 0L
                val stream = resolver.openInputStream(uri)
                    ?: return@withContext DocumentImportOutcome.Error("Could not open the selected document.")
                stream.use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_BYTES) {
                                target.delete()
                                return@withContext DocumentImportOutcome.Error(
                                    "Document exceeds the 20 MB limit. Please upload a smaller PDF or image.",
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (totalBytes == 0L) {
                    target.delete()
                    return@withContext DocumentImportOutcome.Error("The selected document is empty.")
                }
                DocumentImportOutcome.Success(
                    ImportedDocumentResult(
                        localPath = target.absolutePath,
                        displayName = displayName.ifBlank { "document.$ext" },
                        mimeType = mimeType,
                        sizeBytes = totalBytes,
                    ),
                )
            } catch (_: Exception) {
                target.delete()
                DocumentImportOutcome.Error("Failed to read the selected document. Please try again.")
            }
        }

    fun deleteDocumentFile(path: String?) {
        if (path.isNullOrBlank()) return
        if (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)) return
        runCatching { File(path).takeIf(File::exists)?.delete() }
    }

    fun mimeTypeForPath(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        else -> "image/jpeg"
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx).orEmpty()
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: ""
    }
}
