package com.streamline.cinema.ui.screens

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.StreamLineApp
import com.streamline.cinema.data.LiveContinueStore
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.ProviderTile
import com.streamline.cinema.data.WatchProgress
import com.streamline.cinema.data.curatedProviders
import com.streamline.cinema.ui.player.liveContinueAllowed
import com.streamline.cinema.data.sortedByNewest
import com.streamline.cinema.ui.AppTab
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.AppIconGlyph
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.ContinueCard
import com.streamline.cinema.ui.EpisodeActionsDialog
import com.streamline.cinema.ui.ErrorBanner
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.HeldBackdrop
import com.streamline.cinema.ui.LocalUiSounds
import com.streamline.cinema.ui.InfoBadge
import com.streamline.cinema.ui.InfoPill
import com.streamline.cinema.ui.LocalFocusMemory
import com.streamline.cinema.ui.rememberScreenListState
import com.streamline.cinema.ui.rememberScreenScrollState
import com.streamline.cinema.ui.LocalPosterStyle
import com.streamline.cinema.ui.PosterCard
import com.streamline.cinema.ui.PosterImage
import com.streamline.cinema.ui.PosterRow
import com.streamline.cinema.ui.ProviderRow
import com.streamline.cinema.ui.ResumeBadge
import com.streamline.cinema.ui.SectionHeader
import com.streamline.cinema.ui.SkeletonRail
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.focusOnPointerPress
import com.streamline.cinema.ui.focusScale
import com.streamline.cinema.ui.isActivateKey
import com.streamline.cinema.ui.formatRuntime
import com.streamline.cinema.ui.solidSurface
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    vm: CinemaViewModel,
    onOpenDetail: (CatalogItem) -> Unit,
    onPlay: (CatalogItem, Int?, Int?, String?) -> Unit,
    onContinueLive: (String) -> Unit = {},
    onOpenProvider: (ProviderTile) -> Unit = {},
    onNavigate: (AppTab) -> Unit,
    onOpenProfiles: () -> Unit,
    entryFocus: FocusRequester,
    focusSignal: Int,
    focusReady: Boolean
) {
    val home by vm.home.collectAsState()
    val library by vm.library.collectAsState()
    val progress by vm.progress.collectAsState()
    val context = LocalContext.current
    val liveContinueStore = remember { (context.applicationContext as StreamLineApp).container.liveContinue }
    var liveContinueFocusTick by remember { mutableIntStateOf(0) }
    val liveContinueEntry = remember(liveContinueFocusTick, liveContinueStore) { liveContinueStore.load() }
    val settings by vm.settings.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    val approvedIds by vm.kidsMode.approved.collectAsState()
    val live by vm.live.collectAsState()
    val enriching by vm.enrichingTitle.collectAsState()
    val providerLogos by vm.providerLogos.collectAsState()
    val showProviders = settings.hasTmdbAccess

    val gridScroll = rememberScreenScrollState("home.scroll")
    val rowFocusRegistry = remember { mutableStateMapOf<String, List<FocusRequester>>() }

    // The library is ordered newest release first; the hero picks the newest five from it.
    val newest = remember(library) { library.sortedByNewest() }
    val heroPicks = remember(newest, home.trending) {
        (newest + home.trending).distinctBy { it.key }.take(5)
    }
    val reduceMotion = rememberReducedMotion()
    // The hero follows the title key, not the list slot: an enrichment write
    // re-emits the pick list with changed item data, and the same title must stay
    // in place instead of jumping back to the first pick.
    var heroPickKey by remember { mutableStateOf<String?>(null) }
    val heroIndex = heroPicks.indexOfFirst { it.key == heroPickKey }
        .let { if (it >= 0) it else 0 }
    // Rotation pauses while a hero control holds focus, so the artwork, copy and
    // PLAY target never change under the viewer's remote. Keying on the pick keys
    // (not the item data) keeps the timer running through enrichment writes.
    val heroPickKeys = remember(heroPicks) { heroPicks.map { it.key } }
    var heroFocused by remember { mutableStateOf(false) }
    LaunchedEffect(heroPickKeys, heroFocused, reduceMotion) {
        if (reduceMotion || heroFocused || heroPickKeys.size <= 1) return@LaunchedEffect
        while (true) {
            delay(9_000)
            // Rotate only while the hero is on screen. A swap decodes a new
            // full-screen backdrop, and doing that while the viewer scrolls the
            // rails below spends frame time on an image nobody is looking at.
            if (gridScroll.value == 0) {
                val current = heroPickKeys.indexOf(heroPickKey).coerceAtLeast(0)
                heroPickKey = heroPickKeys[(current + 1) % heroPickKeys.size]
            }
        }
    }
    val heroFeatured = heroPicks.getOrNull(heroIndex)
    val heroLogos by vm.heroLogos.collectAsState()
    val heroContext = LocalContext.current
    val heroDensity = LocalDensity.current
    val heroScreen = LocalConfiguration.current
    LaunchedEffect(heroIndex, heroPicks, settings.hasTmdbAccess) {
        val current = heroPicks.getOrNull(heroIndex)
        val next = if (heroPicks.size > 1) heroPicks[(heroIndex + 1) % heroPicks.size] else null
        // Decode the next backdrop at the size the hero displays it while the
        // current one is still on screen, so the rotation can show it without a
        // decode hitch. Library picks carry backdrops too, so this runs without a
        // TMDB key. The size matches the request AsyncImage makes from its
        // constraints, so the memory-cache key matches.
        val nextBackdrop = next?.backdropUrl?.takeIf { it.isNotBlank() }
        if (nextBackdrop != null && nextBackdrop != current?.backdropUrl) {
            val width = with(heroDensity) { heroScreen.screenWidthDp.dp.roundToPx() }
            val height = with(heroDensity) { heroScreen.screenHeightDp.dp.roundToPx() }
            heroContext.imageLoader.enqueue(
                ImageRequest.Builder(heroContext)
                    .data(nextBackdrop)
                    .size(width, height)
                    .build()
            )
        }
        // Only logo lookups need a TMDB key; they hit the detail endpoint.
        if (!settings.hasTmdbAccess) return@LaunchedEffect
        // Warm the current and next card so a swipe or the auto-advance keeps its logo.
        current?.let(vm::ensureHeroLogo)
        next?.let(vm::ensureHeroLogo)
    }
    val focusMemory = LocalFocusMemory.current

    val continueWatching = remember(progress, library, profile.isKids, liveContinueEntry) {
        progress.values
            .filter { it.isResumable }
            .sortedByDescending { it.updatedAt }
            // One card per title/series: the newest in-progress episode wins.
            .distinctBy { it.groupKey }
            .take(14)
            .mapNotNull { entry ->
                val item = library.firstOrNull { it.key == entry.itemKey }
                // Kids profiles never fall back to an unapproved progress row.
                if (item == null && profile.isKids) return@mapNotNull null
                entry to (item ?: CatalogItem(
                    tmdbId = entry.tmdbId,
                    type = entry.type,
                    title = entry.title,
                    posterUrl = entry.posterUrl
                ))
            }
    }

    val liveContinueActive = liveContinueEntry?.takeIf {
        liveContinueAllowed(profile.isKids, approvedIds, it.channelId)
    }
    val liveContinueChannel = remember(liveContinueEntry, live.channels, live.allChannels) {
        val id = liveContinueEntry?.channelId ?: return@remember null
        live.channels.firstOrNull { it.key == id } ?: live.allChannels.firstOrNull { it.key == id }
    }

    var continueMenu by remember { mutableStateOf<Pair<WatchProgress, CatalogItem>?>(null) }

    val progressByKey = remember(progress) {
        progress.values.groupBy { it.groupKey }.mapValues { (_, rows) ->
            rows.maxByOrNull { it.updatedAt }
        }
    }

    // The rail the viewer left is re-claimed when Home re-enters composition.
    // Only a forced signal (profile gate close, Kids Mode) resets to PLAY.
    val playFocus = entryFocus
    val hostView = LocalView.current
    var homeFocused by remember { mutableStateOf(false) }
    var handledSignal by remember { mutableIntStateOf(focusSignal) }
    fun focusPlay() {
        val granted = runCatching { playFocus.requestFocus() }.getOrNull() == true
        if (!granted && !hostView.hasFocus()) {
            // Touch mode leaves the window without view focus, so Compose cannot
            // grant focus until the next key press - and that press would land on
            // the tab strip. Claim the window focus back the way a key press would.
            runCatching { hostView.requestFocusFromTouch() }
            runCatching { playFocus.requestFocus() }
        }
    }
    LaunchedEffect(heroPicks.firstOrNull()?.key, focusSignal, focusReady) {
        if (!focusReady) return@LaunchedEffect
        val forced = focusSignal != handledSignal
        val lastSurface = focusMemory.lastSurface
        val returningSurface = when {
            lastSurface?.startsWith("home.") == true -> lastSurface
            // Back from a provider page lands on the provider tile it came from.
            lastSurface?.startsWith("provider.") == true &&
                focusMemory.recall("home.providers") != null -> "home.providers"
            else -> null
        }
        handledSignal = focusSignal
        if (returningSurface != null && !forced) {
            delay(160)
            focusMemory.requestRestore(returningSurface)
            // Cards claim the restore after their own 90 ms delay. If the remembered
            // card is gone or off-screen, nothing takes focus, so fall back to PLAY.
            delay(260)
            if (!homeFocused && !focusMemory.appFocused) focusPlay()
            return@LaunchedEffect
        }
        delay(150)
        // If the tab bar or another control already owns focus, keep it there.
        if (!homeFocused && !focusMemory.appFocused) focusPlay()
    }

    // Rails are rebuilt whenever the profile's library changes; the VM dedupes
    // the network-backed "Because you watched" rail by anchor and profile.
    LaunchedEffect(library.size, progress.size) { vm.refreshRecommendations() }
    LaunchedEffect(settings.hasTmdbAccess) { vm.loadProviderLogos() }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Tracks whether any card holds focus, for the restore fallback above.
            .onFocusChanged { homeFocused = it.hasFocus; if (it.hasFocus) liveContinueFocusTick++ }
    ) {
        // The backdrop swaps with the selection instead of dissolving: a
        // crossfade keeps two full-screen decodes alive on a 1 GB box. The last
        // decoded backdrop stays on screen underneath until the new one has
        // decoded, so a rotation never drops to the flat panel colour.
        val featured = heroFeatured
        HeldBackdrop(
            url = featured?.backdropUrl,
            contentDescription = featured?.title.orEmpty(),
            overscan = 1.06f,
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainer,
                                MaterialTheme.colorScheme.surfaceContainerLow,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                            )
                        )
                    )
            )
        }
        // Shades run edge to edge so the artwork and its grading share the same
        // full-screen canvas. The gradient is front-loaded: the copy column keeps
        // a deep base, while the right half of the artwork stays near its native
        // brightness instead of sitting under a flat wash.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                        0.30f to MaterialTheme.colorScheme.background.copy(alpha = 0.70f),
                        0.58f to MaterialTheme.colorScheme.background.copy(alpha = 0.26f),
                        0.82f to Color.Transparent
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = 0.40f),
                        0.20f to Color.Transparent,
                        0.58f to Color.Transparent,
                        0.72f to MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                        0.88f to MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                        1f to MaterialTheme.colorScheme.background
                    )
                )
        )
        Column(Modifier.fillMaxSize()) {
            HeroCarousel(
                picks = heroPicks,
                index = heroIndex,
                onIndexChange = { index -> heroPickKey = heroPicks.getOrNull(index)?.key },
                logos = heroLogos,
                hasTmdb = settings.hasTmdbAccess,
                kidsMode = profile.isKids,
                error = home.error,
                playFocusRequester = playFocus,
                onHeroFocusChange = { heroFocused = it },
                reduceMotion = reduceMotion,
                progressFor = { progressByKey[it.key] },
                onPlay = { featured ->
                    val entry = progressByKey[featured.key]
                        ?.takeIf { it.isResumable && it.season != null && it.episode != null }
                    if (featured.isSeries && entry == null) {
                        onOpenDetail(featured)
                    } else {
                        onPlay(featured, entry?.season, entry?.episode, entry?.episodeTitle)
                    }
                },
                onDetails = onOpenDetail,
                onSetup = { onNavigate(AppTab.SETTINGS) },
                onProfiles = onOpenProfiles,
                onImport = { onNavigate(AppTab.MOVIES) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            // Every rail stays composed so D-pad UP/DOWN can always reach the next
            // row and bring it into view, even when a rail is taller than the viewport.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(gridScroll)
                    .padding(start = 48.dp, top = 12.dp, end = 48.dp, bottom = 56.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {

        if (home.error != null && settings.hasTmdbAccess && library.isNotEmpty()) {
            ErrorBanner(home.error ?: "", onRetry = { vm.refreshHome(force = true) })
        }

        if (continueWatching.isNotEmpty() || liveContinueActive != null) {
            val continueCount = continueWatching.size + if (liveContinueActive != null) 1 else 0
            Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                SectionHeader(
                    title = "Continue Watching",
                    subtitle = "$continueCount in progress"
                )
                val rowState = rememberScreenListState("home.continue.row")
                val snap = rememberSnapFlingBehavior(lazyListState = rowState)
                val continueWidth = LocalPosterStyle.current.continueWidth
                // Half the focused card's growth plus 2 dp, so the ring never clips.
                val startInset = continueWidth * (FocusScale.CARD.factor - 1f) / 2f + 2.dp
                LazyRow(
                    state = rowState,
                    flingBehavior = snap,
                    contentPadding = PaddingValues(
                        start = startInset,
                        end = continueWidth - 16.dp,
                        top = 10.dp,
                        bottom = 10.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(continueWatching, key = { it.first.groupKey }) { (entry, item) ->
                        ContinueCard(
                            item = item,
                            progress = entry,
                            onClick = {
                                onPlay(item, entry.season, entry.episode, entry.episodeTitle)
                            },
                            onRemove = { vm.removeProgressForItem(entry.groupKey) },
                            onLongPress = if (entry.season != null && entry.episode != null) {
                                ({ continueMenu = entry to item })
                            } else null,
                            focusSurface = "home.continue"
                        )
                                        }

                    liveContinueActive?.let { entry ->
                        item(key = "continue-live") {
                            LiveContinueCard(
                                entry = entry,
                                posterUrl = liveContinueChannel?.poster ?: entry.posterUrl,
                                onClick = { onContinueLive(entry.channelId) }
                            )
                        }
                    }

                    item(key = "continueSeeAll") {
                        val style = LocalPosterStyle.current
                        val titleBlock = with(LocalDensity.current) { (style.titleLineHeight * 2).toDp() }
                        val metaBlock = with(LocalDensity.current) { (style.metaSize * 1.3f).toDp() }
                        var seeAllFocused by remember { mutableStateOf(false) }
                        val seeAllFocus = remember { FocusRequester() }
                        val sounds = LocalUiSounds.current
                        Column(
                            modifier = Modifier.width(style.continueWidth)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .solidSurface(
                                        shape = RoundedCornerShape(CinemaDimens.CardRadius),
                                        focused = seeAllFocused,
                                        base = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        scale = FocusScale.CARD)
                                    .focusOnPointerPress(seeAllFocus)
                                    .focusable()
                                    .onFocusChanged {
                                        seeAllFocused = it.isFocused
                                        if (it.isFocused) sounds.focus()
                                    }
                                    .clickable {
                                        runCatching { seeAllFocus.requestFocus() }
                                        sounds.select()
                                        onNavigate(AppTab.MOVIES)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AppIconGlyph(icon = AppIcon.ARROW_RIGHT, tint = MaterialTheme.colorScheme.primary, size = 34.dp)
                            }
                            Spacer(Modifier.height(9.dp))
                            Text(
                                text = "See all",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = style.titleSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = style.titleLineHeight,
                                modifier = Modifier.height(titleBlock)
                            )
                            Spacer(Modifier.height(3.dp + metaBlock))
                        }
                    }
                }
            }
        }

        if (home.top10.isNotEmpty()) {
            PosterRow(
                title = "Top 10 Today",
                subtitle = "Trending now · ranked",
                items = home.top10,
                onItemClick = onOpenDetail,
                ranked = true,
                onAction = { onNavigate(AppTab.MOVIES) },
                focusSurface = "home.top10",
                downFocusRow = "home.new",
                rowFocusRegistry = rowFocusRegistry
            )
        }

        val hasPlayingToday = home.playingToday.isNotEmpty()
        if (home.newReleases.isNotEmpty()) {
            PosterRow(
                title = "New Releases",
                subtitle = "Fresh in your catalog",
                items = home.newReleases,
                onItemClick = onOpenDetail,
                onAction = { onNavigate(AppTab.MOVIES) },
                focusSurface = "home.new",
                upFocusRow = "home.top10",
                downFocusRow = if (hasPlayingToday) "home.playingToday" else "home.because",
                rowFocusRegistry = rowFocusRegistry
            )
        }

        if (hasPlayingToday) {
            PosterRow(
                title = "Playing Today",
                subtitle = "On air today · popular",
                items = home.playingToday,
                onItemClick = onOpenDetail,
                onAction = { onNavigate(AppTab.MOVIES) },
                focusSurface = "home.playingToday",
                upFocusRow = "home.new",
                downFocusRow = "home.because",
                rowFocusRegistry = rowFocusRegistry
            )
        }

        if (library.isEmpty()) {
            when {
                profile.isKids -> KidsLibraryHint(onOpenProfiles = onOpenProfiles)
                home.loading -> SkeletonRail(title = "Building your library")
                else -> LibraryHint(onImport = { onNavigate(AppTab.MOVIES) })
            }
        }

        if (home.becauseTitle != null && home.because.isNotEmpty()) {
            PosterRow(
                title = "Because you watched ${home.becauseTitle}",
                subtitle = "Picked for this profile",
                items = home.because,
                onItemClick = onOpenDetail,
                onAction = { onNavigate(AppTab.MOVIES) },
                focusSurface = "home.because",
                upFocusRow = if (hasPlayingToday) "home.playingToday" else "home.new",
                downFocusRow = if (showProviders) "home.providers" else null,
                rowFocusRegistry = rowFocusRegistry
            )
        }

        if (showProviders) {
            val providersUpRow = when {
                home.becauseTitle != null && home.because.isNotEmpty() -> "home.because"
                hasPlayingToday -> "home.playingToday"
                home.newReleases.isNotEmpty() -> "home.new"
                home.top10.isNotEmpty() -> "home.top10"
                else -> null
            }
            ProviderRow(
                providers = curatedProviders,
                logoFor = { provider -> providerLogos[provider.id] },
                onProviderClick = onOpenProvider,
                subtitle = "Movies and TV shows on each service · US catalog",
                upFocusRow = providersUpRow,
                rowFocusRegistry = rowFocusRegistry
            )
        }

        val pendingEnrichment = remember(library) { library.count { !it.tmdbLoaded } }
        HomeFooter(
            enriching = enriching,
            pending = pendingEnrichment,
            total = library.size
        )
        }

        } // Column

        continueMenu?.let { (entry, item) ->
            val episodeKicker = buildString {
                append("S${entry.season} E${entry.episode}")
                entry.episodeTitle?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
            }
            EpisodeActionsDialog(
                kicker = episodeKicker,
                title = item.title,
                watched = false,
                canRemoveFromContinue = true,
                onMarkWatched = {
                    vm.markWatchedFromContinue(item, entry)
                    continueMenu = null
                },
                onMarkWatchedUntilHere = {
                    vm.markWatchedUntilFromContinue(item, entry)
                    continueMenu = null
                },
                onRemoveFromContinue = {
                    vm.removeProgressForItem(entry.groupKey)
                    continueMenu = null
                },
                onDismiss = { continueMenu = null }
            )
        }
    }
}

@Composable
private fun HeroCarousel(
    picks: List<CatalogItem>,
    index: Int,
    onIndexChange: (Int) -> Unit,
    logos: Map<String, String>,
    hasTmdb: Boolean,
    kidsMode: Boolean,
    error: String?,
    playFocusRequester: FocusRequester,
    onHeroFocusChange: (Boolean) -> Unit,
    reduceMotion: Boolean,
    progressFor: (CatalogItem) -> WatchProgress?,
    onPlay: (CatalogItem) -> Unit,
    onDetails: (CatalogItem) -> Unit,
    onSetup: () -> Unit,
    onProfiles: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val featured = picks.getOrNull(index)
    val tracked = featured?.let { progressFor(it) }
    var swipeDrag by remember(picks.size) { mutableFloatStateOf(0f) }
    val logoUrl = featured?.let { item ->
        item.logoUrl?.takeIf { it.isNotBlank() } ?: logos[item.key]
    }
    // Bright artwork sits behind the copy now, so the type carries its own shade
    // instead of the whole backdrop being graded down for it.
    val heroTextShadow = Shadow(MaterialTheme.colorScheme.background.copy(alpha = 0.9f), Offset(0f, 1f), 10f)
    // On a 540 dp-tall TV the hero cannot hold the full artwork sizes, so trim
    // the logo, spacing and synopsis to keep the copy inside the 58% billboard.
    val compactHero = LocalConfiguration.current.screenHeightDp <= 600
    // Fixed copy slots hold the meta row and the PLAY/DETAILS row at one height
    // for every pick, and while a studio logo replaces the text title.
    var logoReady by remember(logoUrl) { mutableStateOf(false) }
    val titleSlotHeight = with(LocalDensity.current) {
        maxOf(
            if (compactHero) 80.dp else 118.dp,
            ((if (compactHero) 36.sp else 48.sp) * 2f).toDp()
        )
    }
    val synopsisLines = if (compactHero) 2 else 3
    val synopsisHeight = with(LocalDensity.current) {
        (CinemaType.HeroSynopsis.lineHeight * synopsisLines.toFloat()).toDp()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(0.58f)
            // A hero control holding focus pauses the rotation, so the copy and
            // the PLAY target stay on the title the viewer is looking at.
            .onFocusChanged { onHeroFocusChange(it.hasFocus) }
            // Touch devices can swipe the hero; the pagination dashes are the remote path.
            .pointerInput(picks.size) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeDrag = 0f },
                    onHorizontalDrag = { _, amount -> swipeDrag += amount },
                    onDragEnd = {
                        if (picks.size > 1) {
                            when {
                                swipeDrag <= -70f -> onIndexChange((index + 1) % picks.size)
                                swipeDrag >= 70f -> onIndexChange((index - 1 + picks.size) % picks.size)
                            }
                        }
                        swipeDrag = 0f
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                // Side gutters match the grid so copy never sits on the edge and
                // the focused button's growth stays on screen.
                .padding(
                    start = 48.dp,
                    end = 48.dp,
                    top = CinemaDimens.TopBarHeight + if (compactHero) 6.dp else 12.dp,
                    bottom = 24.dp
                )
                .widthIn(max = 760.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(titleSlotHeight),
                contentAlignment = Alignment.BottomStart
            ) {
                // Studio logo art when TMDB has one; the name stays behind it
                // until the art has decoded, so a slow or failed logo still reads.
                if (featured == null || logoUrl.isNullOrBlank() || !logoReady) {
                    Text(
                        text = featured?.title ?: if (kidsMode) "Kids Mode" else "Your cinema. Your remote.",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = if (compactHero) {
                            CinemaType.HeroTitle.copy(
                                fontSize = 32.sp,
                                lineHeight = 36.sp,
                                shadow = heroTextShadow
                            )
                        } else {
                            CinemaType.HeroTitle.copy(shadow = heroTextShadow)
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (featured != null && !logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(logoUrl)
                            .build(),
                        contentDescription = featured.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        onSuccess = { logoReady = true },
                        modifier = Modifier
                            .widthIn(max = if (compactHero) 360.dp else 470.dp)
                            .height(titleSlotHeight)
                    )
                }
            }
            Spacer(Modifier.height(if (compactHero) 8.dp else 12.dp))
            if (featured != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    featured.rating?.let {
                        InfoBadge("TMDB", "%.1f".format(it), MaterialTheme.colorScheme.tertiary)
                    }
                    featured.certification?.takeIf { it.isNotBlank() }?.let {
                        InfoPill(it, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.surfaceContainerHigh, icon = AppIcon.SHIELD)
                    }
                    val runtime = formatRuntime(featured.runtimeMinutes)
                    if (featured.isSeries) {
                        val seasonTrack = tracked?.season
                        val episodeTrack = tracked?.episode
                        if (seasonTrack != null && episodeTrack != null) {
                            InfoPill(
                                "Season $seasonTrack • Episode $episodeTrack",
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                        } else {
                            runtime?.let { InfoPill("$it / ep", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh) }
                        }
                    } else {
                        runtime?.let { InfoPill(it, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh) }
                    }
                    featured.yearLabel.takeIf { it.isNotBlank() }?.let {
                        InfoPill(it, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                    featured.genres.firstOrNull()?.let {
                        InfoPill(it, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                }
                Spacer(Modifier.height(if (compactHero) 8.dp else 11.dp))
                Text(
                    text = featured.overview.ifBlank {
                        featured.tagline.ifBlank { "Press play to start streaming." }
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = CinemaType.HeroSynopsis.copy(shadow = heroTextShadow),
                    maxLines = synopsisLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .height(synopsisHeight)
                )
                Spacer(Modifier.height(if (compactHero) 12.dp else 18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(
                        label = "PLAY",
                        icon = AppIcon.PLAY,
                        onClick = { onPlay(featured) },
                        style = TvButtonStyle.PRIMARY,
                        focusRequester = playFocusRequester,
                        modifier = Modifier
                    )
                    TvButton(
                        label = "DETAILS",
                        onClick = { onDetails(featured) },
                        style = TvButtonStyle.SECONDARY
                    )
                }
            } else {
                Text(
                    text = if (kidsMode) {
                        "No approved titles yet. A parent can approve movies, series and live " +
                            "channels from Settings ▸ Parental, or switch profiles to watch the full catalog."
                    } else {
                        "Connect your TMDB key, import a catalog and stream movies and TV shows " +
                            "with a fast-start player built for D-pad remotes."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = CinemaType.HeroSynopsis,
                    maxLines = 3
                )
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(
                        label = if (hasTmdb) "OPEN SETTINGS" else "ADD TMDB KEY",
                        icon = AppIcon.SETTINGS,
                        onClick = onSetup,
                        style = TvButtonStyle.PRIMARY,
                        focusRequester = playFocusRequester
                    )
                    TvButton(
                        label = if (kidsMode) "PROFILES" else "IMPORT FROM MOVIES",
                        icon = if (kidsMode) AppIcon.CIRCLE_FILLED else AppIcon.DOWNLOAD,
                        onClick = if (kidsMode) onProfiles else onImport,
                        style = TvButtonStyle.SECONDARY
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        }

        if (picks.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                picks.indices.forEach { pickIndex ->
                    val active = pickIndex == index
                    val dashWidth by animateDpAsState(
                        targetValue = if (active) 26.dp else 8.dp,
                        animationSpec = if (reduceMotion) snap() else tween(160),
                        label = "heroDash"
                    )
                    Box(
                        Modifier
                            .width(dashWidth)
                            .height(3.dp)
                            .clip(RoundedCornerShape(CinemaDimens.RowRadius))
                            .background(if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.35f))
                            // Touch-only: a 3 dp dash must never become a D-pad stop.
                            .pointerInput(pickIndex) {
                                detectTapGestures { onIndexChange(pickIndex) }
                            }
                    )
                }
            }
        }
    }
}

private fun animatorsOff(resolver: ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** True while the system animator duration scale is 0 ("remove animations"), kept live. */
@Composable
private fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduced by remember { mutableStateOf(animatorsOff(resolver)) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = animatorsOff(resolver)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

@Composable
private fun KidsLibraryHint(onOpenProfiles: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CinemaDimens.ControlRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            AppIconGlyph(icon = AppIcon.SHIELD, tint = MaterialTheme.colorScheme.primary, size = 18.dp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Nothing approved yet",
                color = MaterialTheme.colorScheme.onSurface,
                style = CinemaType.SectionTitle
            )
            Text(
                "A parent can approve movies, series and live channels from Settings ▸ Parental, " +
                    "or switch to another profile with the parental PIN.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = CinemaType.BodySmall
            )
        }
        Spacer(Modifier.width(16.dp))
        TvButton("PROFILES", onOpenProfiles, style = TvButtonStyle.SECONDARY, compact = true)
    }
}

@Composable
private fun LibraryHint(onImport: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CinemaDimens.ControlRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier
                .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            AppIconGlyph(icon = AppIcon.DOWNLOAD, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
        }
        Text(
            "Build your library",
            color = MaterialTheme.colorScheme.onSurface,
            style = CinemaType.SectionTitle
        )
        Text(
            "Import a TMDB list or an MDBList collection to start collecting.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = CinemaType.BodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 520.dp)
        )
        Spacer(Modifier.height(4.dp))
        TvButton("IMPORT TITLES", onImport, style = TvButtonStyle.PRIMARY)
    }
}

@Composable
private fun HomeFooter(
    enriching: String?,
    pending: Int,
    total: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(6.dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(if (pending > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = when {
                enriching != null -> "Syncing · “$enriching”"
                pending > 0 -> "Syncing · $pending titles"
                else -> "Catalog · $total titles"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp
        )
    }
}

/** Continue Watching card for the last live channel: logo, live tag and resume badge. */
@Composable
private fun LiveContinueCard(
    entry: LiveContinueStore.Entry,
    posterUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val cardFocus = remember { FocusRequester() }
    val sounds = LocalUiSounds.current
    val style = LocalPosterStyle.current
    val cardShape = RoundedCornerShape(CinemaDimens.CardRadius)
    Column(
        modifier = modifier
            .width(style.continueWidth)
            .zIndex(if (focused) 2f else 0f)
            .focusScale(focused, FocusScale.CARD)
            .focusOnPointerPress(cardFocus)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .focusable()
            .onKeyEvent { event ->
                if (!isActivateKey(event.key)) return@onKeyEvent false
                when (event.type) {
                    KeyEventType.KeyDown -> true
                    KeyEventType.KeyUp -> {
                        runCatching { cardFocus.requestFocus() }
                        sounds.select()
                        onClick()
                        true
                    }
                    else -> false
                }
            }
            .clickable {
                runCatching { cardFocus.requestFocus() }
                sounds.select()
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .solidSurface(
                    shape = cardShape,
                    focused = focused,
                    base = if (focused) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f) else MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
        ) {
            PosterImage(
                url = posterUrl,
                title = entry.channelName,
                description = null,
                contentScale = ContentScale.Fit,
                targetWidth = with(LocalDensity.current) { style.continueWidth.roundToPx() },
                targetHeight = with(LocalDensity.current) { (style.continueWidth * 9f / 16f).roundToPx() },
                modifier = Modifier.fillMaxSize().padding(20.dp)
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.78f)
                        )
                    )
                )
            )
            Text(
                text = "LIVE",
                color = MaterialTheme.colorScheme.background,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(CinemaDimens.PillRadius))
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
            ResumeBadge(
                label = "RESUME",
                compact = true,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = entry.channelName,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = style.titleSize,
                    lineHeight = style.titleLineHeight,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val resumeDetail = if (entry.positionMs > 0) {
                    "Resume from ${formatSavedLivePosition(entry.positionMs)}"
                } else {
                    "Press OK to resume"
                }
                Text(
                    text = resumeDetail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = style.metaSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatSavedLivePosition(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    val tail = seconds.toString().padStart(2, '0')
    return if (hours > 0) {
        "$hours:${minutes.toString().padStart(2, '0')}:$tail"
    } else {
        "$minutes:$tail"
    }
}
