package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayingTodayCacheTest {

    private fun item(id: Int, title: String) = CatalogItem(
        tmdbId = id,
        type = MediaType.TV,
        title = title,
        posterUrl = "https://image.tmdb.org/t/p/w500/p$id.jpg"
    )

    @Test
    fun sameDayAndProfileReturnsCachedItems() {
        val file = File.createTempFile("playing_today", ".json").apply { delete() }
        val cache = PlayingTodayCache(file)
        cache.write("2026-12-30", "adult-1", listOf(item(1, "Show One"), item(2, "Show Two")))

        val cached = cache.read("2026-12-30", "adult-1")
        assertEquals(listOf("Show One", "Show Two"), cached?.map { it.title })
        assertEquals(MediaType.TV, cached?.first()?.type)
        file.delete()
    }

    @Test
    fun nextDayMissesCache() {
        val file = File.createTempFile("playing_today", ".json").apply { delete() }
        val cache = PlayingTodayCache(file)
        cache.write("2026-12-30", "adult-1", listOf(item(1, "Show One")))

        assertNull(cache.read("2026-12-31", "adult-1"))
        file.delete()
    }

    @Test
    fun otherProfileMissesCache() {
        val file = File.createTempFile("playing_today", ".json").apply { delete() }
        val cache = PlayingTodayCache(file)
        cache.write("2026-12-30", "adult-1", listOf(item(1, "Show One")))

        assertNull(cache.read("2026-12-30", "kids-2"))
        file.delete()
    }

    @Test
    fun emptyListIsNotWritten() {
        val file = File.createTempFile("playing_today", ".json").apply { delete() }
        val cache = PlayingTodayCache(file)
        cache.write("2026-12-30", "adult-1", emptyList())

        assertNull(cache.read("2026-12-30", "adult-1"))
        assertTrue(!file.exists())
        file.delete()
    }
}
