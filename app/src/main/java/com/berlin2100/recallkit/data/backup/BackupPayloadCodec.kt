package com.berlin2100.recallkit.data.backup

import com.berlin2100.recallkit.core.database.CardReviewStateEntity
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.QuizAttemptQuestionEntity
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppThemeOption
import com.berlin2100.recallkit.domain.model.BackupFormat
import com.berlin2100.recallkit.domain.model.RestoreError
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/** Internal failure carrying a user-safe restore/export reason. */
internal class BackupFormatException(
    val error: RestoreError,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

internal data class BackupSnapshot(
    val databaseSchemaVersion: Int,
    val createdAt: Long,
    val appVersion: String,
    val settings: AppSettings,
    val decks: List<DeckEntity>,
    val flashcards: List<FlashcardEntity>,
    val reviewStates: List<CardReviewStateEntity>,
    val reviewEvents: List<ReviewEventEntity>,
    val documents: List<DocumentEntity>,
    val quizAttempts: List<QuizAttemptEntity>,
    val quizQuestions: List<QuizAttemptQuestionEntity>,
)

/** PDF bytes offered for export; opened lazily and streamed once. */
internal data class BackupPdfSource(
    val storedFileName: String,
    val sha256: String,
    val sizeBytes: Long,
    val openStream: () -> InputStream,
)

/** PDF bytes extracted into a private staging directory during validation. */
internal data class StagedPdfFile(
    val storedFileName: String,
    val sha256: String,
    val sizeBytes: Long,
    val file: File,
)

internal data class DecodedBackup(
    val snapshot: BackupSnapshot,
    val pdfFiles: List<StagedPdfFile>,
)

/**
 * Pure-Kotlin binary codec for the offline backup container and payload.
 *
 * Container: `RKBK` magic, big-endian format version, payload length,
 * SHA-256 of the payload, then the payload bytes. Every string, count, and
 * file length is bounded while reading, so malformed archives cannot trigger
 * unbounded allocation. PDF bytes are written to private generated staging
 * file names; original names are never used as filesystem paths.
 */
internal object BackupPayloadCodec {

    private val MAGIC = "RKBK".toByteArray(StandardCharsets.US_ASCII)
    private const val HEADER_BYTES = 4 + 4 + 8 + 32
    private const val COPY_BUFFER_BYTES = 16 * 1024
    private val PDF_SIGNATURE = "%PDF-".toByteArray(StandardCharsets.US_ASCII)

    /** Writes the container header + payload file to [output]. Returns total bytes written. */
    fun writeContainer(payloadFile: File, output: OutputStream): Long {
        val payloadSize = payloadFile.length()
        if (payloadSize < 0L || payloadSize > BackupFormat.MAX_PAYLOAD_BYTES) {
            throw BackupFormatException(
                RestoreError.INVALID_CONTENT,
                "Payload is too large",
            )
        }
        val digest = sha256(payloadFile)
        val out = DataOutputStream(BufferedOutputStream(output))
        out.write(MAGIC)
        out.writeInt(BackupFormat.CONTAINER_VERSION)
        out.writeLong(payloadSize)
        out.write(digest)
        FileInputStream(payloadFile).use { input ->
            copyExactly(input, out, payloadSize)
        }
        out.flush()
        return HEADER_BYTES + payloadSize
    }

    /**
     * Reads and verifies the container, streaming its payload to
     * [payloadTarget]. Rejects unsupported versions, oversized payloads,
     * hash mismatches, truncation, and trailing bytes.
     */
    fun readContainer(input: InputStream, payloadTarget: File) {
        val source = DataInputStream(BufferedInputStream(input))
        val magic = ByteArray(MAGIC.size)
        try {
            source.readFully(magic)
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Missing header")
        }
        if (!magic.contentEquals(MAGIC)) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Bad magic")
        }
        val version = try {
            source.readInt()
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Missing version")
        }
        if (version != BackupFormat.CONTAINER_VERSION) {
            throw BackupFormatException(
                RestoreError.UNSUPPORTED_VERSION,
                "Unsupported container version $version",
            )
        }
        val payloadSize = try {
            source.readLong()
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Missing payload size")
        }
        if (payloadSize <= 0L || payloadSize > BackupFormat.MAX_PAYLOAD_BYTES) {
            throw BackupFormatException(
                RestoreError.INVALID_FORMAT,
                "Invalid payload size $payloadSize",
            )
        }
        val expectedHash = ByteArray(32)
        try {
            source.readFully(expectedHash)
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Missing payload hash")
        }

        val digest = MessageDigest.getInstance("SHA-256")
        payloadTarget.parentFile?.mkdirs()
        try {
            FileOutputStream(payloadTarget).use { fileOut ->
                val out = BufferedOutputStream(fileOut)
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                var remaining = payloadSize
                while (remaining > 0L) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = try {
                        source.read(buffer, 0, toRead)
                    } catch (_: IOException) {
                        throw BackupFormatException(
                            RestoreError.CORRUPTED_ARCHIVE,
                            "Truncated payload",
                        )
                    }
                    if (read < 0) {
                        throw BackupFormatException(
                            RestoreError.CORRUPTED_ARCHIVE,
                            "Truncated payload",
                        )
                    }
                    digest.update(buffer, 0, read)
                    out.write(buffer, 0, read)
                    remaining -= read
                }
                out.flush()
            }
        } catch (e: BackupFormatException) {
            payloadTarget.delete()
            throw e
        } catch (e: IOException) {
            payloadTarget.delete()
            throw BackupFormatException(
                RestoreError.STORAGE_FAILURE,
                "Unable to stage backup payload",
                e,
            )
        }

        if (!digest.digest().contentEquals(expectedHash)) {
            payloadTarget.delete()
            throw BackupFormatException(
                RestoreError.CORRUPTED_ARCHIVE,
                "Payload integrity hash mismatch",
            )
        }
        val trailing = try {
            source.read()
        } catch (_: IOException) {
            payloadTarget.delete()
            throw BackupFormatException(RestoreError.CORRUPTED_ARCHIVE, "Trailing data unreadable")
        }
        if (trailing != -1) {
            payloadTarget.delete()
            throw BackupFormatException(
                RestoreError.CORRUPTED_ARCHIVE,
                "Unexpected trailing container data",
            )
        }
    }

    /** Streams the complete backup payload to [output]. */
    fun writePayload(
        snapshot: BackupSnapshot,
        pdfFiles: List<BackupPdfSource>,
        output: OutputStream,
    ) {
        val out = DataOutputStream(BufferedOutputStream(output))
        out.writeInt(snapshot.databaseSchemaVersion)
        out.writeLong(snapshot.createdAt)
        writeString(out, snapshot.appVersion)
        writeString(out, snapshot.settings.language.code)
        writeString(out, snapshot.settings.theme.code)

        out.writeInt(snapshot.decks.size)
        snapshot.decks.forEach { deck ->
            out.writeLong(deck.id)
            writeString(out, deck.title)
            writeString(out, deck.description)
            out.writeLong(deck.createdAt)
            out.writeLong(deck.updatedAt)
        }

        out.writeInt(snapshot.flashcards.size)
        snapshot.flashcards.forEach { card ->
            out.writeLong(card.id)
            out.writeLong(card.deckId)
            writeString(out, card.question)
            writeString(out, card.answer)
            out.writeLong(card.createdAt)
            out.writeLong(card.updatedAt)
        }

        out.writeInt(snapshot.reviewStates.size)
        snapshot.reviewStates.forEach { state ->
            out.writeLong(state.flashcardId)
            out.writeInt(state.repetitions)
            out.writeInt(state.intervalDays)
            out.writeDouble(state.easeFactor)
            out.writeLong(state.dueAt)
            writeNullableLong(out, state.lastReviewedAt)
            out.writeLong(state.updatedAt)
        }

        out.writeInt(snapshot.reviewEvents.size)
        snapshot.reviewEvents.forEach { event ->
            out.writeLong(event.id)
            out.writeLong(event.flashcardId)
            out.writeInt(event.quality)
            out.writeInt(event.previousIntervalDays)
            out.writeInt(event.newIntervalDays)
            out.writeDouble(event.previousEaseFactor)
            out.writeDouble(event.newEaseFactor)
            out.writeLong(event.reviewedAt)
            out.writeLong(event.nextDueAt)
        }

        out.writeInt(snapshot.documents.size)
        snapshot.documents.forEach { document ->
            out.writeLong(document.id)
            writeString(out, document.title)
            writeString(out, document.storedFileName)
            writeString(out, document.sha256)
            out.writeLong(document.fileSizeBytes)
            out.writeInt(document.pageCount)
            out.writeInt(document.lastPageIndex)
            out.writeLong(document.importedAt)
            writeNullableLong(out, document.lastOpenedAt)
        }

        out.writeInt(snapshot.quizAttempts.size)
        snapshot.quizAttempts.forEach { attempt ->
            out.writeLong(attempt.id)
            writeNullableLong(out, attempt.deckId)
            writeString(out, attempt.deckTitle)
            out.writeLong(attempt.startedAt)
            out.writeLong(attempt.completedAt)
            out.writeInt(attempt.totalQuestions)
            out.writeInt(attempt.correctCount)
            out.writeInt(attempt.incorrectCount)
            out.writeDouble(attempt.percentage)
        }

        out.writeInt(snapshot.quizQuestions.size)
        snapshot.quizQuestions.forEach { question ->
            out.writeLong(question.id)
            out.writeLong(question.attemptId)
            writeNullableLong(out, question.flashcardId)
            out.writeInt(question.orderIndex)
            writeString(out, question.questionText)
            writeString(out, question.option1)
            writeString(out, question.option2)
            writeString(out, question.option3)
            writeString(out, question.option4)
            out.writeInt(question.correctOptionIndex)
            out.writeInt(question.selectedOptionIndex)
            writeString(out, question.correctAnswer)
            writeString(out, question.selectedAnswer)
            out.writeBoolean(question.isCorrect)
        }

        out.writeInt(pdfFiles.size)
        pdfFiles.forEach { pdf ->
            writeString(out, pdf.storedFileName)
            writeString(out, pdf.sha256)
            out.writeLong(pdf.sizeBytes)
            val stream = try {
                pdf.openStream()
            } catch (e: Exception) {
                throw BackupFormatException(
                    RestoreError.STORAGE_FAILURE,
                    "Unable to open PDF for backup",
                    e,
                )
            }
            stream.use { input ->
                copyExactly(input, out, pdf.sizeBytes)
            }
        }
        out.flush()
    }

    /** Reads a payload into entities and staged PDF files inside [pdfOutputDirectory]. */
    fun readPayload(payloadFile: File, pdfOutputDirectory: File): DecodedBackup {
        if (!pdfOutputDirectory.exists() && !pdfOutputDirectory.mkdirs()) {
            throw BackupFormatException(
                RestoreError.STORAGE_FAILURE,
                "Unable to create staging directory",
            )
        }
        try {
            FileInputStream(payloadFile).use { fileInput ->
                val input = DataInputStream(BufferedInputStream(fileInput))
                val schemaVersion = input.readInt()
                if (schemaVersion != BackupFormat.DATABASE_SCHEMA_VERSION) {
                    throw BackupFormatException(
                        RestoreError.UNSUPPORTED_VERSION,
                        "Unsupported database schema $schemaVersion",
                    )
                }
                val createdAt = input.readLong()
                val appVersion = readString(input)
                val language = AppLanguage.fromCode(readString(input))
                    ?: throw BackupFormatException(
                        RestoreError.INVALID_CONTENT,
                        "Unknown language code",
                    )
                val theme = AppThemeOption.fromCode(readString(input))
                    ?: throw BackupFormatException(
                        RestoreError.INVALID_CONTENT,
                        "Unknown theme code",
                    )

                val deckCount = readCount(input)
                val decks = ArrayList<DeckEntity>(minOf(deckCount, 1024))
                repeat(deckCount) {
                    decks += DeckEntity(
                        id = input.readLong(),
                        title = readString(input),
                        description = readString(input),
                        createdAt = input.readLong(),
                        updatedAt = input.readLong(),
                    )
                }

                val cardCount = readCount(input)
                val flashcards = ArrayList<FlashcardEntity>(minOf(cardCount, 1024))
                repeat(cardCount) {
                    flashcards += FlashcardEntity(
                        id = input.readLong(),
                        deckId = input.readLong(),
                        question = readString(input),
                        answer = readString(input),
                        createdAt = input.readLong(),
                        updatedAt = input.readLong(),
                    )
                }

                val stateCount = readCount(input)
                val reviewStates = ArrayList<CardReviewStateEntity>(minOf(stateCount, 1024))
                repeat(stateCount) {
                    reviewStates += CardReviewStateEntity(
                        flashcardId = input.readLong(),
                        repetitions = input.readInt(),
                        intervalDays = input.readInt(),
                        easeFactor = input.readDouble(),
                        dueAt = input.readLong(),
                        lastReviewedAt = readNullableLong(input),
                        updatedAt = input.readLong(),
                    )
                }

                val eventCount = readCount(input)
                val reviewEvents = ArrayList<ReviewEventEntity>(minOf(eventCount, 1024))
                repeat(eventCount) {
                    reviewEvents += ReviewEventEntity(
                        id = input.readLong(),
                        flashcardId = input.readLong(),
                        quality = input.readInt(),
                        previousIntervalDays = input.readInt(),
                        newIntervalDays = input.readInt(),
                        previousEaseFactor = input.readDouble(),
                        newEaseFactor = input.readDouble(),
                        reviewedAt = input.readLong(),
                        nextDueAt = input.readLong(),
                    )
                }

                val documentCount = readCount(input)
                val documents = ArrayList<DocumentEntity>(minOf(documentCount, 1024))
                repeat(documentCount) {
                    documents += DocumentEntity(
                        id = input.readLong(),
                        title = readString(input),
                        storedFileName = readString(input),
                        sha256 = readString(input),
                        fileSizeBytes = input.readLong(),
                        pageCount = input.readInt(),
                        lastPageIndex = input.readInt(),
                        importedAt = input.readLong(),
                        lastOpenedAt = readNullableLong(input),
                    )
                }

                val attemptCount = readCount(input)
                val quizAttempts = ArrayList<QuizAttemptEntity>(minOf(attemptCount, 1024))
                repeat(attemptCount) {
                    quizAttempts += QuizAttemptEntity(
                        id = input.readLong(),
                        deckId = readNullableLong(input),
                        deckTitle = readString(input),
                        startedAt = input.readLong(),
                        completedAt = input.readLong(),
                        totalQuestions = input.readInt(),
                        correctCount = input.readInt(),
                        incorrectCount = input.readInt(),
                        percentage = input.readDouble(),
                    )
                }

                val questionCount = readCount(input)
                val quizQuestions = ArrayList<QuizAttemptQuestionEntity>(minOf(questionCount, 1024))
                repeat(questionCount) {
                    quizQuestions += QuizAttemptQuestionEntity(
                        id = input.readLong(),
                        attemptId = input.readLong(),
                        flashcardId = readNullableLong(input),
                        orderIndex = input.readInt(),
                        questionText = readString(input),
                        option1 = readString(input),
                        option2 = readString(input),
                        option3 = readString(input),
                        option4 = readString(input),
                        correctOptionIndex = input.readInt(),
                        selectedOptionIndex = input.readInt(),
                        correctAnswer = readString(input),
                        selectedAnswer = readString(input),
                        isCorrect = input.readBoolean(),
                    )
                }

                val pdfCount = readCount(input)
                val pdfFiles = ArrayList<StagedPdfFile>(minOf(pdfCount, 256))
                var totalPdfBytes = 0L
                repeat(pdfCount) { index ->
                    val storedFileName = readString(input)
                    if (!isSafeStoredFileName(storedFileName)) {
                        throw BackupFormatException(
                            RestoreError.PATH_TRAVERSAL,
                            "Unsafe PDF file name in backup",
                        )
                    }
                    val sha256 = readString(input)
                    if (!isSha256Hex(sha256)) {
                        throw BackupFormatException(
                            RestoreError.INVALID_CONTENT,
                            "Invalid PDF hash in backup",
                        )
                    }
                    val size = input.readLong()
                    if (size <= 0L || size > BackupFormat.MAX_PDF_BYTES) {
                        throw BackupFormatException(
                            RestoreError.INVALID_CONTENT,
                            "Invalid PDF size in backup",
                        )
                    }
                    totalPdfBytes = try {
                        Math.addExact(totalPdfBytes, size)
                    } catch (_: ArithmeticException) {
                        throw BackupFormatException(
                            RestoreError.INVALID_CONTENT,
                            "PDF total size overflow",
                        )
                    }
                    if (totalPdfBytes > BackupFormat.MAX_CONTAINER_BYTES) {
                        throw BackupFormatException(
                            RestoreError.INVALID_CONTENT,
                            "Backup PDFs exceed size limit",
                        )
                    }
                    val target = File(pdfOutputDirectory, "staged-${index.toString().padStart(6, '0')}.bin")
                    val digest = MessageDigest.getInstance("SHA-256")
                    var firstBytes = ByteArray(PDF_SIGNATURE.size)
                    var firstRead = 0
                    try {
                        FileOutputStream(target).use { fileOut ->
                            val out = BufferedOutputStream(fileOut)
                            val buffer = ByteArray(COPY_BUFFER_BYTES)
                            var remaining = size
                            while (remaining > 0L) {
                                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                                val read = input.read(buffer, 0, toRead)
                                if (read < 0) {
                                    throw BackupFormatException(
                                        RestoreError.CORRUPTED_ARCHIVE,
                                        "Truncated PDF data",
                                    )
                                }
                                if (firstRead < firstBytes.size) {
                                    val copy = minOf(firstBytes.size - firstRead, read)
                                    System.arraycopy(buffer, 0, firstBytes, firstRead, copy)
                                    firstRead += copy
                                }
                                digest.update(buffer, 0, read)
                                out.write(buffer, 0, read)
                                remaining -= read
                            }
                            out.flush()
                        }
                    } catch (e: BackupFormatException) {
                        throw e
                    } catch (e: IOException) {
                        throw BackupFormatException(
                            RestoreError.STORAGE_FAILURE,
                            "Unable to stage PDF",
                            e,
                        )
                    }
                    val actualHash = digest.digest().toHex()
                    if (actualHash != sha256) {
                        throw BackupFormatException(
                            RestoreError.PDF_HASH_MISMATCH,
                            "PDF hash mismatch",
                        )
                    }
                    if (firstRead < PDF_SIGNATURE.size || !firstBytes.contentEquals(PDF_SIGNATURE)) {
                        throw BackupFormatException(
                            RestoreError.INVALID_PDF,
                            "PDF signature is invalid",
                        )
                    }
                    pdfFiles += StagedPdfFile(
                        storedFileName = storedFileName,
                        sha256 = sha256,
                        sizeBytes = size,
                        file = target,
                    )
                }

                val trailing = try {
                    input.read()
                } catch (_: IOException) {
                    throw BackupFormatException(RestoreError.CORRUPTED_ARCHIVE, "Unreadable trailing data")
                }
                if (trailing != -1) {
                    throw BackupFormatException(
                        RestoreError.CORRUPTED_ARCHIVE,
                        "Unexpected trailing payload data",
                    )
                }

                return DecodedBackup(
                    snapshot = BackupSnapshot(
                        databaseSchemaVersion = schemaVersion,
                        createdAt = createdAt,
                        appVersion = appVersion,
                        settings = AppSettings(language = language, theme = theme),
                        decks = decks,
                        flashcards = flashcards,
                        reviewStates = reviewStates,
                        reviewEvents = reviewEvents,
                        documents = documents,
                        quizAttempts = quizAttempts,
                        quizQuestions = quizQuestions,
                    ),
                    pdfFiles = pdfFiles,
                )
            }
        } catch (e: BackupFormatException) {
            throw e
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Truncated or unreadable payload")
        }
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > BackupFormat.MAX_STRING_BYTES) {
            throw BackupFormatException(RestoreError.INVALID_CONTENT, "String exceeds limit")
        }
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream): String {
        val length = try {
            input.readInt()
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Missing string length")
        }
        if (length < 0 || length > BackupFormat.MAX_STRING_BYTES) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Invalid string length $length")
        }
        val bytes = ByteArray(length)
        try {
            input.readFully(bytes)
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Truncated string")
        }
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun readCount(input: DataInputStream): Int {
        val count = try {
            input.readInt()
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Missing record count")
        }
        if (count < 0 || count > BackupFormat.MAX_RECORDS_PER_TABLE) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Invalid record count $count")
        }
        return count
    }

    private fun writeNullableLong(out: DataOutputStream, value: Long?) {
        if (value == null) {
            out.writeBoolean(false)
        } else {
            out.writeBoolean(true)
            out.writeLong(value)
        }
    }

    private fun readNullableLong(input: DataInputStream): Long? {
        val present = try {
            input.readBoolean()
        } catch (_: IOException) {
            throw BackupFormatException(RestoreError.INVALID_FORMAT, "Missing nullable field")
        }
        return if (present) {
            try {
                input.readLong()
            } catch (_: IOException) {
                throw BackupFormatException(RestoreError.INVALID_FORMAT, "Truncated nullable field")
            }
        } else {
            null
        }
    }

    private fun copyExactly(input: InputStream, output: OutputStream, size: Long) {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var remaining = size
        while (remaining > 0L) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = try {
                input.read(buffer, 0, toRead)
            } catch (e: IOException) {
                throw BackupFormatException(
                    RestoreError.STORAGE_FAILURE,
                    "Unable to read backup source",
                    e,
                )
            }
            if (read < 0) {
                throw BackupFormatException(
                    RestoreError.INVALID_PDF,
                    "File ended before declared size",
                )
            }
            try {
                output.write(buffer, 0, read)
            } catch (e: IOException) {
                throw BackupFormatException(
                    RestoreError.STORAGE_FAILURE,
                    "Unable to write backup data",
                    e,
                )
            }
            remaining -= read
        }
    }

    private fun sha256(file: File): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest()
    }

    fun isSafeStoredFileName(name: String): Boolean =
        name.isNotBlank() &&
            name != "." &&
            name != ".." &&
            '/' !in name &&
            '\\' !in name &&
            '\u0000' !in name &&
            name.length <= 255

    private fun isSha256Hex(value: String): Boolean =
        value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' }

    private const val HEX_DIGITS = "0123456789abcdef"

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (byte in this@toHex) {
            val value = byte.toInt() and 0xFF
            append(HEX_DIGITS[value ushr 4])
            append(HEX_DIGITS[value and 0x0F])
        }
    }
}
