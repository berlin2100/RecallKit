package com.berlin2100.recallkit.feature.documents

import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportError
import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import com.berlin2100.recallkit.domain.usecase.DeleteDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentsUseCase
import com.berlin2100.recallkit.domain.usecase.ImportDocumentUseCase
import com.berlin2100.recallkit.testing.FakeDocumentRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()

    private fun createViewModel() = DocumentListViewModel(
        getDocumentsUseCase = GetDocumentsUseCase(repository),
        importDocumentUseCase = ImportDocumentUseCase(repository),
        deleteDocumentUseCase = DeleteDocumentUseCase(repository),
    )

    private fun doc(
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

    private fun source(name: String = "new.pdf") =
        DocumentImportSource(name, "application/pdf", { null })

    @Test
    fun loadsDocumentsFromRepository() = runTest(mainDispatcherRule.dispatcher) {
        repository.setDocuments(listOf(doc(1, "Doc A"), doc(2, "Doc B")))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertEquals(2, state.documents.size)
    }

    @Test
    fun loadFailureShowsErrorState() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeFailure = IllegalStateException("db down")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.loadFailed)
        assertTrue(state.documents.isEmpty())
    }

    @Test
    fun onRetryReloadsAfterFailure() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeFailure = IllegalStateException("db down")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        repository.observeFailure = null
        repository.setDocuments(listOf(doc(1, "Recovered")))
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(1, state.documents.size)
        assertEquals("Recovered", state.documents.first().title)
    }

    @Test
    fun importingDocumentShowsSuccessNotice() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onImportDocument(source("new.pdf"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isImporting)
        assertTrue(state.notice is DocumentListNotice.Imported)
        assertEquals(
            "new.pdf",
            (state.notice as DocumentListNotice.Imported).title,
        )
    }

    @Test
    fun importingDuplicateShowsDuplicateNotice() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(doc(1, "Duplicate"))
        // FakeDocumentRepository hashes displayName so same name -> duplicate
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // First import succeeds
        viewModel.onImportDocument(source("Same.pdf"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.notice is DocumentListNotice.Imported)

        viewModel.onNoticeShown()
        advanceUntilIdle()

        // Second import of same name is duplicate
        viewModel.onImportDocument(source("Same.pdf"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.notice is DocumentListNotice.Duplicate)
    }

    @Test
    fun importFailureShowsFailureNoticeWithError() = runTest(mainDispatcherRule.dispatcher) {
        // FakeDocumentRepository returns Success normally; simulate by using a custom
        // repository-less flow is not possible here, so force failure via import throw.
        repository.importFailure = IllegalStateException("io")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onImportDocument(source())
        advanceUntilIdle()

        val notice = viewModel.uiState.value.notice
        assertTrue(notice is DocumentListNotice.ImportFailed)
        assertEquals(
            DocumentImportError.STORAGE_FAILURE,
            (notice as DocumentListNotice.ImportFailed).error,
        )
    }

    @Test
    fun importIgnoresWhenAlreadyImporting() = runTest(mainDispatcherRule.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        repository.importGate = gate
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onImportDocument(source("first.pdf"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isImporting)
        viewModel.onImportDocument(source("second.pdf"))
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.importedSources.size)
        assertEquals("first.pdf", repository.importedSources.first().displayName)
        assertFalse(viewModel.uiState.value.isImporting)
    }

    @Test
    fun deleteRequestShowsConfirmationDialog() = runTest(mainDispatcherRule.dispatcher) {
        val document = doc(1, "To Delete")
        repository.seed(document)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteRequest(document)
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.documentPendingDeletion)
        assertEquals("To Delete", viewModel.uiState.value.documentPendingDeletion!!.title)
    }

    @Test
    fun dismissDeleteHidesConfirmationDialog() = runTest(mainDispatcherRule.dispatcher) {
        val document = doc(1, "To Delete")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteRequest(document)
        advanceUntilIdle()
        viewModel.onDismissDelete()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.documentPendingDeletion)
    }

    @Test
    fun confirmDeleteDeletesDocumentAndHidesDialog() = runTest(mainDispatcherRule.dispatcher) {
        val document = doc(1, "To Delete")
        repository.seed(document)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteRequest(document)
        advanceUntilIdle()
        viewModel.onConfirmDelete()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.documentPendingDeletion)
        assertEquals(listOf(1L), repository.deletedDocumentIds)
        assertTrue(viewModel.uiState.value.documents.isEmpty())
    }

    @Test
    fun confirmDeleteFailureShowsDeleteFailedNotice() = runTest(mainDispatcherRule.dispatcher) {
        val document = doc(1, "To Delete")
        repository.seed(document)
        repository.deleteFailure = IllegalStateException("disk")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteRequest(document)
        advanceUntilIdle()
        viewModel.onConfirmDelete()
        advanceUntilIdle()

        assertEquals(DocumentListNotice.DeleteFailed, viewModel.uiState.value.notice)
    }

    @Test
    fun onNoticeShownClearsNotice() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onImportDocument(source())
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.notice)

        viewModel.onNoticeShown()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.notice)
    }
}