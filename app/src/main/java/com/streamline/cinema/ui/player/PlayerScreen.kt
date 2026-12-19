package com.streamline.cinema.ui.player

import android.app.Activity
import android.app.ActivityManager
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import android.util.Rational
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.streamline.cinema.StreamLineApp
import com.streamline.cinema.data.AddonSubtitle
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.BrowserMask
import com.streamline.cinema.data.BufferTier
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.CinemaProfile
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.DeviceProfile
import com.streamline.cinema.data.DrmConfig
import com.streamline.cinema.data.EpgGuide
import com.streamline.cinema.data.ExternalIntents
import com.streamline.cinema.data.ExternalPlayerInfo
import com.streamline.cinema.data.Http
import com.streamline.cinema.data.LiveChannel
import com.streamline.cinema.data.Multicast
import com.streamline.cinema.data.NativeStreamProxy
import com.streamline.cinema.data.PlaybackEngine
import com.streamline.cinema.data.PlaybackLocks
import com.streamline.cinema.data.PlaybackOption
import com.streamline.cinema.data.PlaybackPlan
import com.streamline.cinema.data.PlayerUaPreset
import com.streamline.cinema.data.RelayService
import com.streamline.cinema.data.SessionUrlMemory
import com.streamline.cinema.data.SkipKind
import com.streamline.cinema.data.SkipSegments
import com.streamline.cinema.data.SourceResolution
import com.streamline.cinema.data.StreamBadgeCatalog
import com.streamline.cinema.data.StreamKind
import com.streamline.cinema.data.StreamMeta
import com.streamline.cinema.data.StreamSearchEvent
import com.streamline.cinema.data.StreamSearchPhase
import com.streamline.cinema.data.StreamSearchStep
import com.streamline.cinema.data.StreamUrls
import com.streamline.cinema.data.StremioAddons
import com.streamline.cinema.data.TransportVerdict
import com.streamline.cinema.data.WatchProgress
import com.streamline.cinema.data.awaitText
import com.streamline.cinema.data.rankSources
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.AppIconGlyph
import com.streamline.cinema.ui.Cinema
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.Glass
import com.streamline.cinema.ui.PosterImage
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.glassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

