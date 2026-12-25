package com.berlin2100.recallkit.feature.flashcards

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientActionButton
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.GradientProgressBar
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SecondaryActionButton
import com.berlin2100.recallkit.core.ui.components.TonalActionButton
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.Flashcard

@Composable
fun FlashcardStudyScreen(
    uiState: FlashcardStudyUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onToggleAnswer: () -> Unit,
    onPreviousCard: () -> Unit,
    onNextCard: () -> Unit,
    onDone: () -> Unit,
    onAddCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val deck = uiState.deck
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = deck?.title ?: stringResource(R.string.study_fallback_title),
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
                    LoadingState(message = stringResource(R.string.loading_study))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.error_load_study),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                    )
                }
            }

            deck == null -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = stringResource(R.string.deck_missing_title),
                        message = stringResource(R.string.deck_missing_message),
                        actionLabel = stringResource(R.string.back_to_decks),
                        onAction = onBackClick,
                        glyph = RecallGlyphs.DECK,
                    )
                }
            }

            uiState.cards.isEmpty() -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = stringResource(R.string.study_empty_title),
                        message = stringResource(R.string.study_empty_message),
                        actionLabel = stringResource(R.string.study_add_card),
                        onAction = onAddCardClick,
                        secondaryActionLabel = stringResource(R.string.study_back_to_deck),
                        onSecondaryAction = onBackClick,
                        glyph = RecallGlyphs.CARDS,
                    )
                }
            }

            else -> {
                val card = uiState.currentCard
                if (card != null) {
                    StudyContent(
                        uiState = uiState,
                        card = card,
                        onToggleAnswer = onToggleAnswer,
                        onPreviousCard = onPreviousCard,
                        onNextCard = onNextCard,
                        onDone = onDone,
                        modifier = contentModifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyContent(
    uiState: FlashcardStudyUiState,
    card: Flashcard,
    onToggleAnswer: () -> Unit,
    onPreviousCard: () -> Unit,
    onNextCard: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = uiState.cards.size
    val position = uiState.currentIndex + 1
    val revealLabel = stringResource(R.string.study_reveal_cd)
    val rotation by animateFloatAsState(
        targetValue = if (uiState.isAnswerRevealed) 180f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "studyCardFlip",
    )
    val showBack = rotation > 90f
    val shape = MaterialTheme.shapes.extraLarge
    val colors = RecallTheme.colors

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.study_progress, position, total),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GradientProgressBar(progress = position.toFloat() / total.toFloat())

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 12f * density
                }
                .shadow(elevation = 3.dp, shape = shape, clip = false)
                .clip(shape)
                .background(
                    if (showBack) {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer,
                            ),
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                colors.cardSurface,
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            ),
                        )
                    },
                )
                .clickable(
                    onClickLabel = revealLabel,
                    onClick = onToggleAnswer,
                ),
        ) {
            if (showBack) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationY = 180f },
                ) {
                    StudyAnswerFace(card = card)
                }
            } else {
                StudyQuestionFace(card = card)
            }
        }

        if (uiState.isAnswerRevealed) {
            SecondaryActionButton(
                text = stringResource(R.string.study_hide_answer),
                onClick = onToggleAnswer,
                modifier = Modifier.fillMaxWidth(),
                leadingGlyph = RecallGlyphs.HIDE,
            )
        } else {
            GradientActionButton(
                text = stringResource(R.string.study_show_answer),
                onClick = onToggleAnswer,
                modifier = Modifier.fillMaxWidth(),
                leadingGlyph = RecallGlyphs.EYE,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SecondaryActionButton(
                text = stringResource(R.string.study_previous),
                onClick = onPreviousCard,
                modifier = Modifier.weight(1f),
                enabled = uiState.hasPrevious,
            )
            if (uiState.hasNext) {
                TonalActionButton(
                    text = stringResource(R.string.study_next),
                    onClick = onNextCard,
                    modifier = Modifier.weight(1f),
                )
            } else {
                TonalActionButton(
                    text = stringResource(R.string.study_finish),
                    onClick = onDone,
                    modifier = Modifier.weight(1f),
                    leadingGlyph = RecallGlyphs.CHECK,
                )
            }
        }
    }
}

@Composable
private fun StudyQuestionFace(
    card: Flashcard,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val scrollState = rememberScrollState()
    LaunchedEffect(card.id) { scrollState.scrollTo(0) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GradientIconBadge(
                glyph = RecallGlyphs.QUESTION,
                containerColor = colors.blueContainer,
                contentColor = colors.onBlueContainer,
                size = 40.dp,
            )
            Text(
                text = stringResource(R.string.study_question_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = card.question,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = RecallGlyphs.HINT,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                Text(
                    text = stringResource(R.string.study_answer_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun StudyAnswerFace(
    card: Flashcard,
    modifier: Modifier = Modifier,
) {
    val colors = RecallTheme.colors
    val scrollState = rememberScrollState()
    LaunchedEffect(card.id) { scrollState.scrollTo(0) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GradientIconBadge(
                glyph = RecallGlyphs.ANSWER,
                containerColor = colors.cardSurface,
                contentColor = MaterialTheme.colorScheme.primary,
                size = 40.dp,
            )
            Text(
                text = stringResource(R.string.study_answer_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = card.question,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = colors.cardSurface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 1.dp,
            ) {
                Text(
                    text = card.answer,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
