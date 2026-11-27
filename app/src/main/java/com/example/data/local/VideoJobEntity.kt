package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.VideoProcessingStatus
import com.example.data.model.VoiceGender

@Entity(tableName = "video_jobs")
data class VideoJobEntity(
    @PrimaryKey val id: String,
    val sourceUri: String,
    val fileName: String,
    val format: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val thumbnailPath: String?,
    val voiceGenderId: String,
    val burnSubtitles: Boolean,
    val preserveBgm: Boolean,
    val bgmVolume: Float,
    val status: String,
    val progress: Float,
    val stageMessage: String,
    val detectedLanguage: String?,
    val segmentsJson: String?,
    val outputVideoPath: String?,
    val outputSrtPath: String?,
    val savedToDeviceGallery: Boolean = false,
    val exportedPublicUri: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    val parsedStatus: VideoProcessingStatus
        get() = VideoProcessingStatus.entries.firstOrNull { it.name == status }
            ?: VideoProcessingStatus.QUEUED

    val parsedVoiceGender: VoiceGender
        get() = VoiceGender.fromId(voiceGenderId)
}
