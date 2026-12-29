package com.streamline.cinema.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.ui.screens.ProfileGateScreen
import org.junit.Assert.assertEquals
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

    @Test
    fun dpadMovesBetweenTilesAndActivatesProfile() {
        val vm = ScreenTestSetup.createViewModel()
        var pickedName: String? = null

        composeTestRule.setContent {
            ProfileGateScreen(
                vm = vm,
                canDismiss = true,
                onClose = {},
                onPicked = { pickedName = it.name }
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

        composeTestRule.onRoot().performKeyInput {
            keyDown(Key.DirectionRight)
            keyUp(Key.DirectionRight)
        }
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithText("Add profile").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onRoot().performKeyInput {
            keyDown(Key.DirectionLeft)
            keyUp(Key.DirectionLeft)
        }
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithText("You").assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        composeTestRule.onRoot().performKeyInput {
            keyDown(Key.DirectionCenter)
            keyUp(Key.DirectionCenter)
        }
        composeTestRule.waitUntil(timeoutMillis = 3000) { pickedName != null }
        assertEquals("You", pickedName)
    }
}