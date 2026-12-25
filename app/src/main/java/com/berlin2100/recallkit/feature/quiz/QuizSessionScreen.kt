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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientActionButton
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.GradientProgressBar
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SecondaryActionButton
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.QuizGrade
import com.berlin2100.recallkit.domain.model.QuizQuestion

@Composable
fun QuizSessionScreen(
    uiState: QuizSessionUiState,
    onBackClick: () -> Unit,
    onRetryLoad: () -> Unit,
    onSelectOption: (Int) -> Unit,
    onNext: () -> Unit,
    onRetrySave: () -> Unit,
    onRestart: () -> Unit,
    onHistoryClick: () -> Unit,
    onBackToCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fallbackTitle = stringResource(R.string.quiz_session_title)
    val screenTitle = uiState.quiz?.deckTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = screenTitle,
                onBackClick = onBackClick,
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)

        val currentGrade = uiState.grade
        val currentQuestion = uiState.currentQuestion
        when {
            uiState.isLoading -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingState(message = stringResource(R.string.quiz_generating))
                }
            }

            uiState.loadError != null -> {
                QuizLoadErrorContent(
                    loadError = uiState.loadError,
                    onRetryLoad = onRetryLoad,
                    onBackToCenterClick = onBackToCenterClick,
                    modifier = contentModifier,
                )
            }

            currentGrade != null && uiState.quiz != null -> {
                QuizResultContent(
                    uiState = uiState,
                    grade = currentGrade,
                    onRetrySave = onRetrySave,
                    onRestart = onRestart,
                    onHistoryClick = onHistoryClick,
                    onBackToCenterClick = onBackToCenterClick,
                    modifier = contentModifier,
                )
            }

            uiState.quiz != null && currentQuestion != null -> {
                QuizQuestionContent(
                    uiState = uiState,
                    question = currentQuestion,
                    onSelectOption = onSelectOption,
                    onNext = onNext,
                    modifier = contentModifier,
                )
            }

            else -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingState(message = stringResource(R.string.quiz_generating))
                }
            }
        }
    }
}

@Composable
private fun QuizLoadErrorContent(
    loadError: QuizLoadError,
    onRetryLoad: () -> Unit,
    onBackToCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    if (loadError == QuizLoadError.LOAD_FAILED) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            ErrorState(
                message = stringResource(R.string.quiz_load_failed),
                retryLabel = stringResource(R.string.retry),
                onRetry = onRetryLoad,
            )
        }
        return
    }
    val titleRes = when (loadError) {
        QuizLoadError.DECK_MISSING -> R.string.quiz_error_deck_missing_title
        QuizLoadError.INSUFFICIENT_CONTENT -> R.string.quiz_error_insufficient_title
        else -> R.string.quiz_error_invalid_title
    }
    val messageRes = when (loadError) {
        QuizLoadError.DECK_MISSING -> R.string.quiz_error_deck_missing_message
        QuizLoadError.INSUFFICIENT_CONTENT -> R.string.quiz_error_insufficient_message
        else -> R.string.quiz_error_invalid_message
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            title = stringResource(titleRes),
            message = stringResource(messageRes),
            actionLabel = stringResource(R.string.quiz_back_to_center),
            onAction = onBackToCenterClick,
            glyph = if (loadError == QuizLoadError.INSUFFICIENT_CONTENT) {
                RecallGlyphs.QUIZ
            } else {
                RecallGlyphs.ERROR
            },
            glyphContainerColor = if (loadError == QuizLoadError.INSUFFICIENT_CONTENT) {
                colors.purpleContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
            glyphContentColor = if (loadError == QuizLoadError.INSUFFICIENT_CONTENT) {
                colors.onPurpleContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            },
        )
    }
}

