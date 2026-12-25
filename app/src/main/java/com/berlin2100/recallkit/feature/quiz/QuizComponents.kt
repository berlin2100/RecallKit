package com.berlin2100.recallkit.feature.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.GradientProgressBar
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.theme.RecallTheme

internal enum class QuizOptionTone {
    NEUTRAL,
    CORRECT,
    INCORRECT,
    DIMMED,
}

/** Maps a question/selection pair to the feedback tone of an option. */
internal fun quizOptionTone(
    optionIndex: Int,
    correctOptionIndex: Int,
    selectedOptionIndex: Int?,
): QuizOptionTone = when {
    selectedOptionIndex == null -> QuizOptionTone.NEUTRAL
    optionIndex == correctOptionIndex -> QuizOptionTone.CORRECT
    optionIndex == selectedOptionIndex -> QuizOptionTone.INCORRECT
    else -> QuizOptionTone.DIMMED
}

/** Localized status badge text for an option after the quiz is answered. */
@Composable
internal fun quizOptionBadge(
    optionIndex: Int,
    correctOptionIndex: Int,
    selectedOptionIndex: Int?,
): String? {
    if (selectedOptionIndex == null) return null
    return when {
        optionIndex == correctOptionIndex && optionIndex == selectedOptionIndex ->
            stringResource(R.string.quiz_option_selected_correct_badge)
        optionIndex == correctOptionIndex ->
            stringResource(R.string.quiz_option_correct_badge)
        optionIndex == selectedOptionIndex ->
            stringResource(R.string.quiz_option_selected_wrong_badge)
        else -> null
    }
}

/**
 * One multiple-choice option. Clickable until answered, then rendered as a
 * read-only result card with explicit text badges (not color alone) so the
 * outcome stays understandable and accessible in light/dark themes.
 */
@Composable
internal fun QuizOptionCard(
    optionIndex: Int,
    text: String,
    badge: String?,
    tone: QuizOptionTone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = RecallTheme.colors
    val cardColors = when (tone) {
        QuizOptionTone.NEUTRAL -> CardDefaults.cardColors(
            containerColor = colors.cardSurface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
        QuizOptionTone.CORRECT -> CardDefaults.cardColors(
            containerColor = colors.tealContainer,
            contentColor = colors.onTealContainer,
        )
        QuizOptionTone.INCORRECT -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
        QuizOptionTone.DIMMED -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val badgeContainer = when (tone) {
        QuizOptionTone.NEUTRAL -> colors.blueContainer
        QuizOptionTone.CORRECT -> MaterialTheme.colorScheme.surface
        QuizOptionTone.INCORRECT -> MaterialTheme.colorScheme.surface
        QuizOptionTone.DIMMED -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val badgeContent = when (tone) {
        QuizOptionTone.NEUTRAL -> colors.onBlueContainer
        QuizOptionTone.CORRECT -> colors.onTealContainer
        QuizOptionTone.INCORRECT -> MaterialTheme.colorScheme.onErrorContainer
        QuizOptionTone.DIMMED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GradientIconBadge(
                    glyph = optionMarker(optionIndex),
                    containerColor = badgeContainer,
                    contentColor = badgeContent,
                    size = 32.dp,
                )
                Text(
                    text = text,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (badge != null) {
                InfoPill(
                    text = badge,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    contentColor = badgeContent,
                    glyph = if (tone == QuizOptionTone.CORRECT) {
                        RecallGlyphs.CHECK
                    } else {
                        RecallGlyphs.ERROR
                    },
                )
            }
        }
    }
    val accessibleModifier = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {
            if (badge != null) {
                stateDescription = badge
            }
        }
    if (onClick != null) {
        RecallCard(
            onClick = onClick,
            enabled = enabled,
            modifier = accessibleModifier,
            colors = cardColors,
        ) {
            content()
        }
    } else {
        RecallCard(
            modifier = accessibleModifier,
            colors = cardColors,
        ) {
            content()
        }
    }
}

/**
 * Reusable score summary used by the quiz result screen and attempt details.
 */
@Composable
internal fun QuizSummaryCard(
    deckTitle: String,
    completedAt: Long?,
    percentage: Double,
    correctCount: Int,
    incorrectCount: Int,
    totalQuestions: Int,
    modifier: Modifier = Modifier,
    glyph: String = RecallGlyphs.PARTY,
) {
    val colors = RecallTheme.colors
    val percent = roundedPercent(percentage)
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
                    glyph = glyph,
                    containerColor = colors.purpleContainer,
                    contentColor = colors.onPurpleContainer,
                    size = 46.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = deckTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (completedAt != null) {
                        Text(
                            text = stringResource(
                                R.string.quiz_history_completed_at,
                                formatQuizTimestamp(completedAt),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                InfoPill(
                    text = stringResource(R.string.percent_format, percent),
                    containerColor = colors.tealContainer,
                    contentColor = colors.onTealContainer,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.quiz_result_score_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.percent_format, percent),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                GradientProgressBar(
                    progress = (percent / 100f).coerceIn(0f, 1f),
                    modifier = Modifier.weight(1.5f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuizStat(
                    value = correctCount,
                    label = stringResource(R.string.quiz_summary_correct_label),
                    modifier = Modifier.weight(1f),
                )
                QuizStat(
                    value = incorrectCount,
                    label = stringResource(R.string.quiz_summary_incorrect_label),
                    modifier = Modifier.weight(1f),
                )
                QuizStat(
                    value = totalQuestions,
                    label = stringResource(R.string.quiz_summary_questions_label),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun QuizStat(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
