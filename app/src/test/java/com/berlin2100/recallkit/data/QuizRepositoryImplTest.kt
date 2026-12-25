package com.berlin2100.recallkit.data

import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.data.repository.QuizRepositoryImpl
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.QuizQuestion
import com.berlin2100.recallkit.domain.model.QuizSubmission
import com.berlin2100.recallkit.domain.quiz.QuizGenerator
import com.berlin2100.recallkit.domain.quiz.QuizRules
import com.berlin2100.recallkit.testing.FakeDeckDao
import com.berlin2100.recallkit.testing.FakeFlashcardDao
import com.berlin2100.recallkit.testing.FakeQuizDao
import com.berlin2100.recallkit.testing.FakeTransactionRunner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuizRepositoryImplTest {

    private val deckDao = FakeDeckDao()
    private val flashcardDao = FakeFlashcardDao()
    private val quizDao = FakeQuizDao()
    private val transactionRunner = FakeTransactionRunner(quizDao = quizDao)
    private var now = 10_000L
    private var randomSeed = 42
    private val repository = QuizRepositoryImpl(
        deckDao = deckDao,
        flashcardDao = flashcardDao,
        quizDao = quizDao,
        generator = QuizGenerator(),
        transactionRunner = transactionRunner,
        timeProvider = { now },
        random = Random(randomSeed),
    )

    private fun seedDeck(
        id: Long,
        title: String = "Deck $id",
        description: String = "Description $id",
        updatedAt: Long = 100L * id,
    ) {
        val existing = deckDao.snapshot().filterNot { it.id == id }
        deckDao.seed(
            *(
                existing + DeckEntity(
                    id = id,
                    title = title,
                    description = description,
                    createdAt = 1L,
                    updatedAt = updatedAt,
                )
            ).toTypedArray(),
        )
    }

    private fun cardEntity(
        id: Long,
        deckId: Long = 1L,
        question: String = "Question $id",
        answer: String = "Answer $id",
        createdAt: Long = id * 10L,
    ) = FlashcardEntity(
        id = id,
        deckId = deckId,
        question = question,
        answer = answer,
        createdAt = createdAt,
        updatedAt = createdAt,
    )

    private fun seedReadyCards(
        deckId: Long = 1L,
        count: Int = 6,
        replace: Boolean = false,
    ): List<FlashcardEntity> {
        val cards = List(count) { index ->
            val id = deckId * 100L + index + 1L
            cardEntity(
                id = id,
                deckId = deckId,
                question = "Deck $deckId Question ${index + 1}",
                answer = "Deck $deckId Answer ${index + 1}",
                createdAt = index + 1L,
            )
        }
        val stored = if (replace) {
            cards
        } else {
            flashcardDao.snapshot().filterNot { existing -> cards.any { it.id == existing.id } } + cards
        }
        flashcardDao.seed(*stored.toTypedArray())
        return cards
    }

    private fun question(
        index: Int = 0,
        flashcardId: Long? = index + 1L,
        answer: String = "Answer $index",
        options: List<String> = listOf(answer, "Distractor A $index", "Distractor B $index", "Distractor C $index"),
        correctIndex: Int = 0,
    ) = QuizQuestion(
        flashcardId = flashcardId,
        question = "Question $index",
        options = options,
        correctOptionIndex = correctIndex,
        correctAnswer = options[correctIndex],
    )

    private fun submission(
        deckId: Long = 1L,
        deckTitle: String = "  Deck 1  ",
        startedAt: Long = 5_000L,
        questions: List<QuizQuestion> = listOf(
            question(0, flashcardId = 1L, answer = "Answer 0"),
            question(1, flashcardId = 2L, answer = "Answer 1"),
        ),
        selections: List<Int> = listOf(0, 2),
    ) = QuizSubmission(
        deckId = deckId,
        deckTitle = deckTitle,
        startedAt = startedAt,
        questions = questions,
        selectedOptionIndices = selections,
    )

    private fun attemptEntity(
        id: Long,
        completedAt: Long,
        deckTitle: String = "Deck $id",
    ) = QuizAttemptEntity(
        id = id,
        deckId = 1L,
        deckTitle = deckTitle,
        startedAt = completedAt - 100L,
        completedAt = completedAt,
        totalQuestions = 2,
        correctCount = 1,
        incorrectCount = 1,
        percentage = 50.0,
    )

    private fun questionEntity(
        id: Long,
        attemptId: Long,
        orderIndex: Int,
        flashcardId: Long? = null,
    ) = QuizAttemptQuestionEntity(
        id = id,
        attemptId = attemptId,
        flashcardId = flashcardId,
        orderIndex = orderIndex,
        questionText = "Stored question $orderIndex",
        option1 = "Option 1",
        option2 = "Option 2",
        option3 = "Option 3",
        option4 = "Option 4",
        correctOptionIndex = 1,
        selectedOptionIndex = 2,
        correctAnswer = "Option 2",
        selectedAnswer = "Option 3",
        isCorrect = false,
    )

    private suspend fun assertValidationError(
        expected: ValidationError,
        block: suspend () -> Unit,
    ) {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("Expected ValidationException but was $error", error is ValidationException)
        assertEquals(expected, (error as ValidationException).error)
    }

    @Test
    fun observeQuizDecksMapsEligibilityPreservingDeckOrder() = runTest {
        seedDeck(1L, title = "Ready Deck", description = "Four answers", updatedAt = 30L)
        seedDeck(2L, title = "Insufficient Deck", description = "Three answers", updatedAt = 20L)
        seedDeck(3L, title = "Empty Deck", description = "", updatedAt = 10L)
        deckDao.setCardCount(1L, 6)
        deckDao.setCardCount(2L, 4)
        deckDao.setCardCount(3L, 0)
        flashcardDao.seed(
            cardEntity(1L, deckId = 1L, question = "Q1", answer = "Alpha"),
            cardEntity(2L, deckId = 1L, question = " q1 ", answer = "Beta"),
            cardEntity(3L, deckId = 1L, question = "Q2", answer = "Gamma"),
            cardEntity(4L, deckId = 1L, question = "Q3", answer = "Delta"),
            cardEntity(5L, deckId = 1L, question = "Q4", answer = " alpha "),
            cardEntity(6L, deckId = 1L, question = "   ", answer = "Ignored blank question"),
            cardEntity(7L, deckId = 1L, question = "Blank answer", answer = "  "),
            cardEntity(8L, deckId = 2L, question = "A", answer = "One"),
            cardEntity(9L, deckId = 2L, question = "B", answer = "Two"),
            cardEntity(10L, deckId = 2L, question = "C", answer = "Three"),
            cardEntity(11L, deckId = 2L, question = "D", answer = " three "),
        )

        val options = repository.observeQuizDecks().first()

        assertEquals(listOf(1L, 2L, 3L), options.map { it.deckId })
        val ready = options[0]
        assertEquals("Ready Deck", ready.deckTitle)
        assertEquals("Four answers", ready.description)
        assertEquals(6, ready.totalCardCount)
        assertEquals(4, ready.eligibleQuestionCount)
        assertEquals(4, ready.distinctAnswerCount)
        assertTrue(ready.canGenerate)
        assertEquals(4, ready.maxQuestions)

        val insufficient = options[1]
        assertEquals("Insufficient Deck", insufficient.deckTitle)
        assertEquals(4, insufficient.totalCardCount)
        assertEquals(4, insufficient.eligibleQuestionCount)
        assertEquals(3, insufficient.distinctAnswerCount)
        assertFalse(insufficient.canGenerate)
        assertEquals(0, insufficient.maxQuestions)

        val empty = options[2]
        assertEquals(0, empty.eligibleQuestionCount)
        assertEquals(0, empty.distinctAnswerCount)
        assertFalse(empty.canGenerate)
        assertEquals(0, empty.maxQuestions)
    }

    @Test
    fun observeQuizDecksWrapsStorageFailures() = runTest {
        deckDao.observeFailure = IllegalStateException("deck flow failed")

        val error = runCatching { repository.observeQuizDecks().first() }.exceptionOrNull()

        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)

        deckDao.observeFailure = null
        flashcardDao.observeFailure = IllegalStateException("card flow failed")
        val cardError = runCatching { repository.observeQuizDecks().first() }.exceptionOrNull()
        assertTrue("Expected DataAccessException but was $cardError", cardError is DataAccessException)
    }

    @Test
    fun generateQuizUsesDeckAndOnlyItsCardsWithInjectedRandomnessAndTimestamp() = runTest {
        seedDeck(1L, title = "  Biology  ")
        seedDeck(2L, title = "Other")
        val deckOneCards = seedReadyCards(deckId = 1L, count = 7)
        seedReadyCards(deckId = 2L, count = 5)
        val expected = QuizGenerator().generate(
            deckId = 1L,
            deckTitle = "  Biology  ",
            cards = deckOneCards.map { card ->
                com.berlin2100.recallkit.domain.model.Flashcard(
                    id = card.id,
                    deckId = card.deckId,
                    question = card.question,
                    answer = card.answer,
                    createdAt = card.createdAt,
                    updatedAt = card.updatedAt,
                )
            },
            questionCount = 4,
            startedAt = now,
            random = Random(42),
        )

        val quiz = repository.generateQuiz(1L, 4)

        assertEquals(expected, quiz)
        assertEquals("Biology", quiz.deckTitle)
        assertEquals(now, quiz.startedAt)
        assertEquals(4, quiz.questions.size)
        assertTrue(quiz.questions.all { it.options.size == 4 })
        assertTrue(
            quiz.questions.none { question ->
                question.options.any { it.startsWith("Deck 2") }
            },
        )
        val deckOneQuestionKeys = deckOneCards.map { QuizRules.normalize(it.question) }.toSet()
        assertTrue(quiz.questions.all { QuizRules.normalize(it.question) in deckOneQuestionKeys })
        assertEquals(1, flashcardDao.getFlashcardsCalls)
    }

    @Test
    fun generateQuizRejectsInvalidInputsMissingDeckAndInsufficientCards() = runTest {
        seedDeck(1L)
        flashcardDao.seed(
            cardEntity(1L, question = "Q1", answer = "A"),
            cardEntity(2L, question = "Q2", answer = "B"),
            cardEntity(3L, question = "Q3", answer = "C"),
            cardEntity(4L, question = "Q4", answer = "A"),
        )

        assertValidationError(ValidationError.INVALID_DECK_ID) {
            repository.generateQuiz(0L, 1)
        }
        assertValidationError(ValidationError.INVALID_DECK_ID) {
            repository.generateQuiz(-3L, 1)
        }
        assertValidationError(ValidationError.INVALID_QUESTION_COUNT) {
            repository.generateQuiz(1L, 0)
        }
        assertValidationError(ValidationError.INVALID_QUESTION_COUNT) {
            repository.generateQuiz(1L, -1)
        }

        val missingError = runCatching { repository.generateQuiz(999L, 1) }.exceptionOrNull()
        assertTrue("Expected NotFoundException but was $missingError", missingError is NotFoundException)

        // Only three distinct answers exist, so generation is not allowed. The repository
        // loads the deck's cards before the generator evaluates eligibility.
        assertValidationError(ValidationError.INSUFFICIENT_QUIZ_CARDS) {
            repository.generateQuiz(1L, 1)
        }
        assertEquals(1, flashcardDao.getFlashcardsCalls)

        // Ask for more questions than unique eligible cards.
        seedReadyCards(deckId = 1L, count = 5, replace = true)
        assertValidationError(ValidationError.INSUFFICIENT_QUIZ_CARDS) {
            repository.generateQuiz(1L, 10)
        }
    }

    @Test
    fun generateQuizWrapsStorageFailuresAsDataAccessException() = runTest {
        seedDeck(1L)
        deckDao.getDeckFailure = IllegalStateException("deck read failed")

        val deckError = runCatching { repository.generateQuiz(1L, 1) }.exceptionOrNull()
        assertTrue("Expected DataAccessException but was $deckError", deckError is DataAccessException)
        assertTrue(deckError?.cause is IllegalStateException)

        deckDao.getDeckFailure = null
        flashcardDao.getFlashcardsFailure = IllegalStateException("card read failed")
        val cardError = runCatching { repository.generateQuiz(1L, 1) }.exceptionOrNull()
        assertTrue("Expected DataAccessException but was $cardError", cardError is DataAccessException)
    }

    @Test
    fun saveCompletedAttemptPersistsAttemptAndQuestionSnapshotsAtomically() = runTest {
        seedDeck(1L, title = "Deck 1")
        flashcardDao.seed(
            cardEntity(1L, deckId = 1L),
            cardEntity(2L, deckId = 1L),
        )
        now = 8_000L
        val submission = submission(
            deckTitle = "  Deck 1  ",
            startedAt = 5_000L,
            selections = listOf(0, 2),
        )

        val saved = repository.saveCompletedAttempt(submission)

        assertEquals(1L, saved.id)
        assertEquals(1L, saved.deckId)
        assertEquals("Deck 1", saved.deckTitle)
        assertEquals(5_000L, saved.startedAt)
        assertEquals(8_000L, saved.completedAt)
        assertEquals(2, saved.totalQuestions)
        assertEquals(1, saved.correctCount)
        assertEquals(1, saved.incorrectCount)
        assertEquals(50.0, saved.percentage, 0.0)
        assertEquals(1, transactionRunner.transactionCount)
        assertEquals(0, transactionRunner.rollbackCount)
        assertEquals(1, quizDao.insertAttemptCalls)
        assertEquals(1, quizDao.insertQuestionsCalls)
        assertEquals(1, deckDao.getDeckCalls)
        assertEquals(1, flashcardDao.getExistingFlashcardIdsCalls)

        val storedAttempt = quizDao.attemptsSnapshot().single()
        assertEquals(1L, storedAttempt.id)
        assertEquals(1L, storedAttempt.deckId)
        assertEquals("Deck 1", storedAttempt.deckTitle)
        assertEquals(5_000L, storedAttempt.startedAt)
        assertEquals(8_000L, storedAttempt.completedAt)
        assertEquals(2, storedAttempt.totalQuestions)
        assertEquals(1, storedAttempt.correctCount)
        assertEquals(1, storedAttempt.incorrectCount)
        assertEquals(50.0, storedAttempt.percentage, 0.0)

        val storedQuestions = quizDao.questionsSnapshot().sortedBy { it.orderIndex }
        assertEquals(2, storedQuestions.size)
        val first = storedQuestions[0]
        assertEquals(1L, first.attemptId)
        assertEquals(1L, first.flashcardId)
        assertEquals(0, first.orderIndex)
        assertEquals("Question 0", first.questionText)
        assertEquals(listOf("Answer 0", "Distractor A 0", "Distractor B 0", "Distractor C 0").take(4), listOf(first.option1, first.option2, first.option3, first.option4))
        assertEquals(0, first.correctOptionIndex)
        assertEquals(0, first.selectedOptionIndex)
        assertEquals("Answer 0", first.correctAnswer)
        assertEquals("Answer 0", first.selectedAnswer)
        assertTrue(first.isCorrect)

        val second = storedQuestions[1]
        assertEquals(1L, second.attemptId)
        assertEquals(2L, second.flashcardId)
        assertEquals(1, second.orderIndex)
        assertEquals("Question 1", second.questionText)
        assertEquals(0, second.correctOptionIndex)
        assertEquals(2, second.selectedOptionIndex)
        assertEquals("Answer 1", second.correctAnswer)
        assertEquals("Distractor B 1", second.selectedAnswer)
        assertFalse(second.isCorrect)
    }

    @Test
    fun saveCompletedAttemptUsesLaterOfStartedAtAndClock() = runTest {
        seedDeck(1L)
        flashcardDao.seed(cardEntity(1L))
        now = 500L

        val saved = repository.saveCompletedAttempt(
            submission(
                startedAt = 2_000L,
                questions = listOf(question(0, flashcardId = 1L)),
                selections = listOf(0),
            ),
        )

        assertEquals(2_000L, saved.startedAt)
        assertEquals(2_000L, saved.completedAt)
    }

    @Test
    fun saveCompletedAttemptNullsUnknownDeckAndCardReferencesWhileKeepingSnapshots() = runTest {
        seedDeck(1L, title = "Existing")
        flashcardDao.seed(cardEntity(10L, deckId = 1L))
        val missingDeckSubmission = submission(
            deckId = 77L,
            deckTitle = "Deleted Deck Title",
            questions = listOf(
                question(0, flashcardId = 10L),
                question(1, flashcardId = 999L),
                question(2, flashcardId = null),
                question(3, flashcardId = -4L),
            ),
            selections = listOf(0, 1, 2, 3),
        )

        val saved = repository.saveCompletedAttempt(missingDeckSubmission)

        assertNull(saved.deckId)
        assertEquals("Deleted Deck Title", saved.deckTitle)
        assertEquals(4, saved.totalQuestions)
        assertEquals(1, saved.correctCount)
        assertEquals(3, saved.incorrectCount)
        assertEquals(25.0, saved.percentage, 0.0)

        val questions = quizDao.questionsSnapshot().sortedBy { it.orderIndex }
        assertEquals(4, questions.size)
        // Existing flashcard IDs are kept; unknown, null, and non-positive IDs are cleared.
        assertEquals(10L, questions[0].flashcardId)
        assertNull(questions[1].flashcardId)
        assertNull(questions[2].flashcardId)
        assertNull(questions[3].flashcardId)
        assertEquals(listOf(10L), flashcardDao.getExistingFlashcardIds(listOf(10L, 999L)))
    }

    @Test
    fun saveCompletedAttemptSkipsCardLookupWhenNoPositiveCardIdsExist() = runTest {
        val saved = repository.saveCompletedAttempt(
            submission(
                deckId = 55L,
                deckTitle = "Deleted",
                questions = listOf(
                    question(0, flashcardId = null),
                    question(1, flashcardId = 0L),
                ),
                selections = listOf(1, 3),
            ),
        )

        assertNull(saved.deckId)
        assertEquals(0, flashcardDao.getExistingFlashcardIdsCalls)
        assertEquals(0, saved.correctCount)
        assertEquals(2, saved.incorrectCount)
        assertEquals(0.0, saved.percentage, 0.0)
        assertTrue(quizDao.questionsSnapshot().all { it.flashcardId == null })
    }

    @Test
    fun saveCompletedAttemptValidatesBeforeOpeningTransaction() = runTest {
        assertValidationError(ValidationError.INVALID_DECK_ID) {
            repository.saveCompletedAttempt(submission(deckId = 0L))
        }
        assertValidationError(ValidationError.INVALID_DECK_ID) {
            repository.saveCompletedAttempt(submission(deckId = -2L))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            repository.saveCompletedAttempt(submission(deckTitle = "   "))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            repository.saveCompletedAttempt(submission(startedAt = -1L))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            repository.saveCompletedAttempt(
                submission(questions = emptyList(), selections = emptyList()),
            )
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            repository.saveCompletedAttempt(
                submission(questions = listOf(question(0)), selections = listOf(0, 1)),
            )
        }
        assertValidationError(ValidationError.INVALID_QUIZ_OPTION_INDEX) {
            repository.saveCompletedAttempt(
                submission(questions = listOf(question(0)), selections = listOf(9)),
            )
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            repository.saveCompletedAttempt(
                submission(
                    questions = listOf(question(0, options = listOf("A", "A", "C", "D"))),
                    selections = listOf(0),
                ),
            )
        }
        assertEquals(0, transactionRunner.transactionCount)
        assertEquals(0, quizDao.insertAttemptCalls)
        assertEquals(0, quizDao.insertQuestionsCalls)
        assertTrue(quizDao.attemptsSnapshot().isEmpty())
    }

    @Test
    fun saveCompletedAttemptRollsBackAttemptWhenQuestionInsertFails() = runTest {
        seedDeck(1L)
        flashcardDao.seed(cardEntity(1L), cardEntity(2L))
        quizDao.insertQuestionsFailure = IllegalStateException("disk full")

        val error = runCatching {
            repository.saveCompletedAttempt(submission())
        }.exceptionOrNull()

        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
        assertEquals(1, transactionRunner.transactionCount)
        assertEquals(1, transactionRunner.rollbackCount)
        assertTrue(quizDao.attemptsSnapshot().isEmpty())
        assertTrue(quizDao.questionsSnapshot().isEmpty())

        quizDao.insertQuestionsFailure = null
        val saved = repository.saveCompletedAttempt(submission())
        assertEquals(1L, saved.id)
        assertEquals(1, quizDao.attemptsSnapshot().size)
        assertEquals(2, quizDao.questionsSnapshot().size)
        assertEquals(2, transactionRunner.transactionCount)
        assertEquals(1, transactionRunner.rollbackCount)
        assertEquals(2, quizDao.insertAttemptCalls)
    }

    @Test
    fun saveCompletedAttemptRollsBackWhenAttemptInsertFails() = runTest {
        seedDeck(1L)
        flashcardDao.seed(cardEntity(1L), cardEntity(2L))
        quizDao.insertAttemptFailure = IllegalStateException("insert failed")

        val error = runCatching {
            repository.saveCompletedAttempt(submission())
        }.exceptionOrNull()

        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertEquals(1, transactionRunner.transactionCount)
        assertEquals(1, transactionRunner.rollbackCount)
        assertEquals(0, quizDao.insertQuestionsCalls)
        assertTrue(quizDao.attemptsSnapshot().isEmpty())
        assertTrue(quizDao.questionsSnapshot().isEmpty())
    }

    @Test
    fun saveCompletedAttemptRollsBackWhenDeckLookupFails() = runTest {
        seedDeck(1L)
        flashcardDao.seed(cardEntity(1L), cardEntity(2L))
        deckDao.getDeckFailure = IllegalStateException("read error")

        val error = runCatching {
            repository.saveCompletedAttempt(submission())
        }.exceptionOrNull()

        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertEquals(1, transactionRunner.transactionCount)
        assertEquals(1, transactionRunner.rollbackCount)
        assertEquals(0, quizDao.insertAttemptCalls)
        assertTrue(quizDao.attemptsSnapshot().isEmpty())
    }

    @Test
    fun observeHistoryMapsAttemptsNewestFirstAndRespectsLimit() = runTest {
        quizDao.seedAttempt(attemptEntity(1L, completedAt = 100L, deckTitle = "Oldest"))
        quizDao.seedAttempt(attemptEntity(2L, completedAt = 300L, deckTitle = "Newest"))
        quizDao.seedAttempt(attemptEntity(3L, completedAt = 300L, deckTitle = "Tie later id"))

        val all = repository.observeHistory(10).first()

        assertEquals(listOf(3L, 2L, 1L), all.map { it.id })
        assertEquals("Tie later id", all.first().deckTitle)
        assertEquals(300L, all.first().completedAt)
        assertEquals(2, all.first().totalQuestions)
        assertEquals(1, all.first().correctCount)
        assertEquals(1, all.first().incorrectCount)
        assertEquals(50.0, all.first().percentage, 0.0)
        assertEquals(listOf(3L, 2L), repository.observeHistory(2).first().map { it.id })
        assertTrue(repository.observeHistory(1).first().none { it.id == 1L })
    }

    @Test
    fun observeHistoryRejectsNonPositiveLimitAndWrapsFlowFailures() = runTest {
        listOf(0, -1, -20).forEach { limit ->
            val error = runCatching { repository.observeHistory(limit) }.exceptionOrNull()
            assertTrue("Expected ValidationException but was $error", error is ValidationException)
            assertEquals(
                ValidationError.INVALID_HISTORY_LIMIT,
                (error as ValidationException).error,
            )
        }

        quizDao.observeFailure = IllegalStateException("history failed")
        val flowError = runCatching {
            repository.observeHistory(5).first()
        }.exceptionOrNull()
        assertTrue("Expected DataAccessException but was $flowError", flowError is DataAccessException)
        assertTrue(flowError?.cause is IllegalStateException)
    }

    @Test
    fun observeAttemptDetailMapsAttemptAndOrderedQuestionSnapshots() = runTest {
        quizDao.seedAttempt(attemptEntity(5L, completedAt = 2_000L, deckTitle = "Deck 5"))
        quizDao.seedQuestion(questionEntity(id = 12L, attemptId = 5L, orderIndex = 1, flashcardId = null))
        quizDao.seedQuestion(questionEntity(id = 11L, attemptId = 5L, orderIndex = 0, flashcardId = 9L))
        quizDao.seedQuestion(questionEntity(id = 13L, attemptId = 99L, orderIndex = 0))

        val detail = repository.observeAttemptDetail(5L).first()

        assertNotNull(detail)
        val attempt = detail!!.attempt
        assertEquals(5L, attempt.id)
        assertEquals("Deck 5", attempt.deckTitle)
        assertEquals(2_000L, attempt.completedAt)

        assertEquals(2, detail.questions.size)
        assertEquals(listOf(0, 1), detail.questions.map { it.orderIndex })
        val first = detail.questions[0]
        assertEquals(11L, first.id)
        assertEquals(5L, first.attemptId)
        assertEquals(9L, first.flashcardId)
        assertEquals("Stored question 0", first.questionText)
        assertEquals(listOf("Option 1", "Option 2", "Option 3", "Option 4"), first.options)
        assertEquals(1, first.correctOptionIndex)
        assertEquals(2, first.selectedOptionIndex)
        assertEquals("Option 2", first.correctAnswer)
        assertEquals("Option 3", first.selectedAnswer)
        assertFalse(first.isCorrect)
        assertNull(detail.questions[1].flashcardId)
        assertEquals("Stored question 1", detail.questions[1].questionText)
    }

    @Test
    fun observeAttemptDetailReturnsNullForMissingOrNonPositiveAttempt() = runTest {
        quizDao.seedAttempt(attemptEntity(5L, completedAt = 2_000L))

        val existingWithoutQuestions = repository.observeAttemptDetail(5L).first()
        assertNotNull(existingWithoutQuestions)
        assertEquals(5L, existingWithoutQuestions!!.attempt.id)
        assertTrue(existingWithoutQuestions.questions.isEmpty())

        assertNull(repository.observeAttemptDetail(404L).first())
        assertNull(repository.observeAttemptDetail(0L).first())
        assertNull(repository.observeAttemptDetail(-7L).first())
    }

    @Test
    fun observeAttemptDetailWrapsFlowFailures() = runTest {
        quizDao.seedAttempt(attemptEntity(5L, completedAt = 2_000L))
        quizDao.observeFailure = IllegalStateException("detail failed")

        val error = runCatching {
            repository.observeAttemptDetail(5L).first()
        }.exceptionOrNull()

        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }
}
