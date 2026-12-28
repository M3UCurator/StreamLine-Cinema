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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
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
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.MediaItem
import com.streamline.cinema.data.WatchProgress
import com.streamline.cinema.data.tmdbGenresMap
import com.streamline.cinema.data.toMediaItem
import com.streamline.cinema.data.sortedByNewest
import com.streamline.cinema.ui.AppTab
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.AppIconGlyph
import com.streamline.cinema.ui.Cinema
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.ContinueCard
import com.streamline.cinema.ui.EpisodeActionsDialog
import com.streamline.cinema.ui.ErrorBanner
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.Glass
import com.streamline.cinema.ui.HeldBackdrop
import com.streamline.cinema.ui.LocalUiSounds
import com.streamline.cinema.ui.InfoBadge
import com.streamline.cinema.ui.InfoPill
import com.streamline.cinema.ui.LocalFocusMemory
import com.streamline.cinema.ui.rememberScreenGridState
import com.streamline.cinema.ui.rememberScreenListState
import com.streamline.cinema.ui.LocalPosterStyle
import com.streamline.cinema.ui.MediaCard
import com.streamline.cinema.ui.PosterCard
import com.streamline.cinema.ui.PosterRow
import com.streamline.cinema.ui.SectionHeader
import com.streamline.cinema.ui.SkeletonRail
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.countLabel
import com.streamline.cinema.ui.formatRuntime
import com.streamline.cinema.ui.glassSurface
import kotlinx.coroutines.delay

private data class MediaTile(val media: MediaItem, val catalog: CatalogItem)

