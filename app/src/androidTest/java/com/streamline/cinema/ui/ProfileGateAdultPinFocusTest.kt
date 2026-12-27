package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.data.MaturityLevel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileGateAdultPinFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun adultProfileSwitchAsksForPinWrongPinStaysBlockedAndCancelReturnsFocus() {
        val vm = ScreenTestSetup.createViewModel()
        vm.addProfile("Second", MaturityLevel.ADULT, 0)

        composeTestRule.setContent {
            AppRoot(vm = vm)
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("You").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        // Adult-to-adult selection must open the PIN dialog.
        composeTestRule.onNodeWithText("Second", substring = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("UNLOCK").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        // A wrong PIN keeps the dialog open and blocked.
        repeat(4) {
            composeTestRule.onNodeWithText("1").performClick()
        }
        composeTestRule.onNodeWithText("UNLOCK").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("UNLOCK").assertExists()
                composeTestRule.onNodeWithText("That PIN is not correct").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        // Cancelling returns focus to the gate.
        composeTestRule.onNodeWithText("CANCEL").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("You").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}
