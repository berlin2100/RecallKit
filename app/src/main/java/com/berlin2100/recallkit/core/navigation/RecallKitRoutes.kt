package com.berlin2100.recallkit.core.navigation

/**
 * Stable navigation routes and safe argument helpers for RecallKit.
 *
 * Route arguments use plain string placeholders and are parsed defensively so
 * malformed or missing values can never crash a destination. Identifiers are
 * positive database keys; builders reject non-positive ids immediately.
 */
object RecallKitRoutes {
    const val DASHBOARD = "dashboard"
    const val DECKS = "decks"
    const val DECKS_PATTERN = "decks?openCreate={openCreate}"
    const val DECK_DETAILS_PATTERN = "deck/{deckId}"
    const val FLASHCARD_EDITOR_PATTERN = "deck/{deckId}/card?flashcardId={flashcardId}"
    const val FLASHCARD_STUDY_PATTERN = "deck/{deckId}/study"
    const val REVIEW_QUEUE = "review"
    const val REVIEW_SESSION = "review/session"
    const val REVIEW_HISTORY = "review/history"
    const val DOCUMENTS = "documents"
    const val PDF_READER_PATTERN = "documents/{documentId}/reader"
    const val QUIZ_CENTER = "quiz"
    const val QUIZ_SESSION_PATTERN = "quiz/session/{deckId}?count={count}"
    const val QUIZ_HISTORY = "quiz/history"
    const val QUIZ_ATTEMPT_DETAIL_PATTERN = "quiz/attempt/{attemptId}"
    const val STATISTICS = "statistics"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val SEARCH_PATTERN = "search?deckId={deckId}"

    const val ARG_OPEN_CREATE = "openCreate"
    const val ARG_DECK_ID = "deckId"
    const val ARG_FLASHCARD_ID = "flashcardId"
    const val ARG_DOCUMENT_ID = "documentId"
    const val ARG_QUESTION_COUNT = "count"
    const val ARG_ATTEMPT_ID = "attemptId"

    const val DEFAULT_OPEN_CREATE = "false"
    const val DEFAULT_FLASHCARD_ID = "-1"
    const val DEFAULT_QUESTION_COUNT = 5
    const val DEFAULT_SEARCH_DECK_ID = "-1"

    fun decks(openCreate: Boolean = false): String =
        if (openCreate) "$DECKS?$ARG_OPEN_CREATE=true" else DECKS

    fun deckDetails(deckId: Long): String = "deck/${requirePositiveId("deckId", deckId)}"

    fun flashcardEditor(deckId: Long, flashcardId: Long? = null): String {
        val validDeckId = requirePositiveId("deckId", deckId)
        val base = "deck/$validDeckId/card"
        return if (flashcardId == null) {
            base
        } else {
            "$base?$ARG_FLASHCARD_ID=${requirePositiveId("flashcardId", flashcardId)}"
        }
    }

    fun flashcardStudy(deckId: Long): String = "deck/${requirePositiveId("deckId", deckId)}/study"

    fun reviewQueue(): String = REVIEW_QUEUE

    fun reviewSession(): String = REVIEW_SESSION

    fun reviewHistory(): String = REVIEW_HISTORY

    fun documents(): String = DOCUMENTS

    fun documentReader(documentId: Long): String =
        "documents/${requirePositiveId("documentId", documentId)}/reader"

    fun quizCenter(): String = QUIZ_CENTER

    fun quizSession(
        deckId: Long,
        questionCount: Int = DEFAULT_QUESTION_COUNT,
    ): String {
        val validDeckId = requirePositiveId("deckId", deckId)
        require(questionCount > 0) { "questionCount must be positive" }
        return "quiz/session/$validDeckId?$ARG_QUESTION_COUNT=$questionCount"
    }

    fun quizHistory(): String = QUIZ_HISTORY

    fun quizAttemptDetail(attemptId: Long): String =
        "quiz/attempt/${requirePositiveId("attemptId", attemptId)}"

    fun statistics(): String = STATISTICS

    fun settings(): String = SETTINGS

    fun search(deckId: Long? = null): String =
        if (deckId == null) {
            SEARCH
        } else {
            "$SEARCH?$ARG_DECK_ID=${requirePositiveId("deckId", deckId)}"
        }

    /** Parses a positive Long identifier, returning `null` for malformed values. */
    fun parsePositiveId(raw: String?): Long? =
        raw?.toLongOrNull()?.takeIf { it > 0L }

    /** Parses a positive question count, returning `null` for malformed values. */
    fun parseQuestionCount(raw: String?): Int? =
        raw?.toIntOrNull()?.takeIf { it > 0 }

    fun parseOpenCreate(raw: String?): Boolean =
        raw?.toBooleanStrictOrNull() ?: false

    private fun requirePositiveId(name: String, value: Long): Long {
        require(value > 0L) { "$name must be positive" }
        return value
    }
}
