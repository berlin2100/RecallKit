package com.berlin2100.recallkit.feature.flashcards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import com.berlin2100.recallkit.core.ui.components.SectionHeader
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.CardReviewFilter
import com.berlin2100.recallkit.domain.model.CardSortOption
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.SortDirection
import com.berlin2100.recallkit.feature.flashcards.components.ConfirmDeleteDialog
import com.berlin2100.recallkit.feature.flashcards.components.DeckFormDialog

@Composable
fun DeckDetailsScreen(
    uiState: DeckDetailsUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onAddCardClick: () -> Unit,
    onEditCardClick: (Flashcard) -> Unit,
    onDeleteCardRequest: (Flashcard) -> Unit,
    onDismissDeleteCard: () -> Unit,
    onConfirmDeleteCard: () -> Unit,
    onSearchClick: () -> Unit,
    onFilterSelected: (CardReviewFilter) -> Unit,
    onSortOptionSelected: (CardSortOption) -> Unit,
    onToggleSortDirection: () -> Unit,
    onStudyClick: () -> Unit,
    onEditDeckClick: () -> Unit,
    onDeleteDeckRequest: () -> Unit,
    onDismissDeleteDeck: () -> Unit,
    onConfirmDeleteDeck: () -> Unit,
    onDeckDeleted: () -> Unit,
    onDeckDeletedHandled: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onSaveDeck: () -> Unit,
    onDismissEditor: () -> Unit,
    onOperationErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val operationErrorMessage = stringResource(R.string.error_generic)

    LaunchedEffect(uiState.deckDeleted) {
        if (uiState.deckDeleted) {
            onDeckDeletedHandled()
            onDeckDeleted()
        }
    }

    LaunchedEffect(uiState.operationFailed) {
        if (uiState.operationFailed) {
            snackbarHostState.showSnackbar(operationErrorMessage)
            onOperationErrorShown()
        }
    }

    val deck = uiState.deck
    val hasDeck = deck != null && !uiState.isLoading && !uiState.loadFailed

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = deck?.title ?: stringResource(R.string.deck_details_fallback_title),
                onBackClick = onBackClick,
                actions = {
                    if (hasDeck) {
                        IconButton(onClick = onSearchClick) {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = stringResource(R.string.search_open_cd),
                            )
                        }
                        DeckOverflowMenu(
                            onEditClick = onEditDeckClick,
                            onDeleteClick = onDeleteDeckRequest,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (hasDeck) {
                GradientFab(
                    text = stringResource(R.string.add_card),
                    onClick = onAddCardClick,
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
            contentAlignment = Alignment.Center,
        ) {
            when {
                uiState.isLoading -> {
                    LoadingState(message = stringResource(R.string.loading_deck))
                }

                uiState.loadFailed -> {
                    ErrorState(
                        message = stringResource(R.string.error_load_deck),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                    )
                }

                deck == null -> {
                    EmptyState(
                        title = stringResource(R.string.deck_missing_title),
                        message = stringResource(R.string.deck_missing_message),
                        actionLabel = stringResource(R.string.back_to_decks),
                        onAction = onBackClick,
                        glyph = RecallGlyphs.DECK,
                    )
                }

                else -> {
                    DeckContent(
                        deck = deck,
                        totalCardCount = uiState.totalCardCount,
                        cards = uiState.cards,
                        filter = uiState.filter,
                        sortOption = uiState.sortOption,
                        sortDirection = uiState.sortDirection,
                        onStudyClick = onStudyClick,
                        onAddCardClick = onAddCardClick,
                        onFilterSelected = onFilterSelected,
                        onSortOptionSelected = onSortOptionSelected,
                        onToggleSortDirection = onToggleSortDirection,
                        onEditCardClick = onEditCardClick,
                        onDeleteCardRequest = onDeleteCardRequest,
                    )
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

    if (uiState.deckPendingDeletion) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_deck_confirm_title),
            message = stringResource(
                R.string.delete_deck_confirm_message,
                deck?.title.orEmpty(),
            ),
            onConfirm = onConfirmDeleteDeck,
            onDismiss = onDismissDeleteDeck,
        )
    }

    uiState.cardPendingDeletion?.let {
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_card_confirm_title),
            message = stringResource(R.string.delete_card_confirm_message),
            onConfirm = onConfirmDeleteCard,
            onDismiss = onDismissDeleteCard,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckOverflowMenu(
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options_cd),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(text = stringResource(R.string.edit_deck)) },
                onClick = {
                    expanded = false
                    onEditClick()
                },
            )
            DropdownMenuItem(
                text = { Text(text = stringResource(R.string.delete_deck)) },
                onClick = {
                    expanded = false
                    onDeleteClick()
                },
            )
        }
    }
}

