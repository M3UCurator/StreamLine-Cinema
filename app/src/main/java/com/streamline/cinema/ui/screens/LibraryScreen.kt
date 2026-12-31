package com.streamline.cinema.ui.screens

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.removeFromLibrary
import com.streamline.cinema.data.AddonFilters
import com.streamline.cinema.data.BROWSE_GENRES
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.data.SortMode
import com.streamline.cinema.data.sortedFor
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.EmptyState
import com.streamline.cinema.ui.LocalFocusMemory
import com.streamline.cinema.ui.LocalPosterStyle
import com.streamline.cinema.ui.PosterCard
import com.streamline.cinema.ui.PosterRow
import com.streamline.cinema.ui.RestoreSurfaceFocus
import com.streamline.cinema.ui.SectionHeader
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.countLabel
import com.streamline.cinema.ui.rememberScreenGridState
import com.streamline.cinema.ui.rememberScreenListState
import kotlinx.coroutines.delay

/** Horizontal gap between grid cards; the column count below must use the same value. */
private val GridGap = 18.dp

@Composable
fun LibraryScreen(
    vm: CinemaViewModel,
    type: MediaType,
    onOpenDetail: (CatalogItem) -> Unit,
    onImport: () -> Unit
) {
    val library by vm.library.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    val settings by vm.settings.collectAsState()
    val home by vm.home.collectAsState()
    val progress by vm.progress.collectAsState()
    val addonMovies by vm.addonMovies.collectAsState()
    val addonShows by vm.addonShows.collectAsState()
    val addonMovieFilters by vm.addonMovieFilters.collectAsState()
    val addonShowFilters by vm.addonShowFilters.collectAsState()
    val favorites by vm.favorites.collectAsState()

    val isMoviePage = type == MediaType.MOVIE
    val allAddonItems = if (isMoviePage) addonMovies else addonShows
    val loadMoreAddons = if (isMoviePage) ({ vm.loadMoreAddonMovies() }) else ({ vm.loadMoreAddonShows() })
    // Genre and year are stored per type, so Movies and TV Shows keep separate filters.
    val filters = if (isMoviePage) addonMovieFilters else addonShowFilters
    val addonTitle = if (isMoviePage) "Addon Movies" else "Addon TV Shows"
    val addonSurface = if (isMoviePage) "movies.addon" else "shows.addon"
    val setFilter: (String, String) -> Unit = { key, value ->
        val current = filters[key].orEmpty()
        val next = if (current == value) "" else value
        if (next != current) {
            if (isMoviePage) vm.setAddonMovieFilter(key, next) else vm.setAddonShowFilter(key, next)
        }
    }
    val selectedGenre = filters["genre"].orEmpty()
    val selectedYear = filters["year"].orEmpty()
    val filterActive = selectedGenre.isNotBlank() || selectedYear.isNotBlank()
    val matchesFilters: (CatalogItem) -> Boolean = { item ->
        AddonFilters.genreMatches(item.genres, selectedGenre, type) &&
            AddonFilters.yearMatches(item.year, selectedYear)
    }
    // Sort is stored per type, so Movies and TV Shows keep their own order.
    val sortMode = if (isMoviePage) settings.movieSortMode else settings.showSortMode
    val items = remember(library, type, sortMode, selectedGenre, selectedYear) {
        library
            .filter { it.type == type }
            .filter(matchesFilters)
            .sortedFor(sortMode)
    }
    // Addon items rarely carry genre names until TMDB enrichment. The addon request
    // sends the genre extra when a catalog advertises it, so the local genre check
    // only rejects items that state a genre.
    val addonItems = remember(allAddonItems, type, selectedGenre, selectedYear) {
        allAddonItems.filter { item ->
            AddonFilters.yearMatches(item.year, selectedYear) &&
                (item.genres.isEmpty() || AddonFilters.genreMatches(item.genres, selectedGenre, type))
        }
    }
    val discoverAll = if (isMoviePage) home.popularMovies else home.popularShows
    val discover = remember(discoverAll, type, selectedGenre, selectedYear) {
        discoverAll.filter(matchesFilters)
    }
    var managing by remember(type) { mutableStateOf(false) }
    // Title waiting on the confirm-remove dialog; null keeps the dialog hidden.
    var pendingRemove by remember(type) { mutableStateOf<CatalogItem?>(null) }
    val progressByKey = remember(progress) {
        progress.values.groupBy { it.groupKey }.mapValues { (_, entries) ->
            entries.maxByOrNull { it.updatedAt }
        }
    }
    val favoriteKeys = remember(favorites) { favorites.map { it.key }.toSet() }
    val posterStyle = LocalPosterStyle.current
    val isKids = profile.isKids
    val countText = countLabel(
        items.size,
        if (isMoviePage) "title" else "series",
        if (isMoviePage) "titles" else "series"
    )
    val focusMemory = LocalFocusMemory.current
    val gridSurface = if (isMoviePage) "movies.grid" else "shows.grid"
    val railSurface = "$gridSurface.rail"
    val discoverSurface = "$gridSurface.discover"
    // Three focus surfaces live on this page: the My Movies rail, the All Movies
    // grid and the Discover/Popular grid. Restore the one the viewer left, or the
    // All Movies grid when they came from another tab.
    val entrySurface = remember {
        val last = focusMemory.lastSurface
        if (last == railSurface || last == discoverSurface) last else gridSurface
    }
    RestoreSurfaceFocus(entrySurface)
    val restoring = focusMemory.recall(gridSurface) != null ||
        focusMemory.recall(railSurface) != null ||
        focusMemory.recall(discoverSurface) != null

    val importFocus = remember { FocusRequester() }
    val railFirstFocus = remember { FocusRequester() }
    val sortFirstFocus = remember { FocusRequester() }
    val gridRequesters = remember(items) { items.map { FocusRequester() } }
    val discoverRequesters = remember(discover) { discover.map { FocusRequester() } }
    var pageFocused by remember { mutableStateOf(false) }
    // True once anything in the page has taken focus in the current fallback
    // window. If focus then leaves to the tab bar, the fallback must not pull it back.
    var pageClaimed by remember { mutableStateOf(false) }
    // Bumped after a remove so the fallback below runs once remaining cards have
    // had their chance to claim the restore.
    var fallbackTick by remember { mutableIntStateOf(0) }
    val latestItems by rememberUpdatedState(items)
    val latestKids by rememberUpdatedState(isKids)
    fun focusPage() {
        when {
            latestItems.isNotEmpty() -> runCatching { railFirstFocus.requestFocus() }
            !latestKids -> runCatching { importFocus.requestFocus() }
            else -> runCatching { sortFirstFocus.requestFocus() }
        }
    }
    fun removeTitle(item: CatalogItem) {
        val index = items.indexOfFirst { it.key == item.key }
        val neighbour = if (index < 0) null else items.getOrNull(index + 1) ?: items.getOrNull(index - 1)
        // Re-claim focus on the surface the removed card lived on.
        val surface = if (focusMemory.lastSurface == railSurface) railSurface else gridSurface
        vm.removeFromLibrary(item)
        if (neighbour != null) {
            focusMemory.record(surface, neighbour.key)
            focusMemory.requestRestore(surface)
        } else {
            managing = false
        }
        fallbackTick++
    }
    LaunchedEffect(entrySurface) {
        // Cards claim a restore ~90 ms after the request; the first rail card takes
        // focus at ~120 ms when nothing is remembered. After that, fall back so the
        // remote is never left without a target.
        delay(340)
        if (!focusMemory.appFocused && !pageFocused && !pageClaimed) focusPage()
    }
    LaunchedEffect(fallbackTick) {
        if (fallbackTick == 0) return@LaunchedEffect
        // A removed focused card leaves the page with no focus; let the neighbour
        // restore claim it, then fall back if nothing did.
        pageClaimed = false
        delay(260)
        if (!focusMemory.appFocused && !pageFocused && !pageClaimed) focusPage()
    }

    Column(
        Modifier
            .fillMaxSize()
            .onFocusChanged {
                pageFocused = it.hasFocus
                if (it.hasFocus) pageClaimed = true
            }
    ) {
        Column(
            Modifier.padding(
                start = CinemaDimens.ScreenGutter,
                end = CinemaDimens.ScreenGutter,
                top = 20.dp
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        text = "LIBRARY",
                        color = MaterialTheme.colorScheme.primary,
                        style = CinemaType.Kicker
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isMoviePage) "Movies" else "TV Shows",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = CinemaType.PageTitle
                    )
                    Text(
                        text = countText,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = CinemaType.BodySmall
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (items.isNotEmpty()) {
                        // TvButton reserves the wider label itself, so DONE and
                        // REMOVE TITLES share one button box and the pressed button
                        // never moves.
                        TvButton(
                            label = if (managing) "DONE" else "REMOVE TITLES",
                            style = if (managing) TvButtonStyle.PRIMARY else TvButtonStyle.DANGER,
                            compact = true,
                            icon = if (managing) AppIcon.CHECK else AppIcon.CLOSE,
                            reserveLabel = "REMOVE TITLES",
                            onClick = { managing = !managing }
                        )
                    }
                    // Kids have no Playroom or Import route: the parent curates
                    // their library, so there is nothing for them to add here.
                    if (!isKids) {
                        TvButton(
                            "IMPORT",
                            onImport,
                            style = TvButtonStyle.SECONDARY,
                            compact = true,
                            icon = AppIcon.DOWNLOAD,
                            focusRequester = importFocus
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        Column(
            Modifier.padding(
                start = CinemaDimens.ScreenGutter,
                end = CinemaDimens.ScreenGutter
            )
        ) {
            val filterRowState = rememberScreenListState("$gridSurface.filters")
            val filterSnap = rememberSnapFlingBehavior(lazyListState = filterRowState)
            // One row for the whole screen: sort, genre and year. Chips scroll and
            // snap with 8 dp gaps, so PILL growth never overlaps a neighbour.
            LazyRow(
                state = filterRowState,
                flingBehavior = filterSnap,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                item(key = "filterLabelSort") { FilterGroupLabel("SORT") }
                SortMode.entries.forEach { mode ->
                    item(key = mode.name) {
                        Chip(
                            label = when (mode) {
                                SortMode.RECENT -> "Recently added"
                                SortMode.TITLE -> "A – Z"
                                SortMode.RATING -> "Rating"
                                SortMode.YEAR -> "Year"
                            },
                            selected = sortMode == mode,
                            onClick = {
                                vm.saveSettings {
                                    if (isMoviePage) it.copy(movieSortMode = mode)
                                    else it.copy(showSortMode = mode)
                                }
                            },
                            focusRequester = if (mode == SortMode.entries.first()) sortFirstFocus else null
                        )
                    }
                }
                item(key = "filterLabelGenre") { FilterGroupLabel("GENRE", start = 12.dp) }
                item(key = "genre-all") {
                    Chip(
                        label = "All",
                        selected = selectedGenre.isBlank(),
                        onClick = { setFilter("genre", "") }
                    )
                }
                BROWSE_GENRES.forEach { genre ->
                    item(key = "genre-${genre.name}") {
                        Chip(
                            label = genre.name,
                            selected = selectedGenre == genre.name,
                            onClick = { setFilter("genre", genre.name) }
                        )
                    }
                }
                item(key = "filterLabelYear") { FilterGroupLabel("YEAR", start = 12.dp) }
                item(key = "year-all") {
                    Chip(
                        label = "All",
                        selected = selectedYear.isBlank(),
                        onClick = { setFilter("year", "") }
                    )
                }
                (2026 downTo 2020).forEach { year ->
                    item(key = "year-$year") {
                        Chip(
                            label = year.toString(),
                            selected = selectedYear == year.toString(),
                            onClick = { setFilter("year", year.toString()) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Reserved single line: the hint switches on in remove mode without
            // moving the grid below.
            Text(
                text = if (managing) {
                    "Remove mode · press a poster to delete it. Titles can be re-imported at any time."
                } else {
                    " "
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(18.dp))
        }

        // The column count uses the same rule as GridCells.Adaptive, read from the
        // grid's real width so insets and resizes never leave LEFT pointing at the
        // wrong column.
        BoxWithConstraints(Modifier.fillMaxSize().weight(1f)) {
            val gridColumns = remember(maxWidth, posterStyle.gridCellWidth) {
                val available = maxWidth - CinemaDimens.ScreenGutter * 2
                (((available + GridGap) / (posterStyle.gridCellWidth + GridGap)).toInt()).coerceAtLeast(1)
            }
            val atRowStart = { index: Int -> index % gridColumns == 0 }
            val leftFocusOf: (Int, List<FocusRequester>) -> FocusRequester? = { index, requesters ->
                if (atRowStart(index)) null else requesters.getOrNull(index - 1)
            }
            if (items.isEmpty()) {
                LazyVerticalGrid(
                    state = rememberScreenGridState("$gridSurface.discover"),
                    columns = GridCells.Adaptive(posterStyle.gridCellWidth),
                    contentPadding = PaddingValues(start = 48.dp, end = 48.dp, bottom = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(GridGap),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "emptyState", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            title = when {
                                filterActive && isMoviePage -> "No movies match these filters"
                                filterActive -> "No series match these filters"
                                isMoviePage -> "No movies yet"
                                else -> "No series yet"
                            },
                            message = when {
                                filterActive ->
                                    "Change or clear the genre or year filter to see the full library."
                                isKids -> "A parent can add approved movies and series to this profile."
                                else ->
                                    "Import a TMDB discovery list or an MDBList collection to start your library."
                            },
                            actionLabel = when {
                                filterActive -> "CLEAR FILTERS"
                                isKids -> null
                                else -> "IMPORT TITLES"
                            },
                            onAction = when {
                                filterActive -> {
                                    {
                                        if (selectedGenre.isNotBlank()) setFilter("genre", "")
                                        if (selectedYear.isNotBlank()) setFilter("year", "")
                                    }
                                }
                                isKids -> null
                                else -> onImport
                            }
                        )
                    }
                    if (discover.isNotEmpty()) {
                        item(key = "discoverHeader", span = { GridItemSpan(maxLineSpan) }) {
                            SectionHeader(
                                title = "Discover ${if (isMoviePage) "Movies" else "TV Shows"}"
                            )
                        }
                        itemsIndexed(discover, key = { _, item -> "d-${item.key}" }) { index, item ->
                            PosterCard(
                                item = item,
                                onClick = { onOpenDetail(item) },
                                progress = progressByKey[item.key],
                                focusRequester = discoverRequesters.getOrNull(index),
                                leftFocus = leftFocusOf(index, discoverRequesters),
                                starOnLeft = atRowStart(index),
                                favorite = item.key in favoriteKeys,
                                onToggleFavorite = { vm.toggleFavorite(item) },
                                focusSurface = discoverSurface
                            )
                        }
                    }
                    if (addonItems.isNotEmpty()) {
                        item(key = "addon", span = { GridItemSpan(maxLineSpan) }) {
                            AddonSection(
                                title = addonTitle,
                                items = addonItems,
                                onItemClick = onOpenDetail,
                                onLoadMore = loadMoreAddons,
                                focusSurface = addonSurface
                            )
                        }
                    }
                }
            } else {
                // The retained state keeps the exact row the viewer left; the old
                // index-based jump fought that restore on every library refresh.
                val gridState = rememberScreenGridState(gridSurface)
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(posterStyle.gridCellWidth),
                    contentPadding = PaddingValues(start = 48.dp, end = 48.dp, bottom = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(GridGap),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "myRow", span = { GridItemSpan(maxLineSpan) }) {
                        PosterRow(
                            title = if (isMoviePage) "My Movies" else "My TV Shows",
                            subtitle = if (managing) "press a poster to remove it" else countText,
                            items = items,
                            onItemClick = onOpenDetail,
                            progressFor = { progressByKey[it.key] },
                            focusFirst = !restoring,
                            firstFocusRequester = railFirstFocus,
                            favoriteKeys = favoriteKeys,
                            actionLabel = if (managing) "DONE" else "REMOVE",
                            onAction = { managing = !managing },
                            onItemRemove = if (managing) ({ pendingRemove = it }) else null,
                            onItemFavorite = if (managing) null else ({ vm.toggleFavorite(it) }),
                            focusSurface = railSurface
                        )
                    }
                    item(key = "allHeader", span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(
                            title = if (isMoviePage) "All Movies" else "All TV Shows",
                            subtitle = countText
                        )
                    }
                    itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                        PosterCard(
                            item = item,
                            onClick = { onOpenDetail(item) },
                            progress = progressByKey[item.key],
                            focusRequester = gridRequesters.getOrNull(index),
                            leftFocus = leftFocusOf(index, gridRequesters),
                            starOnLeft = atRowStart(index),
                            favorite = item.key in favoriteKeys,
                            onRemove = if (managing) ({ pendingRemove = item }) else null,
                            onToggleFavorite = if (managing) null else ({ vm.toggleFavorite(item) }),
                            focusSurface = gridSurface
                        )
                    }
                    if (discover.isNotEmpty()) {
                        item(key = "popularHeader", span = { GridItemSpan(maxLineSpan) }) {
                            Column(Modifier.padding(top = 26.dp)) {
                                SectionHeader(
                                    title = "Popular ${if (isMoviePage) "Movies" else "TV Shows"}"
                                )
                            }
                        }
                        itemsIndexed(discover, key = { _, item -> "d-${item.key}" }) { index, item ->
                            PosterCard(
                                item = item,
                                onClick = { onOpenDetail(item) },
                                progress = progressByKey[item.key],
                                focusRequester = discoverRequesters.getOrNull(index),
                                leftFocus = leftFocusOf(index, discoverRequesters),
                                starOnLeft = atRowStart(index),
                                favorite = item.key in favoriteKeys,
                                onToggleFavorite = { vm.toggleFavorite(item) },
                                focusSurface = discoverSurface
                            )
                        }
                    }
                    if (addonItems.isNotEmpty()) {
                        item(key = "addon", span = { GridItemSpan(maxLineSpan) }) {
                            AddonSection(
                                title = addonTitle,
                                items = addonItems,
                                onItemClick = onOpenDetail,
                                onLoadMore = loadMoreAddons,
                                focusSurface = addonSurface
                            )
                        }
                    }
                }
            }
        }
    }

    pendingRemove?.let { item ->
        Dialog(onDismissRequest = { pendingRemove = null }) {
            // REMOVE stays first so the dialog opens on KEEP.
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
                            pendingRemove = null
                            removeTitle(item)
                        }
                    )
                    TvButton(
                        "KEEP",
                        style = TvButtonStyle.SECONDARY,
                        onClick = { pendingRemove = null },
                        focusRequester = keepFocus
                    )
                }
            }
        }
    }
}

@Composable
internal fun FilterGroupLabel(text: String, start: Dp = 0.dp) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        letterSpacing = 1.4.sp,
        modifier = Modifier.padding(start = start)
    )
}

@Composable
private fun AddonSection(
    title: String,
    items: List<CatalogItem>,
    onItemClick: (CatalogItem) -> Unit,
    onLoadMore: () -> Unit,
    focusSurface: String
) {
    Column(Modifier.padding(top = 12.dp)) {
        PosterRow(
            title = title,
            items = items,
            onItemClick = onItemClick,
            actionLabel = "LOAD MORE",
            onAction = onLoadMore,
            focusSurface = focusSurface
        )
    }
}
