package com.streamline.cinema.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.streamline.cinema.data.LiveChannel
import com.streamline.cinema.ui.Chip
import com.streamline.cinema.ui.Cinema
import com.streamline.cinema.ui.Glass
import com.streamline.cinema.ui.glassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Vertical channel rail shown over a live stream. Playback keeps running; selecting a
 * row tunes that channel. Group pills at the top jump to the first channel in a
 * group so a large line-up stays navigable.
 */
@Composable
fun ChannelSidebar(
    channels: List<LiveChannel>,
    currentIndex: Int,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onSelect: (Int) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val initialIndex = currentIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val currentFocus = focusRequester
    val scope = rememberCoroutineScope()

    // Groups come from the channel category. "All" covers channels with no category.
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

    // Take focus and scroll the current channel into view as soon as the rail
    // opens, and again whenever the tuned channel changes. Retry the focus
    // request a few times so the D-pad lands on the row even if the first
    // request loses the race with composition.
    LaunchedEffect(currentIndex) {
        val index = currentIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
        delay(80)
        runCatching { listState.scrollToItem(index) }
        repeat(4) {
            delay(60)
            runCatching { currentFocus.requestFocus() }
        }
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
                .width(340.dp)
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
                modifier = Modifier.fillMaxWidth()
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
                        compact = true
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
                    Row(
                        Modifier
                            .testTag("channel-row-$index")
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isCurrent) Cinema.Gold.copy(alpha = 0.18f)
                                else Color.Transparent
                            )
                            .then(if (isCurrent) Modifier.focusRequester(currentFocus) else Modifier)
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
                        Text(
                            text = channel.name,
                            color = if (isCurrent) Cinema.Gold else Cinema.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}