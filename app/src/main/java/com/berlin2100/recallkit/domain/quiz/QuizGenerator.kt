package com.berlin2100.recallkit.domain.quiz

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.model.QuizQuestion
import java.util.Locale
import kotlin.random.Random

/** Shared quiz content rules used by generation, scoring, and presentation. */
object QuizRules {
    const val OPTIONS_PER_QUESTION = 4
    const val DISTRACTORS_PER_QUESTION = 3
    const val MIN_DISTINCT_ANSWERS = OPTIONS_PER_QUESTION
    const val DEFAULT_QUESTION_COUNT = 5

    private val whitespace = Regex("\\s+")

    /**
     * Normalizes text for duplicate detection and answer comparison:
     * trims, collapses internal whitespace, and lowercases with [Locale.ROOT].
     */
    fun normalize(text: String): String =
        text.trim().replace(whitespace, " ").lowercase(Locale.ROOT)
}

/** Result of checking how many usable quiz questions a deck can supply. */
data class QuizEligibility(
    val eligibleQuestionCount: Int,
    val distinctAnswerCount: Int,
) {
    val canGenerate: Boolean
        get() = eligibleQuestionCount > 0 &&
            distinctAnswerCount >= QuizRules.MIN_DISTINCT_ANSWERS
}

/**
 * Pure, deterministic-when-given-a-seeded-[Random] quiz generator.
 *
 * Generation rules:
 * - Only cards with non-blank questions and answers are considered.
 * - Duplicate questions (normalized) are collapsed, keeping the first card in
 *   input order, so no question can repeat within an attempt.
 * - A quiz requires at least four distinct normalized answers in the deck so
 *   every question can have three distinct distractors.
 * - Question order and option order are shuffled; the correct answer is used
 *   exactly once and never as a distractor.
 */
class QuizGenerator {

    fun analyze(cards: List<Flashcard>): QuizEligibility {
        val valid = cards.filter(::isUsableCard)
        val uniqueQuestions = valid.map { QuizRules.normalize(it.question) }.toSet().size
        val uniqueAnswers = valid.map { QuizRules.normalize(it.answer) }.toSet().size
        return QuizEligibility(
            eligibleQuestionCount = uniqueQuestions,
            distinctAnswerCount = uniqueAnswers,
        )
    }

    fun generate(
        deckId: Long,
        deckTitle: String,
        cards: List<Flashcard>,
        questionCount: Int,
        startedAt: Long,
        random: Random = Random.Default,
    ): GeneratedQuiz {
        if (deckId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DECK_ID)
        }
        if (questionCount <= 0) {
            throw ValidationException(ValidationError.INVALID_QUESTION_COUNT)
        }
        if (startedAt < 0L) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }

        val validCards = cards.filter(::isUsableCard)
        val uniqueQuestionCards = LinkedHashMap<String, Flashcard>()
        for (card in validCards) {
            uniqueQuestionCards.putIfAbsent(QuizRules.normalize(card.question), card)
        }
        val answerPool = LinkedHashMap<String, String>()
        for (card in validCards) {
            answerPool.putIfAbsent(QuizRules.normalize(card.answer), card.answer.trim())
        }
        val eligibility = QuizEligibility(
            eligibleQuestionCount = uniqueQuestionCards.size,
            distinctAnswerCount = answerPool.size,
        )
        if (!eligibility.canGenerate || questionCount > eligibility.eligibleQuestionCount) {
            throw ValidationException(ValidationError.INSUFFICIENT_QUIZ_CARDS)
        }

        val selectedCards = uniqueQuestionCards.values
            .toList()
            .shuffled(random)
            .take(questionCount)

        val questions = selectedCards.map { card ->
            val correctAnswer = card.answer.trim()
            val correctKey = QuizRules.normalize(correctAnswer)
            val distractors = answerPool.entries
                .filter { it.key != correctKey }
                .map { it.value }
                .shuffled(random)
                .take(QuizRules.DISTRACTORS_PER_QUESTION)
            if (distractors.size < QuizRules.DISTRACTORS_PER_QUESTION) {
                throw ValidationException(ValidationError.INSUFFICIENT_QUIZ_CARDS)
            }

            val optionsWithFlags = buildList {
                add(correctAnswer to true)
                distractors.forEach { add(it to false) }
            }.shuffled(random)
            val correctOptionIndex = optionsWithFlags.indexOfFirst { it.second }
            QuizQuestion(
                flashcardId = card.id.takeIf { it > 0L },
                question = card.question.trim(),
                options = optionsWithFlags.map { it.first },
                correctOptionIndex = correctOptionIndex,
                correctAnswer = correctAnswer,
            )
        }

        return GeneratedQuiz(
            deckId = deckId,
            deckTitle = deckTitle.trim(),
            startedAt = startedAt,
            questions = questions,
        )
    }

    private fun isUsableCard(card: Flashcard): Boolean =
        card.question.isNotBlank() && card.answer.isNotBlank()
}
