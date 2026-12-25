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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.model.ReviewRating

@Composable
fun ReviewHistoryScreen(
    uiState: ReviewHistoryUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.review_history_title),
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
                    LoadingState(message = stringResource(R.string.review_history_loading))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.review_history_error),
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
                    EmptyState(
                        title = stringResource(R.string.review_history_empty_title),
                        message = stringResource(R.string.review_history_empty_message),
                        glyph = RecallGlyphs.HISTORY,
                        glyphContainerColor = RecallTheme.colors.purpleContainer,
                        glyphContentColor = RecallTheme.colors.onPurpleContainer,
                    )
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
                    item(key = "history-heading") {
                        SectionHeader(
                            title = stringResource(R.string.review_history_recent_title),
                            trailing = {
                                InfoPill(
                                    text = pluralStringResource(
                                        R.plurals.review_history_count,
                                        uiState.items.size,
                                        uiState.items.size,
                                    ),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            },
                        )
                    }
                    items(
                        items = uiState.items,
                        key = { item -> item.event.id },
                    ) { item ->
                        ReviewHistoryCard(item = item)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewHistoryCard(
    item: ReviewHistoryItem,
    modifier: Modifier = Modifier,
) {
    val event = item.event
    val rating = ReviewRating.fromQuality(event.quality)
    val visual = ratingVisual(rating)
    val ratingLabel = reviewRatingLabel(rating)
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = visual.glyph,
                    containerColor = visual.colors.container,
                    contentColor = visual.colors.content,
                    size = 42.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.flashcardQuestion,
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
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoPill(
                    text = ratingLabel,
                    containerColor = visual.colors.container,
                    contentColor = visual.colors.content,
                )
                Text(
                    text = stringResource(
                        R.string.review_history_reviewed_at,
                        formatReviewTimestamp(event.reviewedAt),
                    ),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = RecallGlyphs.UPCOMING,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                    Text(
                        text = stringResource(
                            R.string.review_history_intervals,
                            pluralStringResource(
                                R.plurals.review_interval_days,
                                event.previousIntervalDays,
                                event.previousIntervalDays,
                            ),
                            pluralStringResource(
                                R.plurals.review_interval_days,
                                event.newIntervalDays,
                                event.newIntervalDays,
                            ),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
