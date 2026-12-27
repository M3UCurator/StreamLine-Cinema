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
        composeTestRule.onNodeWithTag("channel-row-3").performClick()
        composeTestRule.waitForIdle()
        assertEquals(3, selected)
        composeTestRule.onNodeWithTag("channel-row-3").assertIsFocused()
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