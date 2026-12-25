package com.berlin2100.recallkit.feature.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.pdf.PdfPageImage
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun PdfReaderScreen(
    uiState: PdfReaderUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onPageVisible: (Int) -> Unit,
    onRenderPage: suspend (Int, Int) -> PdfPageImage,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val lazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = uiState.currentPageIndex,
    )

    // Report page visibility from scrolling.
    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index -> onPageVisible(index) }
    }

    // Sync scroll position when currentPageIndex changes externally (prev/next).
    LaunchedEffect(uiState.currentPageIndex) {
        if (lazyListState.firstVisibleItemIndex != uiState.currentPageIndex) {
            lazyListState.scrollToItem(uiState.currentPageIndex)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = uiState.document?.title ?: stringResource(R.string.reader_title),
                onBackClick = onBackClick,
            )
        },
        bottomBar = {
            if (!uiState.isLoading && uiState.error == null && uiState.pageCount > 0) {
                ReaderBottomBar(
                    currentPage = uiState.currentPageNumber,
                    pageCount = uiState.pageCount,
                    progress = uiState.progress,
                    onPrevious = onPreviousPage,
                    onNext = onNextPage,
                    canGoPrevious = uiState.canGoPrevious,
                    canGoNext = uiState.canGoNext,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            when {
                uiState.isLoading -> {
                    LoadingState(
                        message = stringResource(R.string.reader_loading),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.error != null -> {
                    ReaderErrorState(
                        error = uiState.error,
                        onRetry = onRetry,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.pageCount == 0 -> {
                    LoadingState(
                        message = stringResource(R.string.reader_no_pages),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    val targetWidthPx = (resources.displayMetrics.widthPixels - 32)
                        .coerceIn(360, 1440)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        state = lazyListState,
                    ) {
                        items(
                            count = uiState.pageCount,
                            key = { index -> index },
                        ) { pageIndex ->
                            ReaderPage(
                                pageIndex = pageIndex,
                                targetWidthPx = targetWidthPx,
                                onRender = onRenderPage,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderPage(
    pageIndex: Int,
    targetWidthPx: Int,
    onRender: suspend (Int, Int) -> PdfPageImage,
) {
    var image by remember(pageIndex) { mutableStateOf<PdfPageImage?>(null) }
    var renderError by remember(pageIndex) { mutableStateOf(false) }
    var retryToken by remember(pageIndex) { mutableIntStateOf(0) }

    LaunchedEffect(pageIndex, targetWidthPx, retryToken) {
        renderError = false
        try {
            val rendered = onRender(pageIndex, targetWidthPx)
            image = rendered
        } catch (_: Exception) {
            renderError = true
        }
    }

    DisposableEffect(pageIndex) {
        onDispose {
            image?.release()
            image = null
        }
    }

    val colors = MaterialTheme.colorScheme
    when {
        renderError -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.reader_page_error, pageIndex + 1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Button(onClick = { retryToken += 1 }) {
                        Text(text = stringResource(R.string.retry))
                    }
                }
            }
        }

        image != null -> {
            ZoomablePageImage(
                image = image!!,
                pageNumber = pageIndex + 1,
            )
        }

        else -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp,
                )
            }
        }
    }
}

@Composable
private fun ZoomablePageImage(
    image: PdfPageImage,
    pageNumber: Int,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val minScale = 1f
    val maxScale = 4f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val isZooming = kotlin.math.abs(zoom - 1f) > 0.001f
                        val isPanningZoomed = scale > minScale && (pan.x != 0f || pan.y != 0f)
                        if (isZooming || isPanningZoomed) {
                            val newScale = (scale * zoom).coerceIn(minScale, maxScale)
                            scale = newScale
                            if (newScale <= minScale) {
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                offsetX += pan.x
                                offsetY += pan.y
                            }
                            event.changes.forEach { change -> change.consume() }
                        }
                    } while (event.changes.any { change -> change.pressed })
                }
            },
    ) {
        Image(
            bitmap = image.image,
            contentDescription = stringResource(R.string.reader_page_cd, pageNumber),
            modifier = Modifier.fillMaxWidth(),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun ReaderBottomBar(
    currentPage: Int,
    pageCount: Int,
    progress: Float,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevious,
                    enabled = canGoPrevious,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_left),
                        contentDescription = stringResource(R.string.reader_previous),
                    )
                }
                Text(
                    text = stringResource(R.string.reader_page_of, currentPage, pageCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
                IconButton(
                    onClick = onNext,
                    enabled = canGoNext,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = stringResource(R.string.reader_next),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(4.dp)
                    .background(colors.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(4.dp)
                        .background(colors.primary),
                )
            }
        }
    }
}

@Composable
private fun ReaderErrorState(
    error: PdfReaderError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val titleRes: Int
    val messageRes: Int
    when (error) {
        PdfReaderError.DOCUMENT_NOT_FOUND -> {
            titleRes = R.string.reader_error_not_found_title
            messageRes = R.string.reader_error_not_found_message
        }
        PdfReaderError.FILE_NOT_FOUND -> {
            titleRes = R.string.reader_error_file_missing_title
            messageRes = R.string.reader_error_file_missing_message
        }
        PdfReaderError.INVALID_PDF -> {
            titleRes = R.string.reader_error_invalid_title
            messageRes = R.string.reader_error_invalid_message
        }
        PdfReaderError.LOAD_FAILED -> {
            titleRes = R.string.reader_error_load_title
            messageRes = R.string.reader_error_load_message
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) {
            Text(text = stringResource(R.string.retry))
        }
    }
}