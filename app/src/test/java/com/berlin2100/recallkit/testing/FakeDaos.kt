package com.berlin2100.recallkit.testing

import com.berlin2100.recallkit.core.database.CardOrganizationRow
import com.berlin2100.recallkit.core.database.CardReviewStateEntity
import com.berlin2100.recallkit.core.database.DeckDao
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DeckWithCardCount
import com.berlin2100.recallkit.core.database.DocumentDao
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.core.database.FlashcardDao
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.core.database.QuizDao
import com.berlin2100.recallkit.core.database.ReviewCounts
import com.berlin2100.recallkit.core.database.ReviewDao
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.core.database.ReviewHistoryRow
import com.berlin2100.recallkit.core.database.ReviewQueueRow
import com.berlin2100.recallkit.core.database.StatisticsCountsRow
import com.berlin2100.recallkit.core.database.StatisticsDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory fake DeckDao that mirrors ordering and error behavior of the Room
 * DAO so repository logic can be tested on the JVM without Android runtime.
 */
class FakeDeckDao : DeckDao {
    private val decks = MutableStateFlow<List<DeckEntity>>(emptyList())
    private val cardCounts = mutableMapOf<Long, Int>()

    var nextId = 1L
    var insertFailure: Throwable? = null
    var getDeckFailure: Throwable? = null
    var observeFailure: Throwable? = null
    var updateResultOverride: Int? = null

    var insertCalls = 0
    var getDeckCalls = 0
    var updateCalls = 0
    var deleteCalls = 0
    var lastInserted: DeckEntity? = null

    fun seed(vararg entities: DeckEntity) {
        decks.value = entities.toList()
        entities.forEach { entity ->
            if (entity.id >= nextId) nextId = entity.id + 1
        }
    }

    fun setCardCount(deckId: Long, count: Int) {
        cardCounts[deckId] = count
    }

    fun snapshot(): List<DeckEntity> = decks.value

    private fun ordered(list: List<DeckEntity>): List<DeckEntity> =
        list.sortedWith(
            compareByDescending<DeckEntity> { it.updatedAt }.thenBy { it.id },
        )

    override fun observeDecks(): Flow<List<DeckEntity>> = mapFlow {
        ordered(decks.value)
    }

    override fun observeDecksWithCardCount(): Flow<List<DeckWithCardCount>> = mapFlow {
        ordered(decks.value).map { entity ->
            DeckWithCardCount(
                id = entity.id,
                title = entity.title,
                description = entity.description,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                cardCount = cardCounts[entity.id] ?: 0,
            )
        }
    }

    override fun observeDeck(deckId: Long): Flow<DeckEntity?> = mapFlow {
        decks.value.firstOrNull { it.id == deckId }
    }

    override suspend fun getDeck(deckId: Long): DeckEntity? {
        getDeckCalls += 1
        getDeckFailure?.let { throw it }
        return decks.value.firstOrNull { it.id == deckId }
    }

    override suspend fun insert(deck: DeckEntity): Long {
        insertFailure?.let { throw it }
        insertCalls += 1
        val assignedId = if (deck.id == 0L) nextId++ else deck.id
        val stored = deck.copy(id = assignedId)
        lastInserted = deck
        decks.update { it + stored }
        return assignedId
    }

    override suspend fun update(deck: DeckEntity): Int {
        updateCalls += 1
        updateResultOverride?.let { return it }
        val exists = decks.value.any { it.id == deck.id }
        if (!exists) return 0
        decks.update { list -> list.map { if (it.id == deck.id) deck else it } }
        return 1
    }

    override suspend fun deleteById(deckId: Long): Int {
        deleteCalls += 1
        val existed = decks.value.any { it.id == deckId }
        decks.update { list -> list.filterNot { it.id == deckId } }
        return if (existed) 1 else 0
    }

    private fun <T> mapFlow(transform: () -> T): Flow<T> = MutableStateFlow(Unit).map {
        observeFailure?.let { throw it }
        transform()
    }
}

/**
 * In-memory fake FlashcardDao that mirrors creation ordering and records calls.
 */
class FakeFlashcardDao : FlashcardDao {
    private val cards = MutableStateFlow<List<FlashcardEntity>>(emptyList())
    private val knownDecks = mutableSetOf<Long>()
    private val initialStateNow = mutableMapOf<Long, Long>()
    private val dueAtOverrides = mutableMapOf<Long, Long>()
    private val lastReviewedOverrides = mutableMapOf<Long, Long?>()
    private val reviewHistoryIds = mutableSetOf<Long>()

