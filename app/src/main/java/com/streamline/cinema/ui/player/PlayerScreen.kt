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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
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
import com.streamline.cinema.data.PipedHeaderClients
import com.streamline.cinema.data.parsePipedMediaUrl
import com.streamline.cinema.data.PlaybackPlan
import com.streamline.cinema.data.PlayerUaPreset
import com.streamline.cinema.data.RelayService
import com.streamline.cinema.data.SeriesEpisodeTarget
import com.streamline.cinema.data.PlaybackTelemetry
import com.streamline.cinema.data.SessionUrlMemory
import com.streamline.cinema.data.SkipKind
import com.streamline.cinema.data.SkipSegments
import com.streamline.cinema.data.SourceResolution
import com.streamline.cinema.data.StreamBadgeCatalog
import com.streamline.cinema.data.StreamKind
import com.streamline.cinema.data.StreamMeta
import com.streamline.cinema.data.StreamQualityPreset
import com.streamline.cinema.data.StreamSearchEvent
import com.streamline.cinema.data.StreamSearchPhase
import com.streamline.cinema.data.StreamSearchStep
import com.streamline.cinema.data.StreamUrls
import com.streamline.cinema.data.StremioAddons
import com.streamline.cinema.data.SubtitleHandler
import com.streamline.cinema.data.SubtitleLanguages
import com.streamline.cinema.data.SubtitleUriRegistry
import com.streamline.cinema.data.SubtitleUris
import com.streamline.cinema.data.TransportVerdict
import com.streamline.cinema.data.WatchProgress
import com.streamline.cinema.data.awaitText
import com.streamline.cinema.data.rankSources
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.AppIconGlyph
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.PosterImage
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.formatRuntime
import com.streamline.cinema.ui.glassSurface
import com.streamline.cinema.ui.isActivateKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.util.Locale
import kotlin.math.abs

private enum class AspectMode(
    val label: String,
    val resizeMode: Int,
    val ratio: Float? = null
) {
    ORIGINAL("Original", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    STRETCH("Fill", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    CROP("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    R16_9("16:9", AspectRatioFrameLayout.RESIZE_MODE_FILL, 16f / 9f)
}

/** Aspect ratios offered by the overflow cycle: Fit, Fill, Zoom, 16:9. */
private val AspectCycle = listOf(
    AspectMode.FIT, AspectMode.STRETCH, AspectMode.CROP, AspectMode.R16_9
)

private enum class OsdPanel { SUBTITLES, TOOLS, QUALITY, TRANSPORT, INFO, STATS, NETWORK }

private enum class OsdFocus { PLAY, TIMELINE, SKIP, BACK, MORE, CHANNELS }

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val ENGINE_CHOICES = listOf(
    PlaybackEngine.AUTO, PlaybackEngine.BUILT_IN, PlaybackEngine.VLC, PlaybackEngine.MPV
)
private val NextUpScrimBrush = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.10f),
    1f to Color.Black.copy(alpha = 0.66f)
)
private val OsdPillShape = RoundedCornerShape(CinemaDimens.PillRadius)
private val OsdControlShape = RoundedCornerShape(CinemaDimens.ControlRadius)
private val OsdCardShape = RoundedCornerShape(CinemaDimens.CardRadius)
private val OsdSliderShape = RoundedCornerShape(CinemaDimens.RowRadius)
private val OsdTrackShape = RoundedCornerShape(CinemaDimens.RowRadius)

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
// How often the live channel and its playhead are saved while it plays.
private const val LIVE_CONTINUE_SAVE_INTERVAL_MS = 10_000L
// How long a source health check may take before the link is treated as dead.
private const val SOURCE_HEALTH_TIMEOUT_MS = 5_000L

// The three settings the load control is built from. They reach the player
// only once the selection has settled, so one pick costs one rebuild.
private data class BufferSelection(
    val tier: BufferTier,
    val lowLatency: Boolean,
    val highCapacity: Boolean
)

private data class TrackChoice(
    val group: TrackGroup,
    val index: Int,
    val label: String,
    val selected: Boolean,
    val language: String = ""
)

/**
 * One audio track found in a single (possibly multi-audio) stream. Discovered
 * from [Player.currentTracks] so every supported audio rendition is listed,
 * even when the engine exposes them as tracks of one group.
 */
data class AudioTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val trackGroup: Tracks.Group,
    val format: Format,
    val label: String,
    val language: String?,
    val isSelected: Boolean
)

fun extractAudioTracks(player: Player): List<AudioTrackOption> {
    val audioGroups = player.currentTracks.groups
        .mapIndexedNotNull { index, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) index to group else null
        }

    return audioGroups.flatMap { (groupIndex, group) ->
        (0 until group.length).mapNotNull { trackIndex ->
            if (!group.isTrackSupported(trackIndex)) return@mapNotNull null
            val format = group.getTrackFormat(trackIndex)
            val lang = format.language?.lowercase()
            val baseName = when {
                lang?.startsWith("en") == true -> "English"
                lang?.startsWith("es") == true -> "Spanish"
                !format.label.isNullOrBlank() -> format.label
                !lang.isNullOrBlank() -> lang.uppercase()
                else -> "Track ${trackIndex + 1}"
            }
            val channels = if (format.channelCount > 2) " (${format.channelCount}ch)" else ""
            AudioTrackOption(
                groupIndex = groupIndex,
                trackIndex = trackIndex,
                trackGroup = group,
                format = format,
                label = "$baseName$channels",
                language = lang,
                isSelected = group.isTrackSelected(trackIndex)
            )
        }
    }
}

/**
 * A viewer's explicit track pick, kept independent of the player instance.
 * [TrackChoice] holds a [TrackGroup] from one player's snapshot; a rebuild
 * parses fresh groups, so the pick is re-resolved by its label instead.
 */
