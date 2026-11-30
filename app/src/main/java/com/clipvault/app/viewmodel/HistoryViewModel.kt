package com.clipvault.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clipvault.app.data.db.DownloadEntity
import com.clipvault.app.data.db.DownloadHistoryRepository
import com.clipvault.app.data.model.Platform
import com.clipvault.app.engine.MediaSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val entries: List<DownloadEntity> = emptyList(),
    val filter: String? = null, // Platform name or null for "All"
    val query: String = "",
    val totalBytes: Long = 0L,
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean get() = entries.isEmpty() && !isLoading
    val filtered: List<DownloadEntity>
        get() {
            var result = entries
            if (filter != null) result = result.filter { it.platform == filter }
            if (query.isNotBlank()) {
                val needle = query.trim().lowercase()
                result = result.filter {
                    it.title.lowercase().contains(needle) ||
                        it.uploader?.lowercase()?.contains(needle) == true ||
                        it.sourceUrl.lowercase().contains(needle)
                }
            }
            return result
        }
}

class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DownloadHistoryRepository.of(application)
    private val mediaSaver = MediaSaver(application)

    private val _filter = MutableStateFlow<String?>(null)
    private val _query = MutableStateFlow("")
    private val _loading = MutableStateFlow(true)

    val state: StateFlow<HistoryUiState> =
        combine(
            repository.observeAll(),
            _filter,
            _query,
            _loading,
        ) { entries, filter, query, loading ->
            HistoryUiState(
                entries = entries,
                filter = filter,
                query = query,
                totalBytes = entries.sumOf { it.sizeBytes },
                isLoading = loading,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    init {
        // First emission flips the loading flag off.
        viewModelScope.launch {
            repository.observeAll().collect { _ -> _loading.value = false }
        }
    }

    fun setFilter(platform: Platform?) {
        _filter.value = platform?.name
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    fun delete(entry: DownloadEntity) {
        viewModelScope.launch(Dispatchers.IO) { repository.delete(entry) }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) { repository.clear() }
    }

    /** Returns true when the underlying media file was removed as well. */
    fun deleteFileAndEntry(entry: DownloadEntity, removeFile: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (removeFile) runCatching { mediaSaver.delete(entry.fileUri) }
            repository.delete(entry)
        }
    }

    fun platformOf(entry: DownloadEntity): Platform = Platform.fromName(entry.platform)

    fun countsByPlatform(entries: List<DownloadEntity>): Map<Platform, Int> =
        entries.groupingBy { Platform.fromName(it.platform) }.eachCount()

    fun refreshLoading() {
        _loading.update { false }
    }
}
