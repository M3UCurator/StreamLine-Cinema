package com.streamline.cinema.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Remembers the subtitle sync offset per title or file, so opening the same
 * media again restores the adjustment. Zero removes the entry so a reset stays
 * reset; the oldest entries are dropped when the store reaches its cap.
 */
class SubtitleOffsetStore internal constructor(
    private val file: File,
    private val clock: () -> Long = System::currentTimeMillis
) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, FILE_NAME))

    private val backup = File(file.parentFile, "${file.name}.bak")
    private val lock = Any()
    private val entries = HashMap<String, Entry>()

    init {
        load().forEach { (key, entry) -> entries[key] = entry }
    }

    fun offset(key: String?): Long {
        if (key.isNullOrBlank()) return 0L
        synchronized(lock) { return entries[key]?.offsetMs ?: 0L }
    }

    fun record(key: String?, offsetMs: Long) {
        if (key.isNullOrBlank()) return
        synchronized(lock) {
            if (offsetMs == 0L) {
                if (entries.remove(key) == null) return
            } else {
                entries[key] = Entry(offsetMs, clock())
                if (entries.size > MAX_ENTRIES) {
                    entries.entries
                        .sortedBy { it.value.atMs }
                        .take(entries.size - MAX_ENTRIES)
                        .forEach { entries.remove(it.key) }
                }
            }
            persist()
        }
    }

    private data class Entry(val offsetMs: Long, val atMs: Long)

    private fun load(): Map<String, Entry> =
        parse(AtomicStore.read(file))
            ?: parse(AtomicStore.read(backup))
            ?: emptyMap()

    private fun parse(text: String?): Map<String, Entry>? = runCatching {
        if (text.isNullOrBlank()) return null
        val root = JSONObject(text)
        val result = HashMap<String, Entry>()
        root.keys().forEach { key ->
            val entry = root.optJSONObject(key) ?: return@forEach
            val offsetMs = entry.optLong("ms", 0L)
            if (offsetMs == 0L) return@forEach
            result[key] = Entry(offsetMs, entry.optLong("at"))
        }
        result
    }.getOrNull()

    private fun persist() {
        runCatching {
            if (entries.isEmpty()) {
                file.delete()
                backup.delete()
                return
            }
            val root = JSONObject()
            entries.forEach { (key, entry) ->
                root.put(
                    key,
                    JSONObject()
                        .put("ms", entry.offsetMs)
                        .put("at", entry.atMs)
                )
            }
            AtomicStore.write(file, root.toString(), "subtitle offsets")
        }
    }

    private companion object {
        const val FILE_NAME = "subtitle_offsets.json"
        const val MAX_ENTRIES = 500
    }
}
