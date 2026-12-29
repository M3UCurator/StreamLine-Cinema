package com.streamline.cinema.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullBackupTest {

    private fun sampleBackup(): String {
        val settings = AppSettings(
            tmdbApiKey = "tmdb-key",
            addons = listOf(AddonSource("https://addon.example/manifest.json", "Addon"))
        )
        val profiles = JSONObject().apply {
            put("activeProfile", "p1")
            put(
                "profiles",
                JSONArray(
                    listOf(
                        CinemaProfile("p1", "One").toJson(),
                        CinemaProfile("p2", "Two", MaturityLevel.KIDS).toJson()
                    )
                )
            )
        }
        val libraryProfiles = JSONObject().apply {
            put(
                "p1",
                JSONObject().apply {
                    put(
                        "favorites",
                        JSONArray(listOf(CatalogItem(1, MediaType.MOVIE, "Movie").toJson()))
                    )
                    put(
                        "progress",
                        JSONArray(
                            listOf(
                                WatchProgress(
                                    playbackKey = "movie-1",
                                    itemKey = "movie-1",
                                    tmdbId = 1,
                                    type = MediaType.MOVIE,
                                    title = "Movie",
                                    posterUrl = null,
                                    positionMs = 1_000L,
                                    durationMs = 10_000L
                                ).toJson()
                            )
                        )
                    )
                    put("watchedEpisodes", JSONArray(listOf("tv-2|1|1")))
                }
            )
            put(
                "p2",
                JSONObject().apply {
                    put("favorites", JSONArray())
                    put("progress", JSONArray())
                    put("watchedEpisodes", JSONArray())
                }
            )
        }
        val library = JSONObject().apply {
            put("version", 2)
            put("activeProfile", "p1")
            put("items", JSONArray(listOf(CatalogItem(1, MediaType.MOVIE, "Movie").toJson())))
            put("sources", JSONArray())
            put("profiles", libraryProfiles)
        }
        val playlists = JSONObject().put(
            "sources",
            JSONArray(listOf(IptvSource("iptv-1", "Playlist", "https://example/list.m3u").toJson()))
        )
        val livePrefs = JSONObject().put("favorites", JSONArray(listOf("chan-1")))
        val liveContinue = JSONObject().apply {
            put("channelId", "chan-1")
            put("channelName", "Channel")
            put("positionMs", 5_000L)
            put("savedAtMs", 100L)
        }
        return FullBackup.build(
            settings = settings,
            profiles = profiles,
            library = library,
            playlists = playlists,
            livePrefs = livePrefs,
            liveContinue = liveContinue,
            kidsApproved = setOf("movie-1")
        )
    }

    @Test
    fun roundTripKeepsEverySection() {
        val document = FullBackup.parse(sampleBackup())
        assertEquals("tmdb-key", document.settings.tmdbApiKey)
        assertEquals(1, document.settings.addons.size)
        assertEquals("https://addon.example/manifest.json", document.settings.addons.single().url)
        assertEquals(2, document.profiles.optJSONArray("profiles")?.length())
        assertEquals("p1", document.profiles.optString("activeProfile"))
        assertEquals(1, document.library.optJSONObject("profiles")?.optJSONObject("p1")
            ?.optJSONArray("favorites")?.length())
        assertEquals(1, document.playlists.optJSONArray("sources")?.length())
        assertEquals(listOf("chan-1"), document.livePrefs.optJSONArray("favorites")?.let { array ->
            (0 until array.length()).map { array.optString(it) }
        })
        assertNotNull(document.liveContinue)
        assertEquals("chan-1", document.liveContinue?.optString("channelId"))
        assertEquals(setOf("movie-1"), document.kidsApproved)
        assertEquals(2, document.summary.profiles)
        assertEquals(1, document.summary.favorites)
        assertEquals(2, document.summary.historyEntries)
        assertEquals(1, document.summary.libraryItems)
        assertEquals(1, document.summary.playlists)
        assertEquals(1, document.summary.addons)
        assertTrue(document.summary.hasLiveContinue)
    }

    @Test
    fun rejectsSettingsOnlyExport() {
        val oldExport = JSONObject().apply {
            put("app", "StreamLine Cinema")
            put("version", 1)
            put("settings", AppSettings().toJson())
        }.toString()
        val result = runCatching { FullBackup.parse(oldExport) }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("full backup") == true)
    }

    @Test
    fun rejectsMissingSections() {
        val root = JSONObject(sampleBackup())
        root.remove("library")
        val result = runCatching { FullBackup.parse(root.toString()) }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("library") == true)
    }

    @Test
    fun missingLiveContinueIsAllowed() {
        val root = JSONObject(sampleBackup())
        root.put("liveContinue", JSONObject.NULL)
        val document = FullBackup.parse(root.toString())
        assertFalse(document.summary.hasLiveContinue)
        assertEquals(null, document.liveContinue)
    }
}