internal enum class AspectMode(
    val label: String,
    val resizeMode: Int,
    val ratio: Float? = null
) {
    ORIGINAL("Original", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    R16_9("16:9", AspectRatioFrameLayout.RESIZE_MODE_FILL, 16f / 9f),
    R18_9("18:9", AspectRatioFrameLayout.RESIZE_MODE_FILL, 18f / 9f),
    STRETCH("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    CROP("Crop", AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
}

internal enum class OsdPanel { AUDIO, SUBTITLES, OVERFLOW, TOOLS, TOGGLES, QUALITY, TRANSPORT, INFO, STATS }

internal enum class OsdFocus { PLAY, TIMELINE, SKIP, BACK }

// Live edge policy for HLS and DASH. Keep a practical cushion (4.5 s target)
// and only nudge speed gently around it. A forward jump happens only when the
// playhead falls far behind the window or the viewer picks Jump to live,
// never in a tight speed-up/seek loop.
private val LIVE_ITEM_CONFIGURATION = MediaItem.LiveConfiguration.Builder()
    .setTargetOffsetMs(LIVE_TARGET_OFFSET_MS)
    .setMinOffsetMs(LIVE_MIN_OFFSET_MS)
    .setMaxOffsetMs(LIVE_MAX_OFFSET_MS)
    .setMinPlaybackSpeed(LIVE_MIN_PLAYBACK_SPEED)
    .setMaxPlaybackSpeed(LIVE_MAX_PLAYBACK_SPEED)
    .build()
// Dropped-frame fallback: when the decoder cannot keep up with the selected
// rendition, cap the video height instead of letting the picture stutter.
private const val DROPPED_FRAME_WINDOW_MS = 15_000L
private const val DROPPED_FRAME_MIN_PLAY_MS = 10_000L
private const val DROPPED_FRAME_PERCENT = 12f
private const val DROPPED_FRAME_FALLBACK_HEIGHT = 720
private const val FOCUS_ATTEMPTS = 4
private const val FOCUS_RETRY_MS = 90L

private const val RECOVERY_COOLDOWN_MS = 20_000L
// Ignore a resume that lands inside the launch's own settle window, when the
// activity is bouncing through PAUSE/START around the target app.
private const val HANDOFF_SETTLE_MS = 700L
// A hand-off that never covers this screen is treated as failed after this long.
private const val HANDOFF_TIMEOUT_MS = 6_000L
// A slow window can still arrive just after the timeout. The retry waits this
// long and checks again, so a starting player is never joined by a second one.
private const val HANDOFF_GRACE_MS = 1_500L
// A credits-time next-up countdown aims at the real end, stopping this many
// seconds short so the hand-off lands before the final frame.
private const val CREDITS_END_MARGIN_S = 2
// While the finger is on the seek bar the picture is re-seeked at this pace so
// the user can see the frame they are choosing without flooding the loader.
private const val SCRUB_PREVIEW_INTERVAL_MS = 250L
// A direct route that has played this long is considered proof the origin
// serves the player as-is; AUTO remembers it and skips the proxy on the next
// tune for that origin.
private const val TRANSPORT_LEARN_MS = 60_000L
// A live stream that has played this long clears a dead-channel mark.
private const val CHANNEL_HEALTH_SUCCESS_MS = 20_000L
// A D-pad sweep through the buffer rows saves several values back-to-back;
// rebuilding Media3 per step would re-initialise the codec each time.
private const val BUFFER_SETTLE_MS = 400L

// How often the running playhead is written while a film plays. Pause, stop,
// lifecycle leave and back save at once; this bounds loss on a force-kill.
private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L

// The three settings the load control is built from. They reach the player
// only once the selection has settled, so one pick costs one rebuild.
internal data class BufferSelection(
    val tier: BufferTier,
    val lowLatency: Boolean,
    val highCapacity: Boolean
)

internal data class TrackChoice(
    val group: TrackGroup,
    val index: Int,
    val label: String,
    val selected: Boolean,
    val language: String = ""
)

/**
 * A viewer's explicit track pick, kept independent of the player instance.
 * [TrackChoice] holds a [TrackGroup] from one player's snapshot; a rebuild
 * parses fresh groups, so the pick is re-resolved by its label instead.
 */
internal data class SavedTrackPick(
    val label: String,
    val language: String
)

private val hardwareFirstSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
    val infos = MediaCodecUtil.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
    // Enforce hardware acceleration for H.264/HEVC/AV1 whenever the device has
    // a hardware decoder; software-only codecs are kept only for formats with
    // no hardware implementation at all (AV1 on older boxes).
    infos.filter { it.hardwareAccelerated }.ifEmpty { infos }
}

@Composable
fun PlayerScreen(
    item: CatalogItem?,
    season: Int?,
    episode: Int?,
    episodeTitle: String?,
    directUrl: String?,
    directHeaders: Map<String, String> = emptyMap(),
    directDrm: DrmConfig? = null,
    directMeta: StreamMeta = StreamMeta(),
    startPositionOverrideMs: Long? = null,
    fallbackTitle: String,
    channels: List<LiveChannel> = emptyList(),
    channelIndex: Int = -1,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val app = context.applicationContext as? StreamLineApp
    val repository = app?.container?.repository
    val settingsStore = app?.container?.settingsStore
    val settings by (settingsStore?.settings
        ?: error("StreamLine container unavailable")).collectAsState()
    val badgeCatalog by (app?.container?.badges?.catalog ?: emptyFlow())
        .collectAsState(StreamBadgeCatalog.EMPTY)
    // The player only ever runs inside the active profile's session, so the
    // language defaults are read once rather than observed.
    val activeProfile = app?.container?.profileStore?.active?.value ?: CinemaProfile.default()

    // A series launched without episode context starts at its first real slot.
    // Blindly falling back to S1E1 is what made the player search (and play) an
    // episode the viewer was not on; with no slot at all, 0/0 means "not chosen".
    val state = remember { PlayerScreenState() }.also {
        it.item = item
        it.season = season
        it.episode = episode
        it.episodeTitle = episodeTitle
        it.directUrl = directUrl
        it.directHeaders = directHeaders
        it.directDrm = directDrm
        it.directMeta = directMeta
        it.startPositionOverrideMs = startPositionOverrideMs
        it.fallbackTitle = fallbackTitle
        it.channels = channels
        it.channelIndex = channelIndex
    }

    PlayerScreenEffects(state)
    PlayerScreenUi(state)
}


@Composable
fun PlayerScreenEffects(state: PlayerScreenState) {
    val item = state.item
    val season = state.season
    val episode = state.episode
    val episodeTitle = state.episodeTitle
    val directUrl = state.directUrl
    val directHeaders = state.directHeaders
    val directDrm = state.directDrm
    val directMeta = state.directMeta
    val startPositionOverrideMs = state.startPositionOverrideMs
    val fallbackTitle = state.fallbackTitle
    val channels = state.channels
    val channelIndex = state.channelIndex
    val firstEpisodeSlot = remember(item?.key) {
        item?.takeIf { it.isSeries }?.let(::buildEpisodeSlots)?.firstOrNull()
    }
    val firstSeasonNumber = remember(item?.key) {
        item?.takeIf { it.isSeries }?.seasons
            ?.sortedBy { it.number }
            ?.firstOrNull { it.number > 0 }
            ?.number
    }
    var activeSeason by remember(item?.key) {
        mutableIntStateOf(
            season ?: firstEpisodeSlot?.season ?: firstSeasonNumber ?: 0
        )
    }.also { state.activeSeason = it }
    var activeEpisode by remember(item?.key) {
        mutableIntStateOf(episode ?: firstEpisodeSlot?.number ?: 0)
    }.also { state.activeEpisode = it }
    var activeEpisodeTitle by remember(item?.key) {
        // Name the episode we actually start on, never a different slot's title.
        mutableStateOf(
            episodeTitle ?: item?.takeIf { it.isSeries }?.seasons
                ?.firstOrNull { it.number == activeSeason }
                ?.episodes
                ?.firstOrNull { it.number == activeEpisode }
                ?.title
        )
    }.also { state.activeEpisodeTitle = it }

    val plan: PlaybackPlan? = remember(item?.key, activeSeason, activeEpisode, activeEpisodeTitle, directUrl) {
        if (directUrl != null || item == null || repository == null) null
        else repository.playbackPlan(item, activeSeason, activeEpisode, activeEpisodeTitle)
    }
    // The composition-disposal and lifecycle observers are keyed on the player
    // instance, so read the current plan and title through these holders.
    val progressPlan = rememberUpdatedState(plan)
    val progressEpisodeTitle = rememberUpdatedState(activeEpisodeTitle)
    val progressSaveThrottle = remember(item?.key) { ProgressSaveThrottle() }
    val isLive = channels.isNotEmpty()
    // Only searched VOD streams can be picked: a live tune and a direct URL
    // already carry their single source.
    val manualSourcePick =
        !settings.autoPlaySearchedStream && !isLive && item != null && directUrl == null
    var liveIndex by remember(channels) {
        mutableIntStateOf(channelIndex.takeIf { it in channels.indices } ?: 0)
    }.also { state.liveIndex = it }
    // The Live screen already tuned the first channel before opening the player.
    var channelOption by remember(channels, directDrm) {
        mutableStateOf(
            if (isLive && directUrl != null) {
                PlaybackOption(
                    name = channels.getOrNull(liveIndex)?.name ?: fallbackTitle,
                    url = directUrl,
                    headers = directHeaders,
                    drm = directDrm,
                    meta = directMeta
                )
            } else {
                null
            }
        )
    }.also { state.channelOption = it }
    var tunedIndex by remember(channels) {
        mutableIntStateOf(if (isLive && directUrl != null) liveIndex else -1)
    }.also { state.tunedIndex = it }
    var channelResolving by remember { mutableStateOf(false) }.also { state.channelResolving = it }
    val baseOptions: List<PlaybackOption> = remember(
        plan,
        directUrl,
        directHeaders,
        directDrm,
        directMeta,
        channelOption,
        isLive
    ) {
        when {
            isLive -> listOfNotNull(channelOption)
            directUrl != null ->
                listOf(
                    PlaybackOption(
                        name = "Direct stream",
                        url = directUrl,
                        headers = directHeaders,
                        drm = directDrm,
                        meta = directMeta
                    )
                )
            else -> plan?.options.orEmpty()
        }
    }
    var addonOptions by remember(item?.key, activeSeason, activeEpisode, directUrl) {
        mutableStateOf<List<PlaybackOption>>(emptyList())
    }.also { state.addonOptions = it }
    var searchSteps by remember(item?.key, activeSeason, activeEpisode, directUrl) {
        mutableStateOf<List<StreamSearchStep>>(emptyList())
    }.also { state.searchSteps = it }
    var searchInProgress by remember(item?.key, activeSeason, activeEpisode, directUrl) {
        mutableStateOf(false)
    }.also { state.searchInProgress = it }
    var searchCompleted by remember(item?.key, activeSeason, activeEpisode, directUrl) {
        mutableStateOf(false)
    }.also { state.searchCompleted = it }
    val addonsEnabled = settings.addons.any { it.enabled }
    LaunchedEffect(item?.key, activeSeason, activeEpisode, directUrl, addonsEnabled) {
        val target = item
        val repo = repository
        if (directUrl != null || target == null || repo == null) {
            addonOptions = emptyList()
            searchSteps = emptyList()
            searchInProgress = false
            searchCompleted = true
            return@LaunchedEffect
        }
        // A full search: the overlay must not declare "No playable streams"
        // until the catalog and every enabled addon have answered.
        addonOptions = emptyList()
        searchSteps = emptyList()
        searchInProgress = true
        searchCompleted = false
        val ordered = LinkedHashMap<String, StreamSearchStep>()
        try {
            repo.searchPlayableStreams(target, activeSeason, activeEpisode).collect { event ->
                when (event) {
                    is StreamSearchEvent.Step -> {
                        ordered[event.step.key] = event.step
                        searchSteps = ordered.values.toList()
                    }
                    is StreamSearchEvent.Finished -> {
                        event.steps.forEach { ordered[it.key] = it }
                        searchSteps = ordered.values.toList()
                        addonOptions = event.options
                        searchInProgress = false
                        searchCompleted = true
                    }
                }
            }
        } finally {
            searchInProgress = false
        }
    }
    // Addon streams are appended so the catalog source keeps index 0 and the
    // selected option does not jump when the addon replies arrive late. Smart
    // ordering only shuffles addon sources, never the catalog stream.
    val preferredSourceLanguage =
        if (settings.preferLanguageSources) settings.contentLanguage else ""
    val offeredOptions: List<PlaybackOption> = remember(
        addonOptions, baseOptions, preferredSourceLanguage
    ) {
        baseOptions + rankSources(addonOptions, preferredSourceLanguage)
    }
    val options: List<PlaybackOption> = remember(
        offeredOptions, settings.qualityLimit, settings.sourceSizeLimit
    ) {
        excludeOversizedSources(
            excludeHighQualitySources(offeredOptions, settings.qualityLimit),
            settings.sourceSizeLimit
        )
    }
    val sourcesHiddenByLimits = offeredOptions.size - options.size

    var optionIndex by remember { mutableIntStateOf(0) }.also { state.optionIndex = it }
    var reloadToken by remember { mutableIntStateOf(0) }.also { state.reloadToken = it }
    var showPicker by remember { mutableStateOf(false) }.also { state.showPicker = it }
    // In manual mode the player holds no source until the search ends and the
    // viewer picks one, so nothing starts underneath the picker.
    var awaitingPick by remember(item?.key, directUrl, activeSeason, activeEpisode) {
        mutableStateOf(manualSourcePick)
    }.also { state.awaitingPick = it }
    // Dismissing the picker releases the source it was holding back, so a
    // cancellation cannot just clear [awaitingPick]: it latches here and the
    // screen leaves instead of starting the best source.
    var cancelled by remember(item?.key, directUrl, activeSeason, activeEpisode) {
        mutableStateOf(false)
    }.also { state.cancelled = it }
    LaunchedEffect(manualSourcePick, awaitingPick, searchInProgress, searchCompleted, options, cancelled) {
        if (!manualSourcePick || !awaitingPick || cancelled) return@LaunchedEffect
        if (searchInProgress || !searchCompleted || options.isEmpty()) return@LaunchedEffect
        showPicker = true
    }
    var externalMessage by remember { mutableStateOf<String?>(null) }.also { state.externalMessage = it }
    var autoHandoff by remember { mutableStateOf(false) }.also { state.autoHandoff = it }
    // Hand-off window. The local player is paused, never torn down, while this
    // is open, and a launched app never closes it either: returning from that
    // app resumes the same instance. The window only tracks whether a target
    // has been picked so the OSD can say where the stream went.
    var openWithOpen by remember { mutableStateOf(false) }.also { state.openWithOpen = it }
    var openWithPlayers by remember { mutableStateOf<List<ExternalPlayerInfo>>(emptyList()) }.also { state.openWithPlayers = it }
    var openWithError by remember { mutableStateOf<String?>(null) }.also { state.openWithError = it }
    var openWithTarget by remember { mutableStateOf<PlaybackOption?>(null) }.also { state.openWithTarget = it }
    var handoffLabel by remember { mutableStateOf<String?>(null) }.also { state.handoffLabel = it }
    var resumeAfterOpenWith by remember { mutableStateOf(false) }.also { state.resumeAfterOpenWith = it }
    // The chain the launch walks when a player does not come to the front: the
    // pick first, then every other installed player, then the system chooser.
    var handoffQueue by remember { mutableStateOf<List<String?>>(emptyList()) }.also { state.handoffQueue = it }
    var handoffStep by remember { mutableIntStateOf(0) }.also { state.handoffStep = it }
    var handoffTarget by remember { mutableStateOf<PlaybackOption?>(null) }.also { state.handoffTarget = it }
    // Plain fields, not Compose state: the lifecycle observer must see the very
    // first pause that follows startActivity, before a recomposition delivers
    // the new label.
    val handoffProof = remember { HandoffProof() }
    // Saved spot offered after a return from an external player. Null means no
    // card is open; the player stays paused until the viewer picks an action.
    var resumeOfferAtMs by remember { mutableStateOf<Long?>(null) }.also { state.resumeOfferAtMs = it }

    var osdVisible by remember { mutableStateOf(true) }.also { state.osdVisible = it }
    var interaction by remember { mutableIntStateOf(0) }.also { state.interaction = it }
    var locked by remember { mutableStateOf(false) }.also { state.locked = it }
    var panel by remember { mutableStateOf<OsdPanel?>(null) }.also { state.panel = it }
    var osdFocusTarget by remember { mutableStateOf(OsdFocus.PLAY) }.also { state.osdFocusTarget = it }
    var timelineFocused by remember { mutableStateOf(false) }.also { state.timelineFocused = it }
    var skipFocused by remember { mutableStateOf(false) }.also { state.skipFocused = it }
    var backFocused by remember { mutableStateOf(false) }.also { state.backFocused = it }
    var dockFocused by remember { mutableStateOf(false) }.also { state.dockFocused = it }

    fun hideOsd() {
        osdVisible = false
        dockFocused = false
        timelineFocused = false
        skipFocused = false
        backFocused = false
    }

    var decoderMode by remember { mutableStateOf(settings.decoderType) }.also { state.decoderMode = it }
    var aspectMode by remember { mutableStateOf(AspectMode.FIT) }.also { state.aspectMode = it }
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }.also { state.pendingSeekMs = it }
    // Media3 reports position 0 once a fatal error drops the player to IDLE, so
    // the playhead is mirrored while it runs; failover, reloads and player
    // rebuilds resume from here instead of restarting the title.
    var lastKnownPositionMs by remember(item?.key, directUrl, activeSeason, activeEpisode) {
        mutableLongStateOf(0L)
    }.also { state.lastKnownPositionMs = it }.also { state.lastKnownPositionMs = it }
    // Resume / start-over choice made in the app shell. It wins over the plan's
    // own resume point and is consumed once so reloads do not jump again.
    var startOverrideMs by remember(item?.key, directUrl) { mutableStateOf(startPositionOverrideMs) }.also { state.startOverrideMs = it }
    var startOverrideApplied by remember(item?.key, directUrl) { mutableStateOf(false) }.also { state.startOverrideApplied = it }

    var brightness by remember { mutableFloatStateOf(1f) }.also { state.brightness = it }
    var contrast by remember { mutableFloatStateOf(1f) }.also { state.contrast = it }
    var saturation by remember { mutableFloatStateOf(1f) }.also { state.saturation = it }
    var volumePercent by remember { mutableIntStateOf(100) }.also { state.volumePercent = it }
    var nightMode by remember { mutableStateOf(false) }.also { state.nightMode = it }
    var eqPreset by remember { mutableIntStateOf(0) }.also { state.eqPreset = it }
    // Ten fixed bands in the 0–63 preset scale. Loading a preset rewrites the
    // list; nudging a band marks the curve custom.
    var eqLevels by remember { mutableStateOf(presetLevels(WinampEqPreset.AllPresets.first())) }.also { state.eqLevels = it }
    var eqCustom by remember { mutableStateOf(false) }.also { state.eqCustom = it }
    // The audio sink reads these snapshots on every buffer, so tone and boost
    // edits never re-create an effect, a player, or an audio session.
    val eqState = remember { EqState() }
    val gainState = remember { GainState() }
    // Captions start off for every title: Media3 otherwise auto-selects the
    // first embedded text track and burns it over the opening frame. The
    // profile's subtitle language only biases which track a later caption
    // switch picks (see preferredSubtitleLanguage).
    var dropSubtitles by remember { mutableStateOf(true) }.also { state.dropSubtitles = it }
    var gesturesEnabled by remember { mutableStateOf(true) }.also { state.gesturesEnabled = it }
    var subtitleScale by remember { mutableFloatStateOf(settings.subtitleScale) }.also { state.subtitleScale = it }
    var subtitleBackground by remember { mutableIntStateOf(settings.subtitleBackdrop) }.also { state.subtitleBackground = it }

    fun setSubtitleScale(value: Float) {
        subtitleScale = value
        settingsStore?.update { it.copy(subtitleScale = value) }
    }

    fun setSubtitleBackdrop(value: Int) {
        subtitleBackground = value
        settingsStore?.update { it.copy(subtitleBackdrop = value) }
    }

    var externalSubtitleUri by remember { mutableStateOf<Uri?>(null) }.also { state.externalSubtitleUri = it }
    var externalSubtitleName by remember { mutableStateOf<String?>(null) }.also { state.externalSubtitleName = it }
    var externalSubtitleMime by remember { mutableStateOf(MimeTypes.APPLICATION_SUBRIP) }.also { state.externalSubtitleMime = it }

    var addonSubtitles by remember(item?.key, activeSeason, activeEpisode) {
        mutableStateOf<List<AddonSubtitle>>(emptyList())
    }.also { state.addonSubtitles = it }

    LaunchedEffect(item?.key, activeSeason, activeEpisode) {
        val target = item
        val repo = repository
        // The built-in subtitle addon serves a fresh install too, so this no
        // longer depends on the viewer having added one.
        if (directUrl != null || target == null || repo == null) {
            addonSubtitles = emptyList()
            return@LaunchedEffect
        }
        addonSubtitles = withTimeoutOrNull(6_000L) {
            runCatching { repo.addonSubtitles(target, activeSeason, activeEpisode) }.getOrDefault(emptyList())
        }.orEmpty()
    }

    // Holding the source back keeps the engine from starting the first result
    // while the manual picker is open; a dismiss lifts the hold below.
    val current = if (awaitingPick || cancelled) null else options.getOrNull(optionIndex)
    var tracks by remember { mutableStateOf<Tracks?>(null) }.also { state.tracks = it }
    val currentQuality = remember(current) { current?.let(::qualityOf) }
    // Only source sets with two or more distinct resolutions get a quality switcher.
    val qualityChoices: List<Pair<String, Int>> = remember(options) {
        val firstIndex = LinkedHashMap<String, Int>()
        options.forEachIndexed { index, option ->
            val quality = qualityOf(option) ?: return@forEachIndexed
            if (quality !in firstIndex) firstIndex[quality] = index
        }
        if (firstIndex.size < 2) {
            emptyList()
        } else {
            firstIndex.entries
                .sortedBy { entry ->
                    QUALITY_ORDER.indexOf(entry.key).let { rank ->
                        if (rank < 0) Int.MAX_VALUE else rank
                    }
                }
                .map { it.key to it.value }
        }
    }
    // Live HLS/DASH renditions arrive as video tracks; cap ABR at a chosen height.
    val liveQualityChoices = remember(tracks, isLive, settings.qualityLimit) {
        if (isLive) {
            videoQualityChoices(tracks).filterNot { settings.qualityLimit.excludes(it.second) }
        } else {
            emptyList()
        }
    }
    var qualityCap by remember(current?.url) { mutableIntStateOf(0) }.also { state.qualityCap = it }
    val qualityCapLabel = liveQualityChoices.firstOrNull { it.second == qualityCap }?.first
    val qualityLabel = if (liveQualityChoices.isNotEmpty()) qualityCapLabel ?: "AUTO" else currentQuality
    val qualityVisible = qualityChoices.size >= 2 || liveQualityChoices.isNotEmpty()
    var onlineSubtitlesOn by remember(current?.url, item?.key) { mutableStateOf(false) }.also { state.onlineSubtitlesOn = it }
    // ON · auto is a standing request: a live tune (or a zap on the retained
    // engine) can publish its text groups after the viewer pressed it, and a
    // one-shot press would otherwise do nothing until they opened the panel
    // again. Armed requests are bound to the first suitable track.
    var autoCaptionsArmed by remember(current?.url, item?.key) { mutableStateOf(false) }.also { state.autoCaptionsArmed = it }
    // Which addon track the reload should mark as default; null means the
    // first English entry of the fetched list.
    var preferredAddonSubtitle by remember(current?.url, item?.key) { mutableStateOf<String?>(null) }.also { state.preferredAddonSubtitle = it }

    val title = when {
        isLive -> channels.getOrNull(liveIndex)?.name ?: fallbackTitle
        else -> plan?.title ?: item?.title ?: fallbackTitle
    }

    var failedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }.also { state.failedIndices = it }
    var failoverNote by remember { mutableStateOf<String?>(null) }.also { state.failoverNote = it }

    val playbackUrl = current?.url
    val fileName = remember(playbackUrl, title) { mediaFileName(playbackUrl, title) }

    val episodeSlots = remember(item) { item?.let(::buildEpisodeSlots).orEmpty() }
    val slotIndex = episodeSlots.indexOfFirst { it.season == activeSeason && it.number == activeEpisode }
    val previousSlot = episodeSlots.getOrNull(slotIndex - 1).takeIf { slotIndex > 0 }
    val nextSlot = episodeSlots.getOrNull(slotIndex + 1).takeIf { slotIndex >= 0 }
    val nextSlotLatest = rememberUpdatedState(nextSlot)

    // End-of-episode hand-off: a short, cancellable countdown instead of an
    // abrupt cut, so nobody gets yanked into the next episode unprepared. One
    // offer holds both the slot and the countdown mode (playhead or wall clock).
    var nextUpOffer by remember { mutableStateOf<UpNextOffer?>(null) }.also { state.nextUpOffer = it }
    val nextUpSlot = nextUpOffer?.slot
    // Cancelling the credits-time offer silences it for this episode. The
    // end-of-file offer still appears then: at that point it is the only way
    // forward without a dead frame.
    var nextUpCancelled by remember(item?.key, activeSeason, activeEpisode) {
        mutableStateOf(false)
    }.also { state.nextUpCancelled = it }

    // TheIntroDB gives real recap/intro/credits boundaries per episode (anime
    // included, through its TMDB id); the lookup is cached, so a rewatch or the
    // prefetched successor resolves without another request.
    val introDb = app?.container?.introDb
    var skipSegments by remember(item?.key, activeSeason, activeEpisode) {
        mutableStateOf<SkipSegments?>(null)
    }.also { state.skipSegments = it }
    var segmentsResolved by remember(item?.key, activeSeason, activeEpisode) {
        mutableStateOf(false)
    }.also { state.segmentsResolved = it }
    LaunchedEffect(item?.key, activeSeason, activeEpisode, isLive, introDb) {
        val target = item
        val lookup = introDb
        if (isLive || target == null || !target.isSeries || lookup == null ||
            target.tmdbId <= 0 || activeSeason <= 0 || activeEpisode <= 0
        ) {
            segmentsResolved = true
            return@LaunchedEffect
        }
        skipSegments = withTimeoutOrNull(4_000L) {
            lookup.segments(target.tmdbId, activeSeason, activeEpisode)
        }
        segmentsResolved = true
        // Warm the successor so its boundaries are on hand when the credits of
        // this episode begin.
        val following = nextSlotLatest.value
        if (following != null) {
            withTimeoutOrNull(4_000L) {
                lookup.segments(target.tmdbId, following.season, following.number)
            }
        }
    }
    // Explicit audio/caption picks outlive a player rebuild (buffer settings,
    // decoder cycle, native fallback) but not a change of source, whose track
    // list is unrelated.
    var audioPick by remember(playbackUrl, item?.key) { mutableStateOf<SavedTrackPick?>(null) }.also { state.audioPick = it }
    var textPick by remember(playbackUrl, item?.key) { mutableStateOf<SavedTrackPick?>(null) }.also { state.textPick = it }

    fun dismissNextUp() {
        nextUpCancelled = true
        nextUpOffer = null
    }

    /** Closes the resume card and leaves the player paused on its saved frame. */
    fun dismissResumeOffer() {
        if (resumeOfferAtMs == null) return
        resumeOfferAtMs = null
        externalMessage = null
        interaction++
    }

    fun wake(target: OsdFocus = OsdFocus.PLAY) {
        osdFocusTarget = target
        osdVisible = true
        interaction++
    }

    /**
     * Leaves the player before a source ever starts. Both pre-play surfaces —
     * the search overlay and the manual picker — and BACK land here, so a
     * refused play returns to the title instead of picking a source for the
     * viewer.
     */
    fun cancelPrePlay() {
        cancelled = true
        showPicker = false
        onExit()
    }

    fun cycleAspect() {
        aspectMode = AspectMode.entries[(aspectMode.ordinal + 1) % AspectMode.entries.size]
        interaction++
    }

    LaunchedEffect(options.size) {
        if (optionIndex > options.lastIndex) optionIndex = 0
    }

    LaunchedEffect(current?.url) {
        val target = current ?: return@LaunchedEffect
        val repo = repository ?: return@LaunchedEffect
        // A named VOD player is the more explicit choice, so the chooser waits;
        // live and direct-URL previews keep the plain EXTERNAL behavior.
        val vodDefault = item != null && directUrl == null && !isLive &&
            settings.externalVodPlayer.isNotBlank()
        if (!autoHandoff && settings.playbackEngine == PlaybackEngine.EXTERNAL && !vodDefault) {
            autoHandoff = true
            // Closing waits for the chosen app to actually cover this screen;
            // a launch that never lands leaves the built-in player intact.
            handoffProof.arm(SystemClock.elapsedRealtime())
            if (repo.openExternally(
                    url = target.url,
                    headers = target.headers,
                    kind = target.streamKind ?: StreamUrls.kindOf(target.url)
                )
            ) {
                handoffQueue = listOf(null)
                handoffStep = 0
                handoffTarget = target
                handoffLabel = "the system chooser"
            } else {
                handoffProof.settle()
                externalMessage = "External hand-off unavailable · using built-in player"
            }
        }
    }

    val nativeRequired = current != null
    val playbackHeaders = remember(current) { current?.headers.orEmpty() }
    val playbackDrm = remember(current) { current?.drm }
    // Short links and token endpoints have no extension; the repository fills
    // this in when it can, and the load path discovers it otherwise.
    val playbackKind = remember(current) {
        current?.streamKind ?: StreamUrls.kindOf(current?.url)
    }
    // HLS can play either from the origin or through the loopback proxy, which
    // re-sends playlists, keys and segments with the configured browser profile.
    // AUTO starts direct and falls back to the proxy when the origin refuses the
    // request or the tune does not start; the answer is remembered per origin,
    // so a header-gated provider is only learned once. The manual pin is kept
    // for the current player session.
    var transportMode by remember { mutableStateOf(TransportMode.AUTO) }.also { state.transportMode = it }
    // Per source: the route this prepare actually took, and whether the direct
    // attempt already failed, so AUTO falls back exactly once.
    var directRoute by remember(playbackUrl) { mutableStateOf(false) }.also { state.directRoute = it }
    var directFailed by remember(playbackUrl) { mutableStateOf(false) }.also { state.directFailed = it }
    // A denial only proves the origin refused the direct route. The proxy
    // verdict is written once that route actually plays, so a session-limit
    // ban that denies both routes never pins the origin to the proxy for the
    // whole verdict lifetime.
    var pendingProxyVerdict by remember(playbackUrl) { mutableStateOf(false) }.also { state.pendingProxyVerdict = it }
    // A proxy upstream trip may still leave the origin reachable directly, even
    // after AUTO once chose the proxy; force that single attempt.
    var proxyFallback by remember(playbackUrl) { mutableStateOf(false) }.also { state.proxyFallback = it }
    // A native engine that decodes audio but never creates a video output
    // leaves a black screen; the source is then rebuilt on the built-in player.
    // Session-scoped: the fallback says the engine cannot run on this device, so
    // the next zapped channel must not retry it again.
    var nativeFallback by remember { mutableStateOf(false) }.also { state.nativeFallback = it }
    // The load path types an extensionless link by walking it once. Keeping the
    // answer lets the adaptive window apply from the first prepare and stops a
    // rebuild from resolving the same link a second time.
    var discoveredSource by remember(playbackUrl) { mutableStateOf<SourceResolution?>(null) }.also { state.discoveredSource = it }
    // Only HLS has a proxy alternative; a progressive MP4/Matroska link always
    // plays from the origin, so the route control is hidden for it.
    val proxyCapable = isHlsUrl(playbackUrl, playbackKind ?: discoveredSource?.kind)
    // Raw IP transport (udp/rtp) has no Media3 data source: libVLC joins the
    // group, so the profile engine is forced while the configured engine is
    // not External. The group flag drives the Wi-Fi multicast lock below.
    val forcedEngine = remember(playbackUrl, settings.playbackEngine) {
        Multicast.engineFor(playbackUrl, settings.playbackEngine)
    }
    val multicastGroup = remember(playbackUrl) { Multicast.isGroup(playbackUrl) }
    // The verdict is per origin, not per link: every channel on a gated host
    // benefits from the one denial that taught it.
    val transportOrigin = remember(playbackUrl, discoveredSource) {
        StreamUrls.originOf(discoveredSource?.url ?: playbackUrl)
    }
    val originVerdict = app?.container?.transportMemory?.verdict(transportOrigin)
    val lowRamDevice = remember { DeviceProfile.isLowRam(context) }
    // Buffer settings are rebuild-class: the load control and the native
    // engine caches are fixed at construction. They enter the build only after
    // the selection has settled, so sweeping the tier row rebuilds once.
    val bufferSelection = BufferSelection(
        tier = settings.bufferTier,
        lowLatency = settings.lowLatency,
        highCapacity = settings.highCapacityBuffer
    )
    var settledBuffer by remember { mutableStateOf(bufferSelection) }.also { state.settledBuffer = it }
    LaunchedEffect(bufferSelection) {
        if (bufferSelection == settledBuffer) return@LaunchedEffect
        delay(BUFFER_SETTLE_MS)
        settledBuffer = bufferSelection
    }
    val profileAdaptive = remember(playbackUrl, playbackKind, discoveredSource) {
        isAdaptiveUrl(playbackUrl, playbackKind ?: discoveredSource?.kind)
    }
    // One resolution for the build, the live re-apply paths and the panels.
    // Buffer fields come from the settled selection, so the player key only
    // moves once a sweep has finished; everything else is already live.
    // Remembered because this composable also hosts the one-second playhead
    // state: without the key it reallocated the profile and its rebuild-key
    // list on every tick for no change.
    val profile = remember(
        settings,
        decoderMode,
        profileAdaptive,
        isLive,
        lowRamDevice,
        settledBuffer,
        playbackHeaders,
        nativeFallback,
        forcedEngine
    ) {
        playbackProfile(
            settings = settings,
            decoder = decoderMode,
            adaptive = profileAdaptive,
            lowRam = lowRamDevice,
            tier = settledBuffer.tier,
            lowLatency = settledBuffer.lowLatency,
            highCapacityVod = settledBuffer.highCapacity,
            headers = playbackHeaders,
            forceBuiltIn = nativeFallback,
            forceEngine = forcedEngine,
            live = isLive
        )
    }
    // Reloads (retry timer, proxy bypass, RELOAD button) re-prepare the same
    // player instance instead of building a new one: tearing down Media3 or a
    // native engine costs a codec re-init and drops every buffered segment,
    // which turns a transient network blip into a multi-second black screen.
    // Live zapping is the same trade at channel granularity: the URL is not a
    // build key there, so one engine lasts the session and each zap swaps the
    // MediaItem. Only a changed engine profile (settings, native headers,
    // adaptive class) or a DRM stream rebuilds it.
    val playerInstanceKey = if (isLive) null else playbackUrl
    val builtPlayer: BuiltPlayer? = remember(
        nativeRequired,
        playerInstanceKey,
        isLive,
        profile.rebuildKey,
        playbackDrm,
        nativeFallback
    ) {
        if (nativeRequired) {
            buildPlayer(
                context = context,
                profile = profile,
                isLive = isLive,
                drm = playbackDrm,
                subtitlesDisabled = dropSubtitles,
                subtitleLanguage = preferredSubtitleLanguage(activeProfile),
                eqState = eqState,
                gainState = gainState
            )
        } else {
            null
        }
    }
    val playerOrNull: Player? = builtPlayer?.player
    fun saveProgressThrottled(force: Boolean = false) {
        if (isLive) return
        val target = playerOrNull ?: return
        val activePlan = progressPlan.value ?: return
        if (!progressSaveThrottle.shouldSave(force)) return
        persistProgress(repository, activePlan, progressEpisodeTitle.value, target)
    }
    // Save before leaving so the player is still alive when its position and
    // duration are read. Waiting for composition disposal can read them after
    // the instance has already been released.
    fun leavePlayer() {
        saveProgressThrottled(force = true)
        onExit()
    }
    BackHandler {
        when {
            locked -> osdVisible = true
            panel != null -> {
                panel = null
                if (!osdVisible) wake()
            }
            showPicker -> {
                // Before a source plays the picker is the play trigger, so BACK
                // cancels back to the title. Mid-playback it is a source switch:
                // close it and keep the player.
                if (current == null) {
                    cancelPrePlay()
                } else {
                    showPicker = false
                    if (!osdVisible) wake()
                }
            }
            current == null -> cancelPrePlay()
            osdVisible -> hideOsd()
            // The pill is hidden while the OSD is up, so BACK only reaches it
            // from the clean video surface.
            resumeOfferAtMs != null -> dismissResumeOffer()
            nextUpSlot != null -> dismissNextUp()
            else -> leavePlayer()
        }
    }
    // VLC and Media3 open HTTPS themselves; MPV routes everything through the
    // loopback proxy, so the DIRECT pin cannot change its route.
    val engineCanDirect = playerOrNull?.canBypassProxy() ?: true
    // VOD resumes where the replaced player stopped; live re-tunes to the edge.
    var carryOverPositionMs by remember(playbackUrl) { mutableLongStateOf(0L) }.also { state.carryOverPositionMs = it }
    DisposableEffect(playerOrNull, isLive) {
        onDispose {
            val leaving = playerOrNull
            if (leaving != null && !isLive) {
                saveProgressThrottled(force = true)
                carryOverPositionMs = leaving.currentPosition.coerceAtLeast(0L)
            }
            leaving?.release()
        }
    }
    // A multicast group only reaches the app over Wi-Fi while the platform
    // multicast lock is held. The lock follows the group across zaps and is
    // released when a non-group source takes over or the player leaves.
    DisposableEffect(multicastGroup) {
        if (!multicastGroup) {
            onDispose {}
        } else {
            val lock = MulticastLock(context)
            lock.acquire()
            onDispose { lock.release() }
        }
    }
    // A requested native engine can come back as the built-in player: its
    // library is missing, the API floor is not met, or construction threw.
    // Record the fallback so later rebuilds do not retry a dead engine on every
    // settings change. DRM streams skip the engine by design and are excluded.
    LaunchedEffect(playerOrNull, profile.engine, nativeFallback) {
        if (nativeFallback || playbackDrm != null) return@LaunchedEffect
        val requested = settings.playbackEngine
        if (requested != PlaybackEngine.VLC && requested != PlaybackEngine.MPV) {
            return@LaunchedEffect
        }
        if (playerOrNull != null && playerOrNull !is NativeEnginePlayer) {
            Log.w(
                "StreamLine:player",
                "${requested.name} unavailable · staying on the built-in player"
            )
            nativeFallback = true
        }
    }
    // UA and headers are live-class for Media3: the factory hands every new
    // data source the current properties, so no codec re-init is needed.
    LaunchedEffect(builtPlayer, profile.userAgent, profile.headers) {
        builtPlayer?.liveHeaders?.update(profile.userAgent, profile.headers)
    }
    // The preferred display mode is owned by the player window; hand the
    // launcher back its original rate instead of leaving it at 24 Hz.
    DisposableEffect(Unit) {
        onDispose { FrameRateMatching.restore(activity) }
    }

    // Android 12+ can retime the HDMI link without blanking (HDMI 2.1a QMS),
    // but only when the request goes through the strategy-aware frame-rate
    // call on the surface that carries the video. Media3's own hint uses the
    // strategy-less overload, so with AFR on this app owns the request and
    // Media3's hint is switched off below.
    val seamlessRate = remember { SeamlessFrameRateController() }
    LaunchedEffect(playerOrNull, settings.frameRateMatching) {
        val exo = playerOrNull as? ExoPlayer ?: return@LaunchedEffect
        exo.ownFrameRateRequests(settings.frameRateMatching && SeamlessFrameRate.supported)
        if (!settings.frameRateMatching) seamlessRate.request(0f)
    }

    // Media3 keeps the counters (dropped frames, bandwidth, underruns) that the
    // old buffer-size bar hinted at. Attach once per player so a stats panel can
    // read them on demand instead of paying attention to them continuously. The
    // reads below use the per-session stats: a retained live engine opens a new
    // session per channel, so the panel and the dropped-frame cap describe the
    // channel on screen instead of the whole zapping session.
    val playbackStatsListener = remember { PlaybackStatsListener(false, null) }
    // One probe per source: a retained live player keeps its instance across
    // channel zaps, so the previous channel's decoder names must not survive.
    val decoderProbe = remember(playbackUrl) { DecoderProbe() }
    DisposableEffect(playerOrNull, decoderProbe) {
        // Analytics counters only exist on the built-in engine; native engines
        // report what they can through the same Player state instead.
        val target = playerOrNull as? ExoPlayer ?: return@DisposableEffect onDispose { }
        target.addAnalyticsListener(playbackStatsListener)
        target.addAnalyticsListener(decoderProbe)
        onDispose {
            target.removeAnalyticsListener(playbackStatsListener)
            target.removeAnalyticsListener(decoderProbe)
        }
    }
    // Polled once a second while the panel is open, and refreshed with it so
    // the estimate shown is the one ABR is using now, not the session mean.
    val osdStats = rememberOsdStats(panel, playerOrNull, playbackStatsListener, decoderProbe)

    // Set when the decoder cannot keep up with the selected rendition; the
    // video ceiling then drops to 720p for the rest of this source.
    var droppedFrameCapHeight by remember(playbackUrl) { mutableIntStateOf(0) }.also { state.droppedFrameCapHeight = it }
    LaunchedEffect(playerOrNull, playbackUrl) {
        if (playerOrNull !is ExoPlayer) return@LaunchedEffect
        while (isActive) {
            delay(DROPPED_FRAME_WINDOW_MS)
            if (droppedFrameCapHeight > 0) return@LaunchedEffect
            val stats = runCatching { playbackStatsListener.playbackStats }.getOrNull()
                ?: continue
            if (stats.totalPlayTimeMs < DROPPED_FRAME_MIN_PLAY_MS) continue
            val rate = stats.droppedFramesRate
            if (rate >= DROPPED_FRAME_PERCENT) {
                Log.i(
                    "StreamLine:player",
                    "Dropped ${stats.totalDroppedFrames} frames (${rate}%) · capping video at " +
                        "${DROPPED_FRAME_FALLBACK_HEIGHT}p"
                )
                droppedFrameCapHeight = DROPPED_FRAME_FALLBACK_HEIGHT
                return@LaunchedEffect
            }
        }
    }

    /**
     * Where a replacement source should pick up. Prefers the live playhead but
     * falls back to the mirrored one, because a fatal error resets the player
     * to IDLE and [ExoPlayer.getCurrentPosition] then reports 0.
     */
    fun resumePosition(): Long {
        val active = playerOrNull
        if (active != null && active.playbackState != Player.STATE_IDLE) {
            val live = active.currentPosition
            if (live > 0) return live
        }
        return lastKnownPositionMs
    }

    fun notePlayhead(positionMs: Long) {
        lastKnownPositionMs = positionMs.coerceAtLeast(0L)
    }

    /** Takes the offered spot: seeks there and resumes playback. */
    fun continueResumeOffer() {
        val at = resumeOfferAtMs ?: return
        val target = playerOrNull ?: return
        resumeOfferAtMs = null
        if (target.playbackState == Player.STATE_IDLE) {
            runCatching { target.prepare() }
        }
        runCatching { target.seekTo(at) }
        lastKnownPositionMs = at
        target.playWhenReady = true
        externalMessage = "Continuing at ${formatTime(at)}"
        interaction++
    }

    /** Starts the title again from the first frame. */
    fun restartResumeOffer() {
        val target = playerOrNull ?: return
        resumeOfferAtMs = null
        if (target.playbackState == Player.STATE_IDLE) {
            runCatching { target.prepare() }
        }
        runCatching { target.seekTo(0L) }
        lastKnownPositionMs = 0L
        target.playWhenReady = true
        externalMessage = "Starting over"
        interaction++
    }

    fun attemptFailover(): Boolean {
        val pool = options.indices.filter {
            it != optionIndex && it !in failedIndices && options[it].url.isNotBlank() &&
                !SessionUrlMemory.isUnavailable(options[it].url)
        }
        // A parked token is only picked when nothing else is left; the 429
        // wait ladder then runs against it instead of a source slot.
        val next = pool.filterNot { SessionUrlMemory.isLimited(options[it].url) }.minOrNull()
            ?: pool.minOrNull()
            ?: return false
        // Live failover tunes to the new edge; a stale playhead would rewind
        // into the provider's window (or outside it) instead of continuing.
        val resumeMs = if (!isLive) resumePosition().takeIf { it > 5_000 } else null
        failedIndices = failedIndices + optionIndex
        if (resumeMs != null) pendingSeekMs = resumeMs
        Log.i("StreamLine:player", "Failover → ${options[next].name} · resume ${resumeMs ?: 0} ms")
        failoverNote = "Switching to ${options[next].name}"
        optionIndex = next
        reloadToken++
        interaction++
        return true
    }

    var nativeError by remember { mutableStateOf<PlaybackFailure?>(null) }.also { state.nativeError = it }
    // Scoped to the source: a fresh stream must not inherit the previous one's
    // spent retry budget, which otherwise opens the panel after the first error.
    var reconnectAttempt by remember(playbackUrl) { mutableIntStateOf(0) }.also { state.reconnectAttempt = it }
    // Slips past the live edge are re-prepared straight to the edge; they are
    // counted apart from reconnectAttempt so a hiccup never spends the budget a
    // real reconnect needs.
    var liveEdgeRecoveries by remember(playbackUrl) { mutableIntStateOf(0) }.also { state.liveEdgeRecoveries = it }
    var reconnectNotice by remember { mutableStateOf<String?>(null) }.also { state.reconnectNotice = it }
    // Per source: a pending backoff for the old stream must not fire against
    // the one the viewer just tuned to.
    var retryPlanMs by remember(playbackUrl) { mutableStateOf<Long?>(null) }.also { state.retryPlanMs = it }
    // Live stall retries stay in place: the player keeps its instance and
    // buffer, and jumps to the live edge after this backoff. Scoped to the
    // source like retryPlanMs.
    var liveStallRetryMs by remember(playbackUrl) { mutableStateOf<Long?>(null) }.also { state.liveStallRetryMs = it }
    // Bumped after an in-place live retry so the stall watchdog starts a fresh
    // window on the recovered player.
    var stallWatchToken by remember(playbackUrl) { mutableIntStateOf(0) }.also { state.stallWatchToken = it }
    // Repeated transport failures at the proxy mean the upstream is gone; the
    // player is pushed out of its retry loop instead of waiting it out.
    val proxyTrips = remember(playbackUrl) { MutableSharedFlow<String>(extraBufferCapacity = 4) }
    var proxyStreamId by remember(playbackUrl) { mutableStateOf<String?>(null) }.also { state.proxyStreamId = it }
    var lastRecoveryAt by remember(playbackUrl) { mutableLongStateOf(0L) }.also { state.lastRecoveryAt = it }

    // A frozen playhead otherwise keeps the loader retrying for over a minute.
    // Surface it like a failed tune; RELOAD keeps the VOD playhead.
    fun recordLiveFailure() {
        if (!isLive) return
        channels.getOrNull(liveIndex)?.let { app?.container?.channelHealth?.recordFailure(it.key) }
    }

    /**
     * Next index in [delta]'s direction, hopping over channels already marked
     * dead. Returns [from] when every channel that way is dead so zapping can
     * never land on a known-broken entry at the end of the list.
     */
    fun liveIndexAfter(from: Int, delta: Int): Int {
        val step = if (delta >= 0) 1 else -1
        val healthStore = app?.container?.channelHealth
            ?: return (from + step).coerceIn(0, channels.lastIndex)
        var index = from + step
        while (index in channels.indices) {
            if (!healthStore.isDead(channels[index].key)) return index
            index += step
        }
        return from
    }

    fun recoverStalledPlayback(title: String, detail: String) {
        // Most stalls are the provider recycling a session, so re-prepare the
        // same source before the panel (and its failover) takes over. The
        // budget is shared with error reconnects: a source that keeps freezing
        // escalates instead of retrying forever.
        val target = playerOrNull
        if (target != null && reconnectAttempt < stallRetryLimit(isLive)) {
            reconnectAttempt += 1
            val waitMs = stallRetryDelayMs(reconnectAttempt, isLive)
            val plan = stallRetryPlan(
                isLive = isLive,
                positionMs = resumePosition(),
                isNativeEngine = target is NativeEnginePlayer
            )
            nativeError = null
            failoverNote = null
            when (plan.mode) {
                StallRetryMode.LIVE_EDGE_IN_PLACE -> {
                    // The player is not stopped: its instance and buffer stay,
                    // and after the backoff it re-prepares in place at the live
                    // edge. Stopping would throw the buffer away and pay the
                    // start gate again.
                    Log.i(
                        "StreamLine:player",
                        "stall · re-preparing in place at the live edge in $waitMs ms " +
                            "(attempt $reconnectAttempt/${stallRetryLimit(isLive)})"
                    )
                    reconnectNotice = "Playback stalled · reconnecting in ${waitMs / 1000}s"
                    liveStallRetryMs = waitMs
                }
                StallRetryMode.LIVE_RELOAD -> {
                    // VLC/mpv need a fresh load to reopen a stalled live stream;
                    // an in-place prepare/seek leaves their dead socket in place.
                    runCatching { target.stop() }
                    Log.i(
                        "StreamLine:player",
                        "stall · reloading the live source in $waitMs ms " +
                            "(attempt $reconnectAttempt/${stallRetryLimit(isLive)})"
                    )
                    reconnectNotice = "Playback stalled · reconnecting in ${waitMs / 1000}s"
                    retryPlanMs = waitMs
                }
                StallRetryMode.STOP_AND_RESUME -> {
                    // A film keeps its playhead: stop, then reload and seek
                    // back to the saved spot.
                    pendingSeekMs = plan.resumePositionMs
                    runCatching { target.stop() }
                    Log.i(
                        "StreamLine:player",
                        "stall · re-preparing the same source in $waitMs ms " +
                            "(attempt $reconnectAttempt/${stallRetryLimit(isLive)})"
                    )
                    reconnectNotice = "Playback stalled · reconnecting in ${waitMs / 1000}s"
                    retryPlanMs = waitMs
                }
            }
            return
        }
        if (reconnectAttempt > 0) {
            Log.w(
                "StreamLine:player",
                "stall · retries exhausted after $reconnectAttempt attempt(s); opening the panel"
            )
        }
        // AUTO's last move before the panel: a frozen direct connection may be
        // an origin that only answers the proxy's browser profile.
        if (target != null && proxyCapable && directRoute && !directFailed &&
            transportMode == TransportMode.AUTO
        ) {
            directFailed = true
            pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 5_000 }
            runCatching { target.stop() }
            nativeError = null
            failoverNote = null
            reconnectNotice = "Stalled on the direct route · switching to the proxy"
            retryPlanMs = null
            liveStallRetryMs = null
            reloadToken++
            return
        }
        nativeError = PlaybackFailure(
            kind = FailureKind.NETWORK,
            title = title,
            detail = detail,
            action = "Reload to resume, or choose another source."
        )
        failoverNote = null
        reconnectNotice = null
        retryPlanMs = null
        liveStallRetryMs = null
        recordLiveFailure()
    }

    fun recoverFromProxyFailure() {
        val action = proxyRecoveryAction(
            hasError = nativeError != null,
            directRoute = directRoute,
            transportMode = transportMode,
            retryPending = retryPlanMs != null || liveStallRetryMs != null,
            directFailed = directFailed,
            canBypassProxy = playerOrNull?.canBypassProxy() ?: true,
            requiresBrowserMask = proxyStreamId?.let {
                NativeStreamProxy.requiresBrowserMask(it)
            } == true
        )
        when (action) {
            ProxyRecoveryAction.NONE -> return
            ProxyRecoveryAction.RETRY_SAME_SOURCE -> {
                // Proxy-only engines (mpv) have no direct fallback. Retry the
                // same source through the proxy instead of waiting for the
                // loader to give up on its own.
                recoverStalledPlayback(
                    title = if (isLive) "Channel stalled" else "Playback stalled",
                    detail = "The provider stopped answering through the proxy."
                )
                return
            }
            ProxyRecoveryAction.SWITCH_DIRECT -> {
                val target = playerOrNull ?: return
                val now = SystemClock.elapsedRealtime()
                if (now - lastRecoveryAt < RECOVERY_COOLDOWN_MS) return
                lastRecoveryAt = now
                pendingSeekMs = if (!isLive) resumePosition().takeIf { it > 5_000 } else null
                runCatching { target.stop() }
                reconnectNotice = "Provider unreachable · reconnecting directly"
                proxyFallback = true
                reloadToken++
            }
        }
    }

    /**
     * Applies a manual route choice. Pinned modes suppress the automatic
     * fallbacks, so DIRECT really stays direct until the viewer changes it.
     * Switching only re-prepares when the resulting route differs; flipping
     * AUTO↔DIRECT while both already play direct must not restart the stream.
     */
    fun setTransportMode(mode: TransportMode) {
        val currentVerdict = app?.container?.transportMemory?.verdict(transportOrigin)
        val target = playerOrNull
        val nextDirect = transportUsesDirect(
            mode = mode,
            verdict = if (mode == TransportMode.AUTO) currentVerdict else null,
            canDirect = target?.canBypassProxy() ?: true,
            autoDirectFailed = false
        )
        val routeChanges = proxyCapable && nextDirect != directRoute
        transportMode = mode
        if (routeChanges) {
            directFailed = false
            proxyFallback = false
            pendingProxyVerdict = false
            pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 1_000 }
            runCatching { target?.stop() }
            nativeError = null
            failoverNote = null
            reconnectAttempt = 0
            reconnectNotice = null
            retryPlanMs = null
            reloadToken++
            interaction++
        }
    }

    // Channel switching resolves each tune through the addon that published the channel.
    LaunchedEffect(liveIndex, isLive) {
        val repo = repository ?: return@LaunchedEffect
        if (!isLive || liveIndex == tunedIndex) return@LaunchedEffect
        val channel = channels.getOrNull(liveIndex) ?: return@LaunchedEffect
        channelResolving = true
        val resolved = withTimeoutOrNull(20_000L) {
            runCatching { repo.liveStream(channel) }.getOrNull()
        }
        channelResolving = false
        val option = resolved?.option
        if (option != null) {
            channelOption = option
            tunedIndex = liveIndex
            nativeError = null
            failoverNote = null
        } else {
            app?.container?.channelHealth?.recordFailure(channel.key)
            failoverNote = when {
                resolved?.externalOnly == true ->
                    "${channel.name} only plays in an external player (UDP/RTP/RTSP) · " +
                        "open it from the Live tab."
                resolved?.error != null -> "Could not tune ${channel.name}: ${resolved.error}"
                resolved?.externalUrl != null ->
                    "${channel.name} has no direct stream · the addon only links a watch page."
                else -> "Could not tune ${channel.name}"
            }
            // The previous channel keeps playing; leaving liveIndex on the failed
            // one would relabel that stream with the wrong channel and need an
            // extra press before a retry can even start.
            if (tunedIndex in channels.indices) liveIndex = tunedIndex
        }
    }

    // Channel surfing is the dominant Live interaction. While the OSD is open
    // (i.e. the user is likely to zap next), resolve the neighbours' manifests
    // ahead of time so a press is served from cache instead of paying the full
    // addon round trip.
    LaunchedEffect(osdVisible, isLive, liveIndex) {
        if (!osdVisible || !isLive) return@LaunchedEffect
        val repo = repository ?: return@LaunchedEffect
        delay(400)
        // The neighbour resolve pulls manifests from the same CDN the channel
        // on screen is still filling from. While the player is buffering (or
        // has failed) that read is the one the viewer is waiting on, so leave
        // the prefetch for the next OSD open instead of stealing its bytes.
        val target = playerOrNull
        if (target != null && target.playbackState != Player.STATE_READY) return@LaunchedEffect
        listOf(liveIndex - 1, liveIndex + 1).forEach { index ->
            channels.getOrNull(index)?.let { channel ->
                runCatching { repo.prefetchLive(channel) }
            }
        }
    }

    fun cycleDecoder() {
        pendingSeekMs = if (isLive) null else resumePosition()
        decoderMode = when (decoderMode) {
            DecoderType.AUTO, DecoderType.SW -> DecoderType.HW
            DecoderType.HW -> DecoderType.HW_PLUS
            DecoderType.HW_PLUS -> DecoderType.SW
        }
        interaction++
    }

    fun toggleStereoDownmix() {
        val store = settingsStore ?: return
        pendingSeekMs = if (isLive) null else resumePosition()
        runCatching { store.update { it.copy(forceStereoDownmix = !it.forceStereoDownmix) } }
        interaction++
    }

    fun toggleVolumeNormalization() {
        val store = settingsStore ?: return
        pendingSeekMs = if (isLive) null else resumePosition()
        runCatching { store.update { it.copy(normalizeVolume = !it.normalizeVolume) } }
        interaction++
    }

    fun chooseOption(index: Int, resume: Boolean) {
        saveProgressThrottled(force = true)
        optionIndex = index
        failedIndices = emptySet()
        failoverNote = null
        nativeError = null
        pendingSeekMs = if (resume) {
            resumePosition().takeIf { it > 5_000 }
        } else {
            null
        }
        if (!resume) lastKnownPositionMs = 0L
        reloadToken++
        interaction++
    }

    fun playSlot(slot: EpisodeSlot) {
        if (slot.season == activeSeason && slot.number == activeEpisode) return
        saveProgressThrottled(force = true)
        nextUpOffer = null
        activeSeason = slot.season
        activeEpisode = slot.number
        activeEpisodeTitle = slot.title
        optionIndex = 0
        failedIndices = emptySet()
        failoverNote = null
        nativeError = null
        // Null, not 0: a zero pending seek made the prepare gate issue a
        // pointless seekTo(0) on the fresh episode and delay its first frame.
        pendingSeekMs = null
        lastKnownPositionMs = 0L
        reloadToken++
        osdFocusTarget = OsdFocus.PLAY
        interaction++
    }

    var isPlaying by remember { mutableStateOf(false) }.also { state.isPlaying = it }
    var buffering by remember { mutableStateOf(false) }.also { state.buffering = it }
    var positionMs by remember { mutableStateOf(0L) }.also { state.positionMs = it }
    var bufferedMs by remember { mutableStateOf(0L) }.also { state.bufferedMs = it }
    var durationMs by remember { mutableStateOf(0L) }.also { state.durationMs = it }

    // Credits start minutes before the file ends, so that marker — not EOF —
    // is when the next episode becomes relevant. A database entry without a
    // credits marker falls back to the same last-minute window a viewer
    // expects from a standard episode, so the offer still appears on time.
    val creditsStartMs = remember(skipSegments, segmentsResolved, durationMs, isLive) {
        when {
            isLive -> null
            else -> skipSegments?.creditsStart(durationMs)
                ?: if (segmentsResolved) fallbackCreditsStartMs(durationMs) else null
        }
    }
    val upNextState = when (val offer = nextUpOffer) {
        null -> UpNextState()
        else -> when (val countdown = offer.countdown) {
            is NextUpCountdown.Playhead -> calculateUpNextState(
                currentPositionMs = positionMs,
                durationMs = durationMs,
                creditsStartMs = creditsStartMs,
                isMovie = item?.isSeries != true,
                isDismissed = nextUpCancelled
            )
            // End-of-file offer: the player is parked on the last frame, so feed
            // the countdown a synthetic window driven by wall time.
            is NextUpCountdown.WallClock -> calculateUpNextState(
                currentPositionMs = countdown.totalMs - countdown.remainingMs,
                durationMs = countdown.totalMs,
                creditsStartMs = 0L,
                isMovie = false,
                isDismissed = nextUpCancelled
            )
        }
    }
    LaunchedEffect(
        creditsStartMs, positionMs, durationMs, nextSlot, nextUpSlot, nextUpCancelled, isLive,
        item?.isSeries
    ) {
        val slot = nextSlot ?: return@LaunchedEffect
        if (isLive || nextUpCancelled || nextUpSlot != null) return@LaunchedEffect
        val offer = calculateUpNextState(
            currentPositionMs = positionMs,
            durationMs = durationMs,
            creditsStartMs = creditsStartMs,
            isMovie = item?.isSeries != true,
            isDismissed = nextUpCancelled
        )
        if (!offer.isVisible) return@LaunchedEffect
        val dueAt = durationMs - CREDITS_END_MARGIN_S * 1_000L
        // Seeking into the final seconds should not switch episodes on its own;
        // the offer only arms while there is still something to hand off to.
        if (positionMs >= dueAt) return@LaunchedEffect
        nextUpOffer = UpNextOffer(slot, NextUpCountdown.Playhead(dueAt))
    }

    LaunchedEffect(nextUpSlot, nextUpOffer?.countdown is NextUpCountdown.WallClock) {
        val offer = nextUpOffer ?: return@LaunchedEffect
        when (val countdown = offer.countdown) {
            is NextUpCountdown.Playhead -> {
                // Mirror the playhead so pausing keeps the offer pending instead
                // of switching episodes mid-pause.
                while (positionMs < countdown.dueAtMs) delay(200L)
            }
            is NextUpCountdown.WallClock -> {
                val deadline = SystemClock.elapsedRealtime() + countdown.remainingMs
                while (true) {
                    val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    val current = nextUpOffer
                    if (current == null || current.slot != offer.slot) return@LaunchedEffect
                    nextUpOffer = current.copy(
                        countdown = NextUpCountdown.WallClock(remaining, countdown.totalMs)
                    )
                    if (remaining <= 0L) break
                    delay(100L)
                }
            }
        }
        nextUpOffer = null
        playSlot(offer.slot)
    }

    var liveGuide by remember { mutableStateOf(EpgGuide.EMPTY) }.also { state.liveGuide = it }
    var liveNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }.also { state.liveNowMs = it }
    var audioAudit by remember { mutableStateOf<AudioAudit?>(null) }.also { state.audioAudit = it }
    var videoPixelSize by remember { mutableStateOf(IntSize.Zero) }.also { state.videoPixelSize = it }
    var isScrubbing by remember { mutableStateOf(false) }.also { state.isScrubbing = it }
    var scrubFraction by remember { mutableFloatStateOf(0f) }.also { state.scrubFraction = it }
    var wasPlayingBeforeScrub by remember { mutableStateOf(false) }.also { state.wasPlayingBeforeScrub = it }
    // Throttles the live preview seeks issued while the finger is on the bar.
    var lastScrubSeekAt by remember { mutableLongStateOf(0L) }.also { state.lastScrubSeekAt = it }
    // Automatic live-edge jumps stay quiet for a while after a manual seek so
    // a live rewind is not pulled back to the edge on the next drift check.
    var lastUserSeekAt by remember { mutableLongStateOf(0L) }.also { state.lastUserSeekAt = it }

    // Hold a partial wake lock and a high-performance Wi-Fi lock while media is
    // running or refilling; the OS otherwise lets the radio doze mid-stream.
    // Releasing them the moment playback dips into buffering is exactly when a
    // slow segment needs the lock most.
    val holdPlaybackLocks = isPlaying || buffering
    DisposableEffect(playerOrNull, holdPlaybackLocks) {
        if (playerOrNull == null || !holdPlaybackLocks) return@DisposableEffect onDispose { }
        val locks = PlaybackLocks.acquire(context)
        onDispose { locks.release() }
    }

    DisposableEffect(playerOrNull) {
        val target = playerOrNull ?: return@DisposableEffect onDispose { }
        // Native engines discover the video track after demux and can refine the
        // frame rate once the first frame is decoded, so AFR re-checks on every
        // signal that carries track information, not just the first Tracks push.
        fun syncFrameRate(snapshot: Tracks? = tracks) {
            if (!settings.frameRateMatching) return
            val rate = (target as? ExoPlayer)?.videoFormat?.frameRate
                ?: snapshot?.let { firstFormat(it, C.TRACK_TYPE_VIDEO) }?.frameRate
                ?: 0f
            // A track swap passes through states with no known rate; they must
            // not release the current request and bounce the display.
            if (rate <= 0f) return
            if (SeamlessFrameRate.supported) {
                // The seamless request never blanks the panel: the platform
                // takes the rate through QMS when the TV/link can do it and
                // otherwise leaves the display alone.
                seamlessRate.request(seamlessRequestRate(rate, target.playbackParameters.speed))
            } else {
                FrameRateMatching.apply(activity, rate)
            }
        }
        // A retained live engine carries the previous channel's overrides, so
        // the preferred language and the saved picks are scoped to the item,
        // not to the instance: every rebuild and every zap parses fresh groups.
        var trackItem: MediaItem? = null
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) syncFrameRate()
                // Pausing or stopping is the moment a viewer leaves the film;
                // persist the playhead at once so Continue Watching is current
                // in the same app session, even while buffering.
                if (!playing && target.playbackState != Player.STATE_IDLE) {
                    saveProgressThrottled(force = true)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    nativeError = null
                    failoverNote = null
                    reconnectNotice = null
                    retryPlanMs = null
                    liveStallRetryMs = null
                }
                if (playbackState == Player.STATE_ENDED) {
                    // Roll into the next episode after a short, cancellable
                    // countdown so a binge never stalls.
                    val slot = nextSlotLatest.value
                    if (!isLive && slot != null) {
                        val windowMs = NEXT_UP_SECONDS * 1_000L
                        nextUpOffer = UpNextOffer(
                            slot,
                            NextUpCountdown.WallClock(windowMs, windowMs)
                        )
                    } else if (isLive) {
                        // A provider that ends its live playlist (placeholder
                        // loops, VOD-style manifests) leaves the player parked on
                        // the last frame without raising an error, so the channel
                        // would sit frozen with no way back but exiting. Surface
                        // the usual panel; reloading starts a fresh tune instead
                        // of auto-retrying, which a zero-length playlist would
                        // turn into a reload storm.
                        recordLiveFailure()
                        nativeError = PlaybackFailure(
                            kind = FailureKind.SOURCE,
                            title = "Channel ended",
                            detail = "The provider stopped sending this stream.",
                            action = "Reload to tune in again."
                        )
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                // Snapshot the playhead before the failure tears the player down;
                // the failover source resumes from it.
                notePlayhead(maxOf(lastKnownPositionMs, target.currentPosition))
                // An error supersedes a pending stall retry.
                liveStallRetryMs = null
                // A playhead that slid out of the live window is not a fault,
                // and Media3's documented remedy is a re-prepare: it rejoins at
                // the edge without spending a provider session, a source slot,
                // or the channel's health.
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                    liveEdgeRecoveries < LIVE_EDGE_RECOVERY_LIMIT
                ) {
                    liveEdgeRecoveries += 1
                    Log.i(
                        "StreamLine:player",
                        "live edge · re-preparing at the edge " +
                            "(attempt $liveEdgeRecoveries/$LIVE_EDGE_RECOVERY_LIMIT)"
                    )
                    nativeError = null
                    failoverNote = null
                    reconnectNotice = "Catching up to live"
                    retryPlanMs = null
                    runCatching { target.prepare() }
                    return
                }
                // AUTO opens direct. A 401/403/407/451 there is the origin
                // refusing the request itself, not the account being throttled,
                // so hand the URL to the proxy once: it re-sends every playlist
                // and segment with the browser profile this CDN accepts. The
                // proxy verdict is remembered per origin once that route plays,
                // so the next tune there starts on the proxy.
                if (proxyCapable && directRoute && !directFailed &&
                    transportMode == TransportMode.AUTO && error.isOriginDenial()
                ) {
                    directFailed = true
                    pendingProxyVerdict = true
                    if (!isLive) pendingSeekMs = resumePosition().takeIf { it > 5_000 }
                    runCatching { target.stop() }
                    nativeError = null
                    failoverNote = null
                    reconnectNotice = "Origin refused the direct request · retrying through the proxy"
                    retryPlanMs = null
                    reloadToken++
                    return
                }
                // A 429 is the provider refusing new sessions for this exact
                // token. When the list still has a mirror that is not parked,
                // switching beats spending the wait on the throttled one; the
                // URL is remembered so neither a search nor the proxy re-probes
                // it inside its backoff. With no fresh mirror the ladder below
                // waits the provider's Retry-After out.
                if (error.httpStatus() == 429) {
                    options.getOrNull(optionIndex)?.url
                        ?.takeIf { it.isNotBlank() }
                        ?.let { SessionUrlMemory.markLimited(it, error.providerRetryAfterMs()) }
                    val fresh = options.indices.any {
                        it != optionIndex && it !in failedIndices &&
                            options[it].url.isNotBlank() &&
                            !SessionUrlMemory.isUnavailable(options[it].url) &&
                            !SessionUrlMemory.isLimited(options[it].url)
                    }
                    if (fresh && attemptFailover()) {
                        nativeError = null
                        reconnectNotice = null
                        retryPlanMs = null
                        return
                    }
                }
                // Flussonic-style token protection answers 401/403/429 when the
                // account's session limit is hit. Reconnecting straight away (or
                // bypassing the proxy) only adds sessions and refreshes the
                // provider's negative cache, so wait out the ban instead — the
                // provider's own Retry-After wins over our backoff ladder.
                if (error.isHttpAuthorizationFailure() &&
                    reconnectAttempt < providerRetryLimit(isLive)
                ) {
                    reconnectAttempt += 1
                    val waitMs = error.providerRetryAfterMs() ?: providerRetryDelayMs(reconnectAttempt)
                    if (!isLive) pendingSeekMs = resumePosition().takeIf { it > 5_000 }
                    nativeError = null
                    failoverNote = null
                    reconnectNotice =
                        "Provider is limiting this stream · retrying in ${waitMs / 1000}s"
                    retryPlanMs = waitMs
                    return
                }
                // A live edge that drops the socket (reset, DNS, timeout) is
                // usually the provider recycling the session, not a dead
                // channel, and a film's socket drop is just as often a CDN
                // hiccup. Retry the same source with a short backoff before
                // spending a source slot on failover; the budget is shared
                // with stall recovery, so a source that keeps failing still
                // reaches the panel and the automatic source switch.
                if (reconnectAttempt < errorRetryLimit(isLive) &&
                    error.isRetryableInPlace()
                ) {
                    reconnectAttempt += 1
                    val waitMs = transientReconnectDelayMs(reconnectAttempt, isLive)
                    if (!isLive) pendingSeekMs = resumePosition().takeIf { it > 5_000 }
                    nativeError = null
                    failoverNote = null
                    Log.i(
                        "StreamLine:player",
                        if (error.isLicenceAcquisitionFailure()) {
                            "licence · re-acquiring in $waitMs ms · DRM retained " +
                                "(attempt $reconnectAttempt/${errorRetryLimit(isLive)})"
                        } else {
                            "transient · ${error.errorCodeName} · re-preparing the same " +
                                "source in $waitMs ms " +
                                "(attempt $reconnectAttempt/${errorRetryLimit(isLive)})"
                        }
                    )
                    reconnectNotice = if (error.isLicenceAcquisitionFailure()) {
                        "Licence server busy · retrying in ${waitMs / 1000}s"
                    } else if (error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT) {
                        "Stream interrupted · reconnecting in ${waitMs / 1000}s"
                    } else {
                        "Connection lost · reconnecting in ${waitMs / 1000}s"
                    }
                    retryPlanMs = waitMs
                    return
                }
                // The retries above all ran on the direct route. A proxy retry
                // is the last transport-level move before the panel: the proxy
                // fetches through a different stack (its own resolver, cookie-
                // less requests, browser masking), which rescues origins that
                // drop or reset direct sockets. No verdict is recorded — a CDN
                // hiccup is not gating, and the next tune still starts direct.
                if (proxyCapable && directRoute && !directFailed &&
                    transportMode == TransportMode.AUTO &&
                    error.isRetryableInPlace() &&
                    !error.isLicenceAcquisitionFailure()
                ) {
                    directFailed = true
                    if (!isLive) pendingSeekMs = resumePosition().takeIf { it > 5_000 }
                    runCatching { target.stop() }
                    nativeError = null
                    failoverNote = null
                    reconnectNotice = "Direct connection failed · retrying through the proxy"
                    retryPlanMs = null
                    reloadToken++
                    return
                }
                val failure = classifyPlaybackError(error)
                // 404/410 name a dead link rather than a bad route. Remembering
                // it keeps the URL out of failover picks and out of later
                // searches for the rest of the session.
                val status = error.httpStatus()
                if (status == 404 || status == 410 ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
                ) {
                    options.getOrNull(optionIndex)?.url
                        ?.takeIf { it.isNotBlank() }
                        ?.let { SessionUrlMemory.markUnavailable(it) }
                }
                // Only a failure that survives the retries and says something
                // about the channel may mark it dead; a reset, a timeout or a
                // live-edge slip would otherwise make zapping skip a stream
                // that works on the next tune.
                if (isLive && !error.isTransientForChannel()) recordLiveFailure()
                Log.w(
                    "StreamLine:player",
                    "Playback failed (${error.errorCodeName}/${error.errorCode}) · ${failure.kind}"
                )
                nativeError = failure
                reconnectNotice = null
                retryPlanMs = null
            }

    state.chooseOption = ::chooseOption
    state.setTransportMode = ::setTransportMode
    state.wake = ::wake
    state.cancelPrePlay = ::cancelPrePlay

    state.hideOsd = ::hideOsd
    state.setSubtitleScale = ::setSubtitleScale
    state.setSubtitleBackdrop = ::setSubtitleBackdrop
    state.toggleStereoDownmix = ::toggleStereoDownmix
    state.toggleVolumeNormalization = ::toggleVolumeNormalization
    state.resumePosition = ::resumePosition

    val clockFormatter = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
    var clockText by remember { mutableStateOf(clockFormatter.format(java.util.Date())) }.also { state.clockText = it }
    var networkBps by remember { mutableStateOf(0L) }.also { state.networkBps = it }

    state.continueResumeOffer = ::continueResumeOffer
    state.cycleAspect = ::cycleAspect
    state.cycleDecoder = ::cycleDecoder
    state.dismissNextUp = ::dismissNextUp
    state.dismissResumeOffer = ::dismissResumeOffer
    state.forceStereoDownmix = ::forceStereoDownmix
    state.leavePlayer = ::leavePlayer
    state.nativeMediaKey = ::nativeMediaKey
    state.normalizeVolume = ::normalizeVolume
    state.notePlayhead = ::notePlayhead
    state.playSlot = ::playSlot
    state.restartResumeOffer = ::restartResumeOffer
    state.saveProgressThrottled = { saveProgressThrottled() }
    state.seekBy = ::seekBy
    state.showTrickplay = ::showTrickplay
    state.tuneChannel = ::tuneChannel
    state.wake = { wake() }

    // sync vals to state holder
    state.context = context
    state.activity = activity
    state.app = app
    state.repository = repository
    state.settingsStore = settingsStore
    state.activeProfile = activeProfile
    state.firstEpisodeSlot = firstEpisodeSlot
    state.firstSeasonNumber = firstSeasonNumber
    state.plan = plan
    state.progressPlan = progressPlan
    state.progressEpisodeTitle = progressEpisodeTitle
    state.progressSaveThrottle = progressSaveThrottle
    state.isLive = isLive
    state.manualSourcePick = manualSourcePick
    state.baseOptions = baseOptions
    state.addonsEnabled = addonsEnabled
    state.preferredSourceLanguage = preferredSourceLanguage
    state.offeredOptions = offeredOptions
    state.options = options
    state.sourcesHiddenByLimits = sourcesHiddenByLimits
    state.handoffProof = handoffProof
    state.eqState = eqState
    state.gainState = gainState
    state.current = current
    state.currentQuality = currentQuality
    state.qualityChoices = qualityChoices
    state.liveQualityChoices = liveQualityChoices
    state.qualityCapLabel = qualityCapLabel
    state.qualityLabel = qualityLabel
    state.qualityVisible = qualityVisible
    state.title = title
    state.playbackUrl = playbackUrl
    state.fileName = fileName
    state.episodeSlots = episodeSlots
    state.slotIndex = slotIndex
    state.previousSlot = previousSlot
    state.nextSlot = nextSlot
    state.nextSlotLatest = nextSlotLatest
    state.nextUpSlot = nextUpSlot
    state.introDb = introDb
    state.nativeRequired = nativeRequired
    state.playbackHeaders = playbackHeaders
    state.playbackDrm = playbackDrm
    state.playbackKind = playbackKind
    state.proxyCapable = proxyCapable
    state.forcedEngine = forcedEngine
    state.multicastGroup = multicastGroup
    state.transportOrigin = transportOrigin
    state.originVerdict = originVerdict
    state.lowRamDevice = lowRamDevice
    state.bufferSelection = bufferSelection
    state.profileAdaptive = profileAdaptive
    state.profile = profile
    state.playerInstanceKey = playerInstanceKey
    state.builtPlayer = builtPlayer
    state.playerOrNull = playerOrNull
    state.engineCanDirect = engineCanDirect
    state.seamlessRate = seamlessRate
    state.playbackStatsListener = playbackStatsListener
    state.decoderProbe = decoderProbe
    state.osdStats = osdStats
    state.proxyTrips = proxyTrips
    state.creditsStartMs = creditsStartMs
    state.upNextState = upNextState
    state.holdPlaybackLocks = holdPlaybackLocks
    state.lifecycleOwner = lifecycleOwner
    state.liveChannel = liveChannel
    state.liveProgram = liveProgram
    state.playFocus = playFocus
    state.seekFocus = seekFocus
    state.skipFocus = skipFocus
    state.backFocus = backFocus
    state.rootFocus = rootFocus
    state.unlockFocus = unlockFocus
    state.seekEnabled = seekEnabled
    state.clockFormatter = clockFormatter
    state.headerTitleText = headerTitleText
    state.episodeRuntimeMinutes = episodeRuntimeMinutes
    state.lengthLabel = lengthLabel
    state.headerMeta = headerMeta
    state.searchedCount = searchedCount
    state.searchStatus = searchStatus
    state.audioChoices = audioChoices
    state.textChoices = textChoices
    state.settings = settings
    state.badgeCatalog = badgeCatalog
    state.subtitlePicker = subtitlePicker

            override fun onTracksChanged(tracksSnapshot: Tracks) {
                tracks = tracksSnapshot
                // A new item (a rebuild or a live zap on the retained engine)
                // starts from a clean slate: the previous channel's overrides
                // no longer match these groups and would only mislead the
                // selector, so they are dropped before the picks re-apply.
                val itemNow = target.currentMediaItem
                val newItem = itemNow != null && itemNow !== trackItem &&
                    tracksSnapshot.groups.isNotEmpty()
                if (newItem) trackItem = itemNow
                val explicit = target.trackSelectionParameters.buildUpon()
                var hasExplicit = newItem
                if (newItem) {
                    explicit.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    explicit.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    // The preferred language is applied once per item: a zap
                    // parses fresh groups, so keying this to the instance
                    // played the new channel's default track.
                    trackOverride(
                        tracksSnapshot, C.TRACK_TYPE_AUDIO, activeProfile.audioLanguage
                    )?.let { explicit.setOverrideForType(it) }
                }
                // Then the viewer's explicit picks, which the rebuilt item
                // would otherwise silently drop in favour of the defaults.
                audioPick?.let { pick ->
                    savedTrackOverride(tracksSnapshot, C.TRACK_TYPE_AUDIO, pick)?.let {
                        explicit.setOverrideForType(it)
                        hasExplicit = true
                    }
                }
                // A saved caption pick must not outlive the viewer switching
                // captions off: re-applying it here would re-enable the text
                // renderer behind an "Off" label.
                if (!dropSubtitles) {
                    var textPinned = false
                    textPick?.let { pick ->
                        savedTrackOverride(tracksSnapshot, C.TRACK_TYPE_TEXT, pick)?.let {
                            explicit.setOverrideForType(it)
                            hasExplicit = true
                            textPinned = true
                        }
                    }
                    // Auto captions follow a new item (a live zap or a rebuild):
                    // with no saved pick to restore, bind this item's preferred
                    // embedded track instead of leaving the renderer on with no
                    // track selected.
                    if (newItem && !textPinned && !onlineSubtitlesOn &&
                        externalSubtitleUri == null
                    ) {
                        preferredTextOverride(
                            tracksSnapshot, preferredSubtitleLanguage(activeProfile)
                        )?.let {
                            explicit.setOverrideForType(it)
                            hasExplicit = true
                        }
                    }
                }
                if (hasExplicit) {
                    val updated = explicit.build()
                    // Native engines publish Tracks on every ES change; setting
                    // identical parameters again re-selects tracks for nothing.
                    if (updated != target.trackSelectionParameters) {
                        target.trackSelectionParameters = updated
                    }
                }
                val audit = AudioAuditProbe.inspect(
                    context,
                    firstFormat(tracksSnapshot, C.TRACK_TYPE_AUDIO),
                    settings.forceStereoDownmix,
                    settings.normalizeVolume
                )
                if (audit != audioAudit) {
                    audioAudit = audit
                    AudioAuditProbe.log(audit)
                }
                if (settings.frameRateMatching) {
                    // ExoPlayer exposes the selected rendition; VLC and MPV
                    // publish their video track through the same Tracks list,
                    // so both engines drive display matching here.
                    syncFrameRate(tracksSnapshot)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoPixelSize = IntSize(videoSize.width, videoSize.height)
                // VLC only creates its video output once a frame is decoded,
                // which is often after the ES-selected Tracks update.
                syncFrameRate()
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                // The seamless request carries the rendered rate, which moves
                // with the playback speed.
                syncFrameRate()
            }
        }
        target.addListener(listener)
        onDispose { target.removeListener(listener) }
    }

    PlayerScreenEffects2(state)
}

