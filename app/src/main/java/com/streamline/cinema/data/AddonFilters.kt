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

    fun streamAddons(addons: List<AddonSource>, manifests: Map<AddonSource, AddonManifest?>): List<AddonSource> =
        addons.filter { manifests[it]?.supportsStreams ?: true }

    fun subtitleAddons(addons: List<AddonSource>, manifests: Map<AddonSource, AddonManifest?>): List<AddonSource> =
        addons.filter { manifests[it]?.supportsSubtitles ?: true }
}