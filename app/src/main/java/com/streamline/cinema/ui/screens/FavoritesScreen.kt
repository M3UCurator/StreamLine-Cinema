package com.streamline.cinema.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.importFavorites
import com.streamline.cinema.removeFromLibrary
import com.streamline.cinema.data.AddonFilters
import com.streamline.cinema.data.BROWSE_GENRES
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.JsonBackup
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.data.Season
import com.streamline.cinema.data.SortMode
import com.streamline.cinema.data.newEpisodeCount
import com.streamline.cinema.data.sortedFor
import com.streamline.cinema.data.trackedSeasons
import com.streamline.cinema.data.watchedEpisodesFor
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.EmptyState
import com.streamline.cinema.ui.LocalFocusMemory
import com.streamline.cinema.ui.LocalPosterStyle
import com.streamline.cinema.ui.PosterCard
import com.streamline.cinema.ui.RestoreSurfaceFocus
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.countLabel
import com.streamline.cinema.ui.rememberScreenGridState
import com.streamline.cinema.ui.rememberScreenListState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private enum class FavoriteFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SHOWS("TV Shows")
}

private const val FavoritesGridKey = "favorites.grid"

/** Horizontal gap between grid cards; the column count below must use the same value. */
private val GridGap = 18.dp

@Composable
fun FavoritesScreen(
    vm: CinemaViewModel,
    onOpenDetail: (CatalogItem) -> Unit
) {
    val favorites by vm.favorites.collectAsState()
    val progress by vm.progress.collectAsState()
    val sniffedSeasons by vm.sniffedSeasons.collectAsState()
    val watchedMarks by vm.watchedEpisodes.collectAsState()

    var filter by rememberSaveable { mutableStateOf(FavoriteFilter.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(SortMode.RECENT) }
    var selectedGenre by rememberSaveable { mutableStateOf("") }
    var selectedYear by rememberSaveable { mutableStateOf("") }
    var managing by rememberSaveable { mutableStateOf(false) }
    // Title waiting on the confirm-remove dialog; null keeps the dialog hidden.
    var pendingRemove by remember { mutableStateOf<CatalogItem?>(null) }
    val saved = favorites
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val text = JsonBackup.readText(context, uri)
                        vm.importFavorites(parseFavoritesJson(text))
                    }
                }
                val message = result.fold(
                    onSuccess = { count ->
                        if (count == 0) "No new favorites in that file"
                        else "Imported ${countLabel(count, "favorite")}"
                    },
                    onFailure = { "Import failed: ${it.message ?: "invalid JSON"}" }
                )
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(Unit) { vm.sniffFavoriteEpisodes() }
    RestoreSurfaceFocus(FavoritesGridKey)

    val filterActive = selectedGenre.isNotBlank() || selectedYear.isNotBlank()
    val filtered = remember(saved, filter, selectedGenre, selectedYear, sortMode) {
        saved
            .filter {
                when (filter) {
                    FavoriteFilter.ALL -> true
                    FavoriteFilter.MOVIES -> it.type == MediaType.MOVIE
                    FavoriteFilter.SHOWS -> it.type == MediaType.TV
                }
            }
            .filter { item ->
                AddonFilters.genreMatches(item.genres, selectedGenre, item.type) &&
                    AddonFilters.yearMatches(item.year, selectedYear)
            }
            .sortedFor(sortMode)
    }
    val progressByKey = remember(progress) {
        progress.values.groupBy { it.groupKey }.mapValues { (_, entries) ->
            entries.maxByOrNull { it.updatedAt }
        }
    }
    val playedByItem = remember(progress) {
        progress.values
            .filter { it.season != null && it.episode != null && it.fraction >= 0.9f }
            .groupBy { it.itemKey }
            .mapValues { (_, entries) ->
                entries.map { (it.season ?: 0) to (it.episode ?: 0) }.toSet()
            }
    }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val episodeStatus = remember(saved, sniffedSeasons, playedByItem, watchedMarks, today) {
        saved
            .filter { it.type == MediaType.TV }
            .mapNotNull { item ->
                newEpisodeLabel(
                    seasons = trackedSeasons(item, sniffedSeasons[item.key]),
                    watched = playedByItem[item.key].orEmpty() +
                        watchedEpisodesFor(item.key, watchedMarks),
                    today = today
                )?.let { item.key to it }
            }
            .toMap()
    }
    val posterStyle = LocalPosterStyle.current
    val movieCount = saved.count { it.type == MediaType.MOVIE }
    val showCount = saved.count { it.type == MediaType.TV }

    val focusMemory = LocalFocusMemory.current
    val importFocus = remember { FocusRequester() }
    val filterFirstFocus = remember { FocusRequester() }
    val gridRequesters = remember(filtered) { filtered.map { FocusRequester() } }
    var pageFocused by remember { mutableStateOf(false) }
    // True once anything in the page has taken focus in the current fallback
    // window. If focus then leaves to the tab bar, the fallback must not pull it back.
    var pageClaimed by remember { mutableStateOf(false) }
    // Bumped after a remove so the fallback runs once remaining cards have had
    // their chance to claim the restore.
    var fallbackTick by remember { mutableIntStateOf(0) }
    // Read through latest-state holders so a fallback that is still pending
    // when the list changes focuses the first card of the new list, not a
    // requester from the old one.
    val latestFiltered by rememberUpdatedState(filtered)
    val latestSaved by rememberUpdatedState(saved)
    val latestGridRequesters by rememberUpdatedState(gridRequesters)
    val latestFilterFirstFocus by rememberUpdatedState(filterFirstFocus)
    val latestImportFocus by rememberUpdatedState(importFocus)
    fun focusPage() {
        when {
            latestFiltered.isNotEmpty() ->
                latestGridRequesters.firstOrNull()?.let { runCatching { it.requestFocus() } }
            latestSaved.isNotEmpty() -> runCatching { latestFilterFirstFocus.requestFocus() }
            else -> runCatching { latestImportFocus.requestFocus() }
        }
    }
    fun removeCard(item: CatalogItem, action: () -> Unit) {
        val index = filtered.indexOfFirst { it.key == item.key }
        val neighbour = if (index < 0) {
            null
        } else {
            filtered.getOrNull(index + 1) ?: filtered.getOrNull(index - 1)
        }
        action()
        if (neighbour != null) {
            // Re-claim focus on the surface the removed card lived on.
            focusMemory.record(FavoritesGridKey, neighbour.key)
            focusMemory.requestRestore(FavoritesGridKey)
        } else {
            // Nothing is left to remove in this view; leave remove mode so the
            // header and hint stay consistent.
            managing = false
        }
        fallbackTick++
    }
    LaunchedEffect(saved.isEmpty()) {
        if (saved.isEmpty()) managing = false
    }
    LaunchedEffect(Unit) {
        // Cards claim a remembered restore ~90 ms after the request; after that,
        // fall back so the remote is never left without a target.
        delay(340)
        if (!focusMemory.appFocused && !pageFocused && !pageClaimed) focusPage()
    }
    LaunchedEffect(fallbackTick) {
        if (fallbackTick == 0) return@LaunchedEffect
        // Removing the focused card can leave no focus in the page; let the
        // neighbour restore claim it, then fall back if nothing did.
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
            val titleBlock: @Composable () -> Unit = {
                Column {
                    Text(
                        text = "LIBRARY",
                        color = MaterialTheme.colorScheme.primary,
                        style = CinemaType.Kicker
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Favorites",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = CinemaType.PageTitle
                    )
                    Text(
                        text = "${countLabel(saved.size, "starred title")} · " +
                            "${countLabel(movieCount, "movie")} · " +
                            countLabel(showCount, "series", "series"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = CinemaType.BodySmall
                    )
                }
            }
            val actions: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvButton(
                        label = "IMPORT .JSON",
                        style = TvButtonStyle.SECONDARY,
                        compact = true,
                        glyph = "⇧",
                        focusRequester = importFocus,
                        onClick = {
                            importPicker.launch(
                                arrayOf("application/json", "text/plain", "*/*")
                            )
                        }
                    )
                    TvButton(
                        label = "EXPORT .JSON",
                        style = TvButtonStyle.SECONDARY,
                        compact = true,
                        glyph = "⇩",
                        enabled = saved.isNotEmpty(),
                        onClick = {
                            val json = savedJson(saved)
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        JsonBackup.writeToDownloads(
                                            context,
                                            "cinema-favorites-${JsonBackup.timestamp()}.json",
                                            json
                                        )
                                    }
                                }
                                val message = result.fold(
                                    onSuccess = { "Exported → $it" },
                                    onFailure = { "Export failed: ${it.message ?: "unknown error"}" }
                                )
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                    if (saved.isNotEmpty()) {
                        // TvButton reserves the wider label itself, so DONE and
                        // REMOVE TITLES share one button box and the pressed
                        // button never moves.
                        TvButton(
                            label = if (managing) "DONE" else "REMOVE TITLES",
                            style = if (managing) TvButtonStyle.PRIMARY else TvButtonStyle.DANGER,
                            compact = true,
                            icon = if (managing) AppIcon.CHECK else AppIcon.CLOSE,
                            reserveLabel = "REMOVE TITLES",
                            onClick = { managing = !managing }
                        )
                    }
                }
            }
            // At large font scales the actions drop below the title so no
            // label clips.
            if (LocalDensity.current.fontScale > 1.15f) {
                titleBlock()
                Spacer(Modifier.height(10.dp))
                actions()
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { titleBlock() }
                    Spacer(Modifier.width(16.dp))
                    actions()
                }
            }
            Spacer(Modifier.height(14.dp))
            val filterRowState = rememberScreenListState("$FavoritesGridKey.filter")
            val filterSnap = rememberSnapFlingBehavior(lazyListState = filterRowState)
            // One row for the whole screen: type, sort, genre and year. Chips
            // scroll and snap with 8 dp gaps, so PILL growth never overlaps a
            // neighbour and the row cannot clip at large text.
            LazyRow(
                state = filterRowState,
                flingBehavior = filterSnap,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                item(key = "filterLabelType") { FilterGroupLabel("TYPE") }
                FavoriteFilter.entries.forEach { option ->
                    item(key = option.name) {
                        Chip(
                            label = option.label,
                            selected = filter == option,
                            onClick = { filter = option },
                            focusRequester = if (option == FavoriteFilter.entries.first()) {
                                filterFirstFocus
                            } else {
                                null
                            }
                        )
                    }
                }
                item(key = "filterLabelSort") { FilterGroupLabel("SORT", start = 12.dp) }
                SortMode.entries.forEach { mode ->
                    item(key = "sort-${mode.name}") {
                        Chip(
                            label = mode.label,
                            selected = sortMode == mode,
                            onClick = { sortMode = mode }
                        )
                    }
                }
                item(key = "filterLabelGenre") { FilterGroupLabel("GENRE", start = 12.dp) }
                item(key = "genre-all") {
                    Chip(
                        label = "All",
                        selected = selectedGenre.isBlank(),
                        onClick = { selectedGenre = "" }
                    )
                }
                BROWSE_GENRES.forEach { genre ->
                    item(key = "genre-${genre.name}") {
                        Chip(
                            label = genre.name,
                            selected = selectedGenre == genre.name,
                            onClick = {
                                selectedGenre = if (selectedGenre == genre.name) "" else genre.name
                            }
                        )
                    }
                }
                item(key = "filterLabelYear") { FilterGroupLabel("YEAR", start = 12.dp) }
                item(key = "year-all") {
                    Chip(
                        label = "All",
                        selected = selectedYear.isBlank(),
                        onClick = { selectedYear = "" }
                    )
                }
                (2026 downTo 2020).forEach { year ->
                    val value = year.toString()
                    item(key = "year-$value") {
                        Chip(
                            label = value,
                            selected = selectedYear == value,
                            onClick = {
                                selectedYear = if (selectedYear == value) "" else value
                            }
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

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gridColumns = remember(maxWidth, posterStyle.gridCellWidth) {
                val available = maxWidth - CinemaDimens.ScreenGutter * 2
                (((available + GridGap) / (posterStyle.gridCellWidth + GridGap)).toInt()).coerceAtLeast(1)
            }
            LazyVerticalGrid(
                state = rememberScreenGridState(FavoritesGridKey),
                columns = GridCells.Adaptive(posterStyle.gridCellWidth),
                contentPadding = PaddingValues(
                    start = CinemaDimens.ScreenGutter,
                    end = CinemaDimens.ScreenGutter,
                    bottom = CinemaDimens.ScreenGutter
                ),
                horizontalArrangement = Arrangement.spacedBy(GridGap),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (filtered.isEmpty()) {
                    item(key = "emptyState", span = { GridItemSpan(maxLineSpan) }) {
                        val (title, message) = when {
                            saved.isEmpty() -> "No favorites yet" to
                                "Star a movie or TV show to collect it here."
                            filterActive -> "No favorites match these filters" to
                                "Change or clear the genre or year filter to see your favorites."
                            filter == FavoriteFilter.MOVIES -> "No favorite movies" to
                                "Open Movies and add one to this list."
                            else -> "No favorite series" to
                                "Open TV Shows and add one to this list."
                        }
                        EmptyState(
                            title = title,
                            message = message,
                            actionLabel = when {
                                saved.isEmpty() -> null
                                filterActive -> "CLEAR FILTERS"
                                else -> "SHOW ALL FAVORITES"
                            },
                            onAction = when {
                                saved.isEmpty() -> null
                                filterActive -> {
                                    {
                                        selectedGenre = ""
                                        selectedYear = ""
                                        filter = FavoriteFilter.ALL
                                    }
                                }
                                else -> {
                                    { filter = FavoriteFilter.ALL }
                                }
                            }
                        )
                    }
                } else {
                    itemsIndexed(filtered, key = { _, item -> item.key }) { index, item ->
                        val rowStart = index % gridColumns == 0
                        val status = episodeStatus[item.key]
                        PosterCard(
                            item = item,
                            onClick = { onOpenDetail(item) },
                            focusRequester = gridRequesters.getOrNull(index),
                            leftFocus = if (rowStart) {
                                null
                            } else {
                                gridRequesters.getOrNull(index - 1)
                            },
                            starOnLeft = rowStart,
                            progress = progressByKey[item.key],
                            // Every item on this screen is a favorite.
                            favorite = true,
                            onRemove = if (!managing) {
                                null
                            } else {
                                ({ pendingRemove = item })
                            },
                            onToggleFavorite = if (managing) {
                                null
                            } else {
                                ({ removeCard(item) { vm.toggleFavorite(item) } })
                            },
                            statusText = status,
                            focusSurface = FavoritesGridKey
                        )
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
                    "Remove from favorites?",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = CinemaType.SectionTitle
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "“${item.title}” will be removed from your library and favorites. " +
                        "It can be imported again at any time.",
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
                            removeCard(item) { vm.removeFromLibrary(item) }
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

private fun newEpisodeLabel(seasons: List<Season>, watched: Set<Pair<Int, Int>>, today: String): String? {
    val count = newEpisodeCount(seasons, watched, today) ?: return null
    return "$count NEW EPISODE${if (count == 1) "" else "S"}"
}

private fun savedJson(items: List<CatalogItem>): String {
    val root = JSONObject()
    root.put("exportedAt", JsonBackup.isoTimestamp())
    root.put("count", items.size)
    root.put("favorites", JSONArray(items.map { it.toJson() }))
    return root.toString(2)
}

private fun parseFavoritesJson(text: String): List<CatalogItem> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) error("The selected file is empty")
    val array = if (trimmed.startsWith("[")) {
        JSONArray(trimmed)
    } else {
        val root = JSONObject(trimmed)
        root.optJSONArray("favorites")
            ?: root.optJSONArray("items")
            ?: error("No favorites[] array found in that file")
    }
    return (0 until array.length())
        .mapNotNull { index -> array.optJSONObject(index)?.let { CatalogItem.fromJson(it) } }
        .filter { it.tmdbId > 0 }
}
