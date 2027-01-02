package com.streamline.cinema.data

import okhttp3.OkHttpClient
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Result of splitting a pipe-delimited stream URL into its clean media URI and
 * the HTTP headers embedded after the first `|`.
 *
 * `uri` and `url` name the same value: `uri` matches the directive's wording and
 * `url` matches the existing [ParsedStream] convention, so callers can use
 * either without a second lookup.
 */
data class PipedMediaSpec(
    val uri: String,
    val url: String = uri,
    val headers: Map<String, String> = emptyMap()
)

/**
 * Parses `https://cdn/stream.m3u8|User-Agent=...|Referer=...` into a clean URI
 * plus a header map. Splitting happens on the first `|` only; everything before
 * it is the media URI and everything after it is `Key=Value` pairs, which may be
 * separated by `|` or `&`.
 *
 * Malformed input never throws: blank segments, pairs without `=`, empty keys or
 * values, and truncated tails are dropped, and a suffix that yields no usable
 * header leaves the original URL intact.
 */
fun parsePipedMediaUrl(raw: String): PipedMediaSpec {
    val trimmed = raw.trim()
    val firstPipe = trimmed.indexOf('|')
    if (firstPipe <= 0) {
        return PipedMediaSpec(uri = trimmed, url = trimmed, headers = emptyMap())
    }
    val baseUri = trimmed.substring(0, firstPipe).trim()
    val suffix = trimmed.substring(firstPipe + 1)
    val headers = parsePipedHeaderSuffix(suffix)
    if (headers.isEmpty()) {
        // A pipe that yields no usable header stays part of the URL, so a
        // playlist entry whose path genuinely contains `|` is not truncated.
        return PipedMediaSpec(uri = trimmed, url = trimmed, headers = emptyMap())
    }
    return PipedMediaSpec(uri = baseUri, url = baseUri, headers = headers)
}


private fun parsePipedHeaderSuffix(raw: String): Map<String, String> {
    val result = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
    // `|` and `&` both separate fields; a segment with no `=` is dropped.
    raw.split(Regex("[|&]")).forEach { segment ->
        val field = segment.trim()
        if (field.isEmpty()) return@forEach
        val separator = field.indexOf('=')
        if (separator <= 0) return@forEach
        val rawName = field.substring(0, separator)
        val rawValue = field.substring(separator + 1)
        val name = normalizePipedHeaderName(rawName) ?: return@forEach
        val value = decodePipedHeaderValue(rawValue) ?: return@forEach
        // Collapse duplicate keys case-insensitively; the last value wins and
        // keeps its own casing for names that are not on the common list.
        val existingKey = result.keys.firstOrNull { it.equals(name, ignoreCase = true) }
        if (existingKey != null) result.remove(existingKey)
        result[name] = value
    }
    return result
}

private fun normalizePipedHeaderName(raw: String): String? {
    val decoded = decodePipedHeaderName(raw)
    val name = decoded.trim()
    if (name.isEmpty()) return null
    if (!HEADER_TOKEN.matches(name)) return null
    if (name.lowercase(Locale.US) in RESERVED_HEADERS) return null
    val lower = name.lowercase(Locale.US)
    return when (lower) {
        "user-agent" -> "User-Agent"
        "referer" -> "Referer"
        "origin" -> "Origin"
        "cookie" -> "Cookie"
        "accept" -> "Accept"
        else -> name
    }
}

/**
 * Percent-decodes `%XX` runs. A literal `+` is preserved in header names (it
 * is a valid token character) and converted to a space in values, matching the
 * way an encoded `+`-as-space value is written.
 */
private fun decodePipedHeaderName(raw: String): String {
    if ('%' !in raw) return raw
    return runCatching {
        URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
    }.getOrDefault(raw)
}

private fun decodePipedHeaderValue(raw: String): String? {
    var current = raw.trim()
    // Strip one matching pair of surrounding quotes, as the existing parser does.
    current = current.removeSurrounding("\"").removeSurrounding("'").trim()
    if (current.isEmpty()) return null
    // Bounded passes: stop early when nothing changes or on an invalid escape.
    var decoded = current
    repeat(3) {
        if ('%' !in decoded && '+' !in decoded) return@repeat
        val next = runCatching { URLDecoder.decode(decoded, "UTF-8") }.getOrNull()
            ?: return decoded
        if (next == decoded) return@repeat
        decoded = next
    }
    // OkHttp only accepts printable ASCII in a header value.
    val cleaned = decoded.filter { it in '\u0020'..'\u007e' }.trim()
    return cleaned.ifEmpty { null }
}

private val HEADER_TOKEN = Regex("[A-Za-z0-9!#$%&'*+.^_`|~-]+")

private val RESERVED_HEADERS = setOf(
    "host", "connection", "proxy-connection", "upgrade", "keep-alive",
    "content-length", "transfer-encoding", "trailer", "te"
)

/**
 * Derived OkHttp clients for a normalized header map, so pipe headers never
 * mutate the shared [Http.client]. The cache is bounded to keep low-RAM TV
 * boxes from growing without limit; the oldest entry is dropped on overflow.
 */
object PipedHeaderClients {
    private const val MAX_ENTRIES = 16
    private val cache = ConcurrentHashMap<String, OkHttpClient>()

    fun clientFor(base: OkHttpClient, headers: Map<String, String>): OkHttpClient {
        val normalized = StreamUrls.sanitize(headers)
        if (normalized.isEmpty()) return base
        val key = normalized.entries.joinToString("\u001f") { "${it.key}=${it.value}" }
        cache[key]?.let { return it }
        if (cache.size >= MAX_ENTRIES) {
            cache.keys.firstOrNull()?.let { cache.remove(it) }
        }
        val derived = base.newBuilder()
            .addNetworkInterceptor { chain ->
                val request = chain.request().newBuilder().apply {
                    normalized.forEach { (name, value) -> header(name, value) }
                }.build()
                chain.proceed(request)
            }
            .build()
        cache[key] = derived
        return derived
    }
}
