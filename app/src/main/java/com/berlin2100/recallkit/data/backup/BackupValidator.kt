package com.berlin2100.recallkit.data.backup

import com.berlin2100.recallkit.domain.model.BackupFormat
import com.berlin2100.recallkit.domain.model.RestoreError
import kotlin.math.abs

internal data class PdfFact(
    val storedFileName: String,
    val sha256: String,
    val sizeBytes: Long,
)

/**
 * Structural and referential validation for backup payloads. All failures map
 * to a specific safe error without exposing internal paths or database details.
 */
internal object BackupValidator {

    fun validateSnapshot(snapshot: BackupSnapshot): RestoreError? {
        if (snapshot.databaseSchemaVersion != BackupFormat.DATABASE_SCHEMA_VERSION) {
            return RestoreError.UNSUPPORTED_VERSION
        }
        if (snapshot.createdAt <= 0L ||
            snapshot.appVersion.isBlank() ||
            snapshot.appVersion.length > 120
        ) {
            return RestoreError.INVALID_CONTENT
        }

        val deckIds = HashSet<Long>()
        for (deck in snapshot.decks) {
            if (deck.id <= 0L || !deckIds.add(deck.id)) return RestoreError.INVALID_CONTENT
            if (deck.title.isBlank() || deck.createdAt < 0L || deck.updatedAt < 0L) {
                return RestoreError.INVALID_CONTENT
            }
        }

        val cardIds = HashSet<Long>()
        for (card in snapshot.flashcards) {
            if (card.id <= 0L || !cardIds.add(card.id)) return RestoreError.INVALID_CONTENT
            if (card.deckId !in deckIds) return RestoreError.INVALID_CONTENT
            if (card.question.isBlank() || card.answer.isBlank()) {
                return RestoreError.INVALID_CONTENT
            }
            if (card.createdAt < 0L || card.updatedAt < 0L) {
                return RestoreError.INVALID_CONTENT
            }
        }

        val reviewStateIds = HashSet<Long>()
        for (state in snapshot.reviewStates) {
            if (state.flashcardId <= 0L || !reviewStateIds.add(state.flashcardId)) {
                return RestoreError.INVALID_CONTENT
            }
            if (state.flashcardId !in cardIds) return RestoreError.INVALID_CONTENT
            if (state.repetitions < 0 || state.intervalDays < 0) {
                return RestoreError.INVALID_CONTENT
            }
            if (!state.easeFactor.isFinite() || state.easeFactor <= 0.0) {
                return RestoreError.INVALID_CONTENT
            }
            if (state.dueAt < 0L || state.updatedAt < 0L) return RestoreError.INVALID_CONTENT
            if (state.lastReviewedAt != null && state.lastReviewedAt < 0L) {
                return RestoreError.INVALID_CONTENT
            }
        }

        val eventIds = HashSet<Long>()
        for (event in snapshot.reviewEvents) {
            if (event.id <= 0L || !eventIds.add(event.id)) return RestoreError.INVALID_CONTENT
            if (event.flashcardId !in cardIds) return RestoreError.INVALID_CONTENT
            if (event.quality !in 0..5 ||
                event.previousIntervalDays < 0 ||
                event.newIntervalDays < 0
            ) {
                return RestoreError.INVALID_CONTENT
            }
            if (!event.previousEaseFactor.isFinite() || event.previousEaseFactor <= 0.0 ||
                !event.newEaseFactor.isFinite() || event.newEaseFactor <= 0.0
            ) {
                return RestoreError.INVALID_CONTENT
            }
            if (event.reviewedAt < 0L || event.nextDueAt < 0L) {
                return RestoreError.INVALID_CONTENT
            }
        }

        val documentIds = HashSet<Long>()
        val storedFileNames = HashSet<String>()
        val documentHashes = HashSet<String>()
        for (document in snapshot.documents) {
            if (document.id <= 0L || !documentIds.add(document.id)) {
                return RestoreError.INVALID_CONTENT
            }
            if (!BackupPayloadCodec.isSafeStoredFileName(document.storedFileName)) {
                return RestoreError.PATH_TRAVERSAL
            }
            if (!storedFileNames.add(document.storedFileName)) {
                return RestoreError.INVALID_CONTENT
            }
            if (!isSha256Hex(document.sha256) || !documentHashes.add(document.sha256)) {
                return RestoreError.INVALID_CONTENT
            }
            if (document.title.isBlank()) return RestoreError.INVALID_CONTENT
            if (document.fileSizeBytes <= 0L ||
                document.fileSizeBytes > BackupFormat.MAX_PDF_BYTES
            ) {
                return RestoreError.INVALID_CONTENT
            }
            if (document.pageCount < 0 || document.lastPageIndex < 0) {
                return RestoreError.INVALID_CONTENT
            }
            if (document.pageCount == 0 && document.lastPageIndex != 0) {
                return RestoreError.INVALID_CONTENT
            }
            if (document.pageCount > 0 && document.lastPageIndex >= document.pageCount) {
                return RestoreError.INVALID_CONTENT
            }
            if (document.importedAt < 0L ||
                (document.lastOpenedAt != null && document.lastOpenedAt < 0L)
            ) {
                return RestoreError.INVALID_CONTENT
            }
        }

        val attemptById = HashMap<Long, com.berlin2100.recallkit.core.database.QuizAttemptEntity>()
        for (attempt in snapshot.quizAttempts) {
            if (attempt.id <= 0L || attempt.id in attemptById) {
                return RestoreError.INVALID_CONTENT
            }
            if (attempt.deckId != null && attempt.deckId !in deckIds) {
                return RestoreError.INVALID_CONTENT
            }
            if (attempt.deckTitle.isBlank()) return RestoreError.INVALID_CONTENT
            if (attempt.startedAt < 0L || attempt.completedAt < 0L) {
                return RestoreError.INVALID_CONTENT
            }
            if (attempt.totalQuestions <= 0 ||
                attempt.correctCount < 0 ||
                attempt.incorrectCount < 0 ||
                attempt.correctCount + attempt.incorrectCount != attempt.totalQuestions
            ) {
                return RestoreError.INVALID_CONTENT
            }
            if (!attempt.percentage.isFinite() ||
                attempt.percentage < 0.0 ||
                attempt.percentage > 100.0
            ) {
                return RestoreError.INVALID_CONTENT
            }
            val expected = attempt.correctCount.toDouble() * 100.0 /
                attempt.totalQuestions.toDouble()
            if (abs(expected - attempt.percentage) > 1e-6) {
                return RestoreError.INVALID_CONTENT
            }
            attemptById[attempt.id] = attempt
        }

        val questionIds = HashSet<Long>()
        val questionPositions = HashSet<Pair<Long, Int>>()
        val questionCountPerAttempt = HashMap<Long, Int>()
        for (question in snapshot.quizQuestions) {
            if (question.id <= 0L || !questionIds.add(question.id)) {
                return RestoreError.INVALID_CONTENT
            }
            val attempt = attemptById[question.attemptId] ?: return RestoreError.INVALID_CONTENT
            if (question.flashcardId != null && question.flashcardId !in cardIds) {
                return RestoreError.INVALID_CONTENT
            }
            if (question.orderIndex !in 0 until attempt.totalQuestions) {
                return RestoreError.INVALID_CONTENT
            }
            if (!questionPositions.add(question.attemptId to question.orderIndex)) {
                return RestoreError.INVALID_CONTENT
            }
            if (question.questionText.isBlank() ||
                question.option1.isBlank() ||
                question.option2.isBlank() ||
                question.option3.isBlank() ||
                question.option4.isBlank() ||
                question.correctAnswer.isBlank() ||
                question.selectedAnswer.isBlank()
            ) {
                return RestoreError.INVALID_CONTENT
            }
            if (question.correctOptionIndex !in 0..3 || question.selectedOptionIndex !in 0..3) {
                return RestoreError.INVALID_CONTENT
            }
            if (question.isCorrect != (question.correctOptionIndex == question.selectedOptionIndex)) {
                return RestoreError.INVALID_CONTENT
            }
            questionCountPerAttempt[question.attemptId] =
                (questionCountPerAttempt[question.attemptId] ?: 0) + 1
        }
        for ((attemptId, attempt) in attemptById) {
            if (questionCountPerAttempt[attemptId] != attempt.totalQuestions) {
                return RestoreError.INVALID_CONTENT
            }
        }
        return null
    }

    fun validatePdfConsistency(
        documents: List<com.berlin2100.recallkit.core.database.DocumentEntity>,
        pdfFiles: List<PdfFact>,
    ): RestoreError? {
        if (pdfFiles.size < documents.size) return RestoreError.MISSING_PDF
        if (pdfFiles.size > documents.size) return RestoreError.INVALID_CONTENT
        val pdfByName = HashMap<String, PdfFact>()
        for (pdf in pdfFiles) {
            if (!BackupPayloadCodec.isSafeStoredFileName(pdf.storedFileName)) {
                return RestoreError.PATH_TRAVERSAL
            }
            if (pdfByName.put(pdf.storedFileName, pdf) != null) {
                return RestoreError.INVALID_CONTENT
            }
        }
        for (document in documents) {
            val pdf = pdfByName.remove(document.storedFileName)
                ?: return RestoreError.MISSING_PDF
            if (pdf.sha256 != document.sha256 || pdf.sizeBytes != document.fileSizeBytes) {
                return RestoreError.PDF_HASH_MISMATCH
            }
        }
        return if (pdfByName.isEmpty()) null else RestoreError.INVALID_CONTENT
    }

    fun isSha256Hex(value: String): Boolean =
        value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' }
}