    var nextId = 1L
    var insertFailure: Throwable? = null
    var getFlashcardsFailure: Throwable? = null
    var getExistingFlashcardIdsFailure: Throwable? = null
    var initialStateFailure: Throwable? = null
    var observeFailure: Throwable? = null
    var updateResultOverride: Int? = null

    var insertCalls = 0
    var getFlashcardsCalls = 0
    var getExistingFlashcardIdsCalls = 0
    var initialStateCalls = 0
    var observeDeckCardsCalls = 0
    var updateCalls = 0
    var deleteCalls = 0
    var lastInserted: FlashcardEntity? = null

    fun initialReviewStateNow(flashcardId: Long): Long? = initialStateNow[flashcardId]

    fun setCardOrganization(
        flashcardId: Long,
        dueAt: Long,
        lastReviewedAt: Long? = null,
        hasReviewHistory: Boolean = false,
    ) {
        dueAtOverrides[flashcardId] = dueAt
        lastReviewedOverrides[flashcardId] = lastReviewedAt
        if (hasReviewHistory) {
            reviewHistoryIds += flashcardId
        } else {
            reviewHistoryIds -= flashcardId
        }
    }

    fun addDeck(deckId: Long) {
        knownDecks += deckId
    }

    fun seed(vararg entities: FlashcardEntity) {
        cards.value = entities.toList()
        entities.forEach { entity ->
            if (entity.id >= nextId) nextId = entity.id + 1
        }
    }

    fun snapshot(): List<FlashcardEntity> = cards.value

    override fun observeFlashcards(deckId: Long): Flow<List<FlashcardEntity>> = mapFlow {
        cards.value
            .filter { it.deckId == deckId }
            .sortedWith(compareBy<FlashcardEntity> { it.createdAt }.thenBy { it.id })
    }

    override fun observeFlashcard(flashcardId: Long): Flow<FlashcardEntity?> = mapFlow {
        cards.value.firstOrNull { it.id == flashcardId }
    }

    override fun observeAllFlashcards(): Flow<List<FlashcardEntity>> = mapFlow {
        cards.value.sortedWith(
            compareBy<FlashcardEntity> { it.deckId }
                .thenBy { it.createdAt }
                .thenBy { it.id },
        )
    }

    override fun observeDeckCards(deckId: Long): Flow<List<CardOrganizationRow>> = mapFlow {
        observeDeckCardsCalls += 1
        cards.value
            .filter { it.deckId == deckId }
            .sortedWith(compareBy<FlashcardEntity> { it.createdAt }.thenBy { it.id })
            .map { card ->
                CardOrganizationRow(
                    flashcardId = card.id,
                    deckId = card.deckId,
                    question = card.question,
                    answer = card.answer,
                    createdAt = card.createdAt,
                    updatedAt = card.updatedAt,
                    dueAt = dueAtOverrides[card.id] ?: initialStateNow[card.id] ?: card.createdAt,
                    lastReviewedAt = lastReviewedOverrides[card.id],
                    hasReviewHistory = if (card.id in reviewHistoryIds) 1 else 0,
                )
            }
    }

    override suspend fun getFlashcard(flashcardId: Long): FlashcardEntity? =
        cards.value.firstOrNull { it.id == flashcardId }

    override suspend fun getFlashcards(deckId: Long): List<FlashcardEntity> {
        getFlashcardsCalls += 1
        getFlashcardsFailure?.let { throw it }
        return cards.value
            .filter { it.deckId == deckId }
            .sortedWith(compareBy<FlashcardEntity> { it.createdAt }.thenBy { it.id })
    }

    override suspend fun getExistingFlashcardIds(flashcardIds: List<Long>): List<Long> {
        getExistingFlashcardIdsCalls += 1
        getExistingFlashcardIdsFailure?.let { throw it }
        val requested = flashcardIds.toSet()
        return cards.value.filter { it.id in requested }.map { it.id }
    }

    override suspend fun deckExists(deckId: Long): Boolean = deckId in knownDecks

    override suspend fun insert(flashcard: FlashcardEntity): Long {
        insertFailure?.let { throw it }
        insertCalls += 1
        val assignedId = if (flashcard.id == 0L) nextId++ else flashcard.id
        val stored = flashcard.copy(id = assignedId)
        lastInserted = flashcard
        cards.update { it + stored }
        return assignedId
    }

