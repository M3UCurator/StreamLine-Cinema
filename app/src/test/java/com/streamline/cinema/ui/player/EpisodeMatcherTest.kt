package com.streamline.cinema.ui.player

import com.streamline.cinema.data.SeriesEpisodeTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeMatcherTest {

    private fun entry(name: String, size: Int) = name to ByteArray(size)

    @Test
    fun parsesCommonEpisodePatterns() {
        assertEquals(1 to 2, EpisodeMatcher.parseMarker("Show.S01E02.720p.srt"))
        assertEquals(1 to 2, EpisodeMatcher.parseMarker("show s1e2.srt"))
        assertEquals(1 to 2, EpisodeMatcher.parseMarker("Show 1x02.srt"))
        assertEquals(1 to 2, EpisodeMatcher.parseMarker("Show.102.srt"))
        assertNull(EpisodeMatcher.parseMarker("Show.1080p.srt"))
        assertNull(EpisodeMatcher.parseMarker("16x9.srt"))
    }

    @Test
    fun picksMatchingEpisodeOverLargerWrongFileAndSample() {
        val target = SeriesEpisodeTarget(1, 2)
        val entries = listOf(
            entry("Show.S01E03.srt", 9000),
            entry("Show.S01E02.sample.srt", 5000),
            entry("Show.S01E02.srt", 1000)
        )
        assertEquals("Show.S01E02.srt", EpisodeMatcher.pick(entries, target)?.first)
    }

    @Test
    fun fallsBackToLargestSrtWhenNoMarkerMatches() {
        val entries = listOf(
            entry("Show.sample.srt", 9000),
            entry("Show.other.srt", 3000),
            entry("Show.1080p.srt", 2000)
        )
        assertEquals("Show.other.srt", EpisodeMatcher.pick(entries, SeriesEpisodeTarget(1, 2))?.first)
    }
}
