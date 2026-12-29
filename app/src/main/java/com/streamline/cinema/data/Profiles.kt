package com.streamline.cinema.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Rating ceiling for one profile. Unknown certifications stay visible. */
enum class MaturityLevel(val label: String, val detail: String, val maxRank: Int) {
    KIDS("Kids", "G, PG and TV-Y / TV-G", 0),
    TEEN("Teen", "Up to PG-13 and TV-14", 1),
    ADULT("Adult", "Everything allowed by app settings", 2);

    companion object {
        fun from(raw: String?): MaturityLevel = entries.firstOrNull { it.name == raw } ?: ADULT
    }
}

private fun certificationRank(certification: String?): Int? {
    val cert = certification?.trim()?.uppercase() ?: return null
    return when (cert) {
        "G", "TV-G", "TV-Y", "TV-Y7", "U", "U/A", "APPROVED", "ALL", "0" -> 0
        "PG", "TV-PG", "6", "7", "6+", "7+", "U/A 7+", "U/A 13+" -> 0
        "PG-13", "TV-14", "12", "12A", "13", "14", "15", "T" -> 1
        "R", "TV-MA", "M", "MA 15+", "16", "17", "18", "18+", "NC-17", "A", "X" -> 2
        else -> null
    }
}

fun CatalogItem.allowedFor(level: MaturityLevel): Boolean {
    if (level == MaturityLevel.ADULT) return true
    // Discover rows rarely carry ratings; those titles stay available rather
    // than blanking the kids shelf. Only a known higher rating is filtered.
    val rank = certificationRank(certification) ?: return true
    return rank <= level.maxRank
}

/**
 * Library visibility. The parent-approved set is the Kids library: Kids
 * profiles see exactly those keys, and adult profiles keep the rest of the
 * catalog. A title approved for Kids therefore never shows up in an adult
 * library, its favorites or its local discovery rails.
 */
fun CatalogItem.visibleTo(profile: CinemaProfile, approved: Set<String>): Boolean =
    if (profile.isKids) key in approved else key !in approved && allowedFor(profile.maturity)

enum class AudioLanguage(val label: String, val code: String) {
    AUTO("Automatic", ""),
    ENGLISH("English", "en"),
    SPANISH("Spanish", "es"),
    FRENCH("French", "fr"),
    GERMAN("German", "de"),
    HINDI("Hindi", "hi"),
    NEPALI("Nepali", "ne"),
    JAPANESE("Japanese", "ja"),
    KOREAN("Korean", "ko"),
    PORTUGUESE("Portuguese", "pt"),
    ARABIC("Arabic", "ar"),
    RUSSIAN("Russian", "ru");

    companion object {
        fun from(code: String?): AudioLanguage = entries.firstOrNull { it.code == code } ?: AUTO
    }
}

enum class SubtitleLanguageOption(val label: String, val code: String) {
    DEVICE("Device language", "device"),
    OFF("Off", "off"),
    MATCH_AUDIO("Match audio", "auto"),
    ENGLISH("English", "en"),
    SPANISH("Spanish", "es"),
    FRENCH("French", "fr"),
    GERMAN("German", "de"),
    HINDI("Hindi", "hi"),
    NEPALI("Nepali", "ne"),
    JAPANESE("Japanese", "ja"),
    KOREAN("Korean", "ko"),
    PORTUGUESE("Portuguese", "pt"),
    ARABIC("Arabic", "ar"),
    RUSSIAN("Russian", "ru");

    companion object {
        fun from(code: String?): SubtitleLanguageOption =
            entries.firstOrNull { it.code == code } ?: DEVICE
    }
}

/** Number of avatar drawables in `res/drawable-nodpi`; persisted as avatarIndex. */
const val PROFILE_AVATAR_COUNT = 15

data class CinemaProfile(
    val id: String,
    val name: String,
    val maturity: MaturityLevel = MaturityLevel.ADULT,
    val avatarIndex: Int = 0,
    val audioLanguage: String = "",
    val subtitleLanguage: String = SubtitleLanguageOption.DEVICE.code,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isKids: Boolean get() = maturity == MaturityLevel.KIDS

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("maturity", maturity.name)
        put("avatarIndex", avatarIndex)
        put("audioLanguage", audioLanguage)
        put("subtitleLanguage", subtitleLanguage)
        put("createdAt", createdAt)
    }

    companion object {
        const val DEFAULT_ID = "default"

        fun fromJson(o: JSONObject): CinemaProfile = CinemaProfile(
            id = o.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
            name = o.optString("name").takeIf { it.isNotBlank() } ?: "Profile",
            maturity = MaturityLevel.from(o.stringOrNull("maturity")),
            // Profiles stored before the photo avatars carry only a colour
            // index; map it onto an avatar so a household keeps distinct faces.
            avatarIndex = o.optInt("avatarIndex", o.optInt("colorIndex", 0))
                .coerceIn(0, PROFILE_AVATAR_COUNT - 1),
            audioLanguage = o.optString("audioLanguage"),
            // Profiles saved before device-language auto-selection existed stored
            // a blank value (the old default). Treat it as the new automatic
            // default; an explicit "off" keeps captions off.
            subtitleLanguage = o.optString("subtitleLanguage").trim()
                .takeIf { it.isNotEmpty() } ?: SubtitleLanguageOption.DEVICE.code,
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )

        fun default(): CinemaProfile = CinemaProfile(
            id = DEFAULT_ID,
            name = "You",
            maturity = MaturityLevel.ADULT
        )
    }
}

