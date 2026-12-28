package com.streamline.cinema.ui.player

import android.provider.Settings
import androidx.media3.common.Player
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files

class NetworkRecoveryTest {

    private class FakeStore : CheckpointStore {
        var saved: PlaybackCheckpoint? = null
        var cleared = 0
        override suspend fun saveDurable(checkpoint: PlaybackCheckpoint) {
            saved = checkpoint
        }
        override suspend fun loadDurable(): PlaybackCheckpoint? = saved
        override suspend fun clearDurable() {
            cleared += 1
            saved = null
        }
    }

    private class FakeHooks : StreamRecoveryHooks {
        val aborted = mutableListOf<Unit>()
        val evicted = mutableListOf<Unit>()
        val clearedHosts = mutableListOf<String>()
        val reprepared = mutableListOf<Triple<Player, PlaybackCheckpoint, Boolean>>()
        override suspend fun abortActiveProxyStream() {
            aborted += Unit
        }
        override suspend fun evictHttpPools() {
            evicted += Unit
        }
        override fun clearSessionBackoff(host: String) {
            clearedHosts += host
        }
        override suspend fun reprepareMedia(
            player: Player,
            checkpoint: PlaybackCheckpoint,
            restorePosition: Boolean
        ) {
            reprepared += Triple(player, checkpoint, restorePosition)
        }
    }

