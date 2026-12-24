package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class KidsLibraryRepositoryTest {

    private fun tempFile(): File =
        Files.createTempFile("kids-library", ".json").toFile().apply { delete() }

    @Test
    fun addMdListStoresAndPersistsImportSource() {
        val file = tempFile()
        try {
            val repo = KidsLibraryRepository(file)
            val source = ImportSource(name = "Kids Hits", url = "https://mdblist.com/lists/x/kids", kind = "MDBList")
            assertTrue(repo.addMdList(source))
            assertEquals(1, repo.mdLists.value.size)
            assertEquals(source.url, repo.mdLists.value.single().url)

            val reloaded = KidsLibraryRepository(file)
            assertEquals(1, reloaded.mdLists.value.size)
            assertEquals(source.url, reloaded.mdLists.value.single().url)
        } finally {
            file.delete()
        }
    }

    @Test
    fun addMdListRejectsBlankAndDuplicate() {
        val file = tempFile()
        try {
            val repo = KidsLibraryRepository(file)
            val source = ImportSource(name = "Kids Hits", url = "https://mdblist.com/lists/x/kids", kind = "MDBList")
            assertTrue(repo.addMdList(source))
            assertFalse(repo.addMdList(source))
            assertEquals(1, repo.mdLists.value.size)

            val blank = ImportSource(name = "Blank", url = "   ", kind = "MDBList")
            assertFalse(repo.addMdList(blank))
            assertEquals(1, repo.mdLists.value.size)
        } finally {
            file.delete()
        }
    }

    @Test
    fun addMdListPresetAndStringOverloads() {
        val file = tempFile()
        try {
            val repo = KidsLibraryRepository(file)
            val preset = ImportPresets.mdblistPresets.first()
            assertTrue(repo.addMdList(preset))
            assertEquals(preset.name, repo.mdLists.value.last().name)
            assertEquals("MDBList", repo.mdLists.value.last().kind)

            assertTrue(repo.addMdList("https://mdblist.com/lists/y/extra"))
            assertEquals(2, repo.mdLists.value.size)
        } finally {
            file.delete()
        }
    }

    @Test
    fun removeMdListDropsEntryAndPersists() {
        val file = tempFile()
        try {
            val repo = KidsLibraryRepository(file)
            val source = ImportSource(name = "Kids Hits", url = "https://mdblist.com/lists/x/kids", kind = "MDBList")
            repo.addMdList(source)
            repo.removeMdList(source)
            assertTrue(repo.mdLists.value.isEmpty())

            val reloaded = KidsLibraryRepository(file)
            assertTrue(reloaded.mdLists.value.isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test
    fun loadMissingFileIsEmpty() {
        val file = tempFile()
        try {
            val repo = KidsLibraryRepository(file)
            assertTrue(repo.mdLists.value.isEmpty())
        } finally {
            file.delete()
        }
    }
}