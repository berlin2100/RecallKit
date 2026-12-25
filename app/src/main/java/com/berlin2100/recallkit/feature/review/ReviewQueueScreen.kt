package com.berlin2100.recallkit.feature.review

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientActionButton
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SecondaryActionButton
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.ReviewQueueItem

@Composable
fun ReviewQueueScreen(
    uiState: ReviewQueueUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onStartReviewClick: () -> Unit,
    onHistoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.review_queue_title),
                onBackClick = onBackClick,
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)

        when {
            uiState.isLoading -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingState(message = stringResource(R.string.review_queue_loading))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.review_queue_error),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                    )
                }
            }

            uiState.isEmpty -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    val colors = RecallTheme.colors
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        EmptyState(
                            title = stringResource(R.string.review_queue_empty_title),
                            message = stringResource(R.string.review_queue_empty_message),
                            actionLabel = stringResource(R.string.review_back_dashboard),
                            onAction = onBackClick,
                            secondaryActionLabel = stringResource(R.string.review_view_history),
                            onSecondaryAction = onHistoryClick,
                            glyph = RecallGlyphs.CHECK,
                            glyphContainerColor = colors.tealContainer,
                            glyphContentColor = colors.onTealContainer,
                        )
                        if (uiState.upcomingCount > 0) {
                            InfoPill(
                                text = pluralStringResource(
                                    R.plurals.review_upcoming_count,
                                    uiState.upcomingCount,
                                    uiState.upcomingCount,
                                ),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                glyph = RecallGlyphs.UPCOMING,
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = contentModifier,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 8.dp,
                        end = 16.dp,
                        bottom = 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "summary") {
                        QueueSummaryCard(
                            uiState = uiState,
                            onStartReviewClick = onStartReviewClick,
                            onHistoryClick = onHistoryClick,
                        )
                    }
                    itemsIndexed(
                        items = uiState.items,
                        key = { _, item -> item.flashcard.id },
                    ) { index, item ->
                        ReviewQueueCard(
                            item = item,
                            position = index + 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSummaryCard(
    uiState: ReviewQueueUiState,
    onStartReviewClick: () -> Unit,
    onHistoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = RecallGlyphs.TARGET,
                    containerColor = colors.purpleContainer,
                    contentColor = colors.onPurpleContainer,
                    size = 44.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.review_due_count,
                            uiState.dueCount,
                            uiState.dueCount,
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.review_upcoming_count,
                            uiState.upcomingCount,
                            uiState.upcomingCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            GradientActionButton(
                text = stringResource(R.string.review_queue_start),
                onClick = onStartReviewClick,
                modifier = Modifier.fillMaxWidth(),
                leadingGlyph = RecallGlyphs.ROCKET,
            )
            SecondaryActionButton(
                text = stringResource(R.string.review_view_history),
                onClick = onHistoryClick,
                modifier = Modifier.fillMaxWidth(),
                leadingGlyph = RecallGlyphs.HISTORY,
            )
        }
    }
}

@Composable
private fun ReviewQueueCard(
    item: ReviewQueueItem,
    position: Int,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GradientIconBadge(
                glyph = position.toString(),
                containerColor = colors.purpleContainer,
                contentColor = colors.onPurpleContainer,
                size = 38.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = item.flashcard.question,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.review_deck_label, item.deckTitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                InfoPill(
                    text = stringResource(
                        R.string.review_due_date,
                        formatReviewTimestamp(item.schedule.dueAt),
                    ),
                    containerColor = colors.amberContainer,
                    contentColor = colors.onAmberContainer,
                    glyph = RecallGlyphs.DUE,
                )
            }
        }
    }
}