    private fun fakePlayer(
        positionMs: Long = 0L,
        live: Boolean = false,
        mediaItemCount: Int = 0,
        onSeek: ((Long) -> Unit)? = null
    ): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java)
    ) { _, method, args ->
        when (method.name) {
            "isCurrentMediaItemLive" -> live
            "getCurrentPosition" -> positionMs
            "getMediaItemCount" -> mediaItemCount
            "seekTo" -> {
                (args?.firstOrNull() as? Long)?.let { onSeek?.invoke(it) }
                null
            }
            else -> defaultValue(method.returnType)
        }
    } as Player

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Character.TYPE -> '\u0000'
        else -> null
    }

    private fun checkpoint(
        isLive: Boolean = false,
        positionMs: Long = 42_000L,
        url: String = "https://cdn.example/live/index.m3u8",
        mediaId: String = "movie-1"
    ) = PlaybackCheckpoint(
        mediaId = mediaId,
        streamUrl = url,
        isLive = isLive,
        positionMs = positionMs,
        audioLanguage = "en",
        subtitleTrackId = null
    )

    private fun coordinator(
        store: CheckpointStore,
        hooks: StreamRecoveryHooks,
        transport: Boolean,
        clock: () -> Long = { 10_000L },
        guardMs: Long = 1_500L
    ) = CineStreamNetworkCoordinator(
        checkpointStore = store,
        recoveryHooks = hooks,
        antiStormGuardMs = guardMs,
        clock = clock,
        transportValidator = { transport },
        settingsLauncher = { false },
        parkedWaitMs = { 0L }
    )

    @Test
    fun liveCheckpointsDropThePositionAndVodClampsIt() {
        assertEquals(0L, checkpointPositionMs(isLive = true, positionMs = 90_000L))
        assertEquals(42_000L, checkpointPositionMs(isLive = false, positionMs = 42_000L))
        assertEquals(0L, checkpointPositionMs(isLive = false, positionMs = -5L))

        val store = FakeStore()
        val coord = coordinator(store, FakeHooks(), transport = true)
        val live = coord.captureCheckpoint(
            player = fakePlayer(positionMs = 90_000L, live = true),
            mediaId = "ch-1",
            streamUrl = "https://cdn.example/live/index.m3u8",
            isLive = true,
            audioLanguage = "en",
            subtitleTrackId = null
        )
        assertTrue(live.isLive)
        assertEquals(0L, live.positionMs)

        runBlocking {
            coord.persistCheckpoint(checkpoint(isLive = true, positionMs = 33_000L))
        }
        assertEquals(0L, store.saved?.positionMs)
        assertEquals(0L, store.saved?.toJson()?.getLong("positionMs"))
    }

    @Test
    fun checkpointJsonRoundTripsAndRejectsEmptyDocuments() {
        val original = checkpoint(
            isLive = false,
            positionMs = 75_000L,
            mediaId = "show-7-s2e3"
        ).copy(audioLanguage = "de", subtitleTrackId = "English")
        val decoded = PlaybackCheckpoint.fromJson(JSONObject(original.toJson().toString()))
        assertEquals(original.copy(savedAtMs = decoded!!.savedAtMs), decoded)
        assertNull(PlaybackCheckpoint.fromJson(JSONObject("{}")))
        assertNull(PlaybackCheckpoint.fromJson(JSONObject("""{"mediaId":"","streamUrl":""}""")))
    }

    @Test
    fun captureUsesTheMirroredPlayheadWhenThePlayerReportsZero() {
        val coord = coordinator(FakeStore(), FakeHooks(), transport = true)
        val vod = coord.captureCheckpoint(
            player = fakePlayer(positionMs = 0L, live = false),
            mediaId = "movie-1",
            streamUrl = "https://cdn.example/movie.m3u8",
            isLive = false,
            audioLanguage = "en",
            subtitleTrackId = null,
            fallbackPositionMs = 91_000L
        )
        assertEquals(91_000L, vod.positionMs)
        val live = coord.captureCheckpoint(
            player = fakePlayer(positionMs = 0L, live = false),
            mediaId = "ch-1",
            streamUrl = "https://cdn.example/live/index.m3u8",
            isLive = true,
            audioLanguage = null,
            subtitleTrackId = null,
            fallbackPositionMs = 91_000L
        )
        assertEquals(0L, live.positionMs)
    }

    @Test
    fun mismatchedMemoryCheckpointFallsBackToTheDurableOne() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val coord = coordinator(store, hooks, transport = true)
        val wanted = checkpoint(positionMs = 44_000L, mediaId = "movie-2", url = "https://cdn.example/m2.m3u8")
        store.saved = wanted
        // A checkpoint captured for another title stays in memory only.
        coord.captureCheckpoint(
            player = fakePlayer(positionMs = 10_000L),
            mediaId = "movie-1",
            streamUrl = "https://cdn.example/m1.m3u8",
            isLive = false,
            audioLanguage = null,
            subtitleTrackId = null
        )

        val restored = coord.restoreCheckpointIfNeeded(
            player = fakePlayer(mediaItemCount = 0),
            mediaId = "movie-2",
            streamUrl = "https://cdn.example/m2.m3u8"
        )
        assertEquals(44_000L, restored?.positionMs)
        assertEquals("movie-2", restored?.mediaId)
        assertEquals(1, hooks.reprepared.size)
        assertEquals("movie-2", hooks.reprepared.single().second.mediaId)
    }

    @Test
    fun durableCheckpointSurvivesReloadAndClear() = runBlocking {
        val dir = Files.createTempDirectory("playback-checkpoint").toFile()
        try {
            val file = File(dir, "playback_checkpoint.json")
            val store = PlaybackCheckpointStore(file)
            val saved = checkpoint(positionMs = 61_000L, mediaId = "movie-9")
            store.saveDurable(saved)
            val loaded = store.loadDurable()
            assertEquals(saved.copy(savedAtMs = loaded!!.savedAtMs), loaded)

            // A corrupt primary falls back to the previous atomic backup.
            store.saveDurable(saved.copy(positionMs = 62_000L))
            file.writeText("{broken")
            val recovered = store.loadDurable()
            assertEquals(61_000L, recovered?.positionMs)

            store.clearDurable()
            assertFalse(file.exists())
            assertNull(store.loadDurable())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun checkpointOnlyMatchesItsOwnMediaAndStream() {
        val saved = checkpoint(mediaId = "movie-1", url = "https://a.example/e.m3u8")
        assertTrue(saved.matchesSession("movie-1", "https://a.example/e.m3u8"))
        assertFalse(saved.matchesSession("movie-2", "https://a.example/e.m3u8"))
        assertFalse(saved.matchesSession("movie-1", "https://b.example/e.m3u8"))
        assertFalse(checkpoint(mediaId = "", url = "").matchesSession("movie-1", null))
    }

    @Test
    fun offlineResetStopsAtTheSettingsFallback() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val coord = coordinator(store, hooks, transport = false)
        val saved = checkpoint(positionMs = 42_000L)

        coord.resetNetworkInApp(fakePlayer(), saved)

        assertEquals(NetworkResetStatus.OFFLINE_FALLBACK_READY, coord.uiState.value.status)
        assertTrue(coord.uiState.value.showOpenSettingsButton)
        assertEquals(1, hooks.aborted.size)
        assertEquals(1, hooks.evicted.size)
        assertTrue(hooks.reprepared.isEmpty())
        assertEquals(saved.copy(savedAtMs = store.saved!!.savedAtMs), store.saved)
        assertTrue(hooks.clearedHosts.contains("cdn.example"))
    }

    @Test
    fun onlineResetRestoresVodPositionButLiveStartsAtTheEdge() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val coord = coordinator(store, hooks, transport = true)
        val player = fakePlayer()

        coord.resetNetworkInApp(player, checkpoint(isLive = false, positionMs = 75_000L))
        assertEquals(NetworkResetStatus.RECONNECTED, coord.uiState.value.status)
        assertEquals("Reconnected at 01:15", coord.uiState.value.statusMessage)
        assertFalse(coord.uiState.value.showOpenSettingsButton)
        assertEquals(1, hooks.reprepared.size)
        assertTrue(hooks.reprepared.single().third)

        hooks.reprepared.clear()
        coord.resetNetworkInApp(player, checkpoint(isLive = true, positionMs = 75_000L))
        assertEquals("Reconnected to live stream", coord.uiState.value.statusMessage)
        assertFalse(hooks.reprepared.single().third)
        assertEquals(0L, hooks.reprepared.single().second.positionMs)
    }

    @Test
    fun sameHostResetIsGuardedAfterTheFirstAttempt() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        var now = 10_000L
        val coord = coordinator(store, hooks, transport = true, clock = { now }, guardMs = 1_500L)
        val saved = checkpoint(url = "https://cdn.example/a.m3u8")

        coord.resetNetworkInApp(fakePlayer(), saved)
        assertEquals(1, hooks.clearedHosts.size)

        // Rapid second reset is held for the guard window and does not clear
        // the provider's 429 backoff again.
        now += 200L
        coord.resetNetworkInApp(fakePlayer(), saved)
        assertEquals(1, hooks.clearedHosts.size)
        assertEquals(2, hooks.reprepared.size)

        // After the window, another host attempt may clear its backoff.
        now += 1_500L
        coord.resetNetworkInApp(fakePlayer(), saved)
        assertEquals(2, hooks.clearedHosts.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun parkedStreamKeepsIts429WaitAndRepreparesAfterItEnds() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val coord = CineStreamNetworkCoordinator(
            checkpointStore = store,
            recoveryHooks = hooks,
            antiStormGuardMs = 1_500L,
            clock = { 10_000L },
            transportValidator = { true },
            settingsLauncher = { false },
            parkedWaitMs = { 30_000L }
        )
        val saved = checkpoint(url = "https://cdn.example/live/index.m3u8")

        coord.resetNetworkInApp(fakePlayer(), saved)

        // The parked URL keeps its 429 wait: the backoff is not cleared and the
        // re-prepare waits for the whole parked window.
        assertTrue(hooks.clearedHosts.isEmpty())
        assertEquals(1, hooks.reprepared.size)
        assertEquals(30_000L, testScheduler.currentTime)
        assertEquals(NetworkResetStatus.RECONNECTED, coord.uiState.value.status)
        assertEquals("Reconnected at 00:42", coord.uiState.value.statusMessage)
    }

    @Test
    fun returningFromSettingsReconnectsOnlyOnValidatedTransport() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val offline = coordinator(store, hooks, transport = false)
        val saved = checkpoint(positionMs = 30_000L)
        assertFalse(offline.reconnectAfterSettings(fakePlayer(), saved))
        assertEquals(NetworkResetStatus.OFFLINE_FALLBACK_READY, offline.uiState.value.status)
        assertEquals("Still offline — Open Wi-Fi Settings", offline.uiState.value.statusMessage)
        assertTrue(offline.uiState.value.showOpenSettingsButton)
        assertTrue(hooks.reprepared.isEmpty())

        val online = coordinator(store, hooks, transport = true)
        assertTrue(online.reconnectAfterSettings(fakePlayer(), saved))
        assertEquals(NetworkResetStatus.RECONNECTED, online.uiState.value.status)
        assertEquals(1, hooks.reprepared.size)
    }

    @Test
    fun restoreOnlyRepreparesAnEmptyPlayerAndClearsStoredCopy() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val coord = coordinator(store, hooks, transport = true)
        val saved = checkpoint(positionMs = 55_000L, mediaId = "movie-3", url = "https://cdn.example/m.m3u8")
        coord.persistCheckpoint(saved)
        assertEquals(1, store.saved?.positionMs?.let { 1 } ?: 0)

        val empty = fakePlayer(mediaItemCount = 0)
        assertNotNull(coord.restoreCheckpointIfNeeded(empty, "movie-3", "https://cdn.example/m.m3u8"))
        assertEquals(1, hooks.reprepared.size)
        assertTrue(hooks.reprepared.single().third)

        hooks.reprepared.clear()
        val loaded = fakePlayer(mediaItemCount = 1)
        assertNotNull(coord.restoreCheckpointIfNeeded(loaded, "movie-3", "https://cdn.example/m.m3u8"))
        assertTrue(hooks.reprepared.isEmpty())
        assertNull(coord.restoreCheckpointIfNeeded(loaded, "movie-4", "https://cdn.example/m.m3u8"))

        coord.clearStoredCheckpoint()
        assertEquals(1, store.cleared)
        assertNull(coord.restoreCheckpointIfNeeded(loaded, "movie-3", "https://cdn.example/m.m3u8"))
    }

    @Test
    fun emptyPlayerRestoreAppliesTheCheckpointPosition() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val coord = coordinator(store, hooks, transport = true)
        val saved = checkpoint(isLive = true, positionMs = 88_000L, mediaId = "live-1")
        coord.persistCheckpoint(saved)

        val empty = fakePlayer(mediaItemCount = 0)
        val restored = coord.restoreCheckpointIfNeeded(
            empty,
            "live-1",
            "https://cdn.example/live/index.m3u8"
        )
        assertNotNull(restored)
        assertFalse(hooks.reprepared.single().third)
        assertEquals(0L, hooks.reprepared.single().second.positionMs)
    }

    @Test
    fun settingsFallbackPersistsBeforeLaunchingAndWalksTheIntentChain() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        var savedBeforeLaunch: PlaybackCheckpoint? = null
        val attempts = mutableListOf<String>()
        val coord = CineStreamNetworkCoordinator(
            checkpointStore = store,
            recoveryHooks = hooks,
            antiStormGuardMs = 1_500L,
            clock = { 1_000L },
            transportValidator = { false },
            settingsLauncher = { action ->
                savedBeforeLaunch = store.saved
                attempts += action
                action == Settings.ACTION_SETTINGS
            },
            parkedWaitMs = { 0L }
        )
        val saved = checkpoint(positionMs = 12_345L)

        assertTrue(coord.openWiFiSettingsWithCheckpoint(saved))

        assertEquals(
            listOf(
                Settings.ACTION_WIFI_SETTINGS,
                Settings.ACTION_WIRELESS_SETTINGS,
                Settings.ACTION_SETTINGS
            ),
            attempts
        )
        assertEquals(saved.copy(savedAtMs = savedBeforeLaunch!!.savedAtMs), savedBeforeLaunch)
        assertEquals(1, hooks.aborted.size)
        assertEquals(1, hooks.evicted.size)
        assertEquals(NetworkResetStatus.IDLE, coord.uiState.value.status)
    }

    @Test
    fun failedSettingsLaunchKeepsThePersistedCheckpointAndShowsFallback() = runTest {
        val store = FakeStore()
        val hooks = FakeHooks()
        val coord = CineStreamNetworkCoordinator(
            checkpointStore = store,
            recoveryHooks = hooks,
            antiStormGuardMs = 1_500L,
            clock = { 1_000L },
            transportValidator = { false },
            settingsLauncher = { false },
            parkedWaitMs = { 0L }
        )
        val saved = checkpoint(isLive = true, positionMs = 60_000L)

        assertFalse(coord.openWiFiSettingsWithCheckpoint(saved))
        assertEquals(NetworkResetStatus.OFFLINE_FALLBACK_READY, coord.uiState.value.status)
        assertEquals("Unable to open TV network settings", coord.uiState.value.statusMessage)
        assertTrue(coord.uiState.value.showOpenSettingsButton)
        assertEquals(0L, store.saved?.positionMs)
        assertTrue(hooks.aborted.isEmpty())
        assertTrue(hooks.evicted.isEmpty())
    }

    @Test
    fun statusBannerClearsWithoutDroppingTheLastCheckpoint() {
        val store = FakeStore()
        val coord = coordinator(store, FakeHooks(), transport = false)
        runTest {
            coord.resetNetworkInApp(fakePlayer(), checkpoint())
        }
        assertEquals(NetworkResetStatus.OFFLINE_FALLBACK_READY, coord.uiState.value.status)
        coord.clearStatusBanner()
        assertEquals(NetworkResetStatus.IDLE, coord.uiState.value.status)
        assertNull(coord.uiState.value.statusMessage)
        assertFalse(coord.uiState.value.showOpenSettingsButton)
        assertNotNull(coord.uiState.value.lastCheckpoint)
    }
}
