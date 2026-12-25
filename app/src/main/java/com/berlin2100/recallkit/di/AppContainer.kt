package com.berlin2100.recallkit.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.berlin2100.recallkit.BuildConfig
import com.berlin2100.recallkit.core.database.RecallKitDatabase
import com.berlin2100.recallkit.core.pdf.AndroidPdfDocumentRenderer
import com.berlin2100.recallkit.core.pdf.PdfDocumentRenderer
import com.berlin2100.recallkit.data.document.DocumentFileStore
import com.berlin2100.recallkit.data.document.ManagedDocumentFileStore
import com.berlin2100.recallkit.data.repository.DeckRepositoryImpl
import com.berlin2100.recallkit.data.repository.DocumentRepositoryImpl
import com.berlin2100.recallkit.data.repository.FlashcardRepositoryImpl
import com.berlin2100.recallkit.data.repository.QuizRepositoryImpl
import com.berlin2100.recallkit.data.repository.ReviewRepositoryImpl
import com.berlin2100.recallkit.data.repository.RoomTransactionRunner
import com.berlin2100.recallkit.data.repository.SearchRepositoryImpl
import com.berlin2100.recallkit.data.repository.StatisticsRepositoryImpl
import com.berlin2100.recallkit.data.backup.BackupRepositoryImpl
import com.berlin2100.recallkit.data.settings.DataStoreSettingsRepository
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.quiz.QuizGenerator
import com.berlin2100.recallkit.domain.repository.DeckRepository
import com.berlin2100.recallkit.domain.repository.DocumentRepository
import com.berlin2100.recallkit.domain.repository.FlashcardRepository
import com.berlin2100.recallkit.domain.repository.QuizRepository
import com.berlin2100.recallkit.domain.repository.ReviewRepository
import com.berlin2100.recallkit.domain.repository.BackupRepository
import com.berlin2100.recallkit.domain.repository.SearchRepository
import com.berlin2100.recallkit.domain.repository.SettingsRepository
import com.berlin2100.recallkit.domain.repository.StatisticsRepository
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler
import com.berlin2100.recallkit.domain.usecase.ApplyRestoreUseCase
import com.berlin2100.recallkit.domain.usecase.CancelRestoreUseCase
import com.berlin2100.recallkit.domain.usecase.CreateBackupUseCase
import com.berlin2100.recallkit.domain.usecase.CreateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.CreateFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetDecksUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckCardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentFileUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.GetDocumentsUseCase
import com.berlin2100.recallkit.domain.usecase.GetDueFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.GenerateQuizUseCase
import com.berlin2100.recallkit.domain.usecase.GetNextReviewUseCase
import com.berlin2100.recallkit.domain.usecase.GetQuizAttemptDetailUseCase
import com.berlin2100.recallkit.domain.usecase.GetQuizDecksUseCase
import com.berlin2100.recallkit.domain.usecase.GetQuizHistoryUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewHistoryUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewSummaryUseCase
import com.berlin2100.recallkit.domain.usecase.GetSettingsUseCase
import com.berlin2100.recallkit.domain.usecase.GetStatisticsUseCase
import com.berlin2100.recallkit.domain.usecase.ImportDocumentUseCase
import com.berlin2100.recallkit.domain.usecase.PrepareRestoreUseCase
import com.berlin2100.recallkit.domain.usecase.SaveQuizAttemptUseCase
import com.berlin2100.recallkit.domain.usecase.SearchUseCase
import com.berlin2100.recallkit.domain.usecase.SetLanguageUseCase
import com.berlin2100.recallkit.domain.usecase.SetThemeUseCase
import com.berlin2100.recallkit.domain.usecase.SubmitReviewUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.UpdatePageCountUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateReadingProgressUseCase
import java.io.File
import java.util.Locale

