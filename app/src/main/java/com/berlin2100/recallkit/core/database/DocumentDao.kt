package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query("SELECT * FROM documents ORDER BY importedAt DESC, id ASC")
    fun observeDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :documentId LIMIT 1")
    fun observeDocument(documentId: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :documentId LIMIT 1")
    suspend fun getDocument(documentId: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE sha256 = :sha256 LIMIT 1")
    suspend fun getDocumentBySha256(sha256: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(document: DocumentEntity): Long

    @Query("UPDATE documents SET pageCount = :pageCount WHERE id = :documentId")
    suspend fun updatePageCount(documentId: Long, pageCount: Int): Int

    @Query(
        """
        UPDATE documents
        SET lastPageIndex = :pageIndex, lastOpenedAt = :openedAt
        WHERE id = :documentId
        """,
    )
    suspend fun updateReadingProgress(
        documentId: Long,
        pageIndex: Int,
        openedAt: Long,
    ): Int

    @Query("DELETE FROM documents WHERE id = :documentId")
    suspend fun deleteById(documentId: Long): Int
}
