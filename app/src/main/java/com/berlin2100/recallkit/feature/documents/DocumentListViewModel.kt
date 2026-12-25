package com.berlin2100.recallkit.feature.documents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportError
import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import com.berlin2100.recallkit.domain.usecase.DeleteDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentsUseCase
import com.berlin2100.recallkit.domain.usecase.ImportDocumentUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DocumentListNotice {
    data class Imported(val title: String) : DocumentListNotice
    data class Duplicate(val title: String) : DocumentListNotice
    data class ImportFailed(val error: DocumentImportError) : DocumentListNotice
    data object DeleteFailed : DocumentListNotice
}

data class DocumentListUiState(
    val isLoading: Boolean = true,
    val documents: List<Document> = emptyList(),
    val loadFailed: Boolean = false,
    val isImporting: Boolean = false,
    val notice: DocumentListNotice? = null,
    val documentPendingDeletion: Document? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentListViewModel(
    private val getDocumentsUseCase: GetDocumentsUseCase,
    private val importDocumentUseCase: ImportDocumentUseCase,
    private val deleteDocumentUseCase: DeleteDocumentUseCase,
) : ViewModel() {

    private data class ScreenState(
        val isImporting: Boolean = false,
        val notice: DocumentListNotice? = null,
        val documentPendingDeletion: Document? = null,
    )

    private sealed interface DocumentsLoad {
        data object Loading : DocumentsLoad
        data class Success(val documents: List<Document>) : DocumentsLoad
        data object Error : DocumentsLoad
    }

    private val screenState = MutableStateFlow(ScreenState())
    private val retryTrigger = MutableStateFlow(0)

    private val documentsLoad: Flow<DocumentsLoad> = retryTrigger.flatMapLatest {
        getDocumentsUseCase()
            .map<List<Document>, DocumentsLoad> { DocumentsLoad.Success(it) }
            .onStart { emit(DocumentsLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DocumentsLoad.Error)
            }
    }

    val uiState: StateFlow<DocumentListUiState> = combine(documentsLoad, screenState) { load, screen ->
        DocumentListUiState(
            isLoading = load is DocumentsLoad.Loading,
            documents = (load as? DocumentsLoad.Success)?.documents.orEmpty(),
            loadFailed = load is DocumentsLoad.Error,
            isImporting = screen.isImporting,
            notice = screen.notice,
            documentPendingDeletion = screen.documentPendingDeletion,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DocumentListUiState(isLoading = true),
    )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onImportDocument(source: DocumentImportSource) {
        if (screenState.value.isImporting) return
        screenState.update { it.copy(isImporting = true, notice = null) }
        viewModelScope.launch {
            val notice = try {
                when (val result = importDocumentUseCase(source)) {
                    is DocumentImportResult.Success ->
                        DocumentListNotice.Imported(result.document.title)
                    is DocumentImportResult.Duplicate ->
                        DocumentListNotice.Duplicate(result.existingDocument.title)
                    is DocumentImportResult.Failure ->
                        DocumentListNotice.ImportFailed(result.error)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                DocumentListNotice.ImportFailed(DocumentImportError.STORAGE_FAILURE)
            }
            screenState.update { it.copy(isImporting = false, notice = notice) }
        }
    }

    fun onDeleteRequest(document: Document) {
        screenState.update { it.copy(documentPendingDeletion = document) }
    }

    fun onDismissDelete() {
        screenState.update { it.copy(documentPendingDeletion = null) }
    }

    fun onConfirmDelete() {
        val target = screenState.value.documentPendingDeletion ?: return
        screenState.update { it.copy(documentPendingDeletion = null) }
        viewModelScope.launch {
            try {
                deleteDocumentUseCase(target.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                screenState.update { it.copy(notice = DocumentListNotice.DeleteFailed) }
            }
        }
    }

    fun onNoticeShown() {
        screenState.update { it.copy(notice = null) }
    }
}
