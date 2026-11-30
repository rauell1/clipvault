package com.clipvault.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One completed (or failed) download in the local history. */
@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["platform"]),
    ],
)
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    /** Destination URI (content:// on API 29+, file:// on legacy storage). */
    @ColumnInfo(name = "fileUri")
    val fileUri: String,

    @ColumnInfo(name = "displayName")
    val displayName: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "uploader")
    val uploader: String? = null,

    @ColumnInfo(name = "platform")
    val platform: String,

    @ColumnInfo(name = "sourceUrl")
    val sourceUrl: String,

    @ColumnInfo(name = "thumbnailUrl")
    val thumbnailUrl: String? = null,

    @ColumnInfo(name = "kind")
    val kind: String,

    @ColumnInfo(name = "quality")
    val quality: String? = null,

    @ColumnInfo(name = "mimeType")
    val mimeType: String,

    @ColumnInfo(name = "sizeBytes")
    val sizeBytes: Long = 0L,

    @ColumnInfo(name = "durationSeconds")
    val durationSeconds: Int = 0,

    /** Relative path inside its collection, e.g. `Movies/ClipVault`. */
    @ColumnInfo(name = "relativePath")
    val relativePath: String? = null,

    @ColumnInfo(name = "createdAt")
    val createdAt: Long = System.currentTimeMillis(),
)
