package com.streamline.cinema

import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.EpgGuide
import com.streamline.cinema.data.EpgProgramHit
import com.streamline.cinema.data.GenreSort
import com.streamline.cinema.data.LiveCatalog
import com.streamline.cinema.data.LiveChannel
import com.streamline.cinema.data.MediaType
import com.streamline.cinema.data.SyncTarget

data class GenreRail(val name: String, val items: List<CatalogItem>)

data class HomeFeed(
    val trending: List<CatalogItem> = emptyList(),
    val popularMovies: List<CatalogItem> = emptyList(),
    val popularShows: List<CatalogItem> = emptyList(),
    val top10: List<CatalogItem> = emptyList(),
    val newReleases: List<CatalogItem> = emptyList(),
    val playingToday: List<CatalogItem> = emptyList(),
    val becauseTitle: String? = null,
    val because: List<CatalogItem> = emptyList(),
    val genreRows: List<GenreRail> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

/** Drops every rail entry that a parent has not approved for the Kids profile. */
internal fun HomeFeed.kidsFiltered(approved: Set<String>): HomeFeed {
    fun List<CatalogItem>.keep() = filter { it.key in approved }
    val cleanBecause = because.keep()
    return copy(
        trending = trending.keep(),
        popularMovies = popularMovies.keep(),
        popularShows = popularShows.keep(),
        top10 = top10.keep(),
        newReleases = newReleases.keep(),
        playingToday = playingToday.keep(),
        becauseTitle = becauseTitle.takeIf { cleanBecause.isNotEmpty() },
        because = cleanBecause,
        genreRows = genreRows.mapNotNull { rail ->
            rail.items.keep().takeIf { it.isNotEmpty() }?.let { GenreRail(rail.name, it) }
        }
    )
}

internal fun epgShiftLabel(minutes: Int): String {
    val sign = if (minutes > 0) "+" else "-"
    val total = kotlin.math.abs(minutes)
    val hours = total / 60
    val rest = total % 60
    return when {
        hours == 0 -> "$sign${rest}m"
        rest == 0 -> "$sign${hours}h"
        else -> "$sign${hours}h${rest}m"
    }
}

data class SearchUiState(
    val query: String = "",
    val filter: MediaType? = null,
    val results: List<CatalogItem> = emptyList(),
    /** Matching IPTV channels from every enabled playlist, searched in the same pass. */
    val channels: List<LiveChannel> = emptyList(),
    /** EPG programmes matching the query, currently airing first. */
    val programs: List<EpgProgramHit> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** Non-empty means the Playroom is browsing discover results for these genre chips. */
    val browseGenres: Set<String> = emptySet(),
    val genreSort: GenreSort = GenreSort.NEWEST
)

data class QuickImportState(
    val key: String = "",
    val busy: Boolean = false,
    val message: String? = null,
    val success: Boolean = false
)

data class TmdbTestState(val busy: Boolean = false, val message: String? = null, val success: Boolean = false)

enum class TmdbVerifyStatus { NONE, VERIFYING, OK, FAILED }

data class TmdbVerifyState(
    val status: TmdbVerifyStatus = TmdbVerifyStatus.NONE,
    val message: String? = null
)

data class DnsTestState(val busy: Boolean = false, val message: String? = null, val success: Boolean = false)

data class LiveUiState(
    val catalogs: List<LiveCatalog> = emptyList(),
    val selected: LiveCatalog? = null,
    /** Active selection groups of the catalog (`country-name` → `Nepal`, …). */
    val filters: Map<String, String> = emptyMap(),
    val channels: List<LiveChannel> = emptyList(),
    /** Full playlist of the selected catalog (no IPTV group-title filter); used by the player sidebar. */
    val allChannels: List<LiveChannel> = emptyList(),
    val loading: Boolean = false,
    val resolving: String? = null,
    val message: String? = null
)

data class EpgUiState(
    val guide: EpgGuide = EpgGuide.EMPTY,
    val loading: Boolean = false,
    val message: String? = null,
    val loadedAt: Long = 0L,
    /** Source id → shift detection applied on the last load. */
    val autoShifts: Map<String, Int> = emptyMap(),
    /** Human-readable "guide is +2h off — adjusted" lines for the Live tab. */
    val shiftNotices: List<String> = emptyList(),
    /** Kept/skipped/malformed counts from the last guide parse. */
    val report: String? = null,
    /** True when NOW/NEXT came from the persisted index before the live fetch. */
    val fromCache: Boolean = false
)

enum class ImportPhase { IDLE, RUNNING, SUCCESS, ERROR }

data class ImportUiState(
    val phase: ImportPhase = ImportPhase.IDLE,
    val message: String = "",
    val pendingEnrichment: Int = 0
)

data class SyncUiState(
    val running: Set<SyncTarget> = emptySet(),
    val lastRun: Map<SyncTarget, Long> = emptyMap(),
    val errors: Map<SyncTarget, String> = emptyMap()
)

