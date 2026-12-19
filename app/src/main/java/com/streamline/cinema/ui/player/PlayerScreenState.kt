package com.streamline.cinema.ui.player

import android.net.Uri
import com.streamline.cinema.data.EpgGuide
import com.streamline.cinema.data.LiveChannel
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.AddonSubtitle
import com.streamline.cinema.data.SourceResolution
import com.streamline.cinema.data.PlaybackOption
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.StreamBadgeCatalog
import com.streamline.cinema.data.ExternalPlayerInfo
import com.streamline.cinema.data.DrmConfig
import com.streamline.cinema.data.StreamMeta

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.IntSize
import androidx.media3.common.Tracks
import com.streamline.cinema.data.SkipSegments
import com.streamline.cinema.data.StreamSearchStep

internal class PlayerScreenState {
    var item: CatalogItem? = null
    var season: Int? = null
    var episode: Int? = null
    var episodeTitle: String? = null
    var directUrl: String? = null
    var directHeaders: Map<String, String> = emptyMap()
    var directDrm: DrmConfig? = null
    var directMeta: StreamMeta = StreamMeta()
    var startPositionOverrideMs: Long? = null
    var fallbackTitle: String = ""
    var channels: List<LiveChannel> = emptyList()
    var channelIndex: Int = 0
    var activeEpisode: MutableState<Int>? = null
    var activeEpisodeTitle: MutableState<String?>? = null
    var activeSeason: MutableState<Int>? = null
    var addonOptions: MutableState<List<PlaybackOption>>? = null
    var addonSubtitles: MutableState<List<AddonSubtitle>>? = null
    var aspectMode: MutableState<AspectMode>? = null
    var audioAudit: MutableState<AudioAudit?>? = null
    var audioPick: MutableState<SavedTrackPick?>? = null
    var autoCaptionsArmed: MutableState<Boolean>? = null
    var autoHandoff: MutableState<Boolean>? = null
    var awaitingPick: MutableState<Boolean>? = null
    var backFocused: MutableState<Boolean>? = null
    var bps: MutableState<Long>? = null
    var brightness: MutableState<Float>? = null
    var buffering: MutableState<Boolean>? = null
    var cancelled: MutableState<Boolean>? = null
    var carryOverPositionMs: MutableState<Long>? = null
    var channelOption: MutableState<PlaybackOption?>? = null
    var channelResolving: MutableState<Boolean>? = null
    var contrast: MutableState<Float>? = null
    var decoderMode: MutableState<DecoderType>? = null
    var directFailed: MutableState<Boolean>? = null
    var directRoute: MutableState<Boolean>? = null
    var discoveredSource: MutableState<SourceResolution?>? = null
    var dockFocused: MutableState<Boolean>? = null
    var dropSubtitles: MutableState<Boolean>? = null
    var droppedFrameCapHeight: MutableState<Int>? = null
    var durationMs: MutableState<Long>? = null
    var eqCustom: MutableState<Boolean>? = null
    var eqLevels: MutableState<List<Int>>? = null
    var eqPreset: MutableState<Int>? = null
    var externalMessage: MutableState<String?>? = null
    var externalSubtitleMime: MutableState<String>? = null
    var externalSubtitleName: MutableState<String?>? = null
    var externalSubtitleUri: MutableState<Uri?>? = null
    var failedIndices: MutableState<Set<Int>>? = null
    var failoverNote: MutableState<String?>? = null
    var focusSettled: MutableState<Boolean>? = null
    var focused: MutableState<Boolean>? = null
    var gesturesEnabled: MutableState<Boolean>? = null
    var handoffLabel: MutableState<String?>? = null
    var handoffQueue: MutableState<List<String?>>? = null
    var handoffStep: MutableState<Int>? = null
    var handoffTarget: MutableState<PlaybackOption?>? = null
    var healthIssue: MutableState<String?>? = null
    var holdProgress: MutableState<Float>? = null
    var holding: MutableState<Boolean>? = null
    var infoRows: MutableState<List<Pair<String, String>>?>? = null
    var interaction: MutableState<Int>? = null
    var isPlaying: MutableState<Boolean>? = null
    var isScrubbing: MutableState<Boolean>? = null
    var lastRecoveryAt: MutableState<Long>? = null
    var lastScrubSeekAt: MutableState<Long>? = null
    var lastUserSeekAt: MutableState<Long>? = null
    var liveEdgeRecoveries: MutableState<Int>? = null
    var liveGuide: MutableState<EpgGuide>? = null
    var liveIndex: MutableState<Int>? = null
    var liveStallRetryMs: MutableState<Long?>? = null
    var locked: MutableState<Boolean>? = null
    var nativeError: MutableState<PlaybackFailure?>? = null
    var nativeFallback: MutableState<Boolean>? = null
    var nextUpCancelled: MutableState<Boolean>? = null
    var nextUpOffer: MutableState<UpNextOffer?>? = null
    var nightMode: MutableState<Boolean>? = null
    var onlineSubtitlesOn: MutableState<Boolean>? = null
    var openWithError: MutableState<String?>? = null
    var openWithOpen: MutableState<Boolean>? = null
    var openWithPlayers: MutableState<List<ExternalPlayerInfo>>? = null
    var openWithTarget: MutableState<PlaybackOption?>? = null
    var optionIndex: MutableState<Int>? = null
    var osdFocusTarget: MutableState<OsdFocus>? = null
    var osdVisible: MutableState<Boolean>? = null
    var panel: MutableState<OsdPanel?>? = null
    var pendingProxyVerdict: MutableState<Boolean>? = null
    var pendingSeekMs: MutableState<Long?>? = null
    var preferredAddonSubtitle: MutableState<String?>? = null
    var proxyFallback: MutableState<Boolean>? = null
    var proxyStreamId: MutableState<String?>? = null
    var qualityCap: MutableState<Int>? = null
    var reconnectAttempt: MutableState<Int>? = null
    var reconnectNotice: MutableState<String?>? = null
    var reloadToken: MutableState<Int>? = null
    var resumeAfterOpenWith: MutableState<Boolean>? = null
    var resumeOfferAtMs: MutableState<Long?>? = null
    var resumeOnStart: MutableState<Boolean>? = null
    var retryPlanMs: MutableState<Long?>? = null
    var saturation: MutableState<Float>? = null
    var scrubFraction: MutableState<Float>? = null
    var searchCompleted: MutableState<Boolean>? = null
    var searchInProgress: MutableState<Boolean>? = null
    var searchSteps: MutableState<List<StreamSearchStep>>? = null
    var segmentsResolved: MutableState<Boolean>? = null
    var settledBuffer: MutableState<BufferSelection>? = null
    var showPicker: MutableState<Boolean>? = null
    var skipFocused: MutableState<Boolean>? = null
    var skipNotice: MutableState<String?>? = null
    var skipNoticeTick: MutableState<Int>? = null
    var skipSegments: MutableState<SkipSegments?>? = null
    var stallWatchToken: MutableState<Int>? = null
    var startOverrideApplied: MutableState<Boolean>? = null
    var startOverrideMs: MutableState<Long?>? = null
    var subtitleBackground: MutableState<Int>? = null
    var subtitleScale: MutableState<Float>? = null
    var textPick: MutableState<SavedTrackPick?>? = null
    var timelineFocused: MutableState<Boolean>? = null
    var tracks: MutableState<Tracks?>? = null
    var transportMode: MutableState<TransportMode>? = null
    var trickplayText: MutableState<String?>? = null
    var trickplayTick: MutableState<Int>? = null
    var tunedIndex: MutableState<Int>? = null
    var value: MutableState<OsdStats>? = null
    var videoPixelSize: MutableState<IntSize>? = null
    var vodHandoffDone: MutableState<Boolean>? = null
    var volumePercent: MutableState<Int>? = null
    var wasPlayingBeforeScrub: MutableState<Boolean>? = null
    var context: Any? = null
    var activity: Any? = null
    var app: Any? = null
    var repository: Any? = null
    var settingsStore: Any? = null
    var activeProfile: Any? = null
    var firstEpisodeSlot: Any? = null
    var firstSeasonNumber: Any? = null
    var plan: Any? = null
    var progressPlan: Any? = null
    var progressEpisodeTitle: Any? = null
    var progressSaveThrottle: Any? = null
    var isLive: Any? = null
    var manualSourcePick: Any? = null
    var baseOptions: Any? = null
    var addonsEnabled: Any? = null
    var preferredSourceLanguage: Any? = null
    var offeredOptions: Any? = null
    var options: Any? = null
    var sourcesHiddenByLimits: Any? = null
    var handoffProof: Any? = null
    var eqState: Any? = null
    var gainState: Any? = null
    var current: Any? = null
    var currentQuality: Any? = null
    var qualityChoices: Any? = null
    var liveQualityChoices: Any? = null
    var qualityCapLabel: Any? = null
    var qualityLabel: Any? = null
    var qualityVisible: Any? = null
    var title: Any? = null
    var playbackUrl: Any? = null
    var fileName: Any? = null
    var episodeSlots: Any? = null
    var slotIndex: Any? = null
    var previousSlot: Any? = null
    var nextSlot: Any? = null
    var nextSlotLatest: Any? = null
    var nextUpSlot: Any? = null
    var introDb: Any? = null
    var nativeRequired: Any? = null
    var playbackHeaders: Any? = null
    var playbackDrm: Any? = null
    var playbackKind: Any? = null
    var proxyCapable: Any? = null
    var forcedEngine: Any? = null
    var multicastGroup: Any? = null
    var transportOrigin: Any? = null
    var originVerdict: Any? = null
    var lowRamDevice: Any? = null
    var bufferSelection: Any? = null
    var profileAdaptive: Any? = null
    var profile: Any? = null
    var playerInstanceKey: Any? = null
    var builtPlayer: Any? = null
    var playerOrNull: Any? = null
    var engineCanDirect: Any? = null
    var seamlessRate: Any? = null
    var playbackStatsListener: Any? = null
    var decoderProbe: Any? = null
    var osdStats: Any? = null
    var proxyTrips: Any? = null
    var creditsStartMs: Any? = null
    var upNextState: Any? = null
    var holdPlaybackLocks: Any? = null
    var lifecycleOwner: Any? = null
    var liveChannel: Any? = null
    var liveProgram: Any? = null
    var playFocus: Any? = null
    var seekFocus: Any? = null
    var skipFocus: Any? = null
    var backFocus: Any? = null
    var rootFocus: Any? = null
    var unlockFocus: Any? = null
    var seekEnabled: Any? = null
    var skipOffer: Any? = null
    var fallbackIntroEndMs: Any? = null
    var fallbackIntroActive: Any? = null
    var skipLabel: Any? = null
    var skipHint: Any? = null
    var skipTargetMs: Any? = null
    var nextHighlight: Any? = null
    var displayPosition: Any? = null
    var anyDialog: Any? = null
    var clockFormatter: Any? = null
    var headerTitleText: Any? = null
    var episodeRuntimeMinutes: Any? = null
    var lengthLabel: Any? = null
    var headerMeta: Any? = null
    var searchedCount: Any? = null
    var searchStatus: Any? = null
    var audioChoices: Any? = null
    var textChoices: Any? = null
    var subtitlePicker: Any? = null
    var tintAlpha: Any? = null
    var captionStyle: Any? = null
    var activePanel: Any? = null
    var overflowFirstFocus: Any? = null
    var infoFirstFocus: Any? = null

