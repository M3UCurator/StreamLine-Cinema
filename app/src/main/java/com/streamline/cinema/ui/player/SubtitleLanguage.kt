package com.streamline.cinema.ui.player

import java.util.Locale

internal const val SUBTITLE_LANGUAGE_DEVICE = "device"
internal const val SUBTITLE_LANGUAGE_OFF = "off"
internal const val SUBTITLE_LANGUAGE_MATCH_AUDIO = "auto"

private val ISO639_2_TO_1 = mapOf(
    "eng" to "en", "spa" to "es", "fra" to "fr", "fre" to "fr", "deu" to "de",
    "ger" to "de", "hin" to "hi", "nep" to "ne", "jpn" to "ja", "kor" to "ko",
    "por" to "pt", "ara" to "ar", "rus" to "ru", "ita" to "it", "nld" to "nl",
    "dut" to "nl", "chi" to "zh", "zho" to "zh", "tur" to "tr", "pol" to "pl",
    "vie" to "vi", "tha" to "th", "ind" to "id", "in" to "id", "msa" to "ms",
    "may" to "ms", "swe" to "sv", "nor" to "no", "dan" to "da", "fin" to "fi",
    "ell" to "el", "gre" to "el", "heb" to "he", "iw" to "he", "ces" to "cs",
    "cze" to "cs", "hun" to "hu", "ron" to "ro", "rum" to "ro", "ukr" to "uk",
    "ben" to "bn", "tam" to "ta", "tel" to "te", "urd" to "ur", "fas" to "fa",
    "per" to "fa", "yid" to "yi", "ji" to "yi"
)

/** Two/three-letter language code for matching device and track tags. */
internal fun normalizeSubtitleLanguage(tag: String?): String? {
    val raw = tag?.trim()?.lowercase(Locale.ROOT)
        ?.substringBefore('-')
        ?.substringBefore('_')
        ?.takeIf { it.isNotEmpty() && it != "und" && it != "unknown" }
        ?: return null
    return ISO639_2_TO_1[raw] ?: raw
}

internal fun subtitleLanguageMatches(trackTag: String?, wantedTag: String?): Boolean {
    val track = normalizeSubtitleLanguage(trackTag) ?: return false
    val wanted = normalizeSubtitleLanguage(wantedTag) ?: return false
    return track == wanted
}

/** Device languages in order, normalised to the codes subtitle tracks use. */
internal fun deviceLanguageCodes(locales: List<Locale>): List<String> =
    locales.mapNotNull { normalizeSubtitleLanguage(it.language) }.distinct()

/**
 * Subtitle language search order for one profile:
 *  - "device" (the default) and legacy blank values use the device languages;
 *  - "off" returns nothing, so captions stay off;
 *  - "auto" matches the profile's audio language, then the device languages;
 *  - an explicit language wins first, with the device languages as fallback.
 */
internal fun subtitleLanguageCandidates(
    subtitleLanguage: String,
    audioLanguage: String,
    deviceLanguages: List<String>
): List<String> {
    val device = deviceLanguages.mapNotNull(::normalizeSubtitleLanguage).distinct()
    return when (val code = subtitleLanguage.trim().lowercase(Locale.ROOT)) {
        "", SUBTITLE_LANGUAGE_DEVICE -> device
        SUBTITLE_LANGUAGE_OFF -> emptyList()
        SUBTITLE_LANGUAGE_MATCH_AUDIO -> {
            val audio = normalizeSubtitleLanguage(audioLanguage)
            listOfNotNull(audio) + device.filterNot { it == audio }
        }
        else -> {
            val chosen = normalizeSubtitleLanguage(code)
            listOfNotNull(chosen) + device.filterNot { it == chosen }
        }
    }.distinct()
}

/**
 * Language order used when the viewer turns subtitles on. The profile's
 * preference comes first, then the device languages, so the automatic ON
 * choice prefers the device language even when the profile is set to Off.
 */
internal fun subtitleOnLanguageCandidates(
    subtitleLanguage: String,
    audioLanguage: String,
    deviceLanguages: List<String>
): List<String> {
    val profile = subtitleLanguageCandidates(subtitleLanguage, audioLanguage, deviceLanguages)
    val device = deviceLanguages.mapNotNull(::normalizeSubtitleLanguage)
    return (profile + device).distinct()
}
