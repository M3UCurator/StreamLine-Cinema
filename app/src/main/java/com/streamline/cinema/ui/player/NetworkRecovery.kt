package com.streamline.cinema.ui.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.streamline.cinema.data.AtomicStore
import com.streamline.cinema.data.SessionUrlMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Where playback was when the network failed, and what the viewer had chosen
 * on the stream. Live checkpoints never carry a playhead: a live stream has no
 * meaningful resume spot, so it always returns to the live edge.
 */
data class PlaybackCheckpoint(
    val mediaId: String,
    val streamUrl: String,
    val isLive: Boolean,
    val positionMs: Long,
    val audioLanguage: String?,
    val subtitleTrackId: String?,
    val savedAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("mediaId", mediaId)
        put("streamUrl", streamUrl)
        put("isLive", isLive)
        put("positionMs", checkpointPositionMs(isLive, positionMs))
        put("audioLanguage", audioLanguage ?: JSONObject.NULL)
        put("subtitleTrackId", subtitleTrackId ?: JSONObject.NULL)
        put("savedAtMs", savedAtMs)
    }

    companion object {
        fun fromJson(root: JSONObject): PlaybackCheckpoint? = runCatching {
            val mediaId = root.optString("mediaId")
            val streamUrl = root.optString("streamUrl")
            if (mediaId.isBlank() && streamUrl.isBlank()) return@runCatching null
            val isLive = root.optBoolean("isLive", false)
            PlaybackCheckpoint(
                mediaId = mediaId,
                streamUrl = streamUrl,
                isLive = isLive,
                positionMs = checkpointPositionMs(isLive, root.optLong("positionMs", 0L)),
                audioLanguage = root.optionalString("audioLanguage"),
                subtitleTrackId = root.optionalString("subtitleTrackId"),
                savedAtMs = root.optLong("savedAtMs", 0L)
            )
        }.getOrNull()
    }
}

private fun JSONObject.optionalString(name: String): String? =
    if (has(name) && !isNull(name)) optString(name).takeIf { it.isNotBlank() } else null

/** Keeps the live stream out of the resume path even if a caller passes a playhead. */
internal fun checkpointPositionMs(isLive: Boolean, positionMs: Long): Long =
    if (isLive) 0L else positionMs.coerceAtLeast(0L)

/** True when a stored checkpoint belongs to the playback session asking for it. */
internal fun PlaybackCheckpoint.matchesSession(
    mediaId: String?,
    streamUrl: String?
): Boolean {
    if (!mediaId.isNullOrBlank() && this.mediaId != mediaId) return false
    if (!streamUrl.isNullOrBlank() && this.streamUrl != streamUrl) return false
    return this.mediaId.isNotBlank() || this.streamUrl.isNotBlank()
}

/** Durable storage for one network-recovery checkpoint. */
interface CheckpointStore {
    suspend fun saveDurable(checkpoint: PlaybackCheckpoint)
    suspend fun loadDurable(): PlaybackCheckpoint?
    suspend fun clearDurable() {}
}

/**
 * File-backed checkpoint store using the same crash-safe atomic write as the
 * rest of the app, so leaving for Wi-Fi Settings can survive process death.
 */
class PlaybackCheckpointStore internal constructor(
    private val file: File,
    private val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
) : CheckpointStore {
    constructor(context: Context) :
        this(File(context.applicationContext.filesDir, FILE_NAME))

    private val backup = File(file.parentFile, "${file.name}.bak")
    private val lock = Any()

    override suspend fun saveDurable(checkpoint: PlaybackCheckpoint) {
        withContext(ioDispatcher) {
            synchronized(lock) {
                runCatching {
                    AtomicStore.write(
                        file,
                        checkpoint.toJson().toString(),
                        "playback checkpoint"
                    )
                }
            }
        }
    }

    override suspend fun loadDurable(): PlaybackCheckpoint? = withContext(ioDispatcher) {
        synchronized(lock) {
            val primary = runCatching {
                AtomicStore.read(file)?.let { PlaybackCheckpoint.fromJson(JSONObject(it)) }
            }.getOrNull()
            if (primary != null) return@withContext primary
            runCatching {
                AtomicStore.read(backup)?.let { PlaybackCheckpoint.fromJson(JSONObject(it)) }
            }.getOrNull()
        }
    }

    override suspend fun clearDurable() {
        withContext(ioDispatcher) {
            synchronized(lock) {
                runCatching {
                    file.delete()
                    backup.delete()
                    File(file.parentFile, "${file.name}.tmp").delete()
                }
            }
        }
    }

    private companion object {
        const val FILE_NAME = "playback_checkpoint.json"
    }
}

