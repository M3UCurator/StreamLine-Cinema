package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LiveContinueStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun loadReturnsNullWhenEmpty() {
        val store = LiveContinueStore(File(temp.root, "live_continue.json"))
        assertNull(store.load())
    }

    @Test
    fun saveAndLoadRoundTrip() {
        val store = LiveContinueStore(File(temp.root, "live_continue.json"))
        store.save("ch-1", "Channel One", 1234L, 0L)
        assertEquals(LiveContinueStore.Entry("ch-1", "Channel One", 1234L, 0L), store.load())
    }

    @Test
    fun posterSurvivesRoundTrip() {
        val store = LiveContinueStore(File(temp.root, "live_continue.json"))
        store.save("ch-1", "Channel One", 1234L, 0L, "https://image.example/logo.png")
        assertEquals(
            LiveContinueStore.Entry("ch-1", "Channel One", 1234L, 0L, "https://image.example/logo.png"),
            store.load()
        )
    }

    @Test
    fun clearRemovesEntry() {
        val store = LiveContinueStore(File(temp.root, "live_continue.json"))
        store.save("ch-1", "Channel One")
        store.clear()
        assertNull(store.load())
    }

    @Test
    fun backupAndRestoreRoundTrip() {
        val store = LiveContinueStore(File(temp.root, "live_continue.json"))
        store.save("ch-1", "Channel One", 1234L, 55L, "https://image.example/logo.png")
        val backup = store.backupJson()
        store.clear()
        assertNull(store.load())
        store.restoreBackup(backup)
        assertEquals(
            LiveContinueStore.Entry(
                "ch-1",
                "Channel One",
                1234L,
                55L,
                "https://image.example/logo.png"
            ),
            store.load()
        )
        store.restoreBackup(null)
        assertNull(store.load())
    }

    @Test
    fun blankIdIsIgnored() {
        val file = File(temp.root, "live_continue.json")
        file.writeText("{\"channelId\":\"\",\"channelName\":\"x\"}")
        val store = LiveContinueStore(file)
        assertNull(store.load())
    }
}