    override suspend fun insertInitialReviewState(flashcardId: Long, now: Long) {
        initialStateFailure?.let { throw it }
        initialStateCalls += 1
        initialStateNow[flashcardId] = now
    }

    override suspend fun insertWithInitialReviewState(
        flashcard: FlashcardEntity,
        now: Long,
    ): Long {
        val cardsBefore = cards.value
        val statesBefore = initialStateNow.toMap()
        return try {
            val id = insert(flashcard)
            insertInitialReviewState(id, now)
            id
        } catch (error: Throwable) {
            cards.value = cardsBefore
            initialStateNow.clear()
            initialStateNow.putAll(statesBefore)
            throw error
        }
    }

    override suspend fun update(flashcard: FlashcardEntity): Int {
        updateCalls += 1
        updateResultOverride?.let { return it }
        val exists = cards.value.any { it.id == flashcard.id }
        if (!exists) return 0
        cards.update { list -> list.map { if (it.id == flashcard.id) flashcard else it } }
        return 1
    }

    override suspend fun deleteById(flashcardId: Long): Int {
        deleteCalls += 1
        val existed = cards.value.any { it.id == flashcardId }
        cards.update { list -> list.filterNot { it.id == flashcardId } }
        initialStateNow.remove(flashcardId)
        dueAtOverrides.remove(flashcardId)
        lastReviewedOverrides.remove(flashcardId)
        reviewHistoryIds.remove(flashcardId)
        return if (existed) 1 else 0
    }

    private fun <T> mapFlow(transform: () -> T): Flow<T> = MutableStateFlow(Unit).map {
        observeFailure?.let { throw it }
        transform()
    }
}


/**
 * In-memory fake ReviewDao that mirrors the Room queries and records writes.
 * State and event snapshots allow a fake transaction runner to simulate
 * rollback without a real SQLite database.
 */
class FakeReviewDao : ReviewDao {
    private val cards = mutableMapOf<Long, FlashcardEntity>()
    private val deckTitles = mutableMapOf<Long, String>()
    private val states = mutableMapOf<Long, CardReviewStateEntity>()
    private val events = mutableListOf<ReviewEventEntity>()
    private val changeVersion = MutableStateFlow(0)

    var nextEventId = 1L
    var observeFailure: Throwable? = null
    var getScheduleFailure: Throwable? = null
    var insertStateFailure: Throwable? = null
    var updateFailure: Throwable? = null
    var insertEventFailure: Throwable? = null
    var updateResultOverride: Int? = null

    var insertStateCalls = 0
    var updateCalls = 0
    var insertEventCalls = 0
    var lastInsertedEvent: ReviewEventEntity? = null
    var lastUpdatedState: CardReviewStateEntity? = null

    fun seed(
        flashcard: FlashcardEntity,
        deckTitle: String,
        state: CardReviewStateEntity? = null,
    ) {
        cards[flashcard.id] = flashcard
        deckTitles[flashcard.deckId] = deckTitle
        if (state != null) {
            states[flashcard.id] = state
        }
        bump()
    }

    fun seedSchedule(state: CardReviewStateEntity) {
        states[state.flashcardId] = state
        bump()
    }

    fun seedEvent(event: ReviewEventEntity) {
        events += event
        if (event.id >= nextEventId) nextEventId = event.id + 1
        bump()
    }

    fun schedule(flashcardId: Long): CardReviewStateEntity? = states[flashcardId]

    fun schedulesSnapshot(): Map<Long, CardReviewStateEntity> = states.toMap()

    fun eventsSnapshot(): List<ReviewEventEntity> = events.toList()

    fun restore(
        statesSnapshot: Map<Long, CardReviewStateEntity>,
        eventsSnapshot: List<ReviewEventEntity>,
        nextEventIdSnapshot: Long,
    ) {
        states.clear()
        states.putAll(statesSnapshot)
        events.clear()
        events.addAll(eventsSnapshot)
        nextEventId = nextEventIdSnapshot
        bump()
    }

