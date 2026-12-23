package com.streamline.cinema.ui.player

import android.content.Context
import android.os.Build
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.streamline.cinema.data.StreamUrls
import dev.jdtech.mpv.MPVLib
import kotlin.math.roundToLong

private const val MPV_AUDIO_ID_PREFIX = "mpv-audio-"
private const val MPV_TEXT_ID_PREFIX = "mpv-text-"

/**
 * libmpv engine: mpv is driven directly with its own demuxer/decoder stack,
 * which plays containers and feeds Media3 rejects. Rendering and subtitles go
 * through mpv's gpu/libass output on the attached surface.
 */
@OptIn(UnstableApi::class)
internal class MpvEnginePlayer(
    context: Context,
    private val userAgent: String,
    private val headers: Map<String, String>,
    isLive: Boolean,
    cacheSeconds: Int,
    private val budget: ByteBudget?,
    private val backBufferMs: Int,
    private val hlsBitrate: String?,
    private val amlogicFix: Boolean
) : NativeEnginePlayer(context.applicationContext, isLive) {

    // The bundled FFmpeg has no Android CA store, so https origins fail at the
    // TLS handshake; every secure stream has to arrive through the loopback proxy.
    override val canPlayDirectHttps: Boolean get() = false

    private val requestHeaders = StreamUrls.sanitize(headers)
    private val mpv = requireNotNull(MPVLib.create(context.applicationContext)) {
        "libmpv could not create a player"
    }
    private var stopping = false
    private var loaded = false
    private val pendingSubtitles = mutableListOf<PendingSubtitle>()

    private data class PendingSubtitle(
        val url: String,
        val title: String?,
        val language: String?,
        val selected: Boolean
    )

    private val observer = object : MPVLib.EventObserver {
        override fun event(ev: Int) {
            android.util.Log.d("StreamLine:engine", "mpv event $ev")
            when (ev) {
                MPVLib.MpvEvent.MPV_EVENT_START_FILE -> {
                    loaded = false
                    engineBuffering(true)
                }
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    loaded = true
                    engineReady()
                    // Set the delay again after loadfile so a new file always
                    // starts with this session's subtitle sync.
                    setEngineSubtitleDelay(subtitleDelayMs)
                    attachPendingSubtitles()
                    refreshTracks()
                    // Re-apply the facade's track selection (including a subtitle
                    // track chosen after an Off -> On toggle) now that the track
                    // list has been published.
                    applyCurrentTrackSelection()
                    updateVideoSize()
                }
                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    engineReady()
                    refreshTracks()
                    applyCurrentTrackSelection()
                }
                MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> updateVideoSize()
                MPVLib.MpvEvent.MPV_EVENT_END_FILE -> {
                    when {
                        stopping -> {
                            stopping = false
                            engineStopped()
                        }
                        eofReached() -> engineEnded()
                        // Any other END_FILE is a failure, including an open
                        // error before FILE_LOADED. Report it now instead of
                        // leaving the player buffering for the tune watchdog.
                        else -> engineFailed("MPV could not play this stream.")
                    }
                }
            }
        }

        override fun eventProperty(name: String) {
            when (name) {
                "track-list" -> refreshTracks()
                "paused-for-cache" -> if (loaded) {
                    val paused = runCatching { mpv.getPropertyBoolean("paused-for-cache") }
                        .getOrNull() == true
                    engineBuffering(paused)
                }
            }
        }

        override fun eventProperty(name: String, value: Long) = Unit

        override fun eventProperty(name: String, value: Double) = Unit

        override fun eventProperty(name: String, value: Boolean) = Unit

        override fun eventProperty(name: String, value: String) = Unit
    }

    init {
        mpv.setOptionString("terminal", "no")
        mpv.setOptionString("idle", "yes")
        mpv.setOptionString("keep-open", "no")
        // The Amlogic fix pins MediaCodec's direct output instead of letting
        // auto-safe negotiate; that is the path the vendor firmware parses.
        mpv.setOptionString("hwdec", if (amlogicFix) "mediacodec" else "auto-safe")
        mpv.setOptionString("vo", "gpu")
        mpv.setOptionString("cache", "yes")
        // Follows Settings → Video buffer size; before the tier existed mpv
        // always held 10 s, which is what BALANCED still maps to.
        mpv.setOptionString("cache-secs", cacheSeconds.toString())
        if (hlsBitrate != null) {
            mpv.setOptionString("hls-bitrate", hlsBitrate)
        }
        android.util.Log.i(
            "StreamLine:engine",
            "mpv cache-secs=$cacheSeconds hls-bitrate=${hlsBitrate ?: "max"} " +
                "amlogic=$amlogicFix hwdec=" +
                (if (amlogicFix) "mediacodec" else "auto-safe")
        )
        // Size the demuxer byte cap from cache-secs so the configured time
        // window can actually fill. A resolved byte budget still caps it for
        // low-RAM boxes. VOD keeps the same rewind tail as the built-in player
        // (profile window back buffer); live keeps no rewind tail at all.
        val maxBytes = mpvDemuxerBytes(cacheSeconds, budget)
        val backBytes = if (isLive) 0L else mpvBackBufferBytes(
            cacheSeconds,
            backBufferMs,
            budget
        )
        mpv.setOptionString("demuxer-max-bytes", maxBytes.toString())
        mpv.setOptionString("demuxer-max-back-bytes", backBytes.toString())
        android.util.Log.i(
            "StreamLine:engine",
            "mpv demuxer bytes=$maxBytes back=$backBytes (" +
                (budget?.let(::describeByteBudget) ?: "cache window $cacheSeconds s") + ")"
        )
        // FFmpeg probes every variant of a master playlist before the first
        // frame. The 5 MB / 5 s defaults make that probe read large chunks of
        // each rendition through the loopback proxy (nearly a minute on slow
        // devices); 128 KB / 2 s is enough to detect HLS codecs.
        mpv.setOptionString("demuxer-lavf-probesize", "131072")
        mpv.setOptionString("demuxer-lavf-analyzeduration", "2")
        mpv.setOptionString("network-timeout", "15")
        mpv.setOptionString("user-agent", effectiveUserAgent(requestHeaders, userAgent))
        headerFields(userAgent, requestHeaders)?.let { mpv.setOptionString("http-header-fields", it) }
        mpv.setOptionString("ytdl", "no")
        mpv.addObserver(observer)
        mpv.init()
        // Position and duration are polled from the OSD tick; observing them
        // here only bought a no-op JNI callback several times a second.
        mpv.observeProperty("track-list", MPVLib.MpvFormat.MPV_FORMAT_NONE)
        // Report cache refills as BUFFERING like VLC and Media3 do, so the
        // live stall watchdog applies its 30 s buffering grace to mpv too.
        mpv.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_NONE)
    }

    private fun headerFields(userAgent: String, headers: Map<String, String>): String? {
        val fields = buildList {
            add("User-Agent: ${effectiveUserAgent(headers, userAgent)}")
            headers.forEach { (key, value) ->
                if (!key.equals("User-Agent", true)) add("$key: $value")
            }
        }
        return fields.joinToString(",").takeIf { it.isNotBlank() }
    }

    /** An addon pipe UA wins over the app-wide UA, as in the Media3 data source. */
    private fun effectiveUserAgent(headers: Map<String, String>, fallback: String): String =
        headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: fallback

    private fun eofReached(): Boolean =
        runCatching { mpv.getPropertyBoolean("eof-reached") }.getOrNull() == true

    private fun updateVideoSize() {
        val width = runCatching { mpv.getPropertyInt("width") }.getOrNull() ?: return
        val height = runCatching { mpv.getPropertyInt("height") }.getOrNull() ?: return
        engineVideoSize(width, height)
    }

    /** Container-declared rate, which is what display matching needs. */
    private fun sourceFrameRate(): Float =
        runCatching { mpv.getPropertyDouble("container-fps") }
            .getOrNull()
            ?.takeIf { it > 0.0 && !it.isNaN() }
            ?.toFloat()
            ?: 0f

    private fun attachPendingSubtitles() {
        if (pendingSubtitles.isEmpty()) return
        pendingSubtitles.forEach { subtitle ->
            val args = mutableListOf(
                "sub-add",
                subtitle.url,
                if (subtitle.selected) "select" else "auto"
            )
            // mpv accepts a title (and then a language) after the flags. Omit
            // both when the configuration carries no label so positional
            // arguments never shift.
            subtitle.title?.takeIf { it.isNotBlank() }?.let { title ->
                args += title
                subtitle.language?.takeIf { it.isNotBlank() }?.let { args += it }
            }
            runCatching { mpv.command(args.toTypedArray()) }
        }
        pendingSubtitles.clear()
    }

    private fun refreshTracks() {
        val groups = mutableListOf<Tracks.Group>()
        val width = runCatching { mpv.getPropertyInt("width") }.getOrNull() ?: 0
        val height = runCatching { mpv.getPropertyInt("height") }.getOrNull() ?: 0
        if (width > 0 && height > 0) {
            groups += videoTrackGroup(width, height, sourceFrameRate())
        }
        val count = runCatching { mpv.getPropertyInt("track-list/count") }.getOrNull() ?: 0
        for (index in 0 until count) {
            val type = runCatching { mpv.getPropertyString("track-list/$index/type") }
                .getOrNull() ?: continue
            val id = runCatching { mpv.getPropertyInt("track-list/$index/id") }
                .getOrNull() ?: continue
            if (id < 0) continue
            val title = runCatching { mpv.getPropertyString("track-list/$index/title") }
                .getOrNull()
            val language = runCatching { mpv.getPropertyString("track-list/$index/lang") }
                .getOrNull()
            val selected = runCatching { mpv.getPropertyBoolean("track-list/$index/selected") }
                .getOrNull() == true
            when (type) {
                "audio" -> groups += trackGroup(
                    id = "$MPV_AUDIO_ID_PREFIX$id",
                    label = title,
                    language = language,
                    mimeType = "audio/mpeg",
                    selected = selected
                )
                "sub" -> groups += trackGroup(
                    id = "$MPV_TEXT_ID_PREFIX$id",
                    label = title,
                    language = language,
                    mimeType = "text/vtt",
                    selected = selected
                )
            }
        }
        engineTracks(Tracks(groups))
    }

    override fun startEngine(item: MediaItem, play: Boolean) {
        val url = item.localConfiguration?.uri?.toString() ?: return
        android.util.Log.d("StreamLine:engine", "mpv loadfile $url play=$play")
        stopping = false
        loaded = false
        pendingSubtitles.clear()
        val configs = item.localConfiguration?.subtitleConfigurations.orEmpty()
        val defaultIndex = configs.indexOfFirst {
            (it.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0
        }
        val selectIndex = if (defaultIndex >= 0) defaultIndex else 0
        val maySelect = !subtitlesDisabled()
        configs.forEachIndexed { index, subtitle ->
            pendingSubtitles += PendingSubtitle(
                url = subtitle.uri.toString(),
                title = subtitle.label,
                language = subtitle.language,
                selected = maySelect && index == selectIndex
            )
        }
        mpv.command(arrayOf("loadfile", url, "replace"))
        mpv.setPropertyBoolean("pause", !play)
    }

    override fun setEnginePlayWhenReady(play: Boolean) {
        runCatching { mpv.setPropertyBoolean("pause", !play) }
    }

    override fun seekEngineTo(positionMs: Long) {
        runCatching { mpv.setPropertyDouble("time-pos", positionMs / 1000.0) }
    }

    override fun setEngineSpeed(speed: Float) {
        runCatching { mpv.setPropertyDouble("speed", speed.toDouble()) }
    }

    override fun setEngineVolume(volume: Float) {
        runCatching { mpv.setPropertyDouble("volume", (volume * 100f).toDouble()) }
    }

    override fun setEngineSubtitleDelay(offsetMs: Long) {
        runCatching { mpv.setPropertyDouble("sub-delay", offsetMs / 1000.0) }
    }

    override fun stopEngine() {
        stopping = true
        runCatching { mpv.command(arrayOf("stop")) }
    }

    override fun releaseEngine() {
        runCatching { mpv.removeObserver(observer) }
        runCatching { mpv.detachSurface() }
        runCatching { mpv.destroy() }
    }

    override fun enginePositionMs(): Long {
        if (!loaded) return -1L
        val seconds = runCatching { mpv.getPropertyDouble("time-pos") }.getOrNull() ?: return -1L
        if (seconds.isNaN() || seconds < 0) return -1L
        return (seconds * 1000.0).roundToLong()
    }

    override fun engineDurationMs(): Long {
        if (!loaded) return -1L
        val seconds = runCatching { mpv.getPropertyDouble("duration") }.getOrNull() ?: return -1L
        if (seconds.isNaN() || seconds <= 0) return -1L
        return (seconds * 1000.0).roundToLong()
    }

    override fun onSurfaceAvailable(surface: Surface) {
        runCatching { mpv.attachSurface(surface) }
    }

    override fun onSurfaceResized(width: Int, height: Int) = Unit

    override fun onSurfaceLost() {
        runCatching { mpv.detachSurface() }
    }

    override fun applyTrackSelection(parameters: TrackSelectionParameters) {
        nativeTrackId(parameters, C.TRACK_TYPE_AUDIO, MPV_AUDIO_ID_PREFIX)?.let { id ->
            runCatching { mpv.setPropertyInt("aid", id) }
        }
        val textId = nativeTrackId(parameters, C.TRACK_TYPE_TEXT, MPV_TEXT_ID_PREFIX)
        val disabled = parameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        android.util.Log.d(
            "StreamLine:engine",
            "MPV applyTrackSelection sid=${textId ?: "none"} disabled=$disabled"
        )
        when {
            textId != null -> runCatching { mpv.setPropertyInt("sid", textId) }
            disabled -> runCatching { mpv.command(arrayOf("set", "sid", "no")) }
        }
    }

    private fun nativeTrackId(
        parameters: TrackSelectionParameters,
        trackType: Int,
        prefix: String
    ): Int? {
        val override = parameters.overrides.values
            .firstOrNull { it.mediaTrackGroup.type == trackType }
            ?: return null
        val index = override.trackIndices.firstOrNull() ?: return null
        return override.mediaTrackGroup.getFormat(index).id
            ?.removePrefix(prefix)
            ?.toIntOrNull()
    }

    companion object {
        /** libmpv's AAR targets API 26; below that the engine stays hidden. */
        val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    }
}
