package com.berlin2100.recallkit.testing

import com.berlin2100.recallkit.data.repository.TransactionRunner
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.DocumentImportError
import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.model.QuizAttemptQuestion
import com.berlin2100.recallkit.domain.model.QuizDeckOption
import com.berlin2100.recallkit.domain.model.QuizSubmission
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.model.ReviewResult
import com.berlin2100.recallkit.domain.model.ReviewSchedule
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.quiz.QuizScoring
import com.berlin2100.recallkit.domain.repository.DeckRepository
import com.berlin2100.recallkit.domain.repository.DocumentRepository
import com.berlin2100.recallkit.domain.repository.FlashcardRepository
import com.berlin2100.recallkit.domain.repository.QuizRepository
import com.berlin2100.recallkit.domain.repository.ReviewRepository
import com.berlin2100.recallkit.domain.repository.StatisticsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Simple in-memory DeckRepository fake with call recording and injectable
 * failures for ViewModel and use case tests.
 */
class FakeDeckRepository : DeckRepository {
    val decksFlow = MutableStateFlow<List<DeckSummary>>(emptyList())

    val createdDecks = mutableListOf<Pair<String, String>>()
    val updatedDecks = mutableListOf<Triple<Long, String, String>>()
    val deletedDeckIds = mutableListOf<Long>()
    val observedDeckIds = mutableListOf<Long>()

    var observeFailure: Throwable? = null
    var createFailure: Throwable? = null
    var updateFailure: Throwable? = null
    var deleteFailure: Throwable? = null

    private var nextId = 1L
    private var clock = 1_000L

    fun seed(summary: DeckSummary) {
        decksFlow.update { it + summary }
    }

    fun setDecks(summaries: List<DeckSummary>) {
        decksFlow.value = summaries
    }

    override fun observeDecks(): Flow<List<DeckSummary>> = flow {
        observeFailure?.let { throw it }
        emitAll(decksFlow)
    }

    override fun observeDeck(deckId: Long): Flow<Deck?> {
        observedDeckIds += deckId
        return flow {
            observeFailure?.let { throw it }
            emitAll(
                decksFlow.map { summaries ->
                    summaries.firstOrNull { it.deck.id == deckId }?.deck
                },
            )
        }
    }

    override suspend fun createDeck(title: String, description: String): Long {
        createFailure?.let { throw it }
        createdDecks += title to description
        val id = nextId++
        val now = clock
        clock += 1
        val deck = Deck(
            id = id,
            title = title,
            description = description,
            createdAt = now,
            updatedAt = now,
        )
        decksFlow.update { it + DeckSummary(deck, cardCount = 0) }
        return id
    }

    override suspend fun updateDeck(deckId: Long, title: String, description: String) {
        updateFailure?.let { throw it }
        updatedDecks += Triple(deckId, title, description)
        decksFlow.update { summaries ->
            summaries.map { summary ->
                if (summary.deck.id == deckId) {
                    summary.copy(
                        deck = summary.deck.copy(
                            title = title,
                            description = description,
                            updatedAt = clock++,
                        ),
                    )
                } else {
                    summary
                }
            }
        }
    }

    override suspend fun deleteDeck(deckId: Long) {
        deleteFailure?.let { throw it }
        deletedDeckIds += deckId
        decksFlow.update { summaries -> summaries.filterNot { it.deck.id == deckId } }
    }
}

/**
 * Simple in-memory FlashcardRepository fake with call recording and injectable
 * failures for ViewModel, repository-boundary, and use case tests.
 */
class FakeFlashcardRepository : FlashcardRepository {
    private data class OrganizationMetadata(
        val dueAt: Long,
        val lastReviewedAt: Long?,
        val hasReviewHistory: Boolean,
    )

    val cardsFlow = MutableStateFlow<List<Flashcard>>(emptyList())
    private val organizationMetadata = mutableMapOf<Long, OrganizationMetadata>()
    private val metadataVersion = MutableStateFlow(0)

    val createdFlashcards = mutableListOf<Triple<Long, String, String>>()
    val updatedFlashcards = mutableListOf<Triple<Long, String, String>>()
    val deletedFlashcardIds = mutableListOf<Long>()
    val observedDeckCardDeckIds = mutableListOf<Long>()

    var observeFailure: Throwable? = null
    var createFailure: Throwable? = null
    var updateFailure: Throwable? = null
    var deleteFailure: Throwable? = null

    private var nextId = 1L

