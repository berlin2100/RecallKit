package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.data.document.DocumentFileStore
import com.berlin2100.recallkit.data.document.DocumentStoreRejection
import com.berlin2100.recallkit.data.document.DocumentStoreResult
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportError
import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import com.berlin2100.recallkit.domain.repository.DocumentRepository
import com.berlin2100.recallkit.testing.FakeDocumentDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** Hand-written fake boundary for the managed file store. */
private class FakeDocumentFileStore : DocumentFileStore {
    var storeResult: DocumentStoreResult = DocumentStoreResult.Stored(
        storedFileName = "document-test.pdf",
        sha256 = "abc123",
        sizeBytes = 1024,
    )
    var deleteResult: Boolean = true
    var resolveResult: File? = null
    var storeFailure: Throwable? = null

    var storeCalls = 0
    val deletedNames = mutableListOf<String>()
    val resolvedNames = mutableListOf<String>()

    override fun store(openStream: () -> InputStream?): DocumentStoreResult {
        storeCalls += 1
        storeFailure?.let { throw it }
        return storeResult
    }

    override fun delete(storedFileName: String): Boolean {
        deletedNames += storedFileName
        return deleteResult
    }

    override fun resolve(storedFileName: String): File? {
        resolvedNames += storedFileName
        return resolveResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentRepositoryImplTest {

    private val dao = FakeDocumentDao()
    private val fileStore = FakeDocumentFileStore()
    private val repository: DocumentRepository = DocumentRepositoryImpl(
        documentDao = dao,
        fileStore = fileStore,
        timeProvider = { 1_000_000L },
        ioDispatcher = Dispatchers.Unconfined,
    )

    private fun entity(
        id: Long = 1,
        title: String = "Test PDF",
        sha256: String = "sha",
        storedFileName: String = "doc.pdf",
        pageCount: Int = 0,
        lastPageIndex: Int = 0,
        lastOpenedAt: Long? = null,
    ): DocumentEntity = DocumentEntity(
        id = id,
        title = title,
        storedFileName = storedFileName,
        sha256 = sha256,
        fileSizeBytes = 100,
        pageCount = pageCount,
        lastPageIndex = lastPageIndex,
        importedAt = 1000,
        lastOpenedAt = lastOpenedAt,
    )

    private fun source(
        displayName: String? = "test.pdf",
        mimeType: String? = "application/pdf",
    ): DocumentImportSource = DocumentImportSource(
        displayName = displayName,
        mimeType = mimeType,
        openInputStream = { ByteArrayInputStream("%PDF-1.4".toByteArray()) },
    )

    @Test
    fun observeDocumentsEmitsMappedDomainModels() = runBlocking {
        dao.seed(entity(id = 1, title = "Test PDF", pageCount = 5, lastPageIndex = 2, lastOpenedAt = 2000))

        val docs = repository.observeDocuments().first()

        assertEquals(1, docs.size)
        val doc = docs[0]
        assertEquals("Test PDF", doc.title)
        assertEquals("doc.pdf", doc.storedFileName)
        assertEquals(100L, doc.fileSizeBytes)
        assertEquals(5, doc.pageCount)
        assertEquals(2, doc.lastPageIndex)
        assertEquals(1000L, doc.importedAt)
        assertEquals(2000L, doc.lastOpenedAt)
    }

    @Test
    fun observeDocumentEmitsNullWhenMissing() = runBlocking {
        assertNull(repository.observeDocument(999L).first())
    }

    @Test
    fun observeDocumentEmitsEntityWhenPresent() = runBlocking {
        dao.seed(entity(id = 1, title = "T"))

        val doc = repository.observeDocument(1L).first()

        assertNotNull(doc)
        assertEquals("T", doc!!.title)
    }

    @Test
    fun getDocumentReturnsNullWhenMissing() = runBlocking {
        assertNull(repository.getDocument(999L))
    }

    // --- import validation ---

    @Test
    fun importDocumentRejectsUnsupportedMimeType() = runBlocking {
        val result = repository.importDocument(source(mimeType = "image/png"))

        assertTrue(result is DocumentImportResult.Failure)
        assertEquals(
            DocumentImportError.UNSUPPORTED_TYPE,
            (result as DocumentImportResult.Failure).error,
        )
        assertEquals(0, fileStore.storeCalls)
    }

    @Test
    fun importDocumentAcceptsNullMimeType() = runBlocking {
        val result = repository.importDocument(source(mimeType = null))
        assertTrue(result is DocumentImportResult.Success)
    }

    @Test
    fun importDocumentAcceptsApplicationXPdf() = runBlocking {
        val result = repository.importDocument(source(mimeType = "application/x-pdf"))
        assertTrue(result is DocumentImportResult.Success)
    }

    @Test
    fun importDocumentAcceptsMimeTypeWithParameters() = runBlocking {
        val result = repository.importDocument(source(mimeType = "application/pdf; charset=binary"))
        assertTrue(result is DocumentImportResult.Success)
    }

    @Test
    fun importDocumentStoresFileAndInsertsMetadata() = runBlocking {
        val result = repository.importDocument(source())

        assertTrue(result is DocumentImportResult.Success)
        val success = result as DocumentImportResult.Success
        assertEquals("test", success.document.title)
        assertEquals(1024L, success.document.fileSizeBytes)
        assertEquals(0, success.document.pageCount)
        assertEquals(1_000_000L, success.document.importedAt)
        assertNull(success.document.lastOpenedAt)
        assertEquals(1, dao.insertCalls)
    }

    @Test
    fun importDocumentDerivesTitleFromDisplayName() = runBlocking {
        val result = repository.importDocument(source(displayName = "My File.PDF"))
        val doc = (result as DocumentImportResult.Success).document
        assertEquals("My File", doc.title)
    }

    @Test
    fun importDocumentFallsBackToDefaultTitle() = runBlocking {
        val result = repository.importDocument(source(displayName = null))
        val doc = (result as DocumentImportResult.Success).document
        assertEquals("Untitled PDF", doc.title)
    }

    @Test
    fun importDocumentTruncatesLongTitle() = runBlocking {
        val longName = "a".repeat(200) + ".pdf"
        val result = repository.importDocument(source(displayName = longName))
        val doc = (result as DocumentImportResult.Success).document
        assertEquals(120, doc.title.length)
    }

    @Test
    fun importDocumentMapsRejections() = runBlocking {
        val cases = listOf(
            DocumentStoreRejection.EMPTY to DocumentImportError.EMPTY_FILE,
            DocumentStoreRejection.INVALID_PDF to DocumentImportError.INVALID_PDF,
            DocumentStoreRejection.TOO_LARGE to DocumentImportError.FILE_TOO_LARGE,
            DocumentStoreRejection.UNREADABLE to DocumentImportError.UNREADABLE,
            DocumentStoreRejection.STORAGE_FAILURE to DocumentImportError.STORAGE_FAILURE,
        )
        cases.forEach { (rejection, expected) ->
            fileStore.storeResult = DocumentStoreResult.Rejected(rejection)
            val result = repository.importDocument(source())
            assertTrue(result is DocumentImportResult.Failure)
            assertEquals(expected, (result as DocumentImportResult.Failure).error)
        }
    }

    @Test
    fun importDocumentDetectsDuplicateBySha256() = runBlocking {
        dao.seed(entity(id = 5, title = "Existing", sha256 = "abc123"))
        fileStore.storeResult = DocumentStoreResult.Stored(
            storedFileName = "document-new.pdf",
            sha256 = "abc123",
            sizeBytes = 1024,
        )

        val result = repository.importDocument(source())

        assertTrue(result is DocumentImportResult.Duplicate)
        assertEquals("Existing", (result as DocumentImportResult.Duplicate).existingDocument.title)
        assertEquals(listOf("document-new.pdf"), fileStore.deletedNames)
        assertEquals(0, dao.insertCalls)
    }

    @Test
    fun importDocumentCleansStoredFileOnDatabaseFailure() = runBlocking {
        dao.insertFailure = IllegalStateException("disk full")

        val error = runCatching { repository.importDocument(source()) }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertEquals(listOf("document-test.pdf"), fileStore.deletedNames)
        assertNull(dao.getDocument(1L))
    }

    // --- delete ---

    @Test
    fun deleteDocumentRemovesFileAndMetadata() = runBlocking {
        dao.seed(entity(id = 1, storedFileName = "doc.pdf"))

        repository.deleteDocument(1L)

        assertEquals(listOf("doc.pdf"), fileStore.deletedNames)
        assertEquals(1, dao.deleteCalls)
        assertNull(dao.getDocument(1L))
    }

    @Test
    fun deleteDocumentIsNoOpWhenMissing() = runBlocking {
        repository.deleteDocument(999L)

        assertTrue(fileStore.deletedNames.isEmpty())
        assertEquals(0, dao.deleteCalls)
    }

    @Test
    fun deleteDocumentThrowsWhenFileDeleteFails() = runBlocking {
        dao.seed(entity(id = 1, storedFileName = "doc.pdf"))
        fileStore.deleteResult = false

        val error = runCatching { repository.deleteDocument(1L) }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertNotNull(dao.getDocument(1L))
    }

    // --- reading progress ---

    @Test
    fun updateReadingProgressUpdatesDao() = runBlocking {
        dao.seed(entity(id = 1, pageCount = 10))

        repository.updateReadingProgress(1L, 3)

        assertEquals(1, dao.updateReadingProgressCalls)
        val updated = dao.getDocument(1L)!!
        assertEquals(3, updated.lastPageIndex)
        assertEquals(1_000_000L, updated.lastOpenedAt)
    }

    @Test
    fun updateReadingProgressClampsToPageCount() = runBlocking {
        dao.seed(entity(id = 1, pageCount = 5))

        repository.updateReadingProgress(1L, 10)

        val updated = dao.getDocument(1L)!!
        assertEquals(4, updated.lastPageIndex)
    }

    @Test
    fun updateReadingProgressThrowsOnInvalidDocumentId() = runBlocking {
        val error = runCatching { repository.updateReadingProgress(0L, 0) }.exceptionOrNull()
        assertTrue(error is ValidationException)
        assertEquals(ValidationError.INVALID_DOCUMENT_ID, (error as ValidationException).error)
    }

    @Test
    fun updateReadingProgressThrowsOnNegativePageIndex() = runBlocking {
        val error = runCatching { repository.updateReadingProgress(1L, -1) }.exceptionOrNull()
        assertTrue(error is ValidationException)
        assertEquals(ValidationError.INVALID_PAGE_INDEX, (error as ValidationException).error)
    }

    @Test
    fun updateReadingProgressThrowsNotFoundForMissingDocument() = runBlocking {
        val error = runCatching { repository.updateReadingProgress(99L, 0) }.exceptionOrNull()
        assertTrue(error is NotFoundException)
    }

    // --- page count ---

    @Test
    fun updatePageCountUpdatesDao() = runBlocking {
        dao.seed(entity(id = 1, pageCount = 0))

        repository.updatePageCount(1L, 12)

        assertEquals(12, dao.getDocument(1L)!!.pageCount)
    }

    @Test
    fun updatePageCountThrowsOnInvalidDocumentId() = runBlocking {
        val error = runCatching { repository.updatePageCount(0L, 1) }.exceptionOrNull()
        assertTrue(error is ValidationException)
        assertEquals(ValidationError.INVALID_DOCUMENT_ID, (error as ValidationException).error)
    }

    @Test
    fun updatePageCountThrowsOnNonPositivePageCount() = runBlocking {
        val error = runCatching { repository.updatePageCount(1L, 0) }.exceptionOrNull()
        assertTrue(error is ValidationException)
        assertEquals(ValidationError.INVALID_PAGE_COUNT, (error as ValidationException).error)
    }

    @Test
    fun updatePageCountThrowsNotFoundForMissingDocument() = runBlocking {
        val error = runCatching { repository.updatePageCount(99L, 3) }.exceptionOrNull()
        assertTrue(error is NotFoundException)
    }

    // --- file resolution ---

    @Test
    fun getDocumentFileReturnsNullWhenMissingDocument() = runBlocking {
        assertNull(repository.getDocumentFile(999L))
    }

    @Test
    fun getDocumentFileReturnsNullWhenStoreCannotResolve() = runBlocking {
        dao.seed(entity(id = 1, storedFileName = "doc.pdf"))
        fileStore.resolveResult = null

        assertNull(repository.getDocumentFile(1L))
    }

    @Test
    fun getDocumentFileResolvesStoredFile() = runBlocking {
        dao.seed(entity(id = 1, storedFileName = "doc.pdf"))
        val fakeFile = File.createTempFile("recallkit-doc", ".pdf").apply { deleteOnExit() }
        fileStore.resolveResult = fakeFile

        val file = repository.getDocumentFile(1L)

        assertEquals(fakeFile, file)
        assertEquals(listOf("doc.pdf"), fileStore.resolvedNames)
    }

    // --- mapping sanity ---

    @Test
    fun documentDomainProgressReflectsState() {
        val unread = Document(
            id = 1, title = "T", storedFileName = "f", fileSizeBytes = 1,
            pageCount = 0, lastPageIndex = 0, importedAt = 1, lastOpenedAt = null,
        )
        assertEquals(0, unread.currentPageNumber)
        assertEquals(0f, unread.progress, 0f)
        assertTrue(!unread.hasStartedReading)

        val reading = unread.copy(pageCount = 10, lastPageIndex = 4, lastOpenedAt = 2)
        assertEquals(5, reading.currentPageNumber)
        assertEquals(0.5f, reading.progress, 0.001f)
    }
}