package com.berlin2100.recallkit.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.domain.exception.ValidationError

/**
 * Maps domain validation errors to user-facing, localized messages.
 */
@Composable
fun ValidationError.asMessage(): String = stringResource(
    when (this) {
        ValidationError.BLANK_DECK_TITLE -> R.string.error_deck_title_required
        ValidationError.BLANK_QUESTION -> R.string.error_question_required
        ValidationError.BLANK_ANSWER -> R.string.error_answer_required
        ValidationError.INVALID_DECK_ID -> R.string.error_invalid_deck
        ValidationError.INVALID_FLASHCARD_ID -> R.string.error_invalid_card
        ValidationError.INVALID_REVIEW_QUALITY -> R.string.error_invalid_rating
        ValidationError.INVALID_REVIEW_STATE -> R.string.error_invalid_review_state
        ValidationError.INVALID_HISTORY_LIMIT -> R.string.error_invalid_history_limit
        ValidationError.INVALID_DOCUMENT_ID -> R.string.error_invalid_document
        ValidationError.INVALID_PAGE_INDEX -> R.string.error_invalid_page_index
        ValidationError.INVALID_PAGE_COUNT -> R.string.error_invalid_page_count
        ValidationError.INVALID_QUESTION_COUNT -> R.string.error_invalid_question_count
        ValidationError.INSUFFICIENT_QUIZ_CARDS -> R.string.error_insufficient_quiz_cards
        ValidationError.INVALID_QUIZ_SUBMISSION -> R.string.error_invalid_quiz_submission
        ValidationError.INVALID_QUIZ_OPTION_INDEX -> R.string.error_invalid_quiz_option
    },
)
