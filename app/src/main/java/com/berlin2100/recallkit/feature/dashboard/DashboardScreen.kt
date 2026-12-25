package com.berlin2100.recallkit.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.berlin2100.recallkit.core.ui.components.GradientActionButton
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.GradientProgressBar
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.MetricCard
import com.berlin2100.recallkit.core.ui.components.QuickActionCard
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.components.SecondaryActionButton
import com.berlin2100.recallkit.core.ui.components.SectionHeader
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.DeckSummary
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onRetry: () -> Unit,
    onSearchClick: () -> Unit,
    onBrowseDecksClick: () -> Unit,
    onNewDeckClick: () -> Unit,
    onDeckClick: (DeckSummary) -> Unit,
    onStartReviewClick: () -> Unit,
    onReviewQueueClick: () -> Unit,
    onReviewHistoryClick: () -> Unit,
    onQuizCenterClick: () -> Unit,
    onQuizHistoryClick: () -> Unit,
    onStatisticsClick: () -> Unit,
    onDocumentsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(id = R.string.app_name),
                showBrandMark = true,
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = stringResource(R.string.search_open_cd),
                        )
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.settings_title),
                        )
                    }
                },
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
                    LoadingState(message = stringResource(R.string.loading_dashboard))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.error_load_dashboard),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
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
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item(key = "hero") {
                        HeroCard()
                    }

                    item(key = "stats") {
                        StatsGrid(uiState = uiState)
                    }

                    item(key = "progress") {
                        LearningProgressCard(uiState = uiState)
                    }

                    item(key = "review") {
                        ReviewOverviewCard(
                            uiState = uiState,
                            onStartReviewClick = onStartReviewClick,
                            onReviewQueueClick = onReviewQueueClick,
                            onReviewHistoryClick = onReviewHistoryClick,
                        )
                    }

                    item(key = "quiz") {
                        QuizOverviewCard(
                            uiState = uiState,
                            onQuizCenterClick = onQuizCenterClick,
                            onQuizHistoryClick = onQuizHistoryClick,
                            onStatisticsClick = onStatisticsClick,
                        )
                    }

                    item(key = "quick-actions") {
                        QuickActionsSection(
                            onBrowseDecksClick = onBrowseDecksClick,
                            onNewDeckClick = onNewDeckClick,
                            onDocumentsClick = onDocumentsClick,
                        )
                    }

                    if (uiState.decks.isEmpty()) {
                        item(key = "empty") {
                            RecallCard(modifier = Modifier.fillMaxWidth()) {
                                EmptyState(
                                    title = stringResource(R.string.dashboard_empty_title),
                                    message = stringResource(R.string.dashboard_empty_message),
                                    actionLabel = stringResource(R.string.dashboard_create_first_deck),
                                    onAction = onNewDeckClick,
                                    glyph = RecallGlyphs.DECKS,
                                    glyphContainerColor = RecallTheme.colors.purpleContainer,
                                    glyphContentColor = RecallTheme.colors.onPurpleContainer,
                                )
                            }
                        }
                    } else {
                        item(key = "recent-heading") {
                            SectionHeader(
                                title = stringResource(R.string.dashboard_recent_title),
                                subtitle = pluralStringResource(
                                    R.plurals.card_count,
                                    uiState.cardCount,
                                    uiState.cardCount,
                                ),
                            )
                        }
                        items(
                            items = uiState.recentDecks,
                            key = { summary -> summary.deck.id },
                        ) { summary ->
                            RecentDeckCard(
                                summary = summary,
                                onClick = { onDeckClick(summary) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(modifier: Modifier = Modifier) {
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
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 0.96f, size.height * 0.04f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = size.minDimension * 0.50f,
                center = Offset(size.width * 0.08f, size.height * 1.04f),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoPill(
                text = stringResource(R.string.dashboard_hero_badge),
                containerColor = Color.White.copy(alpha = 0.18f),
                contentColor = colors.onGradient,
                glyph = RecallGlyphs.SPARKLE,
            )
            Text(
                text = stringResource(R.string.home_headline),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onGradient,
            )
            Text(
                text = stringResource(R.string.home_message),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onGradientMuted,
            )
        }
    }
}

@Composable
private fun StatsGrid(
    uiState: DashboardUiState,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetricCard(
                glyph = RecallGlyphs.DUE,
                value = uiState.dueReviewCount,
                label = stringResource(R.string.dashboard_due_label),
                containerColor = colors.amberContainer,
                contentColor = colors.onAmberContainer,
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                glyph = RecallGlyphs.CARDS,
                value = uiState.cardCount,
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
                glyph = RecallGlyphs.DECKS,
                value = uiState.deckCount,
                label = stringResource(R.string.dashboard_decks_label),
                containerColor = colors.purpleContainer,
                contentColor = colors.onPurpleContainer,
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                glyph = RecallGlyphs.UPCOMING,
                value = uiState.upcomingReviewCount,
                label = stringResource(R.string.dashboard_upcoming_label),
                containerColor = colors.tealContainer,
                contentColor = colors.onTealContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LearningProgressCard(
    uiState: DashboardUiState,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val progress = uiState.learningProgress
    val percent = (progress * 100f).roundToInt()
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
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    size = 42.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.dashboard_progress_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (uiState.cardCount == 0) {
                            stringResource(R.string.dashboard_progress_empty)
                        } else {
                            pluralStringResource(
                                R.plurals.dashboard_progress_summary,
                                uiState.cardCount,
                                uiState.upToDateCount,
                                uiState.cardCount,
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                InfoPill(
                    text = stringResource(R.string.dashboard_progress_percent, percent),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            GradientProgressBar(progress = progress)
        }
    }
}

@Composable
private fun ReviewOverviewCard(
    uiState: DashboardUiState,
    onStartReviewClick: () -> Unit,
    onReviewQueueClick: () -> Unit,
    onReviewHistoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val hasDue = uiState.hasDueReviews
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = if (hasDue) RecallGlyphs.TARGET else RecallGlyphs.CHECK,
                    containerColor = if (hasDue) {
                        colors.purpleContainer
                    } else {
                        colors.tealContainer
                    },
                    contentColor = if (hasDue) {
                        colors.onPurpleContainer
                    } else {
                        colors.onTealContainer
                    },
                    size = 44.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.dashboard_review_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (hasDue) {
                            pluralStringResource(
                                R.plurals.review_due_count,
                                uiState.dueReviewCount,
                                uiState.dueReviewCount,
                            )
                        } else {
                            stringResource(R.string.dashboard_no_due_title)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                InfoPill(
                    text = stringResource(
                        if (hasDue) {
                            R.string.dashboard_review_ready_badge
                        } else {
                            R.string.dashboard_all_caught_up_badge
                        },
                    ),
                    containerColor = if (hasDue) {
                        colors.purpleContainer
                    } else {
                        colors.tealContainer
                    },
                    contentColor = if (hasDue) {
                        colors.onPurpleContainer
                    } else {
                        colors.onTealContainer
                    },
                )
            }
            Text(
                text = stringResource(
                    if (hasDue) {
                        R.string.dashboard_review_due_prompt
                    } else {
                        R.string.dashboard_no_due_message
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasDue) {
                GradientActionButton(
                    text = stringResource(R.string.dashboard_start_review),
                    onClick = onStartReviewClick,
                    modifier = Modifier.fillMaxWidth(),
                    leadingGlyph = RecallGlyphs.ROCKET,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.dashboard_review_queue),
                    onClick = onReviewQueueClick,
                    modifier = Modifier.weight(1f),
                    leadingGlyph = RecallGlyphs.LIST,
                )
                SecondaryActionButton(
                    text = stringResource(R.string.dashboard_review_history),
                    onClick = onReviewHistoryClick,
                    modifier = Modifier.weight(1f),
                    leadingGlyph = RecallGlyphs.HISTORY,
                )
            }
        }
    }
}

@Composable
private fun QuizOverviewCard(
    uiState: DashboardUiState,
    onQuizCenterClick: () -> Unit,
    onQuizHistoryClick: () -> Unit,
    onStatisticsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val statistics = uiState.statistics
    val hasAttempts = statistics.totalQuizAttempts > 0
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = RecallGlyphs.QUIZ,
                    containerColor = colors.purpleContainer,
                    contentColor = colors.onPurpleContainer,
                    size = 44.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.dashboard_quiz_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (hasAttempts) {
                            stringResource(
                                R.string.dashboard_quiz_accuracy,
                                statistics.overallQuizAccuracy
                                    .roundToInt()
                                    .coerceIn(0, 100),
                            )
                        } else {
                            stringResource(R.string.dashboard_quiz_no_attempts)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasAttempts) {
                    InfoPill(
                        text = pluralStringResource(
                            R.plurals.dashboard_quiz_attempts,
                            statistics.totalQuizAttempts,
                            statistics.totalQuizAttempts,
                        ),
                        containerColor = colors.tealContainer,
                        contentColor = colors.onTealContainer,
                    )
                }
            }
            if (!hasAttempts) {
                Text(
                    text = stringResource(R.string.dashboard_quiz_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GradientActionButton(
                text = stringResource(R.string.dashboard_quiz_open),
                onClick = onQuizCenterClick,
                modifier = Modifier.fillMaxWidth(),
                leadingGlyph = RecallGlyphs.QUIZ,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.quiz_center_history),
                    onClick = onQuizHistoryClick,
                    modifier = Modifier.weight(1f),
                    leadingGlyph = RecallGlyphs.HISTORY,
                )
                SecondaryActionButton(
                    text = stringResource(R.string.quiz_center_statistics),
                    onClick = onStatisticsClick,
                    modifier = Modifier.weight(1f),
                    leadingGlyph = RecallGlyphs.STATISTICS,
                )
            }
        }
    }
}

@Composable
private fun QuickActionsSection(
    onBrowseDecksClick: () -> Unit,
    onNewDeckClick: () -> Unit,
    onDocumentsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionHeader(title = stringResource(R.string.dashboard_quick_actions_title))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QuickActionCard(
                title = stringResource(R.string.dashboard_browse_decks),
                glyph = RecallGlyphs.BOOKS,
                containerColor = colors.blueContainer,
                contentColor = colors.onBlueContainer,
                onClick = onBrowseDecksClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            QuickActionCard(
                title = stringResource(R.string.dashboard_new_deck),
                glyph = RecallGlyphs.PLUS,
                containerColor = colors.tealContainer,
                contentColor = colors.onTealContainer,
                onClick = onNewDeckClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            QuickActionCard(
                title = stringResource(R.string.dashboard_documents),
                glyph = RecallGlyphs.DOCUMENT,
                containerColor = colors.purpleContainer,
                contentColor = colors.onPurpleContainer,
                onClick = onDocumentsClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun RecentDeckCard(
    summary: DeckSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    RecallCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