/**
 * Engine-side work the coordinator cannot do itself: the loopback proxy and
 * HTTP pools belong to the data layer, while re-preparing the current stream
 * belongs to the screen that owns the player, its headers and its OSD state.
 */
interface StreamRecoveryHooks {
    suspend fun abortActiveProxyStream()
    suspend fun evictHttpPools()
    fun clearSessionBackoff(host: String)
    suspend fun reprepareMedia(
        player: Player,
        checkpoint: PlaybackCheckpoint,
        restorePosition: Boolean
    )
}

enum class NetworkResetStatus {
    IDLE,
    RESETTING,
    RECONNECTED,
    OFFLINE_FALLBACK_READY
}

data class NetworkRecoveryUiState(
    val status: NetworkResetStatus = NetworkResetStatus.IDLE,
    val statusMessage: String? = null,
    val showOpenSettingsButton: Boolean = false,
    val lastCheckpoint: PlaybackCheckpoint? = null
)

/**
 * Two-tier recovery flow:
 *  1. In-app reset: save a checkpoint, abort the proxy and HTTP pools, wait out
 *     the per-host anti-storm guard, check validated connectivity, then
 *     re-prepare at the saved position (or live edge).
 *  2. System fallback: save the checkpoint first, then walk the TV Settings
 *     intent chain. Returning with validated connectivity triggers tier 1.
 */
