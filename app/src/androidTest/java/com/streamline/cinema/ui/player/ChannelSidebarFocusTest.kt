package com.streamline.cinema.ui.player

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.input.key.Key
import com.streamline.cinema.data.LiveChannel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ChannelSidebarFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun channels(): List<LiveChannel> = (0..4).map { index ->
        LiveChannel(
            id = "ch$index",
            name = "Channel $index",
            type = "live",
            addonUrl = "addon",
            category = if (index < 2) "News" else "Sports"
        )
    }

    private fun manyCategories(): List<LiveChannel> =
        (1..16).flatMap { c ->
            (0..2).map { i ->
                LiveChannel(
                    id = "c${c}_$i",
                    name = "Channel $c-$i",
                    type = "live",
                    addonUrl = "addon",
                    category = "Cat$c"
                )
            }
        }

    private fun oneBigGroup(count: Int): List<LiveChannel> =
        (0 until count).map { i ->
            LiveChannel(
                id = "b$i",
                name = "Channel $i",
                type = "live",
                addonUrl = "addon",
                category = "All"
            )
        }

    @Test
    fun fullPlaylistRendersEveryGroupChipEvenWhenOpenedFromNonAllGroup() {
        val chs = listOf(
            LiveChannel(id = "n1", name = "News 1", type = "live", addonUrl = "addon", category = "News"),
            LiveChannel(id = "n2", name = "News 2", type = "live", addonUrl = "addon", category = "News"),
            LiveChannel(id = "s1", name = "Sports 1", type = "live", addonUrl = "addon", category = "Sports"),
            LiveChannel(id = "m1", name = "Movies 1", type = "live", addonUrl = "addon", category = "Movies")
        )
        composeTestRule.setContent {
            ChannelSidebar(
                channels = chs,
                currentIndex = 2, // opened from Sports, a non-All group
                onSelect = {},
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("All").assertIsDisplayed()
        composeTestRule.onNodeWithText("News").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sports").assertIsDisplayed()
        composeTestRule.onNodeWithText("Movies").assertIsDisplayed()
    }

    @Test
    fun focusLandsOnCurrentChannelWhenRailOpens() {
        composeTestRule.setContent {
            ChannelSidebar(
                channels = channels(),
                currentIndex = 2,
                onSelect = {},
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel-row-2").assertIsFocused()
    }

    @Test
    fun selectionMovesFocusToChosenChannel() {
        var selected = -1
        composeTestRule.setContent {
            var currentIndex = remember { mutableStateOf(0) }
            ChannelSidebar(
                channels = channels(),
                currentIndex = currentIndex.value,
                onSelect = { index ->
                    selected = index
                    currentIndex.value = index
                },
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel-row-1").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, selected)
        composeTestRule.onNodeWithTag("channel-row-1").assertIsFocused()
    }

    @Test
    fun navigationAloneDoesNotTune() {
        var selected = -1
        composeTestRule.setContent {
            ChannelSidebar(
                channels = channels(),
                currentIndex = 2,
                onSelect = { selected = it },
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel-row-2").performKeyInput { keyDown(Key.DirectionDown); keyUp(Key.DirectionDown) }
        composeTestRule.waitForIdle()
        assertEquals(-1, selected)
    }

    @Test
    fun okConfirmsChannelSelection() {
        var selected = -1
        composeTestRule.setContent {
            var currentIndex = remember { mutableStateOf(0) }
            ChannelSidebar(
                channels = channels(),
                currentIndex = currentIndex.value,
                onSelect = { index ->
                    selected = index
                    currentIndex.value = index
                },
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel-row-0").performKeyInput { keyDown(Key.DirectionDown); keyUp(Key.DirectionDown) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel-row-1").performKeyInput { keyDown(Key.Enter); keyUp(Key.Enter) }
        composeTestRule.waitForIdle()
        assertEquals(1, selected)
    }

    @Test
    fun chipFocusPreviewsGroupWithoutTuning() {
        var selected = -1
        composeTestRule.setContent {
            ChannelSidebar(
                channels = channels(),
                currentIndex = 0,
                onSelect = { selected = it },
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        // Up from the current row goes to the active "News" chip.
        composeTestRule.onNodeWithTag("channel-row-0")
            .performKeyInput { keyDown(Key.DirectionUp); keyUp(Key.DirectionUp) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("News").assertIsFocused()

        // Right moves to the "Sports" chip: the list previews Sports, focus
        // stays on the chip, and no channel is tuned.
        composeTestRule.onNodeWithText("News")
            .performKeyInput { keyDown(Key.DirectionRight); keyUp(Key.DirectionRight) }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        assertEquals(-1, selected)
        composeTestRule.onNodeWithText("Sports").assertIsFocused()
        composeTestRule.onNodeWithTag("channel-row-2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel-row-0").assertDoesNotExist()
    }

    @Test
    fun okOnChipFocusesFirstChannelOfGroup() {
        var selected = -1
        composeTestRule.setContent {
            ChannelSidebar(
                channels = channels(),
                currentIndex = 2,
                onSelect = { selected = it },
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        // Up to the "Sports" chip, left to the "News" chip (previews News).
        composeTestRule.onNodeWithTag("channel-row-2")
            .performKeyInput { keyDown(Key.DirectionUp); keyUp(Key.DirectionUp) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sports").assertIsFocused()
        composeTestRule.onNodeWithText("Sports")
            .performKeyInput { keyDown(Key.DirectionLeft); keyUp(Key.DirectionLeft) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("News").assertIsFocused()

        // OK on the chip confirms the group and focuses its first channel.
        composeTestRule.onNodeWithText("News")
            .performKeyInput { keyDown(Key.Enter); keyUp(Key.Enter) }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        assertEquals(-1, selected)
        composeTestRule.onNodeWithTag("channel-row-0").assertIsFocused()
        composeTestRule.onNodeWithTag("channel-row-2").assertDoesNotExist()
    }

    @Test
    fun dpadDownFromChipEntersChannelList() {
        var selected = -1
        composeTestRule.setContent {
            ChannelSidebar(
                channels = channels(),
                currentIndex = 2,
                onSelect = { selected = it },
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("channel-row-2")
            .performKeyInput { keyDown(Key.DirectionUp); keyUp(Key.DirectionUp) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sports").assertIsFocused()

        // Down from the chip focuses the first channel in that group.
        composeTestRule.onNodeWithText("Sports")
            .performKeyInput { keyDown(Key.DirectionDown); keyUp(Key.DirectionDown) }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("channel-row-2").assertIsFocused()
        assertEquals(-1, selected)
    }

    @Test
    fun switchesFromCategory1ToCategory16() {
        val chs = manyCategories()
        composeTestRule.setContent {
            ChannelSidebar(
                channels = chs,
                currentIndex = 0,
                onSelect = {},
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        // Move the active chip into view, then select category 16.
        composeTestRule.onNodeWithText("Cat16").performScrollTo()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Cat16").performClick()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        // First channel of category 16 is original index 15 * 3 = 45.
        composeTestRule.onNodeWithTag("channel-row-45").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel-row-45").assertIsFocused()
    }

    @Test
    fun activeGroupChipScrollsIntoView() {
        val chs = manyCategories()
        // Open on a channel in category 16 (far down the provider order).
        val startIndex = 15 * 3
        composeTestRule.setContent {
            ChannelSidebar(
                channels = chs,
                currentIndex = startIndex,
                onSelect = {},
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Cat16").assertIsDisplayed()
    }

    @Test
    fun dpadMovesThroughUncomposedRowsInLongGroupAndBack() {
        var selected = -1
        val chs = oneBigGroup(200)
        composeTestRule.setContent {
            ChannelSidebar(
                channels = chs,
                currentIndex = 0,
                onSelect = { selected = it },
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        fun press(tag: String, key: Key) {
            composeTestRule.onNodeWithTag(tag).performKeyInput {
                keyDown(key); keyUp(key)
            }
            composeTestRule.waitForIdle()
            composeTestRule.mainClock.advanceTimeBy(64)
            composeTestRule.waitForIdle()
        }

        // Move down 60 rows, well past the composed viewport.
        val steps = 60
        for (i in 0 until steps) press("channel-row-$i", Key.DirectionDown)
        composeTestRule.onNodeWithTag("channel-row-$steps").assertIsFocused()
        composeTestRule.onNodeWithTag("channel-row-0").assertDoesNotExist()

        // Move back up across the same uncomposed rows to the first row.
        for (i in steps downTo 1) press("channel-row-$i", Key.DirectionUp)
        composeTestRule.onNodeWithTag("channel-row-0").assertIsFocused()
        composeTestRule.onNodeWithTag("channel-row-$steps").assertDoesNotExist()
        assertEquals(-1, selected)
    }

    @Test
    fun dpadUpFromFirstRowScrollsOffscreenChipIntoViewAndFocusesIt() {
        val chs = manyCategories()
        // Open on the first channel of Cat16 (far right in the chip row).
        val startIndex = 15 * 3
        composeTestRule.setContent {
            ChannelSidebar(
                channels = chs,
                currentIndex = startIndex,
                onSelect = {},
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel-row-$startIndex").assertIsFocused()

        // Scroll the chip row back to the start so the active Cat16 chip is off-screen.
        composeTestRule.onNodeWithTag("chip-row").performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("All").assertIsDisplayed()

        // Up from the first channel row scrolls the chip row to Cat16, then focuses it.
        composeTestRule.onNodeWithTag("channel-row-$startIndex")
            .performKeyInput { keyDown(Key.DirectionUp); keyUp(Key.DirectionUp) }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Cat16").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cat16").assertIsFocused()
    }

    @Test
    fun channelFarDownGroupScrollsIntoView() {
        val chs = oneBigGroup(200)
        composeTestRule.setContent {
            ChannelSidebar(
                channels = chs,
                currentIndex = 150,
                onSelect = {},
                onClose = {}
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("channel-row-150").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel-row-150").assertIsFocused()
    }
}