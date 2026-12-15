package com.cleantube.app

import com.cleantube.app.data.RawFormat
import com.cleantube.app.data.StreamSelector
import org.junit.Assert.*
import org.junit.Test

class StreamSelectorTest {
    @Test
    fun `detects shorts by url, tag, or short duration`() {
        assertTrue(StreamSelector.isShorts("Funny clip", 120, "https://youtube.com/shorts/abc"))
        assertTrue(StreamSelector.isShorts("Cool trick #shorts", 90, null))
        assertTrue(StreamSelector.isShorts("Quick tip", 45, null))
        assertFalse(StreamSelector.isShorts("Full lecture", 1200, "https://youtube.com/watch?v=123"))
    }

    @Test
    fun `selects adaptive video+audio tiers and audio-only option`() {
        val formats = listOf(
            RawFormat("https://v1080", "video/mp4; codecs=\"avc1.640028\"", 1080, 60, 4_000_000, hasVideo = true, hasAudio = false),
            RawFormat("https://v720", "video/mp4; codecs=\"avc1.4d401f\"", 720, 30, 1_500_000, hasVideo = true, hasAudio = false),
            RawFormat("https://a128", "audio/mp4; codecs=\"mp4a.40.2\"", 0, 0, 128_000, hasVideo = false, hasAudio = true)
        )

        val options = StreamSelector.selectStreamOptions(formats)
        assertEquals(3, options.size)
        assertEquals("1080p60", options[0].label)
        assertEquals("https://v1080", options[0].videoUrl)
        assertEquals("https://a128", options[0].audioUrl)
        assertEquals("720p", options[1].label)
        assertEquals("Только аудио", options[2].label)
        assertTrue(options[2].isAudioOnly)

        val preferred = StreamSelector.pickPreferredOption(options, "720p")
        assertEquals("720p", preferred?.label)
    }

    @Test
    fun `prioritizes avc1 over av01 even when av01 has higher bitrate`() {
        val formats = listOf(
            RawFormat("https://v1080_av01", "video/mp4; codecs=\"av01.0.08M.08\"", 1080, 60, 5_000_000, hasVideo = true, hasAudio = false),
            RawFormat("https://v1080_avc1", "video/mp4; codecs=\"avc1.640028\"", 1080, 30, 3_000_000, hasVideo = true, hasAudio = false),
            RawFormat("https://a128", "audio/mp4; codecs=\"mp4a.40.2\"", 0, 0, 128_000, hasVideo = false, hasAudio = true)
        )

        val options = StreamSelector.selectStreamOptions(formats)
        assertEquals("https://v1080_avc1", options.first().videoUrl)
    }

    @Test
    fun `does not duplicate 360p progressive stream as 480p`() {
        val formats = listOf(
            RawFormat("https://p360", "video/mp4; codecs=\"avc1.42001E\"", 360, 30, 500_000, hasVideo = true, hasAudio = true)
        )

        val options = StreamSelector.selectStreamOptions(formats)
        assertEquals(listOf("360p"), options.map { it.label })
    }
}
