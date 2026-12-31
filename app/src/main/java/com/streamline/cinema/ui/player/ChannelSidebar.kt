package com.streamline.cinema.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.streamline.cinema.data.LiveChannel
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.TvTextField
import com.streamline.cinema.ui.solidSurface
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch

/** Provider group name for a channel; blank categories fall under "All". */
private fun LiveChannel.sidebarGroup(): String =
    category?.trim()?.takeIf { it.isNotBlank() } ?: "All"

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
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        return
    }

    val safeIndex = currentIndex.coerceIn(0, channels.lastIndex)

    // All provider groups in playlist order, with "All" first. Each group maps
    // to its first original channel index for focus handoff.
    val groupFirstOriginal = remember(channels) {
        val map = linkedMapOf("All" to 0)
        channels.forEachIndexed { index, channel ->
            val group = channel.sidebarGroup()
            if (group != "All" && group !in map) map[group] = index
        }
        map
    }
    val groups = remember(groupFirstOriginal) { groupFirstOriginal.keys.toList() }

    // The sidebar remembers the last selected group across reopens. It does
    // not reset to the current channel's group, so all provider groups stay
    // visible in the chip row.
    var selectedGroup by remember(channels) {
        mutableStateOf(channels[safeIndex].sidebarGroup())
    }
    // Fall back to "All" if the remembered group no longer exists in the
    // provider playlist.
    LaunchedEffect(selectedGroup, groups) {
        if (selectedGroup !in groups) selectedGroup = "All"
    }
    val activeGroupIndex = groups.indexOf(selectedGroup).coerceAtLeast(0)

    // Search looks into the whole loaded playlist, not just the active group.
    // A blank query falls back to the selected group's channels.
    var query by remember(channels) { mutableStateOf("") }
    val needle = query.trim()
    val searching = needle.isNotEmpty()
    val searchFocus = remember { FocusRequester() }

    val originalIndices = remember(channels, selectedGroup, needle) {
        when {
            needle.isNotEmpty() -> channels.indices.filter {
                channels[it].name.contains(needle, ignoreCase = true)
            }
            selectedGroup == "All" -> channels.indices.toList()
            else -> channels.indices.filter { channels[it].sidebarGroup() == selectedGroup }
        }
    }

    val listState = rememberLazyListState()
    val chipListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // One requester per original channel keeps focus stable across filters.
    val focusRequesters = remember(channels.size) { List(channels.size) { FocusRequester() } }
    // One requester per group chip for D-pad handoff between the chip row and the list.
    val chipFocusRequesters = remember(groups) { List(groups.size) { FocusRequester() } }

    // A new query starts the result list from the top.
    LaunchedEffect(needle) {
        if (needle.isNotEmpty()) listState.scrollToItem(0)
    }

    // Keep the active chip visible without jumping the strip when it already is.
    LaunchedEffect(selectedGroup) {
        awaitFrame()
        val visible = chipListState.layoutInfo.visibleItemsInfo.any { it.index == activeGroupIndex }
        if (!visible) chipListState.scrollToItem(activeGroupIndex)
    }

    // Scroll to and focus the current channel once per sidebar open.
    // Keyed on openToken so D-pad traversal never re-triggers it.
    LaunchedEffect(openToken) {
        listState.scrollToItem(originalIndices.indexOf(safeIndex).coerceAtLeast(0))
        awaitFrame()
        focusRequesters[safeIndex].requestFocus()
    }

    // Space reserved at the bottom edge for a newly revealed row (60dp row + gap).
    val edgeReservePx = with(LocalDensity.current) { 62.dp.roundToPx() }

    // Scroll row [targetPos] into view when needed, wait one frame so the row
    // is composed, then request focus on [targetOriginal]. A null [fromPos]
    // aligns the row to the top and always scrolls (chip handoff, group OK).
    fun scrollThenFocus(targetPos: Int, targetOriginal: Int, fromPos: Int? = null) {
        scope.launch {
            val layout = listState.layoutInfo
            val info = layout.visibleItemsInfo.firstOrNull { it.index == targetPos }
            val fullyVisible = fromPos != null && info != null &&
                info.offset >= layout.viewportStartOffset &&
                info.offset + info.size <= layout.viewportEndOffset
            if (!fullyVisible) {
                val offset = if (fromPos != null && targetPos > fromPos) {
                    -(layout.viewportSize.height - edgeReservePx).coerceAtLeast(0)
                } else {
                    0
                }
                listState.scrollToItem(targetPos, offset)
                awaitFrame()
            }
            focusRequesters[targetOriginal].requestFocus()
        }
    }

    // Preview a group from its first channel without moving focus: the list
    // scrolls to the top so a later D-pad down finds the first row composed.
    fun previewGroup(group: String) {
        selectedGroup = group
        scope.launch { listState.scrollToItem(0) }
    }

    // Confirm a group with OK: clear any search, scroll to its first channel,
    // then focus it.
    fun confirmGroup(group: String, firstOriginal: Int) {
        query = ""
        selectedGroup = group
        scrollThenFocus(targetPos = 0, targetOriginal = firstOriginal)
    }

    // Move focus to another row in the filtered list.
    fun moveListFocus(fromPos: Int, targetPos: Int) {
        val targetOriginal = originalIndices.getOrNull(targetPos) ?: return
        scrollThenFocus(targetPos, targetOriginal, fromPos)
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
                .clip(RoundedCornerShape(CinemaDimens.ControlRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(12.dp)
        ) {
            Text(
                text = "CHANNELS",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            TvTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search channels…",
                leadingGlyph = "⌕",
                focusRequester = searchFocus,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                state = chipListState,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().testTag("chip-row").focusGroup()
            ) {
                itemsIndexed(groups, key = { _, group -> group }) { chipIndex, group ->
                    val firstOriginal = groupFirstOriginal[group] ?: 0
                    Chip(
                        label = group,
                        selected = group == selectedGroup,
                        onClick = { confirmGroup(group, firstOriginal) },
                        compact = true,
                        modifier = Modifier
                            .focusRequester(chipFocusRequesters[chipIndex])
                            .onFocusChanged { state ->
                                // Focus on a chip previews its group from the
                                // top; focus stays on the chip until OK or
                                // D-pad down. Scrolling here also keeps the
                                // first row composed for the D-pad handoff.
                                if (state.isFocused) previewGroup(group)
                            }
                            .focusProperties {
                                up = searchFocus
                                down = FocusRequester.Cancel
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                if (event.key == Key.DirectionDown) {
                                    // Same scroll-then-focus path as the list:
                                    // D-pad down enters the group's first row.
                                    // While searching, it enters the first result.
                                    val target = if (searching) {
                                        originalIndices.firstOrNull()
                                    } else {
                                        firstOriginal
                                    }
                                    if (target != null) {
                                        scrollThenFocus(
                                            targetPos = 0,
                                            targetOriginal = target
                                        )
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize().focusGroup()
            ) {
                if (originalIndices.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = if (searching) {
                                "No channels match “$needle”"
                            } else {
                                "No channels"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                itemsIndexed(
                    originalIndices,
                    key = { _, originalIndex -> channels[originalIndex].key }
                ) { filteredPos, originalIndex ->
                    val channel = channels[originalIndex]
                    val isCurrent = originalIndex == safeIndex
                    val program = nowTitle(channel)
                    var focused by remember { mutableStateOf(false) }
                    Row(
                        Modifier
                            .testTag("channel-row-$originalIndex")
                            .fillMaxWidth()
                            .height(if (program.isNullOrBlank()) 44.dp else 60.dp)
                            .solidSurface(
                                shape = RoundedCornerShape(CinemaDimens.RowRadius),
                                focused = focused,
                                base = if (isCurrent) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
                                scale = FocusScale.NONE
                            )
                            .focusRequester(focusRequesters[originalIndex])
                            .focusProperties {
                                // Direction keys are handled below; these are a
                                // safety net so focus stays inside the pane.
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.DirectionDown -> {
                                        // At the last row, focus stays put.
                                        moveListFocus(filteredPos, filteredPos + 1)
                                        true
                                    }
                                    Key.DirectionUp -> {
                                        if (filteredPos > 0) {
                                            moveListFocus(filteredPos, filteredPos - 1)
                                        } else if (searching) {
                                            // While searching, up from the first
                                            // result returns to the search field.
                                            scope.launch {
                                                runCatching { searchFocus.requestFocus() }
                                            }
                                        } else {
                                            // Up from the first row returns to
                                            // the active group chip. If the chip
                                            // is off-screen, scroll it into view
                                            // and wait one frame before focus.
                                            scope.launch {
                                                val chipIndex = activeGroupIndex
                                                val visible = chipListState.layoutInfo
                                                    .visibleItemsInfo
                                                    .any { it.index == chipIndex }
                                                if (!visible) {
                                                    chipListState.scrollToItem(chipIndex)
                                                    awaitFrame()
                                                }
                                                chipFocusRequesters.getOrNull(chipIndex)
                                                    ?.requestFocus()
                                            }
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            }
                            .onFocusChanged { state -> focused = state.isFocused }
                            .clickable { onSelect(originalIndex) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = channel.channelNumber?.toString()
                                ?: (originalIndex + 1).toString(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            modifier = Modifier.width(36.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = channel.name,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!program.isNullOrBlank()) {
                                Text(
                                    text = program,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
