package com.streamline.cinema.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.streamline.cinema.data.LiveChannel
import com.streamline.cinema.ui.Cinema
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.Glass
import com.streamline.cinema.ui.glassSurface
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.LinkedHashMap

@Composable
fun ChannelSidebar(
    openToken: Int = 0,
    channels: List<LiveChannel>,
    currentIndex: Int,
    favorites: Set<String> = emptySet(),
    nowTitle: (LiveChannel) -> String? = { null },
    onSelect: (Int) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    if (channels.isEmpty()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(onClick = onClose)
        ) {
            Text(
                text = "No channels",
                color = Cinema.TextPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        return
    }

    val safeIndex = currentIndex.coerceIn(0, channels.lastIndex)

    val favoriteCount = remember(channels, favorites) { channels.count { it.key in favorites } }

    // Provider-ordered categories, excluding the synthetic "All" bucket and blanks.
    val categories = remember(channels) {
        val seen = linkedSetOf<String>()
        channels.forEach { channel ->
            val group = channel.category?.trim()?.takeIf { it.isNotBlank() && it != "All" }
            if (group != null) seen.add(group)
        }
        seen.toList()
    }

    val groups = remember(categories, favoriteCount) {
        buildList {
            add("All")
            add("Favorites ($favoriteCount)")
            addAll(categories)
        }
    }

    // Map each group to its first channel index in the full playlist.
    val groupFirstIndex = remember(channels, favorites, favoriteCount) {
        val map = LinkedHashMap<String, Int>()
        map["All"] = 0
        val firstFav = channels.indexOfFirst { it.key in favorites }
        if (firstFav >= 0) map["Favorites ($favoriteCount)"] = firstFav
        channels.forEachIndexed { index, channel ->
            val group = channel.category?.trim()?.takeIf { it.isNotBlank() && it != "All" }
                ?: return@forEachIndexed
            if (group !in map) map[group] = index
        }
        map
    }

    // Decision: the sidebar opens on the current channel's category, not "All".
    // This keeps the current channel visible in a short list and scrolls its
    // category chip into view (see activeGroupChipScrollsIntoView). "All" is
    // still the first chip and is one D-pad press away.
    val initialGroup = remember(channels, safeIndex) {
        channels.getOrNull(safeIndex)?.category?.trim()?.takeIf { it.isNotBlank() } ?: "All"
    }
    var selectedGroup by remember(channels, openToken) { mutableStateOf(initialGroup) }

    val filteredChannels = remember(channels, selectedGroup, favorites) {
        when {
            selectedGroup == "All" -> channels
            selectedGroup.startsWith("Favorites") -> channels.filter { it.key in favorites }
            else -> channels.filter {
                (it.category?.trim()?.takeIf { c -> c.isNotBlank() } ?: "All") == selectedGroup
            }
        }
    }
    val originalIndices = remember(channels, selectedGroup, favorites) {
        when {
            selectedGroup == "All" -> channels.indices.toList()
            selectedGroup.startsWith("Favorites") -> channels.indices.filter { channels[it].key in favorites }
            else -> channels.indices.filter {
                (channels[it].category?.trim()?.takeIf { c -> c.isNotBlank() } ?: "All") == selectedGroup
            }
        }
    }

    val gridState = rememberLazyGridState()
    val groupListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val focusRequesters = remember(channels.size) { List(channels.size) { FocusRequester() } }
    val groupFocusRequesters = remember(groups.size) { List(groups.size) { FocusRequester() } }

    val initialFilteredIndex = remember(selectedGroup, originalIndices, safeIndex) {
        originalIndices.indexOf(safeIndex).coerceAtLeast(0)
    }

    LaunchedEffect(selectedGroup) {
        val idx = groups.indexOf(selectedGroup)
        if (idx >= 0) runCatching { groupListState.scrollToItem(idx) }
    }

    LaunchedEffect(openToken) {
        runCatching { gridState.scrollToItem(initialFilteredIndex) }
        awaitFrame()
        runCatching { focusRequesters[safeIndex].requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(onClick = onClose)
    ) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(360.dp)
                .glassSurface(
                    shape = RoundedCornerShape(12.dp),
                    base = Glass.Sheet
                )
                .padding(12.dp)
        ) {
            Text(
                text = "CHANNELS",
                color = Cinema.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                state = groupListState,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().focusGroup()
            ) {
                items(groups) { group ->
                    Chip(
                        label = group,
                        selected = group == selectedGroup,
                        onClick = {
                            selectedGroup = group
                            scope.launch {
                                delay(40)
                                gridState.scrollToItem(0)
                                delay(40)
                                val firstIdx = groupFirstIndex[group] ?: -1
                                if (firstIdx >= 0) runCatching { focusRequesters[firstIdx].requestFocus() }
                            }
                        },
                        compact = true,
                        modifier = Modifier
                            .focusRequester(
                                groupFocusRequesters.getOrElse(groups.indexOf(group)) { FocusRequester() }
                            )
                            .onFocusChanged { state ->
                                if (state.isFocused) {
                                    selectedGroup = group
                                    val idx = groups.indexOf(group)
                                    if (idx >= 0) scope.launch { runCatching { groupListState.scrollToItem(idx) } }
                                }
                            }
                            .focusProperties {
                                down = focusRequesters.getOrElse(
                                    groupFirstIndex[group]?.takeIf { it >= 0 } ?: safeIndex
                                ) { FocusRequester.Cancel }
                                up = FocusRequester.Cancel
                            }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filteredChannels.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No channels in this group", color = Cinema.TextMuted)
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(1),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize().focusGroup()
                ) {
                    itemsIndexed(filteredChannels, key = { _, channel -> channel.key }) { filteredPos, channel ->
                        val originalIndex = originalIndices[filteredPos]
                        val isCurrent = originalIndex == safeIndex
                        val program = nowTitle(channel)
                        var focused by remember { mutableStateOf(false) }
                        val upOriginal = originalIndices.getOrNull(filteredPos - 1)
                        val downOriginal = originalIndices.getOrNull(filteredPos + 1)
                        Row(
                            Modifier
                                .testTag("channel-row-$originalIndex")
                                .fillMaxWidth()
                                .height(if (program.isNullOrBlank()) 44.dp else 60.dp)
                                .glassSurface(
                                    shape = RoundedCornerShape(8.dp),
                                    focused = focused,
                                    base = if (isCurrent) Glass.Control else Glass.Sheet,
                                    scale = FocusScale.NONE
                                )
                                .focusRequester(focusRequesters[originalIndex])
                                .focusProperties {
                                    up = upOriginal?.let { focusRequesters[it] }
                                        ?: groupFocusRequesters.getOrNull(groups.indexOf(selectedGroup))
                                        ?: FocusRequester.Cancel
                                    down = downOriginal?.let { focusRequesters[it] } ?: FocusRequester.Cancel
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                }
                                .onFocusChanged { state ->
                                    focused = state.isFocused
                                }
                                .clickable { onSelect(originalIndex) }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = channel.channelNumber?.toString()
                                    ?: (originalIndex + 1).toString(),
                                color = Cinema.TextMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.width(36.dp)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = channel.name,
                                    color = if (isCurrent) Cinema.Gold else Cinema.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!program.isNullOrBlank()) {
                                    Text(
                                        text = program,
                                        color = Cinema.TextMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