/**
 * One profile list shared by the whole device. Favorites, watch progress and
 * watched-episode marks live in [LibraryStore] keyed by profile id; the catalog
 * itself stays shared.
 */
class ProfileStore(context: Context) {

    private val prefs = context.getSharedPreferences("streamline_profiles", Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow<List<CinemaProfile>>(emptyList())
    val profiles: StateFlow<List<CinemaProfile>> = _profiles.asStateFlow()

    private val _active = MutableStateFlow(CinemaProfile.default())
    val active: StateFlow<CinemaProfile> = _active.asStateFlow()

    private var activeId: String = CinemaProfile.DEFAULT_ID

    init {
        load()
    }

    private fun load() {
        val stored = runCatching {
            prefs.getString(KEY_PROFILES, null)?.let(::JSONArray)
        }.getOrNull()
        val loaded = stored?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { runCatching { CinemaProfile.fromJson(it) }.getOrNull() }
            }
        }.orEmpty()
        val profiles = loaded.ifEmpty { listOf(CinemaProfile.default()) }
        _profiles.value = profiles
        activeId = prefs.getString(KEY_ACTIVE, null)
            ?.takeIf { id -> profiles.any { it.id == id } }
            ?: profiles.first().id
        _active.value = profiles.first { it.id == activeId }
        if (loaded.isEmpty()) persist()
    }

    fun profile(id: String?): CinemaProfile? =
        id?.let { wanted -> _profiles.value.firstOrNull { it.id == wanted } }

    fun select(id: String): CinemaProfile? {
        val target = _profiles.value.firstOrNull { it.id == id } ?: return null
        if (target.id != activeId) {
            activeId = target.id
            _active.value = target
            persist()
        }
        return target
    }

    /** Adds a new profile, or replaces the existing row with the same id. */
    fun upsert(profile: CinemaProfile): CinemaProfile {
        val clean = profile.copy(
            name = profile.name.trim().take(24).ifBlank { "Profile" },
            avatarIndex = profile.avatarIndex.coerceIn(0, PROFILE_AVATAR_COUNT - 1)
        )
        val existing = _profiles.value.indexOfFirst { it.id == clean.id }
        _profiles.value = if (existing >= 0) {
            _profiles.value.toMutableList().also { it[existing] = clean }
        } else {
            _profiles.value + clean
        }
        if (activeId == clean.id) _active.value = clean
        persist()
        return clean
    }

    fun add(
        name: String,
        maturity: MaturityLevel,
        avatarIndex: Int = nextAvatarIndex()
    ): CinemaProfile = upsert(
        CinemaProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            maturity = maturity,
            avatarIndex = avatarIndex
        )
    )

    /** Lowest unused avatar, so a new profile never repeats an existing face. */
    private fun nextAvatarIndex(): Int {
        val used = _profiles.value.mapTo(HashSet()) { it.avatarIndex }
        return (0 until PROFILE_AVATAR_COUNT).firstOrNull { it !in used }
            ?: _profiles.value.size % PROFILE_AVATAR_COUNT
    }

    /** Removes a profile; the last remaining profile is never deleted. */
    fun remove(id: String): Boolean {
        if (_profiles.value.size <= 1) return false
        val remaining = _profiles.value.filterNot { it.id == id }
        if (remaining.size == _profiles.value.size) return false
        _profiles.value = remaining
        if (activeId == id) {
            activeId = remaining.first().id
            _active.value = remaining.first()
        }
        persist()
        return true
    }

    fun backupJson(): JSONObject = JSONObject().apply {
        put("activeProfile", activeId)
        put("profiles", JSONArray(_profiles.value.map { it.toJson() }))
    }

    /** Replaces all profiles and the active profile from a full backup. */
    fun restoreBackup(root: JSONObject): Int {
        val array = root.optJSONArray("profiles")
            ?: error("The backup profiles are damaged")
        val loaded = (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { runCatching { CinemaProfile.fromJson(it) }.getOrNull() }
        }.distinctBy { it.id }
        if (loaded.isEmpty()) error("The backup has no valid profiles")
        _profiles.value = loaded
        activeId = root.optString("activeProfile")
            .takeIf { id -> loaded.any { it.id == id } }
            ?: loaded.first().id
        _active.value = loaded.first { it.id == activeId }
        persist()
        return loaded.size
    }

    private fun persist() {
        runCatching {
            val root = JSONArray(_profiles.value.map { it.toJson() })
            prefs.edit()
                .putString(KEY_PROFILES, root.toString())
                .putString(KEY_ACTIVE, activeId)
                .apply()
        }
    }

    companion object {
        private const val KEY_PROFILES = "profiles"
        private const val KEY_ACTIVE = "activeProfile"
    }
}
