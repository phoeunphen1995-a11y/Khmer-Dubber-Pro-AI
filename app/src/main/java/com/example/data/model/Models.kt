package com.example.data.model

import com.squareup.moshi.JsonClass

enum class VoiceGender(
    val id: String,
    val khmerTitle: String,
    val khmerDescription: String,
    val geminiVoiceName: String,
    val pitchMultiplier: Float
) {
    FEMALE(
        id = "female",
        khmerTitle = "សំឡេង AI ស្រី",
        khmerDescription = "សំនៀងស្រីធម្មជាតិ ច្បាស់ល្អ",
        geminiVoiceName = "Kore",
        pitchMultiplier = 1.08f
    ),
    MALE(
        id = "male",
        khmerTitle = "សំឡេង AI ប្រុស",
        khmerDescription = "សំនៀងប្រុសធ្ងន់ធ្លាក់ ទំនុកចិត្ត",
        geminiVoiceName = "Fenrir",
        pitchMultiplier = 0.90f
    );

    companion object {
        fun fromId(id: String): VoiceGender = entries.firstOrNull { it.id == id } ?: FEMALE
    }
}

enum class VideoFormat(val label: String, val mimeType: String) {
    MP4("MP4", "video/mp4"),
    MOV("MOV", "video/quicktime");

    companion object {
        fun detect(mimeType: String?, fileName: String): VideoFormat? {
            val lowerName = fileName.lowercase()
            return when {
                mimeType.equals("video/mp4", ignoreCase = true) || lowerName.endsWith(".mp4") -> MP4
                mimeType.equals("video/quicktime", ignoreCase = true) || lowerName.endsWith(".mov") -> MOV
                else -> null
            }
        }
    }
}

enum class VideoProcessingStatus(
    val khmerLabel: String,
    val isActive: Boolean,
    val isTerminal: Boolean
) {
    QUEUED("កំពុងរង់ចាំក្នុងជួរ", isActive = false, isTerminal = false),
    EXTRACTING_AUDIO("កំពុងបំបែកសំឡេងដើម", isActive = true, isTerminal = false),
    DETECTING_AND_TRANSLATING("កំពុងវិភាគភាសា និងបកប្រែខ្មែរ", isActive = true, isTerminal = false),
    SYNTHESIZING_VOICE("កំពុងបង្កើតសំឡេង AI ខ្មែរ", isActive = true, isTerminal = false),
    RENDERING_VIDEO("កំពុងបញ្ចូលសំឡេង អក្សររត់ និងភ្លេង", isActive = true, isTerminal = false),
    COMPLETED("បានបញ្ចប់ជោគជ័យ", isActive = false, isTerminal = true),
    FAILED("ដំណើរការបរាជ័យ", isActive = false, isTerminal = true),
    CANCELLED("បានបោះបង់", isActive = false, isTerminal = true);
}

@JsonClass(generateAdapter = true)
data class SubtitleSegment(
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val khmerText: String
)

@JsonClass(generateAdapter = true)
data class SpeechTranslationResult(
    val detectedLanguageCode: String,
    val detectedLanguageKhmer: String,
    val segments: List<SubtitleSegment>
)

data class UserSettings(
    val defaultVoiceGender: VoiceGender = VoiceGender.FEMALE,
    val burnSubtitles: Boolean = true,
    val preserveBgm: Boolean = true,
    val bgmVolume: Float = 0.25f,
    val khmerVoiceVolume: Float = 1.0f,
    val subtitleFontSizeSp: Float = 20f,
    val useCustomServerBackend: Boolean = false,
    val backendBaseUrl: String = "",
    val backendAuthToken: String = ""
)

data class StagedVideoDraft(
    val uriString: String,
    val fileName: String,
    val format: VideoFormat,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val thumbnailPath: String?,
    val voiceGender: VoiceGender,
    val burnSubtitles: Boolean,
    val preserveBgm: Boolean
)
