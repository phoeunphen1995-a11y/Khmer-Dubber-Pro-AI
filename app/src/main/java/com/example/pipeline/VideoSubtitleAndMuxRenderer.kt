package com.example.pipeline

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.R
import com.example.data.model.SubtitleSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object VideoSubtitleAndMuxRenderer {

    fun writeSrtFile(segments: List<SubtitleSegment>, srtFile: File) {
        val sb = StringBuilder()
        segments.forEachIndexed { index, seg ->
            sb.append(index + 1).append('\n')
            sb.append(formatSrtTime(seg.startMs))
                .append(" --> ")
                .append(formatSrtTime(seg.endMs))
                .append('\n')
            sb.append(seg.khmerText.trim()).append("\n\n")
        }
        srtFile.writeText(sb.toString(), Charsets.UTF_8)
    }

    private fun formatSrtTime(ms: Long): String {
        val totalMs = ms.coerceAtLeast(0L)
        val hours = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1000L
        val millis = totalMs % 1000L
        return "%02d:%02d:%02d,%03d".format(hours, mins, secs, millis)
    }

    @OptIn(UnstableApi::class)
    suspend fun renderTranslatedMp4(
        context: Context,
        sourceVideoUri: Uri,
        masterAudioWav: File,
        segments: List<SubtitleSegment>,
        videoWidth: Int,
        videoHeight: Int,
        burnSubtitles: Boolean,
        subtitleFontSizeSp: Float,
        outputMp4File: File,
        onProgress: (Float) -> Unit
    ) {
        if (outputMp4File.exists()) outputMp4File.delete()
        outputMp4File.parentFile?.mkdirs()

        val khmerTypeface = ResourcesCompat.getFont(context, R.font.noto_sans_khmer) ?: Typeface.DEFAULT

        val videoEffects = mutableListOf<Effect>()
        if (burnSubtitles && segments.isNotEmpty()) {
            val subtitleOverlay = KhmerSubtitleBitmapOverlay(
                segments = segments,
                typeface = khmerTypeface,
                targetWidth = videoWidth.coerceIn(480, 1920),
                fontSizeSp = subtitleFontSizeSp
            )
            videoEffects.add(OverlayEffect(listOf(subtitleOverlay)))
        }

        val videoItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceVideoUri))
            .setRemoveAudio(true)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(masterAudioWav)))
            .setRemoveVideo(true)
            .build()

        val videoSequence = EditedMediaItemSequence.withVideoFrom(listOf(videoItem))
        val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(audioItem))
        val composition = Composition.Builder(videoSequence, audioSequence).build()

        withContext(Dispatchers.Main) {
            val mainHandler = Handler(Looper.getMainLooper())
            var activeTransformer: Transformer? = null
            var isDone = false

            try {
                suspendCancellableCoroutine { cont ->
                    val transformer = Transformer.Builder(context)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                isDone = true
                                if (cont.isActive) cont.resume(Unit)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                isDone = true
                                if (cont.isActive) {
                                    cont.resumeWithException(
                                        IllegalStateException(
                                            "បរាជ័យក្នុងការបង្កើតវីដេអូ MP4៖ ${exportException.localizedMessage ?: exportException.errorCodeName}",
                                            exportException
                                        )
                                    )
                                }
                            }
                        })
                        .build()

                    activeTransformer = transformer
                    transformer.start(composition, outputMp4File.absolutePath)

                    val progressHolder = ProgressHolder()
                    val poller = object : Runnable {
                        override fun run() {
                            if (isDone || !cont.isActive) return
                            val state = transformer.getProgress(progressHolder)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                            }
                            mainHandler.postDelayed(this, 250L)
                        }
                    }
                    mainHandler.postDelayed(poller, 250L)

                    cont.invokeOnCancellation {
                        isDone = true
                        mainHandler.removeCallbacks(poller)
                        transformer.cancel()
                        outputMp4File.delete()
                    }
                }
            } finally {
                isDone = true
                activeTransformer = null
            }
        }
    }

    suspend fun saveToDeviceDownloadsOrMovies(
        context: Context,
        localMp4File: File,
        displayTitle: String
    ): Uri = withContext(Dispatchers.IO) {
        if (!localMp4File.exists() || localMp4File.length() == 0L) {
            throw IllegalStateException("រកមិនឃើញឯកសារវីដេអូ MP4 ដែលបានបកប្រែទេ។")
        }

        val cleanName = displayTitle
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_\\-\\u1780-\\u17FF ]"), "_")
            .trim()
            .ifBlank { "khmer_translated" } + "_khmer.mp4"

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, cleanName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/KhmerAITranslator")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("មិនអាចរក្សាទុកវីដេអូទៅក្នុងឧបករណ៍បានទេ។")

        try {
            resolver.openOutputStream(itemUri)?.use { outStream ->
                FileInputStream(localMp4File).use { inStream ->
                    inStream.copyTo(outStream)
                }
            } ?: throw IllegalStateException("មិនអាចសរសេរឯកសារ MP4 បានទេ។")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val updateValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, updateValues, null, null)
            }
            itemUri
        } catch (e: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw e
        }
    }

    @OptIn(UnstableApi::class)
    private class KhmerSubtitleBitmapOverlay(
        private val segments: List<SubtitleSegment>,
        private val typeface: Typeface,
        targetWidth: Int,
        fontSizeSp: Float
    ) : BitmapOverlay() {

        private val canvasWidth = targetWidth.coerceAtLeast(640)
        private val canvasHeight = (canvasWidth * 0.24f).toInt().coerceAtLeast(150)
        private val bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private var lastRenderedText: String? = null

        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (canvasWidth / 28f) * (fontSizeSp / 20f)
            this.typeface = typeface
            setShadowLayer(4f, 0f, 2f, Color.BLACK)
        }

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 8, 12, 22)
        }

        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 245, 184, 65) // Subtle Khmer Gold border
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        private val overlaySettings = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(0f, -1f)
            .setBackgroundFrameAnchor(0f, -0.84f)
            .build()

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = overlaySettings

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val ms = presentationTimeUs / 1000L
            val activeText = findActiveSubtitle(ms)

            if (activeText != lastRenderedText) {
                lastRenderedText = activeText
                bitmap.eraseColor(Color.TRANSPARENT)

                if (activeText.isNotBlank()) {
                    val horizontalPadding = (canvasWidth * 0.08f).toInt()
                    val textMaxWidth = (canvasWidth - horizontalPadding * 2).coerceAtLeast(200)
                    val layout = StaticLayout.Builder
                        .obtain(activeText, 0, activeText.length, textPaint, textMaxWidth)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setLineSpacing(4f, 1.15f)
                        .setMaxLines(3)
                        .build()

                    val maxLineWidth = (0 until layout.lineCount)
                        .maxOfOrNull { layout.getLineWidth(it) }
                        ?.coerceAtLeast(120f) ?: 120f

                    val boxPadX = 28f
                    val boxPadY = 14f
                    val boxLeft = (canvasWidth - maxLineWidth) / 2f - boxPadX
                    val boxRight = (canvasWidth + maxLineWidth) / 2f + boxPadX
                    val boxBottom = canvasHeight - 12f
                    val boxTop = (boxBottom - layout.height - boxPadY * 2).coerceAtLeast(4f)
                    val rect = RectF(boxLeft, boxTop, boxRight, boxBottom)

                    canvas.drawRoundRect(rect, 18f, 18f, bgPaint)
                    canvas.drawRoundRect(rect, 18f, 18f, borderPaint)

                    canvas.save()
                    canvas.translate((canvasWidth - textMaxWidth) / 2f, boxTop + boxPadY)
                    layout.draw(canvas)
                    canvas.restore()
                }
            }
            return bitmap
        }

        private fun findActiveSubtitle(ms: Long): String {
            if (segments.isEmpty()) return ""
            var low = 0
            var high = segments.lastIndex
            while (low <= high) {
                val mid = (low + high) ushr 1
                val seg = segments[mid]
                when {
                    ms < seg.startMs -> high = mid - 1
                    ms > seg.endMs -> low = mid + 1
                    else -> return seg.khmerText
                }
            }
            return ""
        }
    }
}
