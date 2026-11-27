package com.example.pipeline

import com.example.data.model.SubtitleSegment
import com.example.data.model.VoiceGender
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Streaming
import okhttp3.ResponseBody
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ServerSubmitResponse(
    val jobId: String,
    val status: String
)

@JsonClass(generateAdapter = true)
data class ServerJobStatusResponse(
    val jobId: String,
    val status: String, // queued, processing, completed, failed
    val progress: Float = 0f,
    val stageMessage: String? = null,
    val detectedLanguage: String? = null,
    val segments: List<SubtitleSegment>? = null,
    val error: String? = null
)

interface TranslatorBackendApi {
    @Multipart
    @POST("v1/translate-video")
    suspend fun submitTranslationJob(
        @Header("Authorization") bearerAuth: String?,
        @Part video: MultipartBody.Part,
        @Part("voiceGender") voiceGender: okhttp3.RequestBody,
        @Part("burnSubtitles") burnSubtitles: okhttp3.RequestBody,
        @Part("preserveBgm") preserveBgm: okhttp3.RequestBody
    ): ServerSubmitResponse

    @GET("v1/jobs/{jobId}")
    suspend fun getJobStatus(
        @Header("Authorization") bearerAuth: String?,
        @Path("jobId") jobId: String
    ): ServerJobStatusResponse

    @Streaming
    @GET("v1/jobs/{jobId}/download")
    suspend fun downloadTranslatedMp4(
        @Header("Authorization") bearerAuth: String?,
        @Path("jobId") jobId: String
    ): ResponseBody
}

/**
 * Optional HTTPS Retrofit client for connecting to an external server-side FFmpeg + Whisper/TTS
 * worker when configured by the user in Settings. Never hardcodes credentials.
 */
class ServerBackendClient {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.MINUTES)
        .readTimeout(15, TimeUnit.MINUTES)
        .build()

    suspend fun processOnServer(
        baseUrl: String,
        authToken: String?,
        inputVideoFile: File,
        voiceGender: VoiceGender,
        burnSubtitles: Boolean,
        preserveBgm: Boolean,
        outputMp4File: File,
        onProgress: (Float, String, String?, List<SubtitleSegment>?) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
        if (!cleanUrl.startsWith("https://")) {
            throw IllegalArgumentException("URL ម៉ាស៊ីនមេត្រូវតែប្រើ HTTPS ដើម្បីសុវត្ថិភាព។")
        }

        val api = Retrofit.Builder()
            .baseUrl(cleanUrl)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TranslatorBackendApi::class.java)

        val authHeader = authToken?.trim()?.takeIf { it.isNotEmpty() }?.let { "Bearer $it" }
        val videoPart = MultipartBody.Part.createFormData(
            "video",
            inputVideoFile.name,
            inputVideoFile.asRequestBody("video/mp4".toMediaType())
        )
        val textType = "text/plain".toMediaType()
        onProgress(0.15f, "កំពុងផ្ញើវីដេអូទៅកាន់ម៉ាស៊ីនមេ HTTPS...", null, null)

        val submitRes = api.submitTranslationJob(
            bearerAuth = authHeader,
            video = videoPart,
            voiceGender = voiceGender.id.toRequestBody(textType),
            burnSubtitles = burnSubtitles.toString().toRequestBody(textType),
            preserveBgm = preserveBgm.toString().toRequestBody(textType)
        )

        var lastSegments: List<SubtitleSegment>? = null
        var lastLang: String? = null

        while (true) {
            ensureActive()
            delay(2000L)
            val status = api.getJobStatus(authHeader, submitRes.jobId)
            if (status.detectedLanguage != null) lastLang = status.detectedLanguage
            if (!status.segments.isNullOrEmpty()) lastSegments = status.segments

            when (status.status.lowercase()) {
                "completed" -> {
                    onProgress(0.92f, "កំពុងទាញយកវីដេអូ MP4 ពីម៉ាស៊ីនមេ...", lastLang, lastSegments)
                    val body = api.downloadTranslatedMp4(authHeader, submitRes.jobId)
                    outputMp4File.parentFile?.mkdirs()
                    FileOutputStream(outputMp4File).use { fos ->
                        body.byteStream().use { input -> input.copyTo(fos) }
                    }
                    if (!outputMp4File.exists() || outputMp4File.length() == 0L) {
                        throw IllegalStateException("ឯកសារ MP4 ដែលបានទាញយកទទេ។")
                    }
                    onProgress(1.0f, "បានបញ្ចប់ជោគជ័យ", lastLang, lastSegments)
                    return@withContext
                }
                "failed" -> {
                    throw IllegalStateException(status.error ?: "ម៉ាស៊ីនមេបរាជ័យក្នុងការដំណើរការវីដេអូ។")
                }
                else -> {
                    onProgress(
                        status.progress.coerceIn(0.2f, 0.9f),
                        status.stageMessage ?: "ម៉ាស៊ីនមេកំពុងដំណើរការ FFmpeg & AI...",
                        lastLang,
                        lastSegments
                    )
                }
            }
        }
    }
}