@Composable
fun HomeScreen(
    vm: CinemaViewModel,
    onOpenDetail: (CatalogItem) -> Unit,
    onPlay: (CatalogItem, Int?, Int?, String?) -> Unit,
    onContinueLive: (String) -> Unit = {},
    onNavigate: (AppTab) -> Unit,
    onOpenProfiles: () -> Unit,
    entryFocus: FocusRequester,
    focusSignal: Int,
    focusReady: Boolean
) {
    val home by vm.home.collectAsState()
    val library by vm.library.collectAsState()
    val progress by vm.progress.collectAsState()
    var homeFocusTick by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val liveContinueStore = remember { (context.applicationContext as StreamLineApp).container.liveContinue }
    var liveContinueFocusTick by remember { mutableIntStateOf(0) }
    val liveContinueEntry = remember(liveContinueFocusTick, liveContinueStore) { liveContinueStore.load() }
    val addonMovies by vm.addonMovies.collectAsState()
    val addonShows by vm.addonShows.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val settings by vm.settings.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    val enriching by vm.enrichingTitle.collectAsState()

    val gridState = rememberScreenGridState("home.grid")
    val favoriteItems = favorites.map { favorite ->
        library.firstOrNull { it.key == favorite.key } ?: favorite
    }

    // The hall is ordered newest release first; the hero picks the newest five from it.
    val newest = remember(library) { library.sortedByNewest() }
    val tiles = remember(newest) { newest.map { MediaTile(it.toMediaItem(), it) } }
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
    val heroPickKeys = heroPicks.map { it.key }
    var heroFocused by remember { mutableStateOf(false) }
    LaunchedEffect(heroPickKeys, heroFocused, reduceMotion) {
        if (reduceMotion || heroFocused || heroPickKeys.size <= 1) return@LaunchedEffect
        while (true) {
            delay(9_000)
            // Rotate only while the hero is on screen. A swap decodes a new
            // full-screen backdrop, and doing that while the viewer scrolls the
            // rails below spends frame time on an image nobody is looking at.
            if (gridState.firstVisibleItemIndex == 0) {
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
        val base = progress.values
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
        val liveEntry = liveContinueEntry?.let { entry ->
            val progress = WatchProgress(
                playbackKey = "live:${entry.channelId}",
                itemKey = "live:${entry.channelId}",
                tmdbId = 0,
                type = MediaType.MOVIE,
                title = entry.channelName,
                posterUrl = null,
                positionMs = entry.positionMs,
                durationMs = 0,
                isLive = true,
                updatedAt = System.currentTimeMillis()
            )
            progress to CatalogItem(
                tmdbId = 0,
                type = MediaType.MOVIE,
                title = entry.channelName,
                posterUrl = null
            )
        }
        (base + listOfNotNull(liveEntry)).take(14)
    }

    var continueMenu by remember { mutableStateOf<Pair<WatchProgress, CatalogItem>?>(null) }

    val progressByKey = remember(progress) {
        progress.values.groupBy { it.groupKey }.mapValues { (_, rows) ->
            rows.maxByOrNull { it.updatedAt }
        }
    }

    val genreOptions = remember(tiles) {
        val present = tiles.flatMap { it.media.genreIds }.toSet()
        tmdbGenresMap.keys.filter { it in present }
    }

    var selectedGenreId by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedGenreId, genreOptions) {
        if (selectedGenreId != null && selectedGenreId !in genreOptions) selectedGenreId = null
    }

    val visible = remember(selectedGenreId, tiles) {
        tiles.filter { selectedGenreId == null || selectedGenreId in it.media.genreIds }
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
        val returningSurface = focusMemory.lastSurface?.takeIf { it.startsWith("home.") }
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

    val posterStyle = LocalPosterStyle.current

    // Rails are rebuilt whenever the profile's library changes; the VM dedupes
    // the network-backed "Because you watched" rail by anchor and profile.
    LaunchedEffect(library.size, progress.size) { vm.refreshRecommendations() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Cinema.Ink)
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
            modifier = Modifier.fillMaxSize().background(Cinema.Panel)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Cinema.Panel,
                                Cinema.InkSoft,
                                Cinema.Crimson.copy(alpha = 0.18f)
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
                        0f to Cinema.Ink.copy(alpha = 0.88f),
                        0.30f to Cinema.Ink.copy(alpha = 0.70f),
                        0.58f to Cinema.Ink.copy(alpha = 0.26f),
                        0.82f to Color.Transparent
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Cinema.Ink.copy(alpha = 0.40f),
                        0.20f to Color.Transparent,
                        0.58f to Color.Transparent,
                        0.72f to Cinema.Ink.copy(alpha = 0.55f),
                        0.88f to Cinema.Ink.copy(alpha = 0.92f),
                        1f to Cinema.Ink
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
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(posterStyle.gridCellWidth),
                contentPadding = PaddingValues(
                    start = 48.dp,
                    top = 12.dp,
                    end = 48.dp,
                    bottom = 56.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize().weight(1f)
            ) {

        if (home.error != null && settings.hasTmdbAccess && library.isNotEmpty()) {
            item(key = "homeError", span = { GridItemSpan(maxLineSpan) }) {
                ErrorBanner(home.error ?: "", onRetry = { vm.refreshHome(force = true) })
            }
        }

        if (continueWatching.isNotEmpty()) {
            item(key = "continueHeader", span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader(
                    title = "Continue Watching",
                    subtitle = "${continueWatching.size} in progress"
                )
            }
            item(key = "continueRow", span = { GridItemSpan(maxLineSpan) }) {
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
                                if (entry.isLive) {
                                    onContinueLive(entry.playbackKey.removePrefix("live:"))
                                } else {
                                    onPlay(item, entry.season, entry.episode, entry.episodeTitle)
                                }
                            },
                            onRemove = { vm.removeProgressForItem(entry.groupKey) },
                            onLongPress = if (entry.season != null && entry.episode != null) {
                                ({ continueMenu = entry to item })
                            } else null,
                            focusSurface = "home.continue"
                        )
                    }
                    item(key = "continueSeeAll") {
                        val style = LocalPosterStyle.current
                        val titleBlock = with(LocalDensity.current) { (style.titleLineHeight * 2).toDp() }
                        val metaBlock = with(LocalDensity.current) { (style.metaSize * 1.3f).toDp() }
                        var seeAllFocused by remember { mutableStateOf(false) }
                        val sounds = LocalUiSounds.current
                        Column(
                            modifier = Modifier.width(style.continueWidth)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .glassSurface(
                                        shape = RoundedCornerShape(CinemaDimens.CardRadius),
                                        focused = seeAllFocused,
                                        base = Glass.Control,
                                        scale = FocusScale.CARD,
                                        sheen = 0.6f
                                    )
                                    .focusable()
                                    .onFocusChanged {
                                        seeAllFocused = it.isFocused
                                        if (it.isFocused) sounds.focus()
                                    }
                                    .clickable {
                                        sounds.select()
                                        onNavigate(AppTab.MOVIES)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AppIconGlyph(icon = AppIcon.ARROW_RIGHT, tint = Cinema.Gold, size = 34.dp)
                            }
                            Spacer(Modifier.height(9.dp))
                            Text(
                                text = "See all",
                                color = Cinema.TextSecondary,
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
            item(key = "top10", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "Top 10 Today",
                    subtitle = "Trending now · ranked",
                    items = home.top10,
                    onItemClick = onOpenDetail,
                    ranked = true,
                    onAction = { onNavigate(AppTab.MOVIES) },
                    focusSurface = "home.top10"
                )
            }
        }

        if (home.becauseTitle != null && home.because.isNotEmpty()) {
            item(key = "because", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "Because you watched ${home.becauseTitle}",
                    subtitle = "Picked for this profile",
                    items = home.because,
                    onItemClick = onOpenDetail,
                    onAction = { onNavigate(AppTab.MOVIES) },
                    focusSurface = "home.because"
                )
            }
        }

        if (home.newReleases.isNotEmpty()) {
            item(key = "newReleases", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "New Releases",
                    subtitle = "Fresh in your catalog",
                    items = home.newReleases,
                    onItemClick = onOpenDetail,
                    onAction = { onNavigate(AppTab.MOVIES) },
                    focusSurface = "home.new"
                )
            }
        }

        home.genreRows.forEach { rail ->
            item(key = "genreRail-${rail.name}", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = rail.name,
                    subtitle = "From your library",
                    items = rail.items,
                    onItemClick = onOpenDetail,
                    onAction = { onNavigate(AppTab.MOVIES) },
                    focusSurface = "home.genre-${rail.name}"
                )
            }
        }

        if (tiles.isEmpty()) {
            item(key = "emptyHint", span = { GridItemSpan(maxLineSpan) }) {
                when {
                    profile.isKids -> KidsLibraryHint(onOpenProfiles = onOpenProfiles)
                    home.loading -> SkeletonRail(title = "Building your hall")
                    else -> LibraryHint(onImport = { onNavigate(AppTab.MOVIES) })
                }
            }
        } else {
            item(key = "hallControls", span = { GridItemSpan(maxLineSpan) }) {
                HallControls(
                    genres = genreOptions,
                    selectedGenreId = selectedGenreId,
                    onSelectGenre = { selectedGenreId = it },
                    total = tiles.size,
                    shown = visible.size
                )
            }
            items(count = visible.size, key = { visible[it].catalog.key }) { index ->
                val tile = visible[index]
                MediaCard(
                    media = tile.media,
                    progress = progressByKey[tile.catalog.key],
                    backdropUrl = tile.catalog.backdropUrl,
                    onClick = { onOpenDetail(tile.catalog) },
                    focusSurface = "home.hall"
                )
            }
        }

        if (favoriteItems.isNotEmpty()) {
            item(key = "favorites", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "Favorites",
                    subtitle = "${favoriteItems.size} saved",
                    items = favoriteItems,
                    onItemClick = onOpenDetail,
                    modifier = Modifier.padding(top = 8.dp),
                    onAction = { onNavigate(AppTab.FAVORITES) },
                    focusSurface = "home.fav"
                )
            }
        }

        if (home.popularMovies.isNotEmpty()) {
            item(key = "popularMovies", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "Popular Movies",
                    items = home.popularMovies,
                    onItemClick = onOpenDetail,
                    onAction = { onNavigate(AppTab.MOVIES) },
                    focusSurface = "home.popularMovies"
                )
            }
        }
        if (home.popularShows.isNotEmpty()) {
            item(key = "popularShows", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "Popular TV Shows",
                    items = home.popularShows,
                    onItemClick = onOpenDetail,
                    onAction = { onNavigate(AppTab.SHOWS) },
                    focusSurface = "home.popularShows"
                )
            }
        }
        if (addonMovies.isNotEmpty()) {
            item(key = "addonMovies", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "Addon Movies",
                    items = addonMovies,
                    onItemClick = onOpenDetail,
                    actionLabel = "LOAD MORE",
                    onAction = { vm.loadMoreAddonMovies() },
                    focusSurface = "home.addonMovies"
                )
            }
        }
        if (addonShows.isNotEmpty()) {
            item(key = "addonShows", span = { GridItemSpan(maxLineSpan) }) {
                PosterRow(
                    title = "Addon TV Shows",
                    items = addonShows,
                    onItemClick = onOpenDetail,
                    actionLabel = "LOAD MORE",
                    onAction = { vm.loadMoreAddonShows() },
                    focusSurface = "home.addonShows"
                )
            }
        }

        item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
            HomeFooter(
                enriching = enriching,
                pending = library.count { !it.tmdbLoaded },
                total = library.size,
                onSettings = { onNavigate(AppTab.SETTINGS) }
            )
        }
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
private fun HallControls(
    genres: List<Int>,
    selectedGenreId: Int?,
    onSelectGenre: (Int?) -> Unit,
    total: Int,
    shown: Int
) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "The Hall",
            subtitle = "${countLabel(total, "title")} · newest releases first"
        )
        Spacer(Modifier.height(2.dp))
        val genreState = rememberScreenListState("home.genres")
        val genreSnap = rememberSnapFlingBehavior(lazyListState = genreState)
        LazyRow(
            state = genreState,
            flingBehavior = genreSnap,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
        ) {
            item(key = "genre-all") {
                Chip(
                    label = "All${if (total > 0) " · $total" else ""}",
                    selected = selectedGenreId == null,
                    onClick = { onSelectGenre(null) }
                )
            }
            items(genres, key = { "genre-$it" }) { id ->
                Chip(
                    label = tmdbGenresMap[id] ?: "Genre $id",
                    selected = selectedGenreId == id,
                    onClick = { onSelectGenre(id) }
                )
            }
        }
        if (shown != total) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$shown of ${countLabel(total, "title")}",
                color = Cinema.TextMuted,
                fontSize = 11.sp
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
    val heroTextShadow = Shadow(Cinema.Ink.copy(alpha = 0.9f), Offset(0f, 1f), 10f)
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
                        color = Cinema.TextPrimary,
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
                        InfoBadge("TMDB", "%.1f".format(it), Cinema.Tmdb)
                    }
                    featured.certification?.takeIf { it.isNotBlank() }?.let {
                        InfoPill(it, Cinema.TextPrimary, Cinema.PanelRaised, icon = AppIcon.SHIELD)
                    }
                    val runtime = formatRuntime(featured.runtimeMinutes)
                    if (featured.isSeries) {
                        val seasonTrack = tracked?.season
                        val episodeTrack = tracked?.episode
                        if (seasonTrack != null && episodeTrack != null) {
                            InfoPill(
                                "Season $seasonTrack • Episode $episodeTrack",
                                Cinema.Gold,
                                Glass.AccentWash
                            )
                        } else {
                            runtime?.let { InfoPill("$it / ep", Cinema.TextSecondary, Cinema.PanelRaised) }
                        }
                    } else {
                        runtime?.let { InfoPill(it, Cinema.TextSecondary, Cinema.PanelRaised) }
                    }
                    featured.yearLabel.takeIf { it.isNotBlank() }?.let {
                        InfoPill(it, Cinema.TextSecondary, Cinema.PanelRaised)
                    }
                    featured.genres.firstOrNull()?.let {
                        InfoPill(it, Cinema.TextSecondary, Cinema.PanelRaised)
                    }
                }
                Spacer(Modifier.height(if (compactHero) 8.dp else 11.dp))
                Text(
                    text = featured.overview.ifBlank {
                        featured.tagline.ifBlank { "Press play to start streaming." }
                    },
                    color = Cinema.TextSecondary,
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
                    color = Cinema.TextSecondary,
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
                    Text(error, color = Cinema.Offline, fontSize = 12.sp)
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
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (active) Cinema.Gold else Color.White.copy(alpha = 0.35f))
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
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.ControlRadius),
                base = Glass.Sheet,
                sheen = 0.8f
            )
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .glassSurface(shape = CircleShape, base = Glass.Control)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            AppIconGlyph(icon = AppIcon.SHIELD, tint = Cinema.Gold, size = 18.dp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Nothing approved yet",
                color = Cinema.TextPrimary,
                style = CinemaType.SectionTitle
            )
            Text(
                "A parent can approve movies, series and live channels from Settings ▸ Parental, " +
                    "or switch to another profile with the parental PIN.",
                color = Cinema.TextMuted,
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
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.ControlRadius),
                base = Glass.Sheet,
                sheen = 0.8f
            )
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier
                .glassSurface(shape = CircleShape, base = Glass.Control)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            AppIconGlyph(icon = AppIcon.DOWNLOAD, tint = Cinema.Gold, size = 20.dp)
        }
        Text(
            "Build your Cinema Hall",
            color = Cinema.TextPrimary,
            style = CinemaType.SectionTitle
        )
        Text(
            "Import a TMDB list or an MDBList collection to start collecting.",
            color = Cinema.TextMuted,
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
    total: Int,
    onSettings: () -> Unit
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
                .background(if (pending > 0) Cinema.Pinging else Cinema.Online)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = when {
                enriching != null -> "Syncing · “$enriching”"
                pending > 0 -> "Syncing · $pending titles"
                else -> "Catalog · $total titles"
            },
            color = Cinema.TextMuted,
            fontSize = 11.sp
        )
        Spacer(Modifier.weight(1f))
        TvButton("SETTINGS", onSettings, style = TvButtonStyle.GHOST, compact = true)
    }
}
