package com.berlin2100.recallkit.data.mapper

import com.berlin2100.recallkit.core.database.CardOrganizationRow
import com.berlin2100.recallkit.core.database.CardReviewStateEntity
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DeckWithCardCount
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.FlashcardSearchRow
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.core.database.ReviewCounts
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.core.database.ReviewHistoryRow
import com.berlin2100.recallkit.core.database.ReviewQueueRow
import com.berlin2100.recallkit.core.database.StatisticsCountsRow
import com.berlin2100.recallkit.domain.model.CardMatchField
import com.berlin2100.recallkit.domain.model.CardSearchMatch
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizAttemptQuestion
import com.berlin2100.recallkit.domain.model.ReviewEvent
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewResult
import com.berlin2100.recallkit.domain.model.ReviewSchedule
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.quiz.QuizScoring

fun DeckEntity.toDomain(): Deck = Deck(
    id = id,
    title = title,
    description = description,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun DeckWithCardCount.toDomain(): DeckSummary = DeckSummary(
    deck = Deck(
        id = id,
        title = title,
        description = description,
        createdAt = createdAt,
        updatedAt = updatedAt,
    ),
    cardCount = cardCount,
)

fun FlashcardEntity.toDomain(): Flashcard = Flashcard(
    id = id,
    deckId = deckId,
    question = question,
    answer = answer,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun CardOrganizationRow.toDomain(): DeckCardItem = DeckCardItem(
    flashcard = Flashcard(
        id = flashcardId,
        deckId = deckId,
        question = question,
        answer = answer,
        createdAt = createdAt,
        updatedAt = updatedAt,
    ),
    dueAt = dueAt,
    lastReviewedAt = lastReviewedAt,
    hasReviewHistory = hasReviewHistory != 0,
)

fun FlashcardSearchRow.toSearchMatch(): CardSearchMatch = CardSearchMatch(
    flashcard = Flashcard(
        id = flashcardId,
        deckId = deckId,
        question = question,
        answer = answer,
        createdAt = createdAt,
        updatedAt = updatedAt,
    ),
    deckTitle = deckTitle,
    matchField = when {
        questionMatches != 0 && answerMatches != 0 -> CardMatchField.QUESTION_AND_ANSWER
        questionMatches != 0 -> CardMatchField.QUESTION
        else -> CardMatchField.ANSWER
    },
)

fun DocumentEntity.toDomain(): Document = Document(
    id = id,
    title = title,
    storedFileName = storedFileName,
    fileSizeBytes = fileSizeBytes,
    pageCount = pageCount,
    lastPageIndex = lastPageIndex,
    importedAt = importedAt,
    lastOpenedAt = lastOpenedAt,
)


fun CardReviewStateEntity.toDomain(): ReviewSchedule = ReviewSchedule(
    flashcardId = flashcardId,
    repetitions = repetitions,
    intervalDays = intervalDays,
    easeFactor = easeFactor,
    dueAt = dueAt,
    lastReviewedAt = lastReviewedAt,
    updatedAt = updatedAt,
)

fun ReviewSchedule.toEntity(): CardReviewStateEntity = CardReviewStateEntity(
    flashcardId = flashcardId,
    repetitions = repetitions,
    intervalDays = intervalDays,
    easeFactor = easeFactor,
    dueAt = dueAt,
    lastReviewedAt = lastReviewedAt,
    updatedAt = updatedAt,
)

fun ReviewEventEntity.toDomain(): ReviewEvent = ReviewEvent(
    id = id,
    flashcardId = flashcardId,
    quality = quality,
    previousIntervalDays = previousIntervalDays,
    newIntervalDays = newIntervalDays,
    previousEaseFactor = previousEaseFactor,
    newEaseFactor = newEaseFactor,
    reviewedAt = reviewedAt,
    nextDueAt = nextDueAt,
)

fun ReviewResult.toEventEntity(): ReviewEventEntity = ReviewEventEntity(
    flashcardId = schedule.flashcardId,
    quality = quality,
    previousIntervalDays = previousIntervalDays,
    newIntervalDays = newIntervalDays,
    previousEaseFactor = previousEaseFactor,
    newEaseFactor = newEaseFactor,
    reviewedAt = reviewedAt,
    nextDueAt = nextDueAt,
)

fun ReviewQueueRow.toDomain(): ReviewQueueItem = ReviewQueueItem(
    flashcard = Flashcard(
        id = flashcardId,
        deckId = deckId,
        question = question,
        answer = answer,
        createdAt = cardCreatedAt,
        updatedAt = cardUpdatedAt,
    ),
    deckTitle = deckTitle,
    schedule = ReviewSchedule(
        flashcardId = flashcardId,
        repetitions = repetitions,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
        dueAt = dueAt,
        lastReviewedAt = lastReviewedAt,
        updatedAt = scheduleUpdatedAt,
    ),
)

fun ReviewHistoryRow.toDomain(): ReviewHistoryItem = ReviewHistoryItem(
    event = ReviewEvent(
        id = eventId,
        flashcardId = flashcardId,
        quality = quality,
        previousIntervalDays = previousIntervalDays,
        newIntervalDays = newIntervalDays,
        previousEaseFactor = previousEaseFactor,
        newEaseFactor = newEaseFactor,
        reviewedAt = reviewedAt,
        nextDueAt = nextDueAt,
    ),
    flashcardQuestion = question,
    deckTitle = deckTitle,
)

fun ReviewCounts.toDomain(): ReviewSummary = ReviewSummary(
    dueCount = dueCount,
    upcomingCount = upcomingCount,
)

fun QuizAttemptEntity.toDomain(): QuizAttempt = QuizAttempt(
    id = id,
    deckId = deckId,
    deckTitle = deckTitle,
    startedAt = startedAt,
    completedAt = completedAt,
    totalQuestions = totalQuestions,
    correctCount = correctCount,
    incorrectCount = incorrectCount,
    percentage = percentage,
)

fun QuizAttemptQuestionEntity.toDomain(): QuizAttemptQuestion = QuizAttemptQuestion(
    id = id,
    attemptId = attemptId,
    flashcardId = flashcardId,
    orderIndex = orderIndex,
    questionText = questionText,
    options = listOf(option1, option2, option3, option4),
    correctOptionIndex = correctOptionIndex,
    selectedOptionIndex = selectedOptionIndex,
    correctAnswer = correctAnswer,
    selectedAnswer = selectedAnswer,
    isCorrect = isCorrect,
)

fun StatisticsCountsRow.quizAccuracy(): Double =
    QuizScoring.percentage(
        correctCount = totalQuizCorrect,
        totalQuestions = totalQuizCorrect + totalQuizIncorrect,
    )
