package com.berlin2100.recallkit.testing

import com.berlin2100.recallkit.core.database.BackupDao
import com.berlin2100.recallkit.core.database.CardReviewStateEntity
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.data.repository.TransactionRunner
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.model.BackupResult
import com.berlin2100.recallkit.domain.model.BackupSummary
import com.berlin2100.recallkit.domain.model.RestoreApplyResult
import com.berlin2100.recallkit.domain.model.RestorePreparationResult
import com.berlin2100.recallkit.domain.repository.BackupRepository
import com.berlin2100.recallkit.domain.repository.SettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import java.security.MessageDigest

data class FakeBackupData(
    val decks: List<DeckEntity> = emptyList(),
    val flashcards: List<FlashcardEntity> = emptyList(),
    val reviewStates: List<CardReviewStateEntity> = emptyList(),
    val reviewEvents: List<ReviewEventEntity> = emptyList(),
    val documents: List<DocumentEntity> = emptyList(),
    val quizAttempts: List<QuizAttemptEntity> = emptyList(),
    val quizQuestions: List<QuizAttemptQuestionEntity> = emptyList(),
)

/**
 * In-memory [BackupDao] fake with ordered snapshots and rollback-style failure
 * injection inside [replaceAll]. Replacements restore the previous lists when
 * an injected failure occurs, mirroring a Room transaction rollback.
 */
class FakeBackupDao : BackupDao {
    var data = FakeBackupData()

    var getAllFailure: Throwable? = null
    var replaceFailure: Throwable? = null
    var replaceCalls = 0
    var lastReplacement: FakeBackupData? = null

    fun seed(snapshot: FakeBackupData) {
        data = snapshot
    }

    fun snapshot(): FakeBackupData = data

    fun restore(snapshot: FakeBackupData) {
        data = snapshot
    }

    override suspend fun getAllDecks(): List<DeckEntity> {
        getAllFailure?.let { throw it }
        return data.decks.sortedBy { it.id }
    }

    override suspend fun getAllFlashcards(): List<FlashcardEntity> {
        getAllFailure?.let { throw it }
        return data.flashcards.sortedBy { it.id }
    }

    override suspend fun getAllReviewStates(): List<CardReviewStateEntity> {
        getAllFailure?.let { throw it }
        return data.reviewStates.sortedBy { it.flashcardId }
    }

    override suspend fun getAllReviewEvents(): List<ReviewEventEntity> {
        getAllFailure?.let { throw it }
        return data.reviewEvents.sortedBy { it.id }
    }

    override suspend fun getAllDocuments(): List<DocumentEntity> {
        getAllFailure?.let { throw it }
        return data.documents.sortedBy { it.id }
    }

    override suspend fun getAllQuizAttempts(): List<QuizAttemptEntity> {
        getAllFailure?.let { throw it }
        return data.quizAttempts.sortedBy { it.id }
    }

    override suspend fun getAllQuizQuestions(): List<QuizAttemptQuestionEntity> {
        getAllFailure?.let { throw it }
        return data.quizQuestions.sortedBy { it.id }
    }

    override suspend fun insertDecks(decks: List<DeckEntity>) {
        data = data.copy(decks = data.decks + decks)
    }

    override suspend fun insertFlashcards(flashcards: List<FlashcardEntity>) {
        data = data.copy(flashcards = data.flashcards + flashcards)
    }

    override suspend fun insertReviewStates(states: List<CardReviewStateEntity>) {
        data = data.copy(reviewStates = data.reviewStates + states)
    }

    override suspend fun insertReviewEvents(events: List<ReviewEventEntity>) {
        data = data.copy(reviewEvents = data.reviewEvents + events)
    }

    override suspend fun insertDocuments(documents: List<DocumentEntity>) {
        data = data.copy(documents = data.documents + documents)
    }

    override suspend fun insertQuizAttempts(attempts: List<QuizAttemptEntity>) {
        data = data.copy(quizAttempts = data.quizAttempts + attempts)
    }

    override suspend fun insertQuizQuestions(questions: List<QuizAttemptQuestionEntity>) {
        data = data.copy(quizQuestions = data.quizQuestions + questions)
    }

    override suspend fun deleteAllQuizQuestions() {
        data = data.copy(quizQuestions = emptyList())
    }

    override suspend fun deleteAllQuizAttempts() {
        data = data.copy(quizAttempts = emptyList())
    }

    override suspend fun deleteAllReviewEvents() {
        data = data.copy(reviewEvents = emptyList())
    }

    override suspend fun deleteAllReviewStates() {
        data = data.copy(reviewStates = emptyList())
    }

    override suspend fun deleteAllDocuments() {
        data = data.copy(documents = emptyList())
    }

