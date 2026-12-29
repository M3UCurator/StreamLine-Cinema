package com.streamline.cinema.ui.player

import com.streamline.cinema.data.StreamKind
import org.junit.Assert.assertEquals
import org.junit.Test

class RawMpegTsTest {

    @Test
    fun videoMpegAndVideoMp2tResponsesAreRawTs() {
        assertEquals(true, isRawMpegTs("http://example.com/live", "video/mpeg", null))
        assertEquals(true, isRawMpegTs("http://example.com/live", "video/mp2t", null))
        assertEquals(true, isRawMpegTs("http://example.com/live", "video/mpeg; charset=binary", null))
    }

    @Test
    fun nonTsContentTypesAreNotRawTs() {
        assertEquals(false, isRawMpegTs("http://example.com/live", "application/vnd.apple.mpegurl", null))
        assertEquals(false, isRawMpegTs("http://example.com/live", "audio/mpeg", null))
        assertEquals(false, isRawMpegTs("http://example.com/live", "application/octet-stream", null))
        assertEquals(false, isRawMpegTs("http://example.com/live", null, null))
    }

    @Test
    fun tsPathsAreRawTs() {
        assertEquals(true, isRawMpegTs("http://example.com/live.ts", null, null))
        assertEquals(true, isRawMpegTs("http://example.com/live.m2ts", null, null))
        assertEquals(true, isRawMpegTs("http://example.com/live.mts", null, null))
        assertEquals(true, isRawMpegTs("http://example.com/1/mpegts", null, null))
    }

    @Test
    fun nonTsPathsAreNotRawTs() {
        assertEquals(false, isRawMpegTs("http://example.com/movie.mp4", null, null))
        assertEquals(false, isRawMpegTs("http://example.com/live.m3u8", null, null))
    }

    @Test
    fun resolvedKindDisablesRawTsDetection() {
        assertEquals(false, isRawMpegTs("http://example.com/live.ts", "video/mpeg", StreamKind.HLS))
    }
}