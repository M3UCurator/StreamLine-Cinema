package com.streamline.cinema.data

import org.json.JSONArray
import org.json.JSONObject

data class FullBackupSummary(
    val profiles: Int,
    val favorites: Int,
    val historyEntries: Int,
    val libraryItems: Int,
    val importedLists: Int,
    val playlists: Int,
    val addons: Int,
    val hasLiveContinue: Boolean
)

/**
 * Builds and validates the full app backup file. Each section uses the same
 * format as its store, so restore only has to hand the section back to the
 * store that owns it.
 */
object FullBackup {

    private const val APP = "StreamLine Cinema"
    private const val KIND = "full-backup"
    const val VERSION = 1

    data class Document(
        val settings: AppSettings,
        val profiles: JSONObject,
        val library: JSONObject,
        val playlists: JSONObject,
        val livePrefs: JSONObject,
        val liveContinue: JSONObject?,
        val kidsApproved: Set<String>,
        val summary: FullBackupSummary
    )

    fun build(
        settings: AppSettings,
        profiles: JSONObject,
        library: JSONObject,
        playlists: JSONObject,
        livePrefs: JSONObject,
        liveContinue: JSONObject?,
        kidsApproved: Set<String>
    ): String {
        val summary = summarize(settings, profiles, library, playlists, liveContinue)
        return JSONObject().apply {
            put("app", APP)
            put("kind", KIND)
            put("version", VERSION)
            put("exportedAt", JsonBackup.isoTimestamp())
            put("summary", summaryJson(summary))
            put("settings", settings.toJson())
            put("profiles", profiles)
            put("library", library)
            put("playlists", playlists)
            put("livePrefs", livePrefs)
            put("liveContinue", liveContinue ?: JSONObject.NULL)
            put("kidsApproved", JSONArray(kidsApproved.toList()))
        }.toString(2)
    }

    fun parse(text: String): Document {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) error("The selected file is empty")
        val root = runCatching { JSONObject(trimmed) }
            .getOrElse { error("The selected file is not valid JSON") }
        if (root.optString("app") != APP || root.optString("kind") != KIND) {
            error("That file is not a StreamLine full backup")
        }
        val version = root.optInt("version", 0)
        if (version !in 1..VERSION) error("Backup version $version is not supported")

        val settingsJson = root.optJSONObject("settings")
            ?: error("The backup has no settings section")
        val settings = runCatching { AppSettings.fromJson(settingsJson) }
            .getOrElse { error("The backup settings are damaged") }

        val profiles = root.optJSONObject("profiles")
            ?: error("The backup has no profiles section")
        val profileArray = profiles.optJSONArray("profiles")
            ?: error("The backup has no profiles")
        if (profileArray.length() == 0) error("The backup has no profiles")

        val library = root.optJSONObject("library")
            ?: error("The backup has no library section")
        if (library.optJSONObject("profiles") == null) {
            error("The backup has no favorites or watch history")
        }

        val playlists = root.optJSONObject("playlists")
            ?: error("The backup has no playlist section")
        if (playlists.optJSONArray("sources") == null) {
            error("The backup has no playlist list")
        }

        val livePrefs = root.optJSONObject("livePrefs") ?: JSONObject()
        val liveContinue = root.optJSONObject("liveContinue")
            ?.takeIf { it.optString("channelId").isNotBlank() }
        val kidsApproved = root.optJSONArray("kidsApproved")?.let { array ->
            (0 until array.length())
                .mapNotNull { index -> array.optString(index).takeIf { it.isNotBlank() } }
                .toSet()
        }.orEmpty()

        return Document(
            settings = settings,
            profiles = profiles,
            library = library,
            playlists = playlists,
            livePrefs = livePrefs,
            liveContinue = liveContinue,
            kidsApproved = kidsApproved,
            summary = summarize(settings, profiles, library, playlists, liveContinue)
        )
    }

    private fun summarize(
        settings: AppSettings,
        profiles: JSONObject,
        library: JSONObject,
        playlists: JSONObject,
        liveContinue: JSONObject?
    ): FullBackupSummary {
        val profileCount = profiles.optJSONArray("profiles")?.length() ?: 0
        val libraryProfiles = library.optJSONObject("profiles")
        var favorites = 0
        var history = 0
        libraryProfiles?.keys()?.forEach { id ->
            val entry = libraryProfiles.optJSONObject(id) ?: return@forEach
            favorites += entry.optJSONArray("favorites")?.length() ?: 0
            history += (entry.optJSONArray("progress")?.length() ?: 0) +
                (entry.optJSONArray("watchedEpisodes")?.length() ?: 0)
        }
        return FullBackupSummary(
            profiles = profileCount,
            favorites = favorites,
            historyEntries = history,
            libraryItems = library.optJSONArray("items")?.length() ?: 0,
            importedLists = library.optJSONArray("sources")?.length() ?: 0,
            playlists = playlists.optJSONArray("sources")?.length() ?: 0,
            addons = settings.addons.size,
            hasLiveContinue = liveContinue != null
        )
    }

    private fun summaryJson(summary: FullBackupSummary): JSONObject = JSONObject().apply {
        put("profiles", summary.profiles)
        put("favorites", summary.favorites)
        put("historyEntries", summary.historyEntries)
        put("libraryItems", summary.libraryItems)
        put("importedLists", summary.importedLists)
        put("playlists", summary.playlists)
        put("addons", summary.addons)
        put("hasLiveContinue", summary.hasLiveContinue)
    }
}
