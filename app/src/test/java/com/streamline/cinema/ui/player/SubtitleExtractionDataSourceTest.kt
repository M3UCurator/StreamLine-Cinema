package com.streamline.cinema.ui.player

import com.streamline.cinema.data.SeriesEpisodeTarget
import com.streamline.cinema.data.SubtitleUris
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SubtitleExtractionDataSourceTest {

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun subrawUriDecodesDirectFileUrlAndReturnsBytes() {
        val uri = SubtitleUris.encode("https://subs.example/movie.en.srt", zip = false)
        assertEquals("https://subs.example/movie.en.srt", SubtitleUris.decode(uri))
        val bytes = "1\n00:00:01,000 --> 00:00:02,000\nHello\n".toByteArray()
        val source = SubtitleExtractionDataSource(fallback = null)
        val result = source.decodeSubtitlePayload(uri, bytes, target = null)
        assertArrayEquals(bytes, result)
    }

    @Test
    fun subzipUriDecodesArchiveUrlAndSelectsRequestedEpisode() {
        val uri = SubtitleUris.encode("https://subs.example/season.zip", zip = true)
        assertEquals("https://subs.example/season.zip", SubtitleUris.decode(uri))
        val archive = zip(
            "Show.S01E01.srt" to "wrong episode padded ".repeat(50),
            "Show.S01E02.srt" to "right episode"
        )
        val source = SubtitleExtractionDataSource(fallback = null)
        val result = source.decodeSubtitlePayload(uri, archive, SeriesEpisodeTarget(1, 2))
        assertEquals("right episode", result.toString(Charsets.UTF_8))
    }

    @Test
    fun invalidZipArchiveThrows() {
        val uri = SubtitleUris.encode("https://subs.example/broken.zip", zip = true)
        val source = SubtitleExtractionDataSource(fallback = null)
        assertThrows(IOException::class.java) {
            source.decodeSubtitlePayload(uri, "not a zip".toByteArray(), target = null)
        }
    }

    @Test
    fun emptyZipArchiveThrows() {
        val uri = SubtitleUris.encode("https://subs.example/empty.zip", zip = true)
        val source = SubtitleExtractionDataSource(fallback = null)
        assertThrows(IOException::class.java) {
            source.decodeSubtitlePayload(uri, zip(), target = null)
        }
        val noSubtitles = zip("readme.txt" to "nothing here")
        assertThrows(IOException::class.java) {
            source.decodeSubtitlePayload(uri, noSubtitles, target = null)
        }
    }
}
