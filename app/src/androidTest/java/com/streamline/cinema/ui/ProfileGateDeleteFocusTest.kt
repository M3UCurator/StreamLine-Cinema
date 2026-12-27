package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.data.MaturityLevel
import com.streamline.cinema.ui.screens.ProfileGateScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileGateDeleteFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun deletingEditedProfileReturnsFocusToAddProfileTile() {
        val vm = ScreenTestSetup.createViewModel()
        vm.addProfile("Second", MaturityLevel.ADULT, 0)

        composeTestRule.setContent {
            ProfileGateScreen(
                vm = vm,
                canDismiss = true,
                onClose = {},
                onPicked = {}
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("You").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onNodeWithText("MANAGE PROFILES").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Second", substring = true).assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onNodeWithText("Second", substring = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("DELETE").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onNodeWithText("DELETE").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Add profile", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}
