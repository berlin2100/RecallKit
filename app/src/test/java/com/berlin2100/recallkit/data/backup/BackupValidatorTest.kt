package com.berlin2100.recallkit.data.backup

import com.berlin2100.recallkit.core.database.CardReviewStateEntity
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.domain.model.BackupFormat
import com.berlin2100.recallkit.domain.model.RestoreError
import com.berlin2100.recallkit.testing.BackupFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupValidatorTest {

    private fun validData() = BackupFixtures.sampleData()

    private fun snapshotFrom(
        data: com.berlin2100.recallkit.testing.FakeBackupData = validData(),
    ) = BackupSnapshot(
        databaseSchemaVersion = BackupFormat.DATABASE_SCHEMA_VERSION,
        createdAt = 9_000L,
        appVersion = "0.5.0",
        settings = BackupFixtures.sampleSettings(),
        decks = data.decks,
        flashcards = data.flashcards,
        reviewStates = data.reviewStates,
        reviewEvents = data.reviewEvents,
        documents = data.documents,
        quizAttempts = data.quizAttempts,
        quizQuestions = data.quizQuestions,
    )

    @Test
    fun validSnapshotPassesValidation() {
        assertNull(BackupValidator.validateSnapshot(snapshotFrom()))
    }

    @Test
    fun unsupportedSchemaVersionIsRejected() {
        val snapshot = snapshotFrom().copy(databaseSchemaVersion = 5)
        assertEquals(RestoreError.UNSUPPORTED_VERSION, BackupValidator.validateSnapshot(snapshot))
        val old = snapshotFrom().copy(databaseSchemaVersion = 3)
        assertEquals(RestoreError.UNSUPPORTED_VERSION, BackupValidator.validateSnapshot(old))
    }

    @Test
    fun invalidMetadataFieldsAreRejected() {
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(snapshotFrom().copy(createdAt = 0L)),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(snapshotFrom().copy(appVersion = " ")),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(snapshotFrom().copy(appVersion = "x".repeat(121))),
        )
    }

    @Test
    fun duplicateOrOrphanDecksAndCardsAreRejected() {
        val data = validData()
        val duplicateDeck = snapshotFrom(
            data.copy(decks = data.decks + data.decks.single().copy(title = "Duplicate")),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(duplicateDeck))

        val blankDeck = snapshotFrom(
            data.copy(decks = listOf(data.decks.single().copy(title = " "))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(blankDeck))

        val orphanCard = snapshotFrom(
            data.copy(flashcards = listOf(data.flashcards.single().copy(deckId = 999L))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(orphanCard))

        val blankCard = snapshotFrom(
            data.copy(flashcards = listOf(data.flashcards.single().copy(answer = ""))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(blankCard))
    }

    @Test
    fun invalidReviewStateIsRejected() {
        val data = validData()
        val orphan = snapshotFrom(
            data.copy(reviewStates = listOf(data.reviewStates.single().copy(flashcardId = 999L))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(orphan))

        val negativeInterval = snapshotFrom(
            data.copy(reviewStates = listOf(data.reviewStates.single().copy(intervalDays = -1))),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(negativeInterval),
        )

        val invalidEase = snapshotFrom(
            data.copy(reviewStates = listOf(data.reviewStates.single().copy(easeFactor = 0.0))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(invalidEase))

        val nonFiniteEase = snapshotFrom(
            data.copy(
                reviewStates = listOf(
                    data.reviewStates.single().copy(easeFactor = Double.NaN),
                ),
            ),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(nonFiniteEase))
    }

    @Test
    fun invalidReviewEventIsRejected() {
        val data = validData()
        val badQuality = snapshotFrom(
            data.copy(reviewEvents = listOf(data.reviewEvents.single().copy(quality = 6))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(badQuality))

        val orphan = snapshotFrom(
            data.copy(reviewEvents = listOf(data.reviewEvents.single().copy(flashcardId = 404L))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(orphan))

        val negativeInterval = snapshotFrom(
            data.copy(
                reviewEvents = listOf(data.reviewEvents.single().copy(newIntervalDays = -2)),
            ),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(negativeInterval),
        )
    }

    @Test
    fun invalidDocumentMetadataAndUnsafeNamesAreRejected() {
        val data = validData()
        val traversal = snapshotFrom(
            data.copy(
                documents = listOf(
                    data.documents.single().copy(storedFileName = "../escape.pdf"),
                ),
            ),
        )
        assertEquals(RestoreError.PATH_TRAVERSAL, BackupValidator.validateSnapshot(traversal))

        val invalidHash = snapshotFrom(
            data.copy(
                documents = listOf(data.documents.single().copy(sha256 = "ABC")),
            ),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(invalidHash))

        val tooLarge = snapshotFrom(
            data.copy(
                documents = listOf(
                    data.documents.single().copy(fileSizeBytes = BackupFormat.MAX_PDF_BYTES + 1),
                ),
            ),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(tooLarge))

        val invalidPageCount = snapshotFrom(
            data.copy(
                documents = listOf(
                    data.documents.single().copy(pageCount = 0, lastPageIndex = 1),
                ),
            ),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(invalidPageCount),
        )

        val pageIndexOutOfRange = snapshotFrom(
            data.copy(
                documents = listOf(
                    data.documents.single().copy(pageCount = 2, lastPageIndex = 2),
                ),
            ),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(pageIndexOutOfRange),
        )
    }

    @Test
    fun duplicateDocumentNamesOrHashesAreRejected() {
        val data = validData()
        val doc = data.documents.single()
        val duplicateName = snapshotFrom(
            data.copy(
                documents = listOf(
                    doc,
                    doc.copy(id = 31L, sha256 = "a".repeat(64)),
                ),
            ),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(duplicateName))

        val duplicateHash = snapshotFrom(
            data.copy(
                documents = listOf(
                    doc,
                    doc.copy(id = 31L, storedFileName = "other.pdf"),
                ),
            ),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(duplicateHash))
    }

    @Test
    fun invalidQuizAttemptMetadataAndScoresAreRejected() {
        val data = validData()
        val attempt = data.quizAttempts.single()

        val invalidCounts = snapshotFrom(
            data.copy(quizAttempts = listOf(attempt.copy(correctCount = 2))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(invalidCounts))

        val invalidPercentage = snapshotFrom(
            data.copy(quizAttempts = listOf(attempt.copy(percentage = 50.0))),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(invalidPercentage),
        )

        val orphanDeck = snapshotFrom(
            data.copy(quizAttempts = listOf(attempt.copy(deckId = 500L))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(orphanDeck))

        val zeroQuestions = snapshotFrom(
            data.copy(
                quizAttempts = listOf(
                    attempt.copy(
                        totalQuestions = 0,
                        correctCount = 0,
                        incorrectCount = 0,
                        percentage = 0.0,
                    ),
                ),
                quizQuestions = emptyList(),
            ),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(zeroQuestions))
    }

    @Test
    fun invalidQuizQuestionSnapshotsAreRejected() {
        val data = validData()
        val question = data.quizQuestions.single()

        val orphanAttempt = snapshotFrom(
            data.copy(quizQuestions = listOf(question.copy(attemptId = 999L))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(orphanAttempt))

        val orphanCard = snapshotFrom(
            data.copy(quizQuestions = listOf(question.copy(flashcardId = 999L))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(orphanCard))

        val badOrder = snapshotFrom(
            data.copy(quizQuestions = listOf(question.copy(orderIndex = 1))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(badOrder))

        val wrongCorrectFlag = snapshotFrom(
            data.copy(quizQuestions = listOf(question.copy(isCorrect = false))),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validateSnapshot(wrongCorrectFlag),
        )

        val badOption = snapshotFrom(
            data.copy(quizQuestions = listOf(question.copy(correctOptionIndex = 9))),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(badOption))

        val missingQuestion = snapshotFrom(data.copy(quizQuestions = emptyList()))
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(missingQuestion))
    }

    @Test
    fun pdfConsistencyValidationDetectsMissingExtraAndMismatchedFiles() {
        val data = validData()
        val doc = data.documents.single()
        val fact = PdfFact(doc.storedFileName, doc.sha256, doc.fileSizeBytes)

        assertNull(BackupValidator.validatePdfConsistency(data.documents, listOf(fact)))
        assertEquals(
            RestoreError.MISSING_PDF,
            BackupValidator.validatePdfConsistency(data.documents, emptyList()),
        )
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validatePdfConsistency(emptyList(), listOf(fact)),
        )

        val wrongHash = fact.copy(sha256 = "b".repeat(64))
        assertEquals(
            RestoreError.PDF_HASH_MISMATCH,
            BackupValidator.validatePdfConsistency(data.documents, listOf(wrongHash)),
        )

        val wrongSize = fact.copy(sizeBytes = doc.fileSizeBytes + 1)
        assertEquals(
            RestoreError.PDF_HASH_MISMATCH,
            BackupValidator.validatePdfConsistency(data.documents, listOf(wrongSize)),
        )

        val traversal = fact.copy(storedFileName = "../evil.pdf")
        assertEquals(
            RestoreError.PATH_TRAVERSAL,
            BackupValidator.validatePdfConsistency(data.documents, listOf(traversal)),
        )

        val duplicate = listOf(fact, fact.copy(storedFileName = "other.pdf"))
        assertEquals(
            RestoreError.INVALID_CONTENT,
            BackupValidator.validatePdfConsistency(data.documents, duplicate),
        )
    }

    @Test
    fun validationRejectsDuplicateCardAndEventIds() {
        val data = validData()
        val duplicateCard = snapshotFrom(
            data.copy(flashcards = data.flashcards + data.flashcards.single()),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(duplicateCard))

        val duplicateEvent = snapshotFrom(
            data.copy(reviewEvents = data.reviewEvents + data.reviewEvents.single()),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(duplicateEvent))

        val duplicateState = snapshotFrom(
            data.copy(reviewStates = data.reviewStates + data.reviewStates.single()),
        )
        assertEquals(RestoreError.INVALID_CONTENT, BackupValidator.validateSnapshot(duplicateState))
    }
}
