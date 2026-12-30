package com.streamline.cinema.ui
import com.streamline.cinema.importJson

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streamline.cinema.ui.screens.KidsCurationScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KidsCurationScreenFocusTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entryFocusLandsOnFirstLibraryTitleWhenSeeded() {
        val vm = ScreenTestSetup.createViewModel()
        vm.importJson("""[{"id":1,"title":"Test Movie","type":"movie"}]""")

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            vm.library.value.isNotEmpty()
        }

        composeTestRule.setContent {
            KidsCurationScreen(vm = vm, onClose = {})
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

}