    override suspend fun deleteAllFlashcards() {
        data = data.copy(flashcards = emptyList())
    }

    override suspend fun deleteAllDecks() {
        data = data.copy(decks = emptyList())
    }

    override suspend fun replaceAll(
        decks: List<DeckEntity>,
        flashcards: List<FlashcardEntity>,
        reviewStates: List<CardReviewStateEntity>,
        reviewEvents: List<ReviewEventEntity>,
        documents: List<DocumentEntity>,
        quizAttempts: List<QuizAttemptEntity>,
        quizQuestions: List<QuizAttemptQuestionEntity>,
    ) {
        replaceCalls += 1
        val previous = data
        try {
            deleteAllQuizQuestions()
            deleteAllQuizAttempts()
            deleteAllReviewEvents()
            deleteAllReviewStates()
            deleteAllDocuments()
            deleteAllFlashcards()
            deleteAllDecks()
            replaceFailure?.let { throw it }
            insertDecks(decks)
            insertFlashcards(flashcards)
            insertReviewStates(reviewStates)
            insertReviewEvents(reviewEvents)
            insertDocuments(documents)
            insertQuizAttempts(quizAttempts)
            insertQuizQuestions(quizQuestions)
            lastReplacement = data
        } catch (error: Throwable) {
            data = previous
            throw error
        }
    }
}

/** Transaction runner for [FakeBackupDao] that restores state when its block fails. */
class FakeBackupTransactionRunner(
    private val dao: FakeBackupDao,
) : TransactionRunner {
    var transactionCount = 0
    var rollbackCount = 0
    var beforeBlock: (() -> Unit)? = null

    override suspend fun <T> run(block: suspend () -> T): T {
        transactionCount += 1
        beforeBlock?.invoke()
        val previous = dao.snapshot()
        return try {
            block()
        } catch (error: Throwable) {
            dao.restore(previous)
            rollbackCount += 1
            throw error
        }
    }
}

class FakeSettingsRepository(
    initial: AppSettings = AppSettings(),
) : SettingsRepository {
    val settingsFlow = MutableStateFlow(initial)

    var observeFailure: Throwable? = null
    var getFailure: Throwable? = null
    var setFailure: Throwable? = null
    var replaceFailure: Throwable? = IllegalStateException("replace failed")
    var replaceFailuresRemaining: Int = 0

    val languageUpdates = mutableListOf<com.berlin2100.recallkit.domain.model.AppLanguage>()
    val themeUpdates = mutableListOf<com.berlin2100.recallkit.domain.model.AppThemeOption>()
    var replaceCalls = 0
    var getCalls = 0

    override fun observeSettings(): Flow<AppSettings> = flow {
        observeFailure?.let { throw it }
        emitAll(settingsFlow)
    }

    override suspend fun getSettings(): AppSettings {
        getCalls += 1
        getFailure?.let { throw it }
        return settingsFlow.value
    }

    override suspend fun setLanguage(language: com.berlin2100.recallkit.domain.model.AppLanguage) {
        setFailure?.let { throw it }
        languageUpdates += language
        settingsFlow.update { it.copy(language = language) }
    }

    override suspend fun setTheme(theme: com.berlin2100.recallkit.domain.model.AppThemeOption) {
        setFailure?.let { throw it }
        themeUpdates += theme
        settingsFlow.update { it.copy(theme = theme) }
    }

    override suspend fun replaceSettings(settings: AppSettings) {
        replaceCalls += 1
        if (replaceFailuresRemaining > 0) {
            replaceFailuresRemaining -= 1
            throw replaceFailure ?: IllegalStateException("replace failed")
        }
        settingsFlow.value = settings
    }
}

class FakeBackupRepository : BackupRepository {
    var createResult: BackupResult = BackupResult.Failure(
        com.berlin2100.recallkit.domain.model.BackupError.WRITE_FAILED,
    )
    var prepareResult: RestorePreparationResult = RestorePreparationResult.Rejected(
        com.berlin2100.recallkit.domain.model.RestoreError.INVALID_FORMAT,
    )
    var applyResult: RestoreApplyResult = RestoreApplyResult.Failure(
        com.berlin2100.recallkit.domain.model.RestoreError.APPLY_FAILED,
    )

    var createFailure: Throwable? = null
    var prepareFailure: Throwable? = null
    var applyFailure: Throwable? = null
    var cancelFailure: Throwable? = null

    var createGate: CompletableDeferred<Unit>? = null
    var prepareGate: CompletableDeferred<Unit>? = null
    var applyGate: CompletableDeferred<Unit>? = null

    val createTargets = mutableListOf<BackupExportTarget>()
    val importSources = mutableListOf<BackupImportSource>()
    val applyIds = mutableListOf<String>()
    val cancelIds = mutableListOf<String>()
    var cancelCalls = 0

