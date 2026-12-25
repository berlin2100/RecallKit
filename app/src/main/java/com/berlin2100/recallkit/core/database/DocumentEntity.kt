package com.berlin2100.recallkit.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table for imported PDF documents.
 *
 * The binary PDF file itself lives in app-managed internal storage; this entity
 * stores only metadata and reading progress. [storedFileName] is a relative
 * file name inside the managed documents directory, and [sha256] is unique so
 * the same PDF content cannot be imported twice. [pageCount] is `0` until the
 * document has been opened by the reader.
 */
@Entity(
    tableName = "documents",
    indices = [
        Index(value = ["sha256"], unique = true),
        Index(value = ["storedFileName"], unique = true),
        Index(value = ["importedAt"]),
    ],
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val storedFileName: String,
    val sha256: String,
    val fileSizeBytes: Long,
    val pageCount: Int = 0,
    val lastPageIndex: Int = 0,
    val importedAt: Long,
    val lastOpenedAt: Long? = null,
)