@Composable
fun PlayerScreenEffects2(state: PlayerScreenState) {
            override fun onTracksChanged(tracksSnapshot: Tracks) {
                tracks = tracksSnapshot
                // A new item (a rebuild or a live zap on the retained engine)
                // starts from a clean slate: the previous channel's overrides
                // no longer match these groups and would only mislead the
                // selector, so they are dropped before the picks re-apply.
                val itemNow = target.currentMediaItem
                val newItem = itemNow != null && itemNow !== trackItem &&
                    tracksSnapshot.groups.isNotEmpty()
                if (newItem) trackItem = itemNow
                val explicit = target.trackSelectionParameters.buildUpon()
                var hasExplicit = newItem
                if (newItem) {
                    explicit.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    explicit.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    // The preferred language is applied once per item: a zap
                    // parses fresh groups, so keying this to the instance
                    // played the new channel's default track.
                    trackOverride(
                        tracksSnapshot, C.TRACK_TYPE_AUDIO, activeProfile.audioLanguage
                    )?.let { explicit.setOverrideForType(it) }
                }
                // Then the viewer's explicit picks, which the rebuilt item
                // would otherwise silently drop in favour of the defaults.
                audioPick?.let { pick ->
                    savedTrackOverride(tracksSnapshot, C.TRACK_TYPE_AUDIO, pick)?.let {
                        explicit.setOverrideForType(it)
                        hasExplicit = true
                    }
                }
                // A saved caption pick must not outlive the viewer switching
                // captions off: re-applying it here would re-enable the text
                // renderer behind an "Off" label.
                if (!dropSubtitles) {
                    var textPinned = false
                    textPick?.let { pick ->
                        savedTrackOverride(tracksSnapshot, C.TRACK_TYPE_TEXT, pick)?.let {
                            explicit.setOverrideForType(it)
                            hasExplicit = true
                            textPinned = true
                        }
                    }
                    // Auto captions follow a new item (a live zap or a rebuild):
                    // with no saved pick to restore, bind this item's preferred
                    // embedded track instead of leaving the renderer on with no
                    // track selected.
                    if (newItem && !textPinned && !onlineSubtitlesOn &&
                        externalSubtitleUri == null
                    ) {
                        preferredTextOverride(
                            tracksSnapshot, preferredSubtitleLanguage(activeProfile)
                        )?.let {
                            explicit.setOverrideForType(it)
                            hasExplicit = true
                        }
                    }
                }
                if (hasExplicit) {
                    val updated = explicit.build()
                    // Native engines publish Tracks on every ES change; setting
                    // identical parameters again re-selects tracks for nothing.
                    if (updated != target.trackSelectionParameters) {
                        target.trackSelectionParameters = updated
                    }
                }
                val audit = AudioAuditProbe.inspect(
                    context,
                    firstFormat(tracksSnapshot, C.TRACK_TYPE_AUDIO),
                    settings.forceStereoDownmix,
                    settings.normalizeVolume
                )
                if (audit != audioAudit) {
                    audioAudit = audit
                    AudioAuditProbe.log(audit)
                }
                if (settings.frameRateMatching) {
                    // ExoPlayer exposes the selected rendition; VLC and MPV
                    // publish their video track through the same Tracks list,
                    // so both engines drive display matching here.
                    syncFrameRate(tracksSnapshot)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoPixelSize = IntSize(videoSize.width, videoSize.height)
                // VLC only creates its video output once a frame is decoded,
                // which is often after the ES-selected Tracks update.
                syncFrameRate()
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                // The seamless request carries the rendered rate, which moves
                // with the playback speed.
                syncFrameRate()
            }
        }
        target.addListener(listener)
        onDispose { target.removeListener(listener) }
    }

    PlayerScreenEffects2(state)
}

