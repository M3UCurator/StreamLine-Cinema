package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.ui.screens.DetailScreen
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
}