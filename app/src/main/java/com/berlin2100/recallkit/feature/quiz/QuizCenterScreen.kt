package com.berlin2100.recallkit.feature.quiz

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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.berlin2100.recallkit.core.ui.components.SectionHeader
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.QuizDeckOption

@Composable
fun QuizCenterScreen(
    uiState: QuizCenterUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onSelectDeck: (Long) -> Unit,
    onIncrementQuestionCount: () -> Unit,
    onDecrementQuestionCount: () -> Unit,
    onStartQuiz: (deckId: Long, questionCount: Int) -> Unit,
    onHistoryClick: () -> Unit,
    onStatisticsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.quiz_center_title),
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
                    LoadingState(message = stringResource(R.string.quiz_center_loading))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.quiz_center_error),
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
                        title = stringResource(R.string.quiz_center_empty_title),
                        message = stringResource(R.string.quiz_center_empty_message),
                        actionLabel = stringResource(R.string.quiz_center_back_dashboard),
                        onAction = onBackClick,
                        glyph = RecallGlyphs.QUIZ,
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
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "intro") {
                        QuizCenterIntroCard(
                            onHistoryClick = onHistoryClick,
                            onStatisticsClick = onStatisticsClick,
                        )
                    }
                    item(key = "choose-heading") {
                        SectionHeader(
                            title = stringResource(R.string.quiz_center_choose_deck),
                        )
                    }
                    items(
                        items = uiState.decks,
                        key = { option -> option.deckId },
                    ) { option ->
                        QuizDeckCard(
                            option = option,
                            selected = option.deckId == uiState.selectedDeckId,
                            onClick = { onSelectDeck(option.deckId) },
                        )
                    }
                    item(key = "question-count") {
                        QuestionCountCard(
                            uiState = uiState,
                            onIncrement = onIncrementQuestionCount,
                            onDecrement = onDecrementQuestionCount,
                            onStartQuiz = onStartQuiz,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizCenterIntroCard(
    onHistoryClick: () -> Unit,
    onStatisticsClick: () -> Unit,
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
                        text = stringResource(R.string.quiz_center_intro_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.quiz_center_intro_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.quiz_center_history),
                    onClick = onHistoryClick,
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
private fun QuizDeckCard(
    option: QuizDeckOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val cardColors = if (selected) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    } else {
        CardDefaults.cardColors(
            containerColor = colors.cardSurface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
    }
    RecallCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics { this.selected = selected },
        colors = cardColors,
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
                    glyph = RecallGlyphs.QUIZ,
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        colors.blueContainer
                    },
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        colors.onBlueContainer
                    },
                    size = 42.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = option.deckTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (option.description.isNotBlank()) {
                        Text(
                            text = option.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (selected) {
                    InfoPill(
                        text = stringResource(R.string.quiz_center_selected_badge),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        glyph = RecallGlyphs.CHECK,
                    )
                }
            }
            InfoPill(
                text = pluralStringResource(
                    R.plurals.card_count,
                    option.totalCardCount,
                    option.totalCardCount,
                ),
                containerColor = colors.blueContainer,
                contentColor = colors.onBlueContainer,
                glyph = RecallGlyphs.CARDS,
            )
            if (option.canGenerate) {
                Text(
                    text = pluralStringResource(
                        R.plurals.quiz_deck_ready_count,
                        option.eligibleQuestionCount,
                        option.eligibleQuestionCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = pluralStringResource(
                        R.plurals.quiz_eligible_questions,
                        option.eligibleQuestionCount,
                        option.eligibleQuestionCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (option.eligibleQuestionCount == 0) {
                        stringResource(R.string.quiz_ineligible_no_questions)
                    } else {
                        stringResource(
                            R.string.quiz_ineligible_few_answers,
                            option.distinctAnswerCount,
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun QuestionCountCard(
    uiState: QuizCenterUiState,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onStartQuiz: (deckId: Long, questionCount: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val selectedDeck = uiState.selectedDeck
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selectedDeck == null) {
                Text(
                    text = stringResource(R.string.quiz_center_question_count_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.quiz_center_select_deck_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            Text(
                text = stringResource(R.string.quiz_center_question_count_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (selectedDeck.canGenerate) {
                Text(
                    text = stringResource(
                        R.string.quiz_center_question_count_hint,
                        selectedDeck.maxQuestions,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val decrementLabel = stringResource(
                        R.string.quiz_center_decrease_questions_cd,
                    )
                    IconButton(
                        onClick = onDecrement,
                        enabled = uiState.questionCount > 1,
                        modifier = Modifier.semantics {
                            contentDescription = decrementLabel
                        },
                    ) {
                        Text(
                            text = "−",
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (uiState.questionCount > 1) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.quiz_center_question_count_value,
                            uiState.questionCount,
                            selectedDeck.maxQuestions,
                        ),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val incrementLabel = stringResource(
                        R.string.quiz_center_increase_questions_cd,
                    )
                    IconButton(
                        onClick = onIncrement,
                        enabled = uiState.questionCount < selectedDeck.maxQuestions,
                        modifier = Modifier.semantics {
                            contentDescription = incrementLabel
                        },
                    ) {
                        Text(
                            text = "+",
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (uiState.questionCount < selectedDeck.maxQuestions) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.quiz_center_not_ready_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GradientActionButton(
                text = stringResource(R.string.quiz_center_start),
                onClick = {
                    if (uiState.canStart) {
                        onStartQuiz(selectedDeck.deckId, uiState.questionCount)
                    }
                },
                enabled = uiState.canStart,
                modifier = Modifier.fillMaxWidth(),
                leadingGlyph = RecallGlyphs.ROCKET,
            )
        }
    }
}
