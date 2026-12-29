package com.streamline.cinema.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.ui.screens.DetailScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DetailScreenFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entryFocusLandsOnPlayButton() {
        val vm = ScreenTestSetup.createViewModel()
        val seed = CatalogItem(tmdbId = 1, type = MediaType.MOVIE, title = "Test Movie")

        composeTestRule.setContent {
            DetailScreen(
                vm = vm,
                seed = seed,
                onBack = {},
                onPlay = { _, _, _, _ -> },
                onOpenRelated = {}
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("PLAY", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    @Test
    fun playButtonActivatesWithCenterKey() {
        val vm = ScreenTestSetup.createViewModel()
        val seed = CatalogItem(tmdbId = 1, type = MediaType.MOVIE, title = "Test Movie")
        var started = false

        composeTestRule.setContent {
            DetailScreen(
                vm = vm,
                seed = seed,
                onBack = {},
                onPlay = { _, _, _, _ -> started = true },
                onOpenRelated = {}
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("PLAY", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onRoot().performKeyInput {
            keyDown(Key.DirectionCenter)
            keyUp(Key.DirectionCenter)
        }

        composeTestRule.waitUntil(timeoutMillis = 3000) { started }
        assertTrue(started)
    }
}