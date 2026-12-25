package com.berlin2100.recallkit.feature.reader

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.berlin2100.recallkit.core.pdf.PdfDocumentRenderer
import com.berlin2100.recallkit.core.pdf.PdfDocumentSession
import com.berlin2100.recallkit.core.pdf.PdfPageImage
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.usecase.GetDocumentFileUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.UpdatePageCountUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateReadingProgressUseCase
import com.berlin2100.recallkit.testing.FakeDocumentRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

private class FakeImageBitmap(
    override val width: Int,
    override val height: Int,
) : ImageBitmap {
    override val colorSpace: ColorSpace
        get() = ColorSpaces.Srgb
    override val hasAlpha: Boolean
        get() = true
    override val config: ImageBitmapConfig
        get() = ImageBitmapConfig.Argb8888

    override fun readPixels(
        buffer: IntArray,
        startX: Int,
        startY: Int,
        width: Int,
        height: Int,
        bufferOffset: Int,
        stride: Int,
    ) = Unit

    override fun prepareToDraw() = Unit
}

private class FakeSession(
    override var pageCount: Int = 5,
) : PdfDocumentSession {
    val renderCalls = mutableListOf<Pair<Int, Int>>()
    var closeCalls = 0
    var renderFailure: Throwable? = null

    override fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfPageImage {
        renderCalls += pageIndex to targetWidthPx
        renderFailure?.let { throw it }
        return PdfPageImage(
            pageIndex = pageIndex,
            widthPx = targetWidthPx,
            heightPx = targetWidthPx * 3 / 2,
            image = FakeImageBitmap(width = targetWidthPx, height = targetWidthPx * 3 / 2),
        )
    }

    override fun close() {
        closeCalls += 1
    }
}

