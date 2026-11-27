package com.example.pipeline

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.SubtitleSegment
import com.example.data.model.VoiceGender
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

class KhmerVoiceSynthesizer(private val context: Context) {

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(voiceGender: VoiceGender) = Firebase.ai.generativeModel(
        modelName = "gemini-3.1-flash-tts-preview",
        generationConfig = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice(voiceGender.geminiVoiceName))
        }
    )

    /**
     * Synthesizes Khmer AI voice per subtitle segment and mixes directly into a disk-backed WAV file
     * using RandomAccessFile so multi-hour videos require O(1) heap memory.
     */
    suspend fun synthesizeAllAndAssembleMasterAudio(
        segments: List<SubtitleSegment>,
        voiceGender: VoiceGender,
        totalDurationMs: Long,
        bgmWavFile: File?,
        preserveBgm: Boolean,
        voiceGain: Float,
        workDir: File,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val targetRate = 24000
        val totalSamples = ((totalDurationMs.coerceAtLeast(1000L) * targetRate) / 1000L)
        val totalDataBytes = totalSamples * 2L

        val masterWav = File(workDir, "master_khmer_mix.wav")
        initializeMasterWavOnDisk(
            masterWav = masterWav,
            targetRate = targetRate,
            totalDataBytes = totalDataBytes,
            bgmWavFile = if (preserveBgm) bgmWavFile else null
        )

        val segmentDir = File(workDir, "tts_segments").apply { mkdirs() }
        var geminiTtsAvailable = true
        var deviceTts: TextToSpeech? = null

        try {
            RandomAccessFile(masterWav, "rw").use { raf ->
                segments.forEachIndexed { index, segment ->
                    ensureActive()
                    val segWav = File(segmentDir, "seg_$index.wav")

                    var generated = false
                    if (geminiTtsAvailable) {
                        generated = try {
                            synthesizeWithGeminiTts(segment.khmerText, voiceGender, segWav)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Gemini TTS unavailable or failed for segment $index, trying Khmer TextToSpeech", e)
                            geminiTtsAvailable = false
                            false
                        }
                    }

                    if (!generated) {
                        if (deviceTts == null) {
                            deviceTts = initKhmerDeviceTts(voiceGender)
                        }
                        val tts = deviceTts
                        if (tts != null) {
                            generated = synthesizeWithDeviceTts(tts, segment.khmerText, segWav)
                        }
                    }

                    if (!generated || !segWav.exists() || segWav.length() <= 44L) {
                        throw IllegalStateException(
                            "មិនអាចបង្កើតសំឡេង AI ខ្មែរបានទេ។ សូមពិនិត្យសេវាកម្ម Gemini TTS ឬដំឡើងសំឡេង Khmer TTS លើឧបករណ៍។"
                        )
                    }

                    val segPcm = readWavMonoPcm(segWav, targetRate)
                    segWav.delete()

                    val startSample = ((segment.startMs * targetRate) / 1000L)
                        .coerceIn(0L, (totalSamples - 1L).coerceAtLeast(0L))
                    val nextStartMs = segments.getOrNull(index + 1)?.startMs ?: totalDurationMs
                    val maxSlotSamples = (((nextStartMs - segment.startMs).coerceAtLeast(600L) * targetRate) / 1000L)
                        .toInt()

                    val fittedPcm = if (segPcm.size > maxSlotSamples && maxSlotSamples > targetRate / 3) {
                        val minTargetLen = (segPcm.size / 1.35f).toInt().coerceAtLeast(maxSlotSamples)
                        val targetLen = minOf(segPcm.size, maxOf(maxSlotSamples, minTargetLen))
                        AudioExtractor.resampleLinear(segPcm, segPcm.size, targetLen)
                    } else {
                        segPcm
                    }

                    val availableSamples = (totalSamples - startSample).coerceAtMost(fittedPcm.size.toLong()).toInt()
                    if (availableSamples > 0) {
                        val byteOffset = 44L + startSample * 2L
                        val windowBytes = ByteArray(availableSamples * 2)
                        raf.seek(byteOffset)
                        raf.readFully(windowBytes)

                        val existingShorts = ShortArray(availableSamples)
                        ByteBuffer.wrap(windowBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(existingShorts)

                        for (i in 0 until availableSamples) {
                            val mixed = existingShorts[i] * 0.55f + fittedPcm[i] * voiceGain
                            existingShorts[i] = mixed.toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort()
                        }

                        ByteBuffer.wrap(windowBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(existingShorts)
                        raf.seek(byteOffset)
                        raf.write(windowBytes)
                    }

                    onProgress(((index + 1).toFloat() / segments.size.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
        } finally {
            deviceTts?.stop()
            deviceTts?.shutdown()
            runCatching { segmentDir.deleteRecursively() }
        }

        masterWav
    }

    private fun initializeMasterWavOnDisk(
        masterWav: File,
        targetRate: Int,
        totalDataBytes: Long,
        bgmWavFile: File?
    ) {
        val header = AudioExtractor.buildWavHeader(totalDataBytes, targetRate, channels = 1)
        BufferedOutputStream(FileOutputStream(masterWav), 64 * 1024).use { bos ->
            bos.write(header)
            var written = 0L

            if (bgmWavFile != null && bgmWavFile.exists() && bgmWavFile.length() > 44L) {
                FileInputStream(bgmWavFile).use { fis ->
                    // Skip 44-byte WAV header
                    var skipped = 0L
                    while (skipped < 44L) {
                        val s = fis.skip(44L - skipped)
                        if (s <= 0L) break
                        skipped += s
                    }
                    val buf = ByteArray(64 * 1024)
                    while (written < totalDataBytes) {
                        val toRead = minOf(buf.size.toLong(), totalDataBytes - written).toInt()
                        val read = fis.read(buf, 0, toRead)
                        if (read <= 0) break
                        bos.write(buf, 0, read)
                        written += read
                    }
                }
            }

            if (written < totalDataBytes) {
                val zeroBuf = ByteArray(64 * 1024)
                while (written < totalDataBytes) {
                    val chunk = minOf(zeroBuf.size.toLong(), totalDataBytes - written).toInt()
                    bos.write(zeroBuf, 0, chunk)
                    written += chunk
                }
            }
        }
    }

    private suspend fun synthesizeWithGeminiTts(
        khmerText: String,
        voiceGender: VoiceGender,
        outputWav: File
    ): Boolean {
        val model = createTtsModel(voiceGender)
        val prompt = "Read this Khmer text aloud naturally with clear Cambodian pronunciation, without adding extra words: $khmerText"

        val response = try {
            withTimeout(45_000L) {
                model.generateContent(prompt)
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("ការបង្កើតសំឡេង AI ខ្មែរផុតកំណត់ពេល។", e)
        }

        val audioPart = response.candidates
            .firstOrNull()
            ?.content
            ?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull { it.mimeType.startsWith("audio/") }
            ?: return false

        val bytes = audioPart.inlineData
        if (bytes.isEmpty()) return false

        val mime = audioPart.mimeType.lowercase()
        when {
            mime.contains("wav") -> outputWav.writeBytes(bytes)
            mime.contains("pcm") || mime.contains("l16") -> {
                val sampleRate = extractRateFromMime(mime) ?: 24000
                val sampleCount = bytes.size / 2
                val shorts = ShortArray(sampleCount)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                AudioExtractor.writeWavFile(outputWav, shorts, sampleRate, channels = 1)
            }
            else -> {
                val tempExt = if (mime.contains("mp3") || mime.contains("mpeg")) "mp3" else "m4a"
                val tempFile = File(outputWav.parentFile, "raw_${UUID.randomUUID()}.$tempExt")
                tempFile.writeBytes(bytes)
                val decoded = AudioExtractor.extractBackgroundMusicWav(
                    context = context,
                    sourceUri = android.net.Uri.fromFile(tempFile),
                    outputWavFile = outputWav,
                    targetSampleRate = 24000,
                    bgmGain = 1.0f
                )
                tempFile.delete()
                return decoded
            }
        }
        return outputWav.exists() && outputWav.length() > 44L
    }

    private fun extractRateFromMime(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private suspend fun initKhmerDeviceTts(voiceGender: VoiceGender): TextToSpeech? =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                var ttsRef: TextToSpeech? = null
                ttsRef = TextToSpeech(context.applicationContext) { status ->
                    if (!cont.isActive) return@TextToSpeech
                    val tts = ttsRef
                    if (status == TextToSpeech.SUCCESS && tts != null) {
                        val khmerLocale = Locale("km", "KH")
                        val langResult = tts.setLanguage(khmerLocale)
                        if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                            langResult == TextToSpeech.LANG_NOT_SUPPORTED
                        ) {
                            tts.shutdown()
                            cont.resume(null)
                        } else {
                            tts.setPitch(voiceGender.pitchMultiplier)
                            tts.setSpeechRate(1.0f)
                            cont.resume(tts)
                        }
                    } else {
                        tts?.shutdown()
                        cont.resume(null)
                    }
                }
                cont.invokeOnCancellation {
                    ttsRef?.shutdown()
                }
            }
        }

    private suspend fun synthesizeWithDeviceTts(
        tts: TextToSpeech,
        text: String,
        outputWav: File
    ): Boolean = suspendCancellableCoroutine { cont ->
        val utteranceId = UUID.randomUUID().toString()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(outputWav.exists() && outputWav.length() > 44L)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(false)
                }
            }

            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(false)
                }
            }
        })
        val res = tts.synthesizeToFile(text, null, outputWav, utteranceId)
        if (res != TextToSpeech.SUCCESS && cont.isActive) {
            cont.resume(false)
        }
    }

    private fun readWavMonoPcm(wavFile: File, targetRate: Int): ShortArray {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return ShortArray(0)
        val header = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        val channels = header.getShort(22).toInt().coerceAtLeast(1)
        val srcRate = header.getInt(24).coerceAtLeast(8000)

        var dataOffset = 12
        var dataSize = bytes.size - 44
        while (dataOffset + 8 <= bytes.size) {
            val chunkId = String(bytes, dataOffset, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(bytes, dataOffset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (chunkId == "data") {
                dataOffset += 8
                dataSize = chunkSize.coerceAtMost(bytes.size - dataOffset)
                break
            }
            dataOffset += 8 + chunkSize.coerceAtLeast(0)
        }
        if (dataOffset >= bytes.size || dataSize <= 0) return ShortArray(0)

        val totalShorts = dataSize / 2
        val rawShorts = ShortArray(totalShorts)
        ByteBuffer.wrap(bytes, dataOffset, totalShorts * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rawShorts)

        val mono = if (channels == 1) {
            rawShorts
        } else {
            ShortArray(totalShorts / channels) { i ->
                var sum = 0
                for (c in 0 until channels) sum += rawShorts[i * channels + c]
                (sum / channels).toShort()
            }
        }
        return AudioExtractor.resampleLinear(mono, srcRate, targetRate)
    }

    companion object {
        private const val TAG = "KhmerVoiceSynthesizer"
    }
}