    override fun observeDueQueue(now: Long): Flow<List<ReviewQueueRow>> = observe {
        states.values
            .filter { it.dueAt <= now }
            .mapNotNull { state ->
                val card = cards[state.flashcardId] ?: return@mapNotNull null
                val deckTitle = deckTitles[card.deckId] ?: return@mapNotNull null
                ReviewQueueRow(
                    flashcardId = card.id,
                    deckId = card.deckId,
                    question = card.question,
                    answer = card.answer,
                    cardCreatedAt = card.createdAt,
                    cardUpdatedAt = card.updatedAt,
                    deckTitle = deckTitle,
                    repetitions = state.repetitions,
                    intervalDays = state.intervalDays,
                    easeFactor = state.easeFactor,
                    dueAt = state.dueAt,
                    lastReviewedAt = state.lastReviewedAt,
                    scheduleUpdatedAt = state.updatedAt,
                )
            }
            .sortedWith(compareBy<ReviewQueueRow> { it.dueAt }.thenBy { it.flashcardId })
    }

    override fun observeSummary(now: Long): Flow<ReviewCounts> = observe {
        val visible = states.values.filter { state ->
            val card = cards[state.flashcardId] ?: return@filter false
            deckTitles.containsKey(card.deckId)
        }
        ReviewCounts(
            dueCount = visible.count { it.dueAt <= now },
            upcomingCount = visible.count { it.dueAt > now },
        )
    }

    override fun observeHistory(limit: Int): Flow<List<ReviewHistoryRow>> = observe {
        events
            .sortedWith(
                compareByDescending<ReviewEventEntity> { it.reviewedAt }.thenByDescending { it.id },
            )
            .asSequence()
            .mapNotNull { event ->
                val card = cards[event.flashcardId] ?: return@mapNotNull null
                val deckTitle = deckTitles[card.deckId] ?: return@mapNotNull null
                ReviewHistoryRow(
                    eventId = event.id,
                    flashcardId = event.flashcardId,
                    quality = event.quality,
                    previousIntervalDays = event.previousIntervalDays,
                    newIntervalDays = event.newIntervalDays,
                    previousEaseFactor = event.previousEaseFactor,
                    newEaseFactor = event.newEaseFactor,
                    reviewedAt = event.reviewedAt,
                    nextDueAt = event.nextDueAt,
                    question = card.question,
                    deckTitle = deckTitle,
                )
            }
            .take(limit)
            .toList()
    }

    override suspend fun getSchedule(flashcardId: Long): CardReviewStateEntity? {
        getScheduleFailure?.let { throw it }
        return states[flashcardId]?.copy()
    }

    override suspend fun insertState(state: CardReviewStateEntity) {
        insertStateFailure?.let { throw it }
        insertStateCalls += 1
        check(states[state.flashcardId] == null) { "Review state already exists" }
        states[state.flashcardId] = state
        bump()
    }

    override suspend fun updateState(state: CardReviewStateEntity): Int {
        updateCalls += 1
        updateFailure?.let { throw it }
        updateResultOverride?.let { return it }
        if (!states.containsKey(state.flashcardId)) return 0
        states[state.flashcardId] = state
        lastUpdatedState = state
        bump()
        return 1
    }

    override suspend fun insertEvent(event: ReviewEventEntity): Long {
        insertEventCalls += 1
        insertEventFailure?.let { throw it }
        val assignedId = if (event.id == 0L) nextEventId++ else event.id
        val stored = event.copy(id = assignedId)
        events += stored
        lastInsertedEvent = stored
        bump()
        return assignedId
    }

    private fun <T> observe(transform: () -> T): Flow<T> = changeVersion.map {
        observeFailure?.let { throw it }
        transform()
    }

    private fun bump() {
        changeVersion.update { it + 1 }
    }
}

/**
 * In-memory fake DocumentDao that mirrors the Room DAO for JVM testing.
 */
class FakeDocumentDao : DocumentDao {
    private val documents = MutableStateFlow<List<DocumentEntity>>(emptyList())

    var nextId = 1L
    var insertFailure: Throwable? = null
    var observeFailure: Throwable? = null
    var updateResultOverride: Int? = null

    var insertCalls = 0
    var updatePageCountCalls = 0
    var updateReadingProgressCalls = 0
    var deleteCalls = 0
    var lastInserted: DocumentEntity? = null

    fun seed(vararg entities: DocumentEntity) {
        documents.value = entities.toList()
        entities.forEach { entity ->
            if (entity.id >= nextId) nextId = entity.id + 1
        }
    }

    fun snapshot(): List<DocumentEntity> = documents.value

