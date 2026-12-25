package com.berlin2100.recallkit.feature.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientActionButton
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.GradientProgressBar
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SecondaryActionButton
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewRating

@Composable
fun ReviewSessionScreen(
    uiState: ReviewSessionUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onRevealAnswer: () -> Unit,
    onRatingSelected: (ReviewRating) -> Unit,
    onDone: () -> Unit,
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
                title = stringResource(R.string.review_session_title),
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
                    LoadingState(message = stringResource(R.string.review_loading))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.review_error_load),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                    )
                }
            }

            uiState.currentItem != null -> {
                ReviewCardContent(
                    uiState = uiState,
                    item = uiState.currentItem,
                    onRevealAnswer = onRevealAnswer,
                    onRatingSelected = onRatingSelected,
                    modifier = contentModifier,
                )
            }

            else -> {
                if (uiState.completedCount > 0) {
                    ReviewCompletionContent(
                        completedCount = uiState.completedCount,
                        onDone = onDone,
                        onHistoryClick = onHistoryClick,
                        modifier = contentModifier,
                    )
                } else {
                    Box(
                        modifier = contentModifier,
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = stringResource(R.string.review_no_due_title),
                            message = stringResource(R.string.review_no_due_message),
                            actionLabel = stringResource(R.string.review_done),
                            onAction = onDone,
                            secondaryActionLabel = stringResource(R.string.review_view_history),
                            onSecondaryAction = onHistoryClick,
                            glyph = RecallGlyphs.CHECK,
                            glyphContainerColor = RecallTheme.colors.tealContainer,
                            glyphContentColor = RecallTheme.colors.onTealContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCardContent(
    uiState: ReviewSessionUiState,
    item: ReviewQueueItem,
    onRevealAnswer: () -> Unit,
    onRatingSelected: (ReviewRating) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val total = uiState.totalCount
    val position = uiState.position
    val progressFraction = if (total > 0) {
        (position.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.review_progress, position, total),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GradientProgressBar(progress = progressFraction)
        InfoPill(
            text = stringResource(R.string.review_deck_label, item.deckTitle),
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            glyph = RecallGlyphs.DECKS,
        )
        RecallCard(
            onClick = onRevealAnswer,
            enabled = !uiState.isAnswerRevealed && !uiState.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GradientIconBadge(
                        glyph = RecallGlyphs.QUESTION,
                        containerColor = colors.blueContainer,
                        contentColor = colors.onBlueContainer,
                        size = 38.dp,
                    )
                    Text(
                        text = stringResource(R.string.review_question_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = item.flashcard.question,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                )
                if (uiState.isAnswerRevealed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GradientIconBadge(
                            glyph = RecallGlyphs.ANSWER,
                            containerColor = colors.tealContainer,
                            contentColor = colors.onTealContainer,
                            size = 36.dp,
                        )
                        Text(
                            text = stringResource(R.string.review_answer_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onTealContainer,
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.tealContainer,
                        contentColor = colors.onTealContainer,
                    ) {
                        Text(
                            text = item.flashcard.answer,
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onTealContainer,
                        )
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = RecallGlyphs.HINT,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                            Text(
                                text = stringResource(R.string.review_answer_hint),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
        if (!uiState.isAnswerRevealed) {
            GradientActionButton(
                text = stringResource(R.string.review_show_answer),
                onClick = onRevealAnswer,
                modifier = Modifier.fillMaxWidth(),
                enabled = !uiState.isSubmitting,
                leadingGlyph = RecallGlyphs.EYE,
            )
        } else {
            Text(
                text = stringResource(R.string.review_rating_prompt),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RatingButton(
                    label = stringResource(R.string.review_rating_again),
                    visual = ratingVisual(ReviewRating.AGAIN),
                    enabled = !uiState.isSubmitting,
                    onClick = { onRatingSelected(ReviewRating.AGAIN) },
                    modifier = Modifier.weight(1f),
                )
                RatingButton(
                    label = stringResource(R.string.review_rating_hard),
                    visual = ratingVisual(ReviewRating.HARD),
                    enabled = !uiState.isSubmitting,
                    onClick = { onRatingSelected(ReviewRating.HARD) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RatingButton(
                    label = stringResource(R.string.review_rating_good),
                    visual = ratingVisual(ReviewRating.GOOD),
                    enabled = !uiState.isSubmitting,
                    onClick = { onRatingSelected(ReviewRating.GOOD) },
                    modifier = Modifier.weight(1f),
                )
                RatingButton(
                    label = stringResource(R.string.review_rating_easy),
                    visual = ratingVisual(ReviewRating.EASY),
                    enabled = !uiState.isSubmitting,
                    onClick = { onRatingSelected(ReviewRating.EASY) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (uiState.isSubmitting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = stringResource(R.string.review_saving),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (uiState.submitFailed) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = RecallGlyphs.ERROR,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                        Text(
                            text = stringResource(R.string.review_error_save),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun RatingButton(
    label: String,
    visual: RatingVisual,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    val backgroundColor = if (enabled) {
        visual.colors.container
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (enabled) {
        visual.colors.content
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    }
    val borderColor = if (enabled) {
        visual.colors.accent.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(BorderStroke(1.5.dp, borderColor), shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = visual.glyph,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.clearAndSetSemantics {},
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ReviewCompletionContent(
    completedCount: Int,
    onDone: () -> Unit,
    onHistoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    Box(
        modifier = modifier.padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        RecallCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(colors.gradientStart, colors.gradientEnd)),
                        )
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = RecallGlyphs.PARTY,
                        fontSize = 44.sp,
                        lineHeight = 48.sp,
                    )
                }
                Text(
                    text = stringResource(R.string.review_complete_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.review_completed_count,
                        completedCount,
                        completedCount,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                GradientProgressBar(progress = 1f)
                Spacer(modifier = Modifier.height(2.dp))
                GradientActionButton(
                    text = stringResource(R.string.review_done),
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth(),
                    leadingGlyph = RecallGlyphs.HOME,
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
}
