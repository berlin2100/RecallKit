package com.berlin2100.recallkit.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.data.repository.QuizRepositoryImpl
import com.berlin2100.recallkit.data.repository.ReviewRepositoryImpl
import com.berlin2100.recallkit.data.repository.RoomTransactionRunner
import com.berlin2100.recallkit.data.repository.StatisticsRepositoryImpl
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.QuizSubmission
import com.berlin2100.recallkit.domain.model.RecentLearningActivity
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests for the Room layer using an in-memory database.
 *
 * These tests require an Android device or emulator. They are compiled by the
 * local build but cannot be executed without an instrumentation target.
 */
@RunWith(AndroidJUnit4::class)
class RecallKitDatabaseTest {

    private lateinit var database: RecallKitDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            RecallKitDatabase::class.java,
        ).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun databaseOpensAtExplicitVersionFourWithMigrationsRegistered() {
        val version = database.openHelper.readableDatabase.version
        val migrations = RecallKitDatabase.MIGRATIONS

        assertEquals(4, version)
        assertEquals(3, migrations.size)
        assertEquals(1, migrations[0].startVersion)
        assertEquals(2, migrations[0].endVersion)
        assertEquals(2, migrations[1].startVersion)
        assertEquals(3, migrations[1].endVersion)
        assertEquals(3, migrations[2].startVersion)
        assertEquals(4, migrations[2].endVersion)
    }

    @Test
    fun deckAndFlashcardCrudPersistsInRoom() = runBlocking {
        val deckId = database.deckDao().insert(
            DeckEntity(
                title = "Biology",
                description = "Cells and genes",
                createdAt = 100L,
                updatedAt = 100L,
            ),
        )
        val cardId = database.flashcardDao().insert(
            FlashcardEntity(
                deckId = deckId,
                question = "What is a cell?",
                answer = "The basic unit of life",
                createdAt = 110L,
                updatedAt = 110L,
            ),
        )

        assertTrue(deckId > 0L)
        assertTrue(cardId > 0L)

        val deck = requireNotNull(database.deckDao().getDeck(deckId))
        assertEquals("Biology", deck.title)
        assertEquals("Cells and genes", deck.description)

        val card = requireNotNull(database.flashcardDao().getFlashcard(cardId))
        assertEquals(deckId, card.deckId)
        assertEquals("What is a cell?", card.question)
        assertEquals("The basic unit of life", card.answer)

        val updatedRows = database.deckDao().update(
            deck.copy(title = "Cell Biology", updatedAt = 200L),
        )
        assertEquals(1, updatedRows)
        val updatedDeck = requireNotNull(database.deckDao().getDeck(deckId))
        assertEquals("Cell Biology", updatedDeck.title)
        assertEquals(100L, updatedDeck.createdAt)
        assertEquals(200L, updatedDeck.updatedAt)
    }

    @Test
    fun foreignKeyRejectsFlashcardForMissingDeck() {
        val error = runCatching {
            runBlocking {
                database.flashcardDao().insert(
                    FlashcardEntity(
                        deckId = 999L,
                        question = "Orphan question",
                        answer = "Orphan answer",
                        createdAt = 1L,
                        updatedAt = 1L,
                    ),
                )
            }
        }.exceptionOrNull()

        assertNotNull(error)
        assertTrue(
            "Expected SQLiteConstraintException but was $error",
            error is SQLiteConstraintException || error?.cause is SQLiteConstraintException,
        )
    }

    @Test
    fun deletingDeckCascadesToItsFlashcards() = runBlocking {
        val deckId = database.deckDao().insert(
            DeckEntity(title = "Deck", description = "", createdAt = 1L, updatedAt = 1L),
        )
        val cardId = database.flashcardDao().insert(
            FlashcardEntity(
                deckId = deckId,
                question = "Q",
                answer = "A",
                createdAt = 2L,
                updatedAt = 2L,
            ),
        )

        assertEquals(1, database.deckDao().deleteById(deckId))

        assertNull(database.deckDao().getDeck(deckId))
        assertNull(database.flashcardDao().getFlashcard(cardId))
        assertTrue(database.flashcardDao().observeFlashcards(deckId).first().isEmpty())
    }

    @Test
    fun observeDecksWithCardCountReturnsCountsAndUpdatedAtOrder() = runBlocking {
        val olderId = database.deckDao().insert(
            DeckEntity(title = "Older", description = "First", createdAt = 10L, updatedAt = 10L),
        )
        val newerId = database.deckDao().insert(
            DeckEntity(title = "Newer", description = "Second", createdAt = 20L, updatedAt = 30L),
        )
        val tiedId = database.deckDao().insert(
            DeckEntity(title = "Tied", description = "Third", createdAt = 25L, updatedAt = 30L),
        )
        repeat(2) { index ->
            database.flashcardDao().insert(
                FlashcardEntity(
                    deckId = olderId,
                    question = "Q$index",
                    answer = "A$index",
                    createdAt = 100L + index,
                    updatedAt = 100L + index,
                ),
            )
        }

        val summaries = database.deckDao().observeDecksWithCardCount().first()

        assertEquals(
            listOf(newerId, tiedId, olderId),
            summaries.map { it.id },
        )
        assertEquals(listOf(0, 0, 2), summaries.map { it.cardCount })
        assertEquals("Older", summaries.last().title)
    }

    @Test
    fun observeFlashcardsReturnsCreationOrderThenId() = runBlocking {
        val deckId = database.deckDao().insert(
            DeckEntity(title = "Deck", description = "", createdAt = 1L, updatedAt = 1L),
        )
        val laterId = database.flashcardDao().insert(
            FlashcardEntity(deckId = deckId, question = "Later", answer = "A", createdAt = 20L, updatedAt = 20L),
        )
        val earlierId = database.flashcardDao().insert(
            FlashcardEntity(deckId = deckId, question = "Earlier", answer = "A", createdAt = 10L, updatedAt = 10L),
        )
        val sameTimeId = database.flashcardDao().insert(
            FlashcardEntity(deckId = deckId, question = "Earlier tie", answer = "A", createdAt = 10L, updatedAt = 10L),
        )

        val cards = database.flashcardDao().observeFlashcards(deckId).first()

        assertEquals(listOf(earlierId, sameTimeId, laterId), cards.map { it.id })
    }

    @Test
    fun insertWithInitialReviewStateCreatesCardAndDueStateAtomically() = runBlocking {
        val deckId = database.deckDao().insert(
            DeckEntity(title = "Deck", description = "", createdAt = 1L, updatedAt = 1L),
        )

        val cardId = database.flashcardDao().insertWithInitialReviewState(
            FlashcardEntity(
                deckId = deckId,
                question = "Question",
                answer = "Answer",
                createdAt = 1_000L,
                updatedAt = 1_000L,
            ),
            now = 5_000L,
        )

        val state = requireNotNull(database.reviewDao().getSchedule(cardId))
        assertEquals(cardId, state.flashcardId)
        assertEquals(0, state.repetitions)
        assertEquals(0, state.intervalDays)
        assertEquals(2.5, state.easeFactor, 0.0)
        assertEquals(5_000L, state.dueAt)
        assertNull(state.lastReviewedAt)
        assertEquals(5_000L, state.updatedAt)
    }

    @Test
    fun reviewForeignKeysRejectOrphanStateAndEvent() {
        val stateError = runCatching {
            runBlocking {
                database.reviewDao().insertState(
                    CardReviewStateEntity(
                        flashcardId = 999L,
                        repetitions = 0,
                        intervalDays = 0,
                        easeFactor = 2.5,
                        dueAt = 1L,
                        lastReviewedAt = null,
                        updatedAt = 1L,
                    ),
                )
            }
        }.exceptionOrNull()
        val eventError = runCatching {
            runBlocking {
                database.reviewDao().insertEvent(
                    ReviewEventEntity(
                        flashcardId = 999L,
                        quality = 4,
                        previousIntervalDays = 0,
                        newIntervalDays = 1,
                        previousEaseFactor = 2.5,
                        newEaseFactor = 2.5,
                        reviewedAt = 1L,
                        nextDueAt = 2L,
                    ),
                )
            }
        }.exceptionOrNull()

        assertNotNull(stateError)
        assertTrue(
            "Expected SQLiteConstraintException but was $stateError",
            stateError is SQLiteConstraintException || stateError?.cause is SQLiteConstraintException,
        )
        assertNotNull(eventError)
        assertTrue(
            "Expected SQLiteConstraintException but was $eventError",
            eventError is SQLiteConstraintException || eventError?.cause is SQLiteConstraintException,
        )
    }

    @Test
    fun deletingFlashcardOrDeckCascadesReviewStateAndHistory() = runBlocking {
        var now = 10_000L
        val repository = ReviewRepositoryImpl(
            reviewDao = database.reviewDao(),
            scheduler = Sm2Scheduler { now },
            transactionRunner = RoomTransactionRunner(database),
            timeProvider = { now },
        )
        val deckId = database.deckDao().insert(
            DeckEntity(title = "Deck", description = "", createdAt = 1L, updatedAt = 1L),
        )
        val cardId = database.flashcardDao().insertWithInitialReviewState(
            FlashcardEntity(
                deckId = deckId,
                question = "Q",
                answer = "A",
                createdAt = 5_000L,
                updatedAt = 5_000L,
            ),
            now = 5_000L,
        )
        repository.submitReview(cardId, ReviewRating.GOOD)
        assertEquals(1, repository.observeHistory().first().size)

        assertEquals(1, database.flashcardDao().deleteById(cardId))

        assertNull(database.reviewDao().getSchedule(cardId))
        assertTrue(repository.observeHistory().first().isEmpty())

        val secondCardId = database.flashcardDao().insertWithInitialReviewState(
            FlashcardEntity(
                deckId = deckId,
                question = "Q2",
                answer = "A2",
                createdAt = 5_000L,
                updatedAt = 5_000L,
            ),
            now = 5_000L,
        )
        repository.submitReview(secondCardId, ReviewRating.EASY)
        assertEquals(1, repository.observeHistory().first().size)

        assertEquals(1, database.deckDao().deleteById(deckId))

        assertNull(database.flashcardDao().getFlashcard(secondCardId))
        assertNull(database.reviewDao().getSchedule(secondCardId))
        assertTrue(repository.observeHistory().first().isEmpty())
    }

    @Test
    fun reviewSubmissionRollsBackScheduleWhenEventInsertFails() = runBlocking {
        var now = 1_000L
        val repository = ReviewRepositoryImpl(
            reviewDao = database.reviewDao(),
            scheduler = Sm2Scheduler { now },
            transactionRunner = RoomTransactionRunner(database),
            timeProvider = { now },
        )
        val deckId = database.deckDao().insert(
            DeckEntity(title = "Deck", description = "", createdAt = 1L, updatedAt = 1L),
        )
        val cardId = database.flashcardDao().insertWithInitialReviewState(
            FlashcardEntity(
                deckId = deckId,
                question = "Q",
                answer = "A",
                createdAt = 500L,
                updatedAt = 500L,
            ),
            now = 500L,
        )
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_review_event BEFORE INSERT ON review_events " +
                "BEGIN SELECT RAISE(ABORT, 'forced failure'); END",
        )
        try {
            val error = runCatching {
                repository.submitReview(cardId, ReviewRating.GOOD)
            }.exceptionOrNull()

            assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
            val state = requireNotNull(database.reviewDao().getSchedule(cardId))
            assertEquals(0, state.repetitions)
            assertEquals(0, state.intervalDays)
            assertEquals(500L, state.dueAt)
            assertNull(state.lastReviewedAt)
            assertTrue(repository.observeHistory().first().isEmpty())
        } finally {
            database.openHelper.writableDatabase.execSQL(
                "DROP TRIGGER IF EXISTS fail_review_event",
            )
        }
    }

    @Test
    fun documentCrudPersistsInRoom() = runBlocking {
        val now = 10_000L
        val docId = database.documentDao().insert(
            DocumentEntity(
                title = "Test PDF",
                storedFileName = "doc-test.pdf",
                sha256 = "abc123",
                fileSizeBytes = 1024,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = now,
                lastOpenedAt = null,
            ),
        )

        assertTrue(docId > 0L)

        val doc = requireNotNull(database.documentDao().getDocument(docId))
        assertEquals("Test PDF", doc.title)
        assertEquals("doc-test.pdf", doc.storedFileName)
        assertEquals("abc123", doc.sha256)
        assertEquals(1024, doc.fileSizeBytes)
        assertEquals(0, doc.pageCount)
        assertEquals(0, doc.lastPageIndex)
        assertEquals(now, doc.importedAt)
        assertNull(doc.lastOpenedAt)

        val updatedRows = database.documentDao().updatePageCount(docId, 5)
        assertEquals(1, updatedRows)
        val updatedDoc = requireNotNull(database.documentDao().getDocument(docId))
        assertEquals(5, updatedDoc.pageCount)

        val progressRows = database.documentDao().updateReadingProgress(docId, 2, now + 1000)
        assertEquals(1, progressRows)
        val progressedDoc = requireNotNull(database.documentDao().getDocument(docId))
        assertEquals(2, progressedDoc.lastPageIndex)
        assertEquals(now + 1000, progressedDoc.lastOpenedAt)

        assertEquals(1, database.documentDao().deleteById(docId))
        assertNull(database.documentDao().getDocument(docId))
    }

    @Test
    fun documentUniqueConstraintsRejectDuplicates() = runBlocking {
        val now = 10_000L
        database.documentDao().insert(
            DocumentEntity(
                title = "First",
                storedFileName = "doc-1.pdf",
                sha256 = "shared-sha",
                fileSizeBytes = 100,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = now,
                lastOpenedAt = null,
            ),
        )

        val shaError = runCatching {
            runBlocking {
                database.documentDao().insert(
                    DocumentEntity(
                        title = "Second",
                        storedFileName = "doc-2.pdf",
                        sha256 = "shared-sha",
                        fileSizeBytes = 200,
                        pageCount = 0,
                        lastPageIndex = 0,
                        importedAt = now + 1,
                        lastOpenedAt = null,
                    ),
                )
            }
        }.exceptionOrNull()

        val fileNameError = runCatching {
            runBlocking {
                database.documentDao().insert(
                    DocumentEntity(
                        title = "Third",
                        storedFileName = "doc-1.pdf",
                        sha256 = "different-sha",
                        fileSizeBytes = 300,
                        pageCount = 0,
                        lastPageIndex = 0,
                        importedAt = now + 2,
                        lastOpenedAt = null,
                    ),
                )
            }
        }.exceptionOrNull()

        assertNotNull(shaError)
        assertTrue(
            "Expected SQLiteConstraintException but was $shaError",
            shaError is SQLiteConstraintException || shaError?.cause is SQLiteConstraintException,
        )
        assertNotNull(fileNameError)
        assertTrue(
            "Expected SQLiteConstraintException but was $fileNameError",
            fileNameError is SQLiteConstraintException || fileNameError?.cause is SQLiteConstraintException,
        )
    }

    @Test
    fun observeDocumentsReturnsImportedAtDescOrder() = runBlocking {
        val olderId = database.documentDao().insert(
            DocumentEntity(
                title = "Older",
                storedFileName = "doc-1.pdf",
                sha256 = "sha1",
                fileSizeBytes = 100,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = 1000L,
                lastOpenedAt = null,
            ),
        )
        val newerId = database.documentDao().insert(
            DocumentEntity(
                title = "Newer",
                storedFileName = "doc-2.pdf",
                sha256 = "sha2",
                fileSizeBytes = 200,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = 2000L,
                lastOpenedAt = null,
            ),
        )

        val docs = database.documentDao().observeDocuments().first()

        assertEquals(listOf(newerId, olderId), docs.map { it.id })
    }

    @Test
    fun getDocumentBySha256ReturnsCorrectEntity() = runBlocking {
        val now = 10_000L
        database.documentDao().insert(
            DocumentEntity(
                title = "Find Me",
                storedFileName = "doc-find.pdf",
                sha256 = "find-sha256",
                fileSizeBytes = 500,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = now,
                lastOpenedAt = null,
            ),
        )

        val found = database.documentDao().getDocumentBySha256("find-sha256")
        val notFound = database.documentDao().getDocumentBySha256("missing-sha")

        assertNotNull(found)
        assertEquals("Find Me", found!!.title)
        assertNull(notFound)
    }

    private suspend fun insertDeckWithCards(
        deckTitle: String = "Biology",
        cardSpecs: List<Pair<String, String>> = listOf(
            "Question 1" to "Answer 1",
            "Question 2" to "Answer 2",
            "Question 3" to "Answer 3",
            "Question 4" to "Answer 4",
        ),
    ): Pair<Long, List<Long>> {
        val deckId = database.deckDao().insert(
            DeckEntity(
                title = deckTitle,
                description = "Quiz deck",
                createdAt = 1_000L,
                updatedAt = 1_000L,
            ),
        )
        val cardIds = cardSpecs.mapIndexed { index, (question, answer) ->
            database.flashcardDao().insertWithInitialReviewState(
                FlashcardEntity(
                    deckId = deckId,
                    question = question,
                    answer = answer,
                    createdAt = 1_100L + index,
                    updatedAt = 1_100L + index,
                ),
                now = 1_100L + index,
            )
        }
        return deckId to cardIds
    }

    private fun quizRepository(now: () -> Long) = QuizRepositoryImpl(
        deckDao = database.deckDao(),
        flashcardDao = database.flashcardDao(),
        quizDao = database.quizDao(),
        transactionRunner = RoomTransactionRunner(database),
        timeProvider = now,
    )

    private fun questionEntity(
        attemptId: Long,
        flashcardId: Long?,
        orderIndex: Int,
        questionText: String = "Question $orderIndex",
    ) = QuizAttemptQuestionEntity(
        attemptId = attemptId,
        flashcardId = flashcardId,
        orderIndex = orderIndex,
        questionText = questionText,
        option1 = "Option 1",
        option2 = "Option 2",
        option3 = "Option 3",
        option4 = "Option 4",
        correctOptionIndex = 0,
        selectedOptionIndex = 1,
        correctAnswer = "Option 1",
        selectedAnswer = "Option 2",
        isCorrect = false,
    )

    private suspend fun expectConstraintFailure(block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertNotNull(error)
        assertTrue(
            "Expected SQLiteConstraintException but was $error",
            error is SQLiteConstraintException || error?.cause is SQLiteConstraintException,
        )
    }

    @Test
    fun quizAttemptsAndQuestionSnapshotsPersistThroughRepository() = runBlocking {
        var now = 10_000L
        val (deckId, cardIds) = insertDeckWithCards(deckTitle = "Biology")
        val repository = quizRepository { now }

        val options = repository.observeQuizDecks().first()
        assertEquals(1, options.size)
        assertTrue(options.single().canGenerate)
        assertEquals(4, options.single().eligibleQuestionCount)
        assertEquals(4, options.single().distinctAnswerCount)
        assertEquals(4, options.single().maxQuestions)

        val quiz = repository.generateQuiz(deckId, questionCount = 2)
        assertEquals(deckId, quiz.deckId)
        assertEquals("Biology", quiz.deckTitle)
        assertEquals(10_000L, quiz.startedAt)
        assertEquals(2, quiz.questions.size)
        quiz.questions.forEach { question ->
            assertEquals(4, question.options.size)
            assertEquals(4, question.options.distinct().size)
            assertTrue(question.flashcardId in cardIds)
        }
        assertEquals(4, database.flashcardDao().observeAllFlashcards().first().size)
        assertEquals(4, database.flashcardDao().getFlashcards(deckId).size)
        assertEquals(
            cardIds.toSet(),
            database.flashcardDao().getExistingFlashcardIds(cardIds).toSet(),
        )

        val selected = quiz.questions.mapIndexed { index, question ->
            if (index == 0) {
                question.correctOptionIndex
            } else {
                (question.correctOptionIndex + 1) % question.options.size
            }
        }
        now = 20_000L
        val saved = repository.saveCompletedAttempt(
            QuizSubmission(
                deckId = deckId,
                deckTitle = quiz.deckTitle,
                startedAt = quiz.startedAt,
                questions = quiz.questions,
                selectedOptionIndices = selected,
            ),
        )

        assertEquals(deckId, saved.deckId)
        assertEquals("Biology", saved.deckTitle)
        assertEquals(10_000L, saved.startedAt)
        assertEquals(20_000L, saved.completedAt)
        assertEquals(2, saved.totalQuestions)
        assertEquals(1, saved.correctCount)
        assertEquals(1, saved.incorrectCount)
        assertEquals(50.0, saved.percentage, 0.0)

        val history = repository.observeHistory(10).first()
        assertEquals(listOf(saved.id), history.map { it.id })

        val detail = requireNotNull(repository.observeAttemptDetail(saved.id).first())
        assertEquals(saved, detail.attempt)
        assertEquals(2, detail.questions.size)
        assertEquals(listOf(0, 1), detail.questions.map { it.orderIndex })
        assertEquals(quiz.questions[0].question, detail.questions[0].questionText)
        assertEquals(quiz.questions[0].options, detail.questions[0].options)
        assertEquals(quiz.questions[0].correctAnswer, detail.questions[0].correctAnswer)
        assertEquals(quiz.questions[0].options[selected[0]], detail.questions[0].selectedAnswer)
        assertEquals(true, detail.questions[0].isCorrect)
        assertEquals(false, detail.questions[1].isCorrect)
        assertEquals(
            quiz.questions[1].options[selected[1]],
            detail.questions[1].selectedAnswer,
        )
    }

    @Test
    fun quizForeignKeysUniqueIndexAndDeletionBehaviorsAreEnforced() = runBlocking {
        val deckId = database.deckDao().insert(
            DeckEntity(title = "Snapshot Deck", description = "", createdAt = 1L, updatedAt = 1L),
        )
        val cardId = database.flashcardDao().insert(
            FlashcardEntity(
                deckId = deckId,
                question = "Q",
                answer = "A",
                createdAt = 2L,
                updatedAt = 2L,
            ),
        )
        val secondCardId = database.flashcardDao().insert(
            FlashcardEntity(
                deckId = deckId,
                question = "Q2",
                answer = "A2",
                createdAt = 3L,
                updatedAt = 3L,
            ),
        )
        val attemptId = database.quizDao().insertAttempt(
            QuizAttemptEntity(
                deckId = deckId,
                deckTitle = "Snapshot Deck",
                startedAt = 100L,
                completedAt = 200L,
                totalQuestions = 1,
                correctCount = 0,
                incorrectCount = 1,
                percentage = 0.0,
            ),
        )
        database.quizDao().insertQuestions(
            listOf(questionEntity(attemptId = attemptId, flashcardId = cardId, orderIndex = 0)),
        )

        expectConstraintFailure {
            database.quizDao().insertAttempt(
                QuizAttemptEntity(
                    deckId = 999L,
                    deckTitle = "Orphan",
                    startedAt = 1L,
                    completedAt = 2L,
                    totalQuestions = 1,
                    correctCount = 1,
                    incorrectCount = 0,
                    percentage = 100.0,
                ),
            )
        }
        expectConstraintFailure {
            database.quizDao().insertQuestions(
                listOf(questionEntity(attemptId = 999L, flashcardId = cardId, orderIndex = 0)),
            )
        }
        expectConstraintFailure {
            database.quizDao().insertQuestions(
                listOf(questionEntity(attemptId = attemptId, flashcardId = 999L, orderIndex = 1)),
            )
        }
        // Unique (attemptId, orderIndex) rejects a second row for the same position.
        expectConstraintFailure {
            database.quizDao().insertQuestions(
                listOf(questionEntity(attemptId = attemptId, flashcardId = null, orderIndex = 0)),
            )
        }

        // Deleting a card clears the optional reference but preserves the snapshot.
        assertEquals(1, database.flashcardDao().deleteById(cardId))
        val afterCardDelete = database.quizDao().observeQuestions(attemptId).first().single()
        assertNull(afterCardDelete.flashcardId)
        assertEquals("Question 0", afterCardDelete.questionText)
        assertEquals("Option 1", afterCardDelete.correctAnswer)
        assertEquals("Option 2", afterCardDelete.selectedAnswer)
        assertEquals(0, afterCardDelete.correctOptionIndex)
        assertEquals(1, afterCardDelete.selectedOptionIndex)
        assertEquals(false, afterCardDelete.isCorrect)

        // Deleting the deck clears attempt.deckId, keeps the title snapshot, and cascades its cards.
        assertEquals(1, database.deckDao().deleteById(deckId))
        assertNull(database.flashcardDao().getFlashcard(secondCardId))
        val attemptAfterDeckDelete = requireNotNull(
            database.quizDao().observeAttempt(attemptId).first(),
        )
        assertNull(attemptAfterDeckDelete.deckId)
        assertEquals("Snapshot Deck", attemptAfterDeckDelete.deckTitle)
        assertEquals(1, attemptAfterDeckDelete.totalQuestions)
        assertEquals(1, attemptAfterDeckDelete.incorrectCount)
        assertEquals(1, database.quizDao().observeQuestions(attemptId).first().size)

        // Deleting the attempt cascades to its question snapshots.
        database.openHelper.writableDatabase.execSQL(
            "DELETE FROM quiz_attempts WHERE id = $attemptId",
        )
        assertNull(database.quizDao().observeAttempt(attemptId).first())
        assertTrue(database.quizDao().observeQuestions(attemptId).first().isEmpty())
    }

    @Test
    fun quizSaveRollsBackAttemptWhenQuestionInsertFails() = runBlocking {
        var now = 10_000L
        val (deckId, _) = insertDeckWithCards()
        val repository = quizRepository { now }
        val quiz = repository.generateQuiz(deckId, questionCount = 2)
        val allCorrect = quiz.questions.map { it.correctOptionIndex }
        val submission = QuizSubmission(
            deckId = deckId,
            deckTitle = quiz.deckTitle,
            startedAt = quiz.startedAt,
            questions = quiz.questions,
            selectedOptionIndices = allCorrect,
        )
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_quiz_question BEFORE INSERT ON quiz_attempt_questions " +
                "BEGIN SELECT RAISE(ABORT, 'forced failure'); END",
        )
        try {
            val error = runCatching {
                repository.saveCompletedAttempt(submission)
            }.exceptionOrNull()

            assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
            assertTrue(repository.observeHistory(10).first().isEmpty())
            assertTrue(database.quizDao().observeAttempts(10).first().isEmpty())
            assertTrue(database.quizDao().observeQuestions(1L).first().isEmpty())
        } finally {
            database.openHelper.writableDatabase.execSQL(
                "DROP TRIGGER IF EXISTS fail_quiz_question",
            )
        }

        now = 30_000L
        val saved = repository.saveCompletedAttempt(submission)
        assertEquals(2, saved.totalQuestions)
        assertEquals(2, saved.correctCount)
        assertEquals(100.0, saved.percentage, 0.0)
        assertEquals(1, repository.observeHistory(10).first().size)
        assertEquals(2, database.quizDao().observeQuestions(saved.id).first().size)
    }

    @Test
    fun statisticsRepositoryAggregatesPersistedDataAndRecentActivity() = runBlocking {
        var now = 10_000L
        val (deckId, cardIds) = insertDeckWithCards()
        val reviewRepository = ReviewRepositoryImpl(
            reviewDao = database.reviewDao(),
            scheduler = Sm2Scheduler { now },
            transactionRunner = RoomTransactionRunner(database),
            timeProvider = { now },
        )
        now = 15_000L
        reviewRepository.submitReview(cardIds.first(), ReviewRating.GOOD)

        val quizRepo = quizRepository { now }
        now = 16_000L
        val quiz = quizRepo.generateQuiz(deckId, questionCount = 2)
        val selected = quiz.questions.mapIndexed { index, question ->
            if (index == 0) {
                question.correctOptionIndex
            } else {
                (question.correctOptionIndex + 1) % question.options.size
            }
        }
        now = 20_000L
        quizRepo.saveCompletedAttempt(
            QuizSubmission(
                deckId = deckId,
                deckTitle = quiz.deckTitle,
                startedAt = quiz.startedAt,
                questions = quiz.questions,
                selectedOptionIndices = selected,
            ),
        )

        val statisticsRepository = StatisticsRepositoryImpl(
            statisticsDao = database.statisticsDao(),
            reviewDao = database.reviewDao(),
            quizDao = database.quizDao(),
        )
        val statistics = statisticsRepository.observeStatistics().first()

        assertEquals(1, statistics.totalDecks)
        assertEquals(4, statistics.totalFlashcards)
        assertEquals(1, statistics.totalReviewEvents)
        assertEquals(1, statistics.totalQuizAttempts)
        assertEquals(1, statistics.totalQuizCorrect)
        assertEquals(1, statistics.totalQuizIncorrect)
        assertEquals(50.0, statistics.overallQuizAccuracy, 0.0)
        assertEquals(2, statistics.recentActivity.size)
        val latest = statistics.recentActivity[0]
        assertTrue(latest is RecentLearningActivity.QuizCompleted)
        latest as RecentLearningActivity.QuizCompleted
        assertEquals(20_000L, latest.timestamp)
        assertEquals("Biology", latest.deckTitle)
        assertEquals(1, latest.correctCount)
        assertEquals(2, latest.totalQuestions)
        assertEquals(50.0, latest.percentage, 0.0)
        val review = statistics.recentActivity[1]
        assertTrue(review is RecentLearningActivity.Review)
        review as RecentLearningActivity.Review
        assertEquals(15_000L, review.timestamp)
        assertEquals("Biology", review.deckTitle)
        assertEquals("Question 1", review.cardQuestion)
    }
}
