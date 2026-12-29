package com.streamline.cinema.data

/** Small helpers for addon catalog filter maps. */
object AddonFilters {
    fun update(current: Map<String, String>, key: String, value: String): Map<String, String> {
        val next = current.toMutableMap()
        if (value.isBlank()) next.remove(key) else next[key] = value
        return next
    }

    fun supported(extras: Map<String, String>, advertised: Set<String>): Map<String, String> =
        extras.filterKeys { it in advertised }

    /** True when a title's genre names match the selected browse genre for its type. */
    fun genreMatches(genres: Collection<String>, selected: String, type: MediaType): Boolean {
        if (selected.isBlank()) return true
        val browse = BROWSE_GENRES.firstOrNull { it.name.equals(selected, ignoreCase = true) }
        val names = (browse?.localNames(type) ?: emptySet()) + selected
        return genres.any { genre -> names.any { it.equals(genre, ignoreCase = true) } }
    }

    /** True when a title's release year matches the selected year, or no year is selected. */
    fun yearMatches(year: String?, selected: String): Boolean {
        if (selected.isBlank()) return true
        return year?.take(4) == selected
    }

    fun streamAddons(addons: List<AddonSource>, manifests: Map<AddonSource, AddonManifest?>): List<AddonSource> =
        addons.filter { manifests[it]?.supportsStreams ?: true }

    fun subtitleAddons(addons: List<AddonSource>, manifests: Map<AddonSource, AddonManifest?>): List<AddonSource> =
        addons.filter { manifests[it]?.supportsSubtitles ?: true }
}