class CineStreamNetworkCoordinator internal constructor(
    private val checkpointStore: CheckpointStore,
    private val recoveryHooks: StreamRecoveryHooks,
    private val antiStormGuardMs: Long,
    private val clock: () -> Long,
    private val transportValidator: () -> Boolean,
    private val settingsLauncher: (String) -> Boolean,
    private val parkedWaitMs: (String) -> Long
) {
    constructor(
        context: Context,
        checkpointStore: CheckpointStore,
        recoveryHooks: StreamRecoveryHooks,
        antiStormGuardMs: Long = 1_500L,
        clock: () -> Long = System::currentTimeMillis,
        transportValidator: (() -> Boolean)? = null
    ) : this(
        checkpointStore = checkpointStore,
        recoveryHooks = recoveryHooks,
        antiStormGuardMs = antiStormGuardMs,
        clock = clock,
        transportValidator = transportValidator ?: { hasValidatedTransport(context) },
        settingsLauncher = { action -> launchSettings(context, action) },
        parkedWaitMs = { url -> SessionUrlMemory.limitedFor(url) }
    )

    private val lastResetByHost = ConcurrentHashMap<String, Long>()
    private var memoryCheckpoint: PlaybackCheckpoint? = null

    private val _uiState = MutableStateFlow(NetworkRecoveryUiState())
    val uiState: StateFlow<NetworkRecoveryUiState> = _uiState.asStateFlow()

    fun captureCheckpoint(
        player: Player,
        mediaId: String,
        streamUrl: String,
        isLive: Boolean,
        audioLanguage: String?,
        subtitleTrackId: String?,
        fallbackPositionMs: Long = 0L
    ): PlaybackCheckpoint {
        val live = isLive || runCatching { player.isCurrentMediaItemLive }.getOrDefault(false)
        val rawPosition = runCatching { player.currentPosition }.getOrDefault(0L)
        // A fatal error resets Media3 to IDLE and reports 0. The screen mirrors
        // the playhead, so use it when the player itself lost the position.
        val position = maxOf(rawPosition, fallbackPositionMs)
        return PlaybackCheckpoint(
            mediaId = mediaId,
            streamUrl = streamUrl,
            isLive = live,
            positionMs = checkpointPositionMs(live, position),
            audioLanguage = audioLanguage?.takeIf { it.isNotBlank() },
            subtitleTrackId = subtitleTrackId?.takeIf { it.isNotBlank() }
        ).also { memoryCheckpoint = it }
    }

    suspend fun persistCheckpoint(checkpoint: PlaybackCheckpoint) {
        val safe = checkpoint.copy(
            positionMs = checkpointPositionMs(checkpoint.isLive, checkpoint.positionMs)
        )
        memoryCheckpoint = safe
        runCatching { checkpointStore.saveDurable(safe) }
    }

    /**
     * Restores a durable checkpoint when this playback session owns it. A
     * missing media item is re-prepared through the hooks; when the player is
     * already preparing, the caller applies the returned position and picks.
     */
    suspend fun restoreCheckpointIfNeeded(
        player: Player,
        mediaId: String? = null,
        streamUrl: String? = null
    ): PlaybackCheckpoint? {
        val memory = memoryCheckpoint
        val checkpoint = when {
            memory != null && memory.matchesSession(mediaId, streamUrl) -> memory
            else -> checkpointStore.loadDurable()
                ?.takeIf { it.matchesSession(mediaId, streamUrl) }
        } ?: return null
        val safe = checkpoint.copy(
            positionMs = checkpointPositionMs(checkpoint.isLive, checkpoint.positionMs)
        )
        memoryCheckpoint = safe
        if (player.mediaItemCount == 0) {
            recoveryHooks.reprepareMedia(
                player = player,
                checkpoint = safe,
                restorePosition = !safe.isLive
            )
        }
        return safe
    }

    /** True only when Wi-Fi or Ethernet is up, has Internet and is validated. */
    fun hasValidatedTransport(): Boolean = transportValidator()

    suspend fun resetNetworkInApp(
        player: Player,
        currentCheckpoint: PlaybackCheckpoint,
        ignoreParkedWait: Boolean = false
    ) {
        val checkpoint = currentCheckpoint.copy(
            positionMs = checkpointPositionMs(currentCheckpoint.isLive, currentCheckpoint.positionMs)
        )
        persistCheckpoint(checkpoint)
        val host = checkpoint.streamUrl.toHttpUrlOrNull()?.host.orEmpty().lowercase(Locale.US)

        _uiState.update {
            it.copy(
                status = NetworkResetStatus.RESETTING,
                statusMessage = "Resetting stream...",
                showOpenSettingsButton = false,
                lastCheckpoint = checkpoint
            )
        }

        runCatching { recoveryHooks.abortActiveProxyStream() }
        runCatching { recoveryHooks.evictHttpPools() }

        val online = hasValidatedTransport()
        // A stream URL that the provider parked with 429 keeps its wait. A
        // reset must not clear that parking and dial the throttled host again
        // early, so wait the parked time out before re-preparing. An offline TV
        // skips the wait and goes straight to the settings fallback.
        val parkedWait = if (ignoreParkedWait) 0L else
            runCatching { parkedWaitMs(checkpoint.streamUrl) }.getOrDefault(0L)
        if (parkedWait > 0L) {
            if (online) {
                var remaining = parkedWait
                while (remaining > 0L) {
                    val waitSec = ((remaining + 999L) / 1_000L).coerceAtLeast(1L)
                    _uiState.update {
                        it.copy(statusMessage = "Provider is limiting this stream · retrying in ${waitSec}s")
                    }
                    val step = minOf(remaining, 1_000L)
                    delay(step)
                    remaining -= step
                }
            }
        } else {
            // A short per-host guard stops rapid reset taps from clearing a
            // provider's 429 backoff and dialling the host again right away.
            val now = clock()
            val lastReset = lastResetByHost[host]
            if (host.isNotBlank() && (lastReset == null || now - lastReset >= antiStormGuardMs)) {
                runCatching { recoveryHooks.clearSessionBackoff(host) }
                lastResetByHost[host] = now
            } else if (host.isNotBlank() && lastReset != null) {
                val remaining = (antiStormGuardMs - (now - lastReset)).coerceAtLeast(250L)
                delay(remaining)
            }
        }

        if (!online) {
            _uiState.update {
                it.copy(
                    status = NetworkResetStatus.OFFLINE_FALLBACK_READY,
                    statusMessage = "No network — Open Wi-Fi Settings",
                    showOpenSettingsButton = true
                )
            }
            return
        }

        recoveryHooks.reprepareMedia(
            player = player,
            checkpoint = checkpoint,
            restorePosition = !checkpoint.isLive
        )

        val message = if (checkpoint.isLive) {
            "Reconnected to live stream"
        } else {
            "Reconnected at ${formatCheckpointTimestamp(checkpoint.positionMs)}"
        }

        _uiState.update {
            it.copy(
                status = NetworkResetStatus.RECONNECTED,
                statusMessage = message,
                showOpenSettingsButton = false
            )
        }
    }

    /**
     * Called when the viewer returns from the system Wi-Fi screen. A validated
     * network starts the in-app reconnect; a still-offline TV keeps the saved
     * checkpoint and shows the settings button again.
     */
    suspend fun reconnectAfterSettings(
        player: Player,
        checkpoint: PlaybackCheckpoint
    ): Boolean {
        if (!hasValidatedTransport()) {
            val safe = checkpoint.copy(
                positionMs = checkpointPositionMs(checkpoint.isLive, checkpoint.positionMs)
            )
            persistCheckpoint(safe)
            _uiState.update {
                it.copy(
                    status = NetworkResetStatus.OFFLINE_FALLBACK_READY,
                    statusMessage = "Still offline — Open Wi-Fi Settings",
                    showOpenSettingsButton = true,
                    lastCheckpoint = safe
                )
            }
            return false
        }
        resetNetworkInApp(player, checkpoint)
        return true
    }

    suspend fun openWiFiSettingsWithCheckpoint(checkpoint: PlaybackCheckpoint): Boolean {
        val safe = checkpoint.copy(
            positionMs = checkpointPositionMs(checkpoint.isLive, checkpoint.positionMs)
        )
        persistCheckpoint(safe)

        val candidates = listOf(
            Settings.ACTION_WIFI_SETTINGS,
            Settings.ACTION_WIRELESS_SETTINGS,
            Settings.ACTION_SETTINGS
        )

        for (action in candidates) {
            if (settingsLauncher(action)) {
                _uiState.update { it.copy(lastCheckpoint = safe) }
                // Stop old streams now, before the TV Settings screen takes
                // the foreground. The checkpoint is already durable.
                runCatching { recoveryHooks.abortActiveProxyStream() }
                runCatching { recoveryHooks.evictHttpPools() }
                return true
            }
        }

        _uiState.update {
            it.copy(
                status = NetworkResetStatus.OFFLINE_FALLBACK_READY,
                statusMessage = "Unable to open TV network settings",
                showOpenSettingsButton = true,
                lastCheckpoint = safe
            )
        }
        return false
    }

    /** Drops the durable copy after a restored session is playing again. */
    suspend fun clearStoredCheckpoint() {
        memoryCheckpoint = null
        runCatching { checkpointStore.clearDurable() }
    }

    fun clearStatusBanner() {
        _uiState.update {
            it.copy(
                status = NetworkResetStatus.IDLE,
                statusMessage = null,
                showOpenSettingsButton = false
            )
        }
    }
}

