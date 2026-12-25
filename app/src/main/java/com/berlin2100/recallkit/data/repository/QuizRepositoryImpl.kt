package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.DeckDao
import com.berlin2100.recallkit.core.database.FlashcardDao
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.core.database.QuizDao
import com.berlin2100.recallkit.data.mapper.toDomain
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.model.QuizAttemptQuestion
import com.berlin2100.recallkit.domain.model.QuizDeckOption
import com.berlin2100.recallkit.domain.model.QuizSubmission
import com.berlin2100.recallkit.domain.quiz.QuizGenerator
import com.berlin2100.recallkit.domain.quiz.QuizScoring
import com.berlin2100.recallkit.domain.repository.QuizRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.random.Random

/**
 * Room-backed quiz repository. Quiz questions are generated only from stored
 * flashcards, and completed attempts are persisted atomically with one row
 * per question so history remains readable after decks or cards change.
 */
class QuizRepositoryImpl(
    private val deckDao: DeckDao,
    private val flashcardDao: FlashcardDao,
    private val quizDao: QuizDao,
    private val generator: QuizGenerator = QuizGenerator(),
    private val transactionRunner: TransactionRunner,
    private val timeProvider: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
) : QuizRepository {

    override fun observeQuizDecks(): Flow<List<QuizDeckOption>> =
        combine(
            deckDao.observeDecksWithCardCount(),
            flashcardDao.observeAllFlashcards(),
        ) { decks, cards ->
            val cardsByDeck = cards.map { it.toDomain() }.groupBy { it.deckId }
            decks.map { summary ->
                val deckCards = cardsByDeck[summary.id].orEmpty()
                val eligibility = generator.analyze(deckCards)
                QuizDeckOption(
                    deckId = summary.id,
                    deckTitle = summary.title,
                    description = summary.description,
                    totalCardCount = summary.cardCount,
                    eligibleQuestionCount = eligibility.eligibleQuestionCount,
                    distinctAnswerCount = eligibility.distinctAnswerCount,
                    canGenerate = eligibility.canGenerate,
                )
            }
        }.mapDatabaseErrors("observe quiz decks")

    override suspend fun generateQuiz(deckId: Long, questionCount: Int): GeneratedQuiz =
        dbCall("generate quiz") {
            if (deckId <= 0L) {
                throw ValidationException(ValidationError.INVALID_DECK_ID)
            }
            if (questionCount <= 0) {
                throw ValidationException(ValidationError.INVALID_QUESTION_COUNT)
            }
            val deck = deckDao.getDeck(deckId)
                ?: throw NotFoundException("Deck $deckId was not found")
            val cards = flashcardDao.getFlashcards(deckId).map { it.toDomain() }
            generator.generate(
                deckId = deck.id,
                deckTitle = deck.title,
                cards = cards,
                questionCount = questionCount,
                startedAt = timeProvider(),
                random = random,
            )
        }

    override suspend fun saveCompletedAttempt(submission: QuizSubmission): QuizAttempt =
        dbCall("save completed quiz attempt") {
            if (submission.deckId <= 0L) {
                throw ValidationException(ValidationError.INVALID_DECK_ID)
            }
            if (submission.deckTitle.isBlank() || submission.startedAt < 0L) {
                throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
            }
            val grade = QuizScoring.grade(
                questions = submission.questions,
                selectedOptionIndices = submission.selectedOptionIndices,
            )

            transactionRunner.run {
                val completedAt = maxOf(submission.startedAt, timeProvider())
                val storedDeckId = submission.deckId
                    .takeIf { deckDao.getDeck(it) != null }
                val referencedCardIds = submission.questions
                    .mapNotNull { it.flashcardId?.takeIf { id -> id > 0L } }
                    .distinct()
                val existingCardIds = if (referencedCardIds.isEmpty()) {
                    emptySet()
                } else {
                    flashcardDao.getExistingFlashcardIds(referencedCardIds).toSet()
                }

                val attemptEntity = QuizAttemptEntity(
                    deckId = storedDeckId,
                    deckTitle = submission.deckTitle.trim(),
                    startedAt = submission.startedAt,
                    completedAt = completedAt,
                    totalQuestions = grade.totalQuestions,
                    correctCount = grade.correctCount,
                    incorrectCount = grade.incorrectCount,
                    percentage = grade.percentage,
                )
                val attemptId = quizDao.insertAttempt(attemptEntity)
                val questionEntities = grade.outcomes.mapIndexed { index, outcome ->
                    val question = outcome.question
                    QuizAttemptQuestionEntity(
                        attemptId = attemptId,
                        flashcardId = question.flashcardId
                            ?.takeIf { it > 0L && it in existingCardIds },
                        orderIndex = index,
                        questionText = question.question,
                        option1 = question.options[0],
                        option2 = question.options[1],
                        option3 = question.options[2],
                        option4 = question.options[3],
                        correctOptionIndex = outcome.correctOptionIndex,
                        selectedOptionIndex = outcome.selectedOptionIndex,
                        correctAnswer = outcome.correctAnswer,
                        selectedAnswer = outcome.selectedAnswer,
                        isCorrect = outcome.isCorrect,
                    )
                }
                quizDao.insertQuestions(questionEntities)
                attemptEntity.copy(id = attemptId).toDomain()
            }
        }

    override fun observeHistory(limit: Int): Flow<List<QuizAttempt>> {
        if (limit <= 0) {
            throw ValidationException(ValidationError.INVALID_HISTORY_LIMIT)
        }
        return flow {
            emitAll(
                quizDao.observeAttempts(limit)
                    .map { attempts -> attempts.map { it.toDomain() } },
            )
        }.mapDatabaseErrors("observe quiz history")
    }

    override fun observeAttemptDetail(attemptId: Long): Flow<QuizAttemptDetail?> {
        if (attemptId <= 0L) return flowOf<QuizAttemptDetail?>(null)
        return combine(
            quizDao.observeAttempt(attemptId),
            quizDao.observeQuestions(attemptId),
        ) { attempt, questions ->
            if (attempt == null) {
                null
            } else {
                QuizAttemptDetail(
                    attempt = attempt.toDomain(),
                    questions = questions.map(QuizAttemptQuestionEntity::toDomain),
                )
            }
        }.mapDatabaseErrors("observe quiz attempt detail")
    }
}
