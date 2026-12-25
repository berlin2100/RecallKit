package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.DocumentDao
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.data.document.DocumentFileStore
import com.berlin2100.recallkit.data.document.DocumentStoreRejection
import com.berlin2100.recallkit.data.document.DocumentStoreResult
import com.berlin2100.recallkit.data.mapper.toDomain
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportError
import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import com.berlin2100.recallkit.domain.repository.DocumentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Coordinates document metadata in Room with managed PDF files in internal
 * storage. Streaming file work runs on [ioDispatcher]; database work stays in
 * Room's normal suspend/Flow paths.
 */
class DocumentRepositoryImpl(
    private val documentDao: DocumentDao,
    private val fileStore: DocumentFileStore,
    private val timeProvider: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DocumentRepository {

    override fun observeDocuments(): Flow<List<Document>> =
        documentDao.observeDocuments()
            .map { entities -> entities.map { it.toDomain() } }
            .mapDatabaseErrors("observe documents")

    override fun observeDocument(documentId: Long): Flow<Document?> =
        documentDao.observeDocument(documentId)
            .map { entity -> entity?.toDomain() }
            .mapDatabaseErrors("observe document")

    override suspend fun getDocument(documentId: Long): Document? =
        dbCall("get document") {
            documentDao.getDocument(documentId)?.toDomain()
        }

    override suspend fun importDocument(source: DocumentImportSource): DocumentImportResult {
        if (!isSupportedMimeType(source.mimeType)) {
            return DocumentImportResult.Failure(DocumentImportError.UNSUPPORTED_TYPE)
        }
        val stored = when (
            val result = withContext(ioDispatcher) {
                fileStore.store(source.openInputStream)
            }
        ) {
            is DocumentStoreResult.Rejected ->
                return DocumentImportResult.Failure(result.reason.toImportError())
            is DocumentStoreResult.Stored -> result
        }

        try {
            val existing = dbCall("find duplicate document") {
                documentDao.getDocumentBySha256(stored.sha256)
            }
            if (existing != null) {
                withContext(ioDispatcher) { fileStore.delete(stored.storedFileName) }
                return DocumentImportResult.Duplicate(existing.toDomain())
            }

            val importedAt = timeProvider()
            val document = dbCall("import document") {
                val entity = DocumentEntity(
                    title = deriveTitle(source.displayName),
                    storedFileName = stored.storedFileName,
                    sha256 = stored.sha256,
                    fileSizeBytes = stored.sizeBytes,
                    pageCount = 0,
                    lastPageIndex = 0,
                    importedAt = importedAt,
                    lastOpenedAt = null,
                )
                val id = documentDao.insert(entity)
                entity.copy(id = id).toDomain()
            }
            return DocumentImportResult.Success(document)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            withContext(NonCancellable + ioDispatcher) {
                fileStore.delete(stored.storedFileName)
            }
            if (e is DataAccessException) {
                val existing = runCatching {
                    documentDao.getDocumentBySha256(stored.sha256)
                }.getOrNull()
                if (existing != null) {
                    return DocumentImportResult.Duplicate(existing.toDomain())
                }
                throw e
            }
            throw DataAccessException("Failed to import document", e)
        }
    }

    override suspend fun deleteDocument(documentId: Long) {
        dbCall("delete document") {
            val existing = documentDao.getDocument(documentId) ?: return@dbCall
            val deleted = withContext(ioDispatcher) {
                fileStore.delete(existing.storedFileName)
            }
            if (!deleted) {
                throw DataAccessException(
                    "Failed to delete managed PDF for document $documentId",
                )
            }
            documentDao.deleteById(documentId)
            Unit
        }
    }

    override suspend fun updateReadingProgress(documentId: Long, pageIndex: Int) {
        if (documentId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DOCUMENT_ID)
        }
        if (pageIndex < 0) {
            throw ValidationException(ValidationError.INVALID_PAGE_INDEX)
        }
        dbCall("update reading progress") {
            val existing = documentDao.getDocument(documentId)
                ?: throw NotFoundException("Document $documentId was not found")
            val clampedIndex = if (existing.pageCount > 0) {
                pageIndex.coerceIn(0, existing.pageCount - 1)
            } else {
                pageIndex
            }
            val updatedRows = documentDao.updateReadingProgress(
                documentId = documentId,
                pageIndex = clampedIndex,
                openedAt = timeProvider(),
            )
            if (updatedRows == 0) {
                throw NotFoundException("Document $documentId was not found")
            }
        }
    }

    override suspend fun updatePageCount(documentId: Long, pageCount: Int) {
        if (documentId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DOCUMENT_ID)
        }
        if (pageCount <= 0) {
            throw ValidationException(ValidationError.INVALID_PAGE_COUNT)
        }
        dbCall("update page count") {
            val updatedRows = documentDao.updatePageCount(documentId, pageCount)
            if (updatedRows == 0) {
                throw NotFoundException("Document $documentId was not found")
            }
            Unit
        }
    }

    override suspend fun getDocumentFile(documentId: Long): File? =
        dbCall("get document file") {
            val existing = documentDao.getDocument(documentId) ?: return@dbCall null
            withContext(ioDispatcher) {
                fileStore.resolve(existing.storedFileName)?.takeIf { it.isFile && it.canRead() }
            }
        }

    private fun DocumentStoreRejection.toImportError(): DocumentImportError =
        when (this) {
            DocumentStoreRejection.EMPTY -> DocumentImportError.EMPTY_FILE
            DocumentStoreRejection.INVALID_PDF -> DocumentImportError.INVALID_PDF
            DocumentStoreRejection.TOO_LARGE -> DocumentImportError.FILE_TOO_LARGE
            DocumentStoreRejection.UNREADABLE -> DocumentImportError.UNREADABLE
            DocumentStoreRejection.STORAGE_FAILURE -> DocumentImportError.STORAGE_FAILURE
        }

    private fun isSupportedMimeType(mimeType: String?): Boolean {
        val normalized = mimeType
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        return normalized.isEmpty() ||
            normalized == "application/pdf" ||
            normalized == "application/x-pdf"
    }

    private fun deriveTitle(displayName: String?): String {
        val cleaned = displayName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()
        val withoutExtension = if (cleaned.endsWith(".pdf", ignoreCase = true)) {
            cleaned.dropLast(4)
        } else {
            cleaned
        }
        return withoutExtension.trim().take(MAX_TITLE_LENGTH).trim().ifEmpty { "Untitled PDF" }
    }

    private companion object {
        const val MAX_TITLE_LENGTH = 120
    }
}
