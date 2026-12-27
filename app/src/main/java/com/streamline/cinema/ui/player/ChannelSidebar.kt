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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChannelSidebar(
    channels: List<LiveChannel>,
    currentIndex: Int,
    focusRequester: FocusRequester = remember { FocusRequester() },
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

    val initialIndex = currentIndex.coerceIn(0, channels.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val currentFocus = focusRequester
    val scope = rememberCoroutineScope()

    val focusRequesters = remember(channels.size) { List(channels.size) { FocusRequester() } }

    val groups = remember(channels) {
        channels.map { it.category?.takeIf { c -> c.isNotBlank() } ?: "All" }
            .distinct()
            .ifEmpty { listOf("All") }
    }
    val groupStarts = remember(channels, groups) {
        groups.associateWith { group ->
            channels.indexOfFirst { (it.category?.takeIf { c -> c.isNotBlank() } ?: "All") == group }
        }
    }

    val currentGroup = channels.getOrNull(currentIndex)?.category?.takeIf { it.isNotBlank() } ?: "All"

    // Move focus onto the current channel when the rail opens.
    LaunchedEffect(channels.size, initialIndex) {
        delay(60)
        runCatching { listState.scrollToItem(initialIndex) }
        delay(60)
        runCatching { focusRequesters.getOrNull(initialIndex)?.requestFocus() ?: currentFocus.requestFocus() }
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                            runCatching { focusRequesters.getOrNull(initialIndex)?.requestFocus() ?: currentFocus.requestFocus() }
                            true
                        } else {
                            false
                        }
                    }
            ) {
                items(groups) { group ->
                    Chip(
                        label = group,
                        selected = group == currentGroup,
                        onClick = {
                            groupStarts[group]?.takeIf { it >= 0 }?.let { index ->
                                scope.launch { listState.scrollToItem(index) }
                            }
                        },
                        compact = true,
                        modifier = Modifier.focusProperties {
                            down = focusRequesters.getOrElse(initialIndex) { currentFocus }
                            up = FocusRequester.Cancel
                        }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(channels, key = { _, channel -> channel.key }) { index, channel ->
                    val isCurrent = index == currentIndex
                    val program = nowTitle(channel)
                    var focused by remember { mutableStateOf(false) }
                    val upTarget = focusRequesters.getOrNull(index - 1)
                    val downTarget = focusRequesters.getOrNull(index + 1)
                    Row(
                        Modifier
                            .testTag("channel-row-$index")
                            .fillMaxWidth()
                            .height(if (program.isNullOrBlank()) 44.dp else 60.dp)
                            .glassSurface(
                                shape = RoundedCornerShape(8.dp),
                                focused = focused,
                                base = if (isCurrent) Glass.Control else Glass.Sheet,
                                scale = FocusScale.ROW
                            )
                            .focusRequester(focusRequesters[index])
                            .focusProperties {
                                up = upTarget ?: FocusRequester.Cancel
                                down = downTarget ?: FocusRequester.Cancel
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            }
                            .onFocusChanged { focused = it.isFocused }
                            .clickable { onSelect(index) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = channel.channelNumber?.toString()
                                ?: (index + 1).toString(),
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