    fun seed(
        card: Flashcard,
        dueAt: Long = card.createdAt,
        lastReviewedAt: Long? = null,
        hasReviewHistory: Boolean = false,
    ) {
        organizationMetadata[card.id] = OrganizationMetadata(
            dueAt = dueAt,
            lastReviewedAt = lastReviewedAt,
            hasReviewHistory = hasReviewHistory,
        )
        metadataVersion.update { it + 1 }
        cardsFlow.update { it + card }
    }

    fun setCardOrganization(
        cardId: Long,
        dueAt: Long,
        lastReviewedAt: Long? = null,
        hasReviewHistory: Boolean = false,
    ) {
        organizationMetadata[cardId] = OrganizationMetadata(
            dueAt = dueAt,
            lastReviewedAt = lastReviewedAt,
            hasReviewHistory = hasReviewHistory,
        )
        metadataVersion.update { it + 1 }
    }

    fun remove(cardId: Long) {
        organizationMetadata.remove(cardId)
        metadataVersion.update { it + 1 }
        cardsFlow.update { cards -> cards.filterNot { it.id == cardId } }
    }

    override fun observeFlashcards(deckId: Long): Flow<List<Flashcard>> = flow {
        observeFailure?.let { throw it }
        emitAll(
            cardsFlow.map { cards ->
                cards.filter { it.deckId == deckId }
                    .sortedWith(compareBy<Flashcard> { it.createdAt }.thenBy { it.id })
            },
        )
    }

    override fun observeDeckCards(deckId: Long): Flow<List<DeckCardItem>> {
        observedDeckCardDeckIds += deckId
        return flow {
            observeFailure?.let { throw it }
            emitAll(
                combine(cardsFlow, metadataVersion) { cards, _ ->
                    cards.filter { it.deckId == deckId }
                        .sortedWith(compareBy<Flashcard> { it.createdAt }.thenBy { it.id })
                        .map { card ->
                            val metadata = organizationMetadata[card.id]
                                ?: OrganizationMetadata(
                                    dueAt = card.createdAt,
                                    lastReviewedAt = null,
                                    hasReviewHistory = false,
                                )
                            DeckCardItem(
                                flashcard = card,
                                dueAt = metadata.dueAt,
                                lastReviewedAt = metadata.lastReviewedAt,
                                hasReviewHistory = metadata.hasReviewHistory,
                            )
                        }
                },
            )
        }
    }

    override fun observeFlashcard(flashcardId: Long): Flow<Flashcard?> = flow {
        observeFailure?.let { throw it }
        emitAll(cardsFlow.map { cards -> cards.firstOrNull { it.id == flashcardId } })
    }

    override suspend fun createFlashcard(deckId: Long, question: String, answer: String): Long {
        createFailure?.let { throw it }
        createdFlashcards += Triple(deckId, question, answer)
        val id = nextId++
        val card = Flashcard(
            id = id,
            deckId = deckId,
            question = question,
            answer = answer,
            createdAt = id,
            updatedAt = id,
        )
        organizationMetadata[id] = OrganizationMetadata(
            dueAt = card.createdAt,
            lastReviewedAt = null,
            hasReviewHistory = false,
        )
        metadataVersion.update { it + 1 }
        cardsFlow.update { it + card }
        return id
    }

    override suspend fun updateFlashcard(flashcardId: Long, question: String, answer: String) {
        updateFailure?.let { throw it }
        updatedFlashcards += Triple(flashcardId, question, answer)
        cardsFlow.update { cards ->
            cards.map { card ->
                if (card.id == flashcardId) {
                    card.copy(question = question, answer = answer, updatedAt = card.updatedAt + 1)
                } else {
                    card
                }
            }
        }
    }

    override suspend fun deleteFlashcard(flashcardId: Long) {
        deleteFailure?.let { throw it }
        deletedFlashcardIds += flashcardId
        organizationMetadata.remove(flashcardId)
        metadataVersion.update { it + 1 }
        cardsFlow.update { cards -> cards.filterNot { it.id == flashcardId } }
    }
}

/**
 * Simple in-memory ReviewRepository fake with call recording and injectable
 * failures for ViewModel and use case tests.
 */
class FakeReviewRepository : ReviewRepository {
    val queueFlow = MutableStateFlow<List<ReviewQueueItem>>(emptyList())
    val summaryFlow = MutableStateFlow(ReviewSummary(dueCount = 0, upcomingCount = 0))
    val historyFlow = MutableStateFlow<List<ReviewHistoryItem>>(emptyList())

