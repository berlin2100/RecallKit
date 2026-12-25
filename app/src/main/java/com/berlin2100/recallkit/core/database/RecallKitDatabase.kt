package com.berlin2100.recallkit.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Room database for RecallKit. It is the single source of truth for decks,
 * flashcards, review scheduling, and imported document metadata.
 *
 * ## Schema and migration strategy
 *
 * - The schema version is explicit and currently **4** (version 1 added decks
 *   and flashcards; version 2 added SM-2 review state and review history;
 *   version 3 added imported PDF document metadata and reading progress;
 *   version 4 added completed quiz attempts and per-question snapshots).
 * - Schemas are exported to `app/schemas` by the Room KSP processor so every
 *   version change can be reviewed and covered by migration tests.
 * - Any future schema change must bump [Database.version], add the schema JSON,
 *   and register an explicit [Migration] in [MIGRATIONS]. The production
 *   builder deliberately does **not** call `fallbackToDestructiveMigration()`,
 *   so missing migrations fail loudly instead of erasing user data.
 */
@Database(
    entities = [
        DeckEntity::class,
        FlashcardEntity::class,
        CardReviewStateEntity::class,
        ReviewEventEntity::class,
        DocumentEntity::class,
        QuizAttemptEntity::class,
        QuizAttemptQuestionEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class RecallKitDatabase : RoomDatabase() {

    abstract fun deckDao(): DeckDao

    abstract fun flashcardDao(): FlashcardDao

    abstract fun reviewDao(): ReviewDao

    abstract fun documentDao(): DocumentDao

    abstract fun quizDao(): QuizDao

    abstract fun statisticsDao(): StatisticsDao

    abstract fun backupDao(): BackupDao

    abstract fun searchDao(): SearchDao

    companion object {
        const val DATABASE_NAME = "recallkit.db"

        /** Explicit migrations from version N to N + 1. */
        val MIGRATIONS: Array<Migration> = RecallKitMigrations.ALL

        fun create(context: Context): RecallKitDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RecallKitDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
