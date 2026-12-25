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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SectionHeader
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.model.QuizAttemptQuestion

@Composable
fun QuizAttemptDetailScreen(
    uiState: QuizAttemptDetailUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onBackToHistoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.quiz_attempt_title),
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
                    LoadingState(message = stringResource(R.string.quiz_attempt_loading))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.quiz_attempt_error),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                    )
                }
            }

            uiState.notFound || uiState.detail == null -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = stringResource(R.string.quiz_attempt_missing_title),
                        message = stringResource(R.string.quiz_attempt_missing_message),
                        actionLabel = stringResource(R.string.quiz_attempt_back_history),
                        onAction = onBackToHistoryClick,
                        glyph = RecallGlyphs.QUIZ,
                        glyphContainerColor = RecallTheme.colors.purpleContainer,
                        glyphContentColor = RecallTheme.colors.onPurpleContainer,
                    )
                }
            }

            else -> {
                val detail = uiState.detail
                QuizAttemptDetailContent(
                    detail = detail,
                    modifier = contentModifier,
                )
            }
        }
    }
}

@Composable
private fun QuizAttemptDetailContent(
    detail: QuizAttemptDetail,
    modifier: Modifier = Modifier,
) {
    val attempt = detail.attempt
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
                deckTitle = attempt.deckTitle,
                completedAt = attempt.completedAt,
                percentage = attempt.percentage,
                correctCount = attempt.correctCount,
                incorrectCount = attempt.incorrectCount,
                totalQuestions = attempt.totalQuestions,
                glyph = RecallGlyphs.HISTORY,
            )
        }
        item(key = "questions-heading") {
            SectionHeader(
                title = stringResource(R.string.quiz_attempt_questions_heading),
            )
        }
        itemsIndexed(
            items = detail.questions,
            key = { _, question -> question.id },
        ) { index, question ->
            QuizAttemptQuestionItem(
                index = index,
                question = question,
            )
        }
    }
}

@Composable
private fun QuizAttemptQuestionItem(
    index: Int,
    question: QuizAttemptQuestion,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GradientIconBadge(
                glyph = RecallGlyphs.QUESTION,
                containerColor = colors.blueContainer,
                contentColor = colors.onBlueContainer,
                size = 32.dp,
            )
            Text(
                text = stringResource(R.string.quiz_question_number, index + 1),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            InfoPill(
                text = stringResource(
                    if (question.isCorrect) {
                        R.string.quiz_answer_status_correct
                    } else {
                        R.string.quiz_answer_status_incorrect
                    },
                ),
                containerColor = if (question.isCorrect) {
                    colors.tealContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                contentColor = if (question.isCorrect) {
                    colors.onTealContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                },
                glyph = if (question.isCorrect) RecallGlyphs.CHECK else RecallGlyphs.ERROR,
            )
        }
        Text(
            text = question.questionText,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        question.options.forEachIndexed { optionIndex, optionText ->
            QuizOptionCard(
                optionIndex = optionIndex,
                text = optionText,
                badge = quizOptionBadge(
                    optionIndex = optionIndex,
                    correctOptionIndex = question.correctOptionIndex,
                    selectedOptionIndex = question.selectedOptionIndex,
                ),
                tone = quizOptionTone(
                    optionIndex = optionIndex,
                    correctOptionIndex = question.correctOptionIndex,
                    selectedOptionIndex = question.selectedOptionIndex,
                ),
            )
        }
    }
}
