package com.berlin2100.recallkit.domain.model

/**
 * Eligibility summary for one deck in the Quiz Center.
 *
 * [eligibleQuestionCount] counts cards with a non-blank question and answer
 * after duplicate questions (case/whitespace-insensitive) are collapsed.
 * [distinctAnswerCount] counts unique normalized answers across all usable
 * cards. A quiz needs at least one unique eligible question and enough unique
 * answers to build three distinct distractors for every question.
 */
data class QuizDeckOption(
    val deckId: Long,
    val deckTitle: String,
    val description: String,
    val totalCardCount: Int,
    val eligibleQuestionCount: Int,
    val distinctAnswerCount: Int,
    val canGenerate: Boolean,
) {
    /** Maximum selectable question count, or `0` when the deck is ineligible. */
    val maxQuestions: Int
        get() = if (canGenerate) eligibleQuestionCount else 0
}

/**
 * One generated multiple-choice question. [options] always contains four
 * distinct options; [correctOptionIndex] points at the single correct answer
 * and [correctAnswer] is the same answer text for persistence and review.
 */
data class QuizQuestion(
    val flashcardId: Long?,
    val question: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val correctAnswer: String,
)

/**
 * A freshly generated quiz ready to be answered. The generation timestamp is
 * captured once and later persisted as the attempt's start time.
 */
data class GeneratedQuiz(
    val deckId: Long,
    val deckTitle: String,
    val startedAt: Long,
    val questions: List<QuizQuestion>,
)

/**
 * Completed quiz input for persistence: generated questions paired with the
 * selected option index for each question in the same order.
 */
data class QuizSubmission(
    val deckId: Long,
    val deckTitle: String,
    val startedAt: Long,
    val questions: List<QuizQuestion>,
    val selectedOptionIndices: List<Int>,
)

/** Evaluated result of answering one quiz question. */
data class QuizQuestionOutcome(
    val question: QuizQuestion,
    val selectedOptionIndex: Int,
    val selectedAnswer: String,
    val isCorrect: Boolean,
) {
    val correctOptionIndex: Int
        get() = question.correctOptionIndex

    val correctAnswer: String
        get() = question.correctAnswer
}

/**
 * Complete grade for a quiz. [percentage] is calculated from the answer
 * totals (0.0 when there are no questions) and stored with the attempt.
 */
data class QuizGrade(
    val outcomes: List<QuizQuestionOutcome>,
    val totalQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val percentage: Double,
)

/**
 * Persisted summary of one completed quiz attempt. [deckId] is nullable
 * because deleting a deck clears the reference while preserving the snapshot
 * [deckTitle] and the rest of the historical record.
 */
data class QuizAttempt(
    val id: Long,
    val deckId: Long?,
    val deckTitle: String,
    val startedAt: Long,
    val completedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val percentage: Double,
)

/**
 * One stored question from a completed attempt, including the option snapshot
 * and the selected/correct answers for history inspection.
 */
data class QuizAttemptQuestion(
    val id: Long,
    val attemptId: Long,
    val flashcardId: Long?,
    val orderIndex: Int,
    val questionText: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val selectedOptionIndex: Int,
    val correctAnswer: String,
    val selectedAnswer: String,
    val isCorrect: Boolean,
)

/** A completed attempt together with its ordered question records. */
data class QuizAttemptDetail(
    val attempt: QuizAttempt,
    val questions: List<QuizAttemptQuestion>,
)
