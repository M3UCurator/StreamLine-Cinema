package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibraryStoreEpisodeCacheTest {
    @Test
    fun episodeCacheBytesReflectStoredEpisodesAndClearDropsThem() {
        val file = File.createTempFile("cinema_state", ".json")
        try {
            val store = LibraryStore(file)
            val item = CatalogItem(
                tmdbId = 1,
                type = MediaType.TV,
                title = "Show",
                seasons = listOf(
                    Season(
                        number = 1,
                        episodes = listOf(Episode(number = 1, title = "Pilot", overview = "x".repeat(20)))
                    )
                )
            )
            store.addAll(listOf(item))

            val before = store.episodeCacheBytes()
            assertTrue(before > 0)

            store.clearEpisodeCache()
            assertEquals(0L, store.episodeCacheBytes())
        } finally {
            file.delete()
        }
    }

    @Test
    fun clearingEmptyEpisodeCacheDoesNothing() {
        val file = File.createTempFile("cinema_state", ".json")
        try {
            val store = LibraryStore(file)
            store.clearEpisodeCache()
            assertEquals(0L, store.episodeCacheBytes())
        } finally {
            file.delete()
        }
    }
}