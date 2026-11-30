package com.clipvault.app.data.db

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Thin repository around [DownloadDao] so the ViewModels never touch Room directly. */
class DownloadHistoryRepository(private val database: AppDatabase) {

    private val dao: DownloadDao = database.downloadDao()

    fun observeAll(): Flow<List<DownloadEntity>> = dao.observeAll()

    fun observeRecent(limit: Int = 6): Flow<List<DownloadEntity>> = dao.observeRecent(limit)

    fun observeByPlatform(platform: String): Flow<List<DownloadEntity>> = dao.observeByPlatform(platform)

    suspend fun insert(entity: DownloadEntity): Long = dao.insert(entity)

    suspend fun update(id: Long, transform: (DownloadEntity) -> DownloadEntity) {
        database.withTransaction {
            val current = dao.findById(id) ?: return@withTransaction
            dao.insert(transform(current))
        }
    }

    suspend fun delete(entity: DownloadEntity) = dao.delete(entity)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clear() = dao.deleteAll()

    suspend fun isKnownSource(sourceUrl: String): Boolean = dao.findBySourceUrl(sourceUrl) != null

    suspend fun stats(): HistoryStats = HistoryStats(
        count = dao.count(),
        totalBytes = dao.totalBytes(),
    )

    fun observeStats(): Flow<HistoryStats> =
        observeAll().map { entries ->
            HistoryStats(
                count = entries.size,
                totalBytes = entries.sumOf { it.sizeBytes },
            )
        }

    data class HistoryStats(val count: Int, val totalBytes: Long)

    companion object {
        fun of(context: android.content.Context): DownloadHistoryRepository =
            DownloadHistoryRepository(AppDatabase.get(context))
    }
}
