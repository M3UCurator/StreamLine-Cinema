package com.streamline.cinema.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.PlayerActivity
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.CinemaProfile
import com.streamline.cinema.data.LiveChannel
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.data.PlaybackOption
import com.streamline.cinema.data.ProviderTile
import com.streamline.cinema.data.UpdateRelease
import com.streamline.cinema.data.WatchProgress
import com.streamline.cinema.ui.RESUME_CONFIRM_MIN_POSITION_MS
import com.streamline.cinema.ui.shouldConfirmResume
import com.streamline.cinema.ui.screens.DetailScreen
import com.streamline.cinema.ui.screens.FavoritesScreen
import com.streamline.cinema.ui.screens.HomeScreen
import com.streamline.cinema.ui.screens.ImportScreen
import com.streamline.cinema.ui.screens.KidsCurationScreen
import com.streamline.cinema.ui.screens.LibraryScreen
import com.streamline.cinema.ui.screens.LiveScreen
import com.streamline.cinema.ui.screens.PinDialog
import com.streamline.cinema.ui.screens.PlayroomScreen
import com.streamline.cinema.ui.screens.ProfileGateScreen
import com.streamline.cinema.ui.screens.ProfilePinDialog
import com.streamline.cinema.ui.screens.ProviderScreen
import com.streamline.cinema.ui.screens.SettingsScreen
import com.streamline.cinema.StreamLineApp
import com.streamline.cinema.ui.player.shouldWaitForLiveRefresh
import com.streamline.cinema.ui.player.liveContinueAllowed
import com.streamline.cinema.ui.player.liveContinueResumePosition
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: CinemaViewModel) {
    val settings by vm.settings.collectAsState()
    val updateState by vm.update.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    val approvedLiveIds by vm.kidsMode.approved.collectAsState()
    val context = LocalContext.current
    val view = LocalView.current
    var tab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    // Playroom and Import are hidden routes; back returns to the page that opened them.
    var hiddenReturnTab by rememberSaveable { mutableStateOf(AppTab.MOVIES) }
    var detail by remember { mutableStateOf<CatalogItem?>(null) }
    // "Browse by Provider" page opened from the Home row; back returns to Home.
    var providerBrowse by remember { mutableStateOf<ProviderTile?>(null) }
    var lastBackAt by remember { mutableStateOf(0L) }
    var profileGateOpen by rememberSaveable { mutableStateOf(true) }
    var profileChosen by rememberSaveable { mutableStateOf(false) }
    var pendingProfile by remember { mutableStateOf<CinemaProfile?>(null) }
    // A restricted tab waiting on the parental PIN while a Kids profile is active.
    var pendingLockedTab by remember { mutableStateOf<AppTab?>(null) }
    var kidsCurationOpen by remember { mutableStateOf(false) }
    var settingsFocusTick by remember { mutableIntStateOf(0) }
    var profileGateFocusTick by remember { mutableIntStateOf(0) }
    var pendingPlay by remember { mutableStateOf<PlayRequest?>(null) }
    var dismissedUpdateTag by rememberSaveable { mutableStateOf<String?>(null) }
    val focusMemory = remember { FocusMemory() }
    val screenState = remember { ScreenStateStore() }
    // Cancelling a PIN dialog must hand focus back to the bar control that opened it.
    var barRestoreTarget by remember { mutableStateOf<String?>(null) }
    var barRestoreTick by remember { mutableIntStateOf(0) }
    // Home owns the focus entry point; the top bar and a closing profile gate
    // both need to reach it.
    val homeEntryFocus = remember { FocusRequester() }
    var homeFocusTick by remember { mutableIntStateOf(0) }
    fun closeDetail() {
        detail = null
        focusMemory.requestRestore()
    }

    fun closeProvider() {
        providerBrowse = null
        // Back lands on the provider tile the viewer came from.
        focusMemory.requestRestore("home.providers")
    }

    // The gate holds focus while it is open; removing it leaves nothing focused,
    // so Home has to claim focus again or the D-pad goes dead.
    fun closeProfileGate() {
        profileGateOpen = false
        profileChosen = true
        homeFocusTick++
    }

    fun launchPlayer(item: CatalogItem, season: Int?, episode: Int?, title: String?, startMs: Long?) {
        PlayerActivity.launch(
            context = context,
            item = item,
            season = season,
            episode = episode,
            episodeTitle = title,
            startPositionMs = startMs
        )
    }

    fun applyProfile(target: CinemaProfile) {
        vm.switchProfile(target.id)
        closeProfileGate()
        tab = AppTab.HOME
        detail = null
    }

    fun selectProfile(target: CinemaProfile) {
        val switching = target.id != profile.id
        // Adult profiles are PIN-protected. Leaving Kids Mode keeps the same PIN
        // check, including a switch to another Kids profile.
        val needsPin = switching && (profile.isKids || !target.isKids)
        if (needsPin) {
            pendingProfile = target
            return
        }
        applyProfile(target)
    }

    // Search, imports and settings sit behind the parental PIN while a Kids
    // profile is active; every route funnels through here so none can slip by.
    fun openTab(target: AppTab) {
        val locked = vm.activeProfile.value.isKids &&
            (target == AppTab.SETTINGS || target == AppTab.PLAYROOM || target == AppTab.IMPORT)
        if (locked) pendingLockedTab = target else tab = target
    }

    fun openSearch() {
        if (tab != AppTab.PLAYROOM) hiddenReturnTab = tab
        openTab(AppTab.PLAYROOM)
    }

    fun resolveResume(request: PlayRequest, resume: Boolean) {
        launchPlayer(
            request.item,
            request.season,
            request.episode,
            request.title,
            if (resume) request.progress.positionMs else 0L
        )
        pendingPlay = null
    }

    BackHandler(enabled = profileGateOpen) {
        if (profileChosen) closeProfileGate()
    }
    BackHandler(enabled = !profileGateOpen && detail != null) { closeDetail() }
    BackHandler(enabled = !profileGateOpen && detail == null && providerBrowse != null) {
        closeProvider()
    }
    BackHandler(enabled = !profileGateOpen && detail == null && providerBrowse == null && tab in hiddenTabs) { tab = hiddenReturnTab }
    BackHandler(enabled = !profileGateOpen && detail == null && providerBrowse == null && tab !in hiddenTabs && tab != AppTab.HOME) {
        tab = AppTab.HOME
    }
    BackHandler(enabled = !profileGateOpen && detail == null && providerBrowse == null && tab == AppTab.HOME) {
        val now = System.currentTimeMillis()
        if (now - lastBackAt <= 2_000L) {
            (context as? Activity)?.finish()
        } else {
            lastBackAt = now
            Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
        }
    }

    val openPlayer: (CatalogItem, Int?, Int?, String?) -> Unit = { item, season, episode, title ->
        val entry = vm.resumeEntryFor(item, season, episode)
        when {
            entry == null -> launchPlayer(item, season, episode, title, null)
            shouldConfirmResume(entry, System.currentTimeMillis()) ->
                pendingPlay = PlayRequest(item, season, episode, title, entry)
            entry.isResumable && entry.positionMs > RESUME_CONFIRM_MIN_POSITION_MS ->
                launchPlayer(item, season, episode, title, entry.positionMs)
            else -> launchPlayer(item, season, episode, title, null)
        }
    }

    val launchLive: (PlaybackOption, String, List<LiveChannel>, Int, Long) -> Unit =
        { option, title, channels, index, startMs ->
            PlayerActivity.launchUrl(
                context = context,
                url = option.url,
                title = title,
                headers = option.headers,
                channels = channels,
                channelIndex = index,
                drm = option.drm,
                meta = option.meta,
                startPositionMs = startMs
            )
        }

    val uiSounds = remember(settings.uiSounds) { UiSounds(view, settings.uiSounds) }

    CompositionLocalProvider(
        LocalPosterStyle provides PosterStyle(
            orientation = settings.posterOrientation,
            size = settings.posterSize
        ),
        LocalFocusMemory provides focusMemory,
        LocalScreenState provides screenState,
        LocalUiSounds provides uiSounds
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .onFocusChanged { focusMemory.appFocused = it.hasFocus }
        ) {
            // The gate is opaque and modal, so the shell behind it is not
            // composed at all. That keeps its background screens from
            // restoring focus while the gate is up (the D-pad would navigate
            // an invisible page), and skips the ambient blur until it closes.
            if (!profileGateOpen) {
                // Detail is a full page, not an overlay: the tab shell is not
                // composed while it is open. That keeps hidden tab controls and
                // the top bar out of the D-pad focus path, and makes returning
                // from the player land on the detail page only.
                if (detail == null && providerBrowse != null) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        ProviderScreen(
                            vm = vm,
                            provider = providerBrowse!!,
                            onBack = { closeProvider() },
                            onOpenDetail = { detail = it }
                        )
                    }
                } else if (detail == null) {
                AmbientGlassBackdrop()
                // Tabs swap instantly: a crossfade delays the first frame of the
                // new page, and on a TV the only thing the user asked for is the
                // page to be there.
                val activeTab = tab
                val body: @Composable () -> Unit = {
                    when (activeTab) {
                        AppTab.HOME -> HomeScreen(
                            vm = vm,
                            onOpenDetail = { detail = it },
                            onPlay = openPlayer,
                            onOpenProvider = { provider ->
                                focusMemory.record("home.providers", provider.id.toString())
                                providerBrowse = provider
                            },
                            onContinueLive = { channelId ->
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                                    // Use the cached channel when possible so OK responds instantly;
                                    // only force a refresh when the channel is not already loaded.
                                    val cached = vm.live.value.allChannels.firstOrNull { it.key == channelId }
                                        ?: vm.live.value.channels.firstOrNull { it.key == channelId }
                                    val channel = cached ?: run {
                                        vm.refreshLive(force = true)
                                        // Give the refresh a moment to flip `loading` to true.
                                        kotlinx.coroutines.delay(100)
                                        val deadline = System.currentTimeMillis() + 5000
                                        while (shouldWaitForLiveRefresh(vm.live.value.loading, System.currentTimeMillis(), deadline)) {
                                            kotlinx.coroutines.delay(50)
                                        }
                                        vm.live.value.allChannels.firstOrNull { it.key == channelId }
                                            ?: vm.live.value.channels.firstOrNull { it.key == channelId }
                                    }
                                    if (channel == null) return@launch
                                    if (!liveContinueAllowed(profile.isKids, approvedLiveIds, channel.key)) return@launch
                                    val entry = (context.applicationContext as StreamLineApp).container.liveContinue.load()
                                    val resumePosition = if (entry != null && entry.channelId == channelId) liveContinueResumePosition(entry.savedAtMs, System.currentTimeMillis(), entry.positionMs) else -1L
                                    vm.resolveLive(channel) { option ->
                                        if (option != null) {
                                            PlayerActivity.launchUrl(
                                                context = context,
                                                url = option.url,
                                                title = channel.name,
                                                headers = option.headers,
                                                channels = vm.live.value.allChannels,
                                                channelIndex = vm.live.value.allChannels.indexOfFirst { it.key == channel.key }.coerceAtLeast(0),
                                                drm = option.drm,
                                                meta = option.meta,
                                                startPositionMs = resumePosition
                                            )
                                        }
                                    }
                                }
                            },
                            onNavigate = { openTab(it) },
                            onOpenProfiles = { profileGateOpen = true },
                            entryFocus = homeEntryFocus,
                            focusSignal = homeFocusTick,
                            focusReady = !profileGateOpen
                        )
                        AppTab.MOVIES -> LibraryScreen(
                            vm = vm,
                            type = MediaType.MOVIE,
                            onOpenDetail = { detail = it },
                            onImport = {
                                hiddenReturnTab = AppTab.MOVIES
                                openTab(AppTab.IMPORT)
                            }
                        )
                        AppTab.SHOWS -> LibraryScreen(
                            vm = vm,
                            type = MediaType.TV,
                            onOpenDetail = { detail = it },
                            onImport = {
                                hiddenReturnTab = AppTab.SHOWS
                                openTab(AppTab.IMPORT)
                            }
                        )
                        AppTab.LIVE -> LiveScreen(
                            vm = vm,
                            onPlay = launchLive,
                            onOpenSettings = { openTab(AppTab.SETTINGS) }
                        )
                        AppTab.FAVORITES -> FavoritesScreen(
                            vm = vm,
                            onOpenDetail = { detail = it }
                        )
                        AppTab.PLAYROOM -> PlayroomScreen(
                            vm = vm,
                            onOpenDetail = { detail = it },
                            onPlay = openPlayer,
                            onOpenSettings = { openTab(AppTab.SETTINGS) },
                            onPlayLive = launchLive
                        )
                        AppTab.IMPORT -> ImportScreen(
                            vm = vm,
                            onOpenPlayroom = {
                                // Back from the Playroom must return to Import, not to
                                // whatever hiddenReturnTab happened to remember.
                                hiddenReturnTab = AppTab.IMPORT
                                openTab(AppTab.PLAYROOM)
                            }
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            vm = vm,
                            onPreviewStream = { url, title ->
                                PlayerActivity.launchUrl(context, url, title)
                            },
                            onCurateKids = { kidsCurationOpen = true },
                            onKidsModeEnabled = {
                                homeFocusTick++
                                tab = AppTab.HOME
                            },
                            focusSignal = settingsFocusTick
                        )
                    }
                }
                // Home owns the full canvas so its hero runs edge to edge behind
                // the bar. The other tabs keep their content clear of the bar.
                if (activeTab == AppTab.HOME) {
                    body()
                } else {
                    Box(Modifier.fillMaxSize().padding(top = CinemaDimens.TopBarHeight)) {
                        body()
                    }
                }

            TopTabBar(
                selected = tab,
                onSelect = { openTab(it) },
                profileName = profile.name,
                profileAvatar = profile.avatarIndex,
                onProfileClick = { profileGateOpen = true },
                onSearchClick = if (profile.isKids) null else ({ openSearch() }),
                downFocusRequester = if (tab == AppTab.HOME) homeEntryFocus else null,
                restoreTarget = barRestoreTarget,
                restoreTick = barRestoreTick,
                modifier = Modifier.align(Alignment.TopCenter)
            )

                } else {
                    detail?.let { item ->
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            DetailScreen(
                                vm = vm,
                                seed = item,
                                onBack = { closeDetail() },
                                onPlay = openPlayer,
                                onOpenRelated = { related -> detail = related }
                            )
                        }
                    }
                }
            }

            if (profileGateOpen) {
                ProfileGateScreen(
                    vm = vm,
                    canDismiss = profileChosen,
                    focusSignal = profileGateFocusTick,
                    onClose = { closeProfileGate() },
                    onPicked = { picked ->
                        if (picked.id == profile.id) {
                            closeProfileGate()
                        } else {
                            selectProfile(picked)
                        }
                    }
                )
            }

            if (kidsCurationOpen) {
                KidsCurationScreen(
                    vm = vm,
                    onClose = {
                        kidsCurationOpen = false
                        settingsFocusTick++
                    }
                )
            }
        }
    }

    pendingProfile?.let { target ->
        val fromKids = profile.isKids
        ProfilePinDialog(
            title = if (fromKids) "Leave Kids profile" else "Adult profile is locked",
            message = if (fromKids) {
                "Enter the parental PIN to leave the Kids profile."
            } else {
                "Enter the parental PIN to open ${target.name}."
            },
            onDismiss = {
                pendingProfile = null
                if (profileGateOpen) {
                    profileGateFocusTick++
                } else {
                    barRestoreTarget = "profile"
                    barRestoreTick++
                }
            },
            onSubmit = { pin ->
                val ok = vm.kidsMode.verifyPin(pin)
                if (ok) {
                    pendingProfile = null
                    applyProfile(target)
                }
                ok
            }
        )
    }

    pendingLockedTab?.let { target ->
        val title = when (target) {
            AppTab.PLAYROOM -> "Search is locked"
            AppTab.IMPORT -> "Imports are locked"
            AppTab.SETTINGS -> "Settings are locked"
            else -> "Parental approval required"
        }
        PinDialog(
            title = title,
            message = "Kids Mode is on. Enter the parental PIN to continue.",
            onDismiss = {
                pendingLockedTab = null
                barRestoreTarget = if (target in primaryTabs) target.name else tab.name
                barRestoreTick++
            },
            onSubmit = { pin ->
                val ok = vm.kidsMode.verifyPin(pin)
                if (ok) {
                    pendingLockedTab = null
                    tab = target
                }
                ok
            }
        )
    }

    pendingPlay?.let { request ->
        ResumePromptDialog(
            request = request,
            onResume = { resolveResume(request, resume = true) },
            onStartOver = { resolveResume(request, resume = false) },
            onDismiss = {
                pendingPlay = null
                focusMemory.requestRestore()
            }
        )
    }

    val pendingUpdate = updateState.release
    LaunchedEffect(updateState.installStarted) {
        if (updateState.installStarted) dismissedUpdateTag = pendingUpdate?.tag
    }
    // Never cover the profile gate, a resume prompt or the kids curation flow;
    // the offer waits until the main UI is interactive again.
    if (pendingUpdate != null &&
        pendingUpdate.tag != dismissedUpdateTag &&
        !profileGateOpen &&
        pendingPlay == null &&
        !kidsCurationOpen
    ) {
        UpdatePromptDialog(
            release = pendingUpdate,
            downloading = updateState.downloading,
            progress = updateState.progress,
            error = updateState.error,
            onInstall = { vm.downloadAndInstallUpdate() },
            onLater = { dismissedUpdateTag = pendingUpdate.tag }
        )
    }
}

