package com.streamline.cinema.data

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Builds the ACTION_VIEW intents used to hand streams to external players.
 * The `headers` extra carries alternating key/value strings; JustPlayer and MX
 * Player read it, while VLC and mpv ignore it and only open the URI. Callers
 * must therefore hand header-gated streams to those players through the
 * [NativeStreamProxy] loopback relay instead of relying on this extra.
 */
object ExternalIntents {

    /**
     * Type handed to the player. [kind] wins over the extension because a short
     * link or token endpoint has none, and a generic video type would let the
     * receiving player fall back to a demuxer that cannot read a playlist.
     */
    fun mimeFor(url: String, kind: StreamKind? = null): String {
        when (kind) {
            StreamKind.HLS -> return "application/x-mpegURL"
            StreamKind.DASH -> return "application/dash+xml"
            StreamKind.SMOOTH -> return "application/vnd.ms-sstr+xml"
            null -> Unit
        }
        val lower = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            lower.endsWith(".m3u8") || lower.endsWith(".m3u") -> "application/x-mpegURL"
            lower.endsWith(".mpd") -> "application/dash+xml"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".m4v") -> "video/mp4"
            lower.endsWith(".mp4") -> "video/mp4"
            else -> "video/*"
        }
    }

    fun headerPairs(
        referer: String?,
        extra: Map<String, String>,
        userAgent: String
    ): Array<String> {
        // Case-insensitive: an addon may publish `user-agent` while the source
        // page supplies `User-Agent`, and two UA headers make CDNs answer 400.
        val merged = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
        extra.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) merged[key] = value
        }
        // The explicit Referer wins over an addon-supplied one.
        if (!referer.isNullOrBlank()) merged["Referer"] = referer
        if (merged.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            merged["User-Agent"] = userAgent
        }
        return merged.entries.flatMap { listOf(it.key, it.value) }.toTypedArray()
    }

    fun intent(
        url: String,
        referer: String? = null,
        headers: Map<String, String> = emptyMap(),
        userAgent: String = Http.BROWSER_USER_AGENT,
        kind: StreamKind? = null
    ): Intent = view(
        Uri.parse(url),
        mimeFor(url, kind),
        headerPairs(referer, headers, userAgent)
    )

    /** System chooser listing every installed player that accepts the target. */
    fun chooser(target: Intent, title: String = "Play with"): Intent =
        Intent.createChooser(target, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Opens [url] in one named player, or in the system chooser when
     * [packageName] is null, and reports whether a target activity took it.
     *
     * Every shape is tried in order: the exact stream type, its lowercase
     * spelling, the video wildcard and the any-type wildcard; for a named
     * package also each of its
     * exported VIEW activities as an explicit component. A player whose filter
     * lists only one type, or a build that does not advertise HLS at all, is
     * still reached that way. A named package that refuses every shape ends at
     * the system chooser, so the stream still lands in some installed player
     * instead of dropping back to the app.
     */
    fun launchIn(
        context: Context,
        packageName: String?,
        url: String,
        referer: String? = null,
        headers: Map<String, String> = emptyMap(),
        userAgent: String = Http.BROWSER_USER_AGENT,
        kind: StreamKind? = null
    ): Boolean {
        if (url.isBlank()) return false
        val manager = context.packageManager
        val uri = Uri.parse(url)
        val pairs = headerPairs(referer, headers, userAgent)
        val attempts = buildList {
            mimeCandidates(url, kind).forEach { mime ->
                val base = view(uri, mime, pairs)
                if (packageName == null) {
                    // The chooser needs a real target: it is only worth showing
                    // when at least one installed app answers this type.
                    if (base.resolveActivity(manager) != null) add(chooser(base))
                } else {
                    // An explicit component ignores the MIME filter at resolve
                    // time, so a player that lists another type still opens.
                    val scoped = Intent(base).setPackage(packageName)
                    manager.queryIntentActivities(scoped, 0).forEach { info ->
                        val activity = info.activityInfo ?: return@forEach
                        add(view(uri, mime, pairs).setClassName(activity.packageName, activity.name))
                    }
                    add(scoped)
                }
            }
            if (packageName != null) {
                // Last resort: the pick could not be answered at all, so offer
                // every other installed player instead of giving up.
                add(chooser(view(uri, "video/*", pairs)))
            }
        }
        for (candidate in attempts) {
            val launched = runCatching { context.startActivity(candidate) }.isSuccess
            if (launched) return true
        }
        return false
    }

    /**
     * Stream types to try, most exact first. Script players and pickers
     * disagree on the case of `application/x-mpegURL`, and a filter that takes
     * any type is common in players that decode by extension only.
     */
    private fun mimeCandidates(url: String, kind: StreamKind?): List<String> {
        val typed = mimeFor(url, kind)
        return listOf(typed, typed.lowercase(), "video/*", "*/*").distinct()
    }

    private fun view(uri: Uri, mime: String, pairs: Array<String>): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("headers", pairs)
        }
}