    var observeQueueFailure: Throwable? = null
    var observeSummaryFailure: Throwable? = null
    var observeHistoryFailure: Throwable? = null
    var submitFailure: Throwable? = null

    val submittedReviews = mutableListOf<Pair<Long, ReviewRating>>()
    val observedHistoryLimits = mutableListOf<Int>()

    /** Optional hook to update flows or return a specific result after submit. */
    var onSubmitted: ((Long, ReviewRating) -> ReviewResult?)? = null

    /** Optional gate that suspends [submitReview] to test concurrent taps. */
    var submitGate: CompletableDeferred<Unit>? = null

    fun seedQueue(vararg items: ReviewQueueItem) {
        queueFlow.value = items.toList()
        summaryFlow.update { it.copy(dueCount = items.size) }
    }

    fun removeFromQueue(flashcardId: Long) {
        queueFlow.update { items -> items.filterNot { it.flashcard.id == flashcardId } }
        summaryFlow.update { it.copy(dueCount = queueFlow.value.size) }
    }

    override fun observeDueQueue(): Flow<List<ReviewQueueItem>> = flow {
        observeQueueFailure?.let { throw it }
        emitAll(queueFlow)
    }

    override fun observeSummary(): Flow<ReviewSummary> = flow {
        observeSummaryFailure?.let { throw it }
        emitAll(summaryFlow)
    }

    override fun observeHistory(limit: Int): Flow<List<ReviewHistoryItem>> {
        observedHistoryLimits += limit
        return flow {
            observeHistoryFailure?.let { throw it }
            emitAll(historyFlow)
        }
    }

    override suspend fun submitReview(
        flashcardId: Long,
        rating: ReviewRating,
    ): ReviewResult {
        submittedReviews += flashcardId to rating
        submitFailure?.let { throw it }
        submitGate?.await()
        onSubmitted?.invoke(flashcardId, rating)?.let { return it }
        val reviewedAt = 10_000L
        val schedule = ReviewSchedule(
            flashcardId = flashcardId,
            repetitions = 1,
            intervalDays = 1,
            easeFactor = 2.5,
            dueAt = reviewedAt + 86_400_000L,
            lastReviewedAt = reviewedAt,
            updatedAt = reviewedAt,
        )
        return ReviewResult(
            schedule = schedule,
            quality = rating.quality,
            previousIntervalDays = 0,
            previousEaseFactor = 2.5,
            reviewedAt = reviewedAt,
        )
    }
}

/**
 * Fake TransactionRunner that can snapshot and restore [FakeReviewDao] and
 * [FakeQuizDao] state when its block fails, mirroring SQLite transaction
 * rollback on the JVM.
 */
