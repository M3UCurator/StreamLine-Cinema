package com.streamline.cinema.ui.player

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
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
        composeTestRule.onNodeWithTag("channel-row-0").performKeyInput { keyDown(Key.DirectionDown); keyUp(Key.DirectionDown) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel-row-1").performKeyInput { keyDown(Key.Enter); keyUp(Key.Enter) }
        composeTestRule.waitForIdle()
        assertEquals(1, selected)
    }
}