package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.ui.screens.ImportScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImportScreenFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entryFocusLandsOnSourceButton() {
        val vm = ScreenTestSetup.createViewModel()

        composeTestRule.setContent {
            ImportScreen(vm = vm, onOpenPlayroom = {})
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("CHOOSE IMPORT SOURCE").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}