    override fun observeDocuments(): Flow<List<DocumentEntity>> = mapFlow {
        documents.value
            .sortedWith(compareByDescending<DocumentEntity> { it.importedAt }.thenBy { it.id })
    }

    override fun observeDocument(documentId: Long): Flow<DocumentEntity?> = mapFlow {
        documents.value.firstOrNull { it.id == documentId }
    }

    override suspend fun getDocument(documentId: Long): DocumentEntity? =
        documents.value.firstOrNull { it.id == documentId }

    override suspend fun getDocumentBySha256(sha256: String): DocumentEntity? =
        documents.value.firstOrNull { it.sha256 == sha256 }

    override suspend fun insert(document: DocumentEntity): Long {
        insertFailure?.let { throw it }
        insertCalls += 1
        val assignedId = if (document.id == 0L) nextId++ else document.id
        val stored = document.copy(id = assignedId)
        lastInserted = document
        documents.update { it + stored }
        return assignedId
    }

    override suspend fun updatePageCount(documentId: Long, pageCount: Int): Int {
        updatePageCountCalls += 1
        updateResultOverride?.let { return it }
        val exists = documents.value.any { it.id == documentId }
        if (!exists) return 0
        documents.update { list ->
            list.map { if (it.id == documentId) it.copy(pageCount = pageCount) else it }
        }
        return 1
    }

    override suspend fun updateReadingProgress(
        documentId: Long,
        pageIndex: Int,
        openedAt: Long,
    ): Int {
        updateReadingProgressCalls += 1
        updateResultOverride?.let { return it }
        val exists = documents.value.any { it.id == documentId }
        if (!exists) return 0
        documents.update { list ->
            list.map { if (it.id == documentId) it.copy(lastPageIndex = pageIndex, lastOpenedAt = openedAt) else it }
        }
        return 1
    }

    override suspend fun deleteById(documentId: Long): Int {
        deleteCalls += 1
        val existed = documents.value.any { it.id == documentId }
        documents.update { list -> list.filterNot { it.id == documentId } }
        return if (existed) 1 else 0
    }

    private fun <T> mapFlow(transform: () -> T): Flow<T> = MutableStateFlow(Unit).map {
        observeFailure?.let { throw it }
        transform()
    }
}

/**
 * In-memory fake QuizDao mirroring Room's ordering, unique constraint, and
 * snapshot/restore behavior for repository and transaction rollback tests.
 */
class FakeQuizDao : QuizDao {
    private val attempts = mutableListOf<QuizAttemptEntity>()
    private val questions = mutableListOf<QuizAttemptQuestionEntity>()
    private val changeVersion = MutableStateFlow(0)

    var nextAttemptId = 1L
    var nextQuestionId = 1L
    var insertAttemptFailure: Throwable? = null
    var insertQuestionsFailure: Throwable? = null
    var observeFailure: Throwable? = null

    var insertAttemptCalls = 0
    var insertQuestionsCalls = 0
    var lastInsertedAttempt: QuizAttemptEntity? = null
    var lastInsertedQuestions: List<QuizAttemptQuestionEntity> = emptyList()

    data class Snapshot(
        val attempts: List<QuizAttemptEntity>,
        val questions: List<QuizAttemptQuestionEntity>,
        val nextAttemptId: Long,
        val nextQuestionId: Long,
    )

    fun snapshot(): Snapshot = Snapshot(
        attempts = attempts.toList(),
        questions = questions.toList(),
        nextAttemptId = nextAttemptId,
        nextQuestionId = nextQuestionId,
    )

    fun restore(snapshot: Snapshot) {
        attempts.clear()
        attempts.addAll(snapshot.attempts)
        questions.clear()
        questions.addAll(snapshot.questions)
        nextAttemptId = snapshot.nextAttemptId
        nextQuestionId = snapshot.nextQuestionId
        bump()
    }

    fun seedAttempt(attempt: QuizAttemptEntity): Long {
        val assignedId = if (attempt.id == 0L) nextAttemptId++ else attempt.id
        if (assignedId >= nextAttemptId) nextAttemptId = assignedId + 1
        check(attempts.none { it.id == assignedId }) { "Attempt $assignedId already exists" }
        attempts += attempt.copy(id = assignedId)
        bump()
        return assignedId
    }