private class FakeRenderer(
    private val session: FakeSession,
) : PdfDocumentRenderer {
    val openedFiles = mutableListOf<File>()
    var openFailure: Throwable? = null

    override fun open(file: File): PdfDocumentSession {
        openedFiles += file
        openFailure?.let { throw it }
        return session
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PdfReaderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private lateinit var session: FakeSession
    private lateinit var renderer: FakeRenderer

    @Before
    fun setUp() {
        session = FakeSession(pageCount = 5)
        renderer = FakeRenderer(session)
    }

    private fun makeDocument(
        id: Long = 1,
        title: String = "Test PDF",
        pageCount: Int = 0,
        lastPageIndex: Int = 0,
    ): Document = Document(
        id = id,
        title = title,
        storedFileName = "doc-$id.pdf",
        fileSizeBytes = 1024,
        pageCount = pageCount,
        lastPageIndex = lastPageIndex,
        importedAt = 1000,
        lastOpenedAt = if (pageCount > 0) 2000 else null,
    )

    private fun createViewModel(documentId: Long = 1L): PdfReaderViewModel =
        PdfReaderViewModel(
            documentId = documentId,
            getDocumentUseCase = GetDocumentUseCase(repository),
            getDocumentFileUseCase = GetDocumentFileUseCase(repository),
            updateReadingProgressUseCase = UpdateReadingProgressUseCase(repository),
            updatePageCountUseCase = UpdatePageCountUseCase(repository),
            renderer = renderer,
            ioDispatcher = Dispatchers.Unconfined,
        )

    private fun TestScope.loadViewModel(viewModel: PdfReaderViewModel) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
    }

    @Test
    fun loadsDocumentAndOpensSession() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument())
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.document)
        assertEquals("Test PDF", state.document?.title)
        assertEquals(5, state.pageCount)
        assertEquals(0, state.currentPageIndex)
        assertNull(state.error)
        assertEquals(1, renderer.openedFiles.size)
        assertEquals(0, session.closeCalls)
        // Initial page count is persisted when the document is first opened.
        assertEquals(listOf(1L to 5), repository.pageCountUpdates)
    }

    @Test
    fun restoresLastPageIndex() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 3))
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertEquals(3, state.currentPageIndex)
        assertEquals(listOf(1L to 3), repository.progressUpdates)
    }

    @Test
    fun clampsLastPageIndexToPageCount() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 10))
        val vm = createViewModel()
        loadViewModel(vm)

        assertEquals(4, vm.uiState.value.currentPageIndex)
        assertEquals(listOf(1L to 4), repository.progressUpdates)
    }

    @Test
    fun showsErrorWhenDocumentNotFound() = runTest(mainDispatcherRule.dispatcher) {
        val vm = createViewModel(999L)
        loadViewModel(vm)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(PdfReaderError.DOCUMENT_NOT_FOUND, state.error)
        assertTrue(renderer.openedFiles.isEmpty())
    }

    @Test
    fun showsErrorWhenFileMissing() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument())
        repository.returnMissingFile = true
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(PdfReaderError.FILE_NOT_FOUND, state.error)
        assertEquals("Test PDF", state.document?.title)
        assertTrue(renderer.openedFiles.isEmpty())
    }

    @Test
    fun showsErrorWhenPdfInvalid() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument())
        renderer.openFailure = Exception("corrupt")
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(PdfReaderError.INVALID_PDF, state.error)
    }

    @Test
    fun showsErrorWhenPageCountIsNotPositive() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument())
        session.pageCount = 0
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(PdfReaderError.INVALID_PDF, state.error)
        assertTrue(session.closeCalls >= 1)
    }

    @Test
    fun showsLoadFailedWhenRepositoryFails() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeFailure = IllegalStateException("db down")
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(PdfReaderError.LOAD_FAILED, state.error)
    }

    @Test
    fun onRetryReloads() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument())
        renderer.openFailure = Exception("fail")
        val vm = createViewModel()
        loadViewModel(vm)
        assertEquals(PdfReaderError.INVALID_PDF, vm.uiState.value.error)

        renderer.openFailure = null
        vm.onRetry()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(5, state.pageCount)
        assertEquals(2, renderer.openedFiles.size)
    }

    @Test
    fun onPreviousPageDecrementsIndex() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 2))
        val vm = createViewModel()
        loadViewModel(vm)
        assertEquals(2, vm.uiState.value.currentPageIndex)

        vm.onPreviousPage()
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.currentPageIndex)
        assertEquals(listOf(1L to 2, 1L to 1), repository.progressUpdates)
    }

    @Test
    fun onPreviousPageDoesNothingAtFirstPage() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 0))
        val vm = createViewModel()
        loadViewModel(vm)

        vm.onPreviousPage()
        advanceUntilIdle()

        assertEquals(0, vm.uiState.value.currentPageIndex)
        assertEquals(listOf(1L to 0), repository.progressUpdates)
    }

    @Test
    fun onNextPageIncrementsIndex() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 2))
        val vm = createViewModel()
        loadViewModel(vm)

        vm.onNextPage()
        advanceUntilIdle()

        assertEquals(3, vm.uiState.value.currentPageIndex)
        assertEquals(listOf(1L to 2, 1L to 3), repository.progressUpdates)
    }

    @Test
    fun onNextPageDoesNothingAtLastPage() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 4))
        val vm = createViewModel()
        loadViewModel(vm)

        vm.onNextPage()
        advanceUntilIdle()

        assertEquals(4, vm.uiState.value.currentPageIndex)
        assertEquals(listOf(1L to 4), repository.progressUpdates)
    }

    @Test
    fun onPageVisibleUpdatesProgress() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 0))
        val vm = createViewModel()
        loadViewModel(vm)

        vm.onPageVisible(3)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(3, state.currentPageIndex)
        assertEquals(3, state.document?.lastPageIndex)
        assertEquals(listOf(1L to 0, 1L to 3), repository.progressUpdates)
    }

    @Test
    fun onPageVisibleSamePageDoesNotPersistAgain() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 2))
        val vm = createViewModel()
        loadViewModel(vm)

        vm.onPageVisible(2)
        advanceUntilIdle()

        assertEquals(listOf(1L to 2), repository.progressUpdates)
    }

    @Test
    fun onPageVisibleClampsToValidRange() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 0))
        val vm = createViewModel()
        loadViewModel(vm)

        vm.onPageVisible(10)
        advanceUntilIdle()
        assertEquals(4, vm.uiState.value.currentPageIndex)

        vm.onPageVisible(-1)
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.currentPageIndex)
    }

    @Test
    fun renderPageDelegatesToSession() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5))
        val vm = createViewModel()
        loadViewModel(vm)

        val pageImage = vm.renderPage(2, 400)

        assertEquals(2, pageImage.pageIndex)
        assertEquals(400, pageImage.widthPx)
        assertEquals(600, pageImage.heightPx)
        assertEquals(listOf(2 to 400), session.renderCalls)
    }

    @Test
    fun renderPageThrowsWhenSessionClosed() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5))
        val vm = createViewModel()
        loadViewModel(vm)
        vm.onCleared()

        try {
            vm.renderPage(0, 400)
            fail("Expected IllegalStateException after session close")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("not open") == true)
        }
    }

    @Test
    fun onClearedClosesSession() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5))
        val vm = createViewModel()
        loadViewModel(vm)

        vm.onCleared()

        assertEquals(1, session.closeCalls)
    }

    @Test
    fun progressComputedCorrectly() = runTest(mainDispatcherRule.dispatcher) {
        session.pageCount = 10
        repository.seed(makeDocument(pageCount = 10, lastPageIndex = 4))
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertEquals(0.5f, state.progress, 0.001f)
        assertEquals(5, state.currentPageNumber)
    }

    @Test
    fun canGoPreviousAndNextInMiddle() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 2))
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertTrue(state.canGoPrevious)
        assertTrue(state.canGoNext)
    }

    @Test
    fun cannotGoPreviousAtFirstPage() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 0))
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertFalse(state.canGoPrevious)
        assertTrue(state.canGoNext)
    }

    @Test
    fun cannotGoNextAtLastPage() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(makeDocument(pageCount = 5, lastPageIndex = 4))
        val vm = createViewModel()
        loadViewModel(vm)

        val state = vm.uiState.value
        assertTrue(state.canGoPrevious)
        assertFalse(state.canGoNext)
    }
}