private data class SavedTrackPick(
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
    val subtitleOffsets = app?.container?.subtitleOffsets
    val settings by (settingsStore?.settings
        ?: error("StreamLine container unavailable")).collectAsState()
    val badgeCatalog by (app?.container?.badges?.catalog ?: emptyFlow())
        .collectAsState(StreamBadgeCatalog.EMPTY)
    // The player only ever runs inside the active profile's session, so the
    // language defaults are read once rather than observed.
    val activeProfile = app?.container?.profileStore?.active?.value ?: CinemaProfile.default()
    val itemKey = item?.key
    DisposableEffect(Unit) {
        onDispose { SubtitleUriRegistry.clearAll() }
    }

    // A series launched without episode context starts at its first real slot.
    // Blindly falling back to S1E1 is what made the player search (and play) an
    // episode the viewer was not on; with no slot at all, 0/0 means "not chosen".
    val firstEpisodeSlot = remember(itemKey) {
        item?.takeIf { it.isSeries }?.let(::buildEpisodeSlots)?.firstOrNull()
    }
    val firstSeasonNumber = remember(itemKey) {
        item?.takeIf { it.isSeries }?.seasons
            ?.sortedBy { it.number }
            ?.firstOrNull { it.number > 0 }
            ?.number
    }
    var activeSeason by remember(itemKey) {
        mutableIntStateOf(
            season ?: firstEpisodeSlot?.season ?: firstSeasonNumber ?: 0
        )
    }
    var activeEpisode by remember(itemKey) {
        mutableIntStateOf(episode ?: firstEpisodeSlot?.number ?: 0)
    }
    var activeEpisodeTitle by remember(itemKey) {
        // Name the episode we actually start on, never a different slot's title.
        mutableStateOf(
            episodeTitle ?: item?.takeIf { it.isSeries }?.seasons
                ?.firstOrNull { it.number == activeSeason }
                ?.episodes
                ?.firstOrNull { it.number == activeEpisode }
                ?.title
        )
    }

    val plan: PlaybackPlan? = remember(itemKey, activeSeason, activeEpisode, activeEpisodeTitle, directUrl) {
        if (directUrl != null || item == null || repository == null) null
        else repository.playbackPlan(item, activeSeason, activeEpisode, activeEpisodeTitle)
    }
    // The composition-disposal and lifecycle observers are keyed on the player
    // instance, so read the current plan and title through these holders.
    val progressPlan = rememberUpdatedState(plan)
    val progressEpisodeTitle = rememberUpdatedState(activeEpisodeTitle)
    val progressSaveThrottle = remember(itemKey) { ProgressSaveThrottle() }
    val isLive = channels.isNotEmpty()
    // Only searched VOD streams can be picked: a live tune and a direct URL
    // already carry their single source.
    val manualSourcePick =
        !settings.autoPlaySearchedStream && !isLive && item != null && directUrl == null
    var liveIndex by remember(channels) {
        mutableIntStateOf(channelIndex.takeIf { it in channels.indices } ?: 0)
    }
    // Number-entry zapping: digits typed on a remote accumulate here and tune
    // to that channel after a short pause or on Enter.
    var numberBuffer by remember(channels) { mutableStateOf("") }
    var numberBufferJob by remember(channels) { mutableStateOf<Job?>(null) }
    val numberScope = rememberCoroutineScope()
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
    }
    var tunedIndex by remember(channels) {
        mutableIntStateOf(if (isLive && directUrl != null) liveIndex else -1)
    }
    var channelResolving by remember { mutableStateOf(false) }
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
    var addonOptions by remember(itemKey, activeSeason, activeEpisode, directUrl) {
        mutableStateOf<List<PlaybackOption>>(emptyList())
    }
    var searchSteps by remember(itemKey, activeSeason, activeEpisode, directUrl) {
        mutableStateOf<List<StreamSearchStep>>(emptyList())
    }
    var searchInProgress by remember(itemKey, activeSeason, activeEpisode, directUrl) {
        mutableStateOf(false)
    }
    var searchCompleted by remember(itemKey, activeSeason, activeEpisode, directUrl) {
        mutableStateOf(false)
    }
    val addonsEnabled = settings.addons.any { it.enabled }
    LaunchedEffect(itemKey, activeSeason, activeEpisode, directUrl, addonsEnabled) {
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
    // A base source that survives the quality limit is another playable source,
    // so the size-cap fallback stays off when one exists.
    val playableBaseOptions: List<PlaybackOption> = remember(baseOptions, settings.qualityLimit) {
        excludeHighQualitySources(baseOptions, settings.qualityLimit)
    }
    val addonSources: List<PlaybackOption> = remember(
        addonOptions, preferredSourceLanguage, settings.sourceSizeLimit, playableBaseOptions
    ) {
        // The size cap covers addon VOD sources only; baseOptions skip it.
        excludeOversizedSources(
            rankSources(addonOptions, preferredSourceLanguage),
            settings.sourceSizeLimit,
            fallbackWhenEmpty = playableBaseOptions.isEmpty()
        )
    }
    val offeredOptions: List<PlaybackOption> = remember(baseOptions, addonSources) {
        baseOptions + addonSources
    }
    val options: List<PlaybackOption> = remember(offeredOptions, settings.qualityLimit) {
        excludeHighQualitySources(offeredOptions, settings.qualityLimit)
    }
    val sourcesHiddenByLimits = baseOptions.size + addonOptions.size - options.size

    var optionIndex by remember { mutableIntStateOf(0) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var showPicker by remember { mutableStateOf(false) }
    // In manual mode the player holds no source until the search ends and the
    // viewer picks one, so nothing starts underneath the picker.
    var awaitingPick by remember(itemKey, directUrl, activeSeason, activeEpisode) {
        mutableStateOf(manualSourcePick)
    }
    // Dismissing the picker releases the source it was holding back, so a
    // cancellation cannot just clear [awaitingPick]: it latches here and the
    // screen leaves instead of starting the best source.
    var cancelled by remember(itemKey, directUrl, activeSeason, activeEpisode) {
        mutableStateOf(false)
    }
    // The activity close waits one frame after a dialog or picker is removed so
    // the window can detach cleanly before the activity finishes.
    var exitRequested by remember { mutableStateOf(false) }
    LaunchedEffect(manualSourcePick, awaitingPick, searchInProgress, searchCompleted, options, cancelled) {
        if (!manualSourcePick || !awaitingPick || cancelled) return@LaunchedEffect
        if (searchInProgress || !searchCompleted || options.isEmpty()) return@LaunchedEffect
        showPicker = true
    }
    var externalMessage by remember { mutableStateOf<String?>(null) }
    var autoHandoff by remember { mutableStateOf(false) }
    // Hand-off window. The local player is paused, never torn down, while this
    // is open, and a launched app never closes it either: returning from that
    // app resumes the same instance. The window only tracks whether a target
    // has been picked so the OSD can say where the stream went.
    var openWithOpen by remember { mutableStateOf(false) }
    var openWithPlayers by remember { mutableStateOf<List<ExternalPlayerInfo>>(emptyList()) }
    var openWithError by remember { mutableStateOf<String?>(null) }
    var openWithTarget by remember { mutableStateOf<PlaybackOption?>(null) }
    var handoffLabel by remember { mutableStateOf<String?>(null) }
    var resumeAfterOpenWith by remember { mutableStateOf(false) }
    // The chain the launch walks when a player does not come to the front: the
    // pick first, then every other installed player, then the system chooser.
    var handoffQueue by remember { mutableStateOf<List<String?>>(emptyList()) }
    var handoffStep by remember { mutableIntStateOf(0) }
    var handoffTarget by remember { mutableStateOf<PlaybackOption?>(null) }
    // Plain fields, not Compose state: the lifecycle observer must see the very
    // first pause that follows startActivity, before a recomposition delivers
    // the new label.
    val handoffProof = remember { HandoffProof() }
    // Saved spot offered after a return from an external player. Null means no
    // card is open; the player stays paused until the viewer picks an action.
    var resumeOfferAtMs by remember { mutableStateOf<Long?>(null) }

    val osd = remember { PlayerOsdState(isLive) }
    var interaction by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf<OsdPanel?>(null) }
    var showEpgInfo by remember { mutableStateOf(false) }
    var overflowConfirm by remember { mutableStateOf<(() -> Unit)?>(null) }
    var overflowConfirmText by remember { mutableStateOf("") }
    var channelSidebarOpen by remember { mutableStateOf(false) }
    var channelSidebarOpenToken by remember { mutableStateOf(0) }
    var osdFocusTarget by remember { mutableStateOf(OsdFocus.PLAY) }
    var osdFocusTick by remember { mutableIntStateOf(0) }
    // Focus zone currently holding the remote: top bar, transport or bottom bar.
    var osdZone by remember { mutableStateOf<OsdZone?>(null) }

    fun hideOsd() {
        osd.visible = false
        osd.isOverflowOpen = false
        osdZone = null
    }

    fun lockControls() {
        osd.locked = true
        panel = null
        hideOsd()
    }

    var decoderMode by remember { mutableStateOf(settings.decoderType) }
    var aspectMode by remember { mutableStateOf(AspectMode.FIT) }
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }
    // Media3 reports position 0 once a fatal error drops the player to IDLE, so
    // the playhead is mirrored while it runs; failover, reloads and player
    // rebuilds resume from here instead of restarting the title.
    var lastKnownPositionMs by remember(itemKey, directUrl, activeSeason, activeEpisode) {
        mutableLongStateOf(0L)
    }
    // Resume / start-over choice made in the app shell. It wins over the plan's
    // own resume point and is consumed once so reloads do not jump again.
    var startOverrideMs by remember(itemKey, directUrl) { mutableStateOf(startPositionOverrideMs) }
    var startOverrideApplied by remember(itemKey, directUrl) { mutableStateOf(false) }
    var lastLiveContinueSaveAt by remember { mutableLongStateOf(0L) }

    var brightness by remember { mutableFloatStateOf(1f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var volumePercent by remember { mutableIntStateOf(100) }
    var nightMode by remember { mutableStateOf(false) }
    var eqPreset by remember { mutableIntStateOf(0) }
    // Ten fixed bands in the 0–63 preset scale. Loading a preset rewrites the
    // list; nudging a band marks the curve custom.
    var eqLevels by remember { mutableStateOf(presetLevels(WinampEqPreset.AllPresets.first())) }
    var eqCustom by remember { mutableStateOf(false) }
    // The audio sink reads these snapshots on every buffer, so tone and boost
    // edits never re-create an effect, a player, or an audio session.
    val eqState = remember { EqState() }
    val gainState = remember { GainState() }
    // The player starts with the text track type disabled, then onTracksChanged
    // auto-selects the track matching the profile or device language. A viewer
    // choice (Off, a track, a file or addon subtitles) sets the explicit flag so
    // auto-selection never turns captions back on behind their back.
    var dropSubtitles by remember { mutableStateOf(true) }
    var subtitleChoiceExplicit by remember { mutableStateOf(false) }
    val deviceSubtitleLanguages = remember {
        val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val list = android.os.LocaleList.getDefault()
            List(list.size()) { list[it] }
        } else {
            listOf(Locale.getDefault())
        }
        deviceLanguageCodes(locales)
    }
    val preferredSubtitleLanguages = remember(
        activeProfile.subtitleLanguage,
        activeProfile.audioLanguage,
        deviceSubtitleLanguages
    ) {
        subtitleLanguageCandidates(
            activeProfile.subtitleLanguage,
            activeProfile.audioLanguage,
            deviceSubtitleLanguages
        )
    }
    val subtitleOnLanguages = remember(
        activeProfile.subtitleLanguage,
        activeProfile.audioLanguage,
        deviceSubtitleLanguages
    ) {
        subtitleOnLanguageCandidates(
            activeProfile.subtitleLanguage,
            activeProfile.audioLanguage,
            deviceSubtitleLanguages
        )
    }
    var gesturesEnabled by remember { mutableStateOf(true) }
    var subtitleScale by remember { mutableFloatStateOf(settings.subtitleScale) }
    var subtitleBackground by remember { mutableIntStateOf(settings.subtitleBackdrop) }

    fun setSubtitleScale(value: Float) {
        subtitleScale = value
        settingsStore?.update { it.copy(subtitleScale = value) }
    }

    fun setSubtitleBackdrop(value: Int) {
        subtitleBackground = value
        settingsStore?.update { it.copy(subtitleBackdrop = value) }
    }

    var externalSubtitleUri by remember { mutableStateOf<Uri?>(null) }
    var externalSubtitleName by remember { mutableStateOf<String?>(null) }
    var externalSubtitleMime by remember { mutableStateOf(MimeTypes.APPLICATION_SUBRIP) }

    var addonSubtitles by remember(itemKey, activeSeason, activeEpisode) {
        mutableStateOf<List<AddonSubtitle>>(emptyList())
    }

    LaunchedEffect(itemKey, activeSeason, activeEpisode, preferredSubtitleLanguages) {
        val target = item
        val repo = repository
        // The built-in subtitle addon serves a fresh install too, so this no
        // longer depends on the viewer having added one.
        if (directUrl != null || target == null || repo == null) {
            addonSubtitles = emptyList()
            return@LaunchedEffect
        }
        addonSubtitles = withTimeoutOrNull(6_000L) {
            runCatching {
                repo.addonSubtitles(target, activeSeason, activeEpisode, preferredSubtitleLanguages)
            }.getOrDefault(emptyList())
        }.orEmpty()
    }

    // Holding the source back keeps the engine from starting the first result
    // while the manual picker is open; a dismiss lifts the hold below.
    val current = if (awaitingPick || cancelled) null else options.getOrNull(optionIndex)
    var tracks by remember { mutableStateOf<Tracks?>(null) }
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
    val videoTracks = remember(tracks) { videoTrackOptions(tracks) }
    val activeVideoTrack = videoTracks.firstOrNull { it.selected }
    // The OSD Quality pill choice is a user setting: it survives source changes,
    // live zaps and app restarts instead of resetting to AUTO on every URL.
    val savedQualityPreset = settings.streamQualityPreset
    var onlineSubtitlesOn by remember(current?.url, itemKey) { mutableStateOf(false) }
    // ON · auto is a standing request: a live tune (or a zap on the retained
    // engine) can publish its text groups after the viewer pressed it, and a
    // one-shot press would otherwise do nothing until they opened the panel
    // again. Armed requests are bound to the first suitable track.
    var autoCaptionsArmed by remember(current?.url, itemKey) { mutableStateOf(false) }
    // Which addon track the reload should mark as default; null means the
    // first preferred-language entry of the fetched list.
    var preferredAddonSubtitle by remember(current?.url, itemKey) { mutableStateOf<String?>(null) }

    val title = when {
        isLive -> channels.getOrNull(liveIndex)?.name ?: fallbackTitle
        else -> plan?.title ?: item?.title ?: fallbackTitle
    }

    var failedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var failoverNote by remember { mutableStateOf<String?>(null) }
    // URL that already passed the pre-playback health check this session.
    var healthPassedUrl by remember { mutableStateOf<String?>(null) }

    val playbackUrl = current?.url
    // Applies to the current source only; Live always plays at 1x.
    var playbackSpeed by remember(playbackUrl, isLive) { mutableFloatStateOf(1f) }
    val fileName = remember(playbackUrl, title) { mediaFileName(playbackUrl, title) }

    val episodeSlots = remember(item) { item?.let(::buildEpisodeSlots).orEmpty() }
    val slotIndex = episodeSlots.indexOfFirst { it.season == activeSeason && it.number == activeEpisode }
    val previousSlot = episodeSlots.getOrNull(slotIndex - 1).takeIf { slotIndex > 0 }
    val nextSlot = episodeSlots.getOrNull(slotIndex + 1).takeIf { slotIndex >= 0 }
    val nextSlotLatest = rememberUpdatedState(nextSlot)

    // End-of-episode hand-off: a short, cancellable countdown instead of an
    // abrupt cut, so nobody gets yanked into the next episode unprepared. One
    // offer holds both the slot and the countdown mode (playhead or wall clock).
    var nextUpOffer by remember { mutableStateOf<UpNextOffer?>(null) }
    val nextUpSlot = nextUpOffer?.slot
    // True while an episode hand-off is in progress; suppresses a stale
    // STATE_ENDED from the outgoing media item setting up another Up Next offer.
    var episodeSwitching by remember { mutableStateOf(false) }
    // Reload token captured when the current hand-off started; a later reload
    // (a retry or a new tune) clears the flag so it cannot stay set forever.
    var switchingReloadToken by remember { mutableIntStateOf(0) }
    // Cancelling the credits-time offer silences it for this episode. The
    // end-of-file offer still appears then: at that point it is the only way
    // forward without a dead frame.
    var nextUpCancelled by remember(itemKey, activeSeason, activeEpisode) {
        mutableStateOf(false)
    }

    // TheIntroDB gives real recap/intro/credits boundaries per episode (anime
    // included, through its TMDB id); the lookup is cached, so a rewatch or the
    // prefetched successor resolves without another request.
    val introDb = app?.container?.introDb
    var skipSegments by remember(itemKey, activeSeason, activeEpisode) {
        mutableStateOf<SkipSegments?>(null)
    }
    var segmentsResolved by remember(itemKey, activeSeason, activeEpisode) {
        mutableStateOf(false)
    }
    LaunchedEffect(itemKey, activeSeason, activeEpisode, isLive, introDb) {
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
    var audioPick by remember(playbackUrl, itemKey) { mutableStateOf<SavedTrackPick?>(null) }
    var textPick by remember(playbackUrl, itemKey) { mutableStateOf<SavedTrackPick?>(null) }
    var videoPick by remember(playbackUrl, itemKey) { mutableStateOf<String?>(null) }
    // Subtitle timing sync: positive values show subtitles later. The holder is
    // read when Media3 parses cues and survives player rebuilds. The offset is
    // saved per title/file and restored when that media opens again.
    val offsetKey = remember(itemKey, activeSeason, activeEpisode, playbackUrl, isLive) {
        subtitleOffsetKey(
            itemKey = itemKey,
            season = activeSeason,
            episode = activeEpisode,
            playbackUrl = playbackUrl,
            isLive = isLive
        )
    }
    // Live offsets are session-only and reset on a channel change.
    val syncStateKey = offsetKey ?: playbackUrl
    var subtitleSyncMs by remember(syncStateKey) {
        mutableLongStateOf(clampSubtitleSync(subtitleOffsets?.offset(offsetKey) ?: 0L))
    }
    val subtitleTiming = remember { SubtitleTiming().apply { offsetMs = subtitleSyncMs } }
    LaunchedEffect(subtitleSyncMs) {
        subtitleTiming.offsetMs = subtitleSyncMs
    }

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
        osd.visible = true
        osdFocusTick++
        interaction++
    }

    fun openOverflow() {
        osd.isOverflowOpen = true
        osdZone = null
        interaction++
    }

    /** Closes the overflow menu and hands the remote back to the ⋮ button. */
    fun closeOverflow() {
        osd.isOverflowOpen = false
        osdFocusTarget = OsdFocus.MORE
        osdZone = null
        osdFocusTick++
        interaction++
    }

    /** Closes any open picker and leaves the player after one frame. */
    fun requestExit() {
        if (exitRequested) return
        // Drop the picker before the frame wait so its dialog window can detach.
        showPicker = false
        exitRequested = true
    }

    /** Leaves before a source starts, so a refused play returns to the title. */
    fun cancelPrePlay() {
        cancelled = true
        requestExit()
    }

    fun cycleAspect() {
        val index = AspectCycle.indexOf(aspectMode)
        aspectMode = AspectCycle[(index + 1) % AspectCycle.size]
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
    // Pipe headers are applied through a derived client instead of the default
    // request properties, so they reach redirects and segments without being
    // sent twice.
    val pipeHeaders = remember(playbackUrl) {
        parsePipedMediaUrl(playbackUrl.orEmpty()).headers
    }
    val playbackDrm = remember(current) { current?.drm }
    // Short links and token endpoints have no extension; the repository fills
    // this in when it can, and the load path discovers it otherwise.
    val playbackKind = remember(current) {
        current?.streamKind ?: StreamUrls.kindOf(current?.url)
    }
    val kindChecked = remember(current) { current?.kindChecked == true }
    // HLS can play either from the origin or through the loopback proxy, which
    // re-sends playlists, keys and segments with the configured browser profile.
    // A progressive link uses the proxy only when VLC needs the relay for its
    // headers. AUTO starts direct and falls back to the proxy when the origin
    // refuses the request or the tune does not start; the answer is remembered
    // per origin, so a header-gated provider is only learned once. The manual
    // pin is kept for the current player session.
    var transportMode by remember { mutableStateOf(TransportMode.AUTO) }
    // Per source: the route this prepare actually took, and whether the direct
    // attempt already failed, so AUTO falls back exactly once.
    var directRoute by remember(playbackUrl) { mutableStateOf(false) }
    var directFailed by remember(playbackUrl) { mutableStateOf(false) }
    // A denial only proves the origin refused the direct route. The proxy
    // verdict is written once that route actually plays, so a session-limit
    // ban that denies both routes never pins the origin to the proxy for the
    // whole verdict lifetime.
    var pendingProxyVerdict by remember(playbackUrl) { mutableStateOf(false) }
    // A proxy upstream trip may still leave the origin reachable directly, even
    // after AUTO once chose the proxy; force that single attempt.
    var proxyFallback by remember(playbackUrl) { mutableStateOf(false) }
    // A native engine that decodes audio but never creates a video output
    // leaves a black screen; the source is then rebuilt on the built-in player.
    // Session-scoped: the fallback says the engine cannot run on this device, so
    // the next zapped channel must not retry it again.
    var nativeFallback by remember { mutableStateOf(false) }
    // The load path types an extensionless link by walking it once. Keeping the
    // answer lets the adaptive window apply from the first prepare and stops a
    // rebuild from resolving the same link a second time.
    var discoveredSource by remember(playbackUrl) { mutableStateOf<SourceResolution?>(null) }
    // Only HLS offers a manual proxy route; a progressive link uses the relay
    // only when the engine cannot send its required headers, so the route
    // control is hidden for it.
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
    val totalRamBytes = remember { DeviceProfile.totalRamBytes(context) }
    val lowRamResolved = settings.lowRamOverride ?: lowRamDevice
    // Buffer settings are rebuild-class: the load control and the native
    // engine caches are fixed at construction. They enter the build only after
    // the selection has settled, so sweeping the tier row rebuilds once.
    val bufferSelection = BufferSelection(
        tier = settings.bufferTier,
        lowLatency = settings.lowLatency,
        highCapacity = settings.highCapacityBuffer
    )
    var settledBuffer by remember { mutableStateOf(bufferSelection) }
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
        lowRamResolved,
        totalRamBytes,
        settledBuffer,
        playbackHeaders,
        nativeFallback,
        forcedEngine
    ) {
        playbackProfile(
            settings = settings,
            decoder = decoderMode,
            adaptive = profileAdaptive,
            lowRam = lowRamResolved,
            totalRamBytes = totalRamBytes,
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
    // adaptive class), the native quality preset, or a DRM stream rebuilds it.
    val playerInstanceKey = if (isLive) null else playbackUrl
    // VLC and MPV take their rendition ceiling at construction, so a preset
    // change rebuilds them once with the new cap. ExoPlayer applies the
    // ceiling to the running instance and never rebuilds for a preset.
    // DRM streams run on the built-in player even when VLC/MPV is selected, so
    // they must not rebuild for a preset change; the running ceiling handles it.
    val nativeEngineSelected = playbackDrm == null && (
        profile.engine == PlaybackEngine.VLC ||
            profile.engine == PlaybackEngine.MPV
    )
    val nativeQualityPreset = if (nativeEngineSelected) {
        effectiveQualityPreset(savedQualityPreset, nativeQualityPresets(settings.qualityLimit))
    } else {
        StreamQualityPreset.AUTO
    }
    val builtPlayer: BuiltPlayer? = remember(
        nativeRequired,
        playerInstanceKey,
        isLive,
        profile.rebuildKey,
        playbackDrm,
        nativeFallback,
        nativeQualityPreset,
        pipeHeaders
    ) {
        if (nativeRequired) {
            buildPlayer(
                context = context,
                profile = profile,
                isLive = isLive,
                qualityPreset = nativeQualityPreset,
                drm = playbackDrm,
                subtitlesDisabled = dropSubtitles,
                subtitleLanguage = preferredSubtitleLanguages.firstOrNull(),
                subtitleTiming = subtitleTiming,
                eqState = eqState,
                gainState = gainState,
                pipeHeaders = pipeHeaders
            )
        } else {
            null
        }
    }
    val playerOrNull: Player? = builtPlayer?.player
    // The saved preset applies only when the current stream offers it. AUTO
    // covers the rest without overwriting the saved choice.
    val nativePlayerActive = playerOrNull is NativeEnginePlayer
    val qualityPresetChoices = remember(
        tracks,
        settings.qualityLimit,
        nativePlayerActive
    ) {
        if (nativePlayerActive) {
            nativeQualityPresets(settings.qualityLimit)
        } else {
            getAvailableQualityPresets(tracks, settings.qualityLimit)
        }
    }
    val qualityPreset = effectiveQualityPreset(savedQualityPreset, qualityPresetChoices)
    LaunchedEffect(playerOrNull, playbackSpeed, isLive) {
        val target = playerOrNull ?: return@LaunchedEffect
        runCatching {
            target.playbackParameters = PlaybackParameters(if (isLive) 1f else playbackSpeed)
        }
    }
    LaunchedEffect(playerOrNull, subtitleSyncMs) {
        if (playerOrNull is NativeEnginePlayer) playerOrNull.applySubtitleDelay(subtitleSyncMs)
    }
    // Single source of truth for the text-track enabled flag: dropSubtitles
    // drives it for both Media3 and the native engines, which read it during
    // startEngine. Keeping it in one place stops a path that flips
    // dropSubtitles from leaving the player's disabled flag behind.
    LaunchedEffect(playerOrNull, dropSubtitles) {
        val target = playerOrNull ?: return@LaunchedEffect
        val builder = target.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, dropSubtitles)
        if (dropSubtitles) builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        val updated = builder.build()
        if (updated != target.trackSelectionParameters) {
            target.trackSelectionParameters = updated
        }
    }
    fun saveProgressThrottled(force: Boolean = false) {
        if (isLive) return
        val target = playerOrNull ?: return
        val activePlan = progressPlan.value ?: return
        if (!progressSaveThrottle.shouldSave(force)) return
        persistProgress(repository, activePlan, progressEpisodeTitle.value, target)
    }
    fun saveLiveContinue(force: Boolean = false) {
        if (!isLive) return
        val ch = channels.getOrNull(liveIndex) ?: return
        if (!shouldSaveLiveContinue(isLive, liveIndex, tunedIndex)) return
        val now = System.currentTimeMillis()
        if (!force && now - lastLiveContinueSaveAt < LIVE_CONTINUE_SAVE_INTERVAL_MS) return
        lastLiveContinueSaveAt = now
        // Live continue only remembers the channel. It never stores a position;
        // the card always tunes the latest edge.
        app?.container?.liveContinue?.save(ch.key, ch.name, now, ch.poster)
    }
    // Save before leaving so the player is still alive when its position and
    // duration are read. Waiting for composition disposal can read them after
    // the instance has already been released.
    fun leavePlayer() {
        if (exitRequested) return
        saveProgressThrottled(force = true)
        saveLiveContinue(force = true)
        requestExit()
    }
    LaunchedEffect(exitRequested) {
        if (!exitRequested) return@LaunchedEffect
        withFrameNanos { }
        onExit()
    }
    BackHandler {
        when {
            // Locked swallows BACK in the root handler; never exit from here.
            osd.locked -> Unit
            channelSidebarOpen -> {
                channelSidebarOpen = false
                if (!osd.visible) wake(OsdFocus.PLAY) else osdFocusTick++
            }
            panel != null -> {
                panel = null
                if (!osd.visible) wake(OsdFocus.PLAY) else osdFocusTick++
            }
            showPicker -> {
                // Before a source plays the picker is the play trigger, so BACK
                // cancels back to the title. Mid-playback it is a source switch:
                // close it and keep the player.
                if (current == null) {
                    cancelPrePlay()
                } else {
                    showPicker = false
                    if (!osd.visible) wake(OsdFocus.PLAY) else osdFocusTick++
                }
            }
            // BACK unwinds in order: overflow menu, main OSD, then exit.
            osd.isOverflowOpen -> closeOverflow()
            current == null -> cancelPrePlay()
            // The cards are hidden while the OSD is up, so BACK closes a card
            // first and only then leaves.
            !osd.visible && resumeOfferAtMs != null -> dismissResumeOffer()
            !osd.visible && nextUpSlot != null -> dismissNextUp()
            osd.visible -> hideOsd()
            else -> leavePlayer()
        }
    }
    // VLC and Media3 open HTTPS themselves; MPV routes everything through the
    // loopback proxy, and VLC does too when its headers need more than
    // User-Agent and Referer. The DIRECT pin cannot change such a route.
    val engineCanDirect = playerOrNull?.canBypassProxy(playbackHeaders) ?: true
    // VOD resumes where the replaced player stopped; live re-tunes to the edge.
    var carryOverPositionMs by remember(playbackUrl) { mutableLongStateOf(0L) }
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
    // The health probe feeds the drift and software-decoder checks that run
    // during playback. It is per source for the same reason as the decoder
    // probe; the monitor and the last issue restart with every new source.
    val healthProbe = remember(playbackUrl) { PlaybackHealthProbe() }
    // Classifies each rebuffer from the events Media3 reports, so a log line
    // can say whether a stall came from a load error, an ABR switch or a
    // decoder drop.
    val rebufferProbe = remember(playbackUrl) { RebufferCauseProbe() }
    // Watches live segment delivery for bursts and rebuffers, and lowers the
    // video bitrate ceiling when the line cannot keep up.
    val antiBurstProbe = remember(playbackUrl, isLive, profile.window, profile.byteBudget, profile.bandwidthCap) {
        if (!isLive) return@remember null
        // Low-RAM live gets its 15-60 s window shortened to the seconds the byte
        // budget holds, so the buffer thresholds follow the planned window.
        val plannedMaxBufferMs = planBuffer(
            profile.window,
            profile.byteBudget,
            profile.bandwidthCap.bitsPerSecond
        ).window.maxBufferMs
        LiveAntiBurstProbe(
            LiveAntiBurstMonitor(
                lowBufferMs = liveAntiBurstLowBufferMs(plannedMaxBufferMs),
                healthyBufferMs = liveAntiBurstHealthyBufferMs(plannedMaxBufferMs)
            )
        )
    }
    val healthMonitor = remember(playbackUrl) { PlaybackHealthMonitor() }
    var lastHealthIssue by remember(playbackUrl) { mutableStateOf<PlaybackHealthIssue?>(null) }
    // Bumped by every user seek, scrub, live jump and reload so the health
    // monitor restarts its baseline and never reports that jump as a fault.
    var healthResetToken by remember { mutableIntStateOf(0) }
    DisposableEffect(playerOrNull, decoderProbe, healthProbe, rebufferProbe, antiBurstProbe) {
        // Analytics counters only exist on the built-in engine; native engines
        // report what they can through the same Player state instead.
        val target = playerOrNull as? ExoPlayer ?: return@DisposableEffect onDispose { }
        target.addAnalyticsListener(playbackStatsListener)
        target.addAnalyticsListener(decoderProbe)
        target.addAnalyticsListener(healthProbe)
        target.addAnalyticsListener(rebufferProbe)
        antiBurstProbe?.let { target.addAnalyticsListener(it) }
        onDispose {
            target.removeAnalyticsListener(playbackStatsListener)
            target.removeAnalyticsListener(decoderProbe)
            target.removeAnalyticsListener(healthProbe)
            target.removeAnalyticsListener(rebufferProbe)
            antiBurstProbe?.let { target.removeAnalyticsListener(it) }
        }
    }
    // Polled once a second while the panel is open, and refreshed with it so
    // the estimate shown is the one ABR is using now, not the session mean.
    val osdStats = rememberOsdStats(panel, playerOrNull, playbackStatsListener, decoderProbe)

    // Set when the decoder cannot keep up with the selected rendition; the
    // video ceiling then drops to 720p for the rest of this source.
    var droppedFrameCapHeight by remember(playbackUrl) { mutableIntStateOf(0) }
    // Live anti-burst ceiling in bits/s; Int.MAX_VALUE means the monitor has
    // not lowered it. The video ceiling effect combines it with the preset,
    // bandwidth cap and dropped-frame cap.
    var liveRateCapBps by remember(playbackUrl, isLive) { mutableIntStateOf(Int.MAX_VALUE) }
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
    // Live anti-burst: samples the forward buffer once a second and lets the
    // monitor lower or raise the video bitrate ceiling when segment delivery
    // bursts or the buffer drains.
    LaunchedEffect(playerOrNull, playbackUrl, antiBurstProbe) {
        val probe = antiBurstProbe ?: return@LaunchedEffect
        val exo = playerOrNull as? ExoPlayer ?: return@LaunchedEffect
        while (isActive) {
            delay(LIVE_ANTI_BURST_SAMPLE_MS)
            val bufferMs = runCatching {
                (exo.bufferedPosition - exo.currentPosition).coerceAtLeast(0L)
            }.getOrDefault(0L)
            probe.onBufferLevel(SystemClock.elapsedRealtime(), bufferMs)
            liveRateCapBps = probe.rateCapBps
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
        healthResetToken++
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
        healthResetToken++
        lastKnownPositionMs = 0L
        target.playWhenReady = true
        externalMessage = "Starting over"
        interaction++
    }

    fun nextFailoverIndex(): Int? {
        val pool = options.indices.filter {
            it != optionIndex && it !in failedIndices && options[it].url.isNotBlank() &&
                !SessionUrlMemory.isUnavailable(options[it].url)
        }
        // A parked token is only picked when nothing else is left; the 429
        // wait ladder then runs against it instead of a source slot.
        return pool.filterNot { SessionUrlMemory.isLimited(options[it].url) }.minOrNull()
            ?: pool.minOrNull()
    }

    fun attemptFailover(): Boolean {
        val next = nextFailoverIndex() ?: return false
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

    var nativeError by remember { mutableStateOf<PlaybackFailure?>(null) }
    // Clear the hand-off guard if a tune fails, so the Up Next modal cannot
    // stay hidden forever after a failed tune.
    LaunchedEffect(nativeError) {
        if (nativeError != null) episodeSwitching = false
    }
    // Safety net: never leave the guard set forever, even if no error or
    // ready state arrives.
    LaunchedEffect(episodeSwitching) {
        if (episodeSwitching) {
            delay(30_000L)
            episodeSwitching = false
        }
    }
    // Clear the hand-off guard on a later reload (a retry or a new tune),
    // but not on the reload that started the hand-off itself.
    LaunchedEffect(reloadToken) {
        if (reloadToken != switchingReloadToken) episodeSwitching = false
    }
    // True between an explicit network reset (or settings hand-off) and the
    // fresh prepare, so aborting the old proxy streams cannot race the panel
    // with a stale error or failover.
    var networkRecoveryBusy by remember { mutableStateOf(false) }
    // Settings hand-off state is declared here so the player lifecycle
    // observer below can skip its normal auto-resume while Settings is open.
    var awaitingNetworkReturn by remember { mutableStateOf(false) }
    var leftForNetworkSettings by remember { mutableStateOf(false) }
    var returnCheckpoint by remember { mutableStateOf<PlaybackCheckpoint?>(null) }
    // The fresh reload issued by a recovery/restore; the durable checkpoint is
    // cleared only after that reload has played and the old playback stopped.
    var recoveryReloadToken by remember { mutableIntStateOf(-1) }
    var preparedReloadToken by remember { mutableIntStateOf(-1) }
    var recoverySawNotPlaying by remember { mutableStateOf(false) }
    var pendingCheckpointAudio by remember { mutableStateOf<String?>(null) }
    var pendingCheckpointSubtitle by remember { mutableStateOf<String?>(null) }
    // Scoped to the source: a fresh stream must not inherit the previous one's
    // spent retry budget, which otherwise opens the panel after the first error.
    var reconnectAttempt by remember(playbackUrl) { mutableIntStateOf(0) }
    // Slips past the live edge are re-prepared straight to the edge; they are
    // counted apart from reconnectAttempt so a hiccup never spends the budget a
    // real reconnect needs.
    var liveEdgeRecoveries by remember(playbackUrl) { mutableIntStateOf(0) }
    var reconnectNotice by remember { mutableStateOf<String?>(null) }
    // Per source: a pending backoff for the old stream must not fire against
    // the one the viewer just tuned to.
    var retryPlanMs by remember(playbackUrl) { mutableStateOf<Long?>(null) }
    // Live stall retries stay in place: the player keeps its instance and
    // buffer, and jumps to the live edge after this backoff. Scoped to the
    // source like retryPlanMs.
    var liveStallRetryMs by remember(playbackUrl) { mutableStateOf<Long?>(null) }
    // Bumped after an in-place live retry so the stall watchdog starts a fresh
    // window on the recovered player.
    var stallWatchToken by remember(playbackUrl) { mutableIntStateOf(0) }
    // Repeated transport failures at the proxy mean the upstream is gone; the
    // player is pushed out of its retry loop instead of waiting it out.
    val proxyTrips = remember(playbackUrl) { MutableSharedFlow<String>(extraBufferCapacity = 4) }
    var proxyStreamId by remember(playbackUrl) { mutableStateOf<String?>(null) }
    var proxyLeaseId by remember(playbackUrl) { mutableLongStateOf(0L) }
    var lastRecoveryAt by remember(playbackUrl) { mutableLongStateOf(0L) }

    // A frozen playhead otherwise keeps the loader retrying for over a minute.
    // Surface it like a failed tune; RELOAD keeps the VOD playhead.
    fun recordLiveFailure() {
        if (!isLive) return
        channels.getOrNull(liveIndex)?.let {
            app?.container?.channelHealth?.recordFailure(it.key, it.name)
        }
    }

    fun deadChannelsBetween(from: Int, to: Int): Int {
        if (from == to) return 0
        val health = app?.container?.channelHealth ?: return 0
        val lo = minOf(from, to) + 1
        val hi = maxOf(from, to) - 1
        if (lo > hi) return 0
        return (lo..hi).count { index ->
            channels.getOrNull(index)?.let { health.isDead(it.key) } == true
        }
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
        PlaybackTelemetry.record(PlaybackTelemetry.Counter.RECOVERY_ATTEMPT)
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
        PlaybackTelemetry.record(PlaybackTelemetry.Counter.RECOVERY_PANEL)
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
            canBypassProxy = playerOrNull?.canBypassProxy(playbackHeaders) ?: true,
            requiresBrowserMask = proxyStreamId?.let {
                NativeStreamProxy.requiresBrowserMask(it)
            } == true
        )
        when (action) {
            ProxyRecoveryAction.NONE -> return
            ProxyRecoveryAction.RETRY_SAME_SOURCE -> {
                // Engines that need the relay (mpv, or VLC with headers it
                // cannot send) have no direct fallback. Retry the same source
                // through the proxy instead of waiting for the loader to give
                // up on its own.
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
            canDirect = target?.canBypassProxy(playbackHeaders) ?: true,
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
            app?.container?.channelHealth?.recordFailure(channel.key, channel.name)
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
            // Auto-skip: try the next non-dead channel so a dead entry does not
            // stall the viewer on the previous channel.
            val nextIndex = liveIndexAfter(tunedIndex, 1)
            if (nextIndex in channels.indices && nextIndex != tunedIndex) {
                val skipped = deadChannelsBetween(tunedIndex, nextIndex)
                liveIndex = nextIndex
                failoverNote = "${channel.name} failed · trying ${channels[nextIndex].name}" +
                    if (skipped > 0) " · skipped $skipped dead" else ""
            }
        }
    }

    // Channel surfing is the dominant Live interaction. While the OSD is open
    // (i.e. the user is likely to zap next), resolve the neighbours' manifests
    // ahead of time so a press is served from cache instead of paying the full
    // addon round trip. Only one prefetch job runs at a time, and a new tune
    // cancels it, so old lookups cannot pile up against the provider. The
    // channel being tuned is never prefetched: the tune effect resolves it
    // through liveStream, which shares an in-flight prefetch for that channel.
    var prefetchJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(osd.visible, isLive, liveIndex) {
        prefetchJob?.cancel()
        prefetchJob = null
        if (!osd.visible || !isLive) return@LaunchedEffect
        val repo = repository ?: return@LaunchedEffect
        delay(400)
        // The neighbour resolve pulls manifests from the same CDN the channel
        // on screen is still filling from. While the player is buffering (or
        // has failed) that read is the one the viewer is waiting on, so leave
        // the prefetch for the next OSD open instead of stealing its bytes.
        val target = playerOrNull
        if (target != null && target.playbackState != Player.STATE_READY) return@LaunchedEffect
        val neighbours = listOf(liveIndex - 1, liveIndex + 1).mapNotNull { index ->
            channels.getOrNull(index)
        }
        if (neighbours.isEmpty()) return@LaunchedEffect
        prefetchJob = launch {
            neighbours.forEach { channel ->
                try {
                    repo.prefetchLive(channel)
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Throwable) {
                    // A prefetch is best effort; the real tune reports the failure.
                }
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

    fun cyclePlaybackSpeed() {
        if (isLive) return
        val index = PLAYBACK_SPEEDS.indexOf(playbackSpeed)
        playbackSpeed = PLAYBACK_SPEEDS[(index + 1) % PLAYBACK_SPEEDS.size]
        interaction++
    }

    fun cycleEqPreset() {
        val next = (eqPreset + 1) % WinampEqPreset.AllPresets.size
        eqPreset = next
        eqCustom = false
        eqLevels = presetLevels(WinampEqPreset.AllPresets[next])
        interaction++
    }

    fun cycleEngine() {
        val store = settingsStore ?: return
        val index = ENGINE_CHOICES.indexOf(settings.playbackEngine)
        val next = ENGINE_CHOICES[(index + 1) % ENGINE_CHOICES.size]
        pendingSeekMs = if (isLive) null else resumePosition()
        nativeFallback = false
        runCatching { store.update { it.copy(playbackEngine = next) } }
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
        episodeSwitching = true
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
        switchingReloadToken = reloadToken
        osdFocusTarget = OsdFocus.PLAY
        interaction++
    }

    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }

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
    // Compute the arm condition without reading positionMs in the root body,
    // so the 1 s playhead poll does not recompose the whole player.
    val nextUpReady by remember(
        creditsStartMs, durationMs, nextSlot, nextUpSlot, nextUpCancelled, isLive, item?.isSeries,
        episodeSwitching
    ) {
        derivedStateOf {
            if (nextSlot == null || isLive || nextUpCancelled || nextUpSlot != null || episodeSwitching) {
                return@derivedStateOf false
            }
            val offer = calculateUpNextState(
                currentPositionMs = positionMs,
                durationMs = durationMs,
                creditsStartMs = creditsStartMs,
                isMovie = item?.isSeries != true,
                isDismissed = nextUpCancelled
            )
            if (!offer.isVisible) return@derivedStateOf false
            // Seeking into the final seconds should not switch episodes on its own;
            // the offer only arms while there is still something to hand off to.
            positionMs < durationMs - CREDITS_END_MARGIN_S * 1_000L
        }
    }
    LaunchedEffect(nextUpReady) {
        if (!shouldArmPlayheadOffer(nextUpReady, episodeSwitching, nextSlot != null)) return@LaunchedEffect
        val slot = nextSlot ?: return@LaunchedEffect
        val dueAt = durationMs - CREDITS_END_MARGIN_S * 1_000L
        nextUpOffer = UpNextOffer(slot, NextUpCountdown.Playhead(dueAt))
    }

    LaunchedEffect(nextUpSlot, nextUpOffer?.countdown) {
        val offer = nextUpOffer ?: return@LaunchedEffect
        when (val countdown = offer.countdown) {
            is NextUpCountdown.Playhead -> {
                // Mirror the playhead so pausing keeps the offer pending instead
                // of switching episodes mid-pause.
                while (positionMs < countdown.dueAtMs) delay(200L)
            }
            is NextUpCountdown.WallClock -> {
                val remaining = (countdown.deadlineMs - SystemClock.elapsedRealtime())
                    .coerceAtLeast(0L)
                if (remaining > 0L) delay(remaining)
            }
        }
        nextUpOffer = null
        playSlot(offer.slot)
    }

    var liveGuide by remember { mutableStateOf(EpgGuide.EMPTY) }
    var audioAudit by remember { mutableStateOf<AudioAudit?>(null) }
    var videoPixelSize by remember { mutableStateOf(IntSize.Zero) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var wasPlayingBeforeScrub by remember { mutableStateOf(false) }
    // Throttles the live preview seeks issued while the finger is on the bar.
    var lastScrubSeekAt by remember { mutableLongStateOf(0L) }
    // Automatic live-edge jumps stay quiet for a while after a manual seek so
    // a live rewind is not pulled back to the edge on the next drift check.
    var lastUserSeekAt by remember { mutableLongStateOf(0L) }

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
            }
            // Android 11 and older have no seamless switch. Setting a display
            // mode there forces a full HDMI mode change and blanks the screen,
            // so the display rate stays untouched.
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
                    if (isLive && lastKnownPositionMs > 0) saveLiveContinue(force = true)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    episodeSwitching = false
                    nativeError = null
                    failoverNote = null
                    reconnectNotice = null
                    retryPlanMs = null
                    liveStallRetryMs = null
                }
                if (playbackState == Player.STATE_ENDED) {
                    // Roll into the next episode after a short, cancellable
                    // countdown so a binge never stalls. A hand-off already in
                    // progress must not spawn a second offer from the outgoing
                    // media item.
                    if (episodeSwitching) return@onPlaybackStateChanged
                    val slot = nextSlotLatest.value
                    if (!isLive && slot != null) {
                        val windowMs = NEXT_UP_SECONDS * 1_000L
                        nextUpOffer = UpNextOffer(
                            slot,
                            NextUpCountdown.WallClock(
                                deadlineMs = SystemClock.elapsedRealtime() + windowMs,
                                totalMs = windowMs
                            )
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
                // Once the viewer has left, teardown noise must not paint the
                // error panel over the exit transition. A network reset is
                // aborting the old connection on purpose, so its errors are
                // stale until the fresh prepare starts.
                if (!shouldProceedWallClockHandoff(exitRequested, networkRecoveryBusy)) return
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
                // reaches the panel and its TRY NEXT SOURCE button.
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
                // A container/manifest parse failure on a direct route is also
                // retried through the proxy: the proxy can correct a misleading
                // segment Content-Type (for example MPEG-TS served as .jpg).
                val disguisedSegmentFailure = error.errorCode in listOf(
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
                )
                if (proxyCapable && directRoute && !directFailed &&
                    transportMode == TransportMode.AUTO &&
                    (error.shouldRetryDirectThroughProxy() || disguisedSegmentFailure) &&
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
                healthPassedUrl = null
                nativeError = failure
                reconnectNotice = null
                retryPlanMs = null
            }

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
                    explicit.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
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
                    extractAudioTracks(target).firstOrNull { it.label == pick.label }?.let { option ->
                        explicit.setOverrideForType(
                            TrackSelectionOverride(option.trackGroup.mediaTrackGroup, option.trackIndex)
                        )
                        hasExplicit = true
                    }
                }
                videoPick?.let { pick ->
                    videoTrackOptions(tracksSnapshot).firstOrNull { it.label == pick }?.let { option ->
                        explicit.setOverrideForType(
                            TrackSelectionOverride(option.group, option.trackIndex)
                        )
                        hasExplicit = true
                    }
                }
                // A saved caption pick must not outlive the viewer switching
                // captions off: re-applying it here would re-enable the text
                // renderer behind an "Off" label.
                val preferredLanguages = subtitleLanguageCandidates(
                    activeProfile.subtitleLanguage,
                    activeProfile.audioLanguage,
                    deviceSubtitleLanguages
                )
                val onLanguages = subtitleOnLanguageCandidates(
                    activeProfile.subtitleLanguage,
                    activeProfile.audioLanguage,
                    deviceSubtitleLanguages
                )
                if (!dropSubtitles) {
                    var textPinned = false
                    textPick?.let { pick ->
                        savedTextTrackOverride(tracksSnapshot, pick)?.let {
                            explicit.setOverrideForType(it)
                            hasExplicit = true
                            textPinned = true
                        }
                    }
                    // Auto captions follow a new item (a live zap or a rebuild):
                    // with no saved pick to restore, bind this item's preferred
                    // embedded track instead of leaving the renderer on with no
                    // track selected. Device languages stay in the list even
                    // when the profile's subtitle setting is Off.
                    if (newItem && !textPinned && !onlineSubtitlesOn &&
                        externalSubtitleUri == null
                    ) {
                        preferredTextOverride(
                            tracksSnapshot, onLanguages
                        )?.let {
                            explicit.setOverrideForType(it)
                            hasExplicit = true
                        }
                    }
                } else if (!subtitleChoiceExplicit && !onlineSubtitlesOn &&
                    externalSubtitleUri == null
                ) {
                    // First play of an item: turn captions on only when a track
                    // matches the profile preference or the device language, so
                    // most viewers never open the subtitle panel.
                    matchingTextChoice(
                        buildTrackChoices(tracksSnapshot, C.TRACK_TYPE_TEXT, ::textTrackLabel),
                        preferredLanguages
                    )?.let { choice ->
                        explicit.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        explicit.setOverrideForType(
                            TrackSelectionOverride(choice.group, choice.index)
                        )
                        hasExplicit = true
                        textPick = SavedTrackPick(choice.label, choice.language)
                        dropSubtitles = false
                        autoCaptionsArmed = false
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

    LiveDriftWatcher(playerOrNull, isLive, isPlaying, lastUserSeekAt) {
        antiBurstProbe?.onUserSeek(SystemClock.elapsedRealtime())
        healthResetToken++
        externalMessage = "Jumped to live"
    }
    // Runs while the player is alive: one sample per second feeds the drift,
    // unwanted-jump and software-decoder checks, and every issue is logged and
    // kept for the stats panel.
    PlaybackHealthWatcher(
        player = playerOrNull,
        probe = healthProbe,
        monitor = healthMonitor,
        resetKey = healthResetToken,
        onIssue = { issue ->
            lastHealthIssue = issue
            PlaybackTelemetry.record(
                when (issue.kind) {
                    PlaybackHealthIssueKind.AV_CLOCK_DRIFT ->
                        PlaybackTelemetry.Counter.HEALTH_DRIFT
                    PlaybackHealthIssueKind.SEGMENT_DISCONTINUITY ->
                        PlaybackTelemetry.Counter.HEALTH_DISCONTINUITY
                    PlaybackHealthIssueKind.AUDIO_UNDERRUN ->
                        PlaybackTelemetry.Counter.HEALTH_AUDIO_UNDERRUN
                    PlaybackHealthIssueKind.SOFTWARE_VIDEO_DECODER ->
                        PlaybackTelemetry.Counter.HEALTH_SOFTWARE_DECODER
                }
            )
            Log.w("StreamLine:health", "${issue.kind.label} · ${issue.detail}")
            if (issue.kind == PlaybackHealthIssueKind.AUDIO_UNDERRUN) {
                recoverStalledPlayback(
                    title = if (isLive) "Channel stalled" else "Playback stalled",
                    detail = "Audio stopped advancing: ${issue.detail}."
                )
            }
        }
    )

    // A dead mark belongs to a channel that could not play; once a stream has
    // actually been running for a while, forget the mark so a provider that
    // fixed its entry is picked up without waiting for the weekly decay.
    LaunchedEffect(playerOrNull, isLive, tunedIndex, liveIndex, isPlaying) {
        if (!isLive || !isPlaying || tunedIndex != liveIndex) return@LaunchedEffect
        delay(CHANNEL_HEALTH_SUCCESS_MS)
        val target = playerOrNull ?: return@LaunchedEffect
        if (!target.isPlaying || target.playbackState != Player.STATE_READY) return@LaunchedEffect
        channels.getOrNull(liveIndex)?.let {
            app?.container?.channelHealth?.recordSuccess(it.key, it.name)
        }
    }

    // Lifecycle guard: stop releasing playback when the activity leaves the screen
    // (PiP keeps ON_PAUSE only, so playback survives picture-in-picture). Live
    // streams get stop() instead of pause() — that drops the entire buffered
    // back-buffer, and the next prepare starts from the live edge again. A
    // hand-off pauses the same instance and never closes it: the external player
    // owns the foreground, and BACK from it lands on the paused frame instead of
    // a destroyed activity.
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeOnStart by remember { mutableStateOf(false) }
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
                        saveLiveContinue(force = true)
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
                    // Returning from network settings is handled by the recovery
                    // observer: do not auto-start the old stream on the dead path.
                    if (awaitingNetworkReturn || networkRecoveryBusy) {
                        return@LifecycleEventObserver
                    }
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
        // A fresh prepare ends the reset guard and supersedes a pending live
        // stall retry.
        networkRecoveryBusy = false
        liveStallRetryMs = null
        val target = playerOrNull ?: return@LaunchedEffect
        val media = current ?: return@LaunchedEffect
        val directUrl = playbackUrl ?: media.url
        // Health check before the first prepare of a VOD source. A dead link
        // fails here in a few seconds with a clear panel instead of occupying
        // the player until the tune watchdog gives up. Live sources are
        // already probed during channel resolution, so they skip this.
        if (!isLive && directUrl.startsWith("http", ignoreCase = true) &&
            healthPassedUrl != directUrl
        ) {
            val probe = withTimeoutOrNull(SOURCE_HEALTH_TIMEOUT_MS) {
                StremioAddons.probeStream(directUrl, playbackHeaders, settings.userAgentString)
            }
            if (!isActive) return@LaunchedEffect
            if (probe == null || probe.error != null) {
                if (probe?.linkGone == true) SessionUrlMemory.markUnavailable(directUrl)
                Log.w(
                    "StreamLine:player",
                    "Health check failed · ${probe?.error ?: "no answer"} · ${directUrl.take(160)}"
                )
                nativeError = PlaybackFailure(
                    kind = FailureKind.SOURCE,
                    title = "Source is not responding",
                    detail = if (probe == null) {
                        "The source did not answer within ${SOURCE_HEALTH_TIMEOUT_MS / 1000} seconds."
                    } else {
                        "The source failed its health check: ${probe.error}."
                    },
                    action = "Try the next source."
                )
                failoverNote = null
                reconnectNotice = null
                retryPlanMs = null
                return@LaunchedEffect
            }
            healthPassedUrl = directUrl
            // The probe already walked the redirects and read the manifest, so
            // reuse its answer instead of walking the same link again below.
            if (probe.url != directUrl || probe.kind != null) {
                discoveredSource = SourceResolution(probe.url, probe.kind)
            }
        }
        // A short link or token endpoint has no extension and the addon reply
        // reported no type. Walk it once: Media3 resolves HLS/DASH relative
        // URIs against the URL it is handed, and the final response names the
        // extractor, which otherwise defaults to progressive and throws
        // UnrecognizedInputFormatException on a playlist.
        val cached = discoveredSource
        val discovered = cached ?: if (
            playbackKind == null && !kindChecked && StreamUrls.needsKindDiscovery(directUrl)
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
        // A Stremio or proxy URL may carry no .m3u8 extension and an
        // octet-stream/text/plain type, so also learn the kind from the
        // discovered Content-Type (and the URL itself) when possible.
        val resolvedKind = discovered?.kind ?: playbackKind
            ?: StreamUrls.kindOf(resolvedUrl, discovered?.contentType)
        // The route is a per-attempt decision: it must not restart this effect
        // on its own (it is always paired with a reload token bump), otherwise
        // a fallback would interrupt healthy playback. AUTO opens direct,
        // skips a route the origin already refused (learned verdict), and stays
        // on the proxy once this tune's direct attempt failed. DIRECT and PROXY
        // are pins: they ignore both the verdict and the fallbacks. A VLC
        // stream whose headers need the relay stays on the proxy in every mode.
        val canDirect = target.canBypassProxy(playbackHeaders)
        val relayRequired = target is VlcEnginePlayer && vlcNeedsRelay(playbackHeaders)
        val direct = (proxyFallback && !relayRequired) || transportUsesDirect(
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
            kind = resolvedKind,
            relayRequired = relayRequired
        )
        if (proxyRoute == ProxyRoute.UNSUPPORTED_MANIFEST) {
            // The engine needs the relay (MPV over HTTPS, or VLC with headers
            // it cannot send), but the relay cannot rewrite DASH or
            // SmoothStreaming child URLs. Surface that before the engine
            // receives a URL it can never play.
            runCatching { target.stop() }
            directRoute = false
            proxyFallback = false
            proxyStreamId = null
            proxyLeaseId = 0L
            liveStallRetryMs = null
            retryPlanMs = null
            reconnectNotice = null
            failoverNote = null
            nativeError = PlaybackFailure(
                kind = FailureKind.SOURCE,
                title = "Not supported through the relay",
                detail = "This stream needs the local relay for its headers or HTTPS, " +
                    "but the relay cannot follow DASH or SmoothStreaming URLs.",
                action = "Switch to the built-in player, or choose another source."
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
            // An engine or header set that needs the relay must never fall
            // back to a direct URL when the relay failed to start; that only
            // produces an opaque TLS failure or missing headers.
            runCatching { target.stop() }
            directRoute = false
            proxyFallback = false
            proxyStreamId = null
            proxyLeaseId = 0L
            liveStallRetryMs = null
            retryPlanMs = null
            reconnectNotice = null
            failoverNote = null
            nativeError = PlaybackFailure(
                kind = FailureKind.NETWORK,
                title = "Local relay unavailable",
                detail = "This engine needs the local relay for this stream, but it could not start.",
                action = "Reload, or choose another source."
            )
            return@LaunchedEffect
        }
        directRoute = proxied == null
        // The forced direct attempt is spent; a later reload follows the
        // normal mode/verdict/directFailed policy again.
        proxyFallback = false
        proxyStreamId = proxied?.streamId
        proxyLeaseId = proxied?.leaseId ?: 0L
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
            // A raw MPEG-TS endpoint has no manifest and no file extension for
            // Media3 to sniff, so name it explicitly and treat a live channel as
            // live instead of a bounded VOD file.
            val rawTs = isRawMpegTs(sourceUrl, discovered?.contentType, resolvedKind)
            // When the stream is known to be HLS, name it explicitly so Media3
            // does not depend on the URL extension or the server Content-Type.
            val mime = if (rawTs) MimeTypes.VIDEO_MP2T else resolvedKind?.media3Mime()
            Log.i(
                "StreamLine:player",
                "prepare kind=${resolvedKind?.name ?: "?"} mime=${mime ?: "auto"} route=$proxyRoute rawTs=$rawTs"
            )
            mime?.let { builder.setMimeType(it) }
            // Live HLS and DASH keep an explicit target offset: Media3's default
            // of three target durations lands on the oldest edge of a
            // short-window channel, where the first hitch drops the playhead out
            // of it.
            val liveAdaptive = mime == MimeTypes.APPLICATION_M3U8 ||
                mime == MimeTypes.APPLICATION_MPD
            if (isLive && (liveAdaptive || rawTs)) {
                builder.setLiveConfiguration(LIVE_ITEM_CONFIGURATION)
            }
            val subtitleTarget = item?.let { catalogItem ->
                SubtitleHandler.parse(StremioAddons.contentId(catalogItem, activeSeason, activeEpisode))
                    ?.takeIf { it.isSeries }
                    ?.let { SeriesEpisodeTarget(it.season!!, it.episode!!) }
            }
            val subtitleConfigs = buildList {
                val seen = mutableSetOf<String>()
                media.subtitles.forEach { subtitle ->
                    if (seen.add(subtitle.url)) add(subtitleConfiguration(subtitle, target = subtitleTarget))
                }
                if (onlineSubtitlesOn) {
                    val chosen = addonSubtitles.firstOrNull { it.url == preferredAddonSubtitle }
                        ?: preferredAddonSubtitles(addonSubtitles, subtitleOnLanguages).firstOrNull()
                    addonSubtitles.forEach { subtitle ->
                        if (seen.add(subtitle.url)) {
                            add(subtitleConfiguration(subtitle, target = subtitleTarget, default = subtitle.url == chosen?.url))
                        }
                    }
                }
                externalSubtitleUri?.let { uri ->
                    add(
                        MediaItem.SubtitleConfiguration.Builder(uri)
                            .setMimeType(externalSubtitleMime)
                            .setLanguage("und")
                            .setLabel(externalSubtitleName)
                            .setId("external:$uri")
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                }
            }
            SubtitleUriRegistry.retain(subtitleConfigs.map { it.uri.toString() }.toSet())
            if (subtitleConfigs.isNotEmpty()) {
                builder.setSubtitleConfigurations(subtitleConfigs)
            }
            target.setMediaItem(builder.build())
            // Re-assert the text choice before prepare: native engines read it
            // during startEngine, and Media3 keeps it for the new item.
                            val textOverride = if (dropSubtitles) null else {
                    val pick = textPick
                    val savedTracks = tracks
                    if (pick != null && savedTracks != null) {
                        savedTextTrackOverride(savedTracks, pick)
                    } else {
                        null
                    }
                }
            val textParams = target.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, dropSubtitles)
            if (textOverride != null) textParams.setOverrideForType(textOverride)
            target.trackSelectionParameters = textParams.build()
            target.prepare()
            healthResetToken++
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
            if (pending != null || override != null || seek > 5_000) {
                target.seekTo(seek)
                if (isLive) {
                    lastUserSeekAt = SystemClock.elapsedRealtime()
                }
            }
            target.playWhenReady = true
            preparedReloadToken = reloadToken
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
        var watchdog = TuneWatchdog(SystemClock.elapsedRealtime(), tuneDeadlineMs)
        val watched = target.asWatchdogPlayer()
        while (isActive) {
            if (networkRecoveryBusy) {
                // A reset or Settings hand-off owns the player; stop the old
                // tune clock and give the fresh prepare a new window.
                while (isActive && networkRecoveryBusy) delay(200)
                watchdog = TuneWatchdog(SystemClock.elapsedRealtime(), tuneDeadlineMs)
                continue
            }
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
        var watchdog = StallWatchdog(bufferingGraceMs = bufferingProgressGraceMs(isLive))
        val watched = target.asWatchdogPlayer()
        while (isActive) {
            if (networkRecoveryBusy) {
                // Do not judge the aborted stream while recovery is in flight.
                while (isActive && networkRecoveryBusy) delay(200)
                watchdog = StallWatchdog(bufferingGraceMs = bufferingProgressGraceMs(isLive))
                continue
            }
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

    // One lease per source. Leaving the source releases it and cancels any
    // upstream call still on the wire, so the next source never shares a lease.
    DisposableEffect(proxyStreamId, proxyLeaseId) {
        val id = proxyStreamId
        val lease = proxyLeaseId
        onDispose {
            if (id != null && lease != 0L) NativeStreamProxy.releaseStream(id, lease)
        }
    }

    DisposableEffect(playerOrNull, playbackUrl) {
        val listener = NativeStreamProxy.UpstreamFailureListener { id -> proxyTrips.tryEmit(id) }
        NativeStreamProxy.addUpstreamFailureListener(listener)
        onDispose { NativeStreamProxy.removeUpstreamFailureListener(listener) }
    }

    LaunchedEffect(playerOrNull, playbackUrl) {
        proxyTrips.collect { id ->
            if (id == proxyStreamId && !networkRecoveryBusy) recoverFromProxyFailure()
        }
    }

    // Video ceiling for every source, live and VOD alike: the quick quality
    // preset caps the running player, then the quality setting's tier, the
    // bandwidth cap and the dropped-frame fallback clamp it further. A fixed
    // preset leaves ABR free to step below the cap; AUTO restores the full
    // ladder, and only the ABR setting selects fixed-highest. Rebuilt on the
    // running player, never by a teardown.
    LaunchedEffect(
        playerOrNull,
        qualityPreset,
        profile.maxResolution,
        profile.bandwidthCap,
        profile.abr,
        droppedFrameCapHeight,
        liveRateCapBps
    ) {
        val target = playerOrNull as? ExoPlayer ?: return@LaunchedEffect
        applyVideoCeiling(
            target,
            effectiveVideoCeiling(qualityPreset, profile, droppedFrameCapHeight, liveRateCapBps)
        )
    }

    LaunchedEffect(playerOrNull, current?.url) {
        while (isActive) {
            val target = playerOrNull ?: break
            if (!isScrubbing) {
                val live = target.currentPosition.coerceAtLeast(0)
                positionMs = live
                if (live > 0) lastKnownPositionMs = live
            }
            val duration = target.duration
            if (duration > 0) durationMs = duration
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

    val liveChannel = channels.getOrNull(liveIndex)
    // Sleep timer: "Off", a number of minutes, or "End of programme" for live TV.
    var sleepTimerChoice by remember { mutableStateOf("Off") }
    var sleepDeadlineMs by remember { mutableLongStateOf(0L) }
    fun sleepProgrammeStopMs(): Long {
        val channel = liveChannel ?: return 0L
        return liveGuide.nowNext(channel.epgId, channel.name)?.now?.stopMs ?: 0L
    }
    fun setSleepTimer(choice: String) {
        sleepTimerChoice = choice
        sleepDeadlineMs = SleepTimer.deadlineFor(
            choice,
            SystemClock.elapsedRealtime(),
            System.currentTimeMillis(),
            sleepProgrammeStopMs()
        )
    }
    fun cycleSleepTimer() {
        setSleepTimer(SleepTimer.cycle(sleepTimerChoice, isLive, sleepProgrammeStopMs()))
        interaction++
    }
    val sleepTimerLabel = SleepTimer.label(sleepTimerChoice)
    LaunchedEffect(sleepDeadlineMs) {
        if (sleepDeadlineMs <= 0L) return@LaunchedEffect
        while (!SleepTimer.isExpired(sleepDeadlineMs, SystemClock.elapsedRealtime())) {
            val remaining = sleepDeadlineMs - SystemClock.elapsedRealtime()
            delay(remaining.coerceAtMost(1000L).coerceAtLeast(1L))
        }
        requestExit()
    }
    LaunchedEffect(liveChannel?.key, sleepTimerChoice, liveGuide) {
        if (isLive && sleepTimerChoice == "End of programme") {
            setSleepTimer("End of programme")
        }
    }
    LaunchedEffect(liveChannel?.key, isLive, tunedIndex) {
        val ch = liveChannel ?: return@LaunchedEffect
        if (!shouldSaveLiveContinue(isLive, liveIndex, tunedIndex)) return@LaunchedEffect
        app?.container?.liveContinue?.save(ch.key, ch.name, System.currentTimeMillis(), ch.poster)
    }
    LaunchedEffect(isLive, tunedIndex) {
        if (!isLive) return@LaunchedEffect
        while (true) {
            delay(LIVE_CONTINUE_SAVE_INTERVAL_MS)
            saveLiveContinue(force = true)
        }
    }
    // The live row owns its 1 s clock. Resolve the guide at the timestamp the
    // row passes so the root does not recompose every second.
    val liveNowTitle: (Long) -> String? = remember(liveChannel, liveGuide) {
        val channel = liveChannel
        if (channel == null) {
            { null }
        } else {
            { nowMs -> liveGuide.nowNext(channel.epgId, channel.name, nowMs)?.now?.title }
        }
    }
    val sidebarNowTitle: (LiveChannel) -> String? = remember(liveGuide) {
        { channel -> liveGuide.nowNext(channel.epgId, channel.name, System.currentTimeMillis())?.now?.title }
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
                val now = SystemClock.elapsedRealtime()
                lastUserSeekAt = now
                antiBurstProbe?.onUserSeek(now)
                healthResetToken++
                interaction++
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                active.seekTo((active.currentPosition - 10_000).coerceAtLeast(0))
                val now = SystemClock.elapsedRealtime()
                lastUserSeekAt = now
                antiBurstProbe?.onUserSeek(now)
                healthResetToken++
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
        if (networkRecoveryBusy) {
            retryPlanMs = null
            reconnectNotice = null
            return@LaunchedEffect
        }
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
        if (networkRecoveryBusy) {
            liveStallRetryMs = null
            reconnectNotice = null
            return@LaunchedEffect
        }
        liveStallRetryMs = null
        reconnectNotice = null
        nativeError = null
        val target = playerOrNull ?: return@LaunchedEffect
        runCatching {
            target.prepare()
            target.seekToDefaultPosition()
            healthResetToken++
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
        if (!isLive) {
            // Movies and shows stay on the error panel; the viewer moves on
            // with the TRY NEXT SOURCE button.
            failoverNote = if (searchInProgress) SEARCHING_MORE_SOURCES_NOTE else null
            return@LaunchedEffect
        }
        // A live channel switches to its next source by itself so the viewer
        // does not have to leave the stream to keep watching.
        if (searchInProgress) {
            // Still probing sources: do not declare every source dead yet.
            failoverNote = SEARCHING_MORE_SOURCES_NOTE
            return@LaunchedEffect
        }
        val failedAt = optionIndex
        delay(LIVE_FAILOVER_DELAY_MS)
        if (optionIndex != failedAt || networkRecoveryBusy) return@LaunchedEffect
        if (attemptFailover()) {
            nativeError = null
        } else {
            failoverNote = allSourcesFailedNote(options.size)
        }
    }

    val playFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }
    val skipFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val moreFocus = remember { FocusRequester() }
    val channelsFocus = remember { FocusRequester() }
    val rootFocus = remember { FocusRequester() }
    val unlockFocus = remember { FocusRequester() }

    // Live has no scrub track, so nothing is composed for seekFocus there.
    val seekEnabled = !isLive && durationMs > 0 && !osd.locked && gesturesEnabled

    LaunchedEffect(
        osd.visible,
        osdFocusTarget,
        osd.locked,
        osd.isOverflowOpen,
        current != null,
        osdFocusTick,
        channelSidebarOpen
    ) {
        // Locked is checked before OSD visibility: the unlock pill is composed even
        // when the OSD is hidden, so the root must never take focus while locked or
        // the remote dead-ends. The pill is composed on demand, so retry a few times
        // before giving up on slow boxes.
        if (osd.locked) {
            repeat(FOCUS_ATTEMPTS) {
                delay(FOCUS_RETRY_MS)
                runCatching { unlockFocus.requestFocus() }
            }
            return@LaunchedEffect
        }
        if (channelSidebarOpen) return@LaunchedEffect
        if (!osd.visible) { runCatching { rootFocus.requestFocus() }; return@LaunchedEffect }
        // The open overflow menu owns focus and places it on its own first row.
        if (osd.isOverflowOpen) return@LaunchedEffect
        // Nothing is playing: the search overlay owns the remote, and a control
        // behind it must not take focus back from its CANCEL.
        if (current == null) return@LaunchedEffect
        val (requester, zone) = when {
            osdFocusTarget == OsdFocus.TIMELINE && seekEnabled -> seekFocus to OsdZone.BOTTOM
            osdFocusTarget == OsdFocus.SKIP && !isLive -> skipFocus to OsdZone.SKIP
            osdFocusTarget == OsdFocus.BACK -> backFocus to OsdZone.TOP
            osdFocusTarget == OsdFocus.MORE -> moreFocus to OsdZone.TOP
            osdFocusTarget == OsdFocus.CHANNELS -> channelsFocus to OsdZone.BOTTOM
            else -> playFocus to OsdZone.CENTER
        }
        // Compose nodes arrive on demand; on a slow TV box the first requests
        // can land before the target is focusable, so keep asking until that
        // zone reports focus (or the user moves focus elsewhere).
        repeat(FOCUS_ATTEMPTS) {
            runCatching { requester.requestFocus() }
            delay(FOCUS_RETRY_MS)
            if (osdZone == zone) return@LaunchedEffect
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
        val now = SystemClock.elapsedRealtime()
        lastUserSeekAt = now
        antiBurstProbe?.onUserSeek(now)
        healthResetToken++
        saveProgressThrottled()
        interaction++
    }

    var trickplayText by remember { mutableStateOf<String?>(null) }
    var trickplayTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(trickplayTick) {
        if (trickplayText == null) return@LaunchedEffect
        delay(900)
        trickplayText = null
    }
    var skipNotice by remember { mutableStateOf<String?>(null) }
    var skipNoticeTick by remember { mutableIntStateOf(0) }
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
        val skippedDead = deadChannelsBetween(liveIndex, target)
        saveLiveContinue(force = true)
        skipNotice = null
        numberBuffer = ""
        numberBufferJob?.cancel()
        numberBufferJob = null
        liveIndex = target
        optionIndex = 0
        failedIndices = emptySet()
        failoverNote = null
        nativeError = null
        pendingSeekMs = null
        lastKnownPositionMs = 0L
        interaction++
        channels.getOrNull(target)?.let { channel ->
            val skippedLabel = if (skippedDead > 0) "  ·  skipped $skippedDead dead" else ""
            trickplayText = "CH ${target + 1}/${channels.size}  ·  ${channel.name}$skippedLabel"
            trickplayTick++
        }
    }

    fun tuneTo(index: Int) {
        if (!isLive || index !in channels.indices || index == liveIndex) return
        saveLiveContinue(force = true)
        // A new tune cancels the previous prefetch. The tuned channel is not
        // prefetched here: the tune effect resolves it through liveStream,
        // which shares an in-flight prefetch for the same channel. This keeps
        // one addon lookup per tune instead of two.
        prefetchJob?.cancel()
        prefetchJob = null
        skipNotice = null
        numberBuffer = ""
        numberBufferJob?.cancel()
        numberBufferJob = null
        liveIndex = index
        optionIndex = 0
        failedIndices = emptySet()
        failoverNote = null
        nativeError = null
        pendingSeekMs = null
        lastKnownPositionMs = 0L
        interaction++
        channels.getOrNull(index)?.let { channel ->
            trickplayText = "CH ${index + 1}/${channels.size}  ·  ${channel.name}"
            trickplayTick++
        }
    }

    fun applyNumberBuffer() {
        val buffer = numberBuffer
        if (buffer.isEmpty()) return
        val number = buffer.toIntOrNull() ?: run { numberBuffer = ""; return }
        val index = channels.indexOfFirst { it.channelNumber == number }
            .takeIf { it >= 0 }
            ?: (number - 1).takeIf { it in channels.indices }
        numberBuffer = ""
        numberBufferJob?.cancel()
        numberBufferJob = null
        if (index != null) {
            tuneTo(index)
        } else {
            trickplayText = "No channel $number"
            trickplayTick++
        }
    }

    fun formatEpgTime(ms: Long): String {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
        return "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    }

    fun appendNumberDigit(digit: Char) {
        if (!isLive) return
        if (numberBuffer.length >= 4) return
        numberBufferJob?.cancel()
        numberBuffer += digit
        trickplayText = "CH $numberBuffer"
        trickplayTick++
        numberBufferJob = numberScope.launch {
            delay(1500L)
            applyNumberBuffer()
        }
    }

    // Precise boundaries come from TheIntroDB. The duration heuristic is only
    // a stand-in for episodes the database has nothing on (offline, unknown
    // title); a titled episode with no intro segment is a cold open, so the
    // fallback stays off once an answer arrives.
    val skipOffer by remember(skipSegments, durationMs, isLive) {
        derivedStateOf {
            if (isLive) null else skipSegments?.offerAt(positionMs, durationMs)
        }
    }
    val fallbackIntroEndMs = remember(itemKey, segmentsResolved, durationMs, isLive) {
        when {
            isLive || item == null || !segmentsResolved || durationMs <= 0 -> 0L
            durationMs >= 12 * 60_000L -> 90_000L
            durationMs >= 6 * 60_000L -> 75_000L
            else -> 0L
        }
    }
    val fallbackIntroActive by remember(skipSegments, fallbackIntroEndMs) {
        derivedStateOf {
            skipSegments == null && fallbackIntroEndMs > 0 &&
                positionMs >= 12_000L && positionMs < fallbackIntroEndMs
        }
    }
    // While the next-up card is on screen the credits are already accounted for.
    val skipLabel = when {
        nextUpSlot != null -> null
        skipOffer != null -> skipOffer?.kind?.short
        fallbackIntroActive -> SkipKind.INTRO.short
        else -> null
    }
    val skipTargetMs = skipOffer?.targetMs ?: fallbackIntroEndMs
    val nextHighlight by remember(isLive, nextSlot, durationMs, creditsStartMs) {
        derivedStateOf {
            !isLive && nextSlot != null && durationMs > 0 &&
                (creditsStartMs?.let { positionMs >= it } == true ||
                    (durationMs - positionMs) <= 90_000L)
        }
    }

    fun applySkip() {
        val target = skipTargetMs
        if (target > 0) {
            playerOrNull?.seekTo(target)
            healthResetToken++
            positionMs = target
            notePlayhead(target)
        }
        // The offer disappears once the playhead passes it, so hand focus back
        // to the transport before that happens.
        osdZone = OsdZone.CENTER
        osdFocusTarget = OsdFocus.PLAY
        osdFocusTick++
        runCatching { playFocus.requestFocus() }
        interaction++
    }

    // The offer expires on its own once the playhead leaves the segment; drop
    // focus back to the scrub track instead of leaving the remote on a hidden node.
    LaunchedEffect(skipLabel, osdZone) {
        if (skipLabel != null || osdZone != OsdZone.SKIP) return@LaunchedEffect
        if (seekEnabled) {
            osdZone = OsdZone.BOTTOM
            osdFocusTarget = OsdFocus.TIMELINE
            runCatching { seekFocus.requestFocus() }
        } else {
            osdZone = OsdZone.CENTER
            osdFocusTarget = OsdFocus.PLAY
            runCatching { playFocus.requestFocus() }
        }
    }

    // While the overflow menu, a panel or a picker is open the auto-dismiss
    // clock is paused, not reset.
    val anyDialog = panel != null || showPicker || openWithOpen || osd.isOverflowOpen
    LaunchedEffect(osd.visible, interaction, osd.locked, anyDialog, isScrubbing) {
        if (!osd.visible || osd.locked || anyDialog || isScrubbing) return@LaunchedEffect
        delay(3_000)
        hideOsd()
    }

    val headerTitleText = remember(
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
    // Live HLS/DASH and adaptive VOD publish their renditions as video tracks.
    // VLC and MPV expose only the active track, so they offer the standard
    // ladder under the configured quality limit instead; a change rebuilds the
    // engine with the new cap. The top-bar Quality pill cycles these presets
    // on every engine.
    // A pinned video track shows its own tier; otherwise the saved preset or
    // the source tag does.
    val pinnedTier = if (videoPick != null) {
        activeVideoTrack?.let { track ->
            when {
                track.height >= 1080 -> StreamQualityPreset.FHD
                track.height >= 720 -> StreamQualityPreset.HD
                track.height > 0 -> StreamQualityPreset.SD
                else -> null
            }
        }
    } else null
    val qualityLabel = when {
        pinnedTier != null -> pinnedTier.badge
        qualityPreset != StreamQualityPreset.AUTO -> qualityPreset.badge
        isLive -> "AUTO"
        else -> currentQuality
    }
    val qualitySourceSwitchable = qualityChoices.size >= 2
    val qualityPresetSupported = profileAdaptive && qualityPresetChoices.size > 1
    val qualityVisible = qualitySourceSwitchable || qualityPresetSupported
    // The built-in player always shows its quality badge. VLC and MPV show the
    // pill only when it has something to change: a source switch or a preset.
    val qualityShown = !nativePlayerActive || qualitySourceSwitchable || qualityPresetSupported
    // The stream quality limit row shows whenever presets are supported, so a
    // VOD title with several sources can still select a limit and keep it on
    // the pill's preset cycle. Source quality stays as its own row below.
    // A pinned video track would ignore the size and bitrate ceiling, so a
    // preset press drops the pin and lets the ceiling pick again.
    fun clearVideoTrackPin() {
        if (videoPick == null) return
        videoPick = null
        val exo = playerOrNull as? ExoPlayer ?: return
        val params = exo.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .build()
        if (params != exo.trackSelectionParameters) exo.trackSelectionParameters = params
    }
    fun selectQualityPreset(preset: StreamQualityPreset) {
        clearVideoTrackPin()
        settingsStore?.update { it.copy(streamQualityPreset = preset) }
    }
    // The pill shows the tier plus a detail: the active height on adaptive
    // playback, or the active bitrate when a preset or a pinned track fixes it.
    val qualityBadge = remember(
        qualityLabel, videoPixelSize, activeVideoTrack, qualityPreset, videoPick
    ) {
        val base = compactQualityBadge(qualityLabel, videoPixelSize)
        val track = activeVideoTrack
        val detail = when {
            track == null -> null
            videoPick != null || qualityPreset != StreamQualityPreset.AUTO ->
                formatTrackBitrate(track.bitrate).takeIf { track.bitrate > 0 }
            track.height > 0 -> "${track.height}p"
            else -> null
        }
        if (detail != null) "$base $detail" else base
    }
    LaunchedEffect(qualityBadge) { osd.qualityBadge = qualityBadge }

    val searchedCount = searchSteps.count { it.phase != StreamSearchPhase.SEARCHING }
    val searchStatus = if (searchInProgress) {
        "Searching playable sources · $searchedCount/${searchSteps.size}"
    } else null

    val audioChoices = remember(tracks, playerOrNull) {
        playerOrNull?.let { extractAudioTracks(it) } ?: emptyList()
    }
    val textChoices = remember(tracks) {
        buildTrackChoices(tracks, C.TRACK_TYPE_TEXT, ::textTrackLabel)
    }

    // Two-tier network recovery owns the checkpoint store and the reset
    // coordinator. The hooks below join it to the loopback proxy, HTTP pools
    // and the normal prepare path so headers, subtitles and proxies are rebuilt
    // exactly as for a manual reload, with the checkpoint position applied.
    val networkScope = rememberCoroutineScope()
    val checkpointStore = remember { PlaybackCheckpointStore(context) }
    val checkpointMediaId = when {
        plan != null -> plan.progressKey
        isLive -> channels.getOrNull(liveIndex)?.key ?: playbackUrl.orEmpty()
        item != null -> item.playbackKey(activeSeason, activeEpisode)
        else -> playbackUrl.orEmpty()
    }
    val checkpointStreamUrl = current?.url ?: playbackUrl.orEmpty()
    val recoveryHooks = remember {
        object : StreamRecoveryHooks {
            override suspend fun abortActiveProxyStream() {
                networkRecoveryBusy = true
                NativeStreamProxy.abortAllStreams()
            }

            override suspend fun evictHttpPools() {
                withContext(Dispatchers.IO) { Http.evictPools() }
            }

            override fun clearSessionBackoff(host: String) {
                SessionUrlMemory.clearLimitedForHost(host)
            }

            override suspend fun reprepareMedia(
                player: Player,
                checkpoint: PlaybackCheckpoint,
                restorePosition: Boolean
            ) {
                withContext(Dispatchers.Main) {
                    nativeError = null
                    failoverNote = null
                    reconnectNotice = null
                    retryPlanMs = null
                    liveStallRetryMs = null
                    reconnectAttempt = 0
                    pendingSeekMs = if (restorePosition && !checkpoint.isLive) {
                        checkpoint.positionMs.takeIf { it > 0L }
                    } else {
                        null
                    }
                    pendingCheckpointAudio = checkpoint.audioLanguage
                    pendingCheckpointSubtitle = checkpoint.subtitleTrackId
                    recoverySawNotPlaying = false
                    runCatching { player.stop() }
                    reloadToken++
                    recoveryReloadToken = reloadToken
                }
            }
        }
    }
    val networkCoordinator = remember {
        CineStreamNetworkCoordinator(
            context = context,
            checkpointStore = checkpointStore,
            recoveryHooks = recoveryHooks
        )
    }
    val networkState by networkCoordinator.uiState.collectAsState()
    val networkPlayerNow = rememberUpdatedState(playerOrNull)
    var networkJob by remember { mutableStateOf<Job?>(null) }

    fun captureNetworkCheckpoint(player: Player): PlaybackCheckpoint {
        val selectedAudio = audioChoices.firstOrNull { it.isSelected }
        val selectedText = textChoices.firstOrNull { it.selected }
        val audioLanguage = audioPick?.language?.takeIf { it.isNotBlank() }
            ?: selectedAudio?.language?.takeIf { it.isNotBlank() }
        val subtitleTrackId = if (dropSubtitles) {
            null
        } else {
            textPick?.label ?: selectedText?.label
        }
        return networkCoordinator.captureCheckpoint(
            player = player,
            mediaId = checkpointMediaId,
            streamUrl = checkpointStreamUrl,
            isLive = isLive,
            audioLanguage = audioLanguage,
            subtitleTrackId = subtitleTrackId,
            fallbackPositionMs = if (isLive) 0L else lastKnownPositionMs
        )
    }

    val startNetworkReset: (Boolean) -> Unit = { retryNow ->
        val target = playerOrNull
        if (target != null) {
            val checkpoint = captureNetworkCheckpoint(target)
            networkRecoveryBusy = true
            awaitingNetworkReturn = false
            leftForNetworkSettings = false
            returnCheckpoint = null
            networkJob?.cancel()
            networkJob = networkScope.launch {
                networkCoordinator.resetNetworkInApp(target, checkpoint, retryNow)
            }
        }
    }

    val openNetworkSettings: () -> Unit = {
        val target = playerOrNull
        if (target != null) {
            val checkpoint = captureNetworkCheckpoint(target)
            networkRecoveryBusy = true
            awaitingNetworkReturn = true
            leftForNetworkSettings = false
            returnCheckpoint = checkpoint
            networkJob?.cancel()
            networkJob = networkScope.launch {
                val opened = networkCoordinator.openWiFiSettingsWithCheckpoint(checkpoint)
                if (!opened) {
                    awaitingNetworkReturn = false
                    leftForNetworkSettings = false
                    returnCheckpoint = null
                    networkRecoveryBusy = false
                }
            }
        }
    }

    val dismissNetworkBanner: () -> Unit = {
        if (networkState.status == NetworkResetStatus.OFFLINE_FALLBACK_READY) {
            networkRecoveryBusy = false
        }
        networkCoordinator.clearStatusBanner()
    }

    // A persisted checkpoint is scoped to its media and stream, so an old
    // interrupted film never hijacks a different title or live channel.
    LaunchedEffect(playerOrNull, checkpointMediaId, checkpointStreamUrl) {
        val target = playerOrNull ?: return@LaunchedEffect
        val restored = networkCoordinator.restoreCheckpointIfNeeded(
            player = target,
            mediaId = checkpointMediaId,
            streamUrl = checkpointStreamUrl
        ) ?: return@LaunchedEffect
        // The coordinator re-prepares an empty player. A loaded player still
        // holds the old item during a source or episode switch, so force the
        // same fresh prepare path here to apply the restored seek and picks.
        if (target.mediaItemCount > 0) {
            recoveryHooks.reprepareMedia(
                player = target,
                checkpoint = restored,
                restorePosition = !restored.isLive
            )
        }
    }

    // Clear the durable checkpoint only after the post-recovery prepare has
    // actually played. RECONNECTED arrives before the old playback stops, so
    // wait for a not-playing frame and the fresh reload before clearing it.
    LaunchedEffect(
        isPlaying,
        networkState.status,
        recoveryReloadToken,
        preparedReloadToken,
        reloadToken
    ) {
        if (recoveryReloadToken <= 0) return@LaunchedEffect
        if (!isPlaying) {
            recoverySawNotPlaying = true
            return@LaunchedEffect
        }
        if (!recoverySawNotPlaying || preparedReloadToken != reloadToken) {
            return@LaunchedEffect
        }
        if (networkState.status == NetworkResetStatus.RESETTING) return@LaunchedEffect
        networkCoordinator.clearStoredCheckpoint()
        recoveryReloadToken = -1
        recoverySawNotPlaying = false
    }

    // Audio and caption picks from a checkpoint are re-bound after the fresh
    // player publishes tracks; the pick states then survive later rebuilds.
    LaunchedEffect(playerOrNull, tracks, pendingCheckpointAudio, pendingCheckpointSubtitle) {
        val target = playerOrNull ?: return@LaunchedEffect
        val pendingAudio = pendingCheckpointAudio
        val pendingSub = pendingCheckpointSubtitle
        if ((pendingAudio == null && pendingSub == null) || tracks?.groups.isNullOrEmpty()) {
            return@LaunchedEffect
        }
        var changed = false
        val params = target.trackSelectionParameters.buildUpon()
        if (pendingAudio != null) {
            if (audioPick == null) {
                val option = extractAudioTracks(target).firstOrNull {
                    it.language.equals(pendingAudio, ignoreCase = true)
                }
                if (option != null) {
                    audioPick = SavedTrackPick(option.label, option.language.orEmpty())
                    params.setOverrideForType(
                        TrackSelectionOverride(option.trackGroup.mediaTrackGroup, option.trackIndex)
                    )
                    changed = true
                }
            }
            pendingCheckpointAudio = null
        }
        if (pendingSub != null) {
            if (textPick == null && !dropSubtitles && tracks != null) {
                val choice = buildTrackChoices(tracks, C.TRACK_TYPE_TEXT, ::textTrackLabel)
                    .firstOrNull { it.label == pendingSub }
                if (choice != null) {
                    textPick = SavedTrackPick(choice.label, choice.language)
                    params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    params.setOverrideForType(TrackSelectionOverride(choice.group, choice.index))
                    changed = true
                }
            }
            pendingCheckpointSubtitle = null
        }
        if (changed) {
            val updated = params.build()
            if (updated != target.trackSelectionParameters) {
                target.trackSelectionParameters = updated
            }
        }
    }

    DisposableEffect(lifecycleOwner, networkCoordinator) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    if (awaitingNetworkReturn) leftForNetworkSettings = true
                }
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    if (!awaitingNetworkReturn || !leftForNetworkSettings) {
                        return@LifecycleEventObserver
                    }
                    awaitingNetworkReturn = false
                    leftForNetworkSettings = false
                    val checkpoint = returnCheckpoint
                    returnCheckpoint = null
                    val target = networkPlayerNow.value
                    if (checkpoint != null && target != null) {
                        networkJob?.cancel()
                        networkJob = networkScope.launch {
                            networkCoordinator.reconnectAfterSettings(target, checkpoint)
                        }
                    } else {
                        // A recreated activity (or a player about to appear) is
                        // owned by the durable checkpoint restore effect.
                        networkRecoveryBusy = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var infoRows by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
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

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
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
            subtitleChoiceExplicit = true
            textPick = null
            autoCaptionsArmed = false
            onlineSubtitlesOn = false
            preferredAddonSubtitle = null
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

    fun selectAudio(choice: AudioTrackOption) {
        val target = playerOrNull ?: return
        audioPick = SavedTrackPick(choice.label, choice.language.orEmpty())
        target.trackSelectionParameters = target.trackSelectionParameters.buildUpon()
            .setOverrideForType(
                TrackSelectionOverride(choice.trackGroup.mediaTrackGroup, choice.trackIndex)
            )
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
        subtitleChoiceExplicit = true
        val target = playerOrNull
        if (choice == null) {
            textPick = null
            autoCaptionsArmed = false
            dropSubtitles = true
            target?.let {
                it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            }
        } else {
            textPick = SavedTrackPick(choice.label, choice.language)
            autoCaptionsArmed = false
            dropSubtitles = false
            if (target != null) {
                target.trackSelectionParameters = target.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(choice.group, choice.index))
                    .build()
            }
        }
        panel = null
        interaction++
    }

    fun preferredTextChoice(embedded: List<TrackChoice>): TrackChoice? =
        matchingTextChoice(embedded, subtitleOnLanguages)
            ?: embedded.firstOrNull { subtitleLanguageMatches(it.language, "en") }
            ?: embedded.firstOrNull()

    fun loadOnlineSubtitles(pick: AddonSubtitle?) {
        subtitleChoiceExplicit = true
        textPick = null
        autoCaptionsArmed = false
        // Online and local side-loaded tracks share the single side-load slot;
        // the source loaded last wins and the other UI state is cleared.
        externalSubtitleUri = null
        externalSubtitleName = null
        externalSubtitleMime = MimeTypes.APPLICATION_SUBRIP
        onlineSubtitlesOn = true
        preferredAddonSubtitle = pick?.url
            ?: preferredAddonSubtitle?.takeIf { url -> addonSubtitles.any { it.url == url } }
            ?: preferredAddonSubtitles(addonSubtitles, subtitleOnLanguages).firstOrNull()?.url
        dropSubtitles = false
        pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 1_000 }
        reloadToken++
        panel = null
        interaction++
    }

    /**
     * The captions switch turns itself on in this order: an embedded (or VTT)
     * track matching the profile or device language, then a file loaded from
     * disk, then the addon list in the same language order. A stream that has
     * not published its tracks yet arms the switch instead, so the preferred
     * track is selected as soon as it appears; only a ready stream with no
     * tracks at all stays off.
     */
    fun enableCaptions() {
        subtitleChoiceExplicit = true
        val embedded = textChoices
        val preferred = preferredTextChoice(embedded)
        if (preferred != null) {
            selectText(preferred)
            return
        }
        if (externalSubtitleUri != null) {
            textPick = null
            autoCaptionsArmed = false
            dropSubtitles = false
            pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 1_000 }
            reloadToken++
            panel = null
            interaction++
            return
        }
        if (addonSubtitles.isNotEmpty()) {
            loadOnlineSubtitles(pick = null)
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
            .filterNot { it.packageName in settings.disabledExternalPlayers }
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
        wake(OsdFocus.PLAY)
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
                if (info.packageName != packageName &&
                    info.packageName !in settings.disabledExternalPlayers
                ) {
                    add(info.packageName)
                }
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
    var vodHandoffDone by remember(current?.url) { mutableStateOf(false) }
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

    val tintAlpha = (((1f - contrast) * 0.35f) + ((1f - saturation) * 0.25f)).coerceIn(0f, 0.55f)
    val captionStyle = remember(subtitleBackground) { captionStyle(subtitleBackground) }
    val surfaceUpdate = remember { PlayerSurfaceUpdateState() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable(enabled = !channelSidebarOpen)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // The channel sidebar owns the remote while it is open; let its
                // rows take D-pad and Back instead of the player root.
                if (channelSidebarOpen) return@onPreviewKeyEvent false
                val keyCode = event.nativeKeyEvent.keyCode
                // Number-entry zapping: digits accumulate and tune after a pause.
                if (isLive && !osd.isOverflowOpen && !channelSidebarOpen && !showPicker && panel == null) {
                    val digit = when {
                        keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ->
                            ('0' + (keyCode - KeyEvent.KEYCODE_0))
                        keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 ->
                            ('0' + (keyCode - KeyEvent.KEYCODE_NUMPAD_0))
                        else -> null
                    }
                    if (digit != null) {
                        appendNumberDigit(digit)
                        return@onPreviewKeyEvent true
                    }
                    if (keyCode == KeyEvent.KEYCODE_ENTER ||
                        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                        keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    ) {
                        if (numberBuffer.isNotEmpty()) {
                            applyNumberBuffer()
                            return@onPreviewKeyEvent true
                        }
                    }
                }
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    // BACK while locked must not reach BackHandler: dispatching it
                    // drops key focus to the root Box and leaves the pill unfocused
                    // until another key. Consume it and keep the pill focused.
                    if (!osd.locked) return@onPreviewKeyEvent false
                    interaction++
                    runCatching { unlockFocus.requestFocus() }
                    return@onPreviewKeyEvent true
                }
                if (nativeMediaKey(keyCode)) return@onPreviewKeyEvent true
                if (osd.locked) {
                    interaction++
                    // If focus ever lands on the root while locked, any key must
                    // hand it back to the unlock pill instead of doing nothing.
                    runCatching { unlockFocus.requestFocus() }
                    return@onPreviewKeyEvent false
                }
                // Nothing is playing yet: the search overlay owns the remote so
                // its CANCEL is reachable, instead of the OSD behind it.
                if (current == null) return@onPreviewKeyEvent false
                if (osd.isOverflowOpen) {
                    // Overflow rows clamp their own D-pad edges. Any key only
                    // resets the auto-hide clock behind the paused menu.
                    interaction++
                    return@onPreviewKeyEvent false
                }
                if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP || keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
                    // Remote CH+/CH- surf live channels like LEFT/RIGHT.
                    if (!osd.visible) wake(OsdFocus.PLAY)
                    if (isLive) {
                        if (nextUpSlot != null) dismissNextUp()
                        tuneChannel(if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP) 1 else -1)
                    }
                    return@onPreviewKeyEvent true
                }
                if (!osd.visible) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            // LEFT/RIGHT also retire the pills; any key wakes the OSD.
                            wake(OsdFocus.PLAY)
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
                            wake(OsdFocus.PLAY)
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
                                wake(OsdFocus.PLAY)
                                continueResumeOffer()
                            } else if (offer != null && nativeError == null) {
                                wake(OsdFocus.PLAY)
                                playSlot(offer)
                            } else {
                                wake(OsdFocus.PLAY)
                            }
                            true
                        }
                        else -> {
                            wake(OsdFocus.PLAY)
                            true
                        }
                    }
                } else {
                    // Three focus zones: top bar, centre transport and the VOD
                    // bottom bar. Live composes no focusable bottom bar, so DOWN
                    // from the transport dismisses the OSD instead of landing on
                    // an empty zone.
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            when (osdZone) {
                                OsdZone.TOP, null -> {
                                    osdZone = OsdZone.CENTER
                                    osdFocusTarget = OsdFocus.PLAY
                                    runCatching { playFocus.requestFocus() }
                                }
                                OsdZone.CENTER -> {
                                    if (seekEnabled) {
                                        osdZone = OsdZone.BOTTOM
                                        osdFocusTarget = OsdFocus.TIMELINE
                                        runCatching { seekFocus.requestFocus() }
                                    } else if (isLive) {
                                        osdZone = OsdZone.BOTTOM
                                        runCatching { channelsFocus.requestFocus() }
                                    } else {
                                        hideOsd()
                                    }
                                }
                                OsdZone.SKIP -> {
                                    osdZone = OsdZone.BOTTOM
                                    osdFocusTarget = OsdFocus.TIMELINE
                                    runCatching { seekFocus.requestFocus() }
                                }
                                OsdZone.BOTTOM -> hideOsd()
                            }
                            interaction++
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            when (osdZone) {
                                OsdZone.BOTTOM -> {
                                    if (!isLive && skipLabel != null) {
                                        osdZone = OsdZone.SKIP
                                        osdFocusTarget = OsdFocus.SKIP
                                        runCatching { skipFocus.requestFocus() }
                                    } else {
                                        osdZone = OsdZone.CENTER
                                        osdFocusTarget = OsdFocus.PLAY
                                        runCatching { playFocus.requestFocus() }
                                    }
                                }
                                OsdZone.SKIP -> Unit
                                OsdZone.CENTER -> {
                                    osdZone = OsdZone.TOP
                                    osdFocusTarget = OsdFocus.BACK
                                    runCatching { backFocus.requestFocus() }
                                }
                                OsdZone.TOP -> Unit
                                null -> {
                                    osdZone = OsdZone.CENTER
                                    osdFocusTarget = OsdFocus.PLAY
                                    runCatching { playFocus.requestFocus() }
                                }
                            }
                            interaction++
                            true
                        }
                        else -> {
                            if (osdZone == OsdZone.SKIP &&
                                (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                                    keyCode == KeyEvent.KEYCODE_ENTER ||
                                    keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
                            ) {
                                applySkip()
                                interaction++
                                true
                            } else if (osdZone == null) {
                                // Touch wakes the OSD without handing focus to it (touch
                                // mode refuses programmatic focus), so the first remote
                                // key after a tap lands on the transport row.
                                osdZone = OsdZone.CENTER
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
                                if (view.player !== playerOrNull) view.player = playerOrNull
                                val resizeMode = aspectMode.resizeMode
                                if (view.resizeMode != resizeMode) view.resizeMode = resizeMode
                                val newView = surfaceUpdate.view !== view
                                surfaceUpdate.view = view
                                if (newView || surfaceUpdate.captionStyle != captionStyle ||
                                    surfaceUpdate.subtitleScale != subtitleScale
                                ) {
                                    surfaceUpdate.captionStyle = captionStyle
                                    surfaceUpdate.subtitleScale = subtitleScale
                                    view.subtitleView?.apply {
                                        setStyle(captionStyle)
                                        setFractionalTextSize(0.0533f * subtitleScale)
                                    }
                                }
                                // PlayerView creates its SurfaceView in the
                                // constructor, so the QMS request lands on the
                                // surface the first frame will use.
                                seamlessRate.attach(view.videoSurfaceView)
                            },
                            onRelease = { view ->
                                view.player = null
                                if (surfaceUpdate.view === view) {
                                    surfaceUpdate.view = null
                                    surfaceUpdate.captionStyle = null
                                    surfaceUpdate.subtitleScale = Float.NaN
                                }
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
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
                    Spacer(Modifier.height(10.dp))
                    BufferingSpeedLabel()
                }
            }
        }

        if (current != null && searchInProgress && !osd.visible) {
            SearchProgressPill(
                done = searchedCount,
                total = searchSteps.size,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 16.dp, end = 22.dp)
            )
        }

        if (!osd.visible && !osd.locked) {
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
        if (!osd.visible && !osd.locked && nativeError == null) {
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
        if (!osd.visible && !osd.locked && !nextUpCancelled) {
            nextUpOffer?.let { offer ->
                NextUpCard(
                    slot = offer.slot,
                    countdown = offer.countdown,
                    currentPositionMs = if (offer.countdown is NextUpCountdown.Playhead) {
                        positionMs
                    } else {
                        0L
                    },
                    durationMs = durationMs,
                    creditsStartMs = creditsStartMs,
                    isMovie = item?.isSeries != true,
                    isDismissed = nextUpCancelled,
                    onPlayNow = { playSlot(offer.slot) },
                    onDismiss = { dismissNextUp() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = 108.dp)
                )
            }
        }

        val failure = if (exitRequested) null else nativeError
        if (failure != null) {
            // Live switches source on its own; the button is for movies and shows.
            val hasNextSource = errorPanelHasNextSource(isLive, nextFailoverIndex() != null)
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
                        color = MaterialTheme.colorScheme.error,
                        style = CinemaType.SectionTitle
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        failure.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        failure.action,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (failoverNote != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            failoverNote!!,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (failure.kind == FailureKind.NETWORK ||
                        failure.kind == FailureKind.PROVIDER
                    ) {
                        Spacer(Modifier.height(12.dp))
                        NetworkRecoverySection(
                            state = networkState,
                            onResetNetwork = startNetworkReset,
                            onOpenWiFiSettings = openNetworkSettings,
                            onDismissBanner = dismissNetworkBanner,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton(
                            label = "RELOAD",
                            icon = AppIcon.REFRESH,
                            style = TvButtonStyle.PRIMARY,
                            onClick = {
                                networkJob?.cancel()
                                networkJob = null
                                networkRecoveryBusy = false
                                networkCoordinator.clearStatusBanner()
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
                        if (hasNextSource) {
                            TvButton(
                                label = "TRY NEXT SOURCE",
                                icon = AppIcon.NEXT,
                                style = TvButtonStyle.PRIMARY,
                                onClick = {
                                    networkJob?.cancel()
                                    networkJob = null
                                    networkRecoveryBusy = false
                                    networkCoordinator.clearStatusBanner()
                                    failoverNote = null
                                    nativeError = null
                                    reconnectAttempt = 0
                                    reconnectNotice = null
                                    retryPlanMs = null
                                    attemptFailover()
                                }
                            )
                        }
                        if (isLive && channels.size > 1) {
                            TvButton(
                                label = "SKIP TO NEXT",
                                icon = AppIcon.NEXT,
                                style = TvButtonStyle.SECONDARY,
                                onClick = {
                                    networkJob?.cancel()
                                    networkJob = null
                                    networkRecoveryBusy = false
                                    networkCoordinator.clearStatusBanner()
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
                                onClick = {
                                    networkJob?.cancel()
                                    networkJob = null
                                    networkRecoveryBusy = false
                                    networkCoordinator.clearStatusBanner()
                                    openOpenWith()
                                }
                            )
                        }
                    }
                }
            }
        }

        if (failure == null && networkState.status != NetworkResetStatus.IDLE) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                NetworkRecoverySection(
                    state = networkState,
                    onResetNetwork = startNetworkReset,
                    onOpenWiFiSettings = openNetworkSettings,
                    onDismissBanner = dismissNetworkBanner,
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }
        }

        // One status pill: reconnect and failover notices show on the clean
        // surface; the rest belong to the OSD and hide with it.
        val statusPill = reconnectNotice ?: if (current != null && osd.visible) {
            externalMessage ?: failoverNote ?: skipNotice ?: searchStatus
        } else {
            null
        }
        if (failure == null && statusPill != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = 96.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Text(
                    statusPill,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.72f), OsdPillShape)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Composed only while visible: hiding the OSD unmounts every node,
        // including the overflow menu. The PlayerView sits behind this layer
        // and is never rebuilt by an OSD toggle.
        @Composable fun OsdLayer() {
            if (osd.visible && !osd.locked && current != null) {
                PlayerOsd(
                state = osd,
                player = playerOrNull,
                title = headerTitleText,
                isPlaying = isPlaying,
                controlsEnabled = playerOrNull != null,
                seekEnabled = seekEnabled,
                previousEnabled = if (isLive) liveIndex > 0 else previousSlot != null,
                nextEnabled = if (isLive) liveIndex < channels.lastIndex else nextSlot != null,
                nextHighlight = nextHighlight,
                skipLabel = if (isLive) null else skipLabel,
                qualityShown = qualityShown,
                qualityClickable = qualityVisible,
                subtitlesOn = !dropSubtitles,
                aspectRatioLabel = aspectMode.label,
                liveNowTitle = liveNowTitle,
                liveChannelName = liveChannel?.name.orEmpty(),
                liveChannelNumber = if (isLive) liveIndex + 1 else null,
                isScrubbing = isScrubbing,
                scrubFraction = scrubFraction,
                backFocus = backFocus,
                playFocus = playFocus,
                seekFocus = seekFocus,
                skipFocus = skipFocus,
                moreFocus = moreFocus,
                onZoneFocused = { osdZone = it },
                onDismiss = ::hideOsd,
                onBack = { leavePlayer() },
                onQualityOptions = {
                    panel = OsdPanel.QUALITY
                    interaction++
                },
                onQuality = {
                    val exo = playerOrNull as? ExoPlayer
                    when (
                        qualityPillAction(
                            isLive = isLive,
                            sourceChoiceCount = qualityChoices.size,
                            presetSupported = qualityPresetSupported,
                            presetSelected = qualityPreset != StreamQualityPreset.AUTO
                        )
                    ) {
                        // VOD with several sources cycles source quality.
                        QualityPillAction.CYCLE_SOURCE -> {
                            val currentIndex = qualityChoices.indexOfFirst {
                                it.first == currentQuality
                            }
                            val nextIndex = if (currentIndex < 0) {
                                0
                            } else {
                                (currentIndex + 1) % qualityChoices.size
                            }
                            val targetIndex = qualityChoices[nextIndex].second
                            if (targetIndex != optionIndex) {
                                chooseOption(targetIndex, resume = true)
                            } else {
                                interaction++
                            }
                        }
                        // Live, adaptive and limit-pinned streams cycle the
                        // quality preset. ExoPlayer applies the ceiling at once;
                        // VLC and MPV rebuild with the new cap and resume.
                        QualityPillAction.CYCLE_PRESET -> {
                            val next = if (exo != null) {
                                cycleStreamQuality(
                                    exo,
                                    qualityPreset,
                                    qualityPresetChoices,
                                    profile,
                                    droppedFrameCapHeight,
                                    liveRateCapBps
                                )
                            } else {
                                nextQualityPreset(qualityPresetChoices, qualityPreset)
                            }
                            selectQualityPreset(next)
                            interaction++
                        }
                        // Never open an empty quality panel.
                        QualityPillAction.NONE -> interaction++
                    }
                },
                onToggleSubtitles = {
                    if (dropSubtitles) enableCaptions() else selectText(null)
                    interaction++
                },
                onSubtitlesOptions = {
                    panel = OsdPanel.SUBTITLES
                    interaction++
                },
                onCycleAspectRatio = {
                    cycleAspect()
                },
                onLock = ::lockControls,
                onOpenOverflow = ::openOverflow,
                onOpenChannels = if (isLive) ({ channelSidebarOpen = true; channelSidebarOpenToken++; hideOsd() }) else null,
                channelsFocus = channelsFocus,
                onCloseOverflow = ::closeOverflow,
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
                            antiBurstProbe?.onUserSeek(now)
                            healthResetToken++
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
                        healthResetToken++
                        positionMs = target
                        notePlayhead(target)
                        saveProgressThrottled()
                    }
                    isScrubbing = false
                    val now = SystemClock.elapsedRealtime()
                    lastUserSeekAt = now
                    antiBurstProbe?.onUserSeek(now)
                    if (wasPlayingBeforeScrub) active?.play()
                    interaction++
                },
                onSeekRelative = { delta -> seekBy(delta) },
                // Built only while the overflow menu is open.
                overflowItems = {
                    val rows = mutableListOf<OsdOverflowItem>()
                    fun row(
                        glyph: PlayerGlyph,
                        label: String,
                        value: String? = null,
                        closesMenu: Boolean = false,
                        testTag: String? = null,
                        section: String? = null,
                        onSelect: () -> Unit
                    ) {
                        rows += OsdOverflowItem(glyph, label, value, closesMenu, testTag, section, onSelect)
                    }
                    fun confirm(label: String, action: () -> Unit) {
                        overflowConfirmText = label
                        overflowConfirm = action
                    }
                    // Playback
                    row(PlayerGlyph.SOURCES, "Playback source", current?.name ?: "Auto", closesMenu = true, section = "Playback") {
                        showPicker = true
                        interaction++
                    }
                    row(PlayerGlyph.DECODER, "Playback engine", engineLabel(settings.playbackEngine), section = "Playback") {
                        cycleEngine()
                    }
                    if (qualityVisible) {
                        row(PlayerGlyph.ASPECT, "Stream quality", qualityBadge, section = "Playback") {
                            panel = OsdPanel.QUALITY
                            interaction++
                        }
                    }
                    if (!isLive) {
                        row(PlayerGlyph.SPEED, "Playback speed", speedLabel(playbackSpeed), section = "Playback") {
                            cyclePlaybackSpeed()
                        }
                    }
                    row(PlayerGlyph.EXTERNAL, "Open in external player", closesMenu = true, section = "Playback") { openOpenWith() }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        row(PlayerGlyph.PIP, "Picture in picture", closesMenu = true, section = "Playback") { enterPip() }
                    }
                    // Audio
                    row(PlayerGlyph.AUDIO, "Audio & sound", audioChoices.firstOrNull { it.isSelected }?.label ?: "Auto", section = "Audio") {
                        panel = OsdPanel.TOOLS
                        interaction++
                    }
                    row(PlayerGlyph.SUBTITLES, "Subtitles", if (!dropSubtitles) "On" else "Off", section = "Audio") {
                        panel = OsdPanel.SUBTITLES
                        interaction++
                    }
                    // Stream
                    if (proxyCapable) {
                        row(PlayerGlyph.BOOST, "Stream route", when {
                            transportMode == TransportMode.DIRECT -> "Direct"
                            transportMode == TransportMode.PROXY -> "Proxy"
                            proxyStreamId != null -> "Auto · Proxy"
                            else -> "Auto · Direct"
                        }, section = "Stream") {
                            panel = OsdPanel.TRANSPORT
                            interaction++
                        }
                    }
                    if (isLive) {
                        row(PlayerGlyph.FORWARD, "Jump to live", "Live edge", closesMenu = true, section = "Stream") {
                            if (jumpToLiveEdge(playerOrNull, isLive, userRequested = true)) {
                                antiBurstProbe?.onUserSeek(SystemClock.elapsedRealtime())
                                healthResetToken++
                                externalMessage = "Jumped to live"
                            }
                            interaction++
                        }
                    }
                    row(PlayerGlyph.RELOAD, "Reload stream", closesMenu = true, section = "Stream") {
                        confirm("Reload the stream?") {
                            pendingSeekMs = if (isLive) null else resumePosition().takeIf { it > 1_000 }
                            reconnectAttempt = 0
                            reconnectNotice = null
                            retryPlanMs = null
                            reloadToken++
                            interaction++
                        }
                    }
                    // Info
                    row(PlayerGlyph.INFO, "Stream info", "Codec & bitrate", section = "Info") {
                        panel = OsdPanel.INFO
                        interaction++
                    }
                    row(PlayerGlyph.STATS, "Stats for nerds", "Live counters", section = "Info") {
                        panel = OsdPanel.STATS
                        interaction++
                    }
                    if (isLive) {
                        row(PlayerGlyph.GUIDE, "Program guide", closesMenu = true, testTag = "overflow-program-guide", section = "Info") {
                            showEpgInfo = true
                        }
                    }
                    row(PlayerGlyph.TIMER, "Sleep timer", sleepTimerLabel, section = "Info") {
                        cycleSleepTimer()
                    }
                    // Network
                    row(PlayerGlyph.NETWORK, "Network", closesMenu = false, testTag = "overflow-network", section = "Network") {
                        panel = OsdPanel.NETWORK
                        interaction++
                    }
                    // System
                    row(PlayerGlyph.LOCK, "Lock controls", closesMenu = true, section = "System") { lockControls() }
                    rows
                },
                modifier = Modifier.fillMaxSize()
            )
            }
        }
        if (overflowConfirm != null) {
            Dialog(onDismissRequest = { overflowConfirm = null }) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .clip(RoundedCornerShape(CinemaDimens.CardRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(overflowConfirmText, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvButton(label = "CONFIRM", style = TvButtonStyle.PRIMARY, compact = true, onClick = {
                            overflowConfirm?.invoke()
                            overflowConfirm = null
                        })
                        TvButton(label = "CANCEL", style = TvButtonStyle.GHOST, compact = true, onClick = { overflowConfirm = null })
                    }
                }
            }
        }
        if (showEpgInfo) {
            Dialog(
                onDismissRequest = { showEpgInfo = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 480.dp)
                            .glassSurface(shape = RoundedCornerShape(CinemaDimens.ControlRadius), focused = false)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Program guide",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val channel = liveChannel
                        if (channel == null || !isLive) {
                            Text("No live channel", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        } else {
                            Text(channel.name, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            val nowNext = liveGuide.nowNext(channel.epgId, channel.name)
                            if (nowNext?.now == null && nowNext?.next == null) {
                                Text("No program information", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                            nowNext?.now?.let { p ->
                                Text("Now: ${p.title}", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                                Text(
                                    "${formatEpgTime(p.startMs)} – ${formatEpgTime(p.stopMs)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                                p.description?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 3)
                                }
                            }
                            nowNext?.next?.let { p ->
                                Text("Next: ${p.title}", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                                Text(
                                    "${formatEpgTime(p.startMs)} – ${formatEpgTime(p.stopMs)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Text(
                            text = "Close",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.End)
                                .clickable { showEpgInfo = false }
                                .padding(8.dp)
                        )
                    }
                }
            }
        }
        OsdLayer()

        trickplayText?.takeIf { !osd.visible }?.let { hint ->
            Text(
                text = hint,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 48.dp, bottom = 56.dp)
                    .glassSurface(
                        shape = OsdPillShape,
                        base = MaterialTheme.colorScheme.surfaceContainerHigh,
                        sheen = 0.5f
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }

        if (osd.locked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
                    .pointerInput(Unit) {
                        detectTapGestures { osd.visible = true }
                    }
            )
            UnlockButton(
                focusRequester = unlockFocus,
                onUnlock = {
                    osd.locked = false
                    osd.visible = true
                    osdFocusTick++
                    interaction++
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(28.dp)
            )
        }

        if (channelSidebarOpen) {
            ChannelSidebar(
                openToken = channelSidebarOpenToken,
                channels = channels,
                currentIndex = liveIndex,
                nowTitle = sidebarNowTitle,
                onSelect = { index ->
                    tuneTo(index)
                },
                onClose = {
                    channelSidebarOpen = false
                    osdFocusTarget = OsdFocus.CHANNELS
                    if (!osd.visible) {
                        osd.visible = true
                        osdZone = OsdZone.BOTTOM
                        interaction++
                    }
                    osdFocusTick++
                }
            )
        }
    }

    val activePanel = panel
    val infoFirstFocus = remember { FocusRequester() }
    // A panel dialog sits in its own window; when it closes over an open
    // overflow menu, hand focus back to that menu instead of dropping it.
    LaunchedEffect(activePanel) {
        if (activePanel == null && osd.isOverflowOpen) osd.overflowFocusTick++
    }
    if (activePanel != null) {
        OsdPanelDialog(
            title = when (activePanel) {
                OsdPanel.SUBTITLES -> "Subtitles & captions"
                OsdPanel.TOOLS -> "Audio & sound"
                OsdPanel.QUALITY -> "Stream quality"
                OsdPanel.TRANSPORT -> "Stream route"
                OsdPanel.INFO -> "Stream info"
                OsdPanel.STATS -> "Playback stats"
                OsdPanel.NETWORK -> "Network"
            },
            onDismiss = {
                panel = null
                if (!osd.visible) wake(OsdFocus.PLAY) else osdFocusTick++
            },
            initialFocus = when (activePanel) {
                OsdPanel.INFO -> infoFirstFocus
                else -> null
            }
        ) {
            when (activePanel) {
                OsdPanel.SUBTITLES -> {
                    val onlineActive = onlineSubtitlesOn && !dropSubtitles && textPick == null
                    val externalActive = externalSubtitleUri != null && !dropSubtitles &&
                        textPick == null && !onlineSubtitlesOn
                    val autoSelected = !dropSubtitles && textPick == null &&
                        textChoices.none { it.selected } &&
                        !onlineSubtitlesOn && externalSubtitleUri == null
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(
                            label = "Off",
                            selected = dropSubtitles,
                            onClick = { selectText(null) }
                        )
                        Chip(
                            label = "ON · auto",
                            selected = autoSelected,
                            onClick = { enableCaptions() }
                        )
                    }
                    textChoices.forEach { choice ->
                        val active = choice.selected && !dropSubtitles
                        Chip(
                            label = choice.label + if (active) "  ·  ON" else "",
                            selected = active,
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
                        style = if (externalActive) TvButtonStyle.PRIMARY else TvButtonStyle.SECONDARY,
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
                    val preferredAddons = remember(addonSubtitles, subtitleOnLanguages) {
                        preferredAddonSubtitles(addonSubtitles, subtitleOnLanguages)
                    }
                    if (preferredAddons.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        TvButton(
                            label = when {
                                onlineActive -> "ONLINE SUBTITLES · ON (${preferredAddons.size})"
                                onlineSubtitlesOn -> "TURN ON ONLINE SUBTITLES (${preferredAddons.size})"
                                else -> "LOAD ${preferredAddons.size} ONLINE SUBTITLES"
                            },
                            glyph = "☁",
                            style = if (onlineActive) TvButtonStyle.PRIMARY else TvButtonStyle.SECONDARY,
                            compact = true,
                            onClick = { loadOnlineSubtitles(pick = null) }
                        )
                        // Preferred-language addon entries are one-press
                        // choices once loaded; picking one re-prepares the same
                        // source with that track as the default.
                        preferredAddons.take(6).forEach { subtitle ->
                            Chip(
                                label = subtitle.label?.take(34)
                                    ?: "${subtitle.lang.uppercase(Locale.ROOT).ifBlank { "Subtitles" }} · ${subtitle.url.substringAfterLast('/').take(24)}",
                                selected = onlineActive && preferredAddonSubtitle == subtitle.url,
                                onClick = { loadOnlineSubtitles(pick = subtitle) }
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    val applySubtitleSync: (Long) -> Unit = { requested ->
                        val result = planSubtitleSync(
                            currentMs = subtitleSyncMs,
                            requestedMs = requested,
                            hasPlayer = playerOrNull != null,
                            isNative = playerOrNull is NativeEnginePlayer,
                            isLive = isLive,
                            positionMs = if (isLive || playerOrNull == null) 0L else resumePosition()
                        )
                        if (result.offsetMs != subtitleSyncMs) {
                            subtitleSyncMs = result.offsetMs
                            subtitleTiming.offsetMs = result.offsetMs
                            subtitleOffsets?.record(offsetKey, result.offsetMs)
                            if (result.reload) {
                                pendingSeekMs = result.seekMs
                                reloadToken++
                            }
                            interaction++
                        }
                    }
                    SectionRow("Subtitle sync")
                    StepperRow(
                        label = "Offset",
                        value = formatSubtitleSync(subtitleSyncMs),
                        onDecrease = { applySubtitleSync(subtitleSyncMs - SUBTITLE_SYNC_STEP_MS) },
                        onIncrease = { applySubtitleSync(subtitleSyncMs + SUBTITLE_SYNC_STEP_MS) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(
                            label = "Reset sync",
                            selected = subtitleSyncMs == 0L,
                            onClick = { applySubtitleSync(0L) }
                        )
                    }
                    Text(
                        "Positive values show subtitles later · 0.5 s per step",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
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
                OsdPanel.TOOLS -> {
                    SectionRow("Audio track")
                    Chip(
                        label = "Auto · ABR preferred",
                        selected = audioChoices.none { it.isSelected },
                        onClick = { autoAudio() }
                    )
                    audioChoices.forEach { choice ->
                        Chip(
                            label = choice.label + if (choice.isSelected) "  ·  ON" else "",
                            selected = choice.isSelected,
                            onClick = { selectAudio(choice) }
                        )
                    }
                    if (audioChoices.isEmpty()) {
                        Text("No switchable audio tracks in this stream.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Chip(
                        label = "Stereo downmix " + if (settings.forceStereoDownmix) "ON" else "OFF",
                        selected = settings.forceStereoDownmix,
                        onClick = { toggleStereoDownmix() }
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                    SectionRow("Picture & sound")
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
                    SectionRow("Disable / override")
                    Chip(
                        label = if (dropSubtitles) "Subtitles dropped" else "Drop subtitles",
                        selected = dropSubtitles,
                        onClick = {
                            if (dropSubtitles) enableCaptions() else selectText(null)
                        }
                    )
                    Chip(
                        label = "Lock touch / controls",
                        selected = osd.locked,
                        onClick = { lockControls() }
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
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
                OsdPanel.QUALITY -> {
                    if (qualityPresetSupported) {
                        SectionRow(if (isLive) "Live quality limit" else "Stream quality")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            qualityPresetChoices.forEach { preset ->
                                Chip(
                                    label = preset.badge +
                                        if (qualityPreset == preset) "  ·  ON" else "",
                                    selected = qualityPreset == preset,
                                    onClick = {
                                        selectQualityPreset(preset)
                                        (playerOrNull as? ExoPlayer)?.let { exo ->
                                            applyVideoCeiling(
                                                exo,
                                                effectiveVideoCeiling(
                                                    preset,
                                                    profile,
                                                    droppedFrameCapHeight,
                                                    liveRateCapBps
                                                )
                                            )
                                        }
                                        interaction++
                                    }
                                )
                            }
                        }
                        Text(
                            when {
                                isLive && nativePlayerActive ->
                                    "Caps the live stream at this rendition. VLC and MPV reload " +
                                        "the stream at the new limit; Auto lets the engine use " +
                                        "the full ladder."
                                isLive ->
                                    "Caps the live stream at this rendition and remembers your choice. " +
                                        "The live guard protects this quality; Auto lets it use the full " +
                                        "ladder."
                                nativePlayerActive ->
                                    "Caps the stream at this rendition. VLC and MPV reload the " +
                                        "stream at the new limit; Auto lets the engine use the " +
                                        "full ladder."
                                else ->
                                    "Caps the stream at this rendition. Auto lets the player use " +
                                        "the full ladder."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    if (qualityChoices.isNotEmpty()) {
                        SectionRow(if (qualityPresetSupported) "Source quality" else "Stream quality")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            qualityChoices.forEach { (label, index) ->
                                Chip(
                                    label = label + if (label == currentQuality) "  ·  ON" else "",
                                    selected = label == currentQuality,
                                    onClick = {
                                        panel = null
                                        if (index != optionIndex) chooseOption(index, resume = true)
                                    }
                                )
                            }
                        }
                        Text(
                            "Switches to the best playable source carrying that resolution. " +
                                "Playback resumes at the current position.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    val exo = playerOrNull as? ExoPlayer
                    if (exo != null && videoTracks.size > 1) {
                        SectionRow("Video track")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip(
                                label = "Auto (adaptive)" + if (videoPick == null) "  ·  ON" else "",
                                selected = videoPick == null,
                                onClick = {
                                    videoPick = null
                                    val params = exo.trackSelectionParameters.buildUpon()
                                        .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                        .build()
                                    if (params != exo.trackSelectionParameters) {
                                        exo.trackSelectionParameters = params
                                    }
                                    interaction++
                                }
                            )
                            videoTracks.forEach { option ->
                                val active = videoPick == option.label && option.selected
                                Chip(
                                    label = option.label + if (active) "  ·  ON" else "",
                                    selected = active,
                                    onClick = {
                                        val params = exo.trackSelectionParameters.buildUpon()
                                            .setOverrideForType(
                                                TrackSelectionOverride(option.group, option.trackIndex)
                                            )
                                            .build()
                                        if (params != exo.trackSelectionParameters) {
                                            exo.trackSelectionParameters = params
                                        }
                                        videoPick = option.label
                                        interaction++
                                    }
                                )
                            }
                        }
                        Text(
                            "Pins one video track. Auto returns to adaptive selection. " +
                                "A quality preset press clears the pinned track.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Playing ${if (proxyStreamId != null) "through the proxy" else "direct"}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    if (!engineCanDirect) {
                        Text(
                            "This engine cannot open this stream directly (HTTPS or required " +
                                "headers), so playback stays on the proxy in every mode.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        add("Playback health" to (lastHealthIssue?.kind?.label ?: "OK"))
                        add(
                            "Health events" to buildString {
                                append("drift ${PlaybackTelemetry.count(PlaybackTelemetry.Counter.HEALTH_DRIFT)}")
                                append(" · jump ${PlaybackTelemetry.count(PlaybackTelemetry.Counter.HEALTH_DISCONTINUITY)}")
                                append(" · audio ${PlaybackTelemetry.count(PlaybackTelemetry.Counter.HEALTH_AUDIO_UNDERRUN)}")
                            }
                        )
                        add(
                            "Recoveries" to "${PlaybackTelemetry.count(PlaybackTelemetry.Counter.RECOVERY_ATTEMPT)} tried · " +
                                "${PlaybackTelemetry.count(PlaybackTelemetry.Counter.RECOVERY_PANEL)} panel(s)"
                        )
                        add(
                            "Proxy events" to buildString {
                                append("cache ${PlaybackTelemetry.count(PlaybackTelemetry.Counter.PROXY_PLAYLIST_CACHE_HIT)}")
                                append(
                                    " · blocked " +
                                        (PlaybackTelemetry.count(PlaybackTelemetry.Counter.PROXY_MEMORY_GONE) +
                                            PlaybackTelemetry.count(PlaybackTelemetry.Counter.PROXY_MEMORY_LIMITED))
                                )
                                append(" · leases ${PlaybackTelemetry.count(PlaybackTelemetry.Counter.PROXY_LEASE_RELEASED)}")
                            }
                        )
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
                        "Media3 counters refresh every second. Proxy and recovery counters cover this app launch.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
                OsdPanel.NETWORK -> {
                    TvButton(
                        label = "RESET NETWORK",
                        style = TvButtonStyle.SECONDARY,
                        compact = true,
                        onClick = {
                            overflowConfirmText = "Reset the network?"
                            overflowConfirm = {
                                if (!networkRecoveryBusy) {
                                    startNetworkReset(false)
                                    panel = null
                                }
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    TvButton(
                        label = "WI-FI SETTINGS",
                        style = TvButtonStyle.SECONDARY,
                        compact = true,
                        onClick = {
                            if (!networkRecoveryBusy) {
                                openNetworkSettings()
                                panel = null
                            }
                        }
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
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp
                            )
                            Text(
                                "Reading stream metadata…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        rows.forEachIndexed { index, (label, value) ->
                            InfoRow(
                                label = label,
                                value = value,
                                focusRequester = if (index == 0) infoFirstFocus else null,
                                copyable = label == "URL"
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
                if (!osd.visible) wake(OsdFocus.PLAY) else osdFocusTick++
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
                if (!osd.visible) wake(OsdFocus.PLAY) else osdFocusTick++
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

private fun speedLabel(speed: Float): String {
    val text = if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()
    return "${text}×"
}

private fun engineLabel(engine: PlaybackEngine): String = when (engine) {
    PlaybackEngine.AUTO -> "Auto"
    PlaybackEngine.BUILT_IN -> "Media3"
    PlaybackEngine.EXTERNAL -> "External"
    PlaybackEngine.VLC -> "VLC"
    PlaybackEngine.MPV -> "MPV"
}

/** Short top-bar chip: FHD, HD, 4K… from the source tag or the decoded frame size. */
private fun compactQualityBadge(label: String?, size: IntSize): String {
    val text = label?.trim().orEmpty()
    if (text.isNotEmpty() && !text.equals("AUTO", ignoreCase = true)) {
        return when (text.lowercase(Locale.ROOT)) {
            "8k", "4320p" -> "8K"
            "4k", "2160p" -> "4K"
            "1440p", "qhd" -> "QHD"
            "1080p", "fhd" -> "FHD"
            "720p", "hd" -> "HD"
            "576p", "540p", "480p", "360p", "240p", "sd" -> "SD"
            else -> text.uppercase(Locale.ROOT).take(5)
        }
    }
    return when {
        size.height >= 2000 -> "4K"
        size.height >= 1000 -> "FHD"
        size.height >= 700 -> "HD"
        size.height > 0 -> "SD"
        else -> "AUTO"
    }
}

@Composable
private fun SectionRow(label: String) {
    Text(
        text = label.uppercase(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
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
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, modifier = Modifier.weight(1f))
        TvButton("–", onDecrease, style = TvButtonStyle.SECONDARY, compact = true)
        Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
                shape = OsdControlShape,
                focused = focused,
                base = MaterialTheme.colorScheme.surfaceContainerHighest,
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
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            modifier = Modifier.width(72.dp)
        )
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(8.dp)
                .clip(OsdSliderShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            val half = maxWidth / 2
            Box(
                Modifier
                    .offset(x = if (normalized >= 0f) half else half + half * normalized)
                    .width(half * abs(normalized).coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .background(if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer)
            )
            Box(
                Modifier
                    .offset(x = half)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.onSurfaceVariant)
            )
        }
        Text(
            text = String.format(Locale.US, "%+.1f dB", db),
            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                .background(Color.Black.copy(alpha = 0.82f))
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .widthIn(max = 780.dp)
                    .fillMaxWidth(0.8f)
                    .heightIn(max = minOf(640.dp, (LocalConfiguration.current.screenHeightDp * 0.8f).dp))
                    .glassSurface(
                        shape = OsdCardShape,
                        base = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .padding(22.dp)
                    .verticalScroll(rememberScrollState())
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .onFocusChanged { if (it.hasFocus) focusSettled = true },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, style = CinemaType.SectionTitle)
                content()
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
                if (isActivateKey(event.key)) {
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
                shape = OsdPillShape,
                focused = holding,
                base = Color.Black.copy(alpha = 0.55f),
                tint = if (holding) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIconGlyph(icon = AppIcon.LOCK, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
        Text(
            text = if (holding) "HOLD TO UNLOCK…" else "HOLD OK TO UNLOCK",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(120.dp)
                .height(4.dp)
                .clip(OsdTrackShape)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(holdProgress)
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

private fun subtitleConfiguration(
    subtitle: AddonSubtitle,
    target: SeriesEpisodeTarget? = null,
    default: Boolean = false
): MediaItem.SubtitleConfiguration {
    val prepared = SubtitleUris.prepare(subtitle.url, target = target, headers = subtitle.headers)
    val builder = MediaItem.SubtitleConfiguration.Builder(Uri.parse(prepared))
        .setMimeType(subtitleMimeType(prepared))
        .setLanguage(SubtitleLanguages.code(subtitle.lang))
        .setId("addon:${subtitle.url}")
    if (default) builder.setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
    subtitle.label?.takeIf { it.isNotBlank() }?.let { builder.setLabel(it.take(48)) }
    return builder.build()
}

private fun preferredAddonSubtitles(
    addons: List<AddonSubtitle>,
    languages: List<String>
): List<AddonSubtitle> {
    val matched = languages.flatMap { code ->
        addons.filter { subtitleLanguageMatches(it.lang, code) }
    }.distinctBy { it.url }
    if (matched.isNotEmpty()) return matched
    val english = addons.filter { subtitleLanguageMatches(it.lang, "en") }
    return english.ifEmpty { addons }
}

private fun subtitleMimeType(url: String): String {
    if (SubtitleUris.isZipScheme(url)) return MimeTypes.APPLICATION_SUBRIP
    val target = SubtitleUris.decode(url) ?: url
    val path = target.substringBefore('?').substringBefore('#').lowercase()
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
    qualityPreset: StreamQualityPreset,
    drm: DrmConfig? = null,
    subtitlesDisabled: Boolean = false,
    subtitleLanguage: String? = null,
    subtitleTiming: SubtitleTiming,
    eqState: EqState,
    gainState: GainState,
    pipeHeaders: Map<String, String> = emptyMap()
): BuiltPlayer {
    // Native engines take their caches, request headers and quality ceiling as
    // constructor arguments, which is why the profile fields and the preset sit
    // in the rebuild key for VLC and MPV but not for Media3.
    val native = when (profile.engine) {
        PlaybackEngine.VLC -> nativeEngine("VLC", drm) {
            val resolution = nativeVlcResolution(profile, qualityPreset)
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
                resolution.maxWidth,
                resolution.maxHeight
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
                    profile.window.backBufferMs,
                    nativeMpvHlsBitrate(profile, qualityPreset),
                    profile.amlogicFix
                )
            } else {
                null
            }
        }
        PlaybackEngine.AUTO, PlaybackEngine.BUILT_IN, PlaybackEngine.EXTERNAL -> null
    }
    native?.let { engine ->
        // Native engines read the disabled flag from trackParameters during
        // startEngine (for side-loaded subtitles), so seed it here instead of
        // leaving the default (text enabled) behind an "Off" caption state.
        runCatching {
            engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitlesDisabled)
                .build()
        }
    }
    return native?.let { BuiltPlayer(it) } ?: buildExoPlayer(
        context = context,
        profile = profile,
        drm = drm,
        subtitlesDisabled = subtitlesDisabled,
        subtitleLanguage = subtitleLanguage,
        subtitleTiming = subtitleTiming,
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

private const val PLAYBACK_HEALTH_SAMPLE_MS = 1_000L

/**
 * Samples the running player once a second and sends every reported issue to
 * [onIssue]. The baseline restarts when [player], [probe], [monitor] or
 * [resetKey] changes, so a user seek, scrub, live jump or reload is not
 * reported as an unwanted playhead jump. Native engines have no Media3
 * counters, so their samples still carry only the playhead and speed.
 */
@Composable
private fun PlaybackHealthWatcher(
    player: Player?,
    probe: PlaybackHealthProbe,
    monitor: PlaybackHealthMonitor,
    resetKey: Int,
    onIssue: (PlaybackHealthIssue) -> Unit
) {
    val report by rememberUpdatedState(onIssue)
    LaunchedEffect(player, probe, monitor, resetKey) {
        monitor.reset()
        if (player == null) return@LaunchedEffect
        while (isActive) {
            delay(PLAYBACK_HEALTH_SAMPLE_MS)
            val sample = runCatching {
                PlaybackHealthSample(
                    wallMs = SystemClock.elapsedRealtime(),
                    positionMs = player.currentPosition,
                    playing = player.isPlaying,
                    speed = player.playbackParameters.speed,
                    audioUnderruns = probe.audioUnderruns,
                    droppedFrames = probe.droppedFrames,
                    videoFrameProcessingOffsetUs = probe.videoFrameProcessingOffsetUs,
                    renderedVideoFrames = probe.renderedVideoFrames,
                    softwareDecoder = probe.softwareDecoder
                )
            }.getOrNull() ?: continue
            val issue = monitor.sample(sample)
            if (issue != null) report(issue)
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
    subtitleTiming: SubtitleTiming,
    eqState: EqState,
    gainState: GainState,
    pipeHeaders: Map<String, String> = emptyMap()
): BuiltPlayer {
    CinemaRenderersFactory.logFfmpegAvailability()
    Log.i(
        "StreamLine:audio",
        "Sink plan · ${AudioAuditProbe.describeSink(context, profile.downmixStereo, profile.normalizeVolume)}"
    )

    fun dataSource(client: okhttp3.OkHttpClient): OkHttpDataSource.Factory {
        // Pipe headers ride on a derived client keyed by their own map, so they
        // are sent on the manifest, redirects and every segment/chunk without
        // being duplicated by the default request properties below.
        val derivedClient = PipedHeaderClients.clientFor(client, pipeHeaders)
        val factory = OkHttpDataSource.Factory(derivedClient)
        // The remaining headers (UA, addon headers and browser defaults) stay
        // dynamic through the default request properties, which liveHeaders can
        // update without rebuilding the player.
        val remainingHeaders = profile.headers.filter { (name, _) ->
            pipeHeaders.keys.none { it.equals(name, ignoreCase = true) }
        }
        factory.setDefaultRequestProperties(
            requestProperties(profile.userAgent, remainingHeaders)
        )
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
            val remainingHeaders = headers.filter { (name, _) ->
                pipeHeaders.keys.none { it.equals(name, ignoreCase = true) }
            }
            val properties = requestProperties(userAgent, remainingHeaders)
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
    val loadSettings = loadControlSettings(profile, plan)
    Log.i(
        "StreamLine:player",
        "Load control · ${if (profile.adaptive) "adaptive" else "progressive"} · " +
            "${loadSettings.minBufferMs}/${loadSettings.maxBufferMs} ms · " +
            "start ${loadSettings.bufferForPlaybackMs} ms · " +
            "re-buffer ${loadSettings.bufferForPlaybackAfterRebufferMs} ms · " +
            "back ${loadSettings.backBufferMs} ms · " +
            "keyframe ${loadSettings.retainBackBufferFromKeyframe} · " +
            "target ${loadSettings.targetBufferBytes} B · " +
            "time priority ${loadSettings.prioritizeTimeOverSizeThresholds}"
    )
    plan.budget?.let { budget ->
        Log.i("StreamLine:player", "Byte cap · ${describeByteBudget(budget)}")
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

    // Every value below comes from [loadSettings], which is unit-tested: the
    // planned time window, the byte target (unbounded means Int.MAX_VALUE,
    // because C.LENGTH_UNSET still gives Media3 a ~137–200 MiB track-based
    // target), the back buffer + keyframe retention, and time priority (off
    // when a byte budget must bind).
    val baseLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            loadSettings.minBufferMs,
            loadSettings.maxBufferMs,
            loadSettings.bufferForPlaybackMs,
            loadSettings.bufferForPlaybackAfterRebufferMs
        )
        .setTargetBufferBytes(loadSettings.targetBufferBytes)
        // Evict media behind the playhead once it is older than the back buffer.
        // Old segments are released from memory continuously, which stops long
        // live sessions from exhausting RAM on 32-bit boxes.
        .setBackBuffer(
            loadSettings.backBufferMs,
            loadSettings.retainBackBufferFromKeyframe
        )
        .setPrioritizeTimeOverSizeThresholds(loadSettings.prioritizeTimeOverSizeThresholds)
        .build()
    // A bounded low-RAM budget cannot hold the reference gate at a higher
    // measured peak. Keep the stock control for unbounded devices, and clamp
    // the start/re-buffer gate for bounded ones without rebuilding the player.
    val loadControl = if (plan.budget != null) {
        PeakAwareLoadControl(
            base = baseLoadControl,
            forwardBudgetBytes = plan.forwardBudgetBytes,
            plannedStartGateMs = loadSettings.bufferForPlaybackMs,
            plannedRebufferGateMs = loadSettings.bufferForPlaybackAfterRebufferMs,
            targetBufferBytes = loadSettings.targetBufferBytes
        )
    } else {
        baseLoadControl
    }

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
        policy = loadPolicy,
        subtitleParserFactory = OffsetSubtitleParserFactory(
            DefaultSubtitleParserFactory(),
            subtitleTiming
        ),
        subtitleUserAgent = profile.userAgent,
        subtitleHeaders = profile.headers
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

/**
 * Re-resolves a saved pick against the track list a player instance reports.
 * Matching on the picker's own label keeps menu and reload consistent, and a
 * track that vanished in the new instance simply leaves the default in place.
 */
private fun savedTextTrackOverride(
    tracks: Tracks,
    pick: SavedTrackPick
): TrackSelectionOverride? {
    val match = buildTrackChoices(tracks, C.TRACK_TYPE_TEXT, ::textTrackLabel)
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

internal fun isRawMpegTs(
    url: String?,
    contentType: String?,
    resolvedKind: StreamKind?
): Boolean {
    if (resolvedKind != null) return false
    val type = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    // Never treat an HLS or DASH manifest as a raw MPEG-TS feed, even when a
    // provider mislabels the Content-Type.
    if (type.contains("mpegurl") || type.contains("dash") || type.contains("xml")) return false
    val path = url?.substringBefore('?')?.substringBefore('#')?.lowercase().orEmpty()
    if (path.contains(".m3u") || path.contains(".mpd") || path.contains("mpegurl")) return false
    if (type == "video/mpeg" || type == "video/mp2t") return true
    val extension = path.substringAfterLast('.')
    return path.endsWith("mpegts") ||
        extension == "ts" || extension == "m2ts" || extension == "mts"
}

private fun mediaFileName(url: String?, fallback: String): String {
    val segment = url?.let { runCatching { Uri.parse(it).lastPathSegment }.getOrNull() }
    val decoded = segment?.let { runCatching { Uri.decode(it) }.getOrNull() }
        ?.takeIf { it.isNotBlank() }
    return decoded ?: fallback
}

/** What the stats panel shows: the counters plus the codecs actually opened. */
private data class OsdStats(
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
                        color = MaterialTheme.colorScheme.primary,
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
                    color = if (!inProgress && playableCount == 0) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (inProgress) "CANCEL stops the search and returns to the title."
                    else "CANCEL returns to the title without starting playback.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        StreamSearchPhase.FOUND -> MaterialTheme.colorScheme.tertiary
        StreamSearchPhase.SEARCHING -> MaterialTheme.colorScheme.primary
        StreamSearchPhase.EMPTY -> MaterialTheme.colorScheme.onSurfaceVariant
        StreamSearchPhase.FAILED -> MaterialTheme.colorScheme.error
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            if (step.phase == StreamSearchPhase.SEARCHING) {
                CircularProgressIndicator(
                    Modifier.size(if (dense) 11.dp else 13.dp),
                    color = MaterialTheme.colorScheme.primary,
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
            color = MaterialTheme.colorScheme.onSurface,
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
            color = if (step.phase == StreamSearchPhase.FOUND) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant,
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
                shape = OsdPillShape,
                base = MaterialTheme.colorScheme.surfaceContainerHigh,
                sheen = 0.5f
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            Modifier.size(12.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 1.5.dp
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "SEARCHING SOURCES · $done/$total",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private data class EpisodeSlot(
    val season: Int,
    val number: Int,
    val title: String?,
    val stillUrl: String? = null,
    val runtimeMinutes: Int? = null,
    val overview: String? = null
)

private const val NEXT_UP_SECONDS = 8

/** How the offered next episode is timed. */
private sealed interface NextUpCountdown {
    /** Credits offer: hand off when the playhead reaches [dueAtMs]. */
    data class Playhead(val dueAtMs: Long) : NextUpCountdown

    /** End-of-file offer: wall-clock countdown until [deadlineMs] on the elapsed clock. */
    data class WallClock(val deadlineMs: Long, val totalMs: Long) : NextUpCountdown
}

private data class UpNextOffer(
    val slot: EpisodeSlot,
    val countdown: NextUpCountdown
)

/** Remembers what was last written to a PlayerView so updates skip equal values. */
private class PlayerSurfaceUpdateState {
    var view: PlayerView? = null
    var captionStyle: CaptionStyleCompat? = null
    var subtitleScale: Float = Float.NaN
}

@Composable
private fun BufferingSpeedLabel() {
    val bps by produceState(PlaybackBandwidth.estimateBps()) {
        while (isActive) {
            value = PlaybackBandwidth.estimateBps()
            delay(1_000L)
        }
    }
    Text(
        text = formatKbps(bps),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun NextUpCard(
    slot: EpisodeSlot,
    countdown: NextUpCountdown,
    currentPositionMs: Long,
    durationMs: Long,
    creditsStartMs: Long?,
    isMovie: Boolean,
    isDismissed: Boolean,
    onPlayNow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Wall-clock countdowns tick inside the card, so the player root stays idle
    // while the last frame is parked.
    val wallInitial = if (countdown is NextUpCountdown.WallClock) {
        val remaining = (countdown.deadlineMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        calculateUpNextState(
            currentPositionMs = countdown.totalMs - remaining,
            durationMs = countdown.totalMs,
            creditsStartMs = 0L,
            isMovie = false,
            isDismissed = isDismissed
        )
    } else {
        null
    }
    val wallState by produceState(
        initialValue = wallInitial,
        key1 = countdown,
        key2 = isDismissed
    ) {
        val wall = countdown as? NextUpCountdown.WallClock ?: return@produceState
        while (true) {
            val remaining = (wall.deadlineMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            value = calculateUpNextState(
                currentPositionMs = wall.totalMs - remaining,
                durationMs = wall.totalMs,
                creditsStartMs = 0L,
                isMovie = false,
                isDismissed = isDismissed
            )
            if (remaining <= 0L) break
            delay(250L)
        }
    }
    val state = when (countdown) {
        is NextUpCountdown.Playhead -> calculateUpNextState(
            currentPositionMs = currentPositionMs,
            durationMs = durationMs,
            creditsStartMs = creditsStartMs,
            isMovie = isMovie,
            isDismissed = isDismissed
        )
        is NextUpCountdown.WallClock -> wallState ?: UpNextState()
    }
    Column(
        modifier
            .width(240.dp)
            .glassSurface(
                shape = OsdControlShape,
                base = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                targetWidth = 480,
                targetHeight = 218,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(NextUpScrimBrush)
            )
            Text(
                "UP NEXT",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.55f), OsdPillShape)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "S${slot.season} E${slot.number}",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                formatRuntime(slot.runtimeMinutes)?.let { runtime ->
                    Spacer(Modifier.width(8.dp))
                    Text(
                        runtime,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Text(
                slot.title?.takeIf { it.isNotBlank() } ?: "Next episode",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            slot.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                Spacer(Modifier.height(4.dp))
                Text(
                    overview,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Playing next in ${state.remainingSeconds}s",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        .background(MaterialTheme.colorScheme.primary)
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                shape = OsdControlShape,
                base = MaterialTheme.colorScheme.surfaceContainerHigh,
                sheen = 0.6f
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            "BACK IN THE APP PLAYER",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "Paused at $clock",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "The other player may have played further.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

private fun matchingTextChoice(
    choices: List<TrackChoice>,
    languages: List<String>
): TrackChoice? {
    for (wanted in languages) {
        choices.firstOrNull { subtitleLanguageMatches(it.language, wanted) }?.let { return it }
    }
    return null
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

/** Preferred subtitle track: the preferred languages, then English, then any. */
private fun preferredTextOverride(
    tracks: Tracks,
    languageCodes: List<String>
): TrackSelectionOverride? {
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
    languageCodes.forEach { code ->
        pick { language -> subtitleLanguageMatches(language, code) }?.let { return it }
    }
    return pick { language -> subtitleLanguageMatches(language, "en") }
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
                    stillUrl = episode.stillUrl,
                    runtimeMinutes = episode.runtimeMinutes,
                    overview = episode.overview.takeIf { it.isNotBlank() }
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
        rows += "URL" to url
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
private class HandoffProof {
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
