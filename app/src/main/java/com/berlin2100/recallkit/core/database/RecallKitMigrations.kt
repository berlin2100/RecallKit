package com.berlin2100.recallkit.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit migrations for [RecallKitDatabase]. Production never uses
 * destructive fallback; every version bump must add a migration here.
 */
object RecallKitMigrations {

    /**
     * Adds SM-2 scheduling state and review history tables.
     *
     * Existing flashcards keep their decks and content untouched and each
     * receives a valid initial schedule (0 repetitions, 0-day interval, ease
     * factor 2.5, due immediately at its creation timestamp). No data is
     * dropped or reset.
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `card_review_state` (
                    `flashcardId` INTEGER NOT NULL,
                    `repetitions` INTEGER NOT NULL,
                    `intervalDays` INTEGER NOT NULL,
                    `easeFactor` REAL NOT NULL,
                    `dueAt` INTEGER NOT NULL,
                    `lastReviewedAt` INTEGER,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`flashcardId`),
                    FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_card_review_state_dueAt` " +
                    "ON `card_review_state` (`dueAt`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `review_events` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `flashcardId` INTEGER NOT NULL,
                    `quality` INTEGER NOT NULL,
                    `previousIntervalDays` INTEGER NOT NULL,
                    `newIntervalDays` INTEGER NOT NULL,
                    `previousEaseFactor` REAL NOT NULL,
                    `newEaseFactor` REAL NOT NULL,
                    `reviewedAt` INTEGER NOT NULL,
                    `nextDueAt` INTEGER NOT NULL,
                    FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_review_events_flashcardId` " +
                    "ON `review_events` (`flashcardId`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_review_events_reviewedAt` " +
                    "ON `review_events` (`reviewedAt`)",
            )
            db.execSQL(
                """
                INSERT INTO `card_review_state` (
                    `flashcardId`,
                    `repetitions`,
                    `intervalDays`,
                    `easeFactor`,
                    `dueAt`,
                    `lastReviewedAt`,
                    `updatedAt`
                )
                SELECT
                    `id`,
                    0,
                    0,
                    2.5,
                    `createdAt`,
                    NULL,
                    `createdAt`
                FROM `flashcards`
                """.trimIndent(),
            )
        }
    }

    /**
     * Adds imported document metadata and reading progress.
     *
     * Existing decks, flashcards, review state, and review history are left
     * untouched. The PDF files themselves stay in app-managed internal
     * storage; this table only stores metadata and relative file names.
     */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `documents` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `storedFileName` TEXT NOT NULL,
                    `sha256` TEXT NOT NULL,
                    `fileSizeBytes` INTEGER NOT NULL,
                    `pageCount` INTEGER NOT NULL,
                    `lastPageIndex` INTEGER NOT NULL,
                    `importedAt` INTEGER NOT NULL,
                    `lastOpenedAt` INTEGER
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_sha256` " +
                    "ON `documents` (`sha256`)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_storedFileName` " +
                    "ON `documents` (`storedFileName`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_documents_importedAt` " +
                    "ON `documents` (`importedAt`)",
            )
        }
    }

    /**
     * Adds completed quiz attempts and per-question answer snapshots.
     *
     * Existing decks, flashcards, review state, review events, and documents
     * are left untouched. The quiz tables start empty; deleting a deck or card
     * later clears the corresponding nullable reference while preserving the
     * attempt snapshot.
     */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `quiz_attempts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `deckId` INTEGER,
                    `deckTitle` TEXT NOT NULL,
                    `startedAt` INTEGER NOT NULL,
                    `completedAt` INTEGER NOT NULL,
                    `totalQuestions` INTEGER NOT NULL,
                    `correctCount` INTEGER NOT NULL,
                    `incorrectCount` INTEGER NOT NULL,
                    `percentage` REAL NOT NULL,
                    FOREIGN KEY(`deckId`) REFERENCES `decks`(`id`)
                        ON UPDATE NO ACTION ON DELETE SET NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_quiz_attempts_deckId` " +
                    "ON `quiz_attempts` (`deckId`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_quiz_attempts_completedAt` " +
                    "ON `quiz_attempts` (`completedAt`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `quiz_attempt_questions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `attemptId` INTEGER NOT NULL,
                    `flashcardId` INTEGER,
                    `orderIndex` INTEGER NOT NULL,
                    `questionText` TEXT NOT NULL,
                    `option1` TEXT NOT NULL,
                    `option2` TEXT NOT NULL,
                    `option3` TEXT NOT NULL,
                    `option4` TEXT NOT NULL,
                    `correctOptionIndex` INTEGER NOT NULL,
                    `selectedOptionIndex` INTEGER NOT NULL,
                    `correctAnswer` TEXT NOT NULL,
                    `selectedAnswer` TEXT NOT NULL,
                    `isCorrect` INTEGER NOT NULL,
                    FOREIGN KEY(`attemptId`) REFERENCES `quiz_attempts`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`)
                        ON UPDATE NO ACTION ON DELETE SET NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_quiz_attempt_questions_attemptId` " +
                    "ON `quiz_attempt_questions` (`attemptId`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_quiz_attempt_questions_flashcardId` " +
                    "ON `quiz_attempt_questions` (`flashcardId`)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_quiz_attempt_questions_attemptId_orderIndex` " +
                    "ON `quiz_attempt_questions` (`attemptId`, `orderIndex`)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
