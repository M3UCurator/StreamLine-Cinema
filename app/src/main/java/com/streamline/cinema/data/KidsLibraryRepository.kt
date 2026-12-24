package com.streamline.cinema.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Stores MDBList collections a parent has added to the Kids library. The set is
 * device-wide, so every Kids profile sees the same approved lists.
 *
 * Persistence is pluggable so the store can be exercised in unit tests without a
 * Context: production uses SharedPreferences, tests may use a temp file.
 */
class KidsLibraryRepository private constructor(
    private val backing: BackingStore
) {
    constructor(context: Context) : this(
        SharedPreferencesBacking(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    )

    constructor(prefs: SharedPreferences) : this(SharedPreferencesBacking(prefs))

    constructor(file: File) : this(FileBacking(file))

    private val _mdLists = MutableStateFlow(backing.load())
    val mdLists: StateFlow<List<ImportSource>> = _mdLists.asStateFlow()

    fun addMdList(selectedList: ImportSource): Boolean {
        if (selectedList.url.isBlank()) return false
        if (_mdLists.value.any { it.id == selectedList.id }) return false
        val updated = _mdLists.value + selectedList
        _mdLists.value = updated
        backing.save(updated)
        return true
    }

    fun addMdList(selectedList: ImportPreset): Boolean =
        addMdList(
            ImportSource(
                name = selectedList.name,
                url = selectedList.url,
                kind = "MDBList"
            )
        )

    fun addMdList(selectedList: String): Boolean =
        addMdList(
            ImportSource(
                name = selectedList,
                url = selectedList,
                kind = "MDBList"
            )
        )

    fun removeMdList(selectedList: ImportSource) {
        val updated = _mdLists.value.filterNot { it.id == selectedList.id }
        _mdLists.value = updated
        backing.save(updated)
    }

    private interface BackingStore {
        fun load(): List<ImportSource>
        fun save(lists: List<ImportSource>)
    }

    private class SharedPreferencesBacking(private val prefs: SharedPreferences) : BackingStore {
        override fun load(): List<ImportSource> = runCatching {
            prefs.getString(KEY_LISTS, null)?.let(::JSONArray)?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    runCatching { ImportSource.fromJson(array.getJSONObject(index)) }.getOrNull()
                }
            }
        }.getOrNull().orEmpty()

        override fun save(lists: List<ImportSource>) {
            runCatching {
                val array = JSONArray()
                lists.forEach { array.put(it.toJson()) }
                prefs.edit().putString(KEY_LISTS, array.toString()).apply()
            }
        }
    }

    private class FileBacking(private val file: File) : BackingStore {
        override fun load(): List<ImportSource> = runCatching {
            if (!file.exists()) return emptyList()
            JSONArray(file.readText()).let { array ->
                (0 until array.length()).mapNotNull { index ->
                    runCatching { ImportSource.fromJson(array.getJSONObject(index)) }.getOrNull()
                }
            }
        }.getOrNull().orEmpty()

        override fun save(lists: List<ImportSource>) {
            runCatching {
                val array = JSONArray()
                lists.forEach { array.put(it.toJson()) }
                file.parentFile?.mkdirs()
                file.writeText(array.toString())
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "streamline_kids_library"
        private const val KEY_LISTS = "kids_md_lists"
    }
}