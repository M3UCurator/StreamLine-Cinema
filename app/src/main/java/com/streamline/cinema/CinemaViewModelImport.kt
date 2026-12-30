package com.streamline.cinema

import androidx.lifecycle.viewModelScope
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.ImportSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private fun CinemaViewModel.approveNewlyImported(existingKeys: Set<String>) {
    (container.libraryStore.items.value.map { it.key }.toSet() - existingKeys)
        .forEach { container.kidsMode.setApproved(it, true) }
}

/** Approves every title imported from [sourceName] for the Kids library. */
fun CinemaViewModel.approveSourceForKids(sourceName: String) {
    allLibrary.value
        .filter { it.source == sourceName }
        .forEach { kidsMode.setApproved(it.key, true) }
}

fun CinemaViewModel.importUrl(url: String, forKids: Boolean = false) {
    if (_importState.value.phase == ImportPhase.RUNNING) return
    // Fetch, JSON parsing and catalog merging are all CPU/IO heavy; keeping
    // them off the main dispatcher prevents an ANR on large manifests.
    val existingKeys = container.libraryStore.items.value.map { it.key }.toSet()
    viewModelScope.launch(Dispatchers.IO) {
        _importState.value = ImportUiState(ImportPhase.RUNNING, "Starting import…")
        runCatching {
            repository.importUrl(url) { message ->
                _importState.update { it.copy(phase = ImportPhase.RUNNING, message = message) }
            }
        }.onSuccess { result ->
            if (forKids) this@importUrl.approveNewlyImported(existingKeys)
            _importState.update {
                it.copy(
                    phase = ImportPhase.SUCCESS,
                    message = if (forKids) {
                        "${result.sourceName}: ${result.total} titles scanned, ${result.added} new · added to Kids Library"
                    } else {
                        "${result.sourceName}: ${result.total} titles scanned, ${result.added} new"
                    }
                )
            }
        }.onFailure { t ->
            _importState.update {
                it.copy(phase = ImportPhase.ERROR, message = t.message ?: "Import failed")
            }
        }
    }
}

fun CinemaViewModel.importJson(text: String, forKids: Boolean = false) {
    if (_importState.value.phase == ImportPhase.RUNNING) return
    val existingKeys = container.libraryStore.items.value.map { it.key }.toSet()
    viewModelScope.launch(Dispatchers.IO) {
        _importState.value = ImportUiState(ImportPhase.RUNNING, "Parsing JSON manifest…")
        runCatching { repository.importPastedJson(text) }
            .onSuccess { result ->
                if (forKids) this@importJson.approveNewlyImported(existingKeys)
                _importState.update {
                    it.copy(
                        phase = ImportPhase.SUCCESS,
                        message = if (forKids) {
                            "JSON Manifest: ${result.total} titles, ${result.added} new · added to Kids Library"
                        } else {
                            "JSON Manifest: ${result.total} titles, ${result.added} new"
                        }
                    )
                }
            }
            .onFailure { t ->
                _importState.update {
                    it.copy(phase = ImportPhase.ERROR, message = t.message ?: "JSON import failed")
                }
            }
    }
}

fun CinemaViewModel.syncAllSources() {
    if (_importState.value.phase == ImportPhase.RUNNING) return
    viewModelScope.launch(Dispatchers.IO) {
        _importState.value = ImportUiState(ImportPhase.RUNNING, "Syncing sources…")
        runCatching {
            repository.syncAllSources { message ->
                _importState.update { it.copy(phase = ImportPhase.RUNNING, message = message) }
            }
        }.onSuccess { result ->
            _importState.update {
                it.copy(
                    phase = ImportPhase.SUCCESS,
                    message = "Sync complete · ${result.added} new titles" +
                        if (result.failedSources > 0) " · ${result.failedSources} sources failed" else ""
                )
            }
        }.onFailure { t ->
            _importState.update {
                it.copy(phase = ImportPhase.ERROR, message = t.message ?: "Sync failed")
            }
        }
    }
}

fun CinemaViewModel.importItem(item: CatalogItem) {
    if (_quickImport.value.busy) return
    this@importItem.publishQuickImport(
        QuickImportState(key = item.key, busy = true, message = "Importing ${item.title}…")
    )
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val imported = repository.importSingle(item)
            this@importItem.publishQuickImport(
                QuickImportState(
                    key = item.key,
                    busy = false,
                    message = "${imported.title} added to your Cinema Hall",
                    success = true
                )
            )
        } catch (t: CancellationException) {
            throw t
        } catch (t: Throwable) {
            this@importItem.publishQuickImport(
                QuickImportState(
                    key = item.key,
                    busy = false,
                    message = "Import failed: ${t.message ?: "unknown error"}",
                    success = false
                )
            )
        }
    }
}

private fun CinemaViewModel.publishQuickImport(state: QuickImportState) {
    quickImportDismissJob?.cancel()
    _quickImport.value = state
    if (!state.busy && state.message != null) {
        quickImportDismissJob = viewModelScope.launch {
            delay(6_000)
            _quickImport.update { if (it.busy) it else it.copy(message = null) }
        }
    }
}

fun CinemaViewModel.removeFromLibrary(item: CatalogItem) {
    container.libraryStore.remove(item.key)
}

fun CinemaViewModel.importFavorites(items: List<CatalogItem>): Int {
    val added = container.libraryStore.addFavorites(items)
    if (added > 0) sniffFavoriteEpisodes()
    return added
}

fun CinemaViewModel.removeSource(source: ImportSource, deleteItems: Boolean = false): Int =
    container.libraryStore.removeSource(source.id, deleteItems)

