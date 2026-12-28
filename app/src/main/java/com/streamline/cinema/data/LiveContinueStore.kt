package com.streamline.cinema.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Remembers the last live channel the viewer tuned in to. */
class LiveContinueStore(file: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "live_continue.json"))

    private val file: File = file

    fun save(channelId: String, channelName: String, positionMs: Long = 0L) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(JSONObject().apply {
                put("channelId", channelId)
                put("channelName", channelName)
                put("positionMs", positionMs)
            }.toString())
        }
    }

    data class Entry(val channelId: String, val channelName: String, val positionMs: Long)

    fun load(): Entry? = runCatching {
        if (!file.exists()) return null
        val o = JSONObject(file.readText())
        val id = o.optString("channelId")
        val name = o.optString("channelName")
        if (id.isBlank()) null else Entry(id, name, o.optLong("positionMs"))
    }.getOrNull()

    fun clear() { runCatching { file.delete() } }
}
