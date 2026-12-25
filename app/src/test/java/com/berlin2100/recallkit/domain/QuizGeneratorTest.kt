package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.quiz.QuizGenerator
import com.berlin2100.recallkit.domain.quiz.QuizRules
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizGeneratorTest {

    private val generator = QuizGenerator()

    private fun card(
        id: Long,
        question: String,
        answer: String,
        deckId: Long = 1L,
    ) = Flashcard(
        id = id,
        deckId = deckId,
        question = question,
        answer = answer,
        createdAt = id * 10L,
        updatedAt = id * 10L,
    )

    private fun readyCards(count: Int = 8): List<Flashcard> =
        List(count) { index ->
            val number = index + 1
            card(
                id = number.toLong(),
                question = "Question $number",
                answer = "Answer $number",
            )
        }

    @Test
    fun normalizeTrimsCollapsesWhitespaceAndLowercases() {
        assertEquals("yes no", QuizRules.normalize("  YES\t  No \n"))
        assertEquals("a b c", QuizRules.normalize("A   B\tC"))
        assertEquals("", QuizRules.normalize("   \t\n"))
        assertEquals("answer", QuizRules.normalize("ANSWER"))
    }

    @Test
    fun analyzeCountsEligibleQuestionsAndDistinctAnswersIgnoringBlanksAndDuplicates() {
        val cards = listOf(
            card(1, "Q one", "Alpha"),
            card(2, "  q   ONE ", " alpha "),
            card(3, "Q two", "Beta"),
            card(4, "Q three", "Gamma"),
            card(5, "Q four", "Delta"),
            card(6, "   ", "Blank question"),
            card(7, "Blank answer", "   "),
        )

        val eligibility = generator.analyze(cards)

        assertEquals(4, eligibility.eligibleQuestionCount)
        assertEquals(4, eligibility.distinctAnswerCount)
        assertTrue(eligibility.canGenerate)
    }

    @Test
    fun analyzeMarksDeckWithoutEligibleCardsIneligible() {
        val empty = generator.analyze(emptyList())
        assertEquals(0, empty.eligibleQuestionCount)
        assertEquals(0, empty.distinctAnswerCount)
        assertFalse(empty.canGenerate)

        val blanks = generator.analyze(
            listOf(
                card(1, "", "Answer"),
                card(2, "Question", "   "),
                card(3, " ", "\t"),
            ),
        )
        assertEquals(0, blanks.eligibleQuestionCount)
        assertEquals(0, blanks.distinctAnswerCount)
        assertFalse(blanks.canGenerate)
    }

    @Test
    fun analyzeRequiresAtLeastFourDistinctNormalizedAnswers() {
        val eligibility = generator.analyze(
            listOf(
                card(1, "Q1", "Same"),
                card(2, "Q2", " same "),
                card(3, "Q3", "Other"),
                card(4, "Q4", "Third"),
            ),
        )

        assertEquals(4, eligibility.eligibleQuestionCount)
        assertEquals(3, eligibility.distinctAnswerCount)
        assertFalse(eligibility.canGenerate)
    }

    @Test
    fun analyzeMarksDeckReadyWhenRulesAreSatisfied() {
        val eligibility = generator.analyze(readyCards(count = 4))

        assertEquals(4, eligibility.eligibleQuestionCount)
        assertEquals(4, eligibility.distinctAnswerCount)
        assertTrue(eligibility.canGenerate)
    }

    @Test
    fun generateProducesRequestedQuestionsWithFourDistinctOptionsAndValidCorrectAnswer() {
        val cards = readyCards(count = 10)
        val quiz = generator.generate(
            deckId = 7L,
            deckTitle = "  Biology  ",
            cards = cards,
            questionCount = 5,
            startedAt = 1_234L,
            random = Random(42),
        )

        assertEquals(7L, quiz.deckId)
        assertEquals("Biology", quiz.deckTitle)
        assertEquals(1_234L, quiz.startedAt)
        assertEquals(5, quiz.questions.size)

        val sourcesById = cards.associateBy { it.id }
        val normalizedQuestions = quiz.questions.map { QuizRules.normalize(it.question) }
        assertEquals(5, normalizedQuestions.toSet().size)
        assertEquals(5, quiz.questions.mapNotNull { it.flashcardId }.toSet().size)

        quiz.questions.forEach { question ->
            val source = requireNotNull(sourcesById[question.flashcardId])
            assertEquals(source.question, question.question)
            assertEquals(source.answer, question.correctAnswer)
            assertEquals(QuizRules.OPTIONS_PER_QUESTION, question.options.size)
            assertEquals(
                QuizRules.OPTIONS_PER_QUESTION,
                question.options.map { QuizRules.normalize(it) }.toSet().size,
            )
            assertTrue(question.correctOptionIndex in question.options.indices)
            assertEquals(
                question.correctAnswer,
                question.options[question.correctOptionIndex],
            )
            val correctKey = QuizRules.normalize(question.correctAnswer)
            assertEquals(
                1,
                question.options.count { QuizRules.normalize(it) == correctKey },
            )
            question.options.filterIndexed { index, _ ->
                index != question.correctOptionIndex
            }.forEach { distractor ->
                assertTrue(QuizRules.normalize(distractor) != correctKey)
            }
        }
    }

    @Test
    fun generateAllowsQuestionCountEqualToEligibleQuestions() {
        val cards = readyCards(count = 4)

        val quiz = generator.generate(
            deckId = 1L,
            deckTitle = "Deck",
            cards = cards,
            questionCount = 4,
            startedAt = 100L,
            random = Random(7),
        )

        assertEquals(4, quiz.questions.size)
        assertEquals(
            cards.map { QuizRules.normalize(it.question) }.toSet(),
            quiz.questions.map { QuizRules.normalize(it.question) }.toSet(),
        )
    }

    @Test
    fun generateWorksForMinimalEligibleDeckWithOneQuestionAndFourDistinctAnswers() {
        val cards = listOf(
            card(1, "Same question", "Alpha"),
            card(2, " same   QUESTION ", "Beta"),
            card(3, "SAME QUESTION", "Gamma"),
            card(4, "Same question", "Delta"),
        )

        val quiz = generator.generate(
            deckId = 3L,
            deckTitle = "Minimal",
            cards = cards,
            questionCount = 1,
            startedAt = 50L,
            random = Random(1),
        )

        assertEquals(1, quiz.questions.size)
        val question = quiz.questions.single()
        assertEquals("Same question", question.question)
        assertEquals("Alpha", question.correctAnswer)
        assertEquals(1L, question.flashcardId)
        assertEquals(4, question.options.map { QuizRules.normalize(it) }.toSet().size)
    }

    @Test
    fun generateCollapsesDuplicateQuestionsAndKeepsFirstCard() {
        val cards = listOf(
            card(1, "Same Q", "Alpha"),
            card(2, " same   q ", "Beta"),
            card(3, "Other Q1", "Gamma"),
            card(4, "Other Q2", "Delta"),
            card(5, "Other Q3", "Epsilon"),
        )
        assertEquals(4, generator.analyze(cards).eligibleQuestionCount)

        val quiz = generator.generate(
            deckId = 1L,
            deckTitle = "Deck",
            cards = cards,
            questionCount = 4,
            startedAt = 10L,
            random = Random(11),
        )

        assertEquals(4, quiz.questions.size)
        val sameQuestion = quiz.questions.single {
            QuizRules.normalize(it.question) == QuizRules.normalize("Same Q")
        }
        assertEquals("Same Q", sameQuestion.question)
        assertEquals(1L, sameQuestion.flashcardId)
        assertEquals("Alpha", sameQuestion.correctAnswer)
        assertEquals(
            4,
            quiz.questions.map { QuizRules.normalize(it.question) }.toSet().size,
        )
    }

    @Test
    fun generateNeverUsesNormalizedDuplicateAnswerAsDistractor() {
        val cards = listOf(
            card(1, "Q1", "Alpha"),
            card(2, "Q2", "  alpha  "),
            card(3, "Q3", "Beta"),
            card(4, "Q4", "Gamma"),
            card(5, "Q5", "Delta"),
        )
        val quiz = generator.generate(
            deckId = 1L,
            deckTitle = "Deck",
            cards = cards,
            questionCount = 5,
            startedAt = 10L,
            random = Random(99),
        )

        assertEquals(5, quiz.questions.size)
        quiz.questions.forEach { question ->
            val normalizedOptions = question.options.map { QuizRules.normalize(it) }
            assertEquals(4, normalizedOptions.toSet().size)
            val correctKey = QuizRules.normalize(question.correctAnswer)
            assertEquals(1, normalizedOptions.count { it == correctKey })
        }
    }

    @Test
    fun generateIsDeterministicForTheSameSeed() {
        val cards = readyCards(count = 9)

        val first = generator.generate(1L, "Deck", cards, 5, 1000L, Random(2024))
        val second = generator.generate(1L, "Deck", cards, 5, 1000L, Random(2024))

        assertEquals(first, second)
    }

    @Test
    fun generateRandomizesQuestionAndOptionOrderAcrossSeeds() {
        val cards = readyCards(count = 8)
        val quizzes = (0 until 12).map { seed ->
            generator.generate(
                deckId = 1L,
                deckTitle = "Deck",
                cards = cards,
                questionCount = 5,
                startedAt = 1000L,
                random = Random(seed),
            )
        }

        val questionOrders = quizzes.map { quiz -> quiz.questions.map { it.flashcardId } }
        assertTrue(
            "Expected more than one question order across seeds",
            questionOrders.toSet().size > 1,
        )
        assertTrue(
            "Expected input order not to be preserved for every seed",
            questionOrders.any { it != cards.take(5).map { card -> card.id } },
        )

        val optionOrders = quizzes.map { quiz ->
            quiz.questions.map { question -> question.options }
        }
        assertTrue(
            "Expected more than one option ordering across seeds",
            optionOrders.toSet().size > 1,
        )
    }

    @Test
    fun generateTrimsQuestionAnswerAndDeckTitle() {
        val cards = listOf(
            card(1, "  Question 1  ", "  Answer 1  "),
            card(2, "Question 2", "Answer 2"),
            card(3, "Question 3", "Answer 3"),
            card(4, "Question 4", "Answer 4"),
        )

        val quiz = generator.generate(
            deckId = 2L,
            deckTitle = "  Trimmed Deck  ",
            cards = cards,
            questionCount = 1,
            startedAt = 99L,
            random = Random(3),
        )

        assertEquals("Trimmed Deck", quiz.deckTitle)
        val question = quiz.questions.single()
        assertTrue(question.question.startsWith("Question"))
        assertTrue(question.question.endsWith("Question") || question.question.matches(Regex("Question \\d")))
        question.options.forEach { option ->
            assertEquals(option.trim(), option)
        }
        assertEquals(question.correctAnswer.trim(), question.correctAnswer)
    }

    @Test
    fun generateAllowsZeroStartedAtTimestamp() {
        val quiz = generator.generate(
            deckId = 1L,
            deckTitle = "Deck",
            cards = readyCards(count = 4),
            questionCount = 1,
            startedAt = 0L,
            random = Random(5),
        )

        assertEquals(0L, quiz.startedAt)
    }

    @Test
    fun generateRejectsInsufficientDistinctAnswers() {
        val cards = listOf(
            card(1, "Q1", "A"),
            card(2, "Q2", "A"),
            card(3, "Q3", "B"),
            card(4, "Q4", "C"),
        )

        assertValidationError(ValidationError.INSUFFICIENT_QUIZ_CARDS) {
            generator.generate(1L, "Deck", cards, 1, 10L, Random(1))
        }
    }

    @Test
    fun generateRejectsInsufficientEligibleQuestionsAndExcessQuestionCount() {
        val repeatedQuestionCards = listOf(
            card(1, "Same question", "A"),
            card(2, " same QUESTION ", "B"),
            card(3, "Same question", "C"),
            card(4, "Same question", "D"),
        )
        assertEquals(1, generator.analyze(repeatedQuestionCards).eligibleQuestionCount)

        assertValidationError(ValidationError.INSUFFICIENT_QUIZ_CARDS) {
            generator.generate(1L, "Deck", repeatedQuestionCards, 2, 10L, Random(1))
        }
        assertValidationError(ValidationError.INSUFFICIENT_QUIZ_CARDS) {
            generator.generate(1L, "Deck", readyCards(count = 4), 5, 10L, Random(1))
        }
    }

    @Test
    fun generateRejectsInvalidDeckIdQuestionCountAndTimestamp() {
        val cards = readyCards(count = 4)

        listOf(0L, -1L).forEach { deckId ->
            assertValidationError(ValidationError.INVALID_DECK_ID) {
                generator.generate(deckId, "Deck", cards, 1, 10L, Random(1))
            }
        }
        listOf(0, -2).forEach { count ->
            assertValidationError(ValidationError.INVALID_QUESTION_COUNT) {
                generator.generate(1L, "Deck", cards, count, 10L, Random(1))
            }
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            generator.generate(1L, "Deck", cards, 1, -1L, Random(1))
        }
    }

    @Test
    fun generateGivesNonPositiveCardIdsNullFlashcardId() {
        val cards = listOf(
            card(0L, "Q1", "A"),
            card(-5L, "Q2", "B"),
            card(3L, "Q3", "C"),
            card(4L, "Q4", "D"),
        )

        val quiz = generator.generate(
            deckId = 1L,
            deckTitle = "Deck",
            cards = cards,
            questionCount = 4,
            startedAt = 10L,
            random = Random(1),
        )

        assertEquals(2, quiz.questions.count { it.flashcardId == null })
        assertTrue(quiz.questions.filter { it.flashcardId != null }.all { it.flashcardId!! > 0L })
    }

    private fun assertValidationError(
        expected: ValidationError,
        block: () -> Unit,
    ) {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("Expected ValidationException but was $error", error is ValidationException)
        assertEquals(expected, (error as ValidationException).error)
    }
}