@Composable
fun PlayerScreenEffects2(state: PlayerScreenState) {
    val item = state.item
    val season = state.season
    val episode = state.episode
    val episodeTitle = state.episodeTitle
    val directUrl = state.directUrl
    val directHeaders = state.directHeaders
    val directDrm = state.directDrm
    val directMeta = state.directMeta
    val startPositionOverrideMs = state.startPositionOverrideMs
    val fallbackTitle = state.fallbackTitle
    val channels = state.channels
    val channelIndex = state.channelIndex
    var activeEpisode by state.activeEpisode!!
    var activeEpisodeTitle by state.activeEpisodeTitle!!
    var activeSeason by state.activeSeason!!
    var addonOptions by state.addonOptions!!
    var addonSubtitles by state.addonSubtitles!!
    var aspectMode by state.aspectMode!!
    var audioAudit by state.audioAudit!!
    var audioPick by state.audioPick!!
    var autoCaptionsArmed by state.autoCaptionsArmed!!
    var autoHandoff by state.autoHandoff!!
    var awaitingPick by state.awaitingPick!!
    var backFocused by state.backFocused!!
    var bps by state.bps!!
    var brightness by state.brightness!!
    var buffering by state.buffering!!
    var cancelled by state.cancelled!!
    var carryOverPositionMs by state.carryOverPositionMs!!
    var channelOption by state.channelOption!!
    var channelResolving by state.channelResolving!!
    var contrast by state.contrast!!
    var decoderMode by state.decoderMode!!
    var directFailed by state.directFailed!!
    var directRoute by state.directRoute!!
    var discoveredSource by state.discoveredSource!!
    var dockFocused by state.dockFocused!!
    var dropSubtitles by state.dropSubtitles!!
    var droppedFrameCapHeight by state.droppedFrameCapHeight!!
    var durationMs by state.durationMs!!
    var eqCustom by state.eqCustom!!
    var eqLevels by state.eqLevels!!
    var eqPreset by state.eqPreset!!
    var externalMessage by state.externalMessage!!
    var externalSubtitleMime by state.externalSubtitleMime!!
    var externalSubtitleName by state.externalSubtitleName!!
    var externalSubtitleUri by state.externalSubtitleUri!!
    var failedIndices by state.failedIndices!!
    var failoverNote by state.failoverNote!!
    var focusSettled by state.focusSettled!!
    var focused by state.focused!!
    var gesturesEnabled by state.gesturesEnabled!!
    var handoffLabel by state.handoffLabel!!
    var handoffQueue by state.handoffQueue!!
    var handoffStep by state.handoffStep!!
    var handoffTarget by state.handoffTarget!!
    var healthIssue by state.healthIssue!!
    var holdProgress by state.holdProgress!!
    var holding by state.holding!!
    var infoRows by state.infoRows!!
    var interaction by state.interaction!!
    var isPlaying by state.isPlaying!!
    var isScrubbing by state.isScrubbing!!
    var lastRecoveryAt by state.lastRecoveryAt!!
    var lastScrubSeekAt by state.lastScrubSeekAt!!
    var lastUserSeekAt by state.lastUserSeekAt!!
    var liveEdgeRecoveries by state.liveEdgeRecoveries!!
    var liveGuide by state.liveGuide!!
    var liveIndex by state.liveIndex!!
    var liveStallRetryMs by state.liveStallRetryMs!!
    var locked by state.locked!!
    var nativeError by state.nativeError!!
    var nativeFallback by state.nativeFallback!!
    var nextUpCancelled by state.nextUpCancelled!!
    var nextUpOffer by state.nextUpOffer!!
    var nightMode by state.nightMode!!
    var onlineSubtitlesOn by state.onlineSubtitlesOn!!
    var openWithError by state.openWithError!!
    var openWithOpen by state.openWithOpen!!
    var openWithPlayers by state.openWithPlayers!!
    var openWithTarget by state.openWithTarget!!
    var optionIndex by state.optionIndex!!
    var osdFocusTarget by state.osdFocusTarget!!
    var osdVisible by state.osdVisible!!
    var panel by state.panel!!
    var pendingProxyVerdict by state.pendingProxyVerdict!!
    var pendingSeekMs by state.pendingSeekMs!!
    var preferredAddonSubtitle by state.preferredAddonSubtitle!!
    var proxyFallback by state.proxyFallback!!
    var proxyStreamId by state.proxyStreamId!!
    var qualityCap by state.qualityCap!!
    var reconnectAttempt by state.reconnectAttempt!!
    var reconnectNotice by state.reconnectNotice!!
    var reloadToken by state.reloadToken!!
    var resumeAfterOpenWith by state.resumeAfterOpenWith!!
    var resumeOfferAtMs by state.resumeOfferAtMs!!
    var resumeOnStart by state.resumeOnStart!!
    var retryPlanMs by state.retryPlanMs!!
    var saturation by state.saturation!!
    var scrubFraction by state.scrubFraction!!
    var searchCompleted by state.searchCompleted!!
    var searchInProgress by state.searchInProgress!!
    var searchSteps by state.searchSteps!!
    var segmentsResolved by state.segmentsResolved!!
    var settledBuffer by state.settledBuffer!!
    var showPicker by state.showPicker!!
    var skipFocused by state.skipFocused!!
    var skipNotice by state.skipNotice!!
    var skipNoticeTick by state.skipNoticeTick!!
    var skipSegments by state.skipSegments!!
    var stallWatchToken by state.stallWatchToken!!
    var startOverrideApplied by state.startOverrideApplied!!
    var startOverrideMs by state.startOverrideMs!!
    var subtitleBackground by state.subtitleBackground!!
    var subtitleScale by state.subtitleScale!!
    var textPick by state.textPick!!
    var timelineFocused by state.timelineFocused!!
    var tracks by state.tracks!!
    var transportMode by state.transportMode!!
    var trickplayText by state.trickplayText!!
    var trickplayTick by state.trickplayTick!!
    var tunedIndex by state.tunedIndex!!
    var value by state.value!!
    var videoPixelSize by state.videoPixelSize!!
    var vodHandoffDone by state.vodHandoffDone!!
    var volumePercent by state.volumePercent!!
    var wasPlayingBeforeScrub by state.wasPlayingBeforeScrub!!
    val context = state.context as Context
    val activity = state.activity as Activity?
    val app = state.app as StreamLineApp?
    val repository = state.repository as com.streamline.cinema.data.CinemaRepository?
    val settingsStore = state.settingsStore as com.streamline.cinema.data.SettingsStore?
    val activeProfile = state.activeProfile as com.streamline.cinema.data.CinemaProfile
    val firstEpisodeSlot = state.firstEpisodeSlot as EpisodeSlot?
    val firstSeasonNumber = state.firstSeasonNumber as Int?
    val plan = state.plan as PlaybackPlan?
    val progressPlan = state.progressPlan as androidx.compose.runtime.State<PlaybackPlan?>
    val progressEpisodeTitle = state.progressEpisodeTitle as androidx.compose.runtime.State<String?>
    val progressSaveThrottle = state.progressSaveThrottle as ProgressSaveThrottle
    val isLive = state.isLive as Boolean
    val manualSourcePick = state.manualSourcePick as Boolean
    val baseOptions = state.baseOptions
    val addonsEnabled = state.addonsEnabled as Boolean
    val preferredSourceLanguage = state.preferredSourceLanguage as String
    val offeredOptions = state.offeredOptions as List<PlaybackOption>
    val options = state.options as List<PlaybackOption>
    val sourcesHiddenByLimits = state.sourcesHiddenByLimits as Int
    val handoffProof = state.handoffProof as HandoffProof
    val eqState = state.eqState as EqState
    val gainState = state.gainState as GainState
    val current = state.current as PlaybackOption?
    val currentQuality = state.currentQuality as String?
    val qualityChoices = state.qualityChoices as List<Pair<String, Int>>
    val liveQualityChoices = state.liveQualityChoices as List<Pair<String, Int>>
    val qualityCapLabel = state.qualityCapLabel as String?
    val qualityLabel = state.qualityLabel as String
    val qualityVisible = state.qualityVisible as Boolean
    val title = state.title as String?
    val playbackUrl = state.playbackUrl as String?
    val fileName = state.fileName as String
    val episodeSlots = state.episodeSlots as List<EpisodeSlot>
    val slotIndex = state.slotIndex as Int
    val previousSlot = state.previousSlot as EpisodeSlot?
    val nextSlot = state.nextSlot as EpisodeSlot?
    val nextSlotLatest = state.nextSlotLatest as androidx.compose.runtime.State<EpisodeSlot?>
    val nextUpSlot = state.nextUpSlot as EpisodeSlot?
    val introDb = state.introDb as com.streamline.cinema.data.IntroDbClient?
    val nativeRequired = state.nativeRequired as Boolean
    val playbackHeaders = state.playbackHeaders as Map<String, String>
    val playbackDrm = state.playbackDrm as com.streamline.cinema.data.DrmConfig?
    val playbackKind = state.playbackKind as StreamKind?
    val proxyCapable = state.proxyCapable as Boolean
    val forcedEngine = state.forcedEngine as PlaybackEngine?
    val multicastGroup = state.multicastGroup as Boolean
    val transportOrigin = state.transportOrigin as String?
    val originVerdict = state.originVerdict as TransportVerdict?
    val lowRamDevice = state.lowRamDevice as Boolean
    val bufferSelection = state.bufferSelection as BufferSelection
    val profileAdaptive = state.profileAdaptive as PlaybackProfile?
    val profile = state.profile as PlaybackProfile
    val playerInstanceKey = state.playerInstanceKey as String?
    val builtPlayer = state.builtPlayer
    val playerOrNull = state.playerOrNull as androidx.media3.common.Player?
    val engineCanDirect = state.engineCanDirect as Boolean
    val seamlessRate = state.seamlessRate as SeamlessFrameRateController
    val playbackStatsListener = state.playbackStatsListener as androidx.media3.exoplayer.analytics.PlaybackStatsListener
    val decoderProbe = state.decoderProbe as DecoderProbe
    val osdStats = state.osdStats as OsdStats
    val proxyTrips = state.proxyTrips as kotlinx.coroutines.flow.MutableSharedFlow<String>
    val creditsStartMs = state.creditsStartMs as Long?
    val upNextState = state.upNextState as UpNextState?
    val holdPlaybackLocks = state.holdPlaybackLocks as Boolean
    val lifecycleOwner = state.lifecycleOwner as androidx.lifecycle.LifecycleOwner
    val liveChannel = state.liveChannel as LiveChannel?
    val liveProgram = state.liveProgram
    val playFocus = state.playFocus as androidx.compose.ui.focus.FocusRequester
    val seekFocus = state.seekFocus as androidx.compose.ui.focus.FocusRequester
    val skipFocus = state.skipFocus as androidx.compose.ui.focus.FocusRequester
    val backFocus = state.backFocus as androidx.compose.ui.focus.FocusRequester
    val rootFocus = state.rootFocus as androidx.compose.ui.focus.FocusRequester
    val unlockFocus = state.unlockFocus as androidx.compose.ui.focus.FocusRequester
    val seekEnabled = state.seekEnabled as Boolean
    val skipOffer = state.skipOffer as SkipOffer?
    val fallbackIntroEndMs = state.fallbackIntroEndMs as Long
    val fallbackIntroActive = state.fallbackIntroActive as Boolean
    val skipLabel = state.skipLabel as String?
    val skipHint = state.skipHint as String
    val skipTargetMs = state.skipTargetMs as Long
    val nextHighlight = state.nextHighlight as Boolean
    val displayPosition = state.displayPosition as Long
    val anyDialog = state.anyDialog as Boolean
    val clockFormatter = state.clockFormatter as java.text.SimpleDateFormat
    var bufferedMs by state.bufferedMs!!
    var clockText by state.clockText!!
    var lastKnownPositionMs by state.lastKnownPositionMs!!
    var liveNowMs by state.liveNowMs!!
    var networkBps by state.networkBps!!
    var positionMs by state.positionMs!!
    val headerTitleText = state.headerTitleText as String
    val episodeRuntimeMinutes = state.episodeRuntimeMinutes as Int?
    val lengthLabel = state.lengthLabel as String
    val headerMeta = state.headerMeta as List<String>
    val searchedCount = state.searchedCount as Int
    val searchStatus = state.searchStatus as String
    val audioChoices = state.audioChoices as List<TrackChoice>
    val textChoices = state.textChoices as List<TrackChoice>
    val subtitlePicker = state.subtitlePicker as androidx.activity.result.ActivityResultLauncher<android.content.Intent>?
    val tintAlpha = state.tintAlpha as Float
    val captionStyle = state.captionStyle as androidx.media3.ui.CaptionStyleCompat
    val activePanel = state.activePanel as OsdPanel?
    val overflowFirstFocus = state.overflowFirstFocus as androidx.compose.ui.focus.FocusRequester
    val infoFirstFocus = state.infoFirstFocus as androidx.compose.ui.focus.FocusRequester

    LiveDriftWatcher(playerOrNull, isLive, isPlaying, lastUserSeekAt) {
        externalMessage = "Jumped to live"
    }

    // A dead mark belongs to a channel that could not play; once a stream has
    // actually been running for a while, forget the mark so a provider that
    // fixed its entry is picked up without waiting for the weekly decay.
    LaunchedEffect(playerOrNull, isLive, tunedIndex, liveIndex, isPlaying) {
        if (!isLive || !isPlaying || tunedIndex != liveIndex) return@LaunchedEffect
        delay(CHANNEL_HEALTH_SUCCESS_MS)
        val target = playerOrNull ?: return@LaunchedEffect
        if (!target.isPlaying || target.playbackState != Player.STATE_READY) return@LaunchedEffect
        channels.getOrNull(liveIndex)?.let { app?.container?.channelHealth?.recordSuccess(it.key) }
    }

    // Lifecycle guard: stop releasing playback when the activity leaves the screen
    // (PiP keeps ON_PAUSE only, so playback survives picture-in-picture). Live
    // streams get stop() instead of pause() — that drops the entire buffered
    // back-buffer, and the next prepare starts from the live edge again. A
    // hand-off pauses the same instance and never closes it: the external player
    // owns the foreground, and BACK from it lands on the paused frame instead of
    // a destroyed activity.
    val handoffInFlight by rememberUpdatedState(handoffLabel)
    val handoffResume by rememberUpdatedState(resumeAfterOpenWith)
    val positionForResume by rememberUpdatedState(lastKnownPositionMs)
    val durationForResume by rememberUpdatedState(durationMs)
    val liveForResume by rememberUpdatedState(isLive)
    DisposableEffect(lifecycleOwner, playerOrNull) {
        val observer = LifecycleEventObserver { _, event ->
            val target = playerOrNull ?: return@LifecycleEventObserver
            when (event) {
                // A player in a floating window, a split screen or a translucent
                // activity only pauses this screen. Losing the foreground is the
                // proof that the hand-off landed, so a pause counts as well.
                Lifecycle.Event.ON_PAUSE -> {
                    handoffProof.leaveForeground(SystemClock.elapsedRealtime())
                    saveProgressThrottled(force = false)
                }
                Lifecycle.Event.ON_STOP -> {
                    handoffProof.leaveForeground(SystemClock.elapsedRealtime())
                    resumeOnStart = target.playWhenReady
                    if (isLive || target.isCurrentMediaItemLive) {
                        runCatching { target.stop() }
                    } else {
                        saveProgressThrottled(force = true)
                        target.pause()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    // The external player is gone (or never arrived): the relay
                    // that kept this process alive for it has done its job.
                    RelayService.stop(context)
                    // Back in the app with the hand-off still in flight: the
                    // external player is gone, so this is the switch-back. The
                    // local player paused on the saved frame and never learned
                    // how far the other player got, so offer that spot instead
                    // of guessing. Without a useful spot, resume as before.
                    val label = handoffInFlight
                    val returning = label != null && handoffProof.leftForeground &&
                        SystemClock.elapsedRealtime() - handoffProof.armedAtMs > HANDOFF_SETTLE_MS
                    val spot = if (returning) {
                        resumeOfferPositionMs(
                            positionMs = maxOf(
                                positionForResume,
                                runCatching { target.currentPosition }.getOrDefault(0L)
                            ),
                            durationMs = durationForResume,
                            isLive = liveForResume || target.isCurrentMediaItemLive
                        )
                    } else {
                        null
                    }
                    if (returning && spot != null) {
                        handoffProof.settle()
                        handoffLabel = null
                        // Never auto-play underneath the card: the viewer picks
                        // continue or start over.
                        resumeOfferAtMs = spot
                        externalMessage = "Back from $label · paused at ${formatTime(spot)}"
                        // A rebuilt or stopped player needs a fresh prepare
                        // before it can seek and play.
                        if (target.playbackState == Player.STATE_IDLE) {
                            runCatching { target.prepare() }
                        }
                        return@LifecycleEventObserver
                    }
                    if (resumeOnStart) {
                        if (target.playbackState == Player.STATE_IDLE) {
                            runCatching { target.prepare() }
                        }
                        target.playWhenReady = true
                    }
                    if (returning) {
                        handoffProof.settle()
                        handoffLabel = null
                        externalMessage = "Back in the app player"
                        if (handoffResume) {
                            // Live streams were stopped on the way out, and a
                            // stopped player needs a fresh prepare before play.
                            if (target.playbackState == Player.STATE_IDLE) {
                                runCatching { target.prepare() }
                            }
                            target.play()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // A manual play (OSD, remote) retires the resume card: the viewer already
    // chose where to watch from.
    LaunchedEffect(isPlaying, resumeOfferAtMs) {
        if (isPlaying && resumeOfferAtMs != null) resumeOfferAtMs = null
    }

    // Live back-buffer flush: a live stream left paused keeps growing its buffer.
    // After a minute of pause the buffer is dropped and the player holds at the
    // live edge instead of accumulating media in memory.
    LaunchedEffect(playerOrNull, isPlaying) {
        val target = playerOrNull ?: return@LaunchedEffect
        val liveChannelStream = isLive || target.isCurrentMediaItemLive
        if (isPlaying || !liveChannelStream) return@LaunchedEffect
        delay(60_000)
        if (!target.isPlaying && liveChannelStream) {
            runCatching {
                target.stop()
                target.prepare()
                target.playWhenReady = false
                target.seekToDefaultPosition()
            }
        }
    }

    LaunchedEffect(playerOrNull, playbackUrl, reloadToken) {
        // Any fresh prepare supersedes a pending live stall retry.
        liveStallRetryMs = null
        val target = playerOrNull ?: return@LaunchedEffect
        val media = current ?: return@LaunchedEffect
        val directUrl = playbackUrl ?: media.url
        // A short link or token endpoint has no extension and the addon reply
        // reported no type. Walk it once: Media3 resolves HLS/DASH relative
        // URIs against the URL it is handed, and the final response names the
        // extractor, which otherwise defaults to progressive and throws
        // UnrecognizedInputFormatException on a playlist.
        val cached = discoveredSource
        val discovered = cached ?: if (
            playbackKind == null && StreamUrls.needsKindDiscovery(directUrl)
        ) {
            StremioAddons.resolveSource(directUrl, playbackHeaders, settings.userAgentString)
        } else {
            null
        }
        if (cached == null && discovered != null) {
            discoveredSource = discovered
            // An adaptive kind moves the window, the byte budget and the native
            // caches, all fixed at construction. Let the rebuild this state
            // change triggers own the tune instead of preparing a progressive
            // profile that is about to be discarded.
            if (discovered.kind != null) return@LaunchedEffect
        }
        val resolvedUrl = discovered?.url ?: directUrl
        val resolvedKind = discovered?.kind ?: playbackKind
        // The route is a per-attempt decision: it must not restart this effect
        // on its own (it is always paired with a reload token bump), otherwise
        // a fallback would interrupt healthy playback. AUTO opens direct,
        // skips a route the origin already refused (learned verdict), and stays
        // on the proxy once this tune's direct attempt failed. DIRECT and PROXY
        // are pins: they ignore both the verdict and the fallbacks.
        val canDirect = target.canBypassProxy()
        val direct = proxyFallback || transportUsesDirect(
            mode = transportMode,
            verdict = if (transportMode == TransportMode.AUTO) {
                app?.container?.transportMemory?.verdict(transportOrigin)
            } else {
                null
            },
            canDirect = canDirect,
            autoDirectFailed = directFailed
        )
        val proxyRoute = proxyRouteFor(
            direct = direct,
            canBypassProxy = canDirect,
            url = resolvedUrl,
            kind = resolvedKind
        )
        if (proxyRoute == ProxyRoute.UNSUPPORTED_MANIFEST) {
            // MPV cannot open HTTPS itself and the relay cannot rewrite DASH
            // or SmoothStreaming child URLs. Surface that before the engine
            // receives a URL it can never play.
            runCatching { target.stop() }
            directRoute = false
            proxyFallback = false
            proxyStreamId = null
            liveStallRetryMs = null
            retryPlanMs = null
            reconnectNotice = null
            failoverNote = null
            nativeError = PlaybackFailure(
                kind = FailureKind.SOURCE,
                title = "Not supported on MPV",
                detail = "MPV needs the local relay for HTTPS streams, but the " +
                    "relay cannot follow DASH or SmoothStreaming URLs.",
                action = "Switch to VLC or the built-in player, or choose another source."
            )
            return@LaunchedEffect
        }
        val proxied = when (proxyRoute) {
            ProxyRoute.HLS -> NativeStreamProxy.proxyHls(
                url = resolvedUrl,
                userAgent = settings.userAgentString,
                headers = playbackHeaders
            )
            ProxyRoute.STREAM -> NativeStreamProxy.proxyStream(
                url = resolvedUrl,
                userAgent = settings.userAgentString,
                headers = playbackHeaders
            )
            ProxyRoute.NONE, ProxyRoute.UNSUPPORTED_MANIFEST -> null
        }
        if (!canDirect && proxyRoute != ProxyRoute.NONE && proxied == null) {
            // MPV must never fall back to a direct HTTPS URL when the relay
            // failed to start; that only produces an opaque TLS failure.
            runCatching { target.stop() }
            directRoute = false
            proxyFallback = false
            proxyStreamId = null
            liveStallRetryMs = null
            retryPlanMs = null
            reconnectNotice = null
            failoverNote = null
            nativeError = PlaybackFailure(
                kind = FailureKind.NETWORK,
                title = "Local relay unavailable",
                detail = "MPV needs the local relay for HTTPS streams, but it could not start.",
                action = "Reload, or choose another source."
            )
            return@LaunchedEffect
        }
        directRoute = proxied == null
        // The forced direct attempt is spent; a later reload follows the
        // normal mode/verdict/directFailed policy again.
        proxyFallback = false
        proxyStreamId = proxied?.streamId
        val sourceUrl = proxied?.url ?: resolvedUrl
        // A slow kind discovery or proxy rewrite must not overtake a newer zap.
        if (!isActive) return@LaunchedEffect
        // The live engine is retained across zaps: release the previous
        // channel's loader and buffered segments before preparing the new one,
        // so two sources never load side by side.
        if (isLive) {
            val previousUri = target.currentMediaItem
                ?.localConfiguration?.uri?.toString()
            if (previousUri != null && previousUri != sourceUrl) {
                Log.i(
                    "StreamLine:player",
                    "Live zap · same ${target.javaClass.simpleName}, new item"
                )
                runCatching { target.stop() }
            }
        }
        // A zap may carry another addon's headers, and the retained instance
        // keeps its data source factories: refresh them before the first
        // playlist read instead of waiting for the live-header effect.
        builtPlayer?.liveHeaders?.update(profile.userAgent, profile.headers)
        runCatching {
            val builder = MediaItem.Builder().setUri(sourceUrl)
            val mime = resolvedKind?.media3Mime() ?: adaptiveMimeType(sourceUrl)
            mime?.let { builder.setMimeType(it) }
            // Live HLS and DASH keep an explicit target offset: Media3's default
            // of three target durations lands on the oldest edge of a
            // short-window channel, where the first hitch drops the playhead out
            // of it.
            val liveAdaptive = mime == MimeTypes.APPLICATION_M3U8 ||
                mime == MimeTypes.APPLICATION_MPD
            if (isLive && liveAdaptive) {
                builder.setLiveConfiguration(LIVE_ITEM_CONFIGURATION)
            }
            val subtitleConfigs = buildList {
                val seen = mutableSetOf<String>()
                media.subtitles.forEach { subtitle ->
                    if (seen.add(subtitle.url)) add(subtitleConfiguration(subtitle))
                }
                if (onlineSubtitlesOn) {
                    val english = addonSubtitles
                        .filter { it.lang.startsWith("en", ignoreCase = true) }
                        .ifEmpty { addonSubtitles }
                    val chosen = english.firstOrNull { it.url == preferredAddonSubtitle }
                        ?: english.firstOrNull()
                    addonSubtitles.forEach { subtitle ->
                        if (seen.add(subtitle.url)) {
                            add(subtitleConfiguration(subtitle, default = subtitle.url == chosen?.url))
                        }
                    }
                }
                externalSubtitleUri?.let { uri ->
                    add(
                        MediaItem.SubtitleConfiguration.Builder(uri)
                            .setMimeType(externalSubtitleMime)
                            .setLanguage("und")
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                }
            }
            if (subtitleConfigs.isNotEmpty()) {
                builder.setSubtitleConfigurations(subtitleConfigs)
            }
            target.setMediaItem(builder.build())
            target.prepare()
            val override = startOverrideMs
            if (override != null) startOverrideApplied = true
            startOverrideMs = null
            // A rebuild-class setting replaced the player; resume VOD where the
            // old instance stopped instead of restarting the film at zero.
            val carried = if (!isLive) carryOverPositionMs else 0L
            carryOverPositionMs = 0L
            val planSeek =
                if (!startOverrideApplied && optionIndex == 0) plan?.startPositionMs ?: 0L else 0L
            val pending = pendingSeekMs
            val seek = pending ?: override ?: carried.takeIf { it > 0 } ?: planSeek
            pendingSeekMs = null
            // An explicit resume point (retry, failover, native fallback,
            // manual reload) is honoured even a few seconds in; only a plan
            // start or a carried playhead skips the sub-5 s floor.
            if (pending != null || override != null || seek > 5_000) target.seekTo(seek)
            target.playWhenReady = true
            // The player is built with text tracks disabled. Every reload has to
            // re-assert the current choice, otherwise a side-loaded subtitle is
            // attached to the media item but the text renderer never starts, so
            // the cue file is never fetched.
            val textParams = target.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, dropSubtitles)
            if (!dropSubtitles) {
                textPick?.let { pick ->
                    tracks?.let { savedTrackOverride(it, C.TRACK_TYPE_TEXT, pick) }
                        ?.let { textParams.setOverrideForType(it) }
                }
            }
            target.trackSelectionParameters = textParams.build()
        }.onFailure {
            nativeError = PlaybackFailure(
                kind = FailureKind.UNKNOWN,
                title = "Player error",
                detail = it.message ?: "The stream could not be opened.",
                action = "Reload, or choose another source."
            )
        }
    }

    // A native engine can decode audio while never creating a video output,
    // which leaves sound over a black screen. Rebuild the same source on the
    // built-in player, which owns its decoder surface, and keep the playhead.
    // Raw udp/rtp has no Media3 data source, so that fallback would only trade
    // a silent video for a guaranteed open failure; leave it on the engine.
    LaunchedEffect(playerOrNull, playbackUrl) {
        if (Multicast.isTransport(playbackUrl)) return@LaunchedEffect
        val target = playerOrNull as? NativeEnginePlayer ?: return@LaunchedEffect
        while (isActive) {
            delay(1_000)
            if (!target.audioOnlyStalled()) continue
            Log.w(
                "StreamLine:player",
                "${target.javaClass.simpleName} played audio without video · " +
                    "switching to the built-in player"
            )
            pendingSeekMs = target.currentPosition.takeIf { it > 2_000 }
            nativeFallback = true
            return@LaunchedEffect
        }
    }

    // The retry policy can keep a tune buffering for minutes when the
    // provider accepts the request and then sends nothing. Give every tune a
    // hard deadline: on the AUTO direct route, try the proxy once, then surface
    // the usual "Stream interrupted" panel instead of an endless spinner. Live
    // gets the tighter window; a film may legitimately wait on a long manifest
    // chain, so it gets a few more seconds.
    LaunchedEffect(isLive, playerOrNull, playbackUrl, reloadToken) {
        val target = playerOrNull ?: return@LaunchedEffect
        // Native engines probe every rendition through the loopback proxy
        // before the first frame, so they get a wider tune window than Media3.
        // Live native tunes keep the 30 s live budget so they retry on time.
        val tuneDeadlineMs = tuneWatchdogMs(isLive, target is NativeEnginePlayer)
        val watchdog = TuneWatchdog(SystemClock.elapsedRealtime(), tuneDeadlineMs)
        val watched = target.asWatchdogPlayer()
        while (isActive) {
            val decision = watchdog.tick(
                watched,
                SystemClock.elapsedRealtime(),
                nativeError != null,
                canTryProxy = proxyCapable && directRoute && !directFailed &&
                    transportMode == TransportMode.AUTO,
                isHls = proxyCapable
            )
            when (decision) {
                TuneDecision.Ready -> {
                    // The proxy route reached READY after a direct denial: that
                    // is the evidence the proxy actually rescues this origin.
                    if (!directRoute && pendingProxyVerdict) {
                        app?.container?.transportMemory?.record(
                            transportOrigin, TransportVerdict.PROXY
                        )
                        pendingProxyVerdict = false
                    }
                    return@LaunchedEffect
                }
                TuneDecision.Aborted -> return@LaunchedEffect
                TuneDecision.Continue -> delay(500)
                TuneDecision.TryProxy, TuneDecision.Failed -> {
                    runCatching { target.stop() }
                    if (decision == TuneDecision.TryProxy) {
                        directFailed = true
                        reconnectNotice = "Direct tune timed out · retrying through the proxy"
                        reloadToken++
                    } else {
                        nativeError = PlaybackFailure(
                            kind = FailureKind.NETWORK,
                            title = if (isLive) "Channel stalled" else "Stream stalled",
                            detail = "No video arrived from the provider within " +
                                "${tuneDeadlineMs / 1000} seconds.",
                            action = "Reload, or choose another source."
                        )
                        failoverNote = null
                        reconnectNotice = null
                        retryPlanMs = null
                    }
                    return@LaunchedEffect
                }
            }
        }
    }

    // Mid-stream watchdog: once the stream has actually played, watch the
    // playhead instead of the buffering state. A dead connection or frozen
    // loader keeps Media3 retrying for over a minute; this catches it in 15 s
    // while still ignoring user pauses, scrubs and audio-focus suppression.
    // Reloads re-key the effect so a fresh prepare gets its own window.
    LaunchedEffect(playerOrNull, playbackUrl, reloadToken, isLive, stallWatchToken) {
        val target = playerOrNull ?: return@LaunchedEffect
        // A live refill gets a shorter grace than a film: a stuck channel
        // retries in about 30 s instead of waiting a full minute.
        val watchdog = StallWatchdog(bufferingGraceMs = bufferingProgressGraceMs(isLive))
        val watched = target.asWatchdogPlayer()
        while (isActive) {
            if (target.playerError != null || nativeError != null) return@LaunchedEffect
            // A proxied stream that needed the browser-mask retry proves the
            // origin is UA-gated, even though direct playback never failed here
            // (the verdict was learned earlier, or the mask only fired on a
            // later segment). Teaching it keeps the next tune off the direct
            // route. The store dedupes, so this is a no-op after the first hit.
            val activeProxy = proxyStreamId
            if (activeProxy != null && transportMode == TransportMode.AUTO &&
                NativeStreamProxy.requiresBrowserMask(activeProxy)
            ) {
                app?.container?.transportMemory?.record(transportOrigin, TransportVerdict.PROXY)
            }
            when (watchdog.tick(watched, SystemClock.elapsedRealtime(), isScrubbing)) {
                StallDecision.Ended -> return@LaunchedEffect
                StallDecision.Stalled -> {
                    recoverStalledPlayback(
                        title = if (isLive) "Channel stalled" else "Playback stalled",
                        detail = "Nothing played for " +
                            "${PLAYBACK_STALL_WATCHDOG_MS / 1000} seconds."
                    )
                    return@LaunchedEffect
                }
                StallDecision.Idle, StallDecision.Progress -> delay(PLAYBACK_STALL_POLL_MS)
            }
        }
    }

    // A direct route that plays cleanly for a sustained stretch is evidence the
    // origin serves this player as-is, so AUTO remembers it and stops paying
    // for the proxy path's extra hop. Pinned modes teach nothing: a forced
    // DIRECT run says the viewer chose it, not that AUTO should keep doing it.
    // The running stream is never interrupted.
    LaunchedEffect(directRoute, isPlaying, playbackUrl, transportMode, transportOrigin) {
        if (!directRoute || !isPlaying) return@LaunchedEffect
        if (transportMode != TransportMode.AUTO || transportOrigin == null) return@LaunchedEffect
        if (originVerdict == TransportVerdict.DIRECT) return@LaunchedEffect
        delay(TRANSPORT_LEARN_MS)
        if (directRoute && isPlaying) {
            app?.container?.transportMemory?.record(transportOrigin, TransportVerdict.DIRECT)
        }
    }

    DisposableEffect(playerOrNull, playbackUrl) {
        val listener = NativeStreamProxy.UpstreamFailureListener { id -> proxyTrips.tryEmit(id) }
        NativeStreamProxy.addUpstreamFailureListener(listener)
        onDispose { NativeStreamProxy.removeUpstreamFailureListener(listener) }
    }

    LaunchedEffect(playerOrNull, playbackUrl) {
        proxyTrips.collect { id ->
            if (id == proxyStreamId) recoverFromProxyFailure()
        }
    }

    LaunchedEffect(playerOrNull, profile.abr) {
        val target = playerOrNull ?: return@LaunchedEffect
        target.trackSelectionParameters = target.trackSelectionParameters.buildUpon()
            .setForceHighestSupportedBitrate(!profile.abr)
            .build()
    }

    // Video ceiling for every source, live and VOD alike: the quality setting's
    // tier and everything below it, with ABR free to step further down. The
    // exclusion setting is a hard ceiling: it hides everything above its tier.
    // A decoder that drops frames pulls this source down to 720p for the rest
    // of playback. Rebuilt on the running player, never by a teardown.
    LaunchedEffect(
        playerOrNull,
        qualityCap,
        profile.maxResolution,
        profile.bandwidthCap,
        droppedFrameCapHeight
    ) {
        val target = playerOrNull ?: return@LaunchedEffect
        val cap = profile.maxResolution
        val maxHeight = listOfNotNull(
            cap.maxHeight.takeIf { it > 0 },
            qualityCap.takeIf { it > 0 },
            droppedFrameCapHeight.takeIf { it > 0 }
        ).minOrNull() ?: Int.MAX_VALUE
        val builder = target.trackSelectionParameters.buildUpon()
            .applyBandwidthCap(profile.bandwidthCap)
        builder.setMaxVideoSize(cap.maxWidth, maxHeight)
        target.trackSelectionParameters = builder.build()
    }

    LaunchedEffect(playerOrNull, current?.url) {
        while (isActive) {
            val target = playerOrNull ?: break
            if (!isScrubbing) {
                val live = target.currentPosition.coerceAtLeast(0)
                positionMs = live
                if (live > 0) lastKnownPositionMs = live
                bufferedMs = target.bufferedPosition.coerceAtLeast(0)
            }
            val duration = target.duration
            if (duration > 0) durationMs = duration
            if (isLive) liveNowMs = System.currentTimeMillis()
            delay(1_000)
        }
    }

    // The Live tab resolves the same guides in this process, so the client
    // cache makes this a no-op fetch when the user tunes in from there.
    LaunchedEffect(repository, isLive) {
        val repo = repository ?: return@LaunchedEffect
        if (!isLive) return@LaunchedEffect
        liveGuide = runCatching { repo.iptvEpg(force = false).guide }.getOrDefault(EpgGuide.EMPTY)
    }

    val liveProgram: LiveProgramInfo? = if (isLive && liveChannel != null) {
        liveGuide.nowNext(liveChannel.epgId, liveChannel.name, liveNowMs)?.let { nowNext ->
            val now = nowNext.now
            LiveProgramInfo(
                title = now?.title.orEmpty(),
                startMs = now?.startMs ?: 0L,
                stopMs = now?.stopMs ?: 0L,
                nextTitle = nowNext.next?.title,
                nextStartMs = nowNext.next?.startMs
            )
        }
    } else {
        null
    }

    // Keep the saved playhead close to the running position so Continue
    // Watching is current without waiting for a pause or an app restart. The
    // store writes to disk on the IO dispatcher, so this cadence does not block
    // playback or the UI.
    LaunchedEffect(playerOrNull, plan?.progressKey) {
        val target = playerOrNull ?: return@LaunchedEffect
        val activePlan = plan ?: return@LaunchedEffect
        try {
            while (true) {
                delay(PROGRESS_SAVE_INTERVAL_MS)
                saveProgressThrottled(force = true)
            }
        } finally {
            runCatching { saveProgressThrottled(force = true) }
        }
    }

    fun nativeMediaKey(keyCode: Int): Boolean {
        val active = playerOrNull ?: return false
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (active.isPlaying) active.pause() else active.play()
                interaction++
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                active.play()
                interaction++
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                active.pause()
                interaction++
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                val limit = if (active.duration > 0) active.duration else Long.MAX_VALUE
                active.seekTo((active.currentPosition + 10_000).coerceAtMost(limit))
                lastUserSeekAt = SystemClock.elapsedRealtime()
                interaction++
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                active.seekTo((active.currentPosition - 10_000).coerceAtLeast(0))
                lastUserSeekAt = SystemClock.elapsedRealtime()
                interaction++
                true
            }
            else -> false
        }
    }

    LaunchedEffect(optionIndex, reloadToken) {
        nativeError = null
    }

    // Keyed on the backoff value, not on reloadToken: an unrelated reload
    // (proxy bypass, an OSD action) must not restart the wait, and the plan is
    // scoped to the source so a tuned channel never fires a stale retry.
    LaunchedEffect(retryPlanMs, playbackUrl) {
        val waitMs = retryPlanMs ?: return@LaunchedEffect
        delay(waitMs)
        retryPlanMs = null
        reconnectNotice = null
        nativeError = null
        reloadToken++
    }

    // Live stall retry: wait out the backoff, then re-prepare in place at the
    // live edge. No stop() and no setMediaItem, so the player instance, its
    // decoder and the buffered media stay. The seek is what moves the playhead
    // to the live target offset and starts a fresh load.
    LaunchedEffect(liveStallRetryMs, playbackUrl, playerOrNull) {
        val waitMs = liveStallRetryMs ?: return@LaunchedEffect
        delay(waitMs)
        liveStallRetryMs = null
        reconnectNotice = null
        nativeError = null
        val target = playerOrNull ?: return@LaunchedEffect
        runCatching {
            target.prepare()
            target.seekToDefaultPosition()
            target.playWhenReady = true
        }.onFailure {
            nativeError = PlaybackFailure(
                kind = FailureKind.UNKNOWN,
                title = "Player error",
                detail = it.message ?: "The stream could not be reopened.",
                action = "Reload, or choose another source."
            )
        }
        // Give the stall watchdog a fresh window on the recovered player.
        stallWatchToken++
    }

    // Only a sustained session clears the backoff; a stream that plays for a
    // few seconds and drops again must keep escalating instead of resetting.
    // Keyed on the stream and the playing state, not on reloadToken: a reload
    // that keeps playing is not a new session, and re-keying it there would
    // restart this clock on every rebuffer.
    // The live-edge budget is reset on the same clock: a channel that holds
    // the edge for 90 s has proven it can stay there.
    LaunchedEffect(isPlaying, optionIndex, playbackUrl) {
        if (!isPlaying || (reconnectAttempt == 0 && liveEdgeRecoveries == 0)) {
            return@LaunchedEffect
        }
        delay(90_000L)
        reconnectAttempt = 0
        liveEdgeRecoveries = 0
    }

    LaunchedEffect(nativeError, options.size, searchInProgress) {
        if (nativeError == null) return@LaunchedEffect
        if (searchInProgress) {
            // Still probing sources: do not declare every source dead yet.
            failoverNote = "Searching more sources…"
            return@LaunchedEffect
        }
        val failedAt = optionIndex
        delay(400)
        if (optionIndex != failedAt) return@LaunchedEffect
        if (options.size <= 1) {
            failoverNote = null
            return@LaunchedEffect
        }
        if (attemptFailover()) {
            nativeError = null
        } else {
            failoverNote = "All ${options.size} sources failed"
        }
    }


    // Live has no seek bar, so nothing is composed for seekFocus there; without
    // the isLive gate UP from the dock asked a requester that never exists.

    LaunchedEffect(osdVisible, osdFocusTarget, locked, current != null) {
        // Locked is checked before OSD visibility: the unlock pill is composed even
        // when the OSD is hidden, so the root must never take focus while locked or
        // the remote dead-ends. The pill is composed on demand, so retry a few times
        // before giving up on slow boxes.
        if (locked) {
            repeat(FOCUS_ATTEMPTS) {
                delay(FOCUS_RETRY_MS)
                runCatching { unlockFocus.requestFocus() }
            }
            return@LaunchedEffect
        }
        if (!osdVisible) {
            runCatching { rootFocus.requestFocus() }
            return@LaunchedEffect
        }
        // Nothing is playing: the search overlay owns the remote, and a dock
        // button behind it must not take focus back from its CANCEL.
        if (current == null) return@LaunchedEffect
        val requester = when {
            osdFocusTarget == OsdFocus.TIMELINE && seekEnabled -> seekFocus
            osdFocusTarget == OsdFocus.SKIP -> skipFocus
            osdFocusTarget == OsdFocus.BACK -> backFocus
            else -> playFocus
        }
        // The OSD is composed on demand and animated in; on a slow TV box the
        // first requests can land before the button is focusable, so keep asking
        // until an OSD control reports focus (or the user moves focus elsewhere).
        repeat(FOCUS_ATTEMPTS) {
            runCatching { requester.requestFocus() }
            delay(FOCUS_RETRY_MS)
            if (dockFocused || timelineFocused || skipFocused || backFocused) return@LaunchedEffect
        }
    }

    fun seekBy(deltaMs: Long) {
        val active = playerOrNull ?: return
        val limit = active.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (active.currentPosition + deltaMs).coerceIn(0L, limit)
        // Seeking never pauses or rebuilds the player: the picture keeps
        // rendering from the new position so the jump can be judged live.
        active.seekTo(target)
        positionMs = target
        notePlayhead(target)
        lastUserSeekAt = SystemClock.elapsedRealtime()
        saveProgressThrottled()
        interaction++
    }

    LaunchedEffect(trickplayTick) {
        if (trickplayText == null) return@LaunchedEffect
        delay(900)
        trickplayText = null
    }
    LaunchedEffect(skipNoticeTick) {
        if (skipNotice == null) return@LaunchedEffect
        delay(3_500)
        skipNotice = null
    }
    fun showTrickplay(deltaMs: Long) {
        val active = playerOrNull ?: return
        val prefix = if (deltaMs >= 0) "+" else "−"
        trickplayText = "$prefix${kotlin.math.abs(deltaMs) / 1000} s  ·  ${formatTime(active.currentPosition)}"
        trickplayTick++
    }

    fun tuneChannel(delta: Int) {
        if (!isLive || delta == 0) return
        val target = liveIndexAfter(liveIndex, delta)
        if (target == liveIndex) {
            skipNotice = "Dead channels skipped · no live channel " +
                if (delta > 0) "after this one" else "before this one"
            skipNoticeTick++
            interaction++
            return
        }
        skipNotice = null
        liveIndex = target
        optionIndex = 0
        failedIndices = emptySet()
        failoverNote = null
        nativeError = null
        pendingSeekMs = null
        lastKnownPositionMs = 0L
        interaction++
        channels.getOrNull(target)?.let { channel ->
            trickplayText = "CH ${target + 1}/${channels.size}  ·  ${channel.name}"
            trickplayTick++
        }
    }

    // Precise boundaries come from TheIntroDB. The duration heuristic is only
    // a stand-in for episodes the database has nothing on (offline, unknown
    // title); a titled episode with no intro segment is a cold open, so the
    // fallback stays off once an answer arrives.
    val skipOffer = remember(skipSegments, positionMs, durationMs, isLive) {
        if (isLive) null else skipSegments?.offerAt(positionMs, durationMs)
    }
    val fallbackIntroEndMs = remember(item?.key, segmentsResolved, durationMs, isLive) {
        when {
            isLive || item == null || !segmentsResolved || durationMs <= 0 -> 0L
            durationMs >= 12 * 60_000L -> 90_000L
            durationMs >= 6 * 60_000L -> 75_000L
            else -> 0L
        }
    }
    val fallbackIntroActive = skipSegments == null && fallbackIntroEndMs > 0 &&
        positionMs >= 12_000L && positionMs < fallbackIntroEndMs
    // While the next-up card is on screen the credits are already accounted for.
    val skipLabel = when {
        nextUpSlot != null -> null
        skipOffer != null -> skipOffer.kind.short
        fallbackIntroActive -> SkipKind.INTRO.short
        else -> null
    }
    val skipHint = when {
        nextUpSlot != null -> ""
        skipOffer != null -> skipOffer.kind.label
        fallbackIntroActive -> SkipKind.INTRO.label
        else -> ""
    }
    val skipTargetMs = skipOffer?.targetMs ?: fallbackIntroEndMs
    val nextHighlight = !isLive && nextSlot != null && durationMs > 0 &&
        (creditsStartMs?.let { positionMs >= it } == true ||
            (durationMs - positionMs) <= 90_000L)

    fun applySkip() {
        val target = skipTargetMs
        if (target > 0) {
            playerOrNull?.seekTo(target)
            positionMs = target
            notePlayhead(target)
        }
        // The offer disappears once the playhead passes it, so hand focus back
        // to the transport before that happens.
        skipFocused = false
        dockFocused = true
        osdFocusTarget = OsdFocus.PLAY
        runCatching { playFocus.requestFocus() }
        interaction++
    }

    // The offer expires on its own once the playhead leaves the segment; drop
    // focus back to the bar instead of leaving the remote on a hidden node.
    LaunchedEffect(skipLabel, skipFocused) {
        if (skipLabel != null || !skipFocused) return@LaunchedEffect
        skipFocused = false
        timelineFocused = true
        osdFocusTarget = OsdFocus.TIMELINE
        runCatching { seekFocus.requestFocus() }
    }

    val displayPosition = if (isScrubbing && durationMs > 0) {
        (scrubFraction * durationMs).toLong()
    } else {
        positionMs
    }

    val anyDialog = panel != null || showPicker || openWithOpen



    LaunchedEffect(osdVisible, interaction, locked, anyDialog, isScrubbing) {
        if (!osdVisible || locked || anyDialog || isScrubbing) return@LaunchedEffect
        delay(3_000)
        hideOsd()
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            clockText = clockFormatter.format(Date())
            delay(10_000)
        }
    }

    // Live line speed for the top-right zone and the buffering spinner.
    LaunchedEffect(playerOrNull, playbackUrl) {
        while (isActive) {
            networkBps = runCatching { PlaybackBandwidth.estimateBps() }.getOrDefault(0L)
            delay(1_000L)
        }
    }

        item, activeSeason, activeEpisode, activeEpisodeTitle, fallbackTitle, directUrl, liveIndex, channels
    ) {
        when {
            isLive -> channels.getOrNull(liveIndex)?.name ?: fallbackTitle
            item == null -> fallbackTitle
            item.isSeries -> buildString {
                append(item.title)
                // Nothing was selected, so no slot may be named in the title.
                if (activeEpisode >= 1) {
                    append(" — S").append(activeSeason).append(" E").append(activeEpisode)
                    activeEpisodeTitle?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
                }
            }
            else -> item.title
        }
    }
        item?.seasons
            ?.firstOrNull { it.number == activeSeason }
            ?.episodes
            ?.firstOrNull { it.number == activeEpisode }
            ?.runtimeMinutes
    }
        durationMs > 0 -> formatDurationLabel(durationMs)
        item == null -> "LIVE"
        episodeRuntimeMinutes != null -> formatDurationLabel(episodeRuntimeMinutes * 60_000L)
        item.runtimeMinutes != null -> formatDurationLabel(item.runtimeMinutes * 60_000L)
        else -> null
    }
        lengthLabel,
        current?.name?.takeIf { it.isNotBlank() }
    ).joinToString("  •  ")

        "Searching playable sources · $searchedCount/${searchSteps.size}"
    } else null

        buildTrackChoices(tracks, C.TRACK_TYPE_AUDIO, ::audioTrackLabel)
    }
        buildTrackChoices(tracks, C.TRACK_TYPE_TEXT, ::textTrackLabel)
    }

    LaunchedEffect(panel, playbackUrl, decoderMode, durationMs, tracks) {
        if (panel != OsdPanel.INFO) return@LaunchedEffect
        infoRows = null
        infoRows = loadStreamInfo(
            item = item,
            season = activeSeason,
            episode = activeEpisode,
            episodeTitle = activeEpisodeTitle,
            source = current,
            fileName = fileName,
            durationMs = durationMs,
            tracks = tracks,
            audioAudit = audioAudit,
            decoder = decoderMode,
            abr = profile.abr
        )
    }

        if (uri != null) {
            // SAF grant: keep the picked subtitle readable for the whole session
            // (and across a player rebuild after a decoder cycle) without any
            // storage permission.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = queryDisplayName(context, uri) ?: "Subtitles"
            externalSubtitleUri = uri
            externalSubtitleName = name
            externalSubtitleMime = when {
                name.endsWith(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
                name.endsWith(".ssa", ignoreCase = true) || name.endsWith(".ass", ignoreCase = true) ->
                    "text/x-ssa"
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            dropSubtitles = false
            panel = null
            reloadToken++
            interaction++
        }
    }

    fun selectAudio(choice: TrackChoice) {
        val target = playerOrNull ?: return
        audioPick = SavedTrackPick(choice.label, choice.language)
        target.trackSelectionParameters = target.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(choice.group, choice.index))
            .build()
        panel = null
        interaction++
    }

    fun autoAudio() {
        val target = playerOrNull ?: return
        audioPick = null
        target.trackSelectionParameters = target.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .build()
        panel = null
        interaction++
    }

    fun selectText(choice: TrackChoice?) {
        val target = playerOrNull ?: return
        val builder = target.trackSelectionParameters.buildUpon()
        if (choice == null) {
            textPick = null
            autoCaptionsArmed = false
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            dropSubtitles = true
        } else {
            textPick = SavedTrackPick(choice.label, choice.language)
            autoCaptionsArmed = false
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(choice.group, choice.index))
            dropSubtitles = false
        }
        target.trackSelectionParameters = builder.build()
        panel = null
        interaction++
    }

    fun preferredTextChoice(embedded: List<TrackChoice>): TrackChoice? {
        val wanted = preferredSubtitleLanguage(activeProfile)
        return embedded.firstOrNull {
            wanted?.let { tag -> it.language.startsWith(tag, ignoreCase = true) } == true
        } ?: embedded.firstOrNull { it.language.startsWith("en", ignoreCase = true) }
            ?: embedded.firstOrNull()
    }

    fun loadOnlineSubtitles(pick: AddonSubtitle?) {
        onlineSubtitlesOn = true
        preferredAddonSubtitle = pick?.url
        autoCaptionsArmed = false
        dropSubtitles = false
        pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 1_000 }
        reloadToken++
        panel = null
        interaction++
    }

    /**
     * The captions switch turns itself on in this order: an embedded (or VTT)
     * track the viewer can actually show, then the English addon list, then the
     * file they loaded from disk. A stream that has not published its tracks
     * yet arms the switch instead, so the preferred track is selected as soon
     * as it appears; only a ready stream with no tracks at all stays off.
     */
    fun enableCaptions() {
        val embedded = textChoices
        val preferred = preferredTextChoice(embedded)
        if (preferred != null) {
            selectText(preferred)
            return
        }
        if (addonSubtitles.isNotEmpty()) {
            loadOnlineSubtitles(pick = null)
            return
        }
        if (externalSubtitleUri != null) {
            dropSubtitles = false
            pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 1_000 }
            reloadToken++
            panel = null
            interaction++
            return
        }
        if (tracks?.groups.isNullOrEmpty()) {
            autoCaptionsArmed = true
            dropSubtitles = false
            panel = null
            interaction++
        }
    }

    // Fulfils an armed ON · auto request as soon as the stream exposes a
    // suitable embedded track (or, on VOD, the addon list finishes loading).
    LaunchedEffect(
        playerOrNull, autoCaptionsArmed, tracks, addonSubtitles, dropSubtitles,
        onlineSubtitlesOn
    ) {
        if (!autoCaptionsArmed) return@LaunchedEffect
        if (dropSubtitles) {
            autoCaptionsArmed = false
            return@LaunchedEffect
        }
        if (onlineSubtitlesOn || externalSubtitleUri != null) {
            autoCaptionsArmed = false
            return@LaunchedEffect
        }
        val preferred = preferredTextChoice(textChoices)
        when {
            preferred != null -> selectText(preferred)
            addonSubtitles.isNotEmpty() && !isLive -> loadOnlineSubtitles(pick = null)
        }
    }

    // The window pauses the one player instance instead of closing it, so the
    // frame and position it holds survive whatever the viewer picks there.
    fun openOpenWith() {
        val target = current ?: return
        openWithPlayers = repository?.installedExternalPlayers().orEmpty()
        openWithTarget = target
        openWithError = null
        resumeAfterOpenWith = playerOrNull?.playWhenReady == true
        playerOrNull?.pause()
        hideOsd()
        openWithOpen = true
        interaction++
    }

    fun closeOpenWith(resume: Boolean) {
        openWithOpen = false
        openWithError = null
        if (resume && handoffLabel == null && resumeAfterOpenWith) playerOrNull?.play()
        // The window hid the OSD on the way in; bring it back so the resumed (or
        // still paused) frame has its controls and status line.
        wake()
    }

    // Streams that carry pipe headers, ride on a spoofed UA, or already needed
    // the on-device proxy cannot travel as a bare URL: VLC and mpv ignore the
    // `headers` extra, so the origin would deny them. Those hand-offs get the
    // loopback relay, which re-sends every request with the same headers while
    // this process stays alive. DASH/SMOOTH manifests are left direct — their
    // child URLs point back at the origin, where a relay cannot follow them.
    fun relayedHandoff(target: PlaybackOption): Boolean {
        val kind = target.streamKind ?: discoveredSource?.kind ?: StreamUrls.kindOf(target.url)
        if (kind == StreamKind.DASH || kind == StreamKind.SMOOTH) return false
        return target.headers.isNotEmpty() ||
            settings.playerUserAgent != PlayerUaPreset.DEFAULT ||
            proxyStreamId != null
    }

    /**
     * Hands [target] to one app (or the chooser). The local player stays paused
     * but alive for the whole hand-off, so BACK from the external player lands
     * on the same frame instead of a destroyed activity. Returns false when no
     * installed activity accepted the stream.
     */
    fun handOffTo(
        target: PlaybackOption,
        packageName: String?,
        queue: List<String?>? = null,
        step: Int = 0
    ): Boolean {
        val label = if (packageName == null) {
            "the system chooser"
        } else {
            openWithPlayers.firstOrNull { it.packageName == packageName }
                ?.label?.takeIf { it.isNotBlank() } ?: packageName
        }
        handoffQueue = queue ?: buildList {
            add(packageName)
            openWithPlayers.forEach { info ->
                if (info.packageName != packageName) add(info.packageName)
            }
            if (packageName != null) add(null)
        }
        handoffStep = step
        handoffTarget = target
        // Hand over the URL this player actually reads, not the short link.
        val sourceUrl = discoveredSource?.url ?: target.url
        val kind = target.streamKind ?: discoveredSource?.kind ?: StreamUrls.kindOf(sourceUrl)
        val relayUrl = if (relayedHandoff(target)) {
            NativeStreamProxy.proxyStream(
                url = sourceUrl,
                userAgent = settings.userAgentString,
                headers = target.headers
            )?.url?.also {
                // The relay answers from this process, which Android would
                // otherwise freeze once the external player covers the screen.
                RelayService.start(context)
            }
        } else {
            null
        }
        // Armed before the launch so the pause that the target causes is
        // counted even when it lands before Compose recomposes.
        handoffProof.arm(SystemClock.elapsedRealtime())
        val ok = ExternalIntents.launchIn(
            context = context,
            packageName = packageName,
            url = relayUrl ?: sourceUrl,
            headers = target.headers,
            userAgent = settings.userAgentString,
            kind = kind
        )
        if (!ok) {
            handoffProof.settle()
            openWithError =
                "Nothing on this device accepted the stream. Install a video player or copy the URL."
            externalMessage = "External hand-off unavailable · using built-in player"
            if (relayUrl != null) RelayService.stop(context)
            return false
        }
        openWithOpen = false
        openWithError = null
        handoffLabel = label
        // The automatic VOD hand-off never opens the picker, so the return path
        // has no other chance to learn that the local player was running. The
        // dialog already recorded this when it paused; keep that answer too.
        if (playerOrNull?.playWhenReady == true) resumeAfterOpenWith = true
        playerOrNull?.pause()
        externalMessage = if (relayUrl != null) {
            "Handing off to $label · relayed with the stream headers…"
        } else {
            "Handing off to $label…"
        }
        interaction++
        return true
    }

    // VOD default: with an external package chosen in Settings, a movie or
    // episode hands off as soon as its source is current. Live tuning and the
    // direct-URL preview stay built-in; the per-URL flag hands each picked
    // source off once, including a new episode or a pick from the list.
    LaunchedEffect(current?.url, settings.externalVodPlayer, isLive, directUrl) {
        val target = current ?: return@LaunchedEffect
        val packageName = settings.externalVodPlayer
        if (packageName.isBlank() || isLive || item == null || directUrl != null ||
            vodHandoffDone
        ) {
            return@LaunchedEffect
        }
        // The picker normally fills this; the auto path needs the label too.
        if (openWithPlayers.none { it.packageName == packageName }) {
            openWithPlayers = repository?.installedExternalPlayers().orEmpty()
        }
        // Marked only once the launch landed: a refused hand-off keeps this URL
        // retryable instead of parking the title for the whole session.
        vodHandoffDone = handOffTo(target, packageName)
    }

    // Hand-off verification. It runs after the launch, so the effects that
    // report a result can both read the chain and ask for the next try. A
    // player that covered this screen (or paused it) has landed; one that left
    // the app in front gets the next player, then the system chooser, and only
    // an empty chain reports a failure.
    //
    // Only one player may start at a time. Every launch bumps the proof's
    // generation, and this effect only retries while its own generation is
    // still the current one, so a late timer cannot start a second player after
    // a newer launch. The extra grace delay and the window-focus check catch a
    // slow window that arrives just after the timeout, and nothing is tried
    // while another app holds the focus. The rules live in [decideHandoff], so
    // they are tested without a device.
    LaunchedEffect(handoffLabel, handoffStep) {
        val label = handoffLabel ?: return@LaunchedEffect
        val generation = handoffProof.generation
        fun decide(phase: HandoffPhase): HandoffDecision = decideHandoff(
            phase = phase,
            sameLaunch = handoffLabel == label && handoffProof.generation == generation,
            activityStarted =
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
            leftForeground = handoffProof.leftForeground,
            windowFocus = activity?.hasWindowFocus() != false,
            retrying = handoffProof.retrying,
            hasTarget = handoffTarget != null,
            hasNextCandidate = handoffStep + 1 < handoffQueue.size
        )
        fun settle() {
            handoffProof.settle()
            handoffLabel = null
        }

        delay(HANDOFF_TIMEOUT_MS)
        when (decide(HandoffPhase.Timeout)) {
            HandoffDecision.None -> return@LaunchedEffect
            // The target did take the foreground, even if it never covered the
            // whole screen (floating window, split screen). Nothing failed.
            HandoffDecision.Landed -> {
                settle()
                return@LaunchedEffect
            }
            else -> Unit
        }
        delay(HANDOFF_GRACE_MS)
        when (decide(HandoffPhase.Grace)) {
            HandoffDecision.None -> return@LaunchedEffect
            HandoffDecision.Landed -> {
                settle()
                return@LaunchedEffect
            }
            HandoffDecision.Retry -> {
                val option = handoffTarget ?: return@LaunchedEffect
                val nextStep = handoffStep + 1
                externalMessage = "Hand-off to $label did not start · trying another player…"
                handoffProof.retrying = true
                try {
                    handOffTo(option, handoffQueue[nextStep], handoffQueue, nextStep)
                } finally {
                    handoffProof.retrying = false
                }
                return@LaunchedEffect
            }
            // GiveUp, and WaitForGrace which cannot follow a grace step.
            else -> Unit
        }
        settle()
        externalMessage = "Hand-off to $label did not start · still in the app player"
        val target = playerOrNull
        if (resumeAfterOpenWith && target != null) {
            if (target.playbackState == Player.STATE_IDLE) {
                runCatching { target.prepare() }
            }
            target.play()
        }
    }

    fun enterPip() {
        val host = activity ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            host.enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }
    }

    LaunchedEffect(brightness) {
        activity?.window?.let { window ->
            val params = window.attributes
            params.screenBrightness = if (brightness >= 0.99f) -1f else brightness
            window.attributes = params
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            activity?.window?.let { window ->
                val params = window.attributes
                params.screenBrightness = -1f
                window.attributes = params
            }
        }
    }

    LaunchedEffect(eqState, eqLevels, eqPreset) {
        val preset = WinampEqPreset.AllPresets.getOrElse(eqPreset) { WinampEqPreset.Cinema }
        eqState.update(
            FloatArray(eqLevels.size) { index ->
                val shifted = (eqLevels[index] + preset.preamp - EQ_NEUTRAL_LEVEL)
                    .coerceIn(0, EQ_MAX_LEVEL)
                winampLevelToDb(shifted)
            }
        )
    }
    // 0–100% attenuates the player output; 100–200% adds makeup gain for quiet
    // film mixes. Both run inside the sink's processor chain. Applying both
    // keeps the slider usable on TVs whose system volume step is too coarse.
    LaunchedEffect(playerOrNull, volumePercent) {
        playerOrNull?.volume = (volumePercent.coerceIn(0, 200) / 100f).coerceAtMost(1f)
    }
    LaunchedEffect(gainState, volumePercent, nightMode) {
        val gainDb = ((volumePercent - 100).coerceAtLeast(0)) / 10f
        gainState.update(if (nightMode) gainDb / 2f else gainDb)
    }


    state.skipOffer = skipOffer
    state.fallbackIntroEndMs = fallbackIntroEndMs
    state.fallbackIntroActive = fallbackIntroActive
    state.skipLabel = skipLabel
    state.skipHint = skipHint
    state.skipTargetMs = skipTargetMs
    state.nextHighlight = nextHighlight
    state.displayPosition = displayPosition
    state.anyDialog = anyDialog
}
@Composable
fun PlayerScreenUi(state: PlayerScreenState) {
    val item = state.item
    val season = state.season
    val episode = state.episode
    val episodeTitle = state.episodeTitle
    val directUrl = state.directUrl
    val directDrm = state.directDrm
    val startPositionOverrideMs = state.startPositionOverrideMs
    var activeEpisode by state.activeEpisode!!
    var activeEpisodeTitle by state.activeEpisodeTitle!!
    var activeSeason by state.activeSeason!!
    var addonOptions by state.addonOptions!!
    var addonSubtitles by state.addonSubtitles!!
    var aspectMode by state.aspectMode!!
    var audioAudit by state.audioAudit!!
    var audioPick by state.audioPick!!
    var autoCaptionsArmed by state.autoCaptionsArmed!!
    var autoHandoff by state.autoHandoff!!
    var awaitingPick by state.awaitingPick!!
    var backFocused by state.backFocused!!
    var bps by state.bps!!
    var brightness by state.brightness!!
    var buffering by state.buffering!!
    var cancelled by state.cancelled!!
    var carryOverPositionMs by state.carryOverPositionMs!!
    var channelOption by state.channelOption!!
    var channelResolving by state.channelResolving!!
    var contrast by state.contrast!!
    var decoderMode by state.decoderMode!!
    var directFailed by state.directFailed!!
    var directRoute by state.directRoute!!
    var discoveredSource by state.discoveredSource!!
    var dockFocused by state.dockFocused!!
    var dropSubtitles by state.dropSubtitles!!
    var droppedFrameCapHeight by state.droppedFrameCapHeight!!
    var durationMs by state.durationMs!!
    var eqCustom by state.eqCustom!!
    var eqLevels by state.eqLevels!!
    var eqPreset by state.eqPreset!!
    var externalMessage by state.externalMessage!!
    var externalSubtitleMime by state.externalSubtitleMime!!
    var externalSubtitleName by state.externalSubtitleName!!
    var externalSubtitleUri by state.externalSubtitleUri!!
    var failedIndices by state.failedIndices!!
    var failoverNote by state.failoverNote!!
    var focusSettled by state.focusSettled!!
    var focused by state.focused!!
    var gesturesEnabled by state.gesturesEnabled!!
    var handoffLabel by state.handoffLabel!!
    var handoffQueue by state.handoffQueue!!
    var handoffStep by state.handoffStep!!
    var handoffTarget by state.handoffTarget!!
    var healthIssue by state.healthIssue!!
    var holdProgress by state.holdProgress!!
    var holding by state.holding!!
    var infoRows by state.infoRows!!
    var interaction by state.interaction!!
    var isPlaying by state.isPlaying!!
    var isScrubbing by state.isScrubbing!!
    var lastRecoveryAt by state.lastRecoveryAt!!
    var lastScrubSeekAt by state.lastScrubSeekAt!!
    var lastUserSeekAt by state.lastUserSeekAt!!
    var liveEdgeRecoveries by state.liveEdgeRecoveries!!
    var liveGuide by state.liveGuide!!
    var liveIndex by state.liveIndex!!
    var liveStallRetryMs by state.liveStallRetryMs!!
    var locked by state.locked!!
    var nativeError by state.nativeError!!
    var nativeFallback by state.nativeFallback!!
    var nextUpCancelled by state.nextUpCancelled!!
    var nextUpOffer by state.nextUpOffer!!
    var nightMode by state.nightMode!!
    var onlineSubtitlesOn by state.onlineSubtitlesOn!!
    var openWithError by state.openWithError!!
    var openWithOpen by state.openWithOpen!!
    var openWithPlayers by state.openWithPlayers!!
    var openWithTarget by state.openWithTarget!!
    var optionIndex by state.optionIndex!!
    var osdFocusTarget by state.osdFocusTarget!!
    var osdVisible by state.osdVisible!!
    var panel by state.panel!!
    var pendingProxyVerdict by state.pendingProxyVerdict!!
    var pendingSeekMs by state.pendingSeekMs!!
    var preferredAddonSubtitle by state.preferredAddonSubtitle!!
    var proxyFallback by state.proxyFallback!!
    var proxyStreamId by state.proxyStreamId!!
    var qualityCap by state.qualityCap!!
    var reconnectAttempt by state.reconnectAttempt!!
    var reconnectNotice by state.reconnectNotice!!
    var reloadToken by state.reloadToken!!
    var resumeAfterOpenWith by state.resumeAfterOpenWith!!
    var resumeOfferAtMs by state.resumeOfferAtMs!!
    var resumeOnStart by state.resumeOnStart!!
    var retryPlanMs by state.retryPlanMs!!
    var saturation by state.saturation!!
    var scrubFraction by state.scrubFraction!!
    var searchCompleted by state.searchCompleted!!
    var searchInProgress by state.searchInProgress!!
    var searchSteps by state.searchSteps!!
    var segmentsResolved by state.segmentsResolved!!
    var settledBuffer by state.settledBuffer!!
    var showPicker by state.showPicker!!
    var skipFocused by state.skipFocused!!
    var skipNotice by state.skipNotice!!
    var skipNoticeTick by state.skipNoticeTick!!
    var skipSegments by state.skipSegments!!
    var stallWatchToken by state.stallWatchToken!!
    var startOverrideApplied by state.startOverrideApplied!!
    var startOverrideMs by state.startOverrideMs!!
    var subtitleBackground by state.subtitleBackground!!
    var subtitleScale by state.subtitleScale!!
    var textPick by state.textPick!!
    var timelineFocused by state.timelineFocused!!
    var tracks by state.tracks!!
    var transportMode by state.transportMode!!
    var trickplayText by state.trickplayText!!
    var trickplayTick by state.trickplayTick!!
    var tunedIndex by state.tunedIndex!!
    var value by state.value!!
    var videoPixelSize by state.videoPixelSize!!
    var vodHandoffDone by state.vodHandoffDone!!
    var volumePercent by state.volumePercent!!
    var wasPlayingBeforeScrub by state.wasPlayingBeforeScrub!!
    val context = state.context as Context
    val activity = state.activity as Activity?
    val app = state.app as StreamLineApp?
    val repository = state.repository as com.streamline.cinema.data.CinemaRepository?
    val settingsStore = state.settingsStore as com.streamline.cinema.data.SettingsStore?
    val activeProfile = state.activeProfile as com.streamline.cinema.data.CinemaProfile
    val firstEpisodeSlot = state.firstEpisodeSlot as EpisodeSlot?
    val firstSeasonNumber = state.firstSeasonNumber as Int?
    val plan = state.plan as PlaybackPlan?
    val progressPlan = state.progressPlan as androidx.compose.runtime.State<PlaybackPlan?>
    val progressEpisodeTitle = state.progressEpisodeTitle as androidx.compose.runtime.State<String?>
    val progressSaveThrottle = state.progressSaveThrottle as ProgressSaveThrottle
    val isLive = state.isLive as Boolean
    val manualSourcePick = state.manualSourcePick as Boolean
    val baseOptions = state.baseOptions
    val addonsEnabled = state.addonsEnabled as Boolean
    val preferredSourceLanguage = state.preferredSourceLanguage as String
    val offeredOptions = state.offeredOptions as List<PlaybackOption>
    val options = state.options as List<PlaybackOption>
    val sourcesHiddenByLimits = state.sourcesHiddenByLimits as Int
    val handoffProof = state.handoffProof as HandoffProof
    val eqState = state.eqState as EqState
    val gainState = state.gainState as GainState
    val current = state.current as PlaybackOption?
    val currentQuality = state.currentQuality as String?
    val qualityChoices = state.qualityChoices as List<Pair<String, Int>>
    val liveQualityChoices = state.liveQualityChoices as List<Pair<String, Int>>
    val qualityCapLabel = state.qualityCapLabel as String?
    val qualityLabel = state.qualityLabel as String
    val qualityVisible = state.qualityVisible as Boolean
    val title = state.title as String?
    val playbackUrl = state.playbackUrl as String?
    val fileName = state.fileName as String
    val episodeSlots = state.episodeSlots as List<EpisodeSlot>
    val slotIndex = state.slotIndex as Int
    val previousSlot = state.previousSlot as EpisodeSlot?
    val nextSlot = state.nextSlot as EpisodeSlot?
    val nextSlotLatest = state.nextSlotLatest as androidx.compose.runtime.State<EpisodeSlot?>
    val nextUpSlot = state.nextUpSlot as EpisodeSlot?
    val introDb = state.introDb as com.streamline.cinema.data.IntroDbClient?
    val nativeRequired = state.nativeRequired as Boolean
    val playbackHeaders = state.playbackHeaders as Map<String, String>
    val playbackDrm = state.playbackDrm as com.streamline.cinema.data.DrmConfig?
    val playbackKind = state.playbackKind as StreamKind?
    val proxyCapable = state.proxyCapable as Boolean
    val forcedEngine = state.forcedEngine as PlaybackEngine?
    val multicastGroup = state.multicastGroup as Boolean
    val transportOrigin = state.transportOrigin as String?
    val originVerdict = state.originVerdict as TransportVerdict?
    val lowRamDevice = state.lowRamDevice as Boolean
    val bufferSelection = state.bufferSelection as BufferSelection
    val profileAdaptive = state.profileAdaptive as PlaybackProfile?
    val profile = state.profile as PlaybackProfile
    val playerInstanceKey = state.playerInstanceKey as String?
    val builtPlayer = state.builtPlayer
    val playerOrNull = state.playerOrNull as androidx.media3.common.Player?
    val engineCanDirect = state.engineCanDirect as Boolean
    val seamlessRate = state.seamlessRate as SeamlessFrameRateController
    val playbackStatsListener = state.playbackStatsListener as androidx.media3.exoplayer.analytics.PlaybackStatsListener
    val decoderProbe = state.decoderProbe as DecoderProbe
    val osdStats = state.osdStats as OsdStats
    val badgeCatalog = state.badgeCatalog as StreamBadgeCatalog
    val chooseOption = state.chooseOption!!
    val setTransportMode = state.setTransportMode!!
    val wake = state.wake!!
    val cancelPrePlay = state.cancelPrePlay!!
    val settings = state.settings as AppSettings
    val hideOsd = state.hideOsd!!
    val setSubtitleScale = state.setSubtitleScale!!
    val setSubtitleBackdrop = state.setSubtitleBackdrop!!
    val toggleStereoDownmix = state.toggleStereoDownmix!!
    val toggleVolumeNormalization = state.toggleVolumeNormalization!!
    val resumePosition = state.resumePosition!!
    val proxyTrips = state.proxyTrips as kotlinx.coroutines.flow.MutableSharedFlow<String>
    val creditsStartMs = state.creditsStartMs as Long?
    val upNextState = state.upNextState as UpNextState?
    val holdPlaybackLocks = state.holdPlaybackLocks as Boolean
    val lifecycleOwner = state.lifecycleOwner as androidx.lifecycle.LifecycleOwner
    val liveChannel = state.liveChannel as LiveChannel?
    val liveProgram = state.liveProgram
    val playFocus = state.playFocus as androidx.compose.ui.focus.FocusRequester
    val seekFocus = state.seekFocus as androidx.compose.ui.focus.FocusRequester
    val skipFocus = state.skipFocus as androidx.compose.ui.focus.FocusRequester
    val backFocus = state.backFocus as androidx.compose.ui.focus.FocusRequester
    val rootFocus = state.rootFocus as androidx.compose.ui.focus.FocusRequester
    val unlockFocus = state.unlockFocus as androidx.compose.ui.focus.FocusRequester
    val seekEnabled = state.seekEnabled as Boolean
    val skipOffer = state.skipOffer as SkipOffer?
    val fallbackIntroEndMs = state.fallbackIntroEndMs as Long
    val fallbackIntroActive = state.fallbackIntroActive as Boolean
    val skipLabel = state.skipLabel as String?
    val skipHint = state.skipHint as String
    val skipTargetMs = state.skipTargetMs as Long
    val nextHighlight = state.nextHighlight as Boolean
    val displayPosition = state.displayPosition as Long
    val anyDialog = state.anyDialog as Boolean
    val clockFormatter = state.clockFormatter as java.text.SimpleDateFormat
    var bufferedMs by state.bufferedMs!!
    var clockText by state.clockText!!
    var lastKnownPositionMs by state.lastKnownPositionMs!!
    var liveNowMs by state.liveNowMs!!
    var networkBps by state.networkBps!!
    var positionMs by state.positionMs!!
    val headerTitleText = state.headerTitleText as String
    val episodeRuntimeMinutes = state.episodeRuntimeMinutes as Int?
    val lengthLabel = state.lengthLabel as String
    val headerMeta = state.headerMeta as List<String>
    val searchedCount = state.searchedCount as Int
    val searchStatus = state.searchStatus as String
    val audioChoices = state.audioChoices as List<TrackChoice>
    val textChoices = state.textChoices as List<TrackChoice>
    val subtitlePicker = state.subtitlePicker as androidx.activity.result.ActivityResultLauncher<android.content.Intent>?
    val directHeaders = state.directHeaders
    val directMeta = state.directMeta
    val fallbackTitle = state.fallbackTitle
    val channels = state.channels
    val channelIndex = state.channelIndex
    val continueResumeOffer = state.continueResumeOffer!!
    val cycleAspect = state.cycleAspect!!
    val cycleDecoder = state.cycleDecoder!!
    val dismissNextUp = state.dismissNextUp!!
    val dismissResumeOffer = state.dismissResumeOffer!!
    val forceStereoDownmix = state.forceStereoDownmix!!
    val leavePlayer = state.leavePlayer!!
    val nativeMediaKey = state.nativeMediaKey!!
    val normalizeVolume = state.normalizeVolume!!
    val notePlayhead = state.notePlayhead!!
    val playSlot = state.playSlot!!
    val restartResumeOffer = state.restartResumeOffer!!
    val saveProgressThrottled = state.saveProgressThrottled!!
    val seekBy = state.seekBy!!
    val showTrickplay = state.showTrickplay!!
    val tuneChannel = state.tuneChannel!!
    val wake = state.wake!!

    val tintAlpha = (((1f - contrast) * 0.35f) + ((1f - saturation) * 0.25f)).coerceIn(0f, 0.55f)
    val captionStyle = captionStyle(subtitleBackground)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val keyCode = event.nativeKeyEvent.keyCode
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    // BACK while locked must not reach BackHandler: dispatching it
                    // drops key focus to the root Box and leaves the pill unfocused
                    // until another key. Consume it and keep the pill focused.
                    if (!locked) return@onPreviewKeyEvent false
                    interaction++
                    runCatching { unlockFocus.requestFocus() }
                    return@onPreviewKeyEvent true
                }
                if (nativeMediaKey(keyCode)) return@onPreviewKeyEvent true
                if (locked) {
                    interaction++
                    // If focus ever lands on the root while locked, any key must
                    // hand it back to the unlock pill instead of doing nothing.
                    runCatching { unlockFocus.requestFocus() }
                    return@onPreviewKeyEvent false
                }
                // Nothing is playing yet: the search overlay owns the remote so
                // its CANCEL is reachable, instead of the OSD dock behind it.
                if (current == null) return@onPreviewKeyEvent false
                if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP || keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
                    // Remote CH+/CH- surf live channels like LEFT/RIGHT.
                    if (!osdVisible) wake()
                    if (isLive) {
                        if (nextUpSlot != null) dismissNextUp()
                        tuneChannel(if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP) 1 else -1)
                    }
                    return@onPreviewKeyEvent true
                }
                if (!osdVisible) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            // LEFT/RIGHT also retire the pills; any key wakes the OSD.
                            wake()
                            if (resumeOfferAtMs != null) dismissResumeOffer()
                            if (nextUpSlot != null) dismissNextUp()
                            if (isLive) {
                                tuneChannel(-1)
                            } else {
                                seekBy(-10_000L)
                                showTrickplay(-10_000L)
                            }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            wake()
                            if (resumeOfferAtMs != null) dismissResumeOffer()
                            if (nextUpSlot != null) dismissNextUp()
                            if (isLive) {
                                tuneChannel(1)
                            } else {
                                seekBy(10_000L)
                                showTrickplay(10_000L)
                            }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            // OK on the clean surface is the resume card's
                            // continue action, then the next-up pill's play-now;
                            // without either it wakes the OSD as before. A
                            // failure overlay keeps OK for its own buttons.
                            val offer = nextUpSlot
                            if (resumeOfferAtMs != null && nativeError == null) {
                                wake()
                                continueResumeOffer()
                            } else if (offer != null && nativeError == null) {
                                wake()
                                playSlot(offer)
                            } else {
                                wake()
                            }
                            true
                        }
                        else -> {
                            wake()
                            true
                        }
                    }
                } else {
                    // Explicit zones: header (top), timeline, dock (bottom). Whatever the
                    // focused control is, UP and DOWN always move toward the neighbouring
                    // zone, so a remote never gets trapped inside the dock.
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            when {
                                dockFocused -> hideOsd()
                                // The skip pill floats over the timeline, so DOWN
                                // belongs back on the bar rather than the transport row.
                                skipFocused -> {
                                    skipFocused = false
                                    timelineFocused = true
                                    osdFocusTarget = OsdFocus.TIMELINE
                                    runCatching { seekFocus.requestFocus() }
                                }
                                else -> {
                                    dockFocused = true
                                    timelineFocused = false
                                    osdFocusTarget = OsdFocus.PLAY
                                    runCatching { playFocus.requestFocus() }
                                }
                            }
                            interaction++
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            when {
                                dockFocused -> {
                                    dockFocused = false
                                    if (seekEnabled) {
                                        osdFocusTarget = OsdFocus.TIMELINE
                                        runCatching { seekFocus.requestFocus() }
                                    } else {
                                        osdFocusTarget = OsdFocus.BACK
                                        runCatching { backFocus.requestFocus() }
                                    }
                                }
                                timelineFocused && skipLabel != null -> {
                                    skipFocused = false
                                    timelineFocused = false
                                    osdFocusTarget = OsdFocus.SKIP
                                    runCatching { skipFocus.requestFocus() }
                                }
                                skipFocused -> Unit
                                !backFocused -> {
                                    osdFocusTarget = OsdFocus.BACK
                                    runCatching { backFocus.requestFocus() }
                                }
                            }
                            interaction++
                            true
                        }
                        else -> {
                            if (skipFocused &&
                                (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                                    keyCode == KeyEvent.KEYCODE_ENTER)
                            ) {
                                applySkip()
                                interaction++
                                true
                            } else if (!dockFocused && !timelineFocused && !skipFocused && !backFocused) {
                                // Touch wakes the OSD without handing focus to it (touch
                                // mode refuses programmatic focus), so the first remote
                                // key after a tap lands on the transport row.
                                osdFocusTarget = OsdFocus.PLAY
                                runCatching { playFocus.requestFocus() }
                                interaction++
                                true
                            } else {
                                interaction++
                                false
                            }
                        }
                    }
                }
            }
    ) {
        when {
            current == null -> {
                StreamSearchOverlay(
                    steps = searchSteps,
                    inProgress = searchInProgress || !searchCompleted,
                    onCancel = { cancelPrePlay() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                val density = LocalDensity.current
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val nativeEngine = playerOrNull as? NativeEnginePlayer
                    val videoRatio = if (videoPixelSize.width > 0 && videoPixelSize.height > 0) {
                        videoPixelSize.width.toFloat() / videoPixelSize.height.toFloat()
                    } else {
                        null
                    }
                    val forcedRatio = aspectMode.ratio
                    // libVLC's opaque output stretches the picture to the
                    // surface bounds, so on the native engines "fit" has to be
                    // expressed as the surface size rather than a resize mode.
                    val surfaceRatio = forcedRatio ?: videoRatio?.takeIf {
                        nativeEngine != null &&
                            (aspectMode == AspectMode.FIT || aspectMode == AspectMode.CROP)
                    }
                    val cropToFill = nativeEngine != null && aspectMode == AspectMode.CROP
                    val frame: DpSize = when {
                        aspectMode == AspectMode.ORIGINAL && videoRatio != null -> {
                            val nativeW: Dp = with(density) { videoPixelSize.width.toDp() }
                            val nativeH: Dp = with(density) { videoPixelSize.height.toDp() }
                            val scale = minOf(
                                1f,
                                maxWidth.value / nativeW.value.coerceAtLeast(1f),
                                maxHeight.value / nativeH.value.coerceAtLeast(1f)
                            )
                            DpSize(nativeW * scale, nativeH * scale)
                        }
                        surfaceRatio != null -> {
                            val widthBound = if (cropToFill) {
                                maxWidth.value / maxHeight.value.coerceAtLeast(1f) > surfaceRatio
                            } else {
                                maxWidth.value / maxHeight.value.coerceAtLeast(1f) <= surfaceRatio
                            }
                            if (widthBound) {
                                DpSize(maxWidth, maxWidth / surfaceRatio)
                            } else {
                                DpSize(maxHeight * surfaceRatio, maxHeight)
                            }
                        }
                        else -> DpSize(maxWidth, maxHeight)
                    }
                    if (nativeEngine != null) {
                        // libVLC / libmpv paint into their own surfaces; PlayerView
                        // would only cover them with a shutter.
                        key(nativeEngine) {
                            AndroidView(
                                factory = {
                                    seamlessRate.attach(nativeEngine.videoView)
                                    nativeEngine.renderView
                                },
                                onRelease = { seamlessRate.detach(nativeEngine.videoView) },
                                modifier = Modifier
                                    .size(frame.width, frame.height)
                            )
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                                    // A seek or a source switch must not blank the
                                    // picture: hold the last frame until the new one
                                    // is decoded.
                                    setKeepContentOnPlayerReset(true)
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { view ->
                                view.player = playerOrNull
                                view.resizeMode = aspectMode.resizeMode
                                view.subtitleView?.apply {
                                    setStyle(captionStyle)
                                    setFractionalTextSize(0.0533f * subtitleScale)
                                }
                                // PlayerView creates its SurfaceView in the
                                // constructor, so the QMS request lands on the
                                // surface the first frame will use.
                                seamlessRate.attach(view.videoSurfaceView)
                            },
                            onRelease = { view ->
                                view.player = null
                                seamlessRate.detach(view.videoSurfaceView)
                            },
                            modifier = Modifier.size(frame.width, frame.height)
                        )
                    }
                }
            }
        }

        if (tintAlpha > 0.01f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = tintAlpha)))
        }

        if ((buffering || channelResolving) && current != null && !isScrubbing) {
            // One centered spinner: the current line speed sits under it instead
            // of a separate toast.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Cinema.Gold, strokeWidth = 3.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = formatKbps(networkBps),
                        color = Cinema.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (current != null && searchInProgress && !osdVisible) {
            SearchProgressPill(
                done = searchedCount,
                total = searchSteps.size,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 16.dp, end = 22.dp)
            )
        }

        if (!osdVisible && !locked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { wake() }
                    }
                    .pointerInput(isLive, liveIndex, channels.size) {
                        if (!isLive) return@pointerInput
                        var dragged = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragged = 0f },
                            onHorizontalDrag = { _, amount -> dragged += amount },
                            onDragEnd = {
                                // Mouse / touch channel surfing: a firm swipe flips channels.
                                val threshold = 110.dp.toPx()
                                when {
                                    dragged <= -threshold -> tuneChannel(1)
                                    dragged >= threshold -> tuneChannel(-1)
                                }
                            }
                        )
                    }
            )
        }

        // The offer owns the clean video surface after a return from an
        // external player; with the OSD up, its transport and timeline already
        // cover the same spot.
        if (!osdVisible && !locked && nativeError == null) {
            resumeOfferAtMs?.let { at ->
                ResumeCard(
                    atMs = at,
                    onContinue = { continueResumeOffer() },
                    onStartOver = { restartResumeOffer() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = 108.dp)
                )
            }
        }

        // The pill owns the clean video surface; with the OSD up, its transport
        // and NEXT button already cover the same hand-off.
        if (!osdVisible && !locked && upNextState.isVisible) {
            nextUpOffer?.let { offer ->
                NextUpCard(
                    slot = offer.slot,
                    state = upNextState,
                    onPlayNow = { playSlot(offer.slot) },
                    onDismiss = { dismissNextUp() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = 108.dp)
                )
            }
        }

        val failure = nativeError
        if (failure != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.widthIn(max = 640.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        failure.title,
                        color = Cinema.Offline,
                        style = CinemaType.SectionTitle
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        failure.detail,
                        color = Cinema.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        failure.action,
                        color = Cinema.Gold,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (failoverNote != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            failoverNote!!,
                            color = Cinema.Gold,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton(
                            label = "RELOAD",
                            icon = AppIcon.REFRESH,
                            style = TvButtonStyle.PRIMARY,
                            onClick = {
                                failedIndices = emptySet()
                                failoverNote = null
                                nativeError = null
                                reconnectAttempt = 0
                                reconnectNotice = null
                                retryPlanMs = null
                                if (!isLive) {
                                    // RELOAD after a failure continues the title
                                    // instead of restarting it from zero.
                                    pendingSeekMs = resumePosition().takeIf { it > 5_000 }
                                }
                                reloadToken++
                            }
                        )
                        if (isLive && channels.size > 1) {
                            TvButton(
                                label = "SKIP TO NEXT",
                                icon = AppIcon.NEXT,
                                style = TvButtonStyle.SECONDARY,
                                onClick = {
                                    failedIndices = emptySet()
                                    failoverNote = null
                                    nativeError = null
                                    reconnectAttempt = 0
                                    reconnectNotice = null
                                    retryPlanMs = null
                                    tuneChannel(1)
                                }
                            )
                        }
                        if (current != null) {
                            TvButton(
                                label = "OPEN WITH",
                                icon = AppIcon.EXTERNAL,
                                style = TvButtonStyle.SECONDARY,
                                onClick = { openOpenWith() }
                            )
                        }
                    }
                }
            }
        }

        val reconnectLabel = reconnectNotice
        if (failure == null && reconnectLabel != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = 96.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Text(
                    reconnectLabel,
                    color = Cinema.Gold,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(CinemaDimens.PillRadius))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        AnimatedVisibility(
            // With no source loaded the search/empty overlay owns the screen;
            // a disabled transport dock only covers its explanation.
            visible = osdVisible && !locked && current != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { hideOsd() }
                        }
                )

                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)
                            )
                        )
                )

                PlayerTopHeader(
                    title = headerTitleText,
                    meta = headerMeta,
                    status = externalMessage ?: failoverNote ?: skipNotice
                        ?: searchStatus.takeIf { current != null },
                    clock = clockText,
                    network = formatKbps(networkBps),
                    backFocus = backFocus,
                    onBack = { leavePlayer() },
                    onBackFocusChange = { focused ->
                        backFocused = focused
                        if (focused) {
                            dockFocused = false
                            timelineFocused = false
                        }
                        interaction++
                    },
                    modifier = Modifier.align(Alignment.TopCenter)
                )

                PlayerDock(
                    positionMs = displayPosition,
                    bufferedMs = bufferedMs,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    controlsEnabled = playerOrNull != null,
                    seekEnabled = seekEnabled,
                    previousEnabled = if (isLive) liveIndex > 0 else previousSlot != null,
                    nextEnabled = if (isLive) liveIndex < channels.lastIndex else nextSlot != null,
                    aspectLabel = aspectMode.label,
                    aspectActive = aspectMode != AspectMode.FIT,
                    qualityLabel = qualityLabel,
                    qualityVisible = qualityVisible,
                    subtitlesOn = !dropSubtitles,
                    decoderLabel = decoderMode.label,
                    skipLabel = skipLabel,
                    skipHint = skipHint,
                    nextHighlight = nextHighlight,
                    previousLabel = if (isLive) "Previous channel" else "Previous episode",
                    nextLabel = if (isLive) "Next channel" else "Next episode",
                    playFocus = playFocus,
                    seekFocus = seekFocus,
                    skipFocus = skipFocus,
                    onSeekFocusChange = { focused ->
                        timelineFocused = focused
                        if (focused) {
                            dockFocused = false
                            skipFocused = false
                            backFocused = false
                        }
                    },
                    onSkipFocusChange = { focused ->
                        skipFocused = focused
                        if (focused) {
                            dockFocused = false
                            timelineFocused = false
                            backFocused = false
                        }
                    },
                    onDockFocusChange = {
                        dockFocused = true
                        backFocused = false
                        skipFocused = false
                        timelineFocused = false
                        interaction++
                    },
                    onScrubStart = {
                        wasPlayingBeforeScrub = playerOrNull?.isPlaying == true
                        isScrubbing = true
                        lastScrubSeekAt = 0L
                        // Only the playhead is held; the surface stays attached
                        // so the frames at the touched position keep rendering.
                        playerOrNull?.pause()
                        interaction++
                    },
                    onScrub = { fraction ->
                        scrubFraction = fraction
                        val active = playerOrNull
                        val duration = durationMs
                        if (active != null && duration > 0) {
                            val target = (fraction * duration).toLong()
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastScrubSeekAt >= SCRUB_PREVIEW_INTERVAL_MS) {
                                lastScrubSeekAt = now
                                active.seekTo(target)
                                positionMs = target
                                notePlayhead(target)
                            }
                        }
                    },
                    onScrubEnd = { fraction ->
                        val duration = durationMs
                        val active = playerOrNull
                        if (active != null && duration > 0) {
                            val target = (fraction * duration).toLong()
                            active.seekTo(target)
                            positionMs = target
                            notePlayhead(target)
                            saveProgressThrottled()
                        }
                        isScrubbing = false
                        lastUserSeekAt = SystemClock.elapsedRealtime()
                        if (wasPlayingBeforeScrub) active?.play()
                        interaction++
                    },
                    onSeekRelative = { delta -> seekBy(delta) },
                    onPlayPause = {
                        playerOrNull?.let { p ->
                            if (p.isPlaying) p.pause() else p.play()
                        }
                        interaction++
                    },
                    onPrevious = {
                        if (isLive) tuneChannel(-1) else previousSlot?.let(::playSlot)
                    },
                    onNext = {
                        if (isLive) tuneChannel(1) else nextSlot?.let(::playSlot)
                    },
                    onRewind = { seekBy(-10_000L) },
                    onForward = { seekBy(10_000L) },
                    onSkipSegment = { applySkip() },
                    onCycleAspect = { cycleAspect() },
                    onSources = {
                        showPicker = true
                        interaction++
                    },
                    onQuality = {
                        panel = OsdPanel.QUALITY
                        interaction++
                    },
                    onSubtitles = { panel = OsdPanel.SUBTITLES },
                    onCycleDecoder = { cycleDecoder() },
                    onExternal = { openOpenWith() },
                    onOverflow = { panel = OsdPanel.OVERFLOW },
                    isLive = isLive,
                    liveProgram = liveProgram,
                    liveChannelName = liveChannel?.name.orEmpty(),
                    nowMs = liveNowMs,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        trickplayText?.takeIf { !osdVisible }?.let { hint ->
            Text(
                text = hint,
                color = Cinema.Gold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 48.dp, bottom = 56.dp)
                    .glassSurface(
                        shape = RoundedCornerShape(CinemaDimens.PillRadius),
                        base = Glass.Sheet,
                        sheen = 0.5f
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }

        if (locked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
                    .pointerInput(Unit) {
                        detectTapGestures { osdVisible = true }
                    }
            )
            UnlockButton(
                focusRequester = unlockFocus,
                onUnlock = {
                    locked = false
                    osdVisible = true
                    interaction++
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(28.dp)
            )
        }
    }

    val activePanel = panel
    val overflowFirstFocus = remember { FocusRequester() }
    val infoFirstFocus = remember { FocusRequester() }
    // The OSD used to stay up behind the dialog. The right-hand sheet covers
    // the player clock, which then showed through underneath its CLOSE button,
    // so only the sheet steps the controls out; closing anything hidden brings
    // them straight back.
    LaunchedEffect(activePanel) {
        if (activePanel == OsdPanel.OVERFLOW) hideOsd()
    }
    if (activePanel != null) {
        OsdPanelDialog(
            title = when (activePanel) {
                OsdPanel.AUDIO -> "Audio tracks"
                OsdPanel.SUBTITLES -> "Subtitles & captions"
                OsdPanel.OVERFLOW -> "Playback options"
                OsdPanel.TOOLS -> "Visuals & audio"
                OsdPanel.TOGGLES -> "Disable / override"
                OsdPanel.QUALITY -> "Stream quality"
                OsdPanel.TRANSPORT -> "Stream route"
                OsdPanel.INFO -> "Stream info"
                OsdPanel.STATS -> "Playback stats"
            },
            onDismiss = {
                panel = null
                if (!osdVisible) wake()
            },
            sideSheet = activePanel == OsdPanel.OVERFLOW,
            initialFocus = when (activePanel) {
                OsdPanel.OVERFLOW -> overflowFirstFocus
                OsdPanel.INFO -> infoFirstFocus
                else -> null
            }
        ) {
            when (activePanel) {
                OsdPanel.AUDIO -> {
                    Chip(
                        label = "Auto · ABR preferred",
                        selected = audioChoices.none { it.selected },
                        onClick = { autoAudio() }
                    )
                    audioChoices.forEach { choice ->
                        Chip(
                            label = choice.label + if (choice.selected) "  ·  ON" else "",
                            selected = choice.selected,
                            onClick = { selectAudio(choice) }
                        )
                    }
                    if (audioChoices.isEmpty()) {
                        Text("No switchable audio tracks in this stream.", color = Cinema.TextMuted, fontSize = 12.sp)
                    }
                }
                OsdPanel.SUBTITLES -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(
                            label = "Off",
                            selected = dropSubtitles,
                            onClick = { selectText(null) }
                        )
                        Chip(
                            label = "ON · auto",
                            selected = !dropSubtitles && textChoices.none { it.selected },
                            onClick = { enableCaptions() }
                        )
                    }
                    textChoices.forEach { choice ->
                        Chip(
                            label = choice.label + if (choice.selected) "  ·  ON" else "",
                            selected = choice.selected && !dropSubtitles,
                            onClick = { selectText(choice) }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TvButton(
                        label = if (externalSubtitleName != null) {
                            "REPLACE · ${externalSubtitleName!!.take(26)}"
                        } else {
                            "LOAD .SRT / .VTT FILE"
                        },
                        icon = AppIcon.PLUS,
                        style = TvButtonStyle.SECONDARY,
                        compact = true,
                        onClick = {
                            subtitlePicker.launch(
                                arrayOf(
                                    MimeTypes.APPLICATION_SUBRIP,
                                    MimeTypes.TEXT_VTT,
                                    "text/x-ssa",
                                    "text/plain",
                                    "*/*"
                                )
                            )
                        }
                    )
                    val englishAddons = remember(addonSubtitles) {
                        addonSubtitles
                            .filter { it.lang.startsWith("en", ignoreCase = true) }
                            .ifEmpty { addonSubtitles }
                    }
                    if (englishAddons.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        TvButton(
                            label = if (onlineSubtitlesOn) {
                                "ENGLISH SUBTITLES · ON (${englishAddons.size})"
                            } else {
                                "LOAD ${englishAddons.size} ENGLISH SUBTITLES"
                            },
                            glyph = "☁",
                            style = if (onlineSubtitlesOn) TvButtonStyle.PRIMARY else TvButtonStyle.SECONDARY,
                            compact = true,
                            onClick = { loadOnlineSubtitles(null) }
                        )
                        // Every English entry from the addons is a one-press
                        // choice once loaded; picking one re-prepares the same
                        // source with that track as the default.
                        englishAddons.take(6).forEach { subtitle ->
                            Chip(
                                label = subtitle.label?.take(34)
                                    ?: "English · ${subtitle.url.substringAfterLast('/').take(24)}",
                                selected = onlineSubtitlesOn && preferredAddonSubtitle == subtitle.url,
                                onClick = { loadOnlineSubtitles(subtitle) }
                            )
                        }
                    }
                    if (textChoices.isEmpty() && externalSubtitleName == null && addonSubtitles.isEmpty()) {
                        Text(
                            if (tracks?.groups.isNullOrEmpty()) {
                                "Reading this stream's subtitle tracks…"
                            } else {
                                "This stream carries no embedded subtitle tracks. Load a local file to overlay subtitles."
                            },
                            color = Cinema.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    SectionRow("Caption size")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(
                            label = "A",
                            selected = subtitleScale == 0.85f,
                            onClick = { setSubtitleScale(0.85f) }
                        )
                        Chip(
                            label = "A·",
                            selected = subtitleScale == 1f,
                            onClick = { setSubtitleScale(1f) }
                        )
                        Chip(
                            label = "A+",
                            selected = subtitleScale == 1.2f,
                            onClick = { setSubtitleScale(1.2f) }
                        )
                    }
                    SectionRow("Caption backdrop")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(
                            label = "No BG",
                            selected = subtitleBackground == 0,
                            onClick = { setSubtitleBackdrop(0) }
                        )
                        Chip(
                            label = "Dim BG",
                            selected = subtitleBackground == 1,
                            onClick = { setSubtitleBackdrop(1) }
                        )
                        Chip(
                            label = "Black BG",
                            selected = subtitleBackground == 2,
                            onClick = { setSubtitleBackdrop(2) }
                        )
                    }
                }
                OsdPanel.OVERFLOW -> {
                    // One rail, ordered by what people change mid-film: tracks
                    // and loudness first, then the stream route, then the
                    // diagnostics and session controls. Stereo downmix moved
                    // here when the dock took over the external hand-off.
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        OsdMenuRow(
                            glyph = PlayerGlyph.SOURCES,
                            label = "Playback source",
                            value = current?.name ?: "Auto",
                            focusRequester = overflowFirstFocus,
                            compact = true,
                            onClick = {
                                panel = null
                                showPicker = true
                            }
                        )
                        OsdMenuRow(
                            glyph = PlayerGlyph.AUDIO,
                            label = "Audio track",
                            value = audioChoices.firstOrNull { it.selected }?.label ?: "Auto",
                            compact = true,
                            onClick = { panel = OsdPanel.AUDIO }
                        )
                        OsdMenuRow(
                            glyph = PlayerGlyph.BOOST,
                            label = "Volume / equalizer",
                            value = "${volumePercent}% · " + if (eqCustom) {
                                "Custom"
                            } else {
                                WinampEqPreset.AllPresets
                                    .getOrElse(eqPreset) { WinampEqPreset.Cinema }
                                    .name
                            },
                            compact = true,
                            onClick = { panel = OsdPanel.TOOLS }
                        )
                        OsdMenuRow(
                            glyph = PlayerGlyph.STEREO,
                            label = "Stereo downmix",
                            value = if (settings.forceStereoDownmix) "On" else "Off",
                            compact = true,
                            onClick = { toggleStereoDownmix() }
                        )
                        if (qualityVisible) {
                            OsdMenuRow(
                                glyph = PlayerGlyph.DECODER,
                                label = "Stream quality",
                                value = qualityLabel ?: "Auto",
                                compact = true,
                                onClick = { panel = OsdPanel.QUALITY }
                            )
                        }
                        if (proxyCapable) {
                            OsdMenuRow(
                                glyph = PlayerGlyph.SOURCES,
                                label = "Stream route",
                                value = when {
                                    transportMode == TransportMode.DIRECT -> "Direct"
                                    transportMode == TransportMode.PROXY -> "Proxy"
                                    proxyStreamId != null -> "Auto · Proxy"
                                    else -> "Auto · Direct"
                                },
                                compact = true,
                                onClick = { panel = OsdPanel.TRANSPORT }
                            )
                        }
                        if (isLive) {
                            OsdMenuRow(
                                glyph = PlayerGlyph.FORWARD,
                                label = "Jump to live",
                                value = "Live edge",
                                compact = true,
                                onClick = {
                                    panel = null
                                    if (jumpToLiveEdge(playerOrNull, isLive, userRequested = true)) {
                                        externalMessage = "Jumped to live"
                                    }
                                    interaction++
                                }
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            OsdMenuRow(
                                glyph = PlayerGlyph.PIP,
                                label = "Picture in picture",
                                compact = true,
                                onClick = {
                                    panel = null
                                    enterPip()
                                }
                            )
                        }
                        OsdMenuRow(
                            glyph = PlayerGlyph.INFO,
                            label = "Info",
                            value = "Codec & bitrate",
                            compact = true,
                            onClick = { panel = OsdPanel.INFO }
                        )
                        OsdMenuRow(
                            glyph = PlayerGlyph.DECODER,
                            label = "Stats for nerds",
                            value = "Live counters",
                            compact = true,
                            onClick = { panel = OsdPanel.STATS }
                        )
                        OsdMenuRow(
                            glyph = PlayerGlyph.LOCK,
                            label = "Lock controls",
                            compact = true,
                            onClick = {
                                locked = true
                                panel = null
                                hideOsd()
                            }
                        )
                        OsdMenuRow(
                            glyph = PlayerGlyph.RELOAD,
                            label = "Reload stream",
                            compact = true,
                            onClick = {
                                pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 1_000 }
                                reconnectAttempt = 0
                                reconnectNotice = null
                                retryPlanMs = null
                                reloadToken++
                                panel = null
                                interaction++
                            }
                        )
                    }
                }
                OsdPanel.TOOLS -> {
                    StepperRow(
                        label = "Brightness",
                        value = "${(brightness * 100).toInt()}%",
                        onDecrease = { brightness = (brightness - 0.1f).coerceIn(0.3f, 1f) },
                        onIncrease = { brightness = (brightness + 0.1f).coerceIn(0.3f, 1f) }
                    )
                    StepperRow(
                        label = "Contrast",
                        value = "${(contrast * 100).toInt()}%",
                        onDecrease = { contrast = (contrast - 0.1f).coerceIn(0.6f, 1.4f) },
                        onIncrease = { contrast = (contrast + 0.1f).coerceIn(0.6f, 1.4f) }
                    )
                    StepperRow(
                        label = "Saturation",
                        value = "${(saturation * 100).toInt()}%",
                        onDecrease = { saturation = (saturation - 0.1f).coerceIn(0.5f, 1.5f) },
                        onIncrease = { saturation = (saturation + 0.1f).coerceIn(0.5f, 1.5f) }
                    )
                    SectionRow("Equalizer")
                    WinampEqPreset.AllPresets.chunked(3).forEach { presetRow ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            presetRow.forEach { preset ->
                                val index = WinampEqPreset.AllPresets.indexOf(preset)
                                Chip(
                                    label = preset.name,
                                    selected = !eqCustom && eqPreset == index,
                                    onClick = {
                                        eqPreset = index
                                        eqCustom = false
                                        eqLevels = presetLevels(preset)
                                    }
                                )
                            }
                        }
                    }
                    SectionRow(if (eqCustom) "Bands · custom" else "Bands")
                    EQ_BAND_LABELS.forEachIndexed { index, bandLabel ->
                        EqBandRow(
                            label = bandLabel,
                            level = eqLevels.getOrElse(index) { EQ_NEUTRAL_LEVEL },
                            onAdjust = { delta ->
                                eqCustom = true
                                eqLevels = EQ_BAND_LABELS.indices.map { band ->
                                    val current = eqLevels.getOrElse(band) { EQ_NEUTRAL_LEVEL }
                                    val next = if (band == index) current + delta else current
                                    next.coerceIn(0, EQ_MAX_LEVEL)
                                }
                            }
                        )
                    }
                    if (playerOrNull != null && playerOrNull !is ExoPlayer) {
                        Text(
                            "Bands and boost shape the built-in player's audio; " +
                                "VLC and MPV play the track untouched.",
                            color = Cinema.TextMuted,
                            fontSize = 10.sp
                        )
                    }
                    StepperRow(
                        label = "Volume / boost",
                        value = "${volumePercent}%",
                        onDecrease = { volumePercent = (volumePercent - 25).coerceIn(0, 200) },
                        onIncrease = { volumePercent = (volumePercent + 25).coerceIn(0, 200) }
                    )
                    Text(
                        "100% is unity gain. Below that the player output is attenuated; " +
                            "above it makeup gain lifts quiet film dialogue.",
                        color = Cinema.TextMuted,
                        fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(
                            label = "Night mode",
                            selected = nightMode,
                            onClick = { nightMode = !nightMode }
                        )
                        Chip(
                            label = "Normalize volume",
                            selected = settings.normalizeVolume,
                            onClick = { toggleVolumeNormalization() }
                        )
                        Chip(
                            label = "Reset picture & audio",
                            selected = false,
                            onClick = {
                                brightness = 1f
                                contrast = 1f
                                saturation = 1f
                                volumePercent = 100
                                nightMode = false
                                eqPreset = 0
                                eqCustom = false
                                eqLevels = presetLevels(WinampEqPreset.Cinema)
                            }
                        )
                    }
                }
                OsdPanel.TOGGLES -> {
                    Chip(
                        label = if (dropSubtitles) "Subtitles dropped" else "Drop subtitles",
                        selected = dropSubtitles,
                        onClick = { selectText(null) }
                    )
                    Chip(
                        label = "Lock touch / controls",
                        selected = locked,
                        onClick = {
                            locked = true
                            panel = null
                            hideOsd()
                        }
                    )
                    Chip(
                        label = if (gesturesEnabled) "Gestures enabled" else "Gestures overridden",
                        selected = !gesturesEnabled,
                        onClick = {
                            gesturesEnabled = !gesturesEnabled
                            interaction++
                        }
                    )
                    Text(
                        "Gestures drive tap-to-show and drag-to-seek. Locking hides every control until you hold the unlock key.",
                        color = Cinema.TextMuted,
                        fontSize = 12.sp
                    )
                }
                OsdPanel.QUALITY -> {
                    if (liveQualityChoices.isNotEmpty()) {
                        SectionRow("Live quality limit")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip(
                                label = "AUTO" + if (qualityCap == 0) "  ·  ON" else "",
                                selected = qualityCap == 0,
                                onClick = {
                                    qualityCap = 0
                                    interaction++
                                }
                            )
                            liveQualityChoices.forEach { (label, height) ->
                                Chip(
                                    label = label + if (qualityCap == height) "  ·  ON" else "",
                                    selected = qualityCap == height,
                                    onClick = {
                                        qualityCap = height
                                        interaction++
                                    }
                                )
                            }
                        }
                        Text(
                            "Caps the live stream at this rendition. ABR can still step below " +
                                "it when bandwidth drops; Auto lets it use the full ladder.",
                            color = Cinema.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    if (qualityChoices.isNotEmpty()) {
                        SectionRow(if (liveQualityChoices.isNotEmpty()) "Source quality" else "Stream quality")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            qualityChoices.forEach { (label, index) ->
                                Chip(
                                    label = label + if (label == currentQuality) "  ·  ON" else "",
                                    selected = label == currentQuality,
                                    onClick = {
                                        panel = null
                                        if (index != optionIndex) chooseOption(index, true)
                                    }
                                )
                            }
                        }
                        Text(
                            "Switches to the best playable source carrying that resolution. " +
                                "Playback resumes at the current position.",
                            color = Cinema.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                OsdPanel.TRANSPORT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransportMode.entries.forEach { mode ->
                            Chip(
                                label = mode.label,
                                selected = transportMode == mode,
                                onClick = { setTransportMode(mode) }
                            )
                        }
                    }
                    Text(
                        when (transportMode) {
                            TransportMode.AUTO ->
                                "Opens a direct connection first. Falls back to the on-device " +
                                    "proxy when the origin refuses the request or the stream will " +
                                    "not start, and remembers the answer for this host."
                            TransportMode.DIRECT ->
                                "Always asks the origin directly. The player still sends the " +
                                    "configured User-Agent and the addon's headers."
                            TransportMode.PROXY ->
                                "Always fetches through the on-device proxy, which re-sends every " +
                                    "playlist, key and segment with the configured browser profile."
                        },
                        color = Cinema.TextMuted,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Playing ${if (proxyStreamId != null) "through the proxy" else "direct"}",
                        color = Cinema.TextSecondary,
                        fontSize = 12.sp
                    )
                    if (!engineCanDirect) {
                        Text(
                            "This engine cannot fetch HTTPS streams itself, so playback stays " +
                                "on the proxy in every mode.",
                            color = Cinema.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    if (transportOrigin != null) {
                        Text(
                            "Remembered for ${transportOrigin.substringAfter("://")}: " +
                                when (originVerdict) {
                                    TransportVerdict.DIRECT -> "direct works"
                                    TransportVerdict.PROXY -> "needs the proxy"
                                    null -> "nothing yet"
                                },
                            color = Cinema.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                OsdPanel.STATS -> {
                    val snapshot = osdStats.stats
                    val videoFormat = snapshot.videoFormatHistory.lastOrNull()?.format
                    val audioFormat = snapshot.audioFormatHistory.lastOrNull()?.format
                    val width = videoFormat?.width?.takeIf { it > 0 } ?: videoPixelSize.width
                    val height = videoFormat?.height?.takeIf { it > 0 } ?: videoPixelSize.height
                    val rows: List<Pair<String, String>> = buildList {
                        add(
                            "Resolution" to if (width > 0 && height > 0) "$width × $height" else "—"
                        )
                        add(
                            "Frame rate" to (videoFormat?.frameRate?.takeIf { it > 0f }
                                ?.let { "${formatFrameRate(it)} fps" } ?: "—")
                        )
                        add(
                            "Video codec" to (listOfNotNull(
                                videoFormat?.codecs?.takeIf { it.isNotBlank() },
                                videoFormat?.sampleMimeType?.substringAfter('/')?.uppercase()
                            ).firstOrNull() ?: "—")
                        )
                        add(
                            // The rendition ABR settled on, not the mean: this
                            // and the estimate below explain every switch.
                            "Video bitrate" to (
                                videoFormat?.bitrate?.takeIf { it > 0 }
                                    ?.let { formatBitrate(it.toLong()) }
                                    ?: snapshot.meanVideoFormatBitrate.takeIf { it > 0 }
                                        ?.let { formatBitrate(it.toLong()) }
                                    ?: "—"
                                )
                        )
                        add(
                            "Bandwidth estimate" to (
                                osdStats.bandwidthBps.takeIf { it > 0 }
                                    ?.let { formatBitrate(it) }
                                    ?: snapshot.meanBandwidth.takeIf { it > 0 }
                                        ?.let { formatBitrate(it.toLong()) }
                                    ?: "—"
                                )
                        )
                        add(
                            "Dropped frames" to buildString {
                                append(snapshot.totalDroppedFrames)
                                val rate = snapshot.droppedFramesRate
                                if (rate > 0f) append(" · ${"%.1f".format(rate)}%")
                            }
                        )
                        add(
                            "Audio underruns" to buildString {
                                append(snapshot.totalAudioUnderruns)
                                val rate = snapshot.audioUnderrunRate
                                if (rate > 0f) append(" · ${"%.2f".format(rate)}/min")
                            }
                        )
                        add(
                            "Rebuffers" to buildString {
                                append(snapshot.totalRebufferCount)
                                val longest = snapshot.maxRebufferTimeMs
                                if (longest > 0) append(" · longest ${longest / 1000}s")
                            }
                        )
                        add(
                            "Buffered" to (playerOrNull
                                ?.let { formatBufferedMs(it.totalBufferedDuration) } ?: "—")
                        )
                        add("Audio" to describeAudio(audioFormat))
                        add("Decoder" to profile.decoder.name.replace('_', ' '))
                        // The mode above is a request; these are the codecs
                        // MediaCodec actually opened for this source.
                        add("Video decoder" to (osdStats.videoDecoder ?: "—"))
                        add("Audio decoder" to (osdStats.audioDecoder ?: "—"))
                        add(
                            "Engine" to describeRunningEngine(playerOrNull, nativeFallback)
                        )
                        add("Buffer" to describeBuffer(profile))
                        add("Memory cap" to describeMemoryBudget(profile))
                        add(
                            "Delivery" to when {
                                proxyStreamId != null -> buildString {
                                    append("Native proxy")
                                    when {
                                        transportMode == TransportMode.PROXY -> {}
                                        directFailed -> append(" · direct failed")
                                        originVerdict == TransportVerdict.PROXY ->
                                            append(" · remembered")
                                    }
                                }
                                transportMode == TransportMode.AUTO -> "Direct · auto"
                                else -> "Direct"
                            }
                        )
                        add("Playback" to if (isLive) "Live" else "On demand")
                        add("Source" to (current?.name ?: "—"))
                    }
                    rows.forEachIndexed { index, (label, value) ->
                        InfoRow(
                            label = label,
                            value = value,
                            focusRequester = if (index == 0) infoFirstFocus else null
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Counters come from Media3 and refresh every second while this panel is open.",
                        color = Cinema.TextMuted,
                        fontSize = 11.sp
                    )
                }
                OsdPanel.INFO -> {
                    val rows = infoRows
                    if (rows == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Cinema.Gold,
                                strokeWidth = 2.dp
                            )
                            Text(
                                "Reading stream metadata…",
                                color = Cinema.TextMuted,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        rows.forEachIndexed { index, (label, value) ->
                            InfoRow(
                                label = label,
                                value = value,
                                focusRequester = if (index == 0) infoFirstFocus else null
                            )
                        }
                        LaunchedEffect(rows) { runCatching { infoFirstFocus.requestFocus() } }
                    }
                }
            }
        }
    }

    if (showPicker) {
        SourcePicker(
            options = options,
            steps = searchSteps,
            searchInProgress = searchInProgress,
            hiddenByLimits = sourcesHiddenByLimits,
            // Nothing is loaded while the manual pick is pending, so no card
            // may claim to be the source in play.
            selectedIndex = if (awaitingPick) -1 else optionIndex,
            badges = badgeCatalog,
            onDismiss = {
                showPicker = false
                awaitingPick = false
                if (!osdVisible) wake()
            },
            // Nothing playing means this picker is the play trigger, so it can
            // offer CANCEL; mid-playback it is only a source switch.
            prePlay = current == null,
            onCancel = { cancelPrePlay() },
            onSelect = { index ->
                // Re-picking the source already playing must not restart it;
                // the first pick after the hold always has to start playback.
                val wasAwaiting = awaitingPick
                showPicker = false
                awaitingPick = false
                if (!osdVisible) wake()
                if (wasAwaiting || index != optionIndex) chooseOption(index, resume = false)
            }
        )
    }

    if (openWithOpen) {
        OpenWithDialog(
            title = headerTitleText,
            streamUrl = openWithTarget?.url ?: current?.url.orEmpty(),
            players = openWithPlayers,
            error = openWithError,
            relayed = openWithTarget?.let { relayedHandoff(it) } == true,
            onDismiss = { closeOpenWith(resume = true) },
            onLaunch = { packageName ->
                openWithTarget?.let { handOffTo(it, packageName) }
            }
        )
}
}

private val QUALITY_ORDER = listOf(
    "8K", "4K", "2160p", "1440p", "1080p", "720p", "576p", "480p", "360p", "240p"
)

/** Distinct supported video heights in a live adaptive stream, best first. */
private fun videoQualityChoices(tracks: Tracks?): List<Pair<String, Int>> {
    val heights = sortedSetOf<Int>()
    tracks?.groups.orEmpty()
        .filter { it.type == C.TRACK_TYPE_VIDEO }
        .forEach { group ->
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                val height = group.getTrackFormat(index).height
                if (height > 0) heights += height
            }
        }
    if (heights.size < 2) return emptyList()
    return heights.sortedDescending()
        .map { height -> qualityHeightLabel(height) to height }
        .distinctBy { it.first }
}

private fun qualityHeightLabel(height: Int): String = when {
    height >= 4320 -> "8K"
    height >= 2160 -> "4K"
    else -> "${height}p"
}

@Composable
private fun SectionRow(label: String) {
    Text(
        text = label.uppercase(),
        color = Cinema.TextMuted,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = Cinema.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        TvButton("–", onDecrease, style = TvButtonStyle.SECONDARY, compact = true)
        Text(value, color = Cinema.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        TvButton("+", onIncrease, style = TvButtonStyle.SECONDARY, compact = true)
    }
}

/**
 * One equalizer band: a focusable bipolar track. Left/Right on the D-pad nudges
 * the band, so the row needs no separate buttons.
 */
@Composable
private fun EqBandRow(label: String, level: Int, onAdjust: (Int) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val db = winampLevelToDb(level)
    val normalized = when {
        level >= EQ_NEUTRAL_LEVEL ->
            (level - EQ_NEUTRAL_LEVEL).toFloat() / (EQ_MAX_LEVEL - EQ_NEUTRAL_LEVEL)
        else -> (level - EQ_NEUTRAL_LEVEL).toFloat() / EQ_NEUTRAL_LEVEL
    }.coerceIn(-1f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.ControlRadius),
                focused = focused,
                base = Glass.Control,
                scale = FocusScale.ROW,
                sheen = 0.45f
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        onAdjust(-1)
                        true
                    }
                    Key.DirectionRight -> {
                        onAdjust(1)
                        true
                    }
                    else -> false
                }
            }
            .semantics { contentDescription = "$label equalizer band" }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            color = Cinema.TextPrimary,
            fontSize = 12.sp,
            modifier = Modifier.width(72.dp)
        )
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Cinema.PanelRaised)
        ) {
            val half = maxWidth / 2
            Box(
                Modifier
                    .offset(x = if (normalized >= 0f) half else half + half * normalized)
                    .width(half * abs(normalized).coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .background(if (focused) Cinema.Gold else Cinema.GoldDim)
            )
            Box(
                Modifier
                    .offset(x = half)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(Cinema.TextMuted)
            )
        }
        Text(
            text = String.format(Locale.US, "%+.1f dB", db),
            color = if (focused) Cinema.Gold else Cinema.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(64.dp)
        )
    }
}

