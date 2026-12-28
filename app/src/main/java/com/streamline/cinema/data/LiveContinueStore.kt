package com.streamline.cinema.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Remembers the last live channel the viewer tuned in to. */
class LiveContinueStore(file: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "live_continue.json"))

    private val file: File = file

    fun save(channelId: String, channelName: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(JSONObject().apply {
                put("channelId", channelId)
                put("channelName", channelName)
            }.toString())
        }
    }

    fun load(): Pair<String, String>? = runCatching {
        if (!file.exists()) return null
        val o = JSONObject(file.readText())
        val id = o.optString("channelId")
        val name = o.optString("channelName")
        if (id.isBlank()) null else id to name
    }.getOrNull()

    fun clear() { runCatching { file.delete() } }
}
