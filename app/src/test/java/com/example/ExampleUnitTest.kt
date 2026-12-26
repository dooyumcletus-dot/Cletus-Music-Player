package com.example

import com.example.data.model.EqPreset
import com.example.data.model.Song
import com.example.data.model.defaultEqBands
import com.example.data.model.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun formatDuration_handlesMinutesAndHours() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:05", formatDuration(5_200L))
        assertEquals("3:45", formatDuration(225_000L))
        assertEquals("1:02:03", formatDuration(3_723_000L))
    }

    @Test
    fun songFormatLabel_detectsSupportedAudioFormats() {
        val base = Song(id = "1", uri = "content://track", title = "T", artist = "A", album = "Al")
        assertEquals("FLAC", base.copy(mimeType = "audio/flac").formatLabel)
        assertEquals("WAV", base.copy(mimeType = "audio/x-wav").formatLabel)
        assertEquals("OGG", base.copy(mimeType = "audio/ogg").formatLabel)
        assertEquals("M4A", base.copy(mimeType = "audio/mp4").formatLabel)
        assertEquals("AAC", base.copy(mimeType = "audio/aac").formatLabel)
        assertEquals("MP3", base.copy(mimeType = "audio/mpeg").formatLabel)
    }

    @Test
    fun equalizerPresets_defineFiveBands() {
        assertEquals(5, defaultEqBands().size)
        EqPreset.entries.forEach { preset ->
            assertEquals("Preset ${preset.label} must have 5 gains", 5, preset.defaultGainsDb.size)
            assertTrue(preset.defaultGainsDb.all { it in -15..15 })
        }
    }
}