@Composable
private fun OsdPanelDialog(
    title: String,
    onDismiss: () -> Unit,
    initialFocus: FocusRequester? = null,
    sideSheet: Boolean = false,
    content: @Composable () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    var focusSettled by remember { mutableStateOf(false) }
    LaunchedEffect(initialFocus) {
        val target = initialFocus ?: closeFocus
        // The dialog window and its buttons can take longer than one frame to
        // become focusable, so keep asking until something inside the panel
        // holds focus or the user has already placed it.
        repeat(FOCUS_ATTEMPTS) { attempt ->
            delay(if (attempt == 0) 140L else FOCUS_RETRY_MS)
            if (focusSettled) return@LaunchedEffect
            runCatching { target.requestFocus() }
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // Compose sizes the dialog window to its content height, so the scrim
        // behind the panel only covered the panel and left a dark rectangle
        // over the film. Force the window to the whole screen, drop the
        // platform dim (the scrim is ours) and make the decor transparent.
        val dialogWindow = runCatching {
            (LocalView.current.parent as? DialogWindowProvider)?.window
        }.getOrNull()
        DisposableEffect(dialogWindow) {
            dialogWindow?.let { window ->
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
            }
            onDispose { }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (sideSheet) 0.55f else 0.82f))
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                },
            contentAlignment = if (sideSheet) Alignment.CenterEnd else Alignment.Center
        ) {
            Column(
                Modifier
                    .then(
                        if (sideSheet) {
                            // Full-height right rail holding one column of compact
                            // rows, so every overflow item stays on screen without
                            // scrolling. The fraction has to be applied outside
                            // widthIn — the other order takes the fraction of the
                            // cap and the labels collapse to an ellipsis.
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(0.44f)
                                .widthIn(max = 420.dp)
                        } else {
                            Modifier
                                .widthIn(max = 780.dp)
                                .fillMaxWidth(0.8f)
                                .heightIn(max = minOf(640.dp, (LocalConfiguration.current.screenHeightDp * 0.8f).dp))
                        }
                    )
                    .glassSurface(
                        shape = if (sideSheet) {
                            RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                        } else {
                            RoundedCornerShape(CinemaDimens.CardRadius)
                        },
                        base = Glass.Sheet
                    )
                    .padding(if (sideSheet) 12.dp else 22.dp)
                    .verticalScroll(rememberScrollState())
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .onFocusChanged { if (it.hasFocus) focusSettled = true },
                verticalArrangement = Arrangement.spacedBy(if (sideSheet) 6.dp else 10.dp)
            ) {
                if (sideSheet) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            color = Cinema.TextPrimary,
                            style = CinemaType.SectionTitle,
                            modifier = Modifier.weight(1f)
                        )
                        TvButton(
                            label = "CLOSE",
                            style = TvButtonStyle.GHOST,
                            compact = true,
                            onClick = onDismiss,
                            focusRequester = closeFocus
                        )
                    }
                } else {
                    Text(title, color = Cinema.TextPrimary, style = CinemaType.SectionTitle)
                }
                content()
                if (!sideSheet) {
                    Spacer(Modifier.height(4.dp))
                    TvButton(
                        label = "CLOSE",
                        style = TvButtonStyle.GHOST,
                        onClick = onDismiss,
                        focusRequester = closeFocus
                    )
                }
            }
        }
    }
}

