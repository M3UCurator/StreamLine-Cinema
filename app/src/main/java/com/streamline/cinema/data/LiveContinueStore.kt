package com.streamline.cinema.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Remembers the last live channel the viewer tuned in to. */
class LiveContinueStore(file: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "live_continue.json"))

    private val file: File = file

    fun save(
        channelId: String,
        channelName: String,
        positionMs: Long = 0L,
        savedAtMs: Long = System.currentTimeMillis(),
        posterUrl: String? = null
    ) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(JSONObject().apply {
                put("channelId", channelId)
                put("channelName", channelName)
                put("positionMs", positionMs)
                put("savedAtMs", savedAtMs)
                put("posterUrl", posterUrl ?: JSONObject.NULL)
            }.toString())
        }
    }

    data class Entry(
        val channelId: String,
        val channelName: String,
        val positionMs: Long,
        val savedAtMs: Long = 0L,
        val posterUrl: String? = null
    )

    fun load(): Entry? = runCatching {
        if (!file.exists()) return null
        val o = JSONObject(file.readText())
        val id = o.optString("channelId")
        val name = o.optString("channelName")
        val poster = if (o.isNull("posterUrl")) null else o.optString("posterUrl").takeIf { it.isNotBlank() }
        if (id.isBlank()) null else Entry(id, name, o.optLong("positionMs"), o.optLong("savedAtMs"), poster)
    }.getOrNull()

    fun clear() { runCatching { file.delete() } }

    fun backupJson(): JSONObject? = load()?.let { entry ->
        JSONObject().apply {
            put("channelId", entry.channelId)
            put("channelName", entry.channelName)
            put("positionMs", entry.positionMs)
            put("savedAtMs", entry.savedAtMs)
            put("posterUrl", entry.posterUrl ?: JSONObject.NULL)
        }
    }

    fun restoreBackup(o: JSONObject?) {
        if (o == null) {
            clear()
            return
        }
        val id = o.optString("channelId")
        if (id.isBlank()) {
            clear()
            return
        }
        save(
            channelId = id,
            channelName = o.optString("channelName").ifBlank { id },
            positionMs = o.optLong("positionMs").coerceAtLeast(0L),
            savedAtMs = o.optLong("savedAtMs"),
            posterUrl = if (o.isNull("posterUrl")) null else
                o.optString("posterUrl").takeIf { it.isNotBlank() }
        )
    }
}
