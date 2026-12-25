package com.berlin2100.recallkit.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.data.repository.QuizRepositoryImpl
import com.berlin2100.recallkit.data.repository.ReviewRepositoryImpl
import com.berlin2100.recallkit.data.repository.RoomTransactionRunner
import com.berlin2100.recallkit.domain.model.QuizSubmission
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
 * Instrumented tests for the explicit migrations.
 *
 * These tests create real SQLite files matching the exported schemas,
 * open them with Room and the production migrations, and verify that
 * existing data is preserved. They require an Android device or emulator
 * and are compile-verified only in the local Termux environment.
 */
@RunWith(AndroidJUnit4::class)
class RecallKitMigrationTest {

    private lateinit var context: Context
    private val databaseNameV1 = "recallkit-migration-1-2-test.db"
    private val databaseNameV2 = "recallkit-migration-2-3-test.db"
    private val databaseNameV3 = "recallkit-migration-3-4-test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(databaseNameV1)
        context.deleteDatabase(databaseNameV2)
        context.deleteDatabase(databaseNameV3)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseNameV1)
        context.deleteDatabase(databaseNameV2)
        context.deleteDatabase(databaseNameV3)
    }

    private fun createVersionOneDatabase() {
        context.deleteDatabase(databaseNameV1)
        val databaseFile = context.getDatabasePath(databaseNameV1)
        databaseFile.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        try {
            // Matches app/schemas/.../1.json exactly.
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `decks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_decks_updatedAt` ON `decks` (`updatedAt`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `flashcards` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`deckId` INTEGER NOT NULL, `question` TEXT NOT NULL, " +
                    "`answer` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`deckId`) REFERENCES `decks`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_flashcards_deckId` " +
                    "ON `flashcards` (`deckId`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table " +
                    "(id INTEGER PRIMARY KEY, identity_hash TEXT)",
            )
            sqlite.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                    "VALUES(42, '6d60d23c9809ce85c4e2f02ff7118466')",
            )
            sqlite.execSQL(
                "INSERT INTO decks (id, title, description, createdAt, updatedAt) " +
                    "VALUES (1, 'Biology', 'Cells and genes', 100, 100)",
            )
            sqlite.execSQL(
                "INSERT INTO decks (id, title, description, createdAt, updatedAt) " +
                    "VALUES (2, 'History', '', 200, 300)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (10, 1, 'What is a cell?', 'Basic unit of life', 110, 120)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (11, 2, 'Who built it?', 'A team', 500, 650)",
            )
            sqlite.execSQL("PRAGMA user_version = 1")
        } finally {
            sqlite.close()
        }
    }

    private fun createVersionTwoDatabase() {
        context.deleteDatabase(databaseNameV2)
        val databaseFile = context.getDatabasePath(databaseNameV2)
        databaseFile.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        try {
            // Matches app/schemas/.../2.json exactly (identityHash 36438d8139f6c3ed9ec4f5438b652947)
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `decks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_decks_updatedAt` ON `decks` (`updatedAt`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `flashcards` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`deckId` INTEGER NOT NULL, `question` TEXT NOT NULL, " +
                    "`answer` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`deckId`) REFERENCES `decks`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_flashcards_deckId` " +
                    "ON `flashcards` (`deckId`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `card_review_state` (" +
                    "`flashcardId` INTEGER PRIMARY KEY NOT NULL, " +
                    "`repetitions` INTEGER NOT NULL, `intervalDays` INTEGER NOT NULL, " +
                    "`easeFactor` REAL NOT NULL, `dueAt` INTEGER NOT NULL, " +
                    "`lastReviewedAt` INTEGER, `updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `review_events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`flashcardId` INTEGER NOT NULL, `quality` INTEGER NOT NULL, " +
                    "`previousIntervalDays` INTEGER NOT NULL, `newIntervalDays` INTEGER NOT NULL, " +
                    "`previousEaseFactor` REAL NOT NULL, `newEaseFactor` REAL NOT NULL, " +
                    "`reviewedAt` INTEGER NOT NULL, `nextDueAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_review_events_flashcardId` " +
                    "ON `review_events` (`flashcardId`)",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_review_events_reviewedAt` " +
                    "ON `review_events` (`reviewedAt`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table " +
                    "(id INTEGER PRIMARY KEY, identity_hash TEXT)",
            )
            sqlite.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                    "VALUES(42, '36438d8139f6c3ed9ec4f5438b652947')",
            )
            sqlite.execSQL(
                "INSERT INTO decks (id, title, description, createdAt, updatedAt) " +
                    "VALUES (1, 'Physics', 'Mechanics', 1000, 1000)",
            )
            sqlite.execSQL(
                "INSERT INTO decks (id, title, description, createdAt, updatedAt) " +
                    "VALUES (2, 'Chemistry', '', 2000, 3000)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (20, 1, 'What is force?', 'Mass * Acceleration', 1010, 1010)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (21, 2, 'What is H2O?', 'Water', 2010, 2010)",
            )
            // Existing review state
            sqlite.execSQL(
                "INSERT INTO card_review_state " +
                    "(flashcardId, repetitions, intervalDays, easeFactor, dueAt, lastReviewedAt, updatedAt) " +
                    "VALUES (20, 2, 3, 2.5, 5000, 4000, 4000)",
            )
            sqlite.execSQL(
                "INSERT INTO card_review_state " +
                    "(flashcardId, repetitions, intervalDays, easeFactor, dueAt, lastReviewedAt, updatedAt) " +
                    "VALUES (21, 0, 0, 2.5, 6000, NULL, 6000)",
            )
            // Existing review history
            sqlite.execSQL(
                "INSERT INTO review_events " +
                    "(id, flashcardId, quality, previousIntervalDays, newIntervalDays, " +
                    "previousEaseFactor, newEaseFactor, reviewedAt, nextDueAt) " +
                    "VALUES (100, 20, 3, 1, 3, 2.5, 2.5, 3000, 5000)",
            )
            sqlite.execSQL("PRAGMA user_version = 2")
        } finally {
            sqlite.close()
        }
    }

    private fun createVersionThreeDatabase() {
        context.deleteDatabase(databaseNameV3)
        val databaseFile = context.getDatabasePath(databaseNameV3)
        databaseFile.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        try {
            // Matches app/schemas/.../3.json exactly (identityHash e52f69dc6eb6cc1a351e6f703b1d49e4)
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `decks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_decks_updatedAt` ON `decks` (`updatedAt`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `flashcards` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`deckId` INTEGER NOT NULL, `question` TEXT NOT NULL, " +
                    "`answer` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`deckId`) REFERENCES `decks`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_flashcards_deckId` " +
                    "ON `flashcards` (`deckId`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `card_review_state` (" +
                    "`flashcardId` INTEGER PRIMARY KEY NOT NULL, " +
                    "`repetitions` INTEGER NOT NULL, `intervalDays` INTEGER NOT NULL, " +
                    "`easeFactor` REAL NOT NULL, `dueAt` INTEGER NOT NULL, " +
                    "`lastReviewedAt` INTEGER, `updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_card_review_state_dueAt` " +
                    "ON `card_review_state` (`dueAt`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `review_events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`flashcardId` INTEGER NOT NULL, `quality` INTEGER NOT NULL, " +
                    "`previousIntervalDays` INTEGER NOT NULL, `newIntervalDays` INTEGER NOT NULL, " +
                    "`previousEaseFactor` REAL NOT NULL, `newEaseFactor` REAL NOT NULL, " +
                    "`reviewedAt` INTEGER NOT NULL, `nextDueAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_review_events_flashcardId` " +
                    "ON `review_events` (`flashcardId`)",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_review_events_reviewedAt` " +
                    "ON `review_events` (`reviewedAt`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `documents` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `storedFileName` TEXT NOT NULL, " +
                    "`sha256` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL, " +
                    "`pageCount` INTEGER NOT NULL, `lastPageIndex` INTEGER NOT NULL, " +
                    "`importedAt` INTEGER NOT NULL, `lastOpenedAt` INTEGER)",
            )
            sqlite.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_sha256` " +
                    "ON `documents` (`sha256`)",
            )
            sqlite.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_storedFileName` " +
                    "ON `documents` (`storedFileName`)",
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_documents_importedAt` " +
                    "ON `documents` (`importedAt`)",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table " +
                    "(id INTEGER PRIMARY KEY, identity_hash TEXT)",
            )
            sqlite.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                    "VALUES(42, 'e52f69dc6eb6cc1a351e6f703b1d49e4')",
            )
            sqlite.execSQL(
                "INSERT INTO decks (id, title, description, createdAt, updatedAt) " +
                    "VALUES (1, 'Biology', 'Cells and genes', 1000, 3000)",
            )
            sqlite.execSQL(
                "INSERT INTO decks (id, title, description, createdAt, updatedAt) " +
                    "VALUES (2, 'History', '', 2000, 2000)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (30, 1, 'Q1', 'Alpha', 1001, 1001)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (31, 1, 'Q2', 'Beta', 1002, 1002)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (32, 1, 'Q3', 'Gamma', 1003, 1003)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (33, 1, 'Q4', 'Delta', 1004, 1004)",
            )
            sqlite.execSQL(
                "INSERT INTO flashcards " +
                    "(id, deckId, question, answer, createdAt, updatedAt) " +
                    "VALUES (34, 2, 'Who built it?', 'A team', 2001, 2001)",
            )
            sqlite.execSQL(
                "INSERT INTO card_review_state " +
                    "(flashcardId, repetitions, intervalDays, easeFactor, dueAt, lastReviewedAt, updatedAt) " +
                    "VALUES (30, 2, 3, 2.5, 5000, 4000, 4000)",
            )
            sqlite.execSQL(
                "INSERT INTO card_review_state " +
                    "(flashcardId, repetitions, intervalDays, easeFactor, dueAt, lastReviewedAt, updatedAt) " +
                    "VALUES (34, 0, 0, 2.5, 6000, NULL, 6000)",
            )
            sqlite.execSQL(
                "INSERT INTO review_events " +
                    "(id, flashcardId, quality, previousIntervalDays, newIntervalDays, " +
                    "previousEaseFactor, newEaseFactor, reviewedAt, nextDueAt) " +
                    "VALUES (200, 30, 4, 1, 3, 2.5, 2.5, 3000, 5000)",
            )
            sqlite.execSQL(
                "INSERT INTO documents " +
                    "(id, title, storedFileName, sha256, fileSizeBytes, pageCount, " +
                    "lastPageIndex, importedAt, lastOpenedAt) " +
                    "VALUES (50, 'Existing PDF', 'doc-existing.pdf', 'existing-sha', " +
                    "2048, 10, 3, 6000, 7000)",
            )
            sqlite.execSQL("PRAGMA user_version = 3")
        } finally {
            sqlite.close()
        }
    }

    private fun openMigratedDatabase(databaseName: String): RecallKitDatabase =
        Room.databaseBuilder(context, RecallKitDatabase::class.java, databaseName)
            .addMigrations(*RecallKitDatabase.MIGRATIONS)
            .build()

    @Test
    fun migratesVersionOneToLatestPreservingDecksCardsAndAddingInitialState() = runBlocking {
        createVersionOneDatabase()
        val database = openMigratedDatabase(databaseNameV1)
        try {
            assertEquals(4, database.openHelper.readableDatabase.version)

            val decks = database.deckDao().observeDecksWithCardCount().first()
            assertEquals(listOf(2L, 1L), decks.map { it.id })
            assertEquals("Biology", decks.last().title)
            assertEquals("Cells and genes", decks.last().description)
            assertEquals(100L, decks.last().createdAt)
            assertEquals("History", decks.first().title)
            assertEquals("", decks.first().description)
            assertEquals(300L, decks.first().updatedAt)
            assertEquals(listOf(1, 1), decks.map { it.cardCount })

            val cards = database.flashcardDao().observeFlashcards(1L).first()
            assertEquals(1, cards.size)
            val card = cards.single()
            assertEquals(10L, card.id)
            assertEquals("What is a cell?", card.question)
            assertEquals("Basic unit of life", card.answer)
            assertEquals(110L, card.createdAt)
            assertEquals(120L, card.updatedAt)

            val state10 = requireNotNull(database.reviewDao().getSchedule(10L))
            assertEquals(10L, state10.flashcardId)
            assertEquals(0, state10.repetitions)
            assertEquals(0, state10.intervalDays)
            assertEquals(2.5, state10.easeFactor, 0.0)
            assertEquals(110L, state10.dueAt)
            assertNull(state10.lastReviewedAt)
            assertEquals(110L, state10.updatedAt)

            val state11 = requireNotNull(database.reviewDao().getSchedule(11L))
            assertEquals(11L, state11.flashcardId)
            assertEquals(0, state11.repetitions)
            assertEquals(0, state11.intervalDays)
            assertEquals(2.5, state11.easeFactor, 0.0)
            assertEquals(500L, state11.dueAt)
            assertNull(state11.lastReviewedAt)
            assertEquals(500L, state11.updatedAt)

            val foreignKeyCursor = database.openHelper.readableDatabase.query(
                "PRAGMA foreign_key_check",
            )
            try {
                assertEquals(0, foreignKeyCursor.count)
            } finally {
                foreignKeyCursor.close()
            }

            assertTrue(database.reviewDao().observeHistory(10).first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun reviewHistoryAndQueueWorkAfterMigration() = runBlocking {
        createVersionOneDatabase()
        val database = openMigratedDatabase(databaseNameV1)
        try {
            var now = 1_000_000L
            val repository = ReviewRepositoryImpl(
                reviewDao = database.reviewDao(),
                scheduler = Sm2Scheduler { now },
                transactionRunner = RoomTransactionRunner(database),
                timeProvider = { now },
            )

            assertEquals(
                listOf(10L, 11L),
                repository.observeDueQueue().first().map { it.flashcard.id },
            )

            val result = repository.submitReview(10L, ReviewRating.GOOD)

            assertEquals(1, result.newIntervalDays)
            assertEquals(now + Sm2Scheduler.MILLIS_PER_DAY, result.nextDueAt)
            val state = requireNotNull(database.reviewDao().getSchedule(10L))
            assertEquals(1, state.repetitions)
            assertEquals(1, state.intervalDays)
            assertEquals(2.5, state.easeFactor, 0.0)
            assertEquals(now + Sm2Scheduler.MILLIS_PER_DAY, state.dueAt)
            assertEquals(now, state.lastReviewedAt)
            assertEquals(now, state.updatedAt)

            val history = repository.observeHistory(10).first()
            assertEquals(1, history.size)
            val item = history.single()
            assertNotNull(item.event.id)
            assertEquals(10L, item.event.flashcardId)
            assertEquals(4, item.event.quality)
            assertEquals(0, item.event.previousIntervalDays)
            assertEquals(1, item.event.newIntervalDays)
            assertEquals(2.5, item.event.previousEaseFactor, 0.0)
            assertEquals(2.5, item.event.newEaseFactor, 0.0)
            assertEquals(now, item.event.reviewedAt)
            assertEquals(now + Sm2Scheduler.MILLIS_PER_DAY, item.event.nextDueAt)
            assertEquals("What is a cell?", item.flashcardQuestion)
            assertEquals("Biology", item.deckTitle)

            assertEquals(
                listOf(11L),
                repository.observeDueQueue().first().map { it.flashcard.id },
            )
            val summary = repository.observeSummary().first()
            assertEquals(1, summary.dueCount)
            assertEquals(1, summary.upcomingCount)
        } finally {
            database.close()
        }
    }

    @Test
    fun migratesVersionTwoToLatestPreservingDecksCardsReviewStateAndHistory() = runBlocking {
        createVersionTwoDatabase()
        val database = openMigratedDatabase(databaseNameV2)
        try {
            assertEquals(4, database.openHelper.readableDatabase.version)

            // Existing decks preserved
            val decks = database.deckDao().observeDecksWithCardCount().first()
            assertEquals(listOf(2L, 1L), decks.map { it.id })
            assertEquals("Chemistry", decks.first().title)
            assertEquals("", decks.first().description)
            assertEquals(3000L, decks.first().updatedAt)
            assertEquals("Physics", decks.last().title)
            assertEquals("Mechanics", decks.last().description)
            assertEquals(1000L, decks.last().createdAt)
            assertEquals(listOf(1, 1), decks.map { it.cardCount })

            // Existing cards preserved
            val cards = database.flashcardDao().observeFlashcards(1L).first()
            assertEquals(1, cards.size)
            val card = cards.single()
            assertEquals(20L, card.id)
            assertEquals("What is force?", card.question)
            assertEquals("Mass * Acceleration", card.answer)
            assertEquals(1010L, card.createdAt)
            assertEquals(1010L, card.updatedAt)

            // Existing review state preserved
            val state20 = requireNotNull(database.reviewDao().getSchedule(20L))
            assertEquals(20L, state20.flashcardId)
            assertEquals(2, state20.repetitions)
            assertEquals(3, state20.intervalDays)
            assertEquals(2.5, state20.easeFactor, 0.0)
            assertEquals(5000L, state20.dueAt)
            assertEquals(4000L, state20.lastReviewedAt)
            assertEquals(4000L, state20.updatedAt)

            val state21 = requireNotNull(database.reviewDao().getSchedule(21L))
            assertEquals(21L, state21.flashcardId)
            assertEquals(0, state21.repetitions)
            assertEquals(0, state21.intervalDays)
            assertEquals(2.5, state21.easeFactor, 0.0)
            assertEquals(6000L, state21.dueAt)
            assertNull(state21.lastReviewedAt)
            assertEquals(6000L, state21.updatedAt)

            // Existing review history preserved
            val history = database.reviewDao().observeHistory(10).first()
            assertEquals(1, history.size)
            val event = history.single()
            assertEquals(100L, event.eventId)
            assertEquals(20L, event.flashcardId)
            assertEquals(3, event.quality)
            assertEquals(1, event.previousIntervalDays)
            assertEquals(3, event.newIntervalDays)
            assertEquals(2.5, event.previousEaseFactor, 0.0)
            assertEquals(2.5, event.newEaseFactor, 0.0)
            assertEquals(3000L, event.reviewedAt)
            assertEquals(5000L, event.nextDueAt)
            assertEquals("What is force?", event.question)
            assertEquals("Physics", event.deckTitle)

            // Documents table created and functional
            val docId = database.documentDao().insert(
                DocumentEntity(
                    title = "Migrated PDF",
                    storedFileName = "doc-migrated.pdf",
                    sha256 = "migrated-sha",
                    fileSizeBytes = 4096,
                    pageCount = 0,
                    lastPageIndex = 0,
                    importedAt = 7000L,
                    lastOpenedAt = null,
                ),
            )
            assertTrue(docId > 0L)
            val doc = requireNotNull(database.documentDao().getDocument(docId))
            assertEquals("Migrated PDF", doc.title)
            assertEquals("doc-migrated.pdf", doc.storedFileName)
            assertEquals("migrated-sha", doc.sha256)

            // Unique indexes enforce constraints
            val shaError = runCatching {
                runBlocking {
                    database.documentDao().insert(
                        DocumentEntity(
                            title = "Duplicate",
                            storedFileName = "doc-dup.pdf",
                            sha256 = "migrated-sha",
                            fileSizeBytes = 100,
                            pageCount = 0,
                            lastPageIndex = 0,
                            importedAt = 8000L,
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

            val foreignKeyCursor = database.openHelper.readableDatabase.query(
                "PRAGMA foreign_key_check",
            )
            try {
                assertEquals(0, foreignKeyCursor.count)
            } finally {
                foreignKeyCursor.close()
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun migratesVersionThreeToVersionFourPreservingAllExistingDataAndAddingQuizPersistence() = runBlocking {
        createVersionThreeDatabase()
        val database = openMigratedDatabase(databaseNameV3)
        try {
            assertEquals(4, database.openHelper.readableDatabase.version)

            // Existing decks preserved
            val decks = database.deckDao().observeDecksWithCardCount().first()
            assertEquals(listOf(1L, 2L), decks.map { it.id })
            assertEquals("Biology", decks.first().title)
            assertEquals("Cells and genes", decks.first().description)
            assertEquals(1000L, decks.first().createdAt)
            assertEquals(3000L, decks.first().updatedAt)
            assertEquals(4, decks.first().cardCount)
            assertEquals("History", decks.last().title)
            assertEquals("", decks.last().description)
            assertEquals(1, decks.last().cardCount)

            // Existing cards preserved
            val biologyCards = database.flashcardDao().observeFlashcards(1L).first()
            assertEquals(listOf(30L, 31L, 32L, 33L), biologyCards.map { it.id })
            assertEquals(listOf("Q1", "Q2", "Q3", "Q4"), biologyCards.map { it.question })
            assertEquals(listOf("Alpha", "Beta", "Gamma", "Delta"), biologyCards.map { it.answer })
            val historyCard = database.flashcardDao().getFlashcard(34L)
            assertNotNull(historyCard)
            assertEquals("Who built it?", historyCard!!.question)

            // Existing review state and history preserved
            val state30 = requireNotNull(database.reviewDao().getSchedule(30L))
            assertEquals(2, state30.repetitions)
            assertEquals(3, state30.intervalDays)
            assertEquals(2.5, state30.easeFactor, 0.0)
            assertEquals(5000L, state30.dueAt)
            assertEquals(4000L, state30.lastReviewedAt)
            assertEquals(4000L, state30.updatedAt)

            val state34 = requireNotNull(database.reviewDao().getSchedule(34L))
            assertEquals(0, state34.repetitions)
            assertEquals(6000L, state34.dueAt)
            assertNull(state34.lastReviewedAt)

            val reviewHistory = database.reviewDao().observeHistory(10).first()
            assertEquals(1, reviewHistory.size)
            val event = reviewHistory.single()
            assertEquals(200L, event.eventId)
            assertEquals(30L, event.flashcardId)
            assertEquals(4, event.quality)
            assertEquals(1, event.previousIntervalDays)
            assertEquals(3, event.newIntervalDays)
            assertEquals(3000L, event.reviewedAt)
            assertEquals(5000L, event.nextDueAt)
            assertEquals("Q1", event.question)
            assertEquals("Biology", event.deckTitle)

            // Existing document preserved and unique indexes still enforced
            val existingDocument = requireNotNull(database.documentDao().getDocument(50L))
            assertEquals("Existing PDF", existingDocument.title)
            assertEquals("doc-existing.pdf", existingDocument.storedFileName)
            assertEquals("existing-sha", existingDocument.sha256)
            assertEquals(2048L, existingDocument.fileSizeBytes)
            assertEquals(10, existingDocument.pageCount)
            assertEquals(3, existingDocument.lastPageIndex)
            assertEquals(6000L, existingDocument.importedAt)
            assertEquals(7000L, existingDocument.lastOpenedAt)

            val duplicateDocumentError = runCatching {
                database.documentDao().insert(
                    DocumentEntity(
                        title = "Duplicate",
                        storedFileName = "doc-dup.pdf",
                        sha256 = "existing-sha",
                        fileSizeBytes = 100,
                        pageCount = 0,
                        lastPageIndex = 0,
                        importedAt = 8000L,
                        lastOpenedAt = null,
                    ),
                )
            }.exceptionOrNull()
            assertTrue(
                "Expected SQLiteConstraintException but was $duplicateDocumentError",
                duplicateDocumentError is SQLiteConstraintException ||
                    duplicateDocumentError?.cause is SQLiteConstraintException,
            )

            // New quiz tables accept persisted attempts and snapshots
            var now = 20_000L
            val quizRepository = QuizRepositoryImpl(
                deckDao = database.deckDao(),
                flashcardDao = database.flashcardDao(),
                quizDao = database.quizDao(),
                transactionRunner = RoomTransactionRunner(database),
                timeProvider = { now },
            )
            val options = quizRepository.observeQuizDecks().first()
            assertEquals(listOf(1L, 2L), options.map { it.deckId })
            assertTrue(options[0].canGenerate)
            assertEquals(4, options[0].eligibleQuestionCount)
            assertEquals(4, options[0].distinctAnswerCount)
            assertEquals(4, options[0].maxQuestions)
            assertTrue(!options[1].canGenerate)

            val quiz = quizRepository.generateQuiz(1L, questionCount = 2)
            assertEquals(1L, quiz.deckId)
            assertEquals("Biology", quiz.deckTitle)
            assertEquals(2, quiz.questions.size)
            val selected = quiz.questions.mapIndexed { index, question ->
                if (index == 0) {
                    question.correctOptionIndex
                } else {
                    (question.correctOptionIndex + 1) % question.options.size
                }
            }
            now = 30_000L
            val saved = quizRepository.saveCompletedAttempt(
                QuizSubmission(
                    deckId = quiz.deckId,
                    deckTitle = quiz.deckTitle,
                    startedAt = quiz.startedAt,
                    questions = quiz.questions,
                    selectedOptionIndices = selected,
                ),
            )
            assertEquals(2, saved.totalQuestions)
            assertEquals(1, saved.correctCount)
            assertEquals(1, saved.incorrectCount)
            assertEquals(50.0, saved.percentage, 0.0)
            assertEquals(20_000L, saved.startedAt)
            assertEquals(30_000L, saved.completedAt)

            val storedHistory = quizRepository.observeHistory(10).first()
            assertEquals(listOf(saved.id), storedHistory.map { it.id })
            val detail = requireNotNull(quizRepository.observeAttemptDetail(saved.id).first())
            assertEquals(saved, detail.attempt)
            assertEquals(2, detail.questions.size)
            assertEquals(listOf(0, 1), detail.questions.map { it.orderIndex })
            assertEquals(quiz.questions[0].question, detail.questions[0].questionText)
            assertEquals(quiz.questions[0].options, detail.questions[0].options)
            assertEquals(quiz.questions[0].correctAnswer, detail.questions[0].correctAnswer)
            assertEquals(quiz.questions[0].options[selected[0]], detail.questions[0].selectedAnswer)
            assertEquals(true, detail.questions[0].isCorrect)
            assertEquals(false, detail.questions[1].isCorrect)

            // Quiz schema constraints: unique (attemptId, orderIndex) and foreign keys
            val duplicateOrderError = runCatching {
                database.quizDao().insertQuestions(
                    listOf(
                        QuizAttemptQuestionEntity(
                            attemptId = saved.id,
                            flashcardId = null,
                            orderIndex = 0,
                            questionText = "Duplicate position",
                            option1 = "A",
                            option2 = "B",
                            option3 = "C",
                            option4 = "D",
                            correctOptionIndex = 0,
                            selectedOptionIndex = 0,
                            correctAnswer = "A",
                            selectedAnswer = "A",
                            isCorrect = true,
                        ),
                    ),
                )
            }.exceptionOrNull()
            assertTrue(
                "Expected SQLiteConstraintException but was $duplicateOrderError",
                duplicateOrderError is SQLiteConstraintException ||
                    duplicateOrderError?.cause is SQLiteConstraintException,
            )

            val orphanAttemptError = runCatching {
                database.quizDao().insertAttempt(
                    QuizAttemptEntity(
                        deckId = 999L,
                        deckTitle = "Orphan",
                        startedAt = 1L,
                        completedAt = 2L,
                        totalQuestions = 1,
                        correctCount = 0,
                        incorrectCount = 1,
                        percentage = 0.0,
                    ),
                )
            }.exceptionOrNull()
            assertTrue(
                "Expected SQLiteConstraintException but was $orphanAttemptError",
                orphanAttemptError is SQLiteConstraintException ||
                    orphanAttemptError?.cause is SQLiteConstraintException,
            )

            val foreignKeyCursor = database.openHelper.readableDatabase.query(
                "PRAGMA foreign_key_check",
            )
            try {
                assertEquals(0, foreignKeyCursor.count)
            } finally {
                foreignKeyCursor.close()
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun documentsAndQuizWorkAfterFullMigrationChain() = runBlocking {
        // Start from v1, migrate to v4
        createVersionOneDatabase()
        val database = openMigratedDatabase(databaseNameV1)
        try {
            assertEquals(4, database.openHelper.readableDatabase.version)

            // v1 data still accessible
            val decks = database.deckDao().observeDecksWithCardCount().first()
            assertEquals(listOf(2L, 1L), decks.map { it.id })

            // Documents table exists and works
            val docId = database.documentDao().insert(
                DocumentEntity(
                    title = "Full Chain PDF",
                    storedFileName = "doc-chain.pdf",
                    sha256 = "chain-sha",
                    fileSizeBytes = 2048,
                    pageCount = 0,
                    lastPageIndex = 0,
                    importedAt = 9000L,
                    lastOpenedAt = null,
                ),
            )
            assertTrue(docId > 0L)
            val doc = requireNotNull(database.documentDao().getDocument(docId))
            assertEquals("Full Chain PDF", doc.title)

            // Review features still work
            var now = 2_000_000L
            val repository = ReviewRepositoryImpl(
                reviewDao = database.reviewDao(),
                scheduler = Sm2Scheduler { now },
                transactionRunner = RoomTransactionRunner(database),
                timeProvider = { now },
            )
            val result = repository.submitReview(10L, ReviewRating.GOOD)
            assertEquals(1, result.newIntervalDays)

            // Quiz tables exist and work through the full migration chain
            val attemptId = database.quizDao().insertAttempt(
                QuizAttemptEntity(
                    deckId = 1L,
                    deckTitle = "Biology",
                    startedAt = 100L,
                    completedAt = 200L,
                    totalQuestions = 1,
                    correctCount = 1,
                    incorrectCount = 0,
                    percentage = 100.0,
                ),
            )
            database.quizDao().insertQuestions(
                listOf(
                    QuizAttemptQuestionEntity(
                        attemptId = attemptId,
                        flashcardId = 10L,
                        orderIndex = 0,
                        questionText = "What is a cell?",
                        option1 = "Basic unit of life",
                        option2 = "Other",
                        option3 = "Other 2",
                        option4 = "Other 3",
                        correctOptionIndex = 0,
                        selectedOptionIndex = 0,
                        correctAnswer = "Basic unit of life",
                        selectedAnswer = "Basic unit of life",
                        isCorrect = true,
                    ),
                ),
            )
            val attempt = requireNotNull(database.quizDao().observeAttempt(attemptId).first())
            assertEquals("Biology", attempt.deckTitle)
            assertEquals(1, database.quizDao().observeQuestions(attemptId).first().size)
        } finally {
            database.close()
        }
    }
}
