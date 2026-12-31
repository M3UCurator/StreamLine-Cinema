package com.streamline.cinema.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.ProviderTile
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.EmptyState
import com.streamline.cinema.ui.LocalFocusMemory
import com.streamline.cinema.ui.LocalPosterStyle
import com.streamline.cinema.ui.PosterCard
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.rememberScreenGridState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private val GridGap = 20.dp

/**
 * One provider's US catalog: the movies and TV shows returned by TMDB's
 * discover endpoints for the selected watch provider. The next page loads
 * when the viewer scrolls near the end of the grid.
 */
@Composable
fun ProviderScreen(
    vm: CinemaViewModel,
    provider: ProviderTile,
    onBack: () -> Unit,
    onOpenDetail: (CatalogItem) -> Unit
) {
    val posterStyle = LocalPosterStyle.current
    val focusMemory = LocalFocusMemory.current
    val gridState = rememberScreenGridState("provider.${provider.id}.grid")
    var items by remember(provider.id) { mutableStateOf<List<CatalogItem>>(emptyList()) }
    var loading by remember(provider.id) { mutableStateOf(true) }
    var loadingMore by remember(provider.id) { mutableStateOf(false) }
    var hasMore by remember(provider.id) { mutableStateOf(true) }
    var error by remember(provider.id) { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }
    val backFocus = remember { FocusRequester() }
    val firstCardFocus = remember { FocusRequester() }

    LaunchedEffect(provider.id, reloadTick) {
        loading = true
        error = null
        hasMore = true
        runCatching { vm.loadProviderTitles(provider.id, force = reloadTick > 0) }
            .onSuccess { state ->
                items = state.items
                hasMore = state.hasMore
                loading = false
            }
            .onFailure { failure ->
                error = failure.message ?: "Could not load titles for ${provider.name}"
                loading = false
            }
    }
    // Entering the page claims the remembered poster after a detail page, or
    // the first poster on a fresh visit. This runs only on entry and after
    // RETRY. A page appended later keeps the viewer's focus where it is.
    LaunchedEffect(provider.id, reloadTick) {
        snapshotFlow { loading to error }
            .first { (isLoading, currentError) -> !isLoading && currentError == null }
        delay(150)
        if (items.isEmpty()) {
            runCatching { backFocus.requestFocus() }
            return@LaunchedEffect
        }
        val surface = "provider.${provider.id}"
        val remembered = focusMemory.recall(surface)
        if (remembered != null && items.any { it.key == remembered }) {
            focusMemory.requestRestore(surface)
            delay(200)
            if (!focusMemory.appFocused) runCatching { firstCardFocus.requestFocus() }
        } else if (!focusMemory.appFocused) {
            runCatching { firstCardFocus.requestFocus() }
        }
    }
    // Scroll near the last rows and ask TMDB for the next page.
    // Poster indexes run from 0 to items.size - 1, so the loading footer,
    // which comes after the posters, is never counted here.
    val nearEnd by remember(gridState) {
        derivedStateOf {
            val layout = gridState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            items.isNotEmpty() && last >= items.size - 8
        }
    }
    // This effect lives for the whole visit. Scrolling while a fetch runs
    // cannot cancel the fetch.
    LaunchedEffect(provider.id, reloadTick) {
        snapshotFlow { nearEnd && hasMore && !loading && !loadingMore }
            .collect { ready ->
                if (!ready) return@collect
                loadingMore = true
                try {
                    val state = vm.loadProviderTitles(provider.id, nextPage = true)
                    // A new page can add titles above the viewer. Keep the top
                    // visible poster where it was.
                    val anchor = gridState.layoutInfo.visibleItemsInfo.firstOrNull()
                    items = state.items
                    hasMore = state.hasMore
                    if (anchor != null) {
                        val index = state.items.indexOfFirst { (it.key + it.source) == anchor.key }
                        if (index > 0) runCatching { gridState.requestScrollToItem(index, anchor.offset.y) }
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    // Stop paging for this visit; reopening the page tries again.
                    hasMore = false
                } finally {
                    loadingMore = false
                }
            }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "BROWSE BY PROVIDER",
                        color = MaterialTheme.colorScheme.primary,
                        style = CinemaType.Kicker
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        provider.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = CinemaType.PageTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Movies and TV shows streaming on ${provider.name} · US catalog",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = CinemaType.BodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TvButton(
                    label = "BACK",
                    icon = AppIcon.CLOSE,
                    style = TvButtonStyle.SECONDARY,
                    compact = true,
                    focusRequester = backFocus,
                    onClick = onBack
                )
            }
            Spacer(Modifier.height(18.dp))
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                error != null -> EmptyState(
                    title = "Could not load ${provider.name}",
                    message = error.orEmpty(),
                    actionLabel = "RETRY",
                    onAction = { reloadTick++ }
                )
                items.isEmpty() -> EmptyState(
                    title = "Nothing on ${provider.name}",
                    message = "TMDB lists no movies or shows for this provider in the US right now.",
                    actionLabel = "GO BACK",
                    onAction = onBack
                )
                else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    // The column count uses the same rule as GridCells.Adaptive. UP stays
                    // on the same column in the row above, except on the first row, which
                    // moves to the BACK button.
                    val gridColumns = remember(maxWidth, posterStyle.gridCellWidth) {
                        (((maxWidth + GridGap) / (posterStyle.gridCellWidth + GridGap)).toInt())
                            .coerceAtLeast(1)
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(posterStyle.gridCellWidth),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp),
                        horizontalArrangement = Arrangement.spacedBy(GridGap),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        itemsIndexed(items, key = { _, item -> item.key + item.source }) { index, item ->
                            PosterCard(
                                item = item,
                                onClick = { onOpenDetail(item) },
                                focusRequester = if (index == 0) firstCardFocus else null,
                                upFocus = if (index < gridColumns) backFocus else null,
                                focusSurface = "provider.${provider.id}"
                            )
                        }
                        if (loadingMore) {
                            item(key = "provider-loading-more", span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
