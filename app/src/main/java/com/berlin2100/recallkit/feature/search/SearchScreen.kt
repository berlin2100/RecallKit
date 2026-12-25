package com.berlin2100.recallkit.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SectionHeader
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.core.utils.SearchTextMatcher
import com.berlin2100.recallkit.domain.model.CardMatchField
import com.berlin2100.recallkit.domain.model.CardSearchMatch
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.SearchResults

@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onBackClick: () -> Unit,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    onDeckClick: (DeckSummary) -> Unit,
    onCardClick: (CardSearchMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.search_title),
                onBackClick = onBackClick,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .focusRequester(focusRequester),
                placeholder = { Text(text = stringResource(R.string.search_placeholder)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.search_clear_cd),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { focusManager.clearFocus() },
                ),
            )

            if (uiState.scopedDeckId != null && !uiState.scopedDeckTitle.isNullOrBlank()) {
                InfoPill(
                    text = stringResource(
                        R.string.search_in_deck_subtitle,
                        uiState.scopedDeckTitle.orEmpty(),
                    ),
                    containerColor = colors.purpleContainer,
                    contentColor = colors.onPurpleContainer,
                    glyph = RecallGlyphs.DECK,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    uiState.isLoading -> {
                        LoadingState(
                            message = stringResource(R.string.search_loading),
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    uiState.loadFailed -> {
                        ErrorState(
                            message = stringResource(R.string.search_error),
                            retryLabel = stringResource(R.string.retry),
                            onRetry = onRetry,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    uiState.isIdle -> {
                        EmptyState(
                            title = stringResource(R.string.search_idle_title),
                            message = stringResource(R.string.search_idle_message),
                            modifier = Modifier.align(Alignment.Center),
                            glyph = RecallGlyphs.SEARCH,
                            glyphContainerColor = colors.blueContainer,
                            glyphContentColor = colors.onBlueContainer,
                        )
                    }

                    uiState.isEmptyResult -> {
                        EmptyState(
                            title = stringResource(R.string.search_empty_title),
                            message = stringResource(R.string.search_empty_message),
                            modifier = Modifier.align(Alignment.Center),
                            glyph = RecallGlyphs.SEARCH,
                            glyphContainerColor = colors.blueContainer,
                            glyphContentColor = colors.onBlueContainer,
                        )
                    }

                    else -> {
                        SearchResultsList(
                            results = uiState.results,
                            query = uiState.query,
                            onDeckClick = onDeckClick,
                            onCardClick = onCardClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultsList(
    results: SearchResults,
    query: String,
    onDeckClick: (DeckSummary) -> Unit,
    onCardClick: (CardSearchMatch) -> Unit,
) {
    val normalizedQuery = query.trim()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "result-count") {
            Text(
                text = pluralStringResource(
                    R.plurals.search_result_count,
                    results.totalCount,
                    results.totalCount,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (results.deckMatches.isNotEmpty()) {
            item(key = "deck-results-heading") {
                SectionHeader(title = stringResource(R.string.search_decks_heading))
            }
            items(
                items = results.deckMatches,
                key = { summary -> "deck-${summary.deck.id}" },
            ) { summary ->
                SearchDeckResultCard(
                    summary = summary,
                    query = normalizedQuery,
                    onClick = { onDeckClick(summary) },
                )
            }
        }
        if (results.cardMatches.isNotEmpty()) {
            item(key = "card-results-heading") {
                SectionHeader(title = stringResource(R.string.search_cards_heading))
            }
            items(
                items = results.cardMatches,
                key = { match -> "card-${match.flashcard.id}" },
            ) { match ->
                SearchCardResultCard(
                    match = match,
                    query = normalizedQuery,
                    onClick = { onCardClick(match) },
                )
            }
        }
    }
}

@Composable
private fun SearchDeckResultCard(
    summary: DeckSummary,
    query: String,
    onClick: () -> Unit,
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
                    size = 44.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HighlightedText(
                        text = summary.deck.title,
                        query = query,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoPill(
                    text = stringResource(R.string.search_result_type_deck),
                    containerColor = colors.purpleContainer,
                    contentColor = colors.onPurpleContainer,
                )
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
            }
        }
    }
}

@Composable
private fun SearchCardResultCard(
    match: CardSearchMatch,
    query: String,
    onClick: () -> Unit,
) {
    val colors = RecallTheme.colors
    val card = match.flashcard
    val (typeLabelRes, typeContainer, typeContent) = when (match.matchField) {
        CardMatchField.QUESTION -> Triple(
            R.string.search_result_type_question,
            colors.blueContainer,
            colors.onBlueContainer,
        )
        CardMatchField.ANSWER -> Triple(
            R.string.search_result_type_answer,
            colors.tealContainer,
            colors.onTealContainer,
        )
        CardMatchField.QUESTION_AND_ANSWER -> Triple(
            R.string.search_result_type_question_answer,
            colors.purpleContainer,
            colors.onPurpleContainer,
        )
    }
    RecallCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = match.deckTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    HighlightedText(
                        text = card.question,
                        query = query,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                    )
                }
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
                    HighlightedText(
                        text = card.answer,
                        query = query,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoPill(
                    text = stringResource(typeLabelRes),
                    containerColor = typeContainer,
                    contentColor = typeContent,
                )
            }
        }
    }
}

@Composable
private fun HighlightedText(
    text: String,
    query: String,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    val highlightBackground = MaterialTheme.colorScheme.primaryContainer
    val highlightContent = MaterialTheme.colorScheme.onPrimaryContainer
    val annotated: AnnotatedString = remember(text, query, highlightBackground, highlightContent) {
        val ranges = SearchTextMatcher.findMatchRanges(text, query)
        buildAnnotatedString {
            append(text)
            ranges.forEach { range ->
                val start = range.first.coerceIn(0, text.length)
                val endExclusive = (range.last + 1).coerceIn(start, text.length)
                if (start < endExclusive) {
                    addStyle(
                        style = SpanStyle(
                            color = highlightContent,
                            background = highlightBackground,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        start = start,
                        end = endExclusive,
                    )
                }
            }
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