@Composable
private fun UnlockButton(
    focusRequester: FocusRequester,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var holding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(holding) {
        if (!holding) {
            holdProgress = 0f
            return@LaunchedEffect
        }
        val startedAt = SystemClock.elapsedRealtime()
        while (holding) {
            val progress = ((SystemClock.elapsedRealtime() - startedAt) / 1_400f).coerceIn(0f, 1f)
            holdProgress = progress
            if (progress >= 1f) {
                holding = false
                onUnlock()
                break
            }
            delay(40)
        }
    }

    Column(
        modifier = modifier
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.DirectionCenter || event.key == Key.Enter ||
                    event.key == Key.Spacebar
                ) {
                    if (event.type == KeyEventType.KeyDown) holding = true else holding = false
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        holding = true
                        tryAwaitRelease()
                        holding = false
                    }
                )
            }
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.PillRadius),
                focused = holding,
                base = Color.Black.copy(alpha = 0.55f),
                tint = if (holding) Glass.AccentWash else Color.Transparent
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIconGlyph(icon = AppIcon.LOCK, tint = Cinema.Gold, size = 20.dp)
        Text(
            text = if (holding) "HOLD TO UNLOCK…" else "HOLD OK TO UNLOCK",
            color = Cinema.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(120.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(holdProgress)
                    .height(4.dp)
                    .background(Cinema.Gold)
            )
        }
    }
}