    override suspend fun createBackup(target: BackupExportTarget): BackupResult {
        createTargets += target
        createFailure?.let { throw it }
        createGate?.await()
        return createResult
    }

    override suspend fun prepareRestore(source: BackupImportSource): RestorePreparationResult {
        importSources += source
        prepareFailure?.let { throw it }
        prepareGate?.await()
        return prepareResult
    }

    override suspend fun applyRestore(preparedRestoreId: String): RestoreApplyResult {
        applyIds += preparedRestoreId
        applyFailure?.let { throw it }
        applyGate?.await()
        return applyResult
    }

    override suspend fun cancelRestore(preparedRestoreId: String) {
        cancelCalls += 1
        cancelIds += preparedRestoreId
        cancelFailure?.let { throw it }
    }
}

/** Shared valid fixtures and hashing helpers for Phase 5 JVM tests. */
object BackupFixtures {

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xFF) }

    fun pdfBytes(marker: String = "sample"): ByteArray =
        "%PDF-1.4\n% RecallKit $marker\n1 0 obj\n<<>>\nendobj\n%%EOF\n".toByteArray(Charsets.US_ASCII)

    fun sampleSettings(): AppSettings = AppSettings(
        language = com.berlin2100.recallkit.domain.model.AppLanguage.PERSIAN,
        theme = com.berlin2100.recallkit.domain.model.AppThemeOption.DARK,
    )

    fun sampleSummary(
        appVersion: String = "0.5.0",
    ): BackupSummary = BackupSummary(
        createdAt = 9_000L,
        appVersion = appVersion,
        databaseSchemaVersion = 4,
        deckCount = 1,
        flashcardCount = 1,
        reviewStateCount = 1,
        reviewEventCount = 1,
        documentCount = 1,
        quizAttemptCount = 1,
        quizQuestionCount = 1,
        totalPdfBytes = pdfBytes("sample").size.toLong(),
    )

    fun sampleData(
        pdf: ByteArray = pdfBytes("sample"),
        storedFileName: String = "document-test.pdf",
    ): FakeBackupData {
        val hash = sha256Hex(pdf)
        return FakeBackupData(
            decks = listOf(
                DeckEntity(
                    id = 1L,
                    title = "Biology",
                    description = "Cells and genes",
                    createdAt = 100L,
                    updatedAt = 200L,
                ),
            ),
            flashcards = listOf(
                FlashcardEntity(
                    id = 10L,
                    deckId = 1L,
                    question = "What is a cell?",
                    answer = "The basic unit of life",
                    createdAt = 150L,
                    updatedAt = 160L,
                ),
            ),
            reviewStates = listOf(
                CardReviewStateEntity(
                    flashcardId = 10L,
                    repetitions = 2,
                    intervalDays = 6,
                    easeFactor = 2.5,
                    dueAt = 5_000L,
                    lastReviewedAt = 4_000L,
                    updatedAt = 4_000L,
                ),
            ),
            reviewEvents = listOf(
                ReviewEventEntity(
                    id = 20L,
                    flashcardId = 10L,
                    quality = 4,
                    previousIntervalDays = 1,
                    newIntervalDays = 6,
                    previousEaseFactor = 2.5,
                    newEaseFactor = 2.5,
                    reviewedAt = 4_000L,
                    nextDueAt = 5_000L,
                ),
            ),
            documents = listOf(
                DocumentEntity(
                    id = 30L,
                    title = "Biology Notes",
                    storedFileName = storedFileName,
                    sha256 = hash,
                    fileSizeBytes = pdf.size.toLong(),
                    pageCount = 3,
                    lastPageIndex = 1,
                    importedAt = 3_000L,
                    lastOpenedAt = 3_500L,
                ),
            ),
            quizAttempts = listOf(
                QuizAttemptEntity(
                    id = 40L,
                    deckId = 1L,
                    deckTitle = "Biology",
                    startedAt = 6_000L,
                    completedAt = 7_000L,
                    totalQuestions = 1,
                    correctCount = 1,
                    incorrectCount = 0,
                    percentage = 100.0,
                ),
            ),
            quizQuestions = listOf(
                QuizAttemptQuestionEntity(
                    id = 50L,
                    attemptId = 40L,
                    flashcardId = 10L,
                    orderIndex = 0,
                    questionText = "What is a cell?",
                    option1 = "The basic unit of life",
                    option2 = "A rock",
                    option3 = "A star",
                    option4 = "A river",
                    correctOptionIndex = 0,
                    selectedOptionIndex = 0,
                    correctAnswer = "The basic unit of life",
                    selectedAnswer = "The basic unit of life",
                    isCorrect = true,
                ),
            ),
        )
    }
}
