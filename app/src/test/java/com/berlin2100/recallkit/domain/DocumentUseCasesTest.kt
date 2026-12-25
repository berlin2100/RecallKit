package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportError
import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import com.berlin2100.recallkit.domain.repository.DocumentRepository
import com.berlin2100.recallkit.domain.usecase.DeleteDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentFileUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentsUseCase
import com.berlin2100.recallkit.domain.usecase.ImportDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.UpdatePageCountUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateReadingProgressUseCase
import com.berlin2100.recallkit.testing.FakeDocumentRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class DocumentUseCasesTest {

    private lateinit var repository: FakeDocumentRepository
    private lateinit var getDocumentsUseCase: GetDocumentsUseCase
    private lateinit var getDocumentUseCase: GetDocumentUseCase
    private lateinit var getDocumentFileUseCase: GetDocumentFileUseCase
    private lateinit var importDocumentUseCase: ImportDocumentUseCase
    private lateinit var deleteDocumentUseCase: DeleteDocumentUseCase
    private lateinit var updateReadingProgressUseCase: UpdateReadingProgressUseCase
    private lateinit var updatePageCountUseCase: UpdatePageCountUseCase

    @Before
    fun setUp() {
        repository = FakeDocumentRepository()
        getDocumentsUseCase = GetDocumentsUseCase(repository)
        getDocumentUseCase = GetDocumentUseCase(repository)
        getDocumentFileUseCase = GetDocumentFileUseCase(repository)
        importDocumentUseCase = ImportDocumentUseCase(repository)
        deleteDocumentUseCase = DeleteDocumentUseCase(repository)
        updateReadingProgressUseCase = UpdateReadingProgressUseCase(repository)
        updatePageCountUseCase = UpdatePageCountUseCase(repository)
    }

    private fun makeDocument(
        id: Long = 1,
        title: String = "Test",
        pageCount: Int = 0,
        lastPageIndex: Int = 0,
    ): Document = Document(
        id = id,
        title = title,
        storedFileName = "doc-$id.pdf",
        fileSizeBytes = 1024,
        pageCount = pageCount,
        lastPageIndex = lastPageIndex,
        importedAt = 1000 + id,
        lastOpenedAt = if (pageCount > 0) 2000 else null,
    )

    @Test
    fun getDocumentsEmitsRepositoryFlow() = runBlocking {
        repository.setDocuments(listOf(makeDocument(1, "A"), makeDocument(2, "B")))

        val docs = getDocumentsUseCase().first()

        assertEquals(2, docs.size)
        assertEquals("B", docs[0].title)
        assertEquals("A", docs[1].title)
    }

    @Test
    fun getDocumentEmitsNullForInvalidId() = runBlocking {
        val doc = getDocumentUseCase(-1L).first()
        assertNull(doc)
    }

    @Test
    fun getDocumentEmitsNullForZeroId() = runBlocking {
        val doc = getDocumentUseCase(0L).first()
        assertNull(doc)
    }

    @Test
    fun getDocumentEmitsDocumentWhenExists() = runBlocking {
        repository.seed(makeDocument(5, "Existing"))

        val doc = getDocumentUseCase(5L).first()

        assertNotNull(doc)
        assertEquals("Existing", doc!!.title)
    }

    @Test
    fun getDocumentFileReturnsNullForInvalidId() = runBlocking {
        val file = getDocumentFileUseCase(-1L)
        assertNull(file)
    }

    @Test
    fun getDocumentFileReturnsNullForZeroId() = runBlocking {
        val file = getDocumentFileUseCase(0L)
        assertNull(file)
    }

    @Test
    fun getDocumentFileReturnsFileWhenExists() = runBlocking {
        repository.seed(makeDocument(1, "Test"))

        val file = getDocumentFileUseCase(1L)

        assertNotNull(file)
        assertEquals("/fake/doc-1.pdf", file!!.absolutePath)
    }

    @Test
    fun importDocumentDelegatesToRepository() = runBlocking {
        val source = DocumentImportSource("test.pdf", "application/pdf", { null })

        val result = importDocumentUseCase(source)

        assertTrue(result is DocumentImportResult.Success)
        assertEquals(1, repository.importedSources.size)
    }

    @Test
    fun importDocumentReturnsDuplicate() = runBlocking {
        val source = DocumentImportSource("Duplicate.pdf", "application/pdf", { null })
        importDocumentUseCase(source)

        val result = importDocumentUseCase(source)

        assertTrue(result is DocumentImportResult.Duplicate)
    }

    @Test
    fun importDocumentReturnsFailure() = runBlocking {
        repository.importFailureError = DocumentImportError.STORAGE_FAILURE
        val source = DocumentImportSource("test.pdf", "application/pdf", { null })

        val result = importDocumentUseCase(source)

        assertTrue(result is DocumentImportResult.Failure)
        assertEquals(
            DocumentImportError.STORAGE_FAILURE,
            (result as DocumentImportResult.Failure).error,
        )
    }

    @Test
    fun deleteDocumentDelegatesToRepository() = runBlocking {
        deleteDocumentUseCase(1L)

        assertEquals(listOf(1L), repository.deletedDocumentIds)
    }

    @Test
    fun deleteDocumentThrowsOnInvalidId() = runBlocking {
        try {
            deleteDocumentUseCase(0L)
            fail("Expected ValidationException")
        } catch (e: ValidationException) {
            assertEquals(ValidationError.INVALID_DOCUMENT_ID, e.error)
        }
    }

    @Test
    fun deleteDocumentThrowsOnNegativeId() = runBlocking {
        try {
            deleteDocumentUseCase(-1L)
            fail("Expected ValidationException")
        } catch (e: ValidationException) {
            assertEquals(ValidationError.INVALID_DOCUMENT_ID, e.error)
        }
    }

    @Test
    fun updateReadingProgressDelegatesToRepository() = runBlocking {
        updateReadingProgressUseCase(1L, 3)

        assertEquals(listOf(1L to 3), repository.progressUpdates)
    }

    @Test
    fun updateReadingProgressThrowsOnInvalidId() = runBlocking {
        try {
            updateReadingProgressUseCase(0L, 0)
            fail("Expected ValidationException")
        } catch (e: ValidationException) {
            assertEquals(ValidationError.INVALID_DOCUMENT_ID, e.error)
        }
    }

    @Test
    fun updateReadingProgressThrowsOnNegativePageIndex() = runBlocking {
        try {
            updateReadingProgressUseCase(1L, -1)
            fail("Expected ValidationException")
        } catch (e: ValidationException) {
            assertEquals(ValidationError.INVALID_PAGE_INDEX, e.error)
        }
    }

    @Test
    fun updatePageCountDelegatesToRepository() = runBlocking {
        updatePageCountUseCase(1L, 10)

        assertEquals(listOf(1L to 10), repository.pageCountUpdates)
    }

    @Test
    fun updatePageCountThrowsOnInvalidId() = runBlocking {
        try {
            updatePageCountUseCase(0L, 1)
            fail("Expected ValidationException")
        } catch (e: ValidationException) {
            assertEquals(ValidationError.INVALID_DOCUMENT_ID, e.error)
        }
    }

    @Test
    fun updatePageCountThrowsOnNonPositivePageCount() = runBlocking {
        try {
            updatePageCountUseCase(1L, 0)
            fail("Expected ValidationException")
        } catch (e: ValidationException) {
            assertEquals(ValidationError.INVALID_PAGE_COUNT, e.error)
        }
        try {
            updatePageCountUseCase(1L, -1)
            fail("Expected ValidationException")
        } catch (e: ValidationException) {
            assertEquals(ValidationError.INVALID_PAGE_COUNT, e.error)
        }
    }
}