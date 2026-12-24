package com.streamline.cinema.data

import android.net.Uri
import okio.ByteString.Companion.decodeBase64
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

/** Typed reference parsed from Stremio's `tmdb:<id>` or `tmdb:<id>:<season>:<episode>` ids. */
data class TmdbSubtitleQuery(
    val tmdbId: Int,
    val season: Int? = null,
    val episode: Int? = null
) {
    val isSeries: Boolean get() = season != null && episode != null
}

object TmdbSubtitleId {
    private val DIGITS = Regex("^\\d+$")

    /**
     * Parses only valid TMDB references. Movies use `tmdb:<id>`.
     * Series episodes use `tmdb:<id>:<season>:<episode>`. Anything else is rejected.
     */
    fun parse(raw: String?): TmdbSubtitleQuery? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val parts = text.split(':')
        if (parts.size != 2 && parts.size != 4) return null
        if (!parts[0].equals("tmdb", ignoreCase = true)) return null
        fun number(part: String, min: Int): Int? {
            if (!DIGITS.matches(part)) return null
            return part.toIntOrNull()?.takeIf { it >= min }
        }
        val id = number(parts[1], 1) ?: return null
        if (parts.size == 2) return TmdbSubtitleQuery(id)
        val season = number(parts[2], 0) ?: return null
        val episode = number(parts[3], 1) ?: return null
        return TmdbSubtitleQuery(id, season, episode)
    }
}

/** Maps provider language names and tags to the 3-letter codes Stremio uses. */
object SubtitleLanguages {
    private val CODE_BY_NAME: Map<String, String> = buildMap {
        fun add(code: String, vararg names: String) {
            names.forEach { put(it.lowercase(), code) }
        }
        add("eng", "en", "english")
        add("spa", "es", "spanish", "español", "espanol", "latino")
        add("fre", "fr", "fra", "french", "français", "francais")
        add("ger", "de", "deu", "german", "deutsch")
        add("ita", "it", "italian", "italiano")
        add("por", "pt", "pob", "portuguese", "português", "portugues", "brazilian")
        add("rus", "ru", "russian", "русский")
        add("hin", "hi", "hindi")
        add("ara", "ar", "arabic", "العربية")
        add("jpn", "ja", "japanese", "日本語")
        add("kor", "ko", "korean", "한국어")
        add("chi", "zh", "zho", "chinese", "中文", "mandarin", "cantonese")
        add("dut", "nl", "nld", "dutch", "nederlands")
        add("pol", "pl", "polish", "polski")
        add("tur", "tr", "turkish", "türkçe", "turkce")
        add("swe", "sv", "swedish", "svenska")
        add("nor", "no", "nb", "nob", "norwegian", "norsk")
        add("dan", "da", "danish", "dansk")
        add("fin", "fi", "finnish", "suomi")
        add("cze", "cs", "ces", "czech", "čeština", "cestina")
        add("gre", "el", "ell", "greek", "ελληνικά")
        add("heb", "he", "iw", "hebrew", "עברית")
        add("tha", "th", "thai", "ไทย")
        add("vie", "vi", "vietnamese", "tiếng việt")
        add("ind", "id", "indonesian", "bahasa indonesia")
        add("may", "ms", "msa", "malay", "bahasa melayu")
        add("ukr", "uk", "ukrainian", "українська")
        add("rum", "ro", "ron", "romanian", "română")
        add("hun", "hu", "hungarian", "magyar")
        add("bul", "bg", "bulgarian", "български")
        add("hrv", "hr", "croatian", "hrvatski")
        add("srp", "sr", "serbian", "српски")
        add("slv", "sl", "slovenian", "slovenščina")
        add("slo", "sk", "slk", "slovak", "slovenčina")
        add("est", "et", "estonian", "eesti")
        add("lav", "lv", "latvian", "latviešu")
        add("lit", "lt", "lithuanian", "lietuvių")
        add("per", "fa", "fas", "persian", "farsi", "فارسی")
        add("urd", "ur", "urdu", "اردو")
        add("ben", "bn", "bengali", "bangla", "বাংলা")
        add("tam", "ta", "tamil", "தமிழ்")
        add("tel", "te", "telugu", "తెలుగు")
        add("mal", "ml", "malayalam", "മലയാളം")
        add("kan", "kn", "kannada", "ಕನ್ನಡ")
        add("mar", "mr", "marathi", "मराठी")
        add("guj", "gu", "gujarati", "ગુજરાતી")
        add("pun", "pa", "pan", "punjabi", "ਪੰਜਾਬੀ")
        add("nep", "ne", "nepali", "नेपाली")
        add("sin", "si", "sinhala", "sinhalese", "සිංහල")
        add("bur", "my", "mya", "burmese")
        add("khm", "km", "khmer", "cambodian")
        add("lao", "lo", "lao", "laotian")
        add("mon", "mn", "mongolian")
        add("geo", "ka", "kat", "georgian")
        add("arm", "hy", "hye", "armenian")
        add("aze", "az", "azerbaijani")
        add("kaz", "kk", "kazakh")
        add("uzb", "uz", "uzbek")
        add("alb", "sq", "sqi", "albanian", "shqip")
        add("mac", "mk", "mkd", "macedonian")
        add("bos", "bs", "bosnian")
        add("cat", "ca", "catalan", "valencian")
        add("baq", "eu", "eus", "basque")
        add("glg", "gl", "galician")
        add("wel", "cy", "cym", "welsh")
        add("gle", "ga", "irish")
        add("ice", "is", "isl", "icelandic")
        add("mao", "mi", "mri", "maori")
        add("afr", "af", "afrikaans")
        add("swa", "sw", "swahili", "kiswahili")
        add("amh", "am", "amharic")
        add("yor", "yo", "yoruba")
        add("ibo", "ig", "igbo")
        add("zul", "zu", "zulu")
        add("xho", "xh", "xhosa")
        add("som", "so", "somali")
        add("hau", "ha", "hausa")
        add("tgl", "tl", "fil", "tagalog", "filipino")
        add("und", "unknown", "undefined")
    }

    // Derived from the alias table so 2-letter codes stay in one place.
    private val TWO_BY_CODE: Map<String, String> = buildMap {
        CODE_BY_NAME.forEach { (alias, code) ->
            if (alias.length == 2 && alias.all { it in 'a'..'z' } && code != "und") {
                putIfAbsent(code, alias)
            }
        }
    }

    fun code(raw: String?): String {
        val key = raw?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        if (key.isEmpty()) return "und"
        CODE_BY_NAME[key]?.let { return it }
        val base = key.substringBefore('-')
        CODE_BY_NAME[base]?.let { return it }
        if (base.length == 3 && base.all { it in 'a'..'z' }) return base
        return "und"
    }

    /** 2-letter provider code (ISO 639-1) for a language name, 2-letter code or 3-letter code. */
    fun twoLetter(raw: String?): String? {
        val code = code(raw)
        TWO_BY_CODE[code]?.let { return it }
        val base = raw?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_').orEmpty()
        return base.takeIf { it.length == 2 && it.all { ch -> ch in 'a'..'z' } }
    }

    fun codes(languages: List<String>): Set<String> =
        languages.map(::code).filter { it != "und" }.toSet()
}

/** Episode position used to pick the matching subtitle file inside a ZIP archive. */
data class SeriesEpisodeTarget(val season: Int, val episode: Int)

/**
 * Thread-safe metadata for subtitle URI schemes. Request headers never go into
 * the URI; they are looked up by the exact URI string. The same registry keeps
 * the episode target for series subtitles.
 */
object SubtitleUriRegistry {
    private val headerMap = ConcurrentHashMap<String, Map<String, String>>()
    private val targetMap = ConcurrentHashMap<String, SeriesEpisodeTarget>()

    fun register(uri: String, headers: Map<String, String> = emptyMap(), target: SeriesEpisodeTarget? = null) {
        if (headers.isEmpty()) headerMap.remove(uri) else headerMap[uri] = headers.toMap()
        if (target == null) targetMap.remove(uri) else targetMap[uri] = target
    }

    fun headersFor(uri: String): Map<String, String> = headerMap[uri].orEmpty()

    fun targetFor(uri: String): SeriesEpisodeTarget? = targetMap[uri]

    fun retain(uris: Set<String>) {
        headerMap.keys.filterNot { it in uris }.forEach { headerMap.remove(it) }
        targetMap.keys.filterNot { it in uris }.forEach { targetMap.remove(it) }
    }

    fun clearAll() {
        headerMap.clear()
        targetMap.clear()
    }
}

object SubtitleUris {
    const val ZIP_SCHEME = "subzip"
    const val RAW_SCHEME = "subraw"

    fun isSubtitleScheme(uri: String?): Boolean {
        val scheme = uri?.substringBefore("://", "")?.lowercase()
        return scheme == ZIP_SCHEME || scheme == RAW_SCHEME
    }

    fun isZipScheme(uri: String?): Boolean =
        uri?.substringBefore("://", "")?.equals(ZIP_SCHEME, ignoreCase = true) == true

    /** Encodes a real HTTPS subtitle URL into `subzip://` or `subraw://`. */
    fun encode(
        url: String,
        zip: Boolean,
        headers: Map<String, String> = emptyMap(),
        target: SeriesEpisodeTarget? = null
    ): String {
        val payload = okio.ByteString.of(*url.toByteArray(StandardCharsets.UTF_8)).base64Url()
        val uri = "${if (zip) ZIP_SCHEME else RAW_SCHEME}://$payload"
        SubtitleUriRegistry.register(uri, headers, target)
        return uri
    }

    /** Returns the real URL stored inside a subtitle scheme, or null if the URI is invalid. */
    fun decode(uri: String?): String? {
        if (!isSubtitleScheme(uri)) return null
        val raw = uri!!.substringAfter("://", "")
        if (raw.isEmpty()) return null
        return runCatching {
            raw.decodeBase64()?.utf8()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        }.getOrNull()
    }

    /**
     * Registers a subtitle URL for the extraction data source. Plain HTTP(S)
     * URLs are wrapped; existing subtitle-scheme URIs are kept and only get the
     * new episode target.
     */
    fun prepare(url: String, target: SeriesEpisodeTarget? = null, headers: Map<String, String> = emptyMap()): String {
        if (isSubtitleScheme(url)) {
            val keptHeaders = headers.ifEmpty { SubtitleUriRegistry.headersFor(url) }
            SubtitleUriRegistry.register(url, keptHeaders, target)
            return url
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) return url
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return encode(url, zip = path.endsWith(".zip"), headers = headers, target = target)
    }

    fun targetUrl(uri: Uri): String? = decode(uri.toString())
}