/**
 * Lightweight manual dependency container owned by
 * [com.berlin2100.recallkit.RecallKitApplication].
 *
 * The database and repositories are created lazily on first use; use cases
 * are immutable and depend only on domain repository interfaces.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    private val database: RecallKitDatabase by lazy { RecallKitDatabase.create(appContext) }

    private val deckRepository: DeckRepository by lazy {
        DeckRepositoryImpl(database.deckDao())
    }

    private val flashcardRepository: FlashcardRepository by lazy {
        FlashcardRepositoryImpl(database.flashcardDao())
    }

    private val scheduler = Sm2Scheduler()

    private val reviewRepository: ReviewRepository by lazy {
        ReviewRepositoryImpl(
            reviewDao = database.reviewDao(),
            scheduler = scheduler,
            transactionRunner = RoomTransactionRunner(database),
        )
    }

    private val documentFileStore: DocumentFileStore by lazy {
        ManagedDocumentFileStore(File(appContext.filesDir, DOCUMENTS_DIRECTORY))
    }

    private val documentRepository: DocumentRepository by lazy {
        DocumentRepositoryImpl(
            documentDao = database.documentDao(),
            fileStore = documentFileStore,
        )
    }

    private val quizRepository: QuizRepository by lazy {
        QuizRepositoryImpl(
            deckDao = database.deckDao(),
            flashcardDao = database.flashcardDao(),
            quizDao = database.quizDao(),
            generator = QuizGenerator(),
            transactionRunner = RoomTransactionRunner(database),
        )
    }

    private val statisticsRepository: StatisticsRepository by lazy {
        StatisticsRepositoryImpl(
            statisticsDao = database.statisticsDao(),
            reviewDao = database.reviewDao(),
            quizDao = database.quizDao(),
        )
    }

    private val searchRepository: SearchRepository by lazy {
        SearchRepositoryImpl(database.searchDao())
    }

    /** First-run language mirrors the device locale before the user chooses. */
    val initialSettings: AppSettings = AppSettings(
        language = if (Locale.getDefault().language.equals("fa", ignoreCase = true)) {
            AppLanguage.PERSIAN
        } else {
            AppLanguage.ENGLISH
        },
    )

    private val settingsDataStore by lazy {
        PreferenceDataStoreFactory.create(
            produceFile = { appContext.preferencesDataStoreFile(SETTINGS_DATASTORE_NAME) },
        )
    }

    private val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(
            dataStore = settingsDataStore,
            defaultLanguage = initialSettings.language,
        )
    }

    private val backupRepository: BackupRepository by lazy {
        BackupRepositoryImpl(
            backupDao = database.backupDao(),
            transactionRunner = RoomTransactionRunner(database),
            settingsRepository = settingsRepository,
            documentsDirectory = File(appContext.filesDir, DOCUMENTS_DIRECTORY),
            stagingRoot = File(appContext.filesDir, BACKUP_STAGING_DIRECTORY),
            appVersion = BuildConfig.VERSION_NAME,
        )
    }

    val pdfDocumentRenderer: PdfDocumentRenderer = AndroidPdfDocumentRenderer()

    val getDecksUseCase = GetDecksUseCase(deckRepository)
    val getDeckUseCase = GetDeckUseCase(deckRepository)
    val createDeckUseCase = CreateDeckUseCase(deckRepository)
    val updateDeckUseCase = UpdateDeckUseCase(deckRepository)
    val deleteDeckUseCase = DeleteDeckUseCase(deckRepository)

    val getFlashcardsUseCase = GetFlashcardsUseCase(flashcardRepository)
    val getDeckCardsUseCase = GetDeckCardsUseCase(flashcardRepository)
    val getFlashcardUseCase = GetFlashcardUseCase(flashcardRepository)
    val createFlashcardUseCase = CreateFlashcardUseCase(flashcardRepository)
    val updateFlashcardUseCase = UpdateFlashcardUseCase(flashcardRepository)
    val deleteFlashcardUseCase = DeleteFlashcardUseCase(flashcardRepository)

    val getDueFlashcardsUseCase = GetDueFlashcardsUseCase(reviewRepository)
    val getReviewSummaryUseCase = GetReviewSummaryUseCase(reviewRepository)
    val submitReviewUseCase = SubmitReviewUseCase(reviewRepository)
    val getReviewHistoryUseCase = GetReviewHistoryUseCase(reviewRepository)
    val getNextReviewUseCase = GetNextReviewUseCase(reviewRepository)

    val getDocumentsUseCase = GetDocumentsUseCase(documentRepository)
    val getDocumentUseCase = GetDocumentUseCase(documentRepository)
    val getDocumentFileUseCase = GetDocumentFileUseCase(documentRepository)
    val importDocumentUseCase = ImportDocumentUseCase(documentRepository)
    val deleteDocumentUseCase = DeleteDocumentUseCase(documentRepository)
    val updateReadingProgressUseCase = UpdateReadingProgressUseCase(documentRepository)
    val updatePageCountUseCase = UpdatePageCountUseCase(documentRepository)

    val getQuizDecksUseCase = GetQuizDecksUseCase(quizRepository)
    val generateQuizUseCase = GenerateQuizUseCase(quizRepository)
    val saveQuizAttemptUseCase = SaveQuizAttemptUseCase(quizRepository)
    val getQuizHistoryUseCase = GetQuizHistoryUseCase(quizRepository)
    val getQuizAttemptDetailUseCase = GetQuizAttemptDetailUseCase(quizRepository)

    val getStatisticsUseCase = GetStatisticsUseCase(statisticsRepository)

    val searchUseCase = SearchUseCase(searchRepository)

    val getSettingsUseCase = GetSettingsUseCase(settingsRepository)
    val setLanguageUseCase = SetLanguageUseCase(settingsRepository)
    val setThemeUseCase = SetThemeUseCase(settingsRepository)
    val createBackupUseCase = CreateBackupUseCase(backupRepository)
    val prepareRestoreUseCase = PrepareRestoreUseCase(backupRepository)
    val applyRestoreUseCase = ApplyRestoreUseCase(backupRepository)
    val cancelRestoreUseCase = CancelRestoreUseCase(backupRepository)

    private companion object {
        const val DOCUMENTS_DIRECTORY = "documents"
        const val BACKUP_STAGING_DIRECTORY = "backup-staging"
        const val SETTINGS_DATASTORE_NAME = "recallkit_settings"
    }
}
