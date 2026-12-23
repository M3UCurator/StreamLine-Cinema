package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SubtitleLanguageTest {

    @Test
    fun deviceLanguageCodesKeepOrderAndNormaliseLegacyTags() {
        val locales = listOf(Locale("es", "MX"), Locale("en", "US"), Locale("iw", "IL"))
        assertEquals(listOf("es", "en", "he"), deviceLanguageCodes(locales))
    }

    @Test
    fun languageMatchesRegionsAndThreeLetterCodes() {
        assertTrue(subtitleLanguageMatches("es-MX", "es"))
        assertTrue(subtitleLanguageMatches("spa", "es"))
        assertTrue(subtitleLanguageMatches("eng", "en-US"))
        assertFalse(subtitleLanguageMatches("fr", "es"))
        assertFalse(subtitleLanguageMatches(null, "en"))
        assertFalse(subtitleLanguageMatches("und", "en"))
    }

    @Test
    fun deviceLanguageIsDefaultAndOffStaysOff() {
        assertEquals(listOf("en"), subtitleLanguageCandidates("device", "", listOf("en")))
        assertEquals(listOf("en"), subtitleLanguageCandidates("", "", listOf("en")))
        assertEquals(emptyList<String>(), subtitleLanguageCandidates("off", "en", listOf("en")))
    }

    @Test
    fun profileLanguageWinsThenDeviceLanguage() {
        assertEquals(
            listOf("es", "en"),
            subtitleLanguageCandidates("es", "", listOf("en"))
        )
        assertEquals(
            listOf("hi", "en"),
            subtitleLanguageCandidates("auto", "hi", listOf("en"))
        )
        assertEquals(
            listOf("en"),
            subtitleLanguageCandidates("auto", "", listOf("en"))
        )
    }

    @Test
    fun turningSubtitlesOnAlwaysIncludesTheDeviceLanguage() {
        assertEquals(
            listOf("es", "en"),
            subtitleOnLanguageCandidates("off", "", listOf("es", "en"))
        )
        assertEquals(
            listOf("fr", "en"),
            subtitleOnLanguageCandidates("fr", "", listOf("en"))
        )
        assertEquals(
            listOf("hi", "en"),
            subtitleOnLanguageCandidates("auto", "hi", listOf("en"))
        )
        assertEquals(
            listOf("en", "fr"),
            subtitleOnLanguageCandidates("device", "", listOf("en", "fr"))
        )
    }
}
