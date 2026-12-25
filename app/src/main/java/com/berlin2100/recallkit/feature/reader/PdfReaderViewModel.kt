package com.berlin2100.recallkit.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.core.pdf.PdfDocumentRenderer
import com.berlin2100.recallkit.core.pdf.PdfDocumentSession
import com.berlin2100.recallkit.core.pdf.PdfPageImage
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.usecase.GetDocumentFileUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.UpdatePageCountUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateReadingProgressUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PdfReaderError {
    DOCUMENT_NOT_FOUND,
    FILE_NOT_FOUND,
    INVALID_PDF,
    LOAD_FAILED,
}

data class PdfReaderUiState(
    val isLoading: Boolean = true,
    val document: Document? = null,
    val pageCount: Int = 0,
    val currentPageIndex: Int = 0,
    val error: PdfReaderError? = null,
) {
    val currentPageNumber: Int
        get() = if (pageCount > 0) currentPageIndex + 1 else 0

    val canGoPrevious: Boolean
        get() = !isLoading && error == null && pageCount > 0 && currentPageIndex > 0

    val canGoNext: Boolean
        get() = !isLoading && error == null && pageCount > 0 && currentPageIndex < pageCount - 1

    val progress: Float
        get() = if (pageCount > 0) {
            (currentPageIndex + 1).toFloat() / pageCount.toFloat()
        } else {
            0f
        }
}

/**
 * Drives the offline PDF reader. File opening, page rendering, and closing run
 * through [renderer] on [ioDispatcher]; metadata and reading position are
 * persisted through the document use cases.
 */
class PdfReaderViewModel(
    private val documentId: Long,
    private val getDocumentUseCase: GetDocumentUseCase,
    private val getDocumentFileUseCase: GetDocumentFileUseCase,
    private val updateReadingProgressUseCase: UpdateReadingProgressUseCase,
    private val updatePageCountUseCase: UpdatePageCountUseCase,
    private val renderer: PdfDocumentRenderer,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PdfReaderUiState())
    val uiState: StateFlow<PdfReaderUiState> = _uiState.asStateFlow()

    private val sessionLock = Any()
    private var session: PdfDocumentSession? = null
    private var isClosed = false
    private var loadJob: Job? = null
    private var progressJob: Job? = null
    private var loadGeneration = 0

    init {
        load()
    }

    private fun load() {
        loadJob?.cancel()
        progressJob?.cancel()
        closeSession()
        val generation = ++loadGeneration
        _uiState.value = PdfReaderUiState(isLoading = true)
        loadJob = viewModelScope.launch {
            val document = try {
                getDocumentUseCase(documentId).first()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (generation == loadGeneration) {
                    _uiState.value = PdfReaderUiState(
                        isLoading = false,
                        error = PdfReaderError.LOAD_FAILED,
                    )
                }
                return@launch
            }
            if (generation != loadGeneration) return@launch
            if (document == null) {
                _uiState.value = PdfReaderUiState(
                    isLoading = false,
                    error = PdfReaderError.DOCUMENT_NOT_FOUND,
                )
                return@launch
            }

            val file = try {
                getDocumentFileUseCase(documentId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fail(generation, PdfReaderError.LOAD_FAILED, document)
                return@launch
            }
            if (generation != loadGeneration) return@launch
            if (file == null) {
                fail(generation, PdfReaderError.FILE_NOT_FOUND, document)
                return@launch
            }

            val opened = try {
                withContext(ioDispatcher) {
                    val openedSession = renderer.open(file)
                    if (!isActive) {
                        runCatching { openedSession.close() }
                        null
                    } else {
                        openedSession
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (opened == null) {
                fail(generation, PdfReaderError.INVALID_PDF, document)
                return@launch
            }
            if (generation != loadGeneration || !installSession(opened)) {
                closeQuietly(opened)
                return@launch
            }

            val pageCount = try {
                withContext(ioDispatcher) { opened.pageCount }
            } catch (e: CancellationException) {
                closeSessionIf(opened)
                closeQuietly(opened)
                throw e
            } catch (_: Throwable) {
                null
            }
            if (pageCount == null || pageCount <= 0) {
                closeSessionIf(opened)
                closeQuietly(opened)
                fail(generation, PdfReaderError.INVALID_PDF, document)
                return@launch
            }

            val initialPage = document.lastPageIndex.coerceIn(0, pageCount - 1)
            ignoreFailure { updatePageCountUseCase(documentId, pageCount) }
            ignoreFailure { updateReadingProgressUseCase(documentId, initialPage) }
            if (generation != loadGeneration) return@launch
            _uiState.value = PdfReaderUiState(
                isLoading = false,
                document = document.copy(
                    pageCount = pageCount,
                    lastPageIndex = initialPage,
                ),
                pageCount = pageCount,
                currentPageIndex = initialPage,
                error = null,
            )
        }
    }

    private fun fail(generation: Int, error: PdfReaderError, document: Document? = null) {
        if (generation != loadGeneration) return
        _uiState.value = PdfReaderUiState(
            isLoading = false,
            document = document,
            error = error,
        )
    }

    private fun installSession(opened: PdfDocumentSession): Boolean =
        synchronized(sessionLock) {
            if (isClosed) {
                closeQuietly(opened)
                false
            } else {
                val previous = session
                session = opened
                if (previous != null && previous !== opened) {
                    closeQuietly(previous)
                }
                true
            }
        }

    private fun closeSessionIf(expected: PdfDocumentSession) {
        synchronized(sessionLock) {
            if (session === expected) session = null
        }
    }

    private fun closeSession() {
        val current = synchronized(sessionLock) {
            val active = session
            session = null
            active
        }
        current?.let { closeQuietly(it) }
    }

    private fun closeQuietly(active: PdfDocumentSession) {
        runCatching { active.close() }
    }

    private suspend fun ignoreFailure(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Reading remains usable even if a progress update cannot be saved.
        }
    }

    fun onRetry() {
        if (!isClosed) load()
    }

    fun onPreviousPage() {
        val state = _uiState.value
        if (state.canGoPrevious) {
            onPageVisible(state.currentPageIndex - 1)
        }
    }

    fun onNextPage() {
        val state = _uiState.value
        if (state.canGoNext) {
            onPageVisible(state.currentPageIndex + 1)
        }
    }

    fun onPageVisible(pageIndex: Int) {
        val state = _uiState.value
        if (state.isLoading || state.error != null || state.pageCount <= 0) return
        val clamped = pageIndex.coerceIn(0, state.pageCount - 1)
        if (clamped == state.currentPageIndex) return
        _uiState.update { current ->
            current.copy(
                currentPageIndex = clamped,
                document = current.document?.copy(lastPageIndex = clamped),
            )
        }
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            ignoreFailure { updateReadingProgressUseCase(documentId, clamped) }
        }
    }

    /** Renders a zero-based page off the main thread. */
    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfPageImage {
        val active = synchronized(sessionLock) { session }
            ?: throw IllegalStateException("PDF session is not open")
        return withContext(ioDispatcher) {
            val page = active.renderPage(pageIndex, targetWidthPx)
            if (!isActive) {
                page.release()
                throw CancellationException("Page rendering was cancelled")
            }
            page
        }
    }

    public override fun onCleared() {
        synchronized(sessionLock) { isClosed = true }
        loadJob?.cancel()
        progressJob?.cancel()
        closeSession()
    }
}
