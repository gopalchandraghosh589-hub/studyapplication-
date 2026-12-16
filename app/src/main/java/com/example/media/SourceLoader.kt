package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.SourceKind
import com.example.data.model.StudySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

object SourceLoader {

    private const val MAX_INLINE_BYTES = 15L * 1024L * 1024L // Stay safely under Gemini's 20MB inline limit
    private const val MAX_IMAGE_DIM = 1600
    private const val MAX_TEXT_CHARS = 120_000

    suspend fun loadFromUri(context: Context, uri: Uri): Result<StudySource> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "Attached Source"
            var reportedSize = -1L

            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: displayName
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }

            val rawMime = resolver.getType(uri) ?: inferMimeFromName(displayName)
            val mimeType = rawMime.lowercase()
            val kind = classifyKind(mimeType, displayName)

            if (reportedSize > MAX_INLINE_BYTES && kind != SourceKind.IMAGE && kind != SourceKind.TEXT_DOCUMENT) {
                error("File exceeds 15 MB limit. Please select a smaller source or paste key notes.")
            }

            if (kind == SourceKind.TEXT_DOCUMENT) {
                val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected document.")
                val text = String(rawBytes, StandardCharsets.UTF_8).take(MAX_TEXT_CHARS)
                require(text.isNotBlank()) { "The selected text document is empty." }
                return@runCatching StudySource(
                    displayName = displayName,
                    mimeType = "text/plain",
                    kind = SourceKind.TEXT_DOCUMENT,
                    sizeBytes = rawBytes.size.toLong(),
                    uriString = uri.toString(),
                    textContent = text
                )
            }

            if (kind == SourceKind.IMAGE) {
                val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected image.")
                val optimizedBytes = optimizeImageBytes(rawBytes)
                require(optimizedBytes.size <= MAX_INLINE_BYTES) {
                    "Image is too large even after compression."
                }
                return@runCatching StudySource(
                    displayName = displayName,
                    mimeType = "image/jpeg",
                    kind = SourceKind.IMAGE,
                    sizeBytes = optimizedBytes.size.toLong(),
                    uriString = uri.toString(),
                    inlineBytes = optimizedBytes
                )
            }

            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_INLINE_BYTES) {
                        error("File exceeds the 15 MB inline attachment limit.")
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: error("Could not open selected file.")

            require(bytes.isNotEmpty()) { "Selected file is empty." }

            StudySource(
                displayName = displayName,
                mimeType = mimeType,
                kind = kind,
                sizeBytes = bytes.size.toLong(),
                uriString = uri.toString(),
                inlineBytes = bytes
            )
        }
    }

    fun fromPastedNotes(title: String, notes: String): StudySource {
        val cleanNotes = notes.trim().take(MAX_TEXT_CHARS)
        val cleanTitle = title.trim().ifBlank { "Study Notes" }.take(80)
        return StudySource(
            displayName = cleanTitle,
            mimeType = "text/plain",
            kind = SourceKind.PASTED_NOTES,
            sizeBytes = cleanNotes.toByteArray(StandardCharsets.UTF_8).size.toLong(),
            textContent = cleanNotes
        )
    }

    private fun optimizeImageBytes(rawBytes: ByteArray): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return rawBytes

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > MAX_IMAGE_DIM || bounds.outHeight / sampleSize > MAX_IMAGE_DIM) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return rawBytes
        return try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun classifyKind(mimeType: String, fileName: String): SourceKind {
        val lowerName = fileName.lowercase()
        return when {
            mimeType == "application/pdf" || lowerName.endsWith(".pdf") -> SourceKind.PDF
            mimeType.startsWith("image/") -> SourceKind.IMAGE
            mimeType.startsWith("audio/") -> SourceKind.AUDIO
            mimeType.startsWith("video/") -> SourceKind.VIDEO
            mimeType.startsWith("text/") ||
                mimeType == "application/json" ||
                lowerName.endsWith(".txt") ||
                lowerName.endsWith(".md") ||
                lowerName.endsWith(".csv") -> SourceKind.TEXT_DOCUMENT
            else -> SourceKind.PDF
        }
    }

    private fun inferMimeFromName(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".csv") -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}