    var badgeCatalog: StreamBadgeCatalog? = null
    var chooseOption: ((Int, Boolean) -> Unit)? = null
    var setTransportMode: ((TransportMode) -> Unit)? = null
    var wake: ((OsdFocus) -> Unit)? = null
    var cancelPrePlay: (() -> Unit)? = null

    var settings: AppSettings? = null
    var hideOsd: (() -> Unit)? = null
    var setSubtitleScale: ((Float) -> Unit)? = null
    var setSubtitleBackdrop: ((Int) -> Unit)? = null
    var toggleStereoDownmix: (() -> Unit)? = null
    var toggleVolumeNormalization: (() -> Unit)? = null
    var resumePosition: (() -> Long)? = null

    var bufferedMs: MutableState<Long>? = null
    var clockText: MutableState<String>? = null
    var lastKnownPositionMs: MutableState<Long>? = null
    var liveNowMs: MutableState<Long>? = null
    var networkBps: MutableState<Long>? = null
    var positionMs: MutableState<Long>? = null

    var continueResumeOffer: (() -> Unit)? = null
    var cycleAspect: (() -> Unit)? = null
    var cycleDecoder: (() -> Unit)? = null
    var dismissNextUp: (() -> Unit)? = null
    var dismissResumeOffer: (() -> Unit)? = null
    var forceStereoDownmix: (() -> Unit)? = null
    var leavePlayer: (() -> Unit)? = null
    var nativeMediaKey: ((Int) -> Boolean)? = null
    var normalizeVolume: (() -> Unit)? = null
    var notePlayhead: ((Long) -> Unit)? = null
    var playSlot: ((EpisodeSlot) -> Unit)? = null
    var restartResumeOffer: (() -> Unit)? = null
    var saveProgressThrottled: (() -> Unit)? = null
    var seekBy: ((Long) -> Unit)? = null
    var showTrickplay: ((Long) -> Unit)? = null
    var tuneChannel: ((Int) -> Unit)? = null
}