private fun subtitleConfiguration(subtitle: AddonSubtitle, default: Boolean = false): MediaItem.SubtitleConfiguration {
    val builder = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
        .setMimeType(subtitleMimeType(subtitle.url))
        .setLanguage(subtitle.lang.ifBlank { "und" })
    if (default) builder.setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
    subtitle.label?.takeIf { it.isNotBlank() }?.let { builder.setLabel(it.take(48)) }
    return builder.build()
}

private fun subtitleMimeType(url: String): String {
    val path = url.substringBefore('?').lowercase()
    return when {
        path.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        path.endsWith(".ass") || path.endsWith(".ssa") -> "text/x-ssa"
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

private fun persistProgress(
    repository: com.streamline.cinema.data.CinemaRepository?,
    plan: PlaybackPlan,
    episodeTitle: String?,
    player: Player
) {
    val repo = repository ?: return
    val position = player.currentPosition
    val duration = player.duration
    if (position <= 0 || duration <= 0) return
    runCatching {
        repo.recordProgress(
            WatchProgress(
                playbackKey = plan.progressKey,
                itemKey = plan.itemKey,
                tmdbId = plan.tmdbId,
                type = plan.type,
                title = plan.title,
                posterUrl = plan.posterUrl,
                season = plan.season,
                episode = plan.episode,
                episodeTitle = episodeTitle,
                positionMs = position,
                durationMs = duration
            )
        )
    }
}

/**
 * A built player plus the handles needed to restyle it while it plays. Only
 * the built-in engine exposes live request headers: its data source factories
 * outlive construction, so a UA/header change reaches the next segment without
 * a codec re-init.
 */
private class BuiltPlayer(
    val player: Player,
    val liveHeaders: LiveRequestHeaders? = null
)

/** Late-bound UA/header sink for the built-in player's data sources. */
private class LiveRequestHeaders {
    @Volatile private var apply: ((String, Map<String, String>) -> Unit)? = null

    fun install(apply: (String, Map<String, String>) -> Unit) {
        this.apply = apply
    }

    fun update(userAgent: String, headers: Map<String, String>) {
        apply?.invoke(userAgent, headers)
    }
}

/**
 * Picks the engine pinned in Settings. AUTO, BUILT-IN and EXTERNAL keep the
 * built-in Media3 player (EXTERNAL hands off before this point); VLC and MPV
 * fall back to it when their native library is missing, below the API floor,
 * or when the stream needs a DRM session the native engines cannot join.
 */
private fun buildPlayer(
    context: Context,
    profile: PlaybackProfile,
    isLive: Boolean,
    drm: DrmConfig? = null,
    subtitlesDisabled: Boolean = false,
    subtitleLanguage: String? = null,
    eqState: EqState,
    gainState: GainState
): BuiltPlayer {
    // Native engines take their caches and request headers as constructor
    // arguments, which is why both sit in the profile's rebuild key for VLC
    // and MPV but not for Media3.
    val native = when (profile.engine) {
        PlaybackEngine.VLC -> nativeEngine("VLC", drm) {
            VlcEnginePlayer(
                context,
                profile.userAgent,
                profile.headers,
                profile.abr,
                isLive,
                profile.native.vlcCachingMs,
                profile.byteBudget,
                profile.bandwidthCap.bitsPerSecond.toLong(),
                profile.amlogicFix,
                profile.maxResolution.maxWidth,
                profile.maxResolution.maxHeight
            )
        }
        PlaybackEngine.MPV -> nativeEngine("MPV", drm) {
            if (MpvEnginePlayer.isSupported) {
                MpvEnginePlayer(
                    context,
                    profile.userAgent,
                    profile.headers,
                    isLive,
                    profile.native.mpvCacheSeconds,
                    profile.byteBudget,
                    profile.mpvHlsBitrate,
                    profile.amlogicFix
                )
            } else {
                null
            }
        }
        PlaybackEngine.AUTO, PlaybackEngine.BUILT_IN, PlaybackEngine.EXTERNAL -> null
    }
    return native?.let { BuiltPlayer(it) } ?: buildExoPlayer(
        context = context,
        profile = profile,
        drm = drm,
        subtitlesDisabled = subtitlesDisabled,
        subtitleLanguage = subtitleLanguage,
        eqState = eqState,
        gainState = gainState
    )
}

private inline fun nativeEngine(
    name: String,
    drm: DrmConfig?,
    build: () -> NativeEnginePlayer?
): NativeEnginePlayer? {
    if (drm != null) {
        Log.w("StreamLine:player", "$name has no DRM session · using built-in player")
        return null
    }
    return runCatching { build() }
        .onFailure {
            Log.w("StreamLine:player", "$name unavailable · using built-in player", it)
        }
        .getOrNull()
}

/**
 * Applies the user's bandwidth tier to the track selector. The cap is a hard
 * ceiling ABR may step under but never over; AUTO removes both bounds.
 */
private fun TrackSelectionParameters.Builder.applyBandwidthCap(
    cap: BandwidthCap
): TrackSelectionParameters.Builder =
    setMaxVideoBitrate(cap.bitsPerSecond.takeIf { it > 0 } ?: Integer.MAX_VALUE)

/**
 * One meter for the whole process, so the estimate survives channel changes:
 * a zap starts on the rendition the previous segment justified instead of
 * re-learning the line. The fixed 500 kbps seed replaces Media3's network-class
 * guess: on a volatile line a Wi-Fi/Ethernet default opens on a rendition the
 * first seconds cannot drain, and ABR climbs from the seed once samples land.
 * The stats panel reads this instance, which is why it is owned here rather
 * than left to the library singleton.
 */
private object PlaybackBandwidth {
    @Volatile private var meter: DefaultBandwidthMeter? = null

    fun meter(context: Context): DefaultBandwidthMeter =
        meter ?: synchronized(this) {
            meter ?: DefaultBandwidthMeter.Builder(context.applicationContext)
                .setInitialBitrateEstimate(INITIAL_BITRATE_ESTIMATE_BPS)
                .build()
                .also { meter = it }
        }

    /** Current estimate in bits/s, or 0 before the meter has one. */
    fun estimateBps(): Long = meter?.bitrateEstimate ?: 0L
}

// ABR tuning for the adaptive track selection. Ascending takes longer than
// descending so a short burst cannot ratchet quality up into a stall, and only
// 70% of the measured rate is treated as available, leaving headroom for
// bursts the meter cannot see. The retained tail means a recovering line does
// not re-download segments it just discarded.
private const val INITIAL_BITRATE_ESTIMATE_BPS = 500_000L
private const val QUALITY_INCREASE_SETTLE_MS = 15_000
private const val QUALITY_DECREASE_SETTLE_MS = 10_000
private const val RETAIN_AFTER_DISCARD_MS = 25_000
/**
 * Large drift only: skip the live edge catch-up loop for normal jitter.
 * Small drift stays with the gentle speed correction in LiveConfiguration.
 */
@Composable
private fun LiveDriftWatcher(
    player: Player?,
    isLive: Boolean,
    isPlaying: Boolean,
    lastUserSeekAt: Long,
    onJumped: () -> Unit
) {
    val jump by rememberUpdatedState(onJumped)
    val lastSeek by rememberUpdatedState(lastUserSeekAt)
    LaunchedEffect(player, isLive, isPlaying) {
        if (!isLive || !isPlaying) return@LaunchedEffect
        while (isActive) {
            delay(LIVE_DRIFT_CHECK_MS)
            if (SystemClock.elapsedRealtime() - lastSeek < LIVE_AUTO_JUMP_QUIET_MS) continue
            if (jumpToLiveEdge(player, live = true, userRequested = false)) jump()
        }
    }
}

/**
 * Explicit Jump to live, or a jump after the playhead slipped far behind the
 * window. Small drift is left to LiveConfiguration's speed correction so a
 * hitch never turns into a seek-and-rebuffer loop.
 */
internal fun jumpToLiveEdge(target: Player?, live: Boolean, userRequested: Boolean): Boolean {
    if (target == null || !live) return false
    val driftMs = (target.bufferedPosition - target.currentPosition).coerceAtLeast(0L)
    if (!shouldJumpToLive(driftMs, userRequested)) return false
    runCatching {
        if (target is NativeEnginePlayer) {
            // LibVLC/MPV cannot seek to a live edge through SimpleBasePlayer
            // (their buffered position mirrors the playhead, and the default
            // position is zero), so reopen the stream at the live edge.
            target.stop()
            target.prepare()
        } else {
            if (target.playbackState == Player.STATE_IDLE) target.prepare()
            target.seekToDefaultPosition()
        }
        target.playWhenReady = true
    }
    return true
}

private const val ADAPTIVE_BANDWIDTH_FRACTION = 0.7f

/**
 * Merges the configured UA under the addon's own headers over the browser
 * defaults. Both the initial build and every live update run through this,
 * so a restyle and a fresh build send identical headers.
 */
internal fun requestProperties(
    userAgent: String,
    headers: Map<String, String>
): Map<String, String> = BrowserMask.withDefaults(
    StreamUrls.mergeHeaders(mapOf("User-Agent" to userAgent), headers)
)

private fun buildExoPlayer(
    context: Context,
    profile: PlaybackProfile,
    drm: DrmConfig? = null,
    subtitlesDisabled: Boolean = false,
    subtitleLanguage: String? = null,
    eqState: EqState,
    gainState: GainState
): BuiltPlayer {
    CinemaRenderersFactory.logFfmpegAvailability()
    Log.i(
        "StreamLine:audio",
        "Sink plan · ${AudioAuditProbe.describeSink(context, profile.downmixStereo, profile.normalizeVolume)}"
    )

    fun dataSource(client: okhttp3.OkHttpClient): OkHttpDataSource.Factory {
        // The UA must travel as a default request property only: Media3 appends
        // the factory-level UA with addHeader() after the request properties, so
        // setUserAgent() would send two UA values and win over an addon's pipe
        // UA. Addon streams also often need the emitting page's Referer; the
        // CDN answers 403 otherwise. Merging case-insensitively keeps one UA
        // header when the addon spells it `user-agent`.
        val factory = OkHttpDataSource.Factory(client)
        // Browser defaults sit under the configured UA and the addon's own
        // headers, so a provider that binds to its app's agent keeps it while
        // a CDN that sniffs for a browser (Trace) sees the full profile.
        factory.setDefaultRequestProperties(requestProperties(profile.userAgent, profile.headers))
        return factory
    }

    // Progressive reads must stay unbounded (one response body carries the
    // whole film), while HLS/DASH segments use a bounded read timeout so a
    // stalled chunk is abandoned and retried instead of hanging the loader.
    val progressiveSource = dataSource(Http.streamingClient)
    val adaptiveSource = dataSource(Http.adaptiveClient)
    val dataSourceFactory = DefaultDataSource.Factory(context, progressiveSource)
    val adaptiveDataSourceFactory = DefaultDataSource.Factory(context, adaptiveSource)
    // Held past construction so a UA/header change applies to the next data
    // source instead of forcing a rebuild.
    val liveHeaders = LiveRequestHeaders().apply {
        install { userAgent, headers ->
            val properties = requestProperties(userAgent, headers)
            progressiveSource.setDefaultRequestProperties(properties)
            adaptiveSource.setDefaultRequestProperties(properties)
        }
    }

    // The tier picks the forward window and the rewind retention; BALANCED is
    // the pre-tier profile, so existing installs keep their tuning. The
    // high-capacity switch requests the MP4/MKV window (15 s / 50 s) and the
    // planner shortens it to what the byte budget holds.
    // The back buffer is trimmed to what the byte budget can actually retain:
    // Media3 counts both buffers against the same allocation, so a rewind pin
    // larger than the budget would starve the forward fill.
    val plan = planBuffer(profile.window, profile.byteBudget, profile.bandwidthCap.bitsPerSecond)
    val window = plan.window
    Log.i(
        "StreamLine:player",
        "Load control · ${if (profile.adaptive) "adaptive" else "progressive"} · " +
            "${window.minBufferMs}/${window.maxBufferMs} ms · " +
            "start ${window.bufferForPlaybackMs} ms · " +
            "re-buffer ${window.bufferForPlaybackAfterRebufferMs} ms · " +
            "back ${window.backBufferMs} ms"
    )
    plan.budget?.let { budget ->
        if (budget.clamped) {
            Log.i("StreamLine:player", "Byte cap · ${describeByteBudget(budget)}")
        }
        when {
            plan.windowExceedsBudget -> Log.i(
                "StreamLine:player",
                "Buffer plan · window ${seconds(profile.window.maxBufferMs)} s exceeds " +
                    "${describeByteBudget(budget)} · shortened to " +
                    "${seconds(window.maxBufferMs)} s · back buffer dropped"
            )
            plan.trimmedBackBufferMs > 0 -> Log.i(
                "StreamLine:player",
                "Buffer plan · back ${seconds(profile.window.backBufferMs)} s trimmed to " +
                    "${seconds(window.backBufferMs)} s (${describeByteBudget(budget)})"
            )
        }
    }

    val loadControlBuilder = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            window.minBufferMs,
            window.maxBufferMs,
            window.bufferForPlaybackMs,
            window.bufferForPlaybackAfterRebufferMs
        )
    profile.byteBudget?.let { budget ->
        // Seconds are not a memory bound: the same window holds four times
        // the bytes at 4K. A byte budget makes the loader stop at the RAM
        // the device actually has, and disabling time priority is what
        // makes Media3 honour it. The tier only moves the time window.
        loadControlBuilder.setTargetBufferBytes(
            budget.effectiveBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        )
    }

    val loadControl = loadControlBuilder
        // Evict media behind the playhead once it is older than the back buffer.
        // Old segments are released from memory continuously, which stops long
        // live sessions from exhausting RAM on 32-bit boxes.
        .setBackBuffer(window.backBufferMs, false)
        // Time priority lets the loader keep filling when the device is fast
        // enough; low-RAM devices switch it off so their byte budget is
        // enforced.
        .setPrioritizeTimeOverSizeThresholds(!profile.memoryBounded)
        .build()

    val renderersFactory = CinemaRenderersFactory(
        context,
        downmixStereo = profile.downmixStereo,
        normalizeVolume = profile.normalizeVolume,
        eq = eqState,
        gain = gainState
    )
        // HW is the only strict mode: no software fallback when the pinned
        // hardware decoder refuses the stream. HW+ keeps the fallback.
        .setEnableDecoderFallback(profile.decoder != DecoderType.HW)
        .setEnableAudioTrackPlaybackParams(true)
    if (profile.amlogicFix) {
        // Amlogic-class SoCs hand frames to their video pipeline through the
        // asynchronous MediaCodec API; driving the synchronous API can lose
        // frames or drop the stream outright on non-compliant samples.
        renderersFactory.forceEnableMediaCodecAsynchronousQueueing()
        Log.i("StreamLine:player", "Amlogic fix · async MediaCodec queueing + tunneling")
    }
    when (profile.decoder) {
        DecoderType.SW -> renderersFactory.setMediaCodecSelector(MediaCodecSelector.PREFER_SOFTWARE)
        // AUTO keeps Media3's own decoder ranking; HW/HW+ pin a hardware
        // decoder whenever one exists, and differ only in whether the software
        // fallback (set above) is enabled — so the two switches no longer
        // resolve to the same selector.
        DecoderType.HW, DecoderType.HW_PLUS ->
            renderersFactory.setMediaCodecSelector(hardwareFirstSelector)
        DecoderType.AUTO -> Unit
    }

    // Timeout-aware retries shared by progressive, HLS and DASH. The adaptive
    // data source's 30 s read timeout turns a stalled chunk into a retryable
    // SocketTimeoutException rather than an endless buffering spinner.
    val loadPolicy = StreamLoadErrorPolicy(profile.segmentRetries)
    val mediaSourceFactory = adaptiveSourceFactories(
        progressiveDataSource = dataSourceFactory,
        adaptiveDataSource = adaptiveDataSourceFactory,
        policy = loadPolicy
    )
    // Encrypted feeds only decode once a DRM session manager is attached; the
    // license callback (local ClearKey JSON or a Widevine/PlayReady server) is
    // built from what the addon's watch page advertised.
    if (drm != null) {
        drmSessionManager(drm, adaptiveDataSourceFactory)?.let { manager ->
            mediaSourceFactory.setDrmSessionManagerProvider { manager }
        }
    }

    // Explicit DefaultTrackSelector so ABR stays under our control: mixed
    // HLS/DASH renditions adapt across mime types and non-seamless switches,
    // and disabling ABR pins the highest supported rendition. The selection
    // factory tunes how ABR walks the ladder; the size cap goes in at
    // construction too, so the first rendition is already bounded.
    Log.i(
        "StreamLine:player",
        "Resolution cap · ${profile.maxResolution.maxWidth}×${profile.maxResolution.maxHeight}"
    )
    val trackSelector = DefaultTrackSelector(
        context,
        AdaptiveTrackSelection.Factory(
            QUALITY_INCREASE_SETTLE_MS,
            QUALITY_DECREASE_SETTLE_MS,
            RETAIN_AFTER_DISCARD_MS,
            ADAPTIVE_BANDWIDTH_FRACTION
        )
    ).apply {
        setParameters(
            buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setForceHighestSupportedBitrate(!profile.abr)
                // Only takes effect on devices whose codecs advertise
                // tunneling; elsewhere Media3 keeps the non-tunneled path.
                .setTunnelingEnabled(profile.amlogicFix)
                .applyBandwidthCap(profile.bandwidthCap)
                .setMaxVideoSize(
                    profile.maxResolution.maxWidth,
                    profile.maxResolution.maxHeight
                )
                .build()
        )
    }

    // Movie content type + audio focus: without this the player never requests
    // focus, so system alerts and other apps can duck or mute a film.
    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    val player = ExoPlayer.Builder(context, renderersFactory)
        .setMediaSourceFactory(mediaSourceFactory)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        // Owned instance rather than the library singleton so the stats panel
        // can read the estimate that ABR is actually using.
        .setBandwidthMeter(PlaybackBandwidth.meter(context))
        .setAudioAttributes(audioAttributes, true)
        .build()
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setForceHighestSupportedBitrate(!profile.abr)
        // Media3 selects the first text track by default; captions stay off
        // until the viewer asks, and the profile's language only biases which
        // track that switch lands on.
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitlesDisabled)
        .setPreferredTextLanguage(subtitleLanguage)
        .setSelectUndeterminedTextLanguage(false)
        .build()
    return BuiltPlayer(player, liveHeaders)
}

