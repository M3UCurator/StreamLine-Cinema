package com.streamline.cinema.data

import kotlin.math.min

/**
 * Small pacing gate for full playlist/guide downloads. A full M3U or XMLTV
 * refresh is expensive and providers rate-limit it with HTTP 429, so automatic
 * callers reuse the last result inside [minIntervalMs] and wait out a
 * Retry-After window after a rate limit.
 */
internal class RefreshPacer(
    private val minIntervalMs: Long,
    private val maxBackoffMs: Long
) {
    private val lockedUntil = HashMap<String, Long>()
    private val rateLimitedUntil = HashMap<String, Long>()

    /** True when the cached result is still fresh enough to skip a download. */
    @Synchronized
    fun shouldSkip(key: String, nowMs: Long, lastLoadedAtMs: Long): Boolean {
        if (lastLoadedAtMs > 0L && nowMs - lastLoadedAtMs < minIntervalMs) return true
        val until = lockedUntil[key] ?: return false
        if (until <= nowMs) {
            lockedUntil.remove(key)
            return false
        }
        return true
    }

    /** Remaining wait for a parked key, or 0 when it may be dialled again. */
    @Synchronized
    fun waitMs(key: String, nowMs: Long): Long {
        val until = lockedUntil[key] ?: return 0L
        if (until <= nowMs) {
            lockedUntil.remove(key)
            return 0L
        }
        return until - nowMs
    }

    /** Remaining HTTP 429 wait; explicit refreshes still respect this. */
    @Synchronized
    fun rateLimitedWaitMs(key: String, nowMs: Long): Long {
        val until = rateLimitedUntil[key] ?: return 0L
        if (until <= nowMs) {
            rateLimitedUntil.remove(key)
            return 0L
        }
        return until - nowMs
    }

    @Synchronized
    fun noteSuccess(key: String) {
        lockedUntil.remove(key)
        rateLimitedUntil.remove(key)
    }

    @Synchronized
    fun noteFailure(key: String, nowMs: Long) {
        val wait = min(minIntervalMs, 60_000L).coerceAtLeast(1_000L)
        lockedUntil[key] = nowMs + wait
    }

    @Synchronized
    fun noteRateLimited(key: String, nowMs: Long, retryAfterMs: Long? = null) {
        val wait = (retryAfterMs ?: 60_000L).coerceIn(5_000L, maxBackoffMs)
        lockedUntil[key] = nowMs + wait
        rateLimitedUntil[key] = nowMs + wait
    }
}

/**
 * Proxy-side HLS playlist refresh pacing.
 *
 * Media3/VLC already reload a live media playlist at roughly its target
 * duration. When a reload arrives too soon, or the previous reload was a
 * no-op (same media sequence and segment list), serving the cached rewrite
 * avoids another upstream request and makes the next client reload land later.
 * The interval is half the target duration for short/low-latency segments and
 * one target duration otherwise, then grows slightly for repeated no-op polls.
 */
internal class PlaylistRefreshGate(
    private val maxEntries: Int = 64,
    private val maxWaitMs: Long = 30_000L
) {
    private data class Entry(
        val nextAllowedAtMs: Long,
        val signature: String,
        val body: ByteArray,
        val noOpCount: Int
    )

    private val entries = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    /** Cached rewritten playlist when the upstream should not be dialled yet. */
    @Synchronized
    fun cached(key: String, nowMs: Long): ByteArray? {
        val entry = entries[key] ?: return null
        val wait = entry.nextAllowedAtMs - nowMs
        if (wait <= 0L || wait > maxWaitMs) return null
        return entry.body
    }

    /** Records one successful upstream playlist fetch and its next poll time. */
    @Synchronized
    fun record(key: String, body: ByteArray, nowMs: Long) {
        val text = String(body, Charsets.UTF_8)
        val targetMs = targetDurationMs(text) ?: DEFAULT_TARGET_MS
        val base = if (targetMs <= SHORT_SEGMENT_MS) targetMs / 2 else targetMs
        val signature = playlistSignature(text)
        val previous = entries[key]
        val noOpCount = if (previous != null && previous.signature == signature) {
            min(previous.noOpCount + 1, MAX_NOOP_GROWTH)
        } else {
            0
        }
        val factor = 1.0 + NOOP_GROWTH_STEP * noOpCount
        val interval = (base * factor).toLong().coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        entries[key] = Entry(nowMs + interval, signature, body.copyOf(), noOpCount)
    }

    @Synchronized
    fun clear() = entries.clear()

    /** Drops cached playlists for one stream without touching other streams. */
    @Synchronized
    fun clearStream(streamId: String) {
        val prefix = "$streamId|"
        entries.keys.removeAll { it.startsWith(prefix) }
    }

    internal companion object {
        const val DEFAULT_TARGET_MS = 6_000L
        const val SHORT_SEGMENT_MS = 2_000L
        const val MIN_INTERVAL_MS = 1_000L
        const val MAX_INTERVAL_MS = 30_000L
        const val MAX_NOOP_GROWTH = 4
        const val NOOP_GROWTH_STEP = 0.25
    }
}

/** Parses `#EXT-X-TARGETDURATION:<seconds>` from a media playlist. */
internal fun targetDurationMs(playlist: String): Long? {
    val raw = TARGET_DURATION.find(playlist)?.groupValues?.getOrNull(1) ?: return null
    val seconds = raw.toDoubleOrNull() ?: return null
    if (seconds <= 0.0 || seconds.isNaN()) return null
    return (seconds * 1_000.0).toLong()
}

/**
 * Identity of the changing part of a media playlist: media sequence, and every
 * segment/init/key line plus its EXTINF duration. Comments and the target
 * duration alone do not make a refresh meaningful.
 */
internal fun playlistSignature(playlist: String): String {
    val mediaSequence = MEDIA_SEQUENCE.find(playlist)?.groupValues?.getOrNull(1).orEmpty()
    val parts = ArrayList<String>()
    var lastInf = ""
    playlist.lineSequence().forEach { raw ->
        val line = raw.trim()
        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> lastInf = line
            line.isEmpty() || line.startsWith("#") -> Unit
            else -> {
                parts += lastInf + "|" + line
                lastInf = ""
            }
        }
    }
    return mediaSequence + "|" + parts.joinToString("\n")
}

private val TARGET_DURATION = Regex("#EXT-X-TARGETDURATION:\\s*([0-9]+(?:\\.[0-9]+)?)", RegexOption.IGNORE_CASE)
private val MEDIA_SEQUENCE = Regex("#EXT-X-MEDIA-SEQUENCE:\\s*([0-9]+)", RegexOption.IGNORE_CASE)
