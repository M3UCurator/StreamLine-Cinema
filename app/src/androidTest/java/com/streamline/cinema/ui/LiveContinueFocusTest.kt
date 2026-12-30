package com.streamline.cinema.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.StreamLineApp
import com.streamline.cinema.ui.screens.HomeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiveContinueFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun liveContinueCardIsFocusable() {
        val vm = ScreenTestSetup.createViewModel()
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>() as StreamLineApp
        app.container.liveContinue.save("addon|1", "Channel One")

        composeTestRule.setContent {
            HomeScreen(
                vm = vm,
                onOpenDetail = {},
                onPlay = { _, _, _, _ -> },
                onContinueLive = {},
                onNavigate = {},
                onOpenProfiles = {},
                entryFocus = androidx.compose.ui.focus.FocusRequester(),
                focusSignal = 0,
                focusReady = true
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithText("Channel One", substring = true).assertIsFocused()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }
}