    fun seedQuestion(question: QuizAttemptQuestionEntity) {
        val assignedId = if (question.id == 0L) nextQuestionId++ else question.id
        if (assignedId >= nextQuestionId) nextQuestionId = assignedId + 1
        check(questions.none { it.id == assignedId }) { "Question $assignedId already exists" }
        check(questions.none {
            it.attemptId == question.attemptId && it.orderIndex == question.orderIndex
        }) { "Question order already exists for attempt" }
        questions += question.copy(id = assignedId)
        bump()
    }

    fun attemptsSnapshot(): List<QuizAttemptEntity> = attempts.toList()

    fun questionsSnapshot(): List<QuizAttemptQuestionEntity> = questions.toList()

    override suspend fun insertAttempt(attempt: QuizAttemptEntity): Long {
        insertAttemptCalls += 1
        insertAttemptFailure?.let { throw it }
        val assignedId = if (attempt.id == 0L) {
            nextAttemptId++
        } else {
            if (attempt.id >= nextAttemptId) nextAttemptId = attempt.id + 1
            attempt.id
        }
        check(attempts.none { it.id == assignedId }) {
            "Attempt $assignedId already exists"
        }
        val stored = attempt.copy(id = assignedId)
        attempts += stored
        lastInsertedAttempt = stored
        bump()
        return assignedId
    }

    override suspend fun insertQuestions(questions: List<QuizAttemptQuestionEntity>) {
        insertQuestionsCalls += 1
        insertQuestionsFailure?.let { throw it }
        val existingIds = this.questions.map { it.id }.toMutableSet()
        val existingOrderKeys = this.questions
            .map { it.attemptId to it.orderIndex }
            .toMutableSet()
        val stored = questions.map { question ->
            val assignedId = if (question.id == 0L) {
                nextQuestionId++
            } else {
                if (question.id >= nextQuestionId) nextQuestionId = question.id + 1
                question.id
            }
            check(assignedId !in existingIds) { "Question $assignedId already exists" }
            val orderKey = question.attemptId to question.orderIndex
            check(orderKey !in existingOrderKeys) {
                "Question order already exists for attempt"
            }
            existingIds += assignedId
            existingOrderKeys += orderKey
            question.copy(id = assignedId)
        }
        this.questions += stored
        lastInsertedQuestions = stored
        bump()
    }

    override fun observeAttempts(limit: Int): Flow<List<QuizAttemptEntity>> = observe {
        attempts
            .sortedWith(
                compareByDescending<QuizAttemptEntity> { it.completedAt }
                    .thenByDescending { it.id },
            )
            .take(limit)
    }

    override fun observeAttempt(attemptId: Long): Flow<QuizAttemptEntity?> = observe {
        attempts.firstOrNull { it.id == attemptId }
    }

    override fun observeQuestions(attemptId: Long): Flow<List<QuizAttemptQuestionEntity>> = observe {
        questions
            .filter { it.attemptId == attemptId }
            .sortedWith(
                compareBy<QuizAttemptQuestionEntity> { it.orderIndex }.thenBy { it.id },
            )
    }

    private fun <T> observe(transform: () -> T): Flow<T> = changeVersion.map {
        observeFailure?.let { throw it }
        transform()
    }

    private fun bump() {
        changeVersion.update { it + 1 }
    }
}

/**
 * In-memory fake StatisticsDao whose persisted counts can be updated directly
 * to verify reactive statistics aggregation without Android runtime classes.
 */
class FakeStatisticsDao : StatisticsDao {
    private val counts = MutableStateFlow(StatisticsCountsRow(0, 0, 0, 0, 0, 0))

    var observeFailure: Throwable? = null
    var observeCalls = 0

    fun setCounts(counts: StatisticsCountsRow) {
        this.counts.value = counts
    }

    fun setCounts(
        totalDecks: Int = 0,
        totalFlashcards: Int = 0,
        totalReviewEvents: Int = 0,
        totalQuizAttempts: Int = 0,
        totalQuizCorrect: Int = 0,
        totalQuizIncorrect: Int = 0,
    ) {
        counts.value = StatisticsCountsRow(
            totalDecks = totalDecks,
            totalFlashcards = totalFlashcards,
            totalReviewEvents = totalReviewEvents,
            totalQuizAttempts = totalQuizAttempts,
            totalQuizCorrect = totalQuizCorrect,
            totalQuizIncorrect = totalQuizIncorrect,
        )
    }

    override fun observeCounts(): Flow<StatisticsCountsRow> = flow {
        observeCalls += 1
        observeFailure?.let { throw it }
        emitAll(counts)
    }
}
