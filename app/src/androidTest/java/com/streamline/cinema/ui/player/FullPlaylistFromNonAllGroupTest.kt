package com.streamline.cinema.ui.player

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.streamline.cinema.CinemaViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class FullPlaylistFromNonAllGroupTest {

    @Test
    fun openedFromNonAllGroupHandsFullPlaylistToPlayer() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CinemaViewModel(app)

        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="n1" group-title="News",News One
            http://example.com/n1.m3u8
            #EXTINF:-1 tvg-id="s1" group-title="Sports",Sports One
            http://example.com/s1.m3u8
            #EXTINF:-1 tvg-id="m1" group-title="Movies",Movies One
            http://example.com/m1.m3u8
        """.trimIndent()

        val file = java.io.File(app.filesDir, "test_playlist.m3u")
        file.writeText(m3u)
        val url = "file://" + file.absolutePath

        runBlocking {
            vm.addIptvSource(url, "Test", "")
        }

        // Wait for the catalog load to finish.
        val deadline = System.currentTimeMillis() + 10_000
        while (vm.live.value.loading || vm.live.value.channels.isEmpty()) {
            if (System.currentTimeMillis() > deadline) break
            Thread.sleep(100)
        }

        // Open from the Sports group (a non-All group).
        vm.setLiveFilter("group-title", "Sports")

        val deadline2 = System.currentTimeMillis() + 10_000
        while (vm.live.value.loading) {
            if (System.currentTimeMillis() > deadline2) break
            Thread.sleep(100)
        }

        val all = vm.live.value.allChannels
        val filtered = vm.live.value.channels

        // The full playlist contains every group.
        assertTrue("allChannels should contain News", all.any { it.category == "News" })
        assertTrue("allChannels should contain Sports", all.any { it.category == "Sports" })
        assertTrue("allChannels should contain Movies", all.any { it.category == "Movies" })

        // The Live screen only shows the selected group.
        assertTrue("channels should only contain Sports", filtered.all { it.category == "Sports" })
        assertTrue("channels should not be empty", filtered.isNotEmpty())
    }
}