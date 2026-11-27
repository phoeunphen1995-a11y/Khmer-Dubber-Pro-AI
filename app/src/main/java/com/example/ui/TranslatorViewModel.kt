package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsRepository
import com.example.data.local.VideoJobEntity
import com.example.data.model.StagedVideoDraft
import com.example.data.model.SubtitleSegment
import com.example.data.model.UserSettings
import com.example.data.model.VideoProcessingStatus
import com.example.data.model.VoiceGender
import com.example.pipeline.TranslationQueueManager
import com.example.pipeline.VideoInspector
import com.example.pipeline.VideoSubtitleAndMuxRenderer
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UploadUiState(
    val isInspecting: Boolean = false,
    val stagedDrafts: List<StagedVideoDraft> = emptyList(),
    val warnings: List<String> = emptyList(),
    val selectedVoice: VoiceGender = VoiceGender.FEMALE,
    val burnSubtitles: Boolean = true,
    val preserveBgm: Boolean = true
)

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val jobDao = db.videoJobDao()
    private val settingsRepo = SettingsRepository(application)
    private val queueManager = TranslationQueueManager(application, jobDao, settingsRepo)

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val segmentsAdapter = moshi.adapter<List<SubtitleSegment>>(
        Types.newParameterizedType(List::class.java, SubtitleSegment::class.java)
    )

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val allJobs: StateFlow<List<VideoJobEntity>> = jobDao.observeAllJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedJobs: StateFlow<List<VideoJobEntity>> = jobDao.observeCompletedJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uploadState = MutableStateFlow(UploadUiState())
    val uploadState: StateFlow<UploadUiState> = _uploadState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            _uploadState.update {
                it.copy(
                    selectedVoice = initial.defaultVoiceGender,
                    burnSubtitles = initial.burnSubtitles,
                    preserveBgm = initial.preserveBgm
                )
            }
        }
    }

    fun onVideosSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uploadState.update { it.copy(isInspecting = true, warnings = emptyList()) }
            val currentSettings = settingsRepo.settingsFlow.first()
            val validDrafts = mutableListOf<StagedVideoDraft>()
            val newWarnings = mutableListOf<String>()

            for (uri in uris) {
                when (val result = VideoInspector.inspectAndStage(getApplication(), uri, currentSettings)) {
                    is VideoInspector.InspectResult.Valid -> {
                        val currentUpload = _uploadState.value
                        validDrafts.add(
                            result.draft.copy(
                                voiceGender = currentUpload.selectedVoice,
                                burnSubtitles = currentUpload.burnSubtitles,
                                preserveBgm = currentUpload.preserveBgm
                            )
                        )
                    }
                    is VideoInspector.InspectResult.Invalid -> {
                        newWarnings.add(result.reasonKhmer)
                    }
                }
            }

            _uploadState.update { state ->
                state.copy(
                    isInspecting = false,
                    stagedDrafts = state.stagedDrafts + validDrafts,
                    warnings = newWarnings
                )
            }
        }
    }

    fun updateBatchVoice(gender: VoiceGender) {
        _uploadState.update { state ->
            state.copy(
                selectedVoice = gender,
                stagedDrafts = state.stagedDrafts.map { it.copy(voiceGender = gender) }
            )
        }
    }

    fun updateBatchSubtitles(enabled: Boolean) {
        _uploadState.update { state ->
            state.copy(
                burnSubtitles = enabled,
                stagedDrafts = state.stagedDrafts.map { it.copy(burnSubtitles = enabled) }
            )
        }
    }

    fun updateBatchPreserveBgm(enabled: Boolean) {
        _uploadState.update { state ->
            state.copy(
                preserveBgm = enabled,
                stagedDrafts = state.stagedDrafts.map { it.copy(preserveBgm = enabled) }
            )
        }
    }

    fun toggleDraftVoice(uriString: String) {
        _uploadState.update { state ->
            state.copy(
                stagedDrafts = state.stagedDrafts.map { draft ->
                    if (draft.uriString == uriString) {
                        val next = if (draft.voiceGender == VoiceGender.FEMALE) VoiceGender.MALE else VoiceGender.FEMALE
                        draft.copy(voiceGender = next)
                    } else draft
                }
            )
        }
    }

    fun removeDraft(uriString: String) {
        _uploadState.update { state ->
            state.copy(stagedDrafts = state.stagedDrafts.filterNot { it.uriString == uriString })
        }
    }

    fun dismissWarnings() {
        _uploadState.update { it.copy(warnings = emptyList()) }
    }

    fun startBatchTranslation(onEnqueued: () -> Unit) {
        val drafts = _uploadState.value.stagedDrafts
        if (drafts.isEmpty()) return
        viewModelScope.launch {
            queueManager.enqueueDrafts(drafts)
            _uploadState.update { it.copy(stagedDrafts = emptyList(), warnings = emptyList()) }
            _snackbarMessage.value = "បានបញ្ចូលវីដេអូចំនួន ${drafts.size} ទៅក្នុងជួរដំណើរការ (២ ព្រមគ្នា)"
            onEnqueued()
        }
    }

    fun retryJob(jobId: String) {
        viewModelScope.launch {
            queueManager.retryJob(jobId)
            _snackbarMessage.value = "កំពុងដាក់បញ្ចូលក្នុងជួរដើម្បីព្យាយាមម្តងទៀត..."
        }
    }

    fun cancelJob(jobId: String) {
        viewModelScope.launch {
            queueManager.cancelJob(jobId)
            _snackbarMessage.value = "បានបោះបង់ដំណើរការវីដេអូ"
        }
    }

    fun deleteJob(jobId: String) {
        viewModelScope.launch {
            queueManager.deleteJob(jobId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            jobDao.clearTerminalHistory()
            _snackbarMessage.value = "បានសម្អាតប្រវត្តិរួចរាល់"
        }
    }

    fun saveVideoToDevice(job: VideoJobEntity) {
        val path = job.outputVideoPath ?: return
        viewModelScope.launch {
            try {
                val uri = VideoSubtitleAndMuxRenderer.saveToDeviceDownloadsOrMovies(
                    context = getApplication(),
                    localMp4File = File(path),
                    displayTitle = job.fileName
                )
                jobDao.markSavedToGallery(job.id, uri.toString())
                _snackbarMessage.value = "បានរក្សាទុក MP4 ទៅក្នុង Movies/KhmerAITranslator ជោគជ័យ!"
            } catch (e: Exception) {
                _snackbarMessage.value = e.localizedMessage ?: "បរាជ័យក្នុងការរក្សាទុក MP4"
            }
        }
    }

    fun createShareVideoIntent(job: VideoJobEntity): Intent? {
        val path = job.outputVideoPath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        val app = getApplication<Application>()
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createShareSrtIntent(job: VideoJobEntity): Intent? {
        val path = job.outputSrtPath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        val app = getApplication<Application>()
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/x-subrip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun parseSegments(job: VideoJobEntity): List<SubtitleSegment> {
        val json = job.segmentsJson ?: return emptyList()
        return runCatching { segmentsAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings(transform)
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }
}
