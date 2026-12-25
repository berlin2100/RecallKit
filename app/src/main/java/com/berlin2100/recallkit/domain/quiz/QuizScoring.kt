package com.berlin2100.recallkit.domain.quiz

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.QuizGrade
import com.berlin2100.recallkit.domain.model.QuizQuestion
import com.berlin2100.recallkit.domain.model.QuizQuestionOutcome

/**
 * Pure answer evaluation and scoring. Inputs are validated so corrupt or
 * malformed submissions cannot be persisted as completed attempts.
 */
object QuizScoring {

    /** Percentage in the range `0.0..100.0`; `0` questions yields `0.0`. */
    fun percentage(correctCount: Int, totalQuestions: Int): Double {
        require(correctCount >= 0) { "correctCount must not be negative" }
        require(totalQuestions >= 0) { "totalQuestions must not be negative" }
        require(correctCount <= totalQuestions) {
            "correctCount must not exceed totalQuestions"
        }
        if (totalQuestions == 0) return 0.0
        return correctCount.toDouble() * 100.0 / totalQuestions.toDouble()
    }

    /** Evaluates one selected option against a valid question. */
    fun evaluate(
        question: QuizQuestion,
        selectedOptionIndex: Int,
    ): QuizQuestionOutcome {
        validateQuestion(question)
        if (selectedOptionIndex !in question.options.indices) {
            throw ValidationException(ValidationError.INVALID_QUIZ_OPTION_INDEX)
        }
        return QuizQuestionOutcome(
            question = question,
            selectedOptionIndex = selectedOptionIndex,
            selectedAnswer = question.options[selectedOptionIndex],
            isCorrect = selectedOptionIndex == question.correctOptionIndex,
        )
    }

    /**
     * Grades all questions in order. [selectedOptionIndices] must contain one
     * valid option index per question; otherwise validation fails.
     */
    fun grade(
        questions: List<QuizQuestion>,
        selectedOptionIndices: List<Int>,
    ): QuizGrade {
        if (questions.isEmpty() || questions.size != selectedOptionIndices.size) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        val outcomes = questions.mapIndexed { index, question ->
            evaluate(question, selectedOptionIndices[index])
        }
        val total = outcomes.size
        val correct = outcomes.count { it.isCorrect }
        return QuizGrade(
            outcomes = outcomes,
            totalQuestions = total,
            correctCount = correct,
            incorrectCount = total - correct,
            percentage = percentage(correct, total),
        )
    }

    /** Validates that a generated question still satisfies the quiz rules. */
    fun validateQuestion(question: QuizQuestion) {
        if (question.question.isBlank()) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        if (question.options.size != QuizRules.OPTIONS_PER_QUESTION) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        if (question.options.any { it.isBlank() }) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        val distinctOptions = question.options
            .map { QuizRules.normalize(it) }
            .toSet()
            .size
        if (distinctOptions != QuizRules.OPTIONS_PER_QUESTION) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        if (question.correctOptionIndex !in question.options.indices) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        val correctOptionText = question.options[question.correctOptionIndex]
        if (QuizRules.normalize(correctOptionText) !=
            QuizRules.normalize(question.correctAnswer)
        ) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
    }
}
