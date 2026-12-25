package com.berlin2100.recallkit.feature.statistics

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.GradientProgressBar
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.MetricCard
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SectionHeader
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.RecentLearningActivity
import com.berlin2100.recallkit.feature.quiz.formatQuizTimestamp
import com.berlin2100.recallkit.feature.quiz.roundedPercent

@Composable
fun StatisticsScreen(
    uiState: StatisticsUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onQuizAttemptClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.statistics_title),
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
                    LoadingState(message = stringResource(R.string.statistics_loading))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.statistics_error),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                    )
                }
            }

            else -> {
                StatisticsContent(
                    statistics = uiState.statistics,
                    onQuizAttemptClick = onQuizAttemptClick,
                    modifier = contentModifier,
                )
            }
        }
    }
}

@Composable
private fun StatisticsContent(
    statistics: LearningStatistics,
    onQuizAttemptClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 8.dp,
            end = 16.dp,
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "totals") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        glyph = RecallGlyphs.DECKS,
                        value = statistics.totalDecks,
                        label = stringResource(R.string.dashboard_decks_label),
                        containerColor = colors.purpleContainer,
                        contentColor = colors.onPurpleContainer,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        glyph = RecallGlyphs.CARDS,
                        value = statistics.totalFlashcards,
                        label = stringResource(R.string.dashboard_cards_label),
                        containerColor = colors.blueContainer,
                        contentColor = colors.onBlueContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        glyph = RecallGlyphs.HISTORY,
                        value = statistics.totalReviewEvents,
                        label = stringResource(R.string.statistics_review_events_label),
                        containerColor = colors.tealContainer,
                        contentColor = colors.onTealContainer,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        glyph = RecallGlyphs.QUIZ,
                        value = statistics.totalQuizAttempts,
                        label = stringResource(R.string.statistics_quiz_attempts_label),
                        containerColor = colors.amberContainer,
                        contentColor = colors.onAmberContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item(key = "accuracy") {
            AccuracyCard(statistics = statistics)
        }
        item(key = "recent-heading") {
            SectionHeader(title = stringResource(R.string.statistics_recent_title))
        }
        if (statistics.recentActivity.isEmpty()) {
            item(key = "recent-empty") {
                RecallCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.statistics_recent_empty),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(
                items = statistics.recentActivity,
                key = { activity ->
                    when (activity) {
                        is RecentLearningActivity.Review -> "review-${activity.eventId}"
                        is RecentLearningActivity.QuizCompleted -> "quiz-${activity.attemptId}"
                    }
                },
            ) { activity ->
                RecentActivityCard(
                    activity = activity,
                    onQuizAttemptClick = onQuizAttemptClick,
                )
            }
        }
    }
}

@Composable
private fun AccuracyCard(
    statistics: LearningStatistics,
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
                Text(
                    text = stringResource(R.string.statistics_accuracy_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (statistics.hasQuizAnswers) {
                    InfoPill(
                        text = stringResource(
                            R.string.percent_format,
                            roundedPercent(statistics.overallQuizAccuracy),
                        ),
                        containerColor = colors.tealContainer,
                        contentColor = colors.onTealContainer,
                    )
                }
            }
            if (statistics.hasQuizAnswers) {
                GradientProgressBar(
                    progress = (statistics.overallQuizAccuracy / 100.0)
                        .toFloat()
                        .coerceIn(0f, 1f),
                )
                Text(
                    text = stringResource(
                        R.string.statistics_accuracy_summary,
                        statistics.totalQuizCorrect,
                        statistics.totalQuizIncorrect,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.statistics_answered_questions,
                        statistics.totalQuizAnswers,
                        statistics.totalQuizAnswers,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = stringResource(R.string.statistics_accuracy_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecentActivityCard(
    activity: RecentLearningActivity,
    onQuizAttemptClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    when (activity) {
        is RecentLearningActivity.Review -> {
            RecallCard(
                modifier = modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GradientIconBadge(
                        glyph = RecallGlyphs.HISTORY,
                        containerColor = colors.blueContainer,
                        contentColor = colors.onBlueContainer,
                        size = 40.dp,
                    )
                    ActivityTextColumn(
                        modifier = Modifier.weight(1f),
                        title = stringResource(
                            R.string.statistics_activity_review_title,
                            activity.deckTitle,
                        ),
                        detail = activity.cardQuestion,
                        timestamp = activity.timestamp,
                    )
                }
            }
        }

        is RecentLearningActivity.QuizCompleted -> {
            RecallCard(
                onClick = { onQuizAttemptClick(activity.attemptId) },
                modifier = modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GradientIconBadge(
                        glyph = RecallGlyphs.QUIZ,
                        containerColor = colors.purpleContainer,
                        contentColor = colors.onPurpleContainer,
                        size = 40.dp,
                    )
                    ActivityTextColumn(
                        modifier = Modifier.weight(1f),
                        title = stringResource(
                            R.string.statistics_activity_quiz_title,
                            activity.deckTitle,
                        ),
                        detail = pluralStringResource(
                            R.plurals.statistics_activity_quiz_score,
                            activity.correctCount,
                            roundedPercent(activity.percentage),
                            activity.correctCount,
                            activity.totalQuestions,
                        ),
                        timestamp = activity.timestamp,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityTextColumn(
    title: String,
    detail: String,
    timestamp: Long,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatQuizTimestamp(timestamp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
