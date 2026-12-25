package com.berlin2100.recallkit.domain.exception

/**
 * Business validation failures. The enum keeps the domain independent of
 * Android string resources; presentation layers map each value to a message.
 */
enum class ValidationError {
    BLANK_DECK_TITLE,
    BLANK_QUESTION,
    BLANK_ANSWER,
    INVALID_DECK_ID,
    INVALID_FLASHCARD_ID,
    INVALID_REVIEW_QUALITY,
    INVALID_REVIEW_STATE,
    INVALID_HISTORY_LIMIT,
    INVALID_DOCUMENT_ID,
    INVALID_PAGE_INDEX,
    INVALID_PAGE_COUNT,
    INVALID_QUESTION_COUNT,
    INSUFFICIENT_QUIZ_CARDS,
    INVALID_QUIZ_SUBMISSION,
    INVALID_QUIZ_OPTION_INDEX,
}

class ValidationException(val error: ValidationError) : IllegalArgumentException(error.name)

class NotFoundException(message: String) : NoSuchElementException(message)

/**
 * Wraps low-level persistence failures so Room/SQLite types do not leak into
 * the domain or presentation layers.
 */
class DataAccessException(message: String, cause: Throwable? = null) : Exception(message, cause)
