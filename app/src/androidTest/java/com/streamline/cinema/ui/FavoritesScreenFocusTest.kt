package com.streamline.cinema.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.ui.screens.FavoritesScreen
import org.junit.Assert.assertEquals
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

    @Test
    fun dpadActivatesFirstFavorite() {
        val vm = ScreenTestSetup.createViewModel()
        vm.toggleFavorite(CatalogItem(tmdbId = 1, type = MediaType.MOVIE, title = "Test Movie"))
        var opened: String? = null

        composeTestRule.setContent {
            FavoritesScreen(vm = vm, onOpenDetail = { opened = it.title })
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Test Movie", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onRoot().performKeyInput {
            keyDown(Key.DirectionCenter)
            keyUp(Key.DirectionCenter)
        }
        composeTestRule.waitUntil(timeoutMillis = 3000) { opened != null }
        assertEquals("Test Movie", opened)
    }

    @Test
    fun dpadActivatesTypeFilterChip() {
        val vm = ScreenTestSetup.createViewModel()
        vm.toggleFavorite(CatalogItem(tmdbId = 1, type = MediaType.MOVIE, title = "Movie Favorite"))
        vm.toggleFavorite(CatalogItem(tmdbId = 2, type = MediaType.TV, title = "Show Favorite"))

        composeTestRule.setContent {
            FavoritesScreen(vm = vm, onOpenDetail = {})
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Movie Favorite", substring = true).assertExists()
                composeTestRule.onNodeWithText("Show Favorite", substring = true).assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onNodeWithText("Movies")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Movies").assertIsFocused()

        composeTestRule.onRoot().performKeyInput {
            keyDown(Key.DirectionCenter)
            keyUp(Key.DirectionCenter)
        }
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithText("Show Favorite", substring = true).assertDoesNotExist()
                composeTestRule.onNodeWithText("Movie Favorite", substring = true).assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}