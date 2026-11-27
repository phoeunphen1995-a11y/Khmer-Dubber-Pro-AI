package com.example.pipeline

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.StagedVideoDraft
import com.example.data.model.UserSettings
import com.example.data.model.VideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object VideoInspector {
    // Support long videos up to 3 hours (chunked automatically for AI & streaming PCM mixing)
    const val MAX_DURATION_MS = 3 * 60 * 60 * 1000L

    sealed interface InspectResult {
        data class Valid(val draft: StagedVideoDraft) : InspectResult
        data class Invalid(val fileName: String, val reasonKhmer: String) : InspectResult
    }

    suspend fun inspectAndStage(
        context: Context,
        uri: Uri,
        settings: UserSettings
    ): InspectResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var fileName = "video_${System.currentTimeMillis()}.mp4"
        var fileSizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) {
                    cursor.getString(nameIndex)?.takeIf { it.isNotBlank() }?.let { fileName = it }
                }
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    fileSizeBytes = cursor.getLong(sizeIndex)
                }
            }
        }

        val mimeType = resolver.getType(uri)
        val format = VideoFormat.detect(mimeType, fileName)
            ?: return@withContext InspectResult.Invalid(
                fileName = fileName,
                reasonKhmer = "គាំទ្រតែឯកសារ MP4 និង MOV ប៉ុណ្ណោះ ($fileName)"
            )

        val stagingDir = File(context.filesDir, "staged_inputs").apply { mkdirs() }
        val ext = if (format == VideoFormat.MOV) "mov" else "mp4"
        val localInputFile = File(stagingDir, "${UUID.randomUUID()}.$ext")

        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(localInputFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: return@withContext InspectResult.Invalid(
                fileName = fileName,
                reasonKhmer = "មិនអាចអានឯកសារវីដេអូបានទេ ($fileName)"
            )

            if (fileSizeBytes <= 0L) {
                fileSizeBytes = localInputFile.length()
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(localInputFile.absolutePath)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
                val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)

                if (durationMs <= 0L) {
                    localInputFile.delete()
                    return@withContext InspectResult.Invalid(
                        fileName = fileName,
                        reasonKhmer = "ឯកសារវីដេអូមិនត្រឹមត្រូវ ឬខូច ($fileName)"
                    )
                }

                if (durationMs > MAX_DURATION_MS) {
                    localInputFile.delete()
                    return@withContext InspectResult.Invalid(
                        fileName = fileName,
                        reasonKhmer = "វីដេអូលើសពី ៣ ម៉ោង (${formatDuration(durationMs)})។"
                    )
                }

                if (hasAudio.equals("no", ignoreCase = true)) {
                    localInputFile.delete()
                    return@withContext InspectResult.Invalid(
                        fileName = fileName,
                        reasonKhmer = "វីដេអូនេះមិនមានសំឡេងនិយាយសម្រាប់បកប្រែទេ ($fileName)"
                    )
                }

                val thumbDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                val thumbFile = File(thumbDir, "${UUID.randomUUID()}.jpg")
                val frame = retriever.getFrameAtTime(
                    minOf(1_000_000L, durationMs * 500L),
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                var thumbPath: String? = null
                if (frame != null) {
                    val targetWidth = 480
                    val ratio = targetWidth.toFloat() / frame.width.coerceAtLeast(1)
                    val targetHeight = (frame.height * ratio).toInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(frame, targetWidth, targetHeight, true)
                    FileOutputStream(thumbFile).use { fos ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                    }
                    if (scaled !== frame) scaled.recycle()
                    frame.recycle()
                    thumbPath = thumbFile.absolutePath
                }

                InspectResult.Valid(
                    StagedVideoDraft(
                        uriString = Uri.fromFile(localInputFile).toString(),
                        fileName = fileName,
                        format = format,
                        durationMs = durationMs,
                        fileSizeBytes = fileSizeBytes,
                        width = width,
                        height = height,
                        thumbnailPath = thumbPath,
                        voiceGender = settings.defaultVoiceGender,
                        burnSubtitles = settings.burnSubtitles,
                        preserveBgm = settings.preserveBgm
                    )
                )
            } finally {
                retriever.release()
            }
        } catch (e: Exception) {
            localInputFile.delete()
            InspectResult.Invalid(
                fileName = fileName,
                reasonKhmer = e.localizedMessage ?: "បរាជ័យក្នុងការអានវីដេអូ ($fileName)"
            )
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val min = (totalSec % 3600L) / 60L
        val sec = totalSec % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, min, sec)
        } else {
            "%02d:%02d".format(min, sec)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return "%.1f MB".format(mb)
        val gb = mb / 1024.0
        return "%.2f GB".format(gb)
    }
}
