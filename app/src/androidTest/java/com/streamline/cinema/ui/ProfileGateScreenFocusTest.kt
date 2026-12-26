package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.ui.screens.ProfileGateScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileGateScreenFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entryFocusLandsOnFirstProfile() {
        val vm = ScreenTestSetup.createViewModel()

        composeTestRule.setContent {
            ProfileGateScreen(vm = vm, canDismiss = true, onClose = {}, onPicked = {})
        }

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