@Composable
private fun DeckContent(
    deck: Deck,
    totalCardCount: Int,
    cards: List<Flashcard>,
    filter: CardReviewFilter,
    sortOption: CardSortOption,
    sortDirection: SortDirection,
    onStudyClick: () -> Unit,
    onAddCardClick: () -> Unit,
    onFilterSelected: (CardReviewFilter) -> Unit,
    onSortOptionSelected: (CardSortOption) -> Unit,
    onToggleSortDirection: () -> Unit,
    onEditCardClick: (Flashcard) -> Unit,
    onDeleteCardRequest: (Flashcard) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 8.dp,
            end = 16.dp,
            bottom = 104.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "hero") {
            DeckHeroCard(
                deck = deck,
                cardCount = totalCardCount,
                onStudyClick = onStudyClick,
            )
        }

        if (totalCardCount == 0) {
            item(key = "empty-cards") {
                RecallCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        title = stringResource(R.string.deck_no_cards_title),
                        message = stringResource(R.string.deck_no_cards_message),
                        actionLabel = stringResource(R.string.add_first_card),
                        onAction = onAddCardClick,
                        glyph = RecallGlyphs.CARDS,
                        glyphContainerColor = RecallTheme.colors.blueContainer,
                        glyphContentColor = RecallTheme.colors.onBlueContainer,
                    )
                }
            }
        } else {
            item(key = "cards-heading") {
                SectionHeader(
                    title = stringResource(R.string.cards_heading),
                    subtitle = pluralStringResource(
                        R.plurals.card_count,
                        cards.size,
                        cards.size,
                    ),
                )
            }
            item(key = "card-organization-controls") {
                CardOrganizationControls(
                    filter = filter,
                    onFilterSelected = onFilterSelected,
                    sortOption = sortOption,
                    onSortOptionSelected = onSortOptionSelected,
                    direction = sortDirection,
                    onToggleDirection = onToggleSortDirection,
                )
            }
            if (cards.isEmpty()) {
                item(key = "filtered-cards-empty") {
                    RecallCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyState(
                            title = stringResource(R.string.cards_filtered_empty_title),
                            message = stringResource(R.string.cards_filtered_empty_message),
                            actionLabel = stringResource(R.string.cards_filtered_empty_action),
                            onAction = { onFilterSelected(CardReviewFilter.ALL) },
                            glyph = RecallGlyphs.CARDS,
                            glyphContainerColor = RecallTheme.colors.blueContainer,
                            glyphContentColor = RecallTheme.colors.onBlueContainer,
                        )
                    }
                }
            } else {
                items(
                    items = cards,
                    key = { card -> card.id },
                ) { card ->
                    FlashcardCard(
                        card = card,
                        onEditClick = { onEditCardClick(card) },
                        onDeleteClick = { onDeleteCardRequest(card) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckHeroCard(
    deck: Deck,
    cardCount: Int,
    onStudyClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val shape = MaterialTheme.shapes.extraLarge
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(listOf(colors.gradientStart, colors.gradientEnd)),
            ),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = size.minDimension * 0.7f,
                center = Offset(size.width * 0.96f, size.height * 0.06f),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = RecallGlyphs.DECK,
                    containerColor = Color.White.copy(alpha = 0.18f),
                    contentColor = colors.onGradient,
                    size = 48.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = deck.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onGradient,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (deck.description.isNotBlank()) {
                        Text(
                            text = deck.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onGradientMuted,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            InfoPill(
                text = pluralStringResource(R.plurals.card_count, cardCount, cardCount),
                containerColor = Color.White.copy(alpha = 0.18f),
                contentColor = colors.onGradient,
                glyph = RecallGlyphs.CARDS,
            )
            Button(
                onClick = onStudyClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.onGradient,
                    contentColor = colors.gradientStart,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play_arrow),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.study),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun FlashcardCard(
    card: Flashcard,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GradientIconBadge(
                    glyph = RecallGlyphs.QUESTION,
                    containerColor = colors.blueContainer,
                    contentColor = colors.onBlueContainer,
                    size = 36.dp,
                )
                Text(
                    text = card.question,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 46.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GradientIconBadge(
                        glyph = RecallGlyphs.ANSWER,
                        containerColor = colors.tealContainer,
                        contentColor = colors.onTealContainer,
                        size = 28.dp,
                    )
                    Text(
                        text = card.answer,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onEditClick,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(
                            R.string.edit_named_card_cd,
                            card.question,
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
                            R.string.delete_named_card_cd,
                            card.question,
                        ),
                    )
                }
            }
        }
    }
}
