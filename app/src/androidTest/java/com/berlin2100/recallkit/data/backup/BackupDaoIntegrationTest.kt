package com.berlin2100.recallkit.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.core.database.CardReviewStateEntity
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.core.database.RecallKitDatabase
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.data.repository.RoomTransactionRunner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented checks for the backup table reader and atomic replacement.
 * These tests are compile-verified locally and require a device/emulator to
 * execute against real Room/SQLite.
 */
@RunWith(AndroidJUnit4::class)
class BackupDaoIntegrationTest {

    private lateinit var database: RecallKitDatabase
    private lateinit var dao: com.berlin2100.recallkit.core.database.BackupDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            RecallKitDatabase::class.java,
        ).build()
        dao = database.backupDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun oldData(): List<Any> = listOf(
        DeckEntity(1L, "Old Deck", "old", 100L, 100L),
        FlashcardEntity(10L, 1L, "old q", "old a", 100L, 100L),
        CardReviewStateEntity(10L, 1, 1, 2.5, 500L, 100L, 100L),
        ReviewEventEntity(20L, 10L, 4, 1, 1, 2.5, 2.5, 100L, 500L),
        DocumentEntity(30L, "Old Doc", "document-old.pdf", "a".repeat(64), 12L, 1, 0, 100L, null),
        QuizAttemptEntity(40L, 1L, "Old Deck", 100L, 200L, 1, 1, 0, 100.0),
        QuizAttemptQuestionEntity(
            50L, 40L, 10L, 0, "old q", "old a", "b", "c", "d",
            0, 0, "old a", "old a", true,
        ),
    )

    private fun newData(): List<Any> = listOf(
        DeckEntity(2L, "New Deck", "new", 300L, 300L),
        FlashcardEntity(11L, 2L, "new q", "new a", 300L, 300L),
        CardReviewStateEntity(11L, 0, 0, 2.5, 700L, null, 300L),
        ReviewEventEntity(21L, 11L, 5, 0, 1, 2.5, 2.5, 300L, 700L),
        DocumentEntity(31L, "New Doc", "document-new.pdf", "b".repeat(64), 24L, 1, 0, 300L, null),
        QuizAttemptEntity(41L, 2L, "New Deck", 300L, 400L, 1, 0, 1, 0.0),
        QuizAttemptQuestionEntity(
            51L, 41L, 11L, 0, "new q", "wrong", "new a", "c", "d",
            1, 0, "new a", "wrong", false,
        ),
    )

    private suspend fun seedOld() {
        val data = oldData()
        dao.replaceAll(
            decks = listOf(data[0] as DeckEntity),
            flashcards = listOf(data[1] as FlashcardEntity),
            reviewStates = listOf(data[2] as CardReviewStateEntity),
            reviewEvents = listOf(data[3] as ReviewEventEntity),
            documents = listOf(data[4] as DocumentEntity),
            quizAttempts = listOf(data[5] as QuizAttemptEntity),
            quizQuestions = listOf(data[6] as QuizAttemptQuestionEntity),
        )
    }

    @Test
    fun replaceAllReplacesEveryTableInOrderedQueries() = runBlocking {
        seedOld()
        val data = newData()

        dao.replaceAll(
            decks = listOf(data[0] as DeckEntity),
            flashcards = listOf(data[1] as FlashcardEntity),
            reviewStates = listOf(data[2] as CardReviewStateEntity),
            reviewEvents = listOf(data[3] as ReviewEventEntity),
            documents = listOf(data[4] as DocumentEntity),
            quizAttempts = listOf(data[5] as QuizAttemptEntity),
            quizQuestions = listOf(data[6] as QuizAttemptQuestionEntity),
        )

        assertEquals(listOf(data[0] as DeckEntity), dao.getAllDecks())
        assertEquals(listOf(data[1] as FlashcardEntity), dao.getAllFlashcards())
        assertEquals(listOf(data[2] as CardReviewStateEntity), dao.getAllReviewStates())
        assertEquals(listOf(data[3] as ReviewEventEntity), dao.getAllReviewEvents())
        assertEquals(listOf(data[4] as DocumentEntity), dao.getAllDocuments())
        assertEquals(listOf(data[5] as QuizAttemptEntity), dao.getAllQuizAttempts())
        assertEquals(listOf(data[6] as QuizAttemptQuestionEntity), dao.getAllQuizQuestions())
    }

    @Test
    fun replaceAllRollsBackOnConstraintFailure() = runBlocking {
        seedOld()
        val badFlashcard = FlashcardEntity(11L, 999L, "bad", "deck", 300L, 300L)

        val error = runCatching {
            RoomTransactionRunner(database).run {
                dao.replaceAll(
                    decks = listOf(DeckEntity(2L, "New Deck", "new", 300L, 300L)),
                    flashcards = listOf(badFlashcard),
                    reviewStates = emptyList(),
                    reviewEvents = emptyList(),
                    documents = emptyList(),
                    quizAttempts = emptyList(),
                    quizQuestions = emptyList(),
                )
            }
        }.exceptionOrNull()

        assertTrue("Expected a constraint failure but was $error", error != null)
        val old = oldData()
        assertEquals(listOf(old[0] as DeckEntity), dao.getAllDecks())
        assertEquals(listOf(old[1] as FlashcardEntity), dao.getAllFlashcards())
        assertEquals(listOf(old[2] as CardReviewStateEntity), dao.getAllReviewStates())
        assertEquals(listOf(old[3] as ReviewEventEntity), dao.getAllReviewEvents())
        assertEquals(listOf(old[4] as DocumentEntity), dao.getAllDocuments())
        assertEquals(listOf(old[5] as QuizAttemptEntity), dao.getAllQuizAttempts())
        assertEquals(listOf(old[6] as QuizAttemptQuestionEntity), dao.getAllQuizQuestions())
    }
}
