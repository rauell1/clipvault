package com.clipvault.app.service

import com.clipvault.app.data.model.DownloadRequest
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.model.Platform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide download state.
 *
 * The foreground service owns it; Compose screens collect it. Because the
 * service and the UI live in the same process this needs no IPC, and it keeps
 * the UI perfectly in sync with the notification.
 */
object ActiveDownloads {

    enum class Stage { QUEUED, DOWNLOADING, PROCESSING, SAVING, COMPLETED, FAILED, CANCELLED }

    data class Item(
        val id: String,
        val request: DownloadRequest,
        val title: String,
        val platform: Platform,
        val kind: MediaKind,
        val progress: Int = 0,
        val etaSeconds: Long = -1L,
        val stage: Stage = Stage.QUEUED,
        val message: String? = null,
        val savedUri: String? = null,
        val savedName: String? = null,
        val savedSizeBytes: Long = 0L,
    ) {
        val isActive: Boolean
            get() = stage == Stage.QUEUED || stage == Stage.DOWNLOADING ||
                stage == Stage.PROCESSING || stage == Stage.SAVING

        val isTerminal: Boolean get() = !isActive
    }

    private val _items = MutableStateFlow<Map<String, Item>>(emptyMap())
    val items: StateFlow<Map<String, Item>> = _items.asStateFlow()

    /** Most recently touched item, for the download screen banner. */
    private val _latestId = MutableStateFlow<String?>(null)
    val latestId: StateFlow<String?> = _latestId.asStateFlow()

    fun start(item: Item) {
        _items.update { it + (item.id to item) }
        _latestId.value = item.id
    }

    fun update(id: String, transform: (Item) -> Item) {
        _items.update { current ->
            val existing = current[id] ?: return@update current
            current + (id to transform(existing))
        }
        _latestId.value = id
    }

    fun finish(id: String, transform: (Item) -> Item) {
        update(id, transform)
    }

    fun remove(id: String) {
        _items.update { it - id }
        if (_latestId.value == id) {
            _latestId.value = _items.value.keys.lastOrNull()
        }
    }

    fun clearFinished() {
        _items.update { map -> map.filterValues { it.isActive } }
    }

    /** Marks every in-flight item cancelled. The caller stops the service. */
    fun cancelAll() {
        _items.update { map ->
            map.mapValues { (_, item) ->
                if (item.isActive) {
                    item.copy(stage = Stage.CANCELLED, message = "Cancelled")
                } else {
                    item
                }
            }
        }
    }

    fun activeCount(): Int = _items.value.values.count { it.isActive }

    fun latest(): Item? = _latestId.value?.let { _items.value[it] }
}
