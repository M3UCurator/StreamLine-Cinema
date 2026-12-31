package com.streamline.cinema.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.LocalPosterStyle
import com.streamline.cinema.ui.LocalUiSounds
import com.streamline.cinema.ui.PosterImage
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.focusOnPointerPress
import com.streamline.cinema.ui.glassFrame
import com.streamline.cinema.ui.rememberScreenGridState
import kotlinx.coroutines.delay

private enum class CurationTab(val label: String) {
    LIBRARY("Movies & Series"),
    LIVE("Live Channels")
}


/**
 * Parental whitelist editor. Opened from Settings ▸ Parental, which is itself
 * PIN-gated while Kids Mode is on. Pressing a card toggles approval.
 *
 * Runs in its own dialog window so the D-pad cannot wander into the Settings
 * screen rendered behind it, and so focus entry does not depend on the parent
 * window owning input focus.
 */
@Composable
fun KidsCurationScreen(
    vm: CinemaViewModel,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        KidsCurationContent(vm = vm, onClose = onClose)
    }
}

@Composable
private fun KidsCurationContent(
    vm: CinemaViewModel,
    onClose: () -> Unit
) {
    val view = LocalView.current
    val items by vm.allLibrary.collectAsState()
    val approved by vm.kidsMode.approved.collectAsState()
    val live by vm.liveAll.collectAsState()
    val posterStyle = LocalPosterStyle.current
    var tab by remember { mutableStateOf(CurationTab.LIBRARY) }
    var channelCatalogKey by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }
    val tabFocus = remember { FocusRequester() }
    val doneFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        vm.refreshLive()
        delay(150)
        // In touch mode the window has no Android focus and Compose silently
        // drops focus requests, so hand the view focus before asking for D-pad
        // entry focus.
        if (!view.isFocused && view.isInTouchMode) view.requestFocusFromTouch()
        repeat(10) {
            if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) {
                return@LaunchedEffect
            }
            delay(120)
        }
        // Fall back when no card can take focus, such as an empty list.
        runCatching { tabFocus.requestFocus() }
        runCatching { doneFocus.requestFocus() }
    }
    LaunchedEffect(tab, channelCatalogKey) {
        delay(120)
        if (!runCatching { firstFocus.requestFocus() }.getOrDefault(false)) {
            runCatching { tabFocus.requestFocus() }
        }
    }
    // Each tab keeps its own retained grid state, so switching tabs or leaving
    // the screen returns to the same row instead of jumping to the top.

    val sortedItems = remember(items) { items.sortedBy { it.title.lowercase() } }
    val visibleItems = sortedItems
    val visibleMovies = remember(visibleItems) { visibleItems.filter { !it.isSeries } }
    val visibleSeries = remember(visibleItems) { visibleItems.filter { it.isSeries } }
    val catalog = live.catalogs.firstOrNull { it.key == channelCatalogKey }
        ?: live.selected
        ?: live.catalogs.firstOrNull()
    val channels = if (catalog?.key == live.selected?.key) {
        live.channels
    } else {
        emptyList()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 24.dp)
    ) {
        val titleBlock: @Composable () -> Unit = {
            Column {
                Text(
                    "KIDS LIBRARY",
                    color = MaterialTheme.colorScheme.primary,
                    style = CinemaType.Kicker
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Approve what the kids watch",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = CinemaType.PageTitle
                )
                Text(
                    "${approved.size} approved · these titles and channels live only in Kids profiles",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = CinemaType.BodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (LocalDensity.current.fontScale > 1.15f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                titleBlock()
                TvButton(
                    "DONE",
                    onClose,
                    style = TvButtonStyle.PRIMARY,
                    compact = true,
                    icon = AppIcon.CHECK,
                    focusRequester = doneFocus
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { titleBlock() }
                TvButton(
                    "DONE",
                    onClose,
                    style = TvButtonStyle.PRIMARY,
                    compact = true,
                    icon = AppIcon.CHECK,
                    focusRequester = doneFocus
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CurationTab.entries.forEach { entry ->
                Chip(
                    label = entry.label,
                    selected = tab == entry,
                    focusRequester = if (entry == CurationTab.entries.first()) tabFocus else null,
                    onClick = { tab = entry }
                )
            }
            if (tab == CurationTab.LIVE) {
                Text(
                    "Press a card to approve or remove it",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (tab) {
            CurationTab.LIBRARY -> {
                if (sortedItems.isEmpty()) {
                    Text(
                        "Your Cinema Hall is empty. Import titles first, then approve them here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    TvButton("CLOSE", onClose, compact = true)
                } else if (visibleItems.isEmpty()) {
                    Text(
                        "No movies or series in your Cinema Hall.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                } else {
                    LazyVerticalGrid(
                        state = rememberScreenGridState("kids.library.grid"),
                        columns = GridCells.Adaptive(posterStyle.gridCellWidth),
                        contentPadding = PaddingValues(bottom = 40.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (visibleMovies.isNotEmpty()) {
                            item(key = "header-movies", span = { GridItemSpan(maxLineSpan) }) {
                                CurationSectionHeader("MOVIES", visibleMovies.size)
                            }
                            itemsIndexed(visibleMovies, key = { _, item -> item.key }) { index, item ->
                                CurationCard(
                                    title = item.title,
                                    poster = item.posterUrl,
                                    approved = item.key in approved,
                                    landscape = false,
                                    focusRequester = if (index == 0) firstFocus else null,
                                    onClick = { vm.kidsMode.setApproved(item.key, item.key !in approved) }
                                )
                            }
                        }
                        if (visibleSeries.isNotEmpty()) {
                            item(key = "header-series", span = { GridItemSpan(maxLineSpan) }) {
                                CurationSectionHeader("TV SHOWS", visibleSeries.size)
                            }
                            itemsIndexed(visibleSeries, key = { _, item -> item.key }) { index, item ->
                                CurationCard(
                                    title = item.title,
                                    poster = item.posterUrl,
                                    approved = item.key in approved,
                                    landscape = false,
                                    focusRequester = if (index == 0 && visibleMovies.isEmpty()) firstFocus else null,
                                    onClick = { vm.kidsMode.setApproved(item.key, item.key !in approved) }
                                )
                            }
                        }
                    }
                }
            }
            CurationTab.LIVE -> {
                if (live.catalogs.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        live.catalogs.forEach { entry ->
                            Chip(
                                label = "${entry.addonName} · ${entry.name}",
                                selected = catalog?.key == entry.key,
                                onClick = {
                                    channelCatalogKey = entry.key
                                    vm.selectLiveCatalog(entry, live.filters)
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (live.loading && channels.isEmpty()) {
                    Text("Reading live channels…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                } else if (channels.isEmpty()) {
                    Text(
                        "No live channels loaded. Add an IPTV playlist or a live addon in Settings first.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    TvButton("REFRESH", { vm.refreshLive() }, compact = true)
                } else {
                    LazyVerticalGrid(
                        state = rememberScreenGridState("kids.live.grid"),
                        columns = GridCells.Adaptive(posterStyle.channelWidth + 16.dp),
                        contentPadding = PaddingValues(bottom = 40.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(channels, key = { _, channel -> channel.key }) { index, channel ->
                            CurationCard(
                                title = channel.name,
                                poster = channel.poster,
                                approved = channel.key in approved,
                                landscape = true,
                                focusRequester = if (index == 0) firstFocus else null,
                                onClick = { vm.kidsMode.setApproved(channel.key, channel.key !in approved) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurationSectionHeader(label: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp)
    ) {
        Box(
            Modifier
                .width(18.dp)
                .height(2.dp)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "$count",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun CurationCard(
    title: String,
    poster: String?,
    approved: Boolean,
    landscape: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val style = LocalPosterStyle.current
    val titleBlock = with(LocalDensity.current) { (style.titleLineHeight * 2).toDp() }
    val shape = RoundedCornerShape(CinemaDimens.CardRadius)

    Column(
        Modifier
            .fillMaxWidth()
            .focusOnPointerPress(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .clickable {
                sounds.select()
                onClick()
            }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (landscape) 16f / 9f else style.aspectRatio)
                .glassFrame(shape, focused = focused, scale = FocusScale.CARD)
        ) {
            PosterImage(
                url = poster,
                title = title,
                targetWidth = with(LocalDensity.current) { style.cardWidth.roundToPx() },
                targetHeight = with(LocalDensity.current) {
                    (style.cardWidth / (if (landscape) 16f / 9f else style.aspectRatio)).roundToPx()
                },
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = if (approved) "✓ KIDS" else "+ ADD",
                color = if (approved) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(CinemaDimens.PillRadius))
                    .background(if (approved) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = title,
            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontSize = style.titleSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = style.titleLineHeight,
            modifier = Modifier.height(titleBlock)
        )
    }
}