class FakeTransactionRunner(
    private val dao: FakeReviewDao? = null,
    private val quizDao: FakeQuizDao? = null,
) : TransactionRunner {
    var transactionCount = 0
    var rollbackCount = 0
    var beforeTransaction: (() -> Unit)? = null

    override suspend fun <T> run(block: suspend () -> T): T {
        transactionCount += 1
        beforeTransaction?.invoke()
        val states = dao?.schedulesSnapshot()
        val events = dao?.eventsSnapshot()
        val nextEventId = dao?.nextEventId
        val quizSnapshot = quizDao?.snapshot()
        return try {
            block()
        } catch (error: Throwable) {
            var restored = false
            if (dao != null && states != null && events != null && nextEventId != null) {
                dao.restore(states, events, nextEventId)
                restored = true
            }
            if (quizDao != null && quizSnapshot != null) {
                quizDao.restore(quizSnapshot)
                restored = true
            }
            if (restored) {
                rollbackCount += 1
            }
            throw error
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

/**
 * Simple in-memory DocumentRepository fake with call recording and injectable
 * failures for ViewModel and use case tests.
 */
class FakeDocumentRepository : DocumentRepository {
    val documentsFlow = MutableStateFlow<List<Document>>(emptyList())

    val importedSources = mutableListOf<DocumentImportSource>()
    val deletedDocumentIds = mutableListOf<Long>()
    val progressUpdates = mutableListOf<Pair<Long, Int>>()
    val pageCountUpdates = mutableListOf<Pair<Long, Int>>()
    val observedDocumentIds = mutableListOf<Long>()

    var observeFailure: Throwable? = null
    var importFailure: Throwable? = null
    var importFailureError: DocumentImportError? = null
    var importGate: CompletableDeferred<Unit>? = null
    var deleteFailure: Throwable? = null
    var updateProgressFailure: Throwable? = null
    var updatePageCountFailure: Throwable? = null
    var getFileFailure: Throwable? = null
    var returnMissingFile: Boolean = false
    val documentFiles = mutableMapOf<Long, java.io.File>()

    private val hashById = mutableMapOf<Long, String>()
    private var nextId = 1L
    private var clock = 1_000L

    fun seed(document: Document) {
        hashById[document.id] = "seed-${document.id}"
        documentsFlow.update { it + document }
    }

    fun setDocuments(documents: List<Document>) {
        documentsFlow.value = documents
    }

    override fun observeDocuments(): Flow<List<Document>> = flow {
        observeFailure?.let { throw it }
        emitAll(documentsFlow.map { it.sortedByDescending { it.importedAt } })
    }

    override fun observeDocument(documentId: Long): Flow<Document?> {
        observedDocumentIds += documentId
        return flow {
            observeFailure?.let { throw it }
            emitAll(documentsFlow.map { docs -> docs.firstOrNull { it.id == documentId } })
        }
    }

    override suspend fun getDocument(documentId: Long): Document? {
        observeFailure?.let { throw it }
        return documentsFlow.value.firstOrNull { it.id == documentId }
    }

    override suspend fun importDocument(source: DocumentImportSource): DocumentImportResult {
        importedSources += source
        importFailure?.let { throw it }
        importFailureError?.let { return DocumentImportResult.Failure(it) }
        importGate?.await()
        val displayName = source.displayName.orEmpty()
        val sha256 = "sha256-${displayName.hashCode().toString(16)}"
        val existingId = hashById.entries.firstOrNull { it.value == sha256 }?.key
        val existing = existingId?.let { id -> documentsFlow.value.firstOrNull { it.id == id } }
        if (existing != null) {
            return DocumentImportResult.Duplicate(existing)
        }
        val id = nextId++
        val now = clock++
        hashById[id] = sha256
        val document = Document(
            id = id,
            title = displayName.ifEmpty { "Untitled PDF" },
            storedFileName = "document-$id.pdf",
            fileSizeBytes = 1024,
            pageCount = 0,
            lastPageIndex = 0,
            importedAt = now,
            lastOpenedAt = null,
        )
        documentsFlow.update { it + document }
        return DocumentImportResult.Success(document)
    }

    override suspend fun deleteDocument(documentId: Long) {
        deleteFailure?.let { throw it }
        deletedDocumentIds += documentId
        hashById.remove(documentId)
        documentsFlow.update { docs -> docs.filterNot { it.id == documentId } }
    }

    override suspend fun updateReadingProgress(documentId: Long, pageIndex: Int) {
        updateProgressFailure?.let { throw it }
        progressUpdates += documentId to pageIndex
        documentsFlow.update { docs ->
            docs.map { doc ->
                if (doc.id == documentId) {
                    doc.copy(lastPageIndex = pageIndex, lastOpenedAt = clock++)
                } else {
                    doc
                }
            }
        }
    }

    override suspend fun updatePageCount(documentId: Long, pageCount: Int) {
        updatePageCountFailure?.let { throw it }
        pageCountUpdates += documentId to pageCount
        documentsFlow.update { docs ->
            docs.map { doc ->
                if (doc.id == documentId) {
                    doc.copy(pageCount = pageCount)
                } else {
                    doc
                }
            }
        }
    }

    override suspend fun getDocumentFile(documentId: Long): java.io.File? {
        getFileFailure?.let { throw it }
        if (returnMissingFile) return null
        documentFiles[documentId]?.let { return it }
        val doc = documentsFlow.value.firstOrNull { it.id == documentId }
        return doc?.let { java.io.File("/fake/${it.storedFileName}") }
    }
}

/**
 * In-memory QuizRepository fake with call recording, injectable failures,
 * optional gates for in-flight states, and automatic attempt history updates.
 */
class FakeQuizRepository : QuizRepository {
    val decksFlow = MutableStateFlow<List<QuizDeckOption>>(emptyList())
    val historyFlow = MutableStateFlow<List<QuizAttempt>>(emptyList())
    private val attemptDetailsFlow = MutableStateFlow<Map<Long, QuizAttemptDetail>>(emptyMap())

    var observeDecksFailure: Throwable? = null
    var observeHistoryFailure: Throwable? = null
    var observeDetailFailure: Throwable? = null
    var generateFailure: Throwable? = null
    var saveFailure: Throwable? = null
    var generateGate: CompletableDeferred<Unit>? = null
    var saveGate: CompletableDeferred<Unit>? = null

    var generatedQuiz: GeneratedQuiz? = null
    var nextAttemptId = 1L
    var clock = 5_000L

    val observedHistoryLimits = mutableListOf<Int>()
    val observedDetailIds = mutableListOf<Long>()
    val generateCalls = mutableListOf<Pair<Long, Int>>()
    val savedSubmissions = mutableListOf<QuizSubmission>()
    var startObservingDecksCalls = 0

    fun setDecks(decks: List<QuizDeckOption>) {
        decksFlow.value = decks
    }

    fun setHistory(attempts: List<QuizAttempt>) {
        historyFlow.value = attempts
    }

    fun setDetail(detail: QuizAttemptDetail) {
        attemptDetailsFlow.update { it + (detail.attempt.id to detail) }
    }

    fun removeDetail(attemptId: Long) {
        attemptDetailsFlow.update { it - attemptId }
    }

    override fun observeQuizDecks(): Flow<List<QuizDeckOption>> = flow {
        startObservingDecksCalls += 1
        observeDecksFailure?.let { throw it }
        emitAll(decksFlow)
    }

    override suspend fun generateQuiz(deckId: Long, questionCount: Int): GeneratedQuiz {
        generateCalls += deckId to questionCount
        generateFailure?.let { throw it }
        generateGate?.await()
        return requireNotNull(generatedQuiz) { "Set generatedQuiz before calling generateQuiz" }
    }

    override suspend fun saveCompletedAttempt(submission: QuizSubmission): QuizAttempt {
        savedSubmissions += submission
        saveFailure?.let { throw it }
        saveGate?.await()
        val grade = QuizScoring.grade(
            questions = submission.questions,
            selectedOptionIndices = submission.selectedOptionIndices,
        )
        val attemptId = nextAttemptId++
        val attempt = QuizAttempt(
            id = attemptId,
            deckId = submission.deckId,
            deckTitle = submission.deckTitle.trim(),
            startedAt = submission.startedAt,
            completedAt = maxOf(submission.startedAt, clock),
            totalQuestions = grade.totalQuestions,
            correctCount = grade.correctCount,
            incorrectCount = grade.incorrectCount,
            percentage = grade.percentage,
        )
        val questions = grade.outcomes.mapIndexed { index, outcome ->
            val question = outcome.question
            QuizAttemptQuestion(
                id = attemptId * 100L + index,
                attemptId = attemptId,
                flashcardId = question.flashcardId?.takeIf { it > 0L },
                orderIndex = index,
                questionText = question.question,
                options = question.options,
                correctOptionIndex = outcome.correctOptionIndex,
                selectedOptionIndex = outcome.selectedOptionIndex,
                correctAnswer = outcome.correctAnswer,
                selectedAnswer = outcome.selectedAnswer,
                isCorrect = outcome.isCorrect,
            )
        }
        historyFlow.update { attempts ->
            (listOf(attempt) + attempts.filterNot { it.id == attempt.id })
                .sortedWith(
                    compareByDescending<QuizAttempt> { it.completedAt }
                        .thenByDescending { it.id },
                )
        }
        attemptDetailsFlow.update {
            it + (attempt.id to QuizAttemptDetail(attempt = attempt, questions = questions))
        }
        return attempt
    }

    override fun observeHistory(limit: Int): Flow<List<QuizAttempt>> {
        if (limit <= 0) {
            throw ValidationException(ValidationError.INVALID_HISTORY_LIMIT)
        }
        observedHistoryLimits += limit
        return flow {
            observeHistoryFailure?.let { throw it }
            emitAll(historyFlow.map { attempts -> attempts.take(limit) })
        }
    }

    override fun observeAttemptDetail(attemptId: Long): Flow<QuizAttemptDetail?> {
        observedDetailIds += attemptId
        if (attemptId <= 0L) return flowOf(null)
        return flow {
            observeDetailFailure?.let { throw it }
            emitAll(attemptDetailsFlow.map { it[attemptId] })
        }
    }
}

/**
 * In-memory StatisticsRepository fake with call recording and failure injection.
 */
class FakeStatisticsRepository : StatisticsRepository {
    val statisticsFlow = MutableStateFlow(LearningStatistics())

    var observeFailure: Throwable? = null
    var observeCalls = 0

    fun setStatistics(statistics: LearningStatistics) {
        statisticsFlow.value = statistics
    }

    override fun observeStatistics(): Flow<LearningStatistics> = flow {
        observeCalls += 1
        observeFailure?.let { throw it }
        emitAll(statisticsFlow)
    }
}
