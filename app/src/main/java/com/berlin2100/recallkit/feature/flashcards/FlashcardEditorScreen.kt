package com.berlin2100.recallkit.feature.flashcards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.asMessage
import com.berlin2100.recallkit.core.ui.components.EmptyState
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientActionButton
import com.berlin2100.recallkit.core.ui.components.InfoPill
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.SecondaryActionButton
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground

@Composable
fun FlashcardEditorScreen(
    uiState: FlashcardEditorUiState,
    isEditing: Boolean,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onQuestionChange: (String) -> Unit,
    onAnswerChange: (String) -> Unit,
    onSave: () -> Unit,
    onSaved: () -> Unit,
    onSavedHandled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(uiState.saved) {
        if (uiState.saved) {
            onSavedHandled()
            onSaved()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(
                    if (isEditing) R.string.editor_edit_title else R.string.editor_new_title,
                ),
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
                    LoadingState(message = stringResource(R.string.loading_card))
                }
            }

            uiState.loadFailed -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = stringResource(R.string.error_load_card),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                    )
                }
            }

            uiState.deckMissing -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = stringResource(R.string.deck_missing_title),
                        message = stringResource(R.string.deck_missing_message),
                        actionLabel = stringResource(R.string.back),
                        onAction = onBackClick,
                        glyph = RecallGlyphs.DECK,
                    )
                }
            }

            uiState.cardMissing -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = stringResource(R.string.card_missing_title),
                        message = stringResource(R.string.card_missing_message),
                        actionLabel = stringResource(R.string.back),
                        onAction = onBackClick,
                        glyph = RecallGlyphs.NOTE,
                    )
                }
            }

            else -> {
                Column(
                    modifier = contentModifier
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (uiState.deckTitle.isNotBlank()) {
                        InfoPill(
                            text = uiState.deckTitle,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            glyph = RecallGlyphs.DECKS,
                        )
                    }
                    RecallCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            val fieldShape = MaterialTheme.shapes.medium
                            val fieldColors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                cursorColor = MaterialTheme.colorScheme.primary,
                            )
                            val questionError = uiState.questionError
                            OutlinedTextField(
                                value = uiState.question,
                                onValueChange = onQuestionChange,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !uiState.isSaving,
                                shape = fieldShape,
                                colors = fieldColors,
                                minLines = 3,
                                maxLines = 6,
                                isError = questionError != null,
                                label = { Text(text = stringResource(R.string.question_label)) },
                                placeholder = {
                                    Text(text = stringResource(R.string.question_placeholder))
                                },
                                supportingText = if (questionError != null) {
                                    { Text(text = questionError.asMessage()) }
                                } else {
                                    null
                                },
                            )
                            val answerError = uiState.answerError
                            OutlinedTextField(
                                value = uiState.answer,
                                onValueChange = onAnswerChange,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !uiState.isSaving,
                                shape = fieldShape,
                                colors = fieldColors,
                                minLines = 3,
                                maxLines = 8,
                                isError = answerError != null,
                                label = { Text(text = stringResource(R.string.answer_label)) },
                                placeholder = {
                                    Text(text = stringResource(R.string.answer_placeholder))
                                },
                                supportingText = if (answerError != null) {
                                    { Text(text = answerError.asMessage()) }
                                } else {
                                    null
                                },
                            )
                            if (uiState.saveFailed) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = RecallGlyphs.ERROR,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.clearAndSetSemantics {},
                                        )
                                        Text(
                                            text = stringResource(R.string.error_save_card),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    GradientActionButton(
                        text = stringResource(
                            if (uiState.isSaving) R.string.saving_card else R.string.save_card,
                        ),
                        onClick = onSave,
                        modifier = Modifier.fillMaxWidth(),
                        leadingGlyph = RecallGlyphs.SAVE,
                        loading = uiState.isSaving,
                    )
                    SecondaryActionButton(
                        text = stringResource(R.string.cancel),
                        onClick = onBackClick,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !uiState.isSaving,
                    )
                }
            }
        }
    }
}