private fun audioTrackLabel(format: androidx.media3.common.Format, index: Int): String {
    val language = format.language?.let { tag ->
        runCatching { Locale.forLanguageTag(tag).displayLanguage }.getOrNull()
    }
    return listOfNotNull(
        language?.takeIf { it.isNotBlank() },
        format.label,
        if (format.channelCount > 0) "${format.channelCount} ch" else null
    ).ifEmpty { listOf("Track ${index + 1}") }.joinToString(" · ")
}

private fun textTrackLabel(format: androidx.media3.common.Format, index: Int): String {
    val language = format.language?.let { tag ->
        runCatching { Locale.forLanguageTag(tag).displayLanguage }.getOrNull()
    }
    return listOfNotNull(
        language?.takeIf { it.isNotBlank() },
        format.label,
        if (format.sampleMimeType == MimeTypes.TEXT_VTT) "WebVTT" else null
    ).ifEmpty { listOf("Subtitles ${index + 1}") }.joinToString(" · ")
}

/**
 * Re-resolves a saved pick against the track list a player instance reports.
 * Matching on the picker's own label keeps menu and reload consistent, and a
 * track that vanished in the new instance simply leaves the default in place.
 */
private fun savedTrackOverride(
    tracks: Tracks,
    trackType: Int,
    pick: SavedTrackPick
): TrackSelectionOverride? {
    val labeler = if (trackType == C.TRACK_TYPE_AUDIO) ::audioTrackLabel else ::textTrackLabel
    val match = buildTrackChoices(tracks, trackType, labeler)
        .firstOrNull { it.label == pick.label }
        ?: return null
    return TrackSelectionOverride(match.group, match.index)
}

private fun buildTrackChoices(
    tracks: Tracks?,
    trackType: Int,
    labeler: (androidx.media3.common.Format, Int) -> String
): List<TrackChoice> {
    val groups = tracks?.groups ?: return emptyList()
    return groups.filter { it.type == trackType }.flatMap { group ->
        (0 until group.length).mapNotNull { index ->
            if (!group.isTrackSupported(index)) return@mapNotNull null
            val format = group.getTrackFormat(index)
            TrackChoice(
                group = group.mediaTrackGroup,
                index = index,
                label = labeler(format, index),
                selected = group.isTrackSelected(index),
                language = format.language.orEmpty()
            )
        }
    }
}

/** Preset level for every band of the fixed ten-band curve. */
private fun presetLevels(preset: WinampEqPreset): List<Int> = EQ_BAND_HZ.map(preset::levelAt)

private fun captionStyle(index: Int): CaptionStyleCompat = when (index) {
    1 -> CaptionStyleCompat(
        android.graphics.Color.WHITE,
        0x99000000.toInt(),
        0,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        android.graphics.Color.BLACK,
        null
    )
    2 -> CaptionStyleCompat(
        android.graphics.Color.WHITE,
        android.graphics.Color.BLACK,
        0,
        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
        android.graphics.Color.BLACK,
        null
    )
    else -> CaptionStyleCompat.DEFAULT
}

private fun isAdaptiveUrl(url: String?, kind: StreamKind? = null): Boolean {
    if (kind != null) return true
    if (url.isNullOrBlank()) return false
    return StreamUrls.kindOf(url) != null
}

private fun isHlsUrl(url: String?, kind: StreamKind? = null): Boolean {
    if (kind != null) return kind == StreamKind.HLS
    if (url.isNullOrBlank()) return false
    return StreamUrls.kindOf(url) == StreamKind.HLS
}

private fun mediaFileName(url: String?, fallback: String): String {
    val segment = url?.let { runCatching { Uri.parse(it).lastPathSegment }.getOrNull() }
    val decoded = segment?.let { runCatching { Uri.decode(it) }.getOrNull() }
        ?.takeIf { it.isNotBlank() }
    return decoded ?: fallback
}

/** What the stats panel shows: the counters plus the codecs actually opened. */
internal data class OsdStats(
    val stats: PlaybackStats = PlaybackStats.EMPTY,
    val bandwidthBps: Long = 0L,
    val videoDecoder: String? = null,
    val audioDecoder: String? = null
)

/**
 * Polls only while the stats panel is on screen. Kept out of the player
 * composable because the K2 data-flow pass scales badly with the number of
 * mutable locals it has to track through that many nested lambdas.
 */
@Composable
private fun rememberOsdStats(
    panel: OsdPanel?,
    player: Player?,
    statsListener: PlaybackStatsListener,
    probe: DecoderProbe
): OsdStats {
    var value by remember { mutableStateOf(OsdStats()) }
    LaunchedEffect(panel, player, probe) {
        if (panel != OsdPanel.STATS) return@LaunchedEffect
        while (true) {
            value = OsdStats(
                stats = runCatching { statsListener.playbackStats }
                    .getOrNull() ?: PlaybackStats.EMPTY,
                bandwidthBps = PlaybackBandwidth.estimateBps(),
                videoDecoder = probe.videoDecoder,
                audioDecoder = probe.audioDecoder
            )
            delay(1_000L)
        }
    }
    return value
}


private fun queryDisplayName(context: Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

@Composable
private fun StreamSearchOverlay(
    steps: List<StreamSearchStep>,
    inProgress: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playableCount = steps.sumOf { it.found }
    val cancelFocus = remember { FocusRequester() }
    // This overlay is the first thing on screen after PLAY, so it claims the
    // remote: a stray OK must hit CANCEL, not a dock control behind it.
    LaunchedEffect(Unit) {
        delay(90)
        runCatching { cancelFocus.requestFocus() }
    }
    Box(
        modifier.background(Color.Black.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(0.8f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (inProgress) {
                    CircularProgressIndicator(
                        Modifier.size(18.dp),
                        color = Cinema.Gold,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    when {
                        inProgress -> "Searching playable sources"
                        playableCount > 0 -> "Playable sources found"
                        else -> "No playable streams"
                    },
                    color = if (!inProgress && playableCount == 0) Cinema.Offline
                    else Cinema.TextPrimary,
                    style = CinemaType.SectionTitle
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    inProgress ->
                        "Checking the catalog and every enabled addon before giving up on this title."
                    steps.isEmpty() -> "No source was provided for this title."
                    else -> "Searched ${steps.size} " +
                        "${if (steps.size == 1) "source" else "sources"} · $playableCount playable"
                },
                color = Cinema.TextSecondary,
                style = CinemaType.BodySmall
            )
            if (steps.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    steps.forEach { SourceSearchRow(it) }
                }
            }
            if (!inProgress && playableCount == 0) {
                Spacer(Modifier.height(18.dp))
                // With no episode chosen the sources are not missing — the
                // search simply had no slot to look for.
                val needsEpisode = steps.any { it.detail?.contains("episode not selected") == true }
                Text(
                    if (needsEpisode) "Pick a season and episode for this series, then try again."
                    else "Import a catalog with direct links or register a Stremio addon in Settings.",
                    color = Cinema.TextMuted,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (inProgress) "CANCEL stops the search and returns to the title."
                    else "CANCEL returns to the title without starting playback.",
                    color = Cinema.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                TvButton(
                    label = "CANCEL",
                    style = TvButtonStyle.GHOST,
                    compact = true,
                    onClick = onCancel,
                    focusRequester = cancelFocus
                )
            }
        }
    }
}

@Composable
private fun SourceSearchRow(step: StreamSearchStep, dense: Boolean = false) {
    val phaseColor = when (step.phase) {
        StreamSearchPhase.FOUND -> Cinema.Online
        StreamSearchPhase.SEARCHING -> Cinema.Gold
        StreamSearchPhase.EMPTY -> Cinema.TextMuted
        StreamSearchPhase.FAILED -> Cinema.Offline
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            if (step.phase == StreamSearchPhase.SEARCHING) {
                CircularProgressIndicator(
                    Modifier.size(if (dense) 11.dp else 13.dp),
                    color = Cinema.Gold,
                    strokeWidth = 1.6.dp
                )
            } else {
                when (step.phase) {
                    StreamSearchPhase.FOUND -> AppIconGlyph(AppIcon.CHECK, phaseColor, if (dense) 11.dp else 13.dp)
                    StreamSearchPhase.EMPTY -> Text("- ", color = phaseColor, fontSize = if (dense) 11.sp else 13.sp)
                    else -> AppIconGlyph(AppIcon.CLOSE, phaseColor, if (dense) 11.dp else 13.dp)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            step.label,
            color = Cinema.TextPrimary,
            fontSize = if (dense) 11.sp else 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Unweighted, a long addon name pushed the detail off the row.
            modifier = Modifier.weight(1.6f, fill = false)
        )
        Spacer(Modifier.width(12.dp))
        val detail = step.detail ?: when (step.phase) {
            StreamSearchPhase.SEARCHING -> "searching…"
            StreamSearchPhase.FOUND -> "${step.found} playable"
            StreamSearchPhase.EMPTY -> "no playable streams"
            StreamSearchPhase.FAILED -> "failed"
        }
        Text(
            detail,
            color = if (step.phase == StreamSearchPhase.FOUND) Cinema.TextSecondary
            else Cinema.TextMuted,
            fontSize = if (dense) 10.sp else 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SearchProgressPill(done: Int, total: Int, modifier: Modifier = Modifier) {
    Row(
        modifier
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.PillRadius),
                base = Glass.Sheet,
                sheen = 0.5f
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            Modifier.size(12.dp),
            color = Cinema.Gold,
            strokeWidth = 1.5.dp
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "SEARCHING SOURCES · $done/$total",
            color = Cinema.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

internal data class EpisodeSlot(
    val season: Int,
    val number: Int,
    val title: String?,
    val stillUrl: String? = null
)

private const val NEXT_UP_SECONDS = 8

/** How the offered next episode is timed. */
internal sealed interface NextUpCountdown {
    /** Credits offer: hand off when the playhead reaches [dueAtMs]. */
    data class Playhead(val dueAtMs: Long) : NextUpCountdown

    /** End-of-file offer: wall-clock countdown while the last frame is parked. */
    data class WallClock(val remainingMs: Long, val totalMs: Long) : NextUpCountdown
}

internal data class UpNextOffer(
    val slot: EpisodeSlot,
    val countdown: NextUpCountdown
)

@Composable
private fun NextUpCard(
    slot: EpisodeSlot,
    state: UpNextState,
    onPlayNow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .width(240.dp)
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.ControlRadius),
                base = Glass.Sheet,
                sheen = 0.6f
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2.2f)
        ) {
            PosterImage(
                url = slot.stillUrl,
                title = slot.title.orEmpty(),
                // The card already names the episode, so the still stays silent.
                description = null,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.10f),
                            1f to Color.Black.copy(alpha = 0.66f)
                        )
                    )
            )
            Text(
                "UP NEXT",
                color = Cinema.Gold,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(CinemaDimens.PillRadius))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .semantics { contentDescription = "Dismiss next episode" }
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                AppIconGlyph(icon = AppIcon.CLOSE, tint = Color.White, size = 13.dp)
            }
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                "S${slot.season} E${slot.number}",
                color = Cinema.Gold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                slot.title?.takeIf { it.isNotBlank() } ?: "Next episode",
                color = Cinema.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Playing next in ${state.remainingSeconds}s",
                color = Cinema.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(state.progress)
                        .height(3.dp)
                        .background(Cinema.Gold)
                )
            }
            Spacer(Modifier.height(10.dp))
            TvButton(
                label = "PLAY NOW",
                icon = AppIcon.PLAY,
                style = TvButtonStyle.PRIMARY,
                compact = true,
                onClick = onPlayNow
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "◀ ▶ or BACK to dismiss",
                color = Cinema.TextMuted,
                fontSize = 9.sp
            )
        }
    }
}

/**
 * Shown after a return from an external player. The app paused at [atMs] and
 * cannot know how far the other player got, so it names that spot and lets the
 * viewer continue there or start over. OK continues; BACK stays paused.
 */
@Composable
private fun ResumeCard(
    atMs: Long,
    onContinue: () -> Unit,
    onStartOver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clock = formatTime(atMs)
    Column(
        modifier
            .width(260.dp)
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.ControlRadius),
                base = Glass.Sheet,
                sheen = 0.6f
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            "BACK IN THE APP PLAYER",
            color = Cinema.Gold,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "Paused at $clock",
            color = Cinema.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "The other player may have played further.",
            color = Cinema.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(10.dp))
        TvButton(
            label = "CONTINUE AT $clock",
            icon = AppIcon.PLAY,
            style = TvButtonStyle.PRIMARY,
            compact = true,
            onClick = onContinue
        )
        Spacer(Modifier.height(4.dp))
        TvButton(
            label = "START OVER",
            icon = AppIcon.REPLAY,
            style = TvButtonStyle.SECONDARY,
            compact = true,
            onClick = onStartOver
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "OK to continue · BACK to stay paused",
            color = Cinema.TextMuted,
            fontSize = 9.sp
        )
    }
}

/**
 * Credits window for episodes the database has no marker for. A standard
 * 20–40 minute episode cuts to credits inside its last minute to ninety
 * seconds, so the offer starts there; shorter serials get a shorter window
 * and anything near a feature length keeps the widest one.
 */
private fun fallbackCreditsStartMs(durationMs: Long): Long? = when {
    durationMs >= 40 * 60_000L -> durationMs - 90_000L
    durationMs >= 20 * 60_000L -> durationMs - 75_000L
    durationMs >= 10 * 60_000L -> durationMs - 60_000L
    else -> null
}

/**
 * Caption language the viewer prefers for a title. Captions themselves still
 * start off; this only decides which track the first manual "on" lands on.
 */
private fun preferredSubtitleLanguage(profile: CinemaProfile): String? =
    when (val code = profile.subtitleLanguage) {
        "" -> null
        "auto" -> profile.audioLanguage.ifBlank { null }
        else -> code
    }

private fun trackOverride(tracks: Tracks, type: Int, languageCode: String): TrackSelectionOverride? {
    if (languageCode.isBlank()) return null
    val wanted = languageCode.lowercase()
    tracks.groups.filter { it.type == type }.forEach { group ->
        for (index in 0 until group.length) {
            if (!group.isTrackSupported(index)) continue
            val language = group.getTrackFormat(index).language?.lowercase() ?: continue
            if (language == wanted || language.substringBefore('-') == wanted) {
                return TrackSelectionOverride(group.mediaTrackGroup, index)
            }
        }
    }
    return null
}

/** Preferred subtitle track: the profile's language, then English, then any. */
private fun preferredTextOverride(tracks: Tracks, languageCode: String?): TrackSelectionOverride? {
    val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    fun pick(matches: (String?) -> Boolean): TrackSelectionOverride? {
        groups.forEach { group ->
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                if (matches(group.getTrackFormat(index).language)) {
                    return TrackSelectionOverride(group.mediaTrackGroup, index)
                }
            }
        }
        return null
    }
    return pick { language ->
        languageCode != null && language?.startsWith(languageCode, ignoreCase = true) == true
    } ?: pick { language -> language?.startsWith("en", ignoreCase = true) == true }
        ?: pick { true }
}

private fun buildEpisodeSlots(item: CatalogItem): List<EpisodeSlot> =
    item.seasons
        .sortedBy { it.number }
        .flatMap { season ->
            season.episodes.sortedBy { it.number }.map { episode ->
                EpisodeSlot(
                    season = season.number,
                    number = episode.number,
                    title = episode.title.takeIf { it.isNotBlank() },
                    stillUrl = episode.stillUrl
                )
            }
        }

private suspend fun loadStreamInfo(
    item: CatalogItem?,
    season: Int,
    episode: Int,
    episodeTitle: String?,
    source: PlaybackOption?,
    fileName: String,
    durationMs: Long,
    tracks: Tracks?,
    audioAudit: AudioAudit?,
    decoder: DecoderType,
    abr: Boolean
): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    rows += "Title" to (item?.title ?: fileName)
    if (item != null && item.isSeries) {
        val label = buildString {
            append("S").append(season).append(" E").append(episode)
            episodeTitle?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
        }
        rows += "Episode" to label
    }
    val video = firstFormat(tracks, C.TRACK_TYPE_VIDEO)
    val audio = firstFormat(tracks, C.TRACK_TYPE_AUDIO)
    rows += "Video" to describeVideo(video, durationMs)
    rows += "Audio" to describeAudio(audio)
    audioAudit?.let { audit ->
        rows += "Audio path" to audit.summary
        audit.warning?.let { warning -> rows += "Audio warning" to warning }
    }
    rows += "Duration" to if (durationMs > 0) formatTime(durationMs) else "Live / unknown"
    rows += "Decoder" to decoder.label
    rows += "Adaptive" to if (abr) "ABR enabled" else "Fixed quality"
    rows += "Source" to (source?.name ?: "Direct link")
    rows += "File" to fileName

    val url = source?.url
    if (!url.isNullOrBlank() && url.startsWith("http")) {
        rows += "URL" to (if (url.length > 76) url.take(76) + "…" else url)
        val contentLength = withTimeoutOrNull(2_500L) {
            runCatching {
                // A HEAD reply carries no body; awaitText still closes it on the
                // OkHttp thread when the 2.5 s bound gives up on the call.
                Http.client.awaitText(Request.Builder().url(url).head().build(), maxBytes = 0)
                    .header("Content-Length")?.toLongOrNull()
            }.getOrNull()
        }
        contentLength?.takeIf { it > 0 }?.let { rows += "Size" to formatBytes(it) }
    }
    return rows
}

private fun firstFormat(tracks: Tracks?, type: Int): Format? {
    val group = tracks?.groups?.firstOrNull { group ->
        group.type == type && (0 until group.length).any { group.isTrackSupported(it) }
    } ?: return null
    val index = (0 until group.length).firstOrNull { group.isTrackSupported(it) } ?: return null
    return group.getTrackFormat(index)
}

private fun describeVideo(format: Format?, durationMs: Long): String {
    if (format == null) return "Not reported yet"
    val parts = mutableListOf<String>()
    if (format.width > 0 && format.height > 0) {
        parts += "${format.width}×${format.height}"
    }
    format.frameRate?.takeIf { it > 0f }?.let { parts += "${it.toInt()} fps" }
    format.sampleMimeType?.substringAfter('/')?.let { parts += it.uppercase() }
    format.codecs?.takeIf { it.isNotBlank() }?.let { parts += it }
    if (format.bitrate > 0) {
        parts += "${format.bitrate / 1_000} kbps"
    } else if (durationMs > 0 && format.bitrate <= 0) {
        parts += "bitrate n/a"
    }
    format.colorInfo?.let { color ->
        color.colorSpace?.let { parts += colorSpaceName(it) }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Not reported yet"
}

private fun colorSpaceName(space: Int): String = when (space) {
    C.COLOR_SPACE_BT2020 -> "BT.2020"
    C.COLOR_SPACE_BT709 -> "BT.709"
    C.COLOR_SPACE_BT601 -> "BT.601"
    else -> "Rec. $space"
}

private fun describeAudio(format: Format?): String {
    if (format == null) return "Not reported yet"
    val parts = mutableListOf<String>()
    format.language?.takeIf { it.isNotBlank() }?.let { tag ->
        parts += runCatching { Locale.forLanguageTag(tag).displayLanguage }.getOrNull()?.takeIf { it.isNotBlank() } ?: tag
    }
    format.label?.takeIf { it.isNotBlank() }?.let { parts += it }
    if (format.channelCount > 0) parts += "${format.channelCount} ch"
    format.sampleMimeType?.substringAfter('/')?.let { parts += it.uppercase() }
    format.codecs?.takeIf { it.isNotBlank() }?.let { parts += it }
    if (format.bitrate > 0) parts += "${format.bitrate / 1_000} kbps"
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Not reported yet"
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1_024) return "$bytes B"
    val kb = bytes / 1_024.0
    if (kb < 1_024) return "%.1f KB".format(kb)
    val mb = kb / 1_024.0
    if (mb < 1_024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1_024.0)
}

private fun formatBitrate(bitsPerSecond: Long): String {
    if (bitsPerSecond <= 0) return "—"
    if (bitsPerSecond >= 1_000_000) {
        return "%.2f Mbps".format(bitsPerSecond / 1_000_000.0)
    }
    return "${bitsPerSecond / 1_000} kbps"
}

private fun formatKbps(bitsPerSecond: Long): String =
    if (bitsPerSecond <= 0) "— kbps" else "${bitsPerSecond / 1_000} kbps"

private fun formatFrameRate(fps: Float): String =
    if (fps >= 10f) "%.0f".format(fps) else "%.2f".format(fps)

private fun formatBufferedMs(ms: Long): String {
    if (ms <= 0) return "—"
    return if (ms >= 1_000) "%.1f s".format(ms / 1_000.0) else "$ms ms"
}

/** The engine actually running, which differs from the pick after a fallback. */
private fun describeRunningEngine(player: Player?, fellBack: Boolean): String = when {
    player is VlcEnginePlayer -> "VLC"
    player is MpvEnginePlayer -> "MPV"
    fellBack -> "Built-in · fallback"
    else -> "Built-in"
}

/**
 * Launch proof for a hand-off, kept outside Compose state so the lifecycle
 * observer reads the true values at the moment of the event instead of the
 * ones from the last recomposition. A pause or stop counts only when it follows
 * [arm], which runs before `startActivity`.
 */
internal class HandoffProof {
    var armedAtMs = 0L
    var inFlight = false
    var leftForeground = false
    // Bumped by every launch. A timer from an older launch sees a different
    // number and stops, so two players can never start from one hand-off.
    var generation = 0
    var retrying = false

    fun arm(atMs: Long) {
        armedAtMs = atMs
        inFlight = true
        leftForeground = false
        generation += 1
    }

    fun leaveForeground(atMs: Long) {
        if (inFlight && atMs >= armedAtMs) leftForeground = true
    }

    fun settle() {
        inFlight = false
        leftForeground = false
    }
}

private fun Player.asWatchdogPlayer(): WatchdogPlayer = object : WatchdogPlayer {
    override val playbackState: Int get() = this@asWatchdogPlayer.playbackState
    override val hasError: Boolean get() = playerError != null
    override val playWhenReady: Boolean get() = this@asWatchdogPlayer.playWhenReady
    override val suppressionReason: Int get() = playbackSuppressionReason
    override val currentPosition: Long get() = this@asWatchdogPlayer.currentPosition
    override val bufferedPosition: Long get() = this@asWatchdogPlayer.bufferedPosition
}
