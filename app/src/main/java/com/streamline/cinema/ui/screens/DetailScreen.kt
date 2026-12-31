package com.streamline.cinema.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.removeFromLibrary
import com.streamline.cinema.importItem
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.Episode
import com.streamline.cinema.data.Season
import com.streamline.cinema.data.SubtitleLanguageOption
import com.streamline.cinema.data.WatchProgress
import com.streamline.cinema.data.episodesAreFresh
import com.streamline.cinema.data.isSeasonWatched
import com.streamline.cinema.data.newEpisodeCount
import com.streamline.cinema.data.nextUpEpisode
import com.streamline.cinema.data.todayStamp
import com.streamline.cinema.data.trackedSeasons
import com.streamline.cinema.data.watchedEpisodesFor
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.AppIconGlyph
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.EpisodeActionsDialog
import com.streamline.cinema.ui.ErrorBanner
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.HeldBackdrop
import com.streamline.cinema.ui.InfoPill
import com.streamline.cinema.ui.LocalPosterStyle
import com.streamline.cinema.ui.LocalUiSounds
import com.streamline.cinema.ui.PosterImage
import com.streamline.cinema.ui.PosterRow
import com.streamline.cinema.ui.ResumeBadge
import com.streamline.cinema.ui.SectionHeader
import com.streamline.cinema.ui.SkeletonBox
import com.streamline.cinema.ui.SkeletonRail
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.formatRuntime
import com.streamline.cinema.ui.glassFrame
import com.streamline.cinema.ui.isActivateKey
import com.streamline.cinema.ui.solidSurface
import com.streamline.cinema.ui.rememberScreenListState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.streamline.cinema.data.formatEpisodeAirDate
import java.util.Locale

