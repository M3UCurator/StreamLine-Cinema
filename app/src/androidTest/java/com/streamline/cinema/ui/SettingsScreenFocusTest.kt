package com.streamline.cinema.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.ui.screens.SettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun backClosesExpandedOptionListAndReturnsFocusToRow() {
        val vm = ScreenTestSetup.createViewModel()

        composeTestRule.setContent {
            SettingsScreen(
                vm = vm,
                onPreviewStream = { _, _ -> },
                onCurateKids = {},
                onKidsModeEnabled = {}
            )
        }

        // Settings opens on the Library rail, so wait for it before moving to Playback.
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Library").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onNodeWithText("Playback").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Preferred engine", substring = true).assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onNodeWithText("Preferred engine", substring = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("VLC").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onRoot().performKeyInput {
            keyDown(Key.Back)
            keyUp(Key.Back)
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("VLC").assertDoesNotExist()
                composeTestRule.onNodeWithText("Preferred engine", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}
