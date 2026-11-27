package com.example

import com.example.data.model.SubtitleSegment
import com.example.data.model.VideoFormat
import com.example.data.model.VoiceGender
import com.example.pipeline.VideoInspector
import com.example.pipeline.VideoSubtitleAndMuxRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TranslatorPipelineUnitTest {

    @Test
    fun videoFormat_detectsMp4AndMovOnly() {
        assertEquals(VideoFormat.MP4, VideoFormat.detect("video/mp4", "clip.mp4"))
        assertEquals(VideoFormat.MOV, VideoFormat.detect("video/quicktime", "clip.mov"))
        assertEquals(VideoFormat.MOV, VideoFormat.detect(null, "vacation.MOV"))
        assertNull(VideoFormat.detect("video/x-matroska", "movie.mkv"))
    }

    @Test
    fun durationFormatting_matchesMinutesHoursAndSeconds() {
        assertEquals("00:00", VideoInspector.formatDuration(0L))
        assertEquals("01:05", VideoInspector.formatDuration(65_000L))
        assertEquals("1:30:00", VideoInspector.formatDuration(90 * 60 * 1000L))
        assertEquals("3:00:00", VideoInspector.formatDuration(VideoInspector.MAX_DURATION_MS))
    }

    @Test
    fun srtWriter_producesValidKhmerSubtitles() {
        val tempFile = File.createTempFile("test_khmer_", ".srt")
        try {
            val segments = listOf(
                SubtitleSegment(
                    startMs = 500L,
                    endMs = 3250L,
                    originalText = "Hello everyone",
                    khmerText = "សួស្តីអ្នកទាំងអស់គ្នា"
                ),
                SubtitleSegment(
                    startMs = 4000L,
                    endMs = 7100L,
                    originalText = "Welcome to Cambodia",
                    khmerText = "សូមស្វាគមន៍មកកាន់ប្រទេសកម្ពុជា"
                )
            )
            VideoSubtitleAndMuxRenderer.writeSrtFile(segments, tempFile)
            val text = tempFile.readText(Charsets.UTF_8)
            assertTrue(text.contains("00:00:00,500 --> 00:00:03,250"))
            assertTrue(text.contains("សួស្តីអ្នកទាំងអស់គ្នា"))
            assertTrue(text.contains("00:00:04,000 --> 00:00:07,100"))
            assertTrue(text.contains("សូមស្វាគមន៍មកកាន់ប្រទេសកម្ពុជា"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun voiceGender_mapsToDistinctAiVoices() {
        assertEquals(VoiceGender.FEMALE, VoiceGender.fromId("female"))
        assertEquals(VoiceGender.MALE, VoiceGender.fromId("male"))
        assertTrue(VoiceGender.FEMALE.geminiVoiceName != VoiceGender.MALE.geminiVoiceName)
    }
}
