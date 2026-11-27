package com.example.pipeline

import android.util.Log
import com.example.data.model.SpeechTranslationResult
import com.example.data.model.SubtitleSegment
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class GeminiSpeechTranslator {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val resultAdapter = moshi.adapter(SpeechTranslationResult::class.java)

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguageCode" to Schema.string(
                description = "ISO-639-1 language code of the primary spoken language in the audio, e.g. en, th, zh, vi, ja, ko, fr."
            ),
            "detectedLanguageKhmer" to Schema.string(
                description = "Name of the detected spoken language written in natural Khmer, e.g. ភាសាអង់គ្លេស, ភាសាថៃ, ភាសាចិន."
            ),
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Segment start time in milliseconds from the beginning of this audio clip."),
                        "endMs" to Schema.integer(description = "Segment end time in milliseconds from the beginning of this audio clip."),
                        "originalText" to Schema.string(description = "Exact transcription in the original spoken language."),
                        "khmerText" to Schema.string(description = "Natural, idiomatic Khmer translation suitable for voiceover dubbing and subtitles.")
                    )
                ),
                description = "Chronological list of spoken dialogue segments with accurate timestamps and natural Khmer translations."
            )
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationSchema
                temperature = 0.2f
            }
        )
    }

    suspend fun transcribeAndTranslateChunks(
        chunks: List<AudioExtractor.AudioChunk>,
        totalVideoDurationMs: Long,
        onChunkProgress: (completedChunks: Int, totalChunks: Int) -> Unit
    ): SpeechTranslationResult = withContext(Dispatchers.IO) {
        val allSegments = mutableListOf<SubtitleSegment>()
        var primaryLangCode = ""
        var primaryLangKhmer = ""

        chunks.forEachIndexed { index, chunk ->
            ensureActive()
            val chunkDurationMs = (chunk.endMs - chunk.startMs).coerceAtLeast(1000L)
            val audioBytes = chunk.file.readBytes()
            if (audioBytes.isEmpty()) return@forEachIndexed

            val prompt = """
                Listen carefully to this audio clip (part ${index + 1} of ${chunks.size}, clip duration: $chunkDurationMs ms).
                1. Automatically detect the spoken language(s) (e.g. English, Thai, Chinese, Vietnamese, Korean, Japanese, French).
                2. Transcribe every spoken sentence or phrase accurately with synchronized timestamps (startMs, endMs) relative to the start of THIS clip within [0, $chunkDurationMs].
                3. Translate each segment into natural, fluent, conversational Khmer (ភាសាខ្មែរ) suitable for professional video dubbing and readable on-screen subtitles.
                4. Keep each Khmer subtitle segment concise enough to match the spoken timing window naturally.
                5. Ignore pure background music or silence; only include spoken dialogue segments.
                If this clip has no speech, return an empty segments array.
            """.trimIndent()

            val parsed = try {
                val response = withTimeout(60_000L) {
                    model.generateContent(
                        content {
                            inlineData(audioBytes, chunk.mimeType)
                            text(prompt)
                        }
                    )
                }
                val json = response.text
                    ?: throw IllegalStateException("ម៉ាស៊ីន AI មិនបានឆ្លើយតបទិន្នន័យបកប្រែទេ។")
                resultAdapter.fromJson(json)
                    ?: throw IllegalStateException("មិនអាចអានលទ្ធផលបកប្រែពី AI បានទេ។")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini chunk ${index + 1} timed out", e)
                throw IllegalStateException(
                    "ការវិភាគ និងបកប្រែផ្នែកទី ${index + 1}/${chunks.size} បានផុតកំណត់ពេល (60 វិនាទី)។ សូមព្យាយាមម្តងទៀត។",
                    e
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini speech translation failed on chunk ${index + 1}", e)
                throw IllegalStateException(
                    e.localizedMessage ?: "ការបកប្រែសំឡេង AI បរាជ័យ។ សូមពិនិត្យអ៊ីនធឺណិត ឬ Firebase App Check។",
                    e
                )
            }

            if (primaryLangKhmer.isBlank() && parsed.detectedLanguageKhmer.isNotBlank() && parsed.segments.isNotEmpty()) {
                primaryLangCode = parsed.detectedLanguageCode
                primaryLangKhmer = parsed.detectedLanguageKhmer
            }

            parsed.segments
                .filter { it.khmerText.isNotBlank() && it.endMs > it.startMs }
                .forEach { seg ->
                    val globalStart = (chunk.startMs + seg.startMs.coerceIn(0L, chunkDurationMs))
                        .coerceIn(0L, totalVideoDurationMs)
                    val globalEnd = (chunk.startMs + seg.endMs.coerceIn(0L, chunkDurationMs))
                        .coerceIn(globalStart + 300L, totalVideoDurationMs.coerceAtLeast(globalStart + 300L))
                    allSegments.add(
                        SubtitleSegment(
                            startMs = globalStart,
                            endMs = globalEnd,
                            originalText = seg.originalText.trim(),
                            khmerText = seg.khmerText.trim()
                        )
                    )
                }

            onChunkProgress(index + 1, chunks.size)
        }

        val sorted = allSegments.sortedBy { it.startMs }
        if (sorted.isEmpty()) {
            throw IllegalStateException("រកមិនឃើញពាក្យសម្តីនិយាយនៅក្នុងវីដេអូនេះទេ។")
        }

        SpeechTranslationResult(
            detectedLanguageCode = primaryLangCode.ifBlank { "auto" },
            detectedLanguageKhmer = primaryLangKhmer.ifBlank { "ពហុភាសា" },
            segments = sorted
        )
    }

    companion object {
        private const val TAG = "GeminiSpeechTranslator"
    }
}