/** Reads the active network and accepts only Wi-Fi/Ethernet with validated Internet. */
private fun hasValidatedTransport(context: Context): Boolean {
    val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
    val activeNetwork = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(activeNetwork) ?: return false
    val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    return hasTransport &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

private fun launchSettings(context: Context, action: String): Boolean =
    try {
        context.startActivity(
            Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        // Some TV launchers restrict a settings intent; try the next one.
        false
    }

internal fun formatCheckpointTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

/**
 * Replaces the current item with a checkpoint's media and restores its audio
 * preference and VOD playhead. Live checkpoints never seek.
 */
fun applyCheckpointToPlayer(
    player: Player,
    checkpoint: PlaybackCheckpoint,
    restorePosition: Boolean,
    mediaItemBuilder: (PlaybackCheckpoint) -> MediaItem
) {
    val item = mediaItemBuilder(checkpoint)
    val trackParams = player.trackSelectionParameters.buildUpon().apply {
        checkpoint.audioLanguage?.takeIf { it.isNotBlank() }?.let {
            setPreferredAudioLanguage(it)
        }
    }.build()

    player.trackSelectionParameters = trackParams
    player.stop()
    player.clearMediaItems()
    player.setMediaItem(item)
    val safePosition = checkpointPositionMs(checkpoint.isLive, checkpoint.positionMs)
    if (restorePosition && !checkpoint.isLive && safePosition > 0L) {
        player.seekTo(safePosition)
    }
    player.prepare()
    player.playWhenReady = true
}
