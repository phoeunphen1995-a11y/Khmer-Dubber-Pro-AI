package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoJobDao {
    @Query("SELECT * FROM video_jobs ORDER BY createdAt DESC")
    fun observeAllJobs(): Flow<List<VideoJobEntity>>

    @Query("SELECT * FROM video_jobs WHERE status = 'COMPLETED' ORDER BY completedAt DESC, createdAt DESC")
    fun observeCompletedJobs(): Flow<List<VideoJobEntity>>

    @Query("SELECT * FROM video_jobs WHERE id = :id")
    suspend fun getJobById(id: String): VideoJobEntity?

    @Query("SELECT * FROM video_jobs WHERE status IN ('QUEUED', 'EXTRACTING_AUDIO', 'DETECTING_AND_TRANSLATING', 'SYNTHESIZING_VOICE', 'RENDERING_VIDEO') ORDER BY createdAt ASC")
    suspend fun getPendingOrActiveJobs(): List<VideoJobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: VideoJobEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJobs(jobs: List<VideoJobEntity>)

    @Query("UPDATE video_jobs SET status = :status, progress = :progress, stageMessage = :stageMessage, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateProgress(
        id: String,
        status: String,
        progress: Float,
        stageMessage: String,
        errorMessage: String? = null
    )

    @Query("UPDATE video_jobs SET detectedLanguage = :language, segmentsJson = :segmentsJson WHERE id = :id")
    suspend fun updateTranslationData(id: String, language: String, segmentsJson: String)

    @Query("UPDATE video_jobs SET status = 'COMPLETED', progress = 1.0, stageMessage = :stageMessage, outputVideoPath = :outputVideoPath, outputSrtPath = :outputSrtPath, completedAt = :completedAt, errorMessage = NULL WHERE id = :id")
    suspend fun markCompleted(
        id: String,
        stageMessage: String,
        outputVideoPath: String,
        outputSrtPath: String?,
        completedAt: Long
    )

    @Query("UPDATE video_jobs SET savedToDeviceGallery = 1, exportedPublicUri = :publicUri WHERE id = :id")
    suspend fun markSavedToGallery(id: String, publicUri: String)

    @Query("DELETE FROM video_jobs WHERE id = :id")
    suspend fun deleteJobById(id: String)

    @Query("DELETE FROM video_jobs WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearTerminalHistory()
}