private data class PlayRequest(
    val item: CatalogItem,
    val season: Int?,
    val episode: Int?,
    val title: String?,
    val progress: WatchProgress
)

@Composable
private fun ResumePromptDialog(
    request: PlayRequest,
    onResume: () -> Unit,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit
) {
    val progress = request.progress
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        runCatching { primaryFocus.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .glassSurface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(CinemaDimens.CardRadius),
                    base = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                .padding(26.dp)
        ) {
            Text(
                text = request.item.title,
                color = MaterialTheme.colorScheme.onSurface,
                style = CinemaType.SectionTitle
            )
            Text(
                text = buildString {
                    append(progress.resumeLabel)
                    progress.episodeTitle?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = CinemaType.BodySmall
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .height(3.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.fraction)
                        .background(MaterialTheme.colorScheme.primary)
                        .height(3.dp)
                )
            }
            Text(
                text = "${formatPromptTime(progress.positionMs)} of ${formatPromptTime(progress.durationMs)} watched",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = CinemaType.BodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 20.dp)
            ) {
                TvButton(
                    label = "RESUME",
                    icon = AppIcon.PLAY,
                    style = TvButtonStyle.PRIMARY,
                    onClick = onResume,
                    focusRequester = primaryFocus
                )
                TvButton("START OVER", onStartOver, style = TvButtonStyle.SECONDARY)
                TvButton("CANCEL", onDismiss, style = TvButtonStyle.GHOST)
            }
        }
    }
}

