package com.example.data.local

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.engine.SoundCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

sealed interface AudioImportResult {
    data class Success(val savedPath: String, val displayName: String, val durationMs: Long) : AudioImportResult
    data class Failure(val reason: String) : AudioImportResult
}

/**
 * Safely imports user-chosen audio files obtained via zero-permission SAF OpenDocument
 * into app-private storage (filesDir/custom_sounds/), validating size, MIME/extension,
 * and decodability before committing so corrupt or oversized files never crash playback.
 */
object CustomAudioImporter {
    const val MAX_SFX_BYTES: Long = 5L * 1024L * 1024L // 5 MB
    const val MAX_AMBIENCE_BYTES: Long = 15L * 1024L * 1024L // 15 MB
    const val MAX_SFX_DURATION_MS: Long = 12_000L // 12 seconds
    const val MAX_AMBIENCE_DURATION_MS: Long = 180_000L // 3 minutes
    private const val DIR_NAME = "custom_sounds"

    private val ALLOWED_EXTENSIONS = setOf("wav", "ogg", "mp3", "m4a", "aac", "flac")

    fun maxBytesFor(cue: SoundCue): Long = if (cue.isLoopingBed) MAX_AMBIENCE_BYTES else MAX_SFX_BYTES
    fun maxDurationMsFor(cue: SoundCue): Long = if (cue.isLoopingBed) MAX_AMBIENCE_DURATION_MS else MAX_SFX_DURATION_MS

    fun validatePreCopy(
        displayName: String,
        mimeType: String?,
        reportedSizeBytes: Long?,
        cue: SoundCue
    ): String? {
        val ext = displayName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        val mimeOk = mimeType?.lowercase()?.startsWith("audio/") == true ||
            mimeType == "application/ogg"
        val extOk = ext in ALLOWED_EXTENSIONS
        if (!mimeOk && !extOk) {
            return "Unsupported format. Choose a WAV, OGG, MP3, M4A, AAC, or FLAC audio file."
        }
        val maxBytes = maxBytesFor(cue)
        if (reportedSizeBytes != null && reportedSizeBytes > maxBytes) {
            val maxMb = maxBytes / (1024L * 1024L)
            return "File is too large (max $maxMb MB for ${cue.displayLabel})."
        }
        if (reportedSizeBytes != null && reportedSizeBytes == 0L) {
            return "Selected file is empty."
        }
        return null
    }

    fun validateDecodedMetadata(
        copiedBytes: Long,
        durationMs: Long?,
        hasAudioTrack: Boolean,
        cue: SoundCue
    ): String? {
        if (copiedBytes <= 0L) return "Selected file is empty."
        val maxBytes = maxBytesFor(cue)
        if (copiedBytes > maxBytes) {
            val maxMb = maxBytes / (1024L * 1024L)
            return "File exceeds the $maxMb MB limit."
        }
        if (!hasAudioTrack) return "File does not contain a valid audio track."
        if (durationMs == null || durationMs <= 0L) return "Could not read audio duration — file may be corrupt."
        val maxDur = maxDurationMsFor(cue)
        if (durationMs > maxDur) {
            val maxSec = maxDur / 1000L
            return "Clip is too long (max ${maxSec}s for ${cue.displayLabel})."
        }
        return null
    }

    suspend fun importFromUri(
        context: Context,
        cue: SoundCue,
        uri: Uri,
        previousPath: String?
    ): AudioImportResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = "${cue.rawResName}.audio"
        var reportedSize: Long? = null

        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Throwable) {
            // Continue with MIME + streamed byte cap validation
        }

        val mimeType = try { resolver.getType(uri) } catch (_: Throwable) { null }
        validatePreCopy(displayName, mimeType, reportedSize, cue)?.let {
            return@withContext AudioImportResult.Failure(it)
        }

        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val ext = displayName.substringAfterLast('.', missingDelimiterValue = "audio")
            .lowercase()
            .takeIf { it in ALLOWED_EXTENSIONS } ?: "audio"
        val maxBytes = maxBytesFor(cue)
        val tmpFile = File(dir, "${cue.rawResName}_${System.currentTimeMillis()}.tmp")
        val finalFile = File(dir, "${cue.rawResName}.$ext")

        try {
            var totalBytes = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > maxBytes) {
                            tmpFile.delete()
                            val maxMb = maxBytes / (1024L * 1024L)
                            return@withContext AudioImportResult.Failure("File is too large (max $maxMb MB for ${cue.displayLabel}).")
                        }
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext AudioImportResult.Failure("Could not open the selected audio file.")

            // Verify the copied file actually decodes as valid audio
            val retriever = MediaMetadataRetriever()
            val durationMs: Long?
            val hasAudio: Boolean
            try {
                retriever.setDataSource(tmpFile.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            } catch (_: Throwable) {
                tmpFile.delete()
                return@withContext AudioImportResult.Failure("Invalid or unsupported audio file.")
            } finally {
                try { retriever.release() } catch (_: Throwable) {}
            }

            validateDecodedMetadata(totalBytes, durationMs, hasAudio, cue)?.let { err ->
                tmpFile.delete()
                return@withContext AudioImportResult.Failure(err)
            }

            // Atomically replace previous custom file for this cue
            if (previousPath != null && previousPath != finalFile.absolutePath) {
                try { File(previousPath).delete() } catch (_: Throwable) {}
            }
            if (finalFile.exists()) finalFile.delete()
            val committed = if (tmpFile.renameTo(finalFile)) finalFile else {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
                finalFile
            }
            AudioImportResult.Success(
                savedPath = committed.absolutePath,
                displayName = displayName,
                durationMs = durationMs ?: 0L
            )
        } catch (t: Throwable) {
            try { tmpFile.delete() } catch (_: Throwable) {}
            AudioImportResult.Failure("Failed to import audio: ${t.localizedMessage ?: "unknown error"}")
        }
    }

    fun deleteFileSafely(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val f = File(path)
            if (f.exists()) f.delete()
        } catch (_: Throwable) {}
    }

    fun deleteAllCustomFiles(context: Context) {
        try {
            val dir = File(context.filesDir, DIR_NAME)
            if (dir.isDirectory) {
                dir.listFiles()?.forEach { it.delete() }
            }
        } catch (_: Throwable) {}
    }
}
