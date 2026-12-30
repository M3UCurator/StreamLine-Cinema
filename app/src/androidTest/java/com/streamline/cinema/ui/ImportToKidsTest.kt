package com.streamline.cinema.ui
import com.streamline.cinema.importJson

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class ImportToKidsTest {

    @Test
    fun importToKidsApprovesImportedTitles() {
        val vm = ScreenTestSetup.createViewModel()
        vm.importJson("""[{"id":1,"title":"Test Movie","type":"movie"}]""", forKids = true)

        // Wait for the import to finish.
        val deadline = System.currentTimeMillis() + 10000
        while (vm.importState.value.phase != com.streamline.cinema.ImportPhase.SUCCESS &&
            System.currentTimeMillis() < deadline) {
            Thread.sleep(50)
        }

        assertTrue("movie-1 should be approved for kids", "movie-1" in vm.kidsMode.approved.value)
        assertFalse("imported title should leave the parent library", vm.library.value.any { it.key == "movie-1" })
    }
}