private fun formatPromptTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

@Composable
private fun UpdatePromptDialog(
    release: UpdateRelease,
    downloading: Boolean,
    progress: Float,
    error: String?,
    onInstall: () -> Unit,
    onLater: () -> Unit
) {
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        runCatching { primaryFocus.requestFocus() }
    }
    Dialog(onDismissRequest = onLater) {
        Column(
            Modifier
                .glassSurface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(CinemaDimens.CardRadius),
                    base = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                .padding(26.dp)
        ) {
            Text(
                text = "Update available",
                color = MaterialTheme.colorScheme.onSurface,
                style = CinemaType.SectionTitle
            )
            Text(
                text = "${release.name.ifBlank { release.tag }} · " +
                    formatUpdateSize(release.asset?.size ?: 0),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = CinemaType.BodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = "Syncs from the StreamLine-Cinema GitHub release. Settings, library, " +
                    "profiles and playlists are kept.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = CinemaType.BodySmall,
                modifier = Modifier.padding(top = 12.dp)
            )
            if (downloading) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .height(3.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.10f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Text(
                    text = "${(progress * 100).toInt()}%",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = CinemaType.BodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            error?.takeIf { it.isNotBlank() }?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = CinemaType.BodySmall,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 20.dp)
            ) {
                TvButton(
                    label = if (downloading) "DOWNLOADING…" else "INSTALL UPDATE",
                    icon = AppIcon.DOWNLOAD,
                    style = TvButtonStyle.PRIMARY,
                    enabled = !downloading,
                    onClick = onInstall,
                    focusRequester = primaryFocus
                )
                TvButton(
                    label = "LATER",
                    onClick = onLater,
                    style = TvButtonStyle.GHOST
                )
            }
        }
    }
}

private fun formatUpdateSize(bytes: Long): String {
    if (bytes <= 0) return "size unknown"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1) "%.1f MB".format(mb) else "${bytes / 1024} KB"
}
