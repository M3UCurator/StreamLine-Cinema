package com.streamline.cinema.data

import android.content.Context
import coil.Coil
import com.streamline.cinema.StreamLineApp
import java.io.File

data class CacheBreakdown(
    val imagesBytes: Long = 0L,
    val scratchBytes: Long = 0L,
    val channelBytes: Long = 0L,
    val guideIndexBytes: Long = 0L,
    val introDbBytes: Long = 0L,
    val transportMemoryBytes: Long = 0L,
    val channelHealthBytes: Long = 0L,
    val episodeBytes: Long = 0L,
    val logBytes: Long = 0L
) {
    val totalBytes: Long get() = imagesBytes + scratchBytes + channelBytes + guideIndexBytes +
        introDbBytes + transportMemoryBytes + channelHealthBytes + episodeBytes + logBytes
}

/**
 * Clears the disposable caches used by the UI: Coil's memory/disk image cache,
 * everything under the app cache directories (HTTP scratch files, decoded
 * bitmaps), and the derived cache files kept in filesDir (IPTV channel lists,
 * guide index, intro skip segments, transport verdicts, channel health and
 * parked stream URLs). Library data and settings are never touched.
 */
object CacheCleaner {

    fun sizeBytes(context: Context): Long = cacheDirs(context).sumOf(::dirSize)

    fun breakdown(context: Context): CacheBreakdown {
        val app = context.applicationContext as? StreamLineApp
        return CacheBreakdown(
            imagesBytes = runCatching { Coil.imageLoader(context).diskCache?.size ?: 0L }
                .getOrDefault(0L),
            scratchBytes = sizeBytes(context),
            channelBytes = runCatching { app?.container?.iptvStore?.channelCacheBytes() ?: 0L }
                .getOrDefault(0L),
            guideIndexBytes = runCatching { app?.container?.guideIndexStore?.sizeBytes() ?: 0L }
                .getOrDefault(0L),
            episodeBytes = runCatching { app?.container?.libraryStore?.episodeCacheBytes() ?: 0L }
                .getOrDefault(0L),
            logBytes = logFilesBytes(context),
            introDbBytes = runCatching { dirSize(File(context.applicationContext.filesDir, "introdb")) }
                .getOrDefault(0L),
            transportMemoryBytes = runCatching {
                File(context.applicationContext.filesDir, "transport_memory.json").takeIf { it.exists() }?.length() ?: 0L
            }.getOrDefault(0L),
            channelHealthBytes = runCatching {
                File(context.applicationContext.filesDir, "channel_health.json").takeIf { it.exists() }?.length() ?: 0L
            }.getOrDefault(0L)
        )
    }

    fun clear(context: Context): Long {
        val before = breakdown(context).totalBytes
        clearImageFiles(context)
        cacheDirs(context).forEach { dir ->
            dir.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        }
        val app = context.applicationContext as? StreamLineApp
        runCatching { app?.container?.iptvStore?.clearChannelCaches() }
        runCatching { app?.container?.guideIndexStore?.clear() }
        runCatching { clearIntroDb(context) }
        runCatching { app?.container?.transportMemory?.clear() }
        runCatching { app?.container?.channelHealth?.clear() }
        runCatching { app?.container?.repository?.clearCaches() }
        runCatching { clearEpisodes(context) }
        runCatching { clearLogs(context) }
        val after = breakdown(context).totalBytes
        return (before - after).coerceAtLeast(0)
    }

    fun clearImages(context: Context): Long {
        val before = runCatching { Coil.imageLoader(context).diskCache?.size ?: 0L }.getOrDefault(0L)
        clearImageFiles(context)
        val after = runCatching { Coil.imageLoader(context).diskCache?.size ?: 0L }.getOrDefault(0L)
        return (before - after).coerceAtLeast(0)
    }

    fun clearIntroDb(context: Context): Long {
        val app = context.applicationContext as? StreamLineApp
        val dir = File(context.applicationContext.filesDir, "introdb")
        val before = runCatching { dirSize(dir) }.getOrDefault(0L)
        runCatching { app?.container?.introDb?.clear() }
        return (before - runCatching { dirSize(dir) }.getOrDefault(0L)).coerceAtLeast(0)
    }

    fun clearIptvChannelCaches(context: Context): Long {
        val app = context.applicationContext as? StreamLineApp ?: return 0L
        val store = app.container.iptvStore
        val before = runCatching { store.channelCacheBytes() }.getOrDefault(0L)
        runCatching { store.clearChannelCaches() }
        return (before - runCatching { store.channelCacheBytes() }.getOrDefault(0L)).coerceAtLeast(0)
    }

    fun clearGuideIndex(context: Context): Long {
        val app = context.applicationContext as? StreamLineApp ?: return 0L
        val before = runCatching { app.container.guideIndexStore.sizeBytes() }.getOrDefault(0L)
        runCatching { app.container.guideIndexStore.clear() }
        return before.coerceAtLeast(0)
    }

    fun clearEpisodes(context: Context): Long {
        val app = context.applicationContext as? StreamLineApp ?: return 0L
        val before = runCatching { app.container.libraryStore.episodeCacheBytes() }.getOrDefault(0L)
        if (before == 0L) return 0L
        runCatching { app.container.libraryStore.clearEpisodeCache() }
        val after = runCatching { app.container.libraryStore.episodeCacheBytes() }.getOrDefault(0L)
        return (before - after).coerceAtLeast(0)
    }

    fun clearLogs(context: Context): Long {
        val files = logFiles(context)
        val before = files.sumOf { it.length() }
        files.forEach { runCatching { it.delete() } }
        return before.coerceAtLeast(0)
    }

    fun clearIfEnabled(context: Context) {
        val app = context.applicationContext as? StreamLineApp ?: return
        if (!app.container.settingsStore.settings.value.clearCacheOnExit) return
        // Clear synchronously enough to survive process teardown: a fire-and-forget
        // thread can be killed before it finishes and leave stale cache behind.
        val worker = Thread { clear(context) }
        worker.start()
        // Wait briefly so the common case finishes before the process exits, but
        // do not hold the activity open for a full clear of a large cache.
        runCatching { worker.join(CLEAR_TIMEOUT_MS) }
    }

    private val CLEAR_TIMEOUT_MS = 2_000L

    private fun clearImageFiles(context: Context) {
        runCatching {
            val loader = Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
    }

    private fun cacheDirs(context: Context): List<File> =
        listOfNotNull(context.cacheDir, context.externalCacheDir).distinct()

    private fun logFiles(context: Context): List<File> =
        listOfNotNull(context.cacheDir, context.filesDir, context.externalCacheDir)
            .flatMap { dir -> dir.listFiles { file -> file.isFile && file.extension.equals("log", true) }.orEmpty().toList() }
            .distinct()

    private fun logFilesBytes(context: Context): Long = logFiles(context).sumOf { it.length() }

    private fun dirSize(dir: File): Long =
        if (!dir.exists()) 0L else dir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
}
