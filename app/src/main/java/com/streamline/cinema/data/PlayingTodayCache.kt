package com.streamline.cinema.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Today's date in the TMDB air-date timezone, as YYYY-MM-DD. */
fun playingTodayDate(now: Date = Date()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone(PLAYING_TODAY_TIMEZONE) }
        .format(now)

const val PLAYING_TODAY_TIMEZONE = "Africa/Johannesburg"

/**
 * Daily file cache for the "Playing Today" row, keyed by profile id and day.
 * The document carries both keys it was fetched for, and [read] only returns
 * entries that match both, so each profile gets its own result and the home
 * screen makes at most one TMDB request per profile per day.
 */
class PlayingTodayCache(private val file: File) {

    constructor(context: android.content.Context) :
        this(File(context.applicationContext.filesDir, "playing_today.json"))

    fun read(today: String, profileId: String): List<CatalogItem>? = runCatching {
        val text = AtomicStore.readWithBackup(file) ?: return null
        val root = JSONObject(text)
        if (root.optString("date") != today) return null
        if (root.optString("profileId") != profileId) return null
        val items = root.optJSONArray("items") ?: return null
        (0 until items.length()).mapNotNull { index ->
            items.optJSONObject(index)?.let { CatalogItem.fromJson(it) }
        }.takeIf { it.isNotEmpty() }
    }.getOrNull()

    fun write(today: String, profileId: String, items: List<CatalogItem>) = runCatching {
        if (items.isEmpty()) return@runCatching
        val root = JSONObject()
            .put("date", today)
            .put("profileId", profileId)
            .put("items", JSONArray(items.map { it.toJson() }))
        AtomicStore.write(file, root.toString(), "playing today")
    }

    fun clear() {
        runCatching { file.delete() }
    }
}