@Composable
private fun QuizQuestionContent(
    uiState: QuizSessionUiState,
    question: QuizQuestion,
    onSelectOption: (Int) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val selectedIndex = uiState.currentSelectedIndex
    val answered = uiState.isCurrentAnswered
    val isLast = uiState.isLastQuestion
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 8.dp,
            end = 16.dp,
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "progress") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.quiz_progress,
                        uiState.currentIndex + 1,
                        uiState.totalQuestions,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GradientProgressBar(progress = uiState.progressFraction)
            }
        }
        item(key = "question") {
            RecallCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GradientIconBadge(
                            glyph = RecallGlyphs.QUESTION,
                            containerColor = colors.blueContainer,
                            contentColor = colors.onBlueContainer,
                            size = 36.dp,
                        )
                        Text(
                            text = stringResource(R.string.quiz_question_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = question.question,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        itemsIndexed(
            items = question.options,
            key = { index, _ -> "option-$index" },
        ) { index, option ->
            QuizOptionCard(
                optionIndex = index,
                text = option,
                badge = quizOptionBadge(
                    optionIndex = index,
                    correctOptionIndex = question.correctOptionIndex,
                    selectedOptionIndex = selectedIndex,
                ),
                tone = quizOptionTone(
                    optionIndex = index,
                    correctOptionIndex = question.correctOptionIndex,
                    selectedOptionIndex = selectedIndex,
                ),
                onClick = if (answered) null else ({ onSelectOption(index) }),
                enabled = !answered,
            )
        }
        if (answered && selectedIndex != null) {
            item(key = "feedback") {
                QuizFeedbackCard(
                    question = question,
                    selectedOptionIndex = selectedIndex,
                    isCorrect = uiState.isCurrentCorrect,
                )
            }
        }
        item(key = "primary-action") {
            GradientActionButton(
                text = stringResource(
                    if (isLast) R.string.quiz_finish else R.string.quiz_next,
                ),
                onClick = onNext,
                enabled = answered && !uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
                leadingGlyph = if (isLast) RecallGlyphs.CHECK else null,
            )
        }
    }
}

@Composable
private fun QuizFeedbackCard(
    question: QuizQuestion,
    selectedOptionIndex: Int,
    isCorrect: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val containerColor = if (isCorrect) {
        colors.tealContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isCorrect) {
        colors.onTealContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    RecallCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GradientIconBadge(
                    glyph = if (isCorrect) RecallGlyphs.CHECK else RecallGlyphs.ERROR,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    contentColor = contentColor,
                    size = 34.dp,
                )
                Text(
                    text = stringResource(
                        if (isCorrect) {
                            R.string.quiz_feedback_correct_title
                        } else {
                            R.string.quiz_feedback_incorrect_title
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                )
            }
            if (isCorrect) {
                Text(
                    text = stringResource(R.string.quiz_feedback_correct_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.quiz_correct_answer,
                        question.correctAnswer,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                )
                question.options.getOrNull(selectedOptionIndex)?.let { selectedAnswer ->
                    Text(
                        text = stringResource(R.string.quiz_your_answer, selectedAnswer),
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizResultContent(
    uiState: QuizSessionUiState,
    grade: QuizGrade,
    onRetrySave: () -> Unit,
    onRestart: () -> Unit,
    onHistoryClick: () -> Unit,
    onBackToCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val quiz = uiState.quiz ?: return
    val attempt = uiState.completedAttempt
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 8.dp,
            end = 16.dp,
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "summary") {
            QuizSummaryCard(
                deckTitle = quiz.deckTitle,
                completedAt = attempt?.completedAt,
                percentage = grade.percentage,
                correctCount = grade.correctCount,
                incorrectCount = grade.incorrectCount,
                totalQuestions = grade.totalQuestions,
            )
        }
        when {
            uiState.isSaving -> {
                item(key = "saving") {
                    RecallCard(modifier = Modifier.fillMaxWidth()) {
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
                            )
                            Text(
                                text = stringResource(R.string.quiz_saving),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            uiState.saveFailed -> {
                item(key = "save-failed") {
                    RecallCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.quiz_save_failed),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            GradientActionButton(
                                text = stringResource(R.string.quiz_retry_save),
                                onClick = onRetrySave,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            attempt != null -> {
                item(key = "saved") {
                    RecallCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        colors = CardDefaults.cardColors(
                            containerColor = colors.tealContainer,
                            contentColor = colors.onTealContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GradientIconBadge(
                                glyph = RecallGlyphs.CHECK,
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                contentColor = colors.onTealContainer,
                                size = 32.dp,
                            )
                            Text(
                                text = stringResource(R.string.quiz_result_saved),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onTealContainer,
                            )
                        }
                    }
                }
            }
        }
        if (attempt != null && !uiState.isSaving && !uiState.saveFailed) {
            item(key = "actions") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GradientActionButton(
                        text = stringResource(R.string.quiz_restart),
                        onClick = onRestart,
                        modifier = Modifier.fillMaxWidth(),
                        leadingGlyph = RecallGlyphs.PARTY,
                    )
                    SecondaryActionButton(
                        text = stringResource(R.string.quiz_result_view_history),
                        onClick = onHistoryClick,
                        modifier = Modifier.fillMaxWidth(),
                        leadingGlyph = RecallGlyphs.HISTORY,
                    )
                    SecondaryActionButton(
                        text = stringResource(R.string.quiz_result_back_center),
                        onClick = onBackToCenterClick,
                        modifier = Modifier.fillMaxWidth(),
                        leadingGlyph = RecallGlyphs.HOME,
                    )
                }
            }
        }
    }
}
