package com.streamline.cinema.ui
import com.streamline.cinema.importJson

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.ui.screens.LibraryScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryScreenFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entryFocusLandsOnFirstTitleWhenSeeded() {
        val vm = ScreenTestSetup.createViewModel()
        vm.importJson("""[{"id":1,"title":"Test Movie","type":"movie"}]""")

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            vm.library.value.isNotEmpty()
        }

        composeTestRule.setContent {
            LibraryScreen(
                vm = vm,
                type = MediaType.MOVIE,
                onOpenDetail = {},
                onImport = {}
            )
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
        vm.importJson("""[{"id":1,"title":"Test Movie","type":"movie"},{"id":2,"title":"Second Movie","type":"movie"}]""")

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            vm.library.value.size >= 2
        }

        composeTestRule.setContent {
            LibraryScreen(
                vm = vm,
                type = MediaType.MOVIE,
                onOpenDetail = {},
                onImport = {}
            )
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
            LibraryScreen(
                vm = vm,
                type = MediaType.MOVIE,
                onOpenDetail = {},
                onImport = {}
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("IMPORT").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}