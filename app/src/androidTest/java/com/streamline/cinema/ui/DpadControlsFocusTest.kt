package com.streamline.cinema.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DpadControlsFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun press(key: Key) {
        composeTestRule.onRoot().performKeyInput {
            keyDown(key)
            keyUp(key)
        }
        composeTestRule.waitForIdle()
    }

    private fun waitForFocus(text: String) {
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithText(text).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    @Test
    fun buttonsMoveFocusAndActivateWithDpadKeys() {
        var firstClicks = 0
        var secondClicks = 0
        composeTestRule.setContent {
            val first = remember { FocusRequester() }
            val second = remember { FocusRequester() }
            LaunchedEffect(Unit) { first.requestFocus() }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(
                    label = "First",
                    focusRequester = first,
                    onClick = { firstClicks++ }
                )
                TvButton(
                    label = "Second",
                    focusRequester = second,
                    onClick = { secondClicks++ }
                )
            }
        }

        waitForFocus("First")

        press(Key.DirectionCenter)
        assertEquals(1, firstClicks)
        assertEquals(0, secondClicks)

        press(Key.DirectionRight)
        waitForFocus("Second")
        press(Key.Enter)
        assertEquals(1, firstClicks)
        assertEquals(1, secondClicks)

        press(Key.DirectionLeft)
        waitForFocus("First")
        press(Key.NumPadEnter)
        assertEquals(2, firstClicks)
        assertEquals(1, secondClicks)
    }

    @Test
    fun pointerPressFocusesControl() {
        var secondClicks = 0
        composeTestRule.setContent {
            val first = remember { FocusRequester() }
            val second = remember { FocusRequester() }
            LaunchedEffect(Unit) { first.requestFocus() }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(label = "First", focusRequester = first, onClick = {})
                TvButton(
                    label = "Second",
                    focusRequester = second,
                    onClick = { secondClicks++ }
                )
            }
        }

        waitForFocus("First")

        composeTestRule.onNodeWithText("Second").performTouchInput { click() }
        waitForFocus("Second")
        assertEquals(1, secondClicks)
    }

    @Test
    fun chipsMoveFocusAndActivateWithDpad() {
        var selected by mutableStateOf("Film")
        composeTestRule.setContent {
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { first.requestFocus() }
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(
                        label = "Film",
                        selected = selected == "Film",
                        focusRequester = first,
                        onClick = { selected = "Film" }
                    )
                    Chip(
                        label = "Series",
                        selected = selected == "Series",
                        onClick = { selected = "Series" }
                    )
                }
                Text(text = "Selected: $selected")
            }
        }

        waitForFocus("Film")

        press(Key.DirectionRight)
        waitForFocus("Series")
        press(Key.DirectionCenter)
        composeTestRule.onNodeWithText("Selected: Series").assertExists()

        press(Key.DirectionLeft)
        waitForFocus("Film")
        press(Key.Enter)
        composeTestRule.onNodeWithText("Selected: Film").assertExists()
    }

    @Test
    fun toggleRowsMoveFocusAndToggleWithCenterKey() {
        composeTestRule.setContent {
            val first = remember { FocusRequester() }
            val second = remember { FocusRequester() }
            LaunchedEffect(Unit) { first.requestFocus() }
            var firstChecked by remember { mutableStateOf(false) }
            var secondChecked by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToggleRow(
                    label = "First switch",
                    checked = firstChecked,
                    onChange = { firstChecked = it },
                    modifier = Modifier.focusRequester(first)
                )
                ToggleRow(
                    label = "Second switch",
                    checked = secondChecked,
                    onChange = { secondChecked = it },
                    modifier = Modifier.focusRequester(second)
                )
                Text(text = "First: $firstChecked, Second: $secondChecked")
            }
        }

        waitForFocus("First switch")

        press(Key.DirectionCenter)
        composeTestRule.onNodeWithText("First: true, Second: false").assertExists()

        press(Key.DirectionDown)
        waitForFocus("Second switch")
        press(Key.Enter)
        composeTestRule.onNodeWithText("First: true, Second: true").assertExists()
    }
}
