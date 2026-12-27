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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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

@Composable
fun ChannelSidebar(
    openToken: Int = 0,
    channels: List<LiveChannel>,
    currentIndex: Int,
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

    // Provider-ordered groups, each mapped to its first channel index. Trim so
    // the same category with stray spaces is not split into two pills.
    val groupFirstIndex = remember(channels) {
        val map = linkedMapOf<String, Int>()
        channels.forEachIndexed { index, channel ->
            val group = channel.category?.trim()?.takeIf { it.isNotBlank() } ?: "All"
            if (group !in map) map[group] = index
        }
        if (map.isEmpty()) map["All"] = 0
        map
    }
    val groups = groupFirstIndex.keys.toList()

    // Reset to All when the sidebar opens or the playlist changes, so a stale
    // group name from the previous playlist cannot hide channels.
    var selectedGroup by remember(channels, openToken) { mutableStateOf("All") }

    val filteredChannels = remember(channels, selectedGroup) {
        if (selectedGroup == "All") channels
        else channels.filter { (it.category?.trim()?.takeIf { c -> c.isNotBlank() } ?: "All") == selectedGroup }
    }
    val originalIndices = remember(channels, selectedGroup) {
        if (selectedGroup == "All") channels.indices.toList()
        else channels.indices.filter { (channels[it].category?.trim()?.takeIf { c -> c.isNotBlank() } ?: "All") == selectedGroup }
    }

    val listState = rememberLazyListState()
    val groupListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // One requester per original channel keeps focus stable across filters.
    val focusRequesters = remember(channels.size) { List(channels.size) { FocusRequester() } }
    // One requester per category chip for D-pad up/down handoff.
    val groupFocusRequesters = remember(groups.size) { List(groups.size) { FocusRequester() } }

    val initialFilteredIndex = remember(selectedGroup, originalIndices, safeIndex) {
        originalIndices.indexOf(safeIndex).coerceAtLeast(0)
    }

    // Keep the active category chip visible in the strip.
    LaunchedEffect(selectedGroup) {
        val idx = groups.indexOf(selectedGroup)
        if (idx >= 0) runCatching { groupListState.scrollToItem(idx) }
    }

    // Scroll to the current channel and focus it once per sidebar open.
    // Keyed on openToken so D-pad traversal never re-triggers it.
    LaunchedEffect(openToken) {
        runCatching { listState.scrollToItem(initialFilteredIndex) }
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
                                listState.scrollToItem(0)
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
                LazyColumn(
                    state = listState,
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
                                    // Up from the first row returns to the active
                                    // category chip; down at the last row stays put.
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
