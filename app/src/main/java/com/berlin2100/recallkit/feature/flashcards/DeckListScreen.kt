package com.berlin2100.recallkit.feature.flashcards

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.DeckSortOption
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.feature.flashcards.components.ConfirmDeleteDialog
import com.berlin2100.recallkit.feature.flashcards.components.DeckFormDialog

@Composable
fun DeckListScreen(
    uiState: DeckListUiState,
    onBackClick: () -> Unit,
    onSearchClick: () -> Unit,
    onRetry: () -> Unit,
    onNewDeckClick: () -> Unit,
    onDeckClick: (DeckSummary) -> Unit,
    onSortOptionSelected: (DeckSortOption) -> Unit,
    onToggleSortDirection: () -> Unit,
    onEditDeckClick: (DeckSummary) -> Unit,
    onDeleteDeckRequest: (DeckSummary) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onSaveDeck: () -> Unit,
    onDismissEditor: () -> Unit,
    onOperationErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val deleteErrorMessage = stringResource(R.string.error_delete_deck)

    LaunchedEffect(uiState.operationFailed) {
        if (uiState.operationFailed) {
            snackbarHostState.showSnackbar(deleteErrorMessage)
            onOperationErrorShown()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.decks_title),
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = stringResource(R.string.search_open_cd),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            GradientFab(
                text = stringResource(R.string.new_deck),
                onClick = onNewDeckClick,
            )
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
                        message = stringResource(R.string.loading_decks),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.loadFailed -> {
                    ErrorState(
                        message = stringResource(R.string.error_load_decks),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.decks.isEmpty() -> {
                    EmptyState(
                        title = stringResource(R.string.decks_empty_title),
                        message = stringResource(R.string.decks_empty_message),
                        actionLabel = stringResource(R.string.decks_empty_action),
                        onAction = onNewDeckClick,
                        modifier = Modifier.align(Alignment.Center),
                        glyph = RecallGlyphs.BOOKS,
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
                        item(key = "deck-sort-controls") {
                            DeckSortControls(
                                sortOption = uiState.sortOption,
                                direction = uiState.sortDirection,
                                onSortOptionSelected = onSortOptionSelected,
                                onToggleDirection = onToggleSortDirection,
                            )
                        }
                        items(
                            items = uiState.decks,
                            key = { summary -> summary.deck.id },
                        ) { summary ->
                            DeckCard(
                                summary = summary,
                                onClick = { onDeckClick(summary) },
                                onEditClick = { onEditDeckClick(summary) },
                                onDeleteClick = { onDeleteDeckRequest(summary) },
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.editor?.let { editor ->
        DeckFormDialog(
            form = editor,
            onTitleChange = onTitleChange,
            onDescriptionChange = onDescriptionChange,
            onSave = onSaveDeck,
            onDismiss = onDismissEditor,
        )
    }

    uiState.deckPendingDeletion?.let { pending ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_deck_confirm_title),
            message = stringResource(R.string.delete_deck_confirm_message, pending.deck.title),
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete,
        )
    }
}

@Composable
private fun DeckCard(
    summary: DeckSummary,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val colors = RecallTheme.colors
    RecallCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = RecallGlyphs.DECK,
                    containerColor = colors.purpleContainer,
                    contentColor = colors.onPurpleContainer,
                    size = 48.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = summary.deck.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (summary.deck.description.isNotBlank()) {
                        Text(
                            text = summary.deck.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InfoPill(
                    text = pluralStringResource(
                        R.plurals.card_count,
                        summary.cardCount,
                        summary.cardCount,
                    ),
                    containerColor = colors.blueContainer,
                    contentColor = colors.onBlueContainer,
                    glyph = RecallGlyphs.CARDS,
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onEditClick,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(
                            R.string.edit_named_deck_cd,
                            summary.deck.title,
                        ),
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
                            R.string.delete_named_deck_cd,
                            summary.deck.title,
                        ),
                    )
                }
            }
        }
    }
}