@Composable
fun DetailScreen(
    vm: CinemaViewModel,
    seed: CatalogItem,
    onBack: () -> Unit,
    onPlay: (CatalogItem, Int?, Int?, String?) -> Unit,
    onOpenRelated: (CatalogItem) -> Unit = {}
) {
    val settings by vm.settings.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    val library by vm.library.collectAsState()
    val progress by vm.progress.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val watchedMarks by vm.watchedEpisodes.collectAsState()
    val sniffedSeasons by vm.sniffedSeasons.collectAsState()
    val quickImport by vm.quickImport.collectAsState()
    val kidsApproved by vm.kidsMode.approved.collectAsState()
    val posterStyle = LocalPosterStyle.current

    var item by remember(seed.key) { mutableStateOf(seed) }
    var loading by remember(seed.key) { mutableStateOf(true) }
    var error by remember(seed.key) { mutableStateOf<String?>(null) }
    var detailRetry by remember(seed.key) { mutableStateOf(0) }
    var related by remember(seed.key) { mutableStateOf<List<CatalogItem>>(emptyList()) }
    var relatedLoading by remember(seed.key) { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var selectedSeason by remember(seed.key) {
        val resumeSeason = progress.values
            .filter { it.itemKey == seed.key && it.isResumable && it.season != null }
            .maxByOrNull { it.updatedAt }?.season
        mutableStateOf(
            resumeSeason
                ?: seed.seasons.firstOrNull { it.number > 0 }?.number
                ?: seed.seasons.firstOrNull()?.number
                ?: 1
        )
    }
    var episodes by remember(seed.key) { mutableStateOf<List<Episode>>(emptyList()) }
    var episodesLoading by remember(seed.key) { mutableStateOf(false) }
    var episodesError by remember(seed.key) { mutableStateOf<String?>(null) }
    var episodeRetry by remember(seed.key) { mutableStateOf(0) }
    var markingPast by remember(seed.key) { mutableStateOf(false) }
    var trackerNote by remember(seed.key) { mutableStateOf<String?>(null) }
    // The episode whose long-press menu is open; null keeps it hidden.
    var menuEpisode by remember(seed.key) { mutableStateOf<Episode?>(null) }

    val savedItem = remember(library, item.key) { library.firstOrNull { it.key == item.key } }
    val isFavorite = remember(favorites, item.key) { favorites.any { it.key == item.key } }
    val importingItem = quickImport.busy && quickImport.key == item.key
    val importStatus = quickImport.message?.takeIf { quickImport.key == item.key }
    val playFocus = remember { FocusRequester() }
    var detailFocused by remember { mutableStateOf(false) }
    // Keyed to the opened title: a different title must not inherit the previous
    // list position or focus requesters.
    val episodeFocusRequesters = remember(seed.key) { mutableMapOf<Pair<Int, Int>, FocusRequester>() }
    val episodeListState = remember(seed.key) { LazyListState() }
    // Hoisted out of the hero item so the action row keeps its scroll offset when
    // the hero scrolls off-screen and its content is recycled.
    val actionScroll = rememberScrollState()
    // Playback runs in its own activity, so this window loses focus while it is
    // open and comes back with nothing focused. Remember the control that started
    // playback and hand focus back on resume, or the D-pad is dead on return.
    var lastDetailFocus by remember(seed.key) { mutableStateOf("play") }
    val lifecycleOwner = LocalLifecycleOwner.current
    var focusReseed by remember { mutableIntStateOf(0) }
    val hasProgress = remember(progress, item.key) {
        progress.values.any { it.itemKey == item.key && it.fraction > 0f }
    }
    DisposableEffect(lifecycleOwner) {
        var wasPaused = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> wasPaused = true
                Lifecycle.Event.ON_RESUME -> if (wasPaused) {
                    wasPaused = false
                    focusReseed++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(focusReseed) {
        if (focusReseed == 0) return@LaunchedEffect
        delay(120)
        // Keep focus where the viewer already moved it; only reseed when returning
        // from playback leaves the page with no focused control.
        if (detailFocused) return@LaunchedEffect
        val episodeKey = lastDetailFocus.removePrefix("episode-")
        val parts = episodeKey.split("-")
        val seasonNumber = parts.getOrNull(0)?.toIntOrNull()
        val episodeNumber = parts.getOrNull(1)?.toIntOrNull()
        if (lastDetailFocus.startsWith("episode-") && seasonNumber != null && episodeNumber != null && seasonNumber == selectedSeason) {
            val idx = episodes.indexOfFirst { it.number == episodeNumber }
            if (idx >= 0) {
                try {
                    episodeListState.scrollToItem(idx)
                    delay(80)
                } catch (t: CancellationException) {
                    throw t
                } catch (_: Throwable) {
                }
            }
        }
        val restored = lastDetailFocus.startsWith("episode-") && seasonNumber != null && episodeNumber != null &&
            runCatching { episodeFocusRequesters[seasonNumber to episodeNumber]?.requestFocus() }.getOrNull() == true
        if (!restored) runCatching { playFocus.requestFocus() }
    }
    val trackedResume = remember(progress, seed.key) {
        progress.values
            .filter { it.itemKey == seed.key && it.isResumable }
            .maxByOrNull { it.updatedAt }
    }
    val today = remember { todayStamp() }
    val trackerSeasons = remember(item.seasons, sniffedSeasons[item.key]) {
        trackedSeasons(item, sniffedSeasons[item.key])
    }
    val watchedPairs = remember(progress, watchedMarks, item.key) {
        progress.values
            .filter { it.itemKey == item.key && it.season != null && it.episode != null && it.fraction >= 0.9f }
            .mapTo(mutableSetOf()) { (it.season ?: 0) to (it.episode ?: 0) } +
            watchedEpisodesFor(item.key, watchedMarks)
    }
    val recentPlayed = remember(progress, seed.key) { mostRecentPlayed(progress, seed.key) }
    val nextUp = remember(trackerSeasons, watchedPairs, recentPlayed, settings.nextUpFurthestWatched, today) {
        if (item.isSeries) {
            nextUpEpisode(
                trackerSeasons,
                watchedPairs,
                recentPlayed,
                settings.nextUpFurthestWatched,
                today
            )
        } else null
    }
    // Furthest-watched mode ignores a resume that sits behind the next up episode
    // (that is a rewatch), while most-recent mode keeps resuming where you stopped.
    val resumeHere = trackedResume?.takeIf { !item.isSeries || it.season == selectedSeason }
    val nextHere = nextUp?.takeIf { item.isSeries && it.first == selectedSeason }
    val (playNumber, playResume) = when {
        !item.isSeries -> null to resumeHere
        resumeHere != null && (nextHere == null || nextHere.second == resumeHere.episode) ->
            resumeHere.episode to resumeHere
        settings.nextUpFurthestWatched && nextHere != null -> nextHere.second to null
        resumeHere != null -> resumeHere.episode to resumeHere
        nextHere != null -> nextHere.second to null
        // No known episode means no button: episode 1 is only correct when it is
        // actually in the loaded list, never as a blind fallback.
        else -> episodes.firstOrNull { it.number > 0 }?.number to null
    }
    val playEpisode = episodes.firstOrNull { it.number == playNumber }
    val playSeason = if (item.isSeries) selectedSeason else null
    val playLabel = when {
        !item.isSeries -> if (playResume != null) "RESUME MOVIE" else "PLAY MOVIE"
        playNumber == null -> if (episodesLoading) "LOADING EPISODES…" else "NO EPISODES"
        playResume != null -> "RESUME S$selectedSeason E$playNumber"
        nextHere != null && playNumber == nextHere.second -> "NEXT UP S$selectedSeason E$playNumber"
        else -> "PLAY S$selectedSeason E$playNumber"
    }
    val playEnabled = !item.isSeries || playNumber != null

    LaunchedEffect(seed.key, detailRetry) {
        loading = true
        error = null
        if (settings.hasTmdbAccess && seed.tmdbId > 0) {
            try {
                val loaded = vm.loadDetails(seed.tmdbId, seed.type)
                item = loaded
                if (loaded.seasons.isNotEmpty()) {
                    val preferredSeason = if (loaded.isSeries) {
                        nextUpEpisode(
                            trackedSeasons(loaded, sniffedSeasons[seed.key]),
                            watchedPairs,
                            mostRecentPlayed(progress, seed.key),
                            settings.nextUpFurthestWatched,
                            todayStamp()
                        )?.first
                    } else null
                    selectedSeason = preferredSeason
                        ?.takeIf { season -> loaded.seasons.any { it.number == season } }
                        ?: trackedResume?.season
                            ?.takeIf { season -> loaded.seasons.any { it.number == season } }
                        ?: loaded.seasons.firstOrNull { it.number > 0 }?.number
                        ?: loaded.seasons.first().number
                }
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                error = t.message
                library.firstOrNull { it.key == seed.key }?.let { item = it }
            }
        } else {
            library.firstOrNull { it.key == seed.key }?.let { item = it }
        }
        loading = false
        // PLAY takes focus on first load and again after a retry: the error banner
        // that held focus leaves composition while the retry runs, so without this
        // a successful retry lands on a page with nothing focused.
        delay(150)
        if (!detailFocused) runCatching { playFocus.requestFocus() }
    }

    LaunchedEffect(seed.key, settings.hasTmdbAccess) {
        if (!settings.hasTmdbAccess) return@LaunchedEffect
        relatedLoading = true
        related = try {
            vm.loadRelated(seed)
        } catch (t: CancellationException) {
            throw t
        } catch (_: Throwable) {
            emptyList()
        }
        relatedLoading = false
    }

    LaunchedEffect(item.key, item.seasons, selectedSeason) {
        if (!item.isSeries || item.seasons.isEmpty()) return@LaunchedEffect
        // A season that disappeared (failed refresh, different item) must not
        // keep driving the episode query while another season is displayed.
        if (item.seasons.none { it.number == selectedSeason }) {
            selectedSeason = item.seasons.firstOrNull { it.number > 0 }?.number
                ?: item.seasons.first().number
        }
    }

    val selectedSeasonObj: Season? =
        item.seasons.firstOrNull { it.number == selectedSeason } ?: item.seasons.firstOrNull()

    val newEpisodes = remember(trackerSeasons, watchedPairs, today) {
        newEpisodeCount(trackerSeasons, watchedPairs, today)
    }
    val trackedSelectedSeason = selectedSeasonObj?.copy(
        episodes = episodes.ifEmpty { selectedSeasonObj.episodes }
    )
    val selectedSeasonWatched = trackedSelectedSeason?.let {
        isSeasonWatched(it, watchedPairs, today)
    } == true

    LaunchedEffect(selectedSeason) {
        try { episodeListState.scrollToItem(0) } catch (_: Exception) { }
    }
    LaunchedEffect(selectedSeason, item.key, episodeRetry) {
        val season = item.seasons.firstOrNull { it.number == selectedSeason }
        if (season != null && season.episodesAreFresh(today)) {
            episodes = season.episodes
            episodesError = null
            return@LaunchedEffect
        }
        // The previous season's list must never stand in for this one: its
        // episode numbers would be played against the newly selected season.
        episodes = emptyList()
        episodesError = null
        if (item.isSeries && settings.hasTmdbAccess) {
            episodesLoading = true
            try {
                val loaded = vm.loadSeasonEpisodes(item, selectedSeason)
                episodes = loaded
                item = item.copy(
                    seasons = item.seasons.map {
                        if (it.number == selectedSeason) {
                            it.copy(episodes = loaded, episodeCount = if (it.episodeCount > 0) it.episodeCount else loaded.size)
                        } else it
                    }
                )
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                episodesError = t.message
            }
            episodesLoading = false
        }
    }

    // Warm the next season in the background so a season change does not wait
    // on the network, then keep its stills in Coil's disk cache.
    LaunchedEffect(item.key, selectedSeason, item.isSeries, settings.hasTmdbAccess) {
        if (!item.isSeries) return@LaunchedEffect
        val next = item.seasons.filter { it.number > selectedSeason }.minByOrNull { it.number }
            ?: return@LaunchedEffect
        if (settings.hasTmdbAccess && !next.episodesAreFresh(today)) {
            val loaded = try {
                vm.loadSeasonEpisodes(item, next.number)
            } catch (t: CancellationException) {
                throw t
            } catch (_: Throwable) {
                emptyList()
            }
            if (loaded.isNotEmpty()) {
                item = item.copy(
                    seasons = item.seasons.map { season ->
                        if (season.number == next.number) {
                            season.copy(
                                episodes = loaded,
                                episodeCount = if (season.episodeCount > 0) season.episodeCount else loaded.size
                            )
                        } else season
                    }
                )
            }
        }
    }

    val stillPrefetchUrls = remember(episodes, item.seasons, selectedSeason) {
        val next = item.seasons.filter { it.number > selectedSeason }.minByOrNull { it.number }
        ((episodes.ifEmpty { item.seasons.firstOrNull { it.number == selectedSeason }?.episodes.orEmpty() }) +
            next?.episodes.orEmpty())
            .mapNotNull { it.stillUrl?.takeIf { url -> url.isNotBlank() } }
            .distinct()
            .take(24)
    }
    val imageContext = LocalContext.current
    val imageDensity = LocalDensity.current
    LaunchedEffect(stillPrefetchUrls) {
        if (stillPrefetchUrls.isEmpty()) return@LaunchedEffect
        val width = with(imageDensity) { 148.dp.roundToPx() }
        val height = with(imageDensity) { 84.dp.roundToPx() }
        val loader = imageContext.imageLoader
        stillPrefetchUrls.forEach { url ->
            loader.enqueue(
                ImageRequest.Builder(imageContext)
                    .data(url)
                    .size(width, height)
                    .build()
            )
        }
    }

    val progressByPlaybackKey: Map<String, WatchProgress> = progress

    // Fixed copy slots keep the action row at one height while details load and
    // while a studio logo replaces the text title.
    val detailContext = LocalContext.current
    val detailDensity = LocalDensity.current
    var logoReady by remember(item.logoUrl) { mutableStateOf(false) }
    val titleSlotHeight = with(detailDensity) {
        maxOf(DetailLogoHeight, (CinemaType.DetailTitle.lineHeight * 2f).toDp())
    }
    val taglineHeight = with(detailDensity) { DetailTaglineLineHeight.toDp() }
    val synopsisHeight = with(detailDensity) { (DetailSynopsisLineHeight * 5f).toDp() }
    // The seasons item pads 12 dp above and below the pane, so the pane gets the
    // screen height minus that padding. Whole rows only.
    val episodePaneMaxHeight = (LocalConfiguration.current.screenHeightDp - 24).dp

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onFocusChanged { detailFocused = it.hasFocus }
    ) {
        HeldBackdrop(
            url = item.backdropUrl ?: item.posterUrl,
            contentDescription = item.title,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = 0.35f),
                        0.45f to MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                        1f to MaterialTheme.colorScheme.background
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = 0.75f),
                        0.55f to Color.Transparent,
                        1f to MaterialTheme.colorScheme.background.copy(alpha = 0.25f)
                    )
                )
        )

        // Pinned above the scrolling page so BACK and the page context stay on
        // screen. Drawn first in composition so D-pad focus order starts here
        // and Down leaves the BACK button for the content below.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(1f)
                .background(
                    Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                        0.65f to MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                        1f to Color.Transparent
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 40.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvButton(
                    "BACK",
                    onBack,
                    style = TvButtonStyle.GHOST,
                    glyph = "←",
                    compact = true,
                    modifier = Modifier.focusProperties { down = playFocus }
                )
                Spacer(Modifier.width(20.dp))
                Text(
                    text = if (item.isSeries) "SERIES THEATER" else "MOVIE THEATER",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    letterSpacing = 1.8.sp
                )
                Spacer(Modifier.weight(1f))
                importStatus?.let {
                    Text(
                        it,
                        color = when {
                            quickImport.busy -> MaterialTheme.colorScheme.onSurfaceVariant
                            quickImport.success -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                        },
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        LazyColumn(
            state = rememberScreenListState("detail.${seed.key}"),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = DetailTopBarHeight, bottom = 60.dp)
        ) {
            item(key = "heroInfo") {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 48.dp)
                        .padding(top = 24.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        Modifier
                            .width(posterStyle.cardWidth)
                            .aspectRatio(posterStyle.aspectRatio)
                            .glassFrame(RoundedCornerShape(CinemaDimens.CardRadius))
                    ) {
                        PosterImage(
                            url = item.posterUrl,
                            title = item.title,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(30.dp))
                    Column(Modifier.weight(1f).padding(top = 4.dp)) {
                        playResume?.let {
                            ResumeBadge(it.resumeLabel)
                            Spacer(Modifier.height(10.dp))
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(titleSlotHeight),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            // The text title stays until the logo art has decoded, so a
                            // slow or failed logo never leaves the hero without a title.
                            if (item.logoUrl.isNullOrBlank() || !logoReady) {
                                Text(
                                    text = item.title,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = CinemaType.DetailTitle,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!item.logoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(detailContext)
                                        .data(item.logoUrl)
                                        .build(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.BottomStart,
                                    onSuccess = { logoReady = true },
                                    modifier = Modifier
                                        .widthIn(max = 440.dp)
                                        .height(DetailLogoHeight)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        // Always reserved: a title without a tagline must not close
                        // the gap and move the rows below after details load.
                        Text(
                            text = item.tagline,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            lineHeight = DetailTaglineLineHeight,
                            fontStyle = FontStyle.Italic,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.height(taglineHeight)
                        )
                        Spacer(Modifier.height(6.dp))
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item.rating?.let {
                                InfoPill("%.1f".format(it), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), icon = AppIcon.STAR)
                            }
                            item.certification?.takeIf { it.isNotBlank() }?.let {
                                InfoPill(it, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.surfaceContainerHigh, icon = AppIcon.SHIELD)
                            }
                            item.yearLabel.takeIf { it.isNotBlank() }?.let {
                                InfoPill(it, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                            }
                            if (!item.isSeries) {
                                formatRuntime(item.runtimeMinutes)?.let {
                                    InfoPill(it, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                                }
                            } else {
                                formatRuntime(item.runtimeMinutes)?.let {
                                    InfoPill("$it / ep", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                                }
                                val seasonCount = item.seasons.count { it.number > 0 }
                                if (seasonCount > 0) InfoPill("$seasonCount seasons", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                                if (playNumber != null) {
                                    InfoPill(
                                        "Season $selectedSeason • Episode $playNumber",
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    )
                                }
                            }
                            item.voteCount?.takeIf { it > 0 }?.let {
                                InfoPill("${"%,d".format(it)} votes", MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (item.genres.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item.genres.take(3).forEach { genre ->
                                    InfoPill(genre, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                                }
                                InfoPill(
                                    if (profile.audioLanguage.isBlank()) {
                                        "AUDIO · ORIGINAL"
                                    } else {
                                        "AUDIO · ${profile.audioLanguage.uppercase(Locale.ROOT)}"
                                    },
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                val subtitleBadge = when (val code = profile.subtitleLanguage) {
                                    SubtitleLanguageOption.OFF.code, "" -> "SUBS · OFF"
                                    SubtitleLanguageOption.DEVICE.code,
                                    SubtitleLanguageOption.MATCH_AUDIO.code -> "SUBS · AUTO"
                                    else -> "SUBS · ${code.uppercase(Locale.ROOT)}"
                                }
                                InfoPill(
                                    subtitleBadge,
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            }
                        }
                        val creditLine = buildList {
                            if (item.cast.isNotEmpty()) {
                                add(("Cast: " + item.cast.take(4).joinToString(", ")))
                            }
                            if (item.director.isNotBlank()) {
                                add((if (item.isSeries) "Created by: " else "Director: ") + item.director)
                            }
                        }.joinToString("   ·   ")
                        if (creditLine.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = creditLine,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 720.dp)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = item.overview.ifBlank { "No synopsis is available for this title yet." },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = DetailSynopsisLineHeight,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .height(synopsisHeight)
                        )
                        if (error != null) {
                            Spacer(Modifier.height(12.dp))
                            ErrorBanner(
                                message = error ?: "",
                                modifier = Modifier.widthIn(max = 640.dp),
                                onRetry = { detailRetry++ }
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(actionScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                label = playLabel,
                                icon = AppIcon.PLAY,
                                enabled = playEnabled,
                                onClick = {
                                    onPlay(
                                        item,
                                        playSeason,
                                        playNumber,
                                        playEpisode?.title ?: playResume?.episodeTitle
                                    )
                                },
                                modifier = Modifier.onFocusChanged {
                                    if (it.isFocused) lastDetailFocus = "play"
                                },
                                style = TvButtonStyle.PRIMARY,
                                dense = true,
                                focusRequester = playFocus
                            )
                            TvButton(
                                label = if (isFavorite) "FAVORITED" else "FAVORITE",
                                icon = if (isFavorite) AppIcon.STAR else AppIcon.STAR_OUTLINE,
                                style = TvButtonStyle.SECONDARY,
                                dense = true,
                                onClick = { vm.toggleFavorite(item) }
                            )
                            if (savedItem == null && item.key !in kidsApproved) {
                                TvButton(
                                    label = if (importingItem) "IMPORTING…" else "ADD TO LIBRARY",
                                    icon = AppIcon.PLUS,
                                    style = TvButtonStyle.SECONDARY,
                                    dense = true,
                                    enabled = !importingItem,
                                    onClick = { vm.importItem(item) }
                                )
                            }
                            // Only titles in the hall can appear in a Kids profile, so the
                            // approval lives next to them, and only adults can change it.
                            // Approving moves the title out of the adult library.
                            if (!profile.isKids) {
                                val inKids = item.key in kidsApproved
                                TvButton(
                                    label = if (inKids) "IN KIDS LIBRARY" else "ADD TO KIDS",
                                    icon = if (inKids) AppIcon.CHECK else AppIcon.SHIELD,
                                    style = TvButtonStyle.SECONDARY,
                                    dense = true,
                                    onClick = {
                                        if (!inKids && savedItem == null) vm.importItem(item)
                                        vm.kidsMode.setApproved(item.key, !inKids)
                                    }
                                )
                            }
                            if (savedItem != null) {
                                TvButton(
                                    label = "REMOVE",
                                    style = TvButtonStyle.DANGER,
                                    compact = true,
                                    onClick = { confirmRemove = true }
                                )
                            }
                            if (loading) {
                                Text("Refreshing details…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            if (item.isSeries) {
                item(key = "seasonHeader") {
                    Column(Modifier.padding(start = 48.dp, end = 48.dp, top = 30.dp)) {
                        SectionHeader(
                            title = "Seasons & Episodes",
                            subtitle = if (item.seasons.isEmpty()) "No season data yet" else "${item.seasons.size} seasons"
                        )
                        if (isFavorite) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvButton(
                                    label = if (selectedSeasonWatched) {
                                        "UNMARK S$selectedSeason"
                                    } else {
                                        "MARK S$selectedSeason WATCHED"
                                    },
                                    icon = AppIcon.CHECK,
                                    style = TvButtonStyle.SECONDARY,
                                    compact = true,
                                    enabled = trackedSelectedSeason != null,
                                    onClick = {
                                        trackedSelectedSeason?.let { season ->
                                            vm.toggleSeasonWatched(item, season, episodes)
                                            trackerNote = null
                                        }
                                    }
                                )
                                TvButton(
                                    label = if (markingPast) "MARKING…" else "MARK PAST SEASONS",
                                    glyph = "⏮",
                                    style = TvButtonStyle.SECONDARY,
                                    compact = true,
                                    enabled = !markingPast && selectedSeason > 1,
                                    onClick = {
                                        markingPast = true
                                        trackerNote = null
                                        vm.togglePastSeasonsWatched(item, selectedSeason) { marked, count ->
                                            markingPast = false
                                            trackerNote = when {
                                                count == 0 -> "No aired episodes in earlier seasons"
                                                marked -> "Marked $count episodes watched"
                                                else -> "Cleared $count watched episodes"
                                            }
                                        }
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                                newEpisodes?.let {
                                    Text(
                                        text = "$it NEW EPISODE${if (it == 1) "" else "S"}",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.2.sp
                                    )
                                }
                            }
                            trackerNote?.let {
                                Spacer(Modifier.height(8.dp))
                                Text(it, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), fontSize = 11.sp)
                            }
                        }
                    }
                }
                item(key = "seasonsAndEpisodes") {
                    Row(
                        modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.width(180.dp)
                        ) {
                            item.seasons.forEach { season ->
                                Chip(
                                    label = if (season.number == 0) "Specials" else season.displayName +
                                        (if (season.episodeCount > 0) " · ${season.episodeCount} ep" else ""),
                                    selected = season.number == selectedSeason,
                                    onClick = { selectedSeason = season.number },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            if (episodesLoading) {
                                val expectedRows = selectedSeasonObj?.episodeCount?.takeIf { it > 0 } ?: 3
                                Column(
                                    modifier = Modifier.height(
                                        episodePaneHeight(expectedRows, episodePaneMaxHeight)
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(EpisodeRowGap)
                                ) {
                                    repeat(episodeVisibleRows(expectedRows, episodePaneMaxHeight)) {
                                        SkeletonBox(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(EpisodeRowHeight),
                                            shape = RoundedCornerShape(CinemaDimens.RowRadius)
                                        )
                                    }
                                }
                            } else if (episodesError != null) {
                                ErrorBanner(
                                    message = episodesError ?: "",
                                    onRetry = { episodeRetry++ }
                                )
                            } else if (episodes.isEmpty() && item.seasons.isNotEmpty()) {
                                Text(
                                    "Episodes will appear as soon as details finish loading.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            } else {
                                val paneHeight = episodePaneHeight(episodes.size, episodePaneMaxHeight)
                                LazyColumn(
                                    state = episodeListState,
                                    modifier = Modifier.height(paneHeight),
                                    verticalArrangement = Arrangement.spacedBy(EpisodeRowGap)
                                ) {
                                    items(
                                        episodes,
                                        key = { episode -> "episode-${selectedSeason}-${episode.number}" }
                                    ) { episode ->
                                        val playbackKey = item.playbackKey(selectedSeason, episode.number)
                                        val episodeFocus = remember(selectedSeason, episode.number) {
                                            episodeFocusRequesters.getOrPut(selectedSeason to episode.number) { FocusRequester() }
                                        }
                                        EpisodeRow(
                                            episode = episode,
                                            seasonNumber = selectedSeason,
                                            progress = progressByPlaybackKey[playbackKey],
                                            watched = (selectedSeason to episode.number) in watchedPairs,
                                            focusRequester = episodeFocus,
                                            onFocused = { lastDetailFocus = "episode-${selectedSeason}-${episode.number}" },
                                            onPlay = {
                                                onPlay(item, selectedSeason, episode.number, episode.title)
                                            },
                                            onLongPress = { menuEpisode = episode }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                relatedSection(relatedLoading, related, onOpenRelated)
            } else {
                relatedSection(relatedLoading, related, onOpenRelated)
                item(key = "about") {
                    Box(Modifier.padding(start = 48.dp, end = 48.dp, top = 30.dp)) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .clip(RoundedCornerShape(CinemaDimens.RowRadius))
                                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.75f))
                                .padding(20.dp)
                        ) {
                            Text(
                                "STREAM FORMATS",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Native playback supports MP4, MKV, WebM, HLS (.m3u8) and MPEG-DASH (.mpd) " +
                                    "with ABR, fast-start buffering and a D-pad control overlay. " +
                                    "Direct catalog links and Stremio addon sources fail over automatically.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        }

    }

    if (confirmRemove) {
        Dialog(onDismissRequest = { confirmRemove = false }) {
            // The destructive action stays second so the dialog opens on KEEP.
            val keepFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                delay(80)
                runCatching { keepFocus.requestFocus() }
            }
            Column(
                modifier = Modifier
                    .width(460.dp)
                    .clip(RoundedCornerShape(CinemaDimens.CardRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(24.dp)
            ) {
                Text(
                    "Remove from library?",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = CinemaType.SectionTitle
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "“${item.title}” will be removed from your catalog. It can be imported again at any time.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = CinemaType.Body
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvButton(
                        "REMOVE",
                        style = TvButtonStyle.DANGER,
                        onClick = {
                            vm.removeFromLibrary(item)
                            confirmRemove = false
                            onBack()
                        }
                    )
                    TvButton(
                        "KEEP",
                        style = TvButtonStyle.SECONDARY,
                        onClick = { confirmRemove = false },
                        focusRequester = keepFocus
                    )
                }
            }
        }
    }

    menuEpisode?.let { episode ->
        val watched = (selectedSeason to episode.number) in watchedPairs
        EpisodeActionsDialog(
            kicker = "S$selectedSeason E${episode.number}",
            title = episode.title,
            watched = watched,
            canRemoveFromContinue = hasProgress,
            onMarkWatched = {
                vm.setEpisodeWatched(item, selectedSeason, episode.number, !watched)
                menuEpisode = null
            },
            onMarkWatchedUntilHere = {
                vm.markEpisodesWatchedUntil(item, selectedSeason, episode.number)
                menuEpisode = null
            },
            onRemoveFromContinue = {
                vm.removeProgressForItem(item.key)
                menuEpisode = null
            },
            onDismiss = { menuEpisode = null }
        )
    }
}

/**
 * The recommendations rail. Series append it after the season picker and
 * episode list so the episodes a viewer came for sit above the fold.
 */
private fun LazyListScope.relatedSection(
    loading: Boolean,
    related: List<CatalogItem>,
    onOpenRelated: (CatalogItem) -> Unit
) {
    if (loading) {
        item(key = "relatedLoading") {
            // SkeletonRail mirrors PosterRow's gutter, header and card geometry.
            SkeletonRail(
                title = "More Like This",
                subtitle = "Finding titles with the same pull",
                modifier = Modifier.padding(start = 48.dp, end = 48.dp, top = 26.dp)
            )
        }
    } else if (related.isNotEmpty()) {
        item(key = "related") {
            Box(Modifier.padding(start = 48.dp, end = 48.dp, top = 26.dp)) {
                PosterRow(
                    title = "More Like This",
                    subtitle = "Picked from TMDB recommendations",
                    items = related,
                    onItemClick = onOpenRelated,
                    focusSurface = "detail.related"
                )
            }
        }
    }
}

// Holding the remote's centre key this long opens the episode menu instead of playing.
private const val LONG_PRESS_MS = 600L

// Height of the pinned detail top bar: a compact button plus 20 dp padding above and below.
private val DetailTopBarHeight = 76.dp

// Detail hero metrics. The tagline and synopsis slots reserve their full line
// counts so the action row never moves between picks or while details load.
private val DetailLogoHeight = 76.dp
private val DetailTaglineLineHeight = 18.sp
private val DetailSynopsisLineHeight = 20.sp

// Measured height of one EpisodeRow: the 148 dp x 16:9 still with the row's 10 dp
// inner padding and 10 dp vertical outer padding, plus the 10 dp gap between rows.
private val EpisodeRowHeight = 113.dp
private val EpisodeRowGap = 10.dp

/** Whole episode rows that fit in the pane: never more than fit the screen height. */
private fun episodeVisibleRows(rows: Int, maxHeight: Dp): Int {
    val fit = ((maxHeight + EpisodeRowGap) / (EpisodeRowHeight + EpisodeRowGap)).toInt()
        .coerceAtLeast(1)
    return minOf(rows, fit).coerceAtLeast(1)
}

/** Height of the episode pane for [rows] entries: whole rows only, capped to [maxHeight]. */
private fun episodePaneHeight(rows: Int, maxHeight: Dp): Dp {
    val full = episodeVisibleRows(rows, maxHeight)
    return EpisodeRowHeight * full.toFloat() + EpisodeRowGap * (full - 1).toFloat()
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    seasonNumber: Int,
    progress: WatchProgress?,
    watched: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onPlay: () -> Unit,
    onLongPress: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val scope = rememberCoroutineScope()
    // D-pad long press is a key being held, not a pointer gesture: the menu
    // opens once the centre key has been down for LONG_PRESS_MS and the key-up
    // that follows is swallowed so it cannot also start playback.
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var holding by remember { mutableStateOf(false) }
    // Remotes repeat KeyDown while held. Without this latch the repeats after the
    // timer fires re-arm the hold, and the release would fall through to playback
    // (opening the source picker) on top of the menu.
    var consumed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { holdJob?.cancel() } }
    val shape = RoundedCornerShape(CinemaDimens.RowRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp, vertical = 5.dp)
            .focusRequester(focusRequester)
            .solidSurface(
                shape = shape,
                focused = focused,
                base = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                scale = FocusScale.ROW)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    sounds.focus()
                    onFocused()
                } else {
                    holdJob?.cancel()
                    holdJob = null
                    holding = false
                    consumed = false
                }
            }
            .focusable()
            .onKeyEvent { event ->
                if (!isActivateKey(event.key)) {
                    return@onKeyEvent false
                }
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        if (!consumed && !holding) {
                            holding = true
                            holdJob = scope.launch {
                                delay(LONG_PRESS_MS)
                                holding = false
                                consumed = true
                                sounds.select()
                                onLongPress()
                            }
                        }
                        true
                    }
                    KeyEventType.KeyUp -> {
                        holdJob?.cancel()
                        holdJob = null
                        if (consumed) {
                            consumed = false
                        } else if (holding) {
                            holding = false
                            sounds.select()
                            onPlay()
                        }
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        runCatching { focusRequester.requestFocus() }
                        sounds.select()
                        onPlay()
                    },
                    onLongPress = {
                        runCatching { focusRequester.requestFocus() }
                        sounds.select()
                        onLongPress()
                    }
                )
            }
            .semantics {
                role = Role.Button
                onClick(label = "Play episode") {
                    onPlay()
                    true
                }
                onLongClick(label = "Episode options") {
                    onLongPress()
                    true
                }
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(148.dp)
                .aspectRatio(16f / 9f)
                .glassFrame(RoundedCornerShape(CinemaDimens.RowRadius))
        ) {
            PosterImage(
                url = episode.stillUrl,
                title = episode.title,
                description = null,
                targetWidth = with(LocalDensity.current) { 148.dp.roundToPx() },
                targetHeight = with(LocalDensity.current) { (148.dp * 9f / 16f).roundToPx() },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.Black.copy(alpha = 0.5f))
            ) {
                progress?.let {
                    Box(
                        Modifier
                            .fillMaxWidth(it.fraction)
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoPill(
                    "S$seasonNumber E${episode.number}",
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                )
                progress?.takeIf { it.isResumable }?.let {
                    Spacer(Modifier.width(8.dp))
                    ResumeBadge(it.resumeLabel, compact = true)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = episode.title,
                    color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    style = CinemaType.CardTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            val airLabel = formatEpisodeAirDate(episode.airDate)
            val runtimeLabel = formatRuntime(episode.runtimeMinutes)
            if (airLabel != null || runtimeLabel != null) {
                Spacer(Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    airLabel?.let {
                        Text(
                            text = it.uppercase(Locale.US),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            fontSize = 9.sp,
                            letterSpacing = 1.2.sp,
                            maxLines = 1
                        )
                    }
                    if (airLabel != null && runtimeLabel != null) {
                        Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                    runtimeLabel?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
            if (episode.overview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = episode.overview,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (watched) {
            Text(
                text = "WATCHED",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        } else {
            AppIconGlyph(
                icon = AppIcon.PLAY,
                tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                size = 15.dp,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
    }
}

/** Last episode that was actually played, used when next up follows recency. */
private fun mostRecentPlayed(progress: Map<String, WatchProgress>, itemKey: String): Pair<Int, Int>? =
    progress.values
        .filter { it.itemKey == itemKey && it.season != null && it.episode != null && it.positionMs > 0 }
        .maxByOrNull { it.updatedAt }
        ?.let { (it.season ?: 0) to (it.episode ?: 0) }
