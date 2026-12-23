package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SubtitleOffsetStoreTest {

    @Test
    fun offsetsPersistAndReloadPerKey() {
        val dir = createTempDir()
        try {
            val file = File(dir, "subtitle_offsets.json")
            val store = SubtitleOffsetStore(file)
            store.record("item:movie-1", 1_500L)
            store.record("item:show-7:s2e3", -750L)
            assertEquals(1_500L, store.offset("item:movie-1"))
            assertEquals(-750L, store.offset("item:show-7:s2e3"))
            assertEquals(0L, store.offset("item:other"))

            val reloaded = SubtitleOffsetStore(file)
            assertEquals(1_500L, reloaded.offset("item:movie-1"))
            assertEquals(-750L, reloaded.offset("item:show-7:s2e3"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun zeroOffsetRemovesTheEntryAndEmptyStoreDeletesTheFiles() {
        val dir = createTempDir()
        try {
            val file = File(dir, "subtitle_offsets.json")
            val backup = File(dir, "subtitle_offsets.json.bak")
            val store = SubtitleOffsetStore(file)
            store.record("item:a", 500L)
            store.record("item:b", -250L)
            assertTrue(file.exists())
            assertTrue(backup.exists())
            store.record("item:a", 0L)
            assertEquals(0L, store.offset("item:a"))
            assertEquals(-250L, store.offset("item:b"))
            store.record("item:b", 0L)
            assertEquals(0L, store.offset("item:b"))
            assertFalse(file.exists())
            assertFalse(backup.exists())
            assertEquals(0L, SubtitleOffsetStore(file).offset("item:b"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun corruptPrimaryFallsBackToBackup() {
        val dir = createTempDir()
        try {
            val file = File(dir, "subtitle_offsets.json")
            val store = SubtitleOffsetStore(file)
            store.record("item:a", 500L)
            store.record("item:b", -250L)
            file.writeText("{broken")
            val recovered = SubtitleOffsetStore(file)
            assertEquals(500L, recovered.offset("item:a"))
            assertEquals(0L, recovered.offset("item:b"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun nullAndBlankKeysAreIgnored() {
        val dir = createTempDir()
        try {
            val file = File(dir, "subtitle_offsets.json")
            val store = SubtitleOffsetStore(file)
            store.record(null, 500L)
            store.record("  ", 500L)
            assertFalse(file.exists())
            store.record("item:movie-1", 500L)
            assertEquals(0L, store.offset(null))
            assertEquals(0L, store.offset("  "))
            assertEquals(500L, store.offset("item:movie-1"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun oldestEntryIsDroppedWhenStoreIsFull() {
        val dir = createTempDir()
        try {
            val file = File(dir, "subtitle_offsets.json")
            var now = 1_000L
            val store = SubtitleOffsetStore(file) { now++ }
            repeat(500) { index ->
                store.record("item:$index", 500L)
            }
            store.record("item:new", 750L)
            assertEquals(0L, store.offset("item:0"))
            assertEquals(500L, store.offset("item:1"))
            assertEquals(750L, store.offset("item:new"))
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun createTempDir(): File =
        Files.createTempDirectory("subtitle-offsets").toFile()
}
