package com.streamline.cinema

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import com.streamline.cinema.data.ChannelHealthStore
import com.streamline.cinema.data.CinemaRepository
import com.streamline.cinema.data.FullBackup
import com.streamline.cinema.data.FullBackupSummary
import com.streamline.cinema.data.GuideIndexStore
import com.streamline.cinema.data.Http
import com.streamline.cinema.data.IntroDbClient
import com.streamline.cinema.data.IptvStore
import com.streamline.cinema.data.LiveContinueStore
import com.streamline.cinema.data.KidsLibraryRepository
import com.streamline.cinema.data.KidsModeManager
import com.streamline.cinema.data.LibraryStore
import com.streamline.cinema.data.LivePrefsStore
import com.streamline.cinema.data.ProfileStore
import com.streamline.cinema.data.SettingsStore
import com.streamline.cinema.data.StreamBadgeStore
import com.streamline.cinema.data.SubtitleOffsetStore
import com.streamline.cinema.data.TransportMemoryStore

class AppContainer(context: Context) {
    val settingsStore = SettingsStore(context)
    val profileStore = ProfileStore(context)
    val kidsMode = KidsModeManager(context, settingsStore, profileStore)
    val kidsLibraryRepository = KidsLibraryRepository(context)
    val libraryStore = LibraryStore(context)
    val iptvStore = IptvStore(context)
    val guideIndexStore = GuideIndexStore(context)
    val channelHealth = ChannelHealthStore(context)
    val livePrefs = LivePrefsStore(context)
    val liveContinue = LiveContinueStore(context)
    val badges = StreamBadgeStore(context)
    val transportMemory = TransportMemoryStore(context)
    val subtitleOffsets = SubtitleOffsetStore(context)
    val introDb = IntroDbClient(context.filesDir)
    val repository = CinemaRepository(context, settingsStore, libraryStore, iptvStore, guideIndexStore)

    fun exportFullBackup(): String = FullBackup.build(
        settings = settingsStore.settings.value,
        profiles = profileStore.backupJson(),
        library = libraryStore.backupJson(),
        playlists = iptvStore.backupJson(),
        livePrefs = livePrefs.backupJson(),
        liveContinue = liveContinue.backupJson(),
        kidsApproved = kidsMode.approved.value
    )

    fun restoreFullBackup(document: FullBackup.Document): FullBackupSummary {
        settingsStore.update { document.settings }
        profileStore.restoreBackup(document.profiles)
        libraryStore.restoreBackup(document.library)
        libraryStore.setActiveProfile(profileStore.active.value.id)
        iptvStore.restoreBackup(document.playlists)
        livePrefs.restoreBackup(document.livePrefs)
        liveContinue.restoreBackup(document.liveContinue)
        kidsMode.restoreApproved(document.kidsApproved)
        return document.summary
    }
}

// Coil's default memory cache is 25% of the heap. Poster rails run alongside a
// video decoder on 1 GB boxes, so artwork gets a smaller slice and lets the
// player keep its buffers.
private const val ARTWORK_MEMORY_CACHE_FRACTION = 0.08

class StreamLineApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        // Artwork goes through the app's HTTP stack so the configured DNS
        // resolver, UA and shared connection pool apply to posters too.
        .okHttpClient { Http.client }
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(ARTWORK_MEMORY_CACHE_FRACTION)
                .build()
        }
        // No crossfade: a rail is walked at key-repeat speed, and a 300 ms fade
        // per newly visible card reads as the row trailing the focus ring. The
        // artwork appears on the frame its bitmap is ready.
        .build()
}
