package com.berlin2100.recallkit.feature.documents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientFab
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.GradientProgressBar
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SectionHeader
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.data.document.createDocumentImportSource
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportError
import com.berlin2100.recallkit.domain.model.DocumentImportSource

@Composable
fun DocumentListScreen(
    uiState: DocumentListUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onImportDocument: (DocumentImportSource) -> Unit,
    onDocumentClick: (Document) -> Unit,
    onDeleteRequest: (Document) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportDocument(context.contentResolver.createDocumentImportSource(uri))
        }
    }
    val launchPicker: () -> Unit = {
        if (!uiState.isImporting) {
            runCatching { picker.launch(arrayOf("application/pdf")) }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val notice = uiState.notice
    val noticeMessage = when (notice) {
        is DocumentListNotice.Imported ->
            stringResource(R.string.documents_import_success, notice.title)
        is DocumentListNotice.Duplicate ->
            stringResource(R.string.documents_import_duplicate, notice.title)
        is DocumentListNotice.ImportFailed ->
            stringResource(notice.error.messageRes())
        DocumentListNotice.DeleteFailed ->
            stringResource(R.string.documents_error_delete)
        null -> null
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            snackbarHostState.showSnackbar(noticeMessage.orEmpty())
            onNoticeShown()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.documents_title),
                onBackClick = onBackClick,
            )
        },
        floatingActionButton = {
            if (!uiState.isLoading && !uiState.loadFailed) {
                GradientFab(
                    text = stringResource(
                        if (uiState.isImporting) {
                            R.string.documents_importing
                        } else {
                            R.string.documents_import
                        },
                    ),
                    onClick = launchPicker,
                    iconRes = R.drawable.ic_pdf,
                )
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                        message = stringResource(R.string.documents_loading),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.loadFailed -> {
                    ErrorState(
                        message = stringResource(R.string.documents_error_load),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.documents.isEmpty() && uiState.isImporting -> {
                    LoadingState(
                        message = stringResource(R.string.documents_importing),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.documents.isEmpty() -> {
                    EmptyState(
                        title = stringResource(R.string.documents_empty_title),
                        message = stringResource(R.string.documents_empty_message),
                        actionLabel = stringResource(R.string.documents_empty_action),
                        onAction = launchPicker,
                        modifier = Modifier.align(Alignment.Center),
                        glyph = RecallGlyphs.DOCUMENT,
                        glyphContainerColor = RecallTheme.colors.blueContainer,
                        glyphContentColor = RecallTheme.colors.onBlueContainer,
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 8.dp,
                            end = 16.dp,
                            bottom = 104.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (uiState.isImporting) {
                            item(key = "importing") {
                                ImportingCard()
                            }
                        }
                        item(key = "heading") {
                            val count = uiState.documents.size
                            SectionHeader(
                                title = stringResource(R.string.documents_library_heading),
                                trailing = {
                                    InfoPill(
                                        text = pluralStringResource(
                                            R.plurals.document_count,
                                            count,
                                            count,
                                        ),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                },
                            )
                        }
                        items(
                            items = uiState.documents,
                            key = { document -> document.id },
                        ) { document ->
                            DocumentCard(
                                document = document,
                                onClick = { onDocumentClick(document) },
                                onDeleteClick = { onDeleteRequest(document) },
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.documentPendingDeletion?.let { pending ->
        DeleteDocumentDialog(
            title = stringResource(R.string.delete_document_confirm_title),
            message = stringResource(R.string.delete_document_confirm_message, pending.title),
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete,
        )
    }
}

@Composable
private fun ImportingCard(modifier: Modifier = Modifier) {
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.documents_importing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DocumentCard(
    document: Document,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val started = document.hasStartedReading
    val positionText = if (started) {
        stringResource(
            R.string.documents_reading_position,
            document.currentPageNumber,
            document.pageCount,
        )
    } else {
        stringResource(R.string.documents_not_started)
    }
    RecallCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = RecallGlyphs.DOCUMENT,
                    containerColor = colors.blueContainer,
                    contentColor = colors.onBlueContainer,
                    size = 48.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.documents_imported_on,
                            formatDocumentDate(document.importedAt),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(
                            R.string.delete_named_document_cd,
                            document.title,
                        ),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoPill(
                    text = formatDocumentSize(document.fileSizeBytes),
                    containerColor = colors.tealContainer,
                    contentColor = colors.onTealContainer,
                )
                Spacer(modifier = Modifier.weight(1f))
                InfoPill(
                    text = positionText,
                    containerColor = if (started) {
                        colors.purpleContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (started) {
                        colors.onPurpleContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (started) {
                GradientProgressBar(
                    progress = document.progress,
                    height = 8.dp,
                )
            }
        }
    }
}

@StringRes
private fun DocumentImportError.messageRes(): Int = when (this) {
    DocumentImportError.UNSUPPORTED_TYPE -> R.string.documents_import_error_type
    DocumentImportError.INVALID_PDF -> R.string.documents_import_error_invalid
    DocumentImportError.EMPTY_FILE -> R.string.documents_import_error_empty
    DocumentImportError.FILE_TOO_LARGE -> R.string.documents_import_error_large
    DocumentImportError.UNREADABLE -> R.string.documents_import_error_unreadable
    DocumentImportError.STORAGE_FAILURE -> R.string.documents_import_error_storage
}
