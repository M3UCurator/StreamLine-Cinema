package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.ui.screens.FavoritesScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FavoritesScreenFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entryFocusLandsOnFirstFavorite() {
        val vm = ScreenTestSetup.createViewModel()
        vm.toggleFavorite(CatalogItem(tmdbId = 1, type = MediaType.MOVIE, title = "Test Movie"))

        composeTestRule.setContent {
            FavoritesScreen(vm = vm, onOpenDetail = {})
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Test Movie", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    @Test
    fun removalRecoveryFocusesNeighbor() {
        val vm = ScreenTestSetup.createViewModel()
        vm.toggleFavorite(CatalogItem(tmdbId = 1, type = MediaType.MOVIE, title = "Test Movie"))
        vm.toggleFavorite(CatalogItem(tmdbId = 2, type = MediaType.MOVIE, title = "Second Movie"))

        composeTestRule.setContent {
            FavoritesScreen(vm = vm, onOpenDetail = {})
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("REMOVE TITLES").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onNodeWithText("REMOVE TITLES").performClick()
        composeTestRule.onNodeWithText("Test Movie", substring = true).performClick()
        composeTestRule.onNodeWithText("REMOVE").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Second Movie", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    @Test
    fun entryFocusFallsBackToImportButtonWhenEmpty() {
        val vm = ScreenTestSetup.createViewModel()

        composeTestRule.setContent {
            FavoritesScreen(vm = vm, onOpenDetail = {})
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("IMPORT .JSON").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}