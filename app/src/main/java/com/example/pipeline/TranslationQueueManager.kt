package com.example.pipeline

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.local.SettingsRepository
import com.example.data.local.VideoJobDao
import com.example.data.local.VideoJobEntity
import com.example.data.model.StagedVideoDraft
import com.example.data.model.SubtitleSegment
import com.example.data.model.VideoProcessingStatus
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Orchestrates concurrent video translation jobs:
 * - Runs up to 2 videos simultaneously via Semaphore(2).
 * - Supports short and long videos (up to 3 hours) via chunked AI audio translation & streaming WAV mixing.
 * - Supports live progress, cancellation, and retry without simulating success.
 */
class TranslationQueueManager(
    private val context: Context,
    private val jobDao: VideoJobDao,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencySemaphore = Semaphore(permits = 2)
    private val activeJobMap = ConcurrentHashMap<String, Job>()
    private val scheduleMutex = Mutex()

    private val speechTranslator = GeminiSpeechTranslator()
    private val voiceSynthesizer = KhmerVoiceSynthesizer(context)
    private val serverBackendClient = ServerBackendClient()

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val segmentsAdapter = moshi.adapter<List<SubtitleSegment>>(
        Types.newParameterizedType(List::class.java, SubtitleSegment::class.java)
    )

    init {
        scope.launch {
            recoverInterruptedJobs()
        }
    }

    private suspend fun recoverInterruptedJobs() {
        val pending = jobDao.getPendingOrActiveJobs()
        for (job in pending) {
            if (job.parsedStatus.isActive) {
                jobDao.updateProgress(
                    id = job.id,
                    status = VideoProcessingStatus.QUEUED.name,
                    progress = 0f,
                    stageMessage = VideoProcessingStatus.QUEUED.khmerLabel,
                    errorMessage = null
                )
            }
        }
        dispatchQueuedJobs()
    }

    suspend fun enqueueDrafts(drafts: List<StagedVideoDraft>) {
        if (drafts.isEmpty()) return
        val settings = settingsRepository.settingsFlow.first()
        val entities = drafts.map { draft ->
            VideoJobEntity(
                id = UUID.randomUUID().toString(),
                sourceUri = draft.uriString,
                fileName = draft.fileName,
                format = draft.format.label,
                durationMs = draft.durationMs,
                fileSizeBytes = draft.fileSizeBytes,
                width = draft.width,
                height = draft.height,
                thumbnailPath = draft.thumbnailPath,
                voiceGenderId = draft.voiceGender.id,
                burnSubtitles = draft.burnSubtitles,
                preserveBgm = draft.preserveBgm,
                bgmVolume = settings.bgmVolume,
                status = VideoProcessingStatus.QUEUED.name,
                progress = 0f,
                stageMessage = VideoProcessingStatus.QUEUED.khmerLabel,
                detectedLanguage = null,
                segmentsJson = null,
                outputVideoPath = null,
                outputSrtPath = null
            )
        }
        jobDao.upsertJobs(entities)
        dispatchQueuedJobs()
    }

    suspend fun retryJob(jobId: String) {
        jobDao.getJobById(jobId) ?: return
        jobDao.updateProgress(
            id = jobId,
            status = VideoProcessingStatus.QUEUED.name,
            progress = 0f,
            stageMessage = VideoProcessingStatus.QUEUED.khmerLabel,
            errorMessage = null
        )
        dispatchQueuedJobs()
    }

    suspend fun cancelJob(jobId: String) {
        activeJobMap.remove(jobId)?.cancel()
        jobDao.updateProgress(
            id = jobId,
            status = VideoProcessingStatus.CANCELLED.name,
            progress = 0f,
            stageMessage = VideoProcessingStatus.CANCELLED.khmerLabel,
            errorMessage = null
        )
    }

    suspend fun deleteJob(jobId: String) {
        activeJobMap.remove(jobId)?.cancel()
        val job = jobDao.getJobById(jobId)
        job?.outputVideoPath?.let { runCatching { File(it).delete() } }
        job?.outputSrtPath?.let { runCatching { File(it).delete() } }
        job?.sourceUri?.let { Uri.parse(it).path }?.let { runCatching { File(it).delete() } }
        jobDao.deleteJobById(jobId)
    }

    private suspend fun dispatchQueuedJobs() {
        scheduleMutex.withLock {
            val pending = jobDao.getPendingOrActiveJobs()
            for (entity in pending) {
                if (!activeJobMap.containsKey(entity.id) &&
                    entity.parsedStatus == VideoProcessingStatus.QUEUED
                ) {
                    val coroutineJob = scope.launch {
                        try {
                            concurrencySemaphore.withPermit {
                                processSingleJob(entity.id)
                            }
                        } finally {
                            activeJobMap.remove(entity.id)
                        }
                    }
                    activeJobMap[entity.id] = coroutineJob
                }
            }
        }
    }

    private suspend fun processSingleJob(jobId: String) {
        val job = jobDao.getJobById(jobId) ?: return
        if (job.parsedStatus == VideoProcessingStatus.CANCELLED) return

        val settings = settingsRepository.settingsFlow.first()
        val workDir = File(context.cacheDir, "work_$jobId").apply { mkdirs() }
        val outputDir = File(context.filesDir, "translated_videos").apply { mkdirs() }
        val outputMp4 = File(outputDir, "${jobId}_khmer.mp4")
        val outputSrt = File(outputDir, "${jobId}_khmer.srt")

        try {
            val sourceUri = Uri.parse(job.sourceUri)
            val sourceFile = sourceUri.path?.let { File(it) }

            if (settings.useCustomServerBackend && settings.backendBaseUrl.isNotBlank() && sourceFile != null && sourceFile.exists()) {
                jobDao.updateProgress(
                    jobId,
                    VideoProcessingStatus.DETECTING_AND_TRANSLATING.name,
                    0.12f,
                    "កំពុងភ្ជាប់ទៅកាន់ម៉ាស៊ីនមេ HTTPS..."
                )
                serverBackendClient.processOnServer(
                    baseUrl = settings.backendBaseUrl,
                    authToken = settings.backendAuthToken,
                    inputVideoFile = sourceFile,
                    voiceGender = job.parsedVoiceGender,
                    burnSubtitles = job.burnSubtitles,
                    preserveBgm = job.preserveBgm,
                    outputMp4File = outputMp4
                ) { prog, msg, lang, segs ->
                    scope.launch {
                        if (!lang.isNullOrBlank() && segs != null) {
                            jobDao.updateTranslationData(jobId, lang, segmentsAdapter.toJson(segs))
                        }
                        jobDao.updateProgress(jobId, VideoProcessingStatus.RENDERING_VIDEO.name, prog, msg)
                    }
                }
                jobDao.markCompleted(
                    id = jobId,
                    stageMessage = VideoProcessingStatus.COMPLETED.khmerLabel,
                    outputVideoPath = outputMp4.absolutePath,
                    outputSrtPath = null,
                    completedAt = System.currentTimeMillis()
                )
                runCatching { sourceFile.delete() }
                return
            }

            // Stage 1: Extract & chunk original audio (0% -> 18%)
            jobDao.updateProgress(
                jobId,
                VideoProcessingStatus.EXTRACTING_AUDIO.name,
                0.04f,
                VideoProcessingStatus.EXTRACTING_AUDIO.khmerLabel
            )
            val audioChunks = AudioExtractor.extractAudioChunksForAi(
                context = context,
                sourceUri = sourceUri,
                workDir = workDir,
                totalDurationMs = job.durationMs
            ) { p ->
                scope.launch {
                    jobDao.updateProgress(
                        jobId,
                        VideoProcessingStatus.EXTRACTING_AUDIO.name,
                        0.04f + p * 0.14f,
                        VideoProcessingStatus.EXTRACTING_AUDIO.khmerLabel
                    )
                }
            }

            // Stage 2: Chunked speech recognition & Khmer translation (18% -> 46%)
            jobDao.updateProgress(
                jobId,
                VideoProcessingStatus.DETECTING_AND_TRANSLATING.name,
                0.20f,
                "កំពុងវិភាគភាសា និងបកប្រែផ្នែក 1/${audioChunks.size}..."
            )
            val translation = speechTranslator.transcribeAndTranslateChunks(
                chunks = audioChunks,
                totalVideoDurationMs = job.durationMs
            ) { completedChunks, totalChunks ->
                scope.launch {
                    val frac = completedChunks.toFloat() / totalChunks.coerceAtLeast(1)
                    jobDao.updateProgress(
                        jobId,
                        VideoProcessingStatus.DETECTING_AND_TRANSLATING.name,
                        0.20f + frac * 0.26f,
                        "បានបកប្រែផ្នែក $completedChunks/$totalChunks រួចរាល់"
                    )
                }
            }
            audioChunks.forEach { runCatching { it.file.delete() } }

            val segmentsJson = segmentsAdapter.toJson(translation.segments)
            jobDao.updateTranslationData(
                id = jobId,
                language = translation.detectedLanguageKhmer,
                segmentsJson = segmentsJson
            )
            VideoSubtitleAndMuxRenderer.writeSrtFile(translation.segments, outputSrt)

            // Stage 3: BGM preservation + Khmer Male/Female AI Voice Synthesis (46% -> 76%)
            jobDao.updateProgress(
                jobId,
                VideoProcessingStatus.SYNTHESIZING_VOICE.name,
                0.48f,
                "កំពុងបង្កើត${job.parsedVoiceGender.khmerTitle} និងរក្សាភ្លេងផ្ទៃខាងក្រោយ..."
            )

            val bgmWavFile = if (job.preserveBgm) {
                File(workDir, "bgm_preserved.wav").also { bgmOut ->
                    AudioExtractor.extractBackgroundMusicWav(
                        context = context,
                        sourceUri = sourceUri,
                        outputWavFile = bgmOut,
                        targetSampleRate = 24000,
                        bgmGain = settings.bgmVolume
                    )
                }
            } else null

            val masterAudioWav = voiceSynthesizer.synthesizeAllAndAssembleMasterAudio(
                segments = translation.segments,
                voiceGender = job.parsedVoiceGender,
                totalDurationMs = job.durationMs,
                bgmWavFile = bgmWavFile,
                preserveBgm = job.preserveBgm,
                voiceGain = settings.khmerVoiceVolume,
                workDir = workDir
            ) { synthProgress ->
                scope.launch {
                    jobDao.updateProgress(
                        jobId,
                        VideoProcessingStatus.SYNTHESIZING_VOICE.name,
                        0.48f + synthProgress * 0.28f,
                        "កំពុងបង្កើត${job.parsedVoiceGender.khmerTitle} (${(synthProgress * 100).toInt()}%)"
                    )
                }
            }
            bgmWavFile?.let { runCatching { it.delete() } }

            // Stage 4: Render final MP4 with synchronized Khmer subtitles + replaced audio (76% -> 99%)
            jobDao.updateProgress(
                jobId,
                VideoProcessingStatus.RENDERING_VIDEO.name,
                0.76f,
                "កំពុងបញ្ចូលសំឡេងខ្មែរ អក្សររត់ និងផលិត MP4..."
            )
            VideoSubtitleAndMuxRenderer.renderTranslatedMp4(
                context = context,
                sourceVideoUri = sourceUri,
                masterAudioWav = masterAudioWav,
                segments = translation.segments,
                videoWidth = job.width,
                videoHeight = job.height,
                burnSubtitles = job.burnSubtitles,
                subtitleFontSizeSp = settings.subtitleFontSizeSp,
                outputMp4File = outputMp4
            ) { renderProgress ->
                scope.launch {
                    jobDao.updateProgress(
                        jobId,
                        VideoProcessingStatus.RENDERING_VIDEO.name,
                        0.76f + renderProgress * 0.23f,
                        "កំពុងផលិតវីដេអូ MP4 (${(renderProgress * 100).toInt()}%)"
                    )
                }
            }

            jobDao.markCompleted(
                id = jobId,
                stageMessage = VideoProcessingStatus.COMPLETED.khmerLabel,
                outputVideoPath = outputMp4.absolutePath,
                outputSrtPath = outputSrt.absolutePath,
                completedAt = System.currentTimeMillis()
            )

            // Free staged source copy once the output MP4 is finalized
            sourceFile?.let { runCatching { it.delete() } }
        } catch (e: CancellationException) {
            Log.i(TAG, "Job $jobId cancelled")
            val current = jobDao.getJobById(jobId)
            if (current != null && current.parsedStatus != VideoProcessingStatus.CANCELLED) {
                jobDao.updateProgress(
                    id = jobId,
                    status = VideoProcessingStatus.CANCELLED.name,
                    progress = 0f,
                    stageMessage = VideoProcessingStatus.CANCELLED.khmerLabel,
                    errorMessage = null
                )
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Job $jobId failed", e)
            jobDao.updateProgress(
                id = jobId,
                status = VideoProcessingStatus.FAILED.name,
                progress = 0f,
                stageMessage = VideoProcessingStatus.FAILED.khmerLabel,
                errorMessage = e.localizedMessage ?: "មានបញ្ហាមិនរំពឹងទុកក្នុងការដំណើរការវីដេអូ។"
            )
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    companion object {
        private const val TAG = "TranslationQueueManager"
    }
}
