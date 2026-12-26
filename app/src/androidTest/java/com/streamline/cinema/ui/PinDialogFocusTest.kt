package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.ui.screens.PinDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PinDialogFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entryFocusLandsOnFirstKey() {
        composeTestRule.setContent {
            PinDialog(
                title = "Parental PIN",
                message = "Enter the PIN to continue",
                onDismiss = {},
                onSubmit = { false }
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("1").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    @Test
    fun wrongPinMovesFocusBackToFirstKey() {
        composeTestRule.setContent {
            PinDialog(
                title = "Parental PIN",
                message = "Enter the PIN to continue",
                onDismiss = {},
                onSubmit = { false }
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("1").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        // Type a full wrong PIN through the keypad, then submit.
        repeat(4) {
            composeTestRule.onNodeWithText("1").performClick()
        }
        composeTestRule.onNodeWithText("UNLOCK").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("1").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}