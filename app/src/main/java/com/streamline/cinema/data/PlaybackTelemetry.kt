package com.streamline.cinema.data

/**
 * Process-wide counters for playback recovery and the local proxy. Media3
 * already reports frame, bitrate and rebuffer counters in the stats panel;
 * these cover the paths Media3 cannot see: health-triggered recovery, the
 * loopback proxy's lease and cache behavior, and session URL memory blocks.
 */
object PlaybackTelemetry {
    enum class Counter(val label: String) {
        HEALTH_DRIFT("A/V drift"),
        HEALTH_DISCONTINUITY("Segment jump"),
        HEALTH_AUDIO_UNDERRUN("Audio underrun"),
        HEALTH_SOFTWARE_DECODER("Software decoder"),
        RECOVERY_ATTEMPT("Recovery attempts"),
        RECOVERY_PANEL("Failure panels"),
        PROXY_PLAYLIST_CACHE_HIT("Playlist cache hits"),
        PROXY_MEMORY_GONE("Gone-memory blocks"),
        PROXY_MEMORY_LIMITED("429-memory blocks"),
        PROXY_LEASE_RELEASED("Leases released"),
        PROXY_BROWSER_MASK("Browser-mask retries"),
        PROXY_UPSTREAM_GONE("Upstream 404/410"),
        PROXY_UPSTREAM_LIMITED("Upstream 429")
    }

    private val lock = Any()
    private val counters = HashMap<Counter, Long>()

    fun record(counter: Counter, amount: Long = 1L) {
        synchronized(lock) {
            counters[counter] = (counters[counter] ?: 0L) + amount
        }
    }

    fun count(counter: Counter): Long = synchronized(lock) { counters[counter] ?: 0L }

    fun reset() {
        synchronized(lock) { counters.clear() }
    }
}
