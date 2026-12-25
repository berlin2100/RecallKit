package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * Boundary between document metadata (persisted in Room) and the managed PDF
 * files stored separately in internal app storage.
 */
interface DocumentRepository {

    /** Observes every document, most recently imported first. */
    fun observeDocuments(): Flow<List<Document>>

    /** Observes a single document, emitting `null` when it does not exist. */
    fun observeDocument(documentId: Long): Flow<Document?>

    /** Loads a single document snapshot, or `null` when missing. */
    suspend fun getDocument(documentId: Long): Document?

    /**
     * Streams, validates, and stores a PDF, then persists its metadata.
     * Duplicate content is reported without creating a second file or row.
     */
    suspend fun importDocument(source: DocumentImportSource): DocumentImportResult

    /** Deletes the metadata row and its managed PDF file safely. */
    suspend fun deleteDocument(documentId: Long)

    /** Persists the zero-based last read page and updates the last-opened time. */
    suspend fun updateReadingProgress(documentId: Long, pageIndex: Int)

    /** Stores the page count determined when the PDF is first opened. */
    suspend fun updatePageCount(documentId: Long, pageCount: Int)

    /** Resolves the managed PDF file for reading, or `null` if missing. */
    suspend fun getDocumentFile(documentId: Long): File?
}
