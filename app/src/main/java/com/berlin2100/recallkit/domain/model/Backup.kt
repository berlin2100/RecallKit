package com.berlin2100.recallkit.domain.model

import java.io.InputStream
import java.io.OutputStream

/** Version and safety limits of the offline RecallKit backup format. */
object BackupFormat {
    /** Container format version written and accepted by this app version. */
    const val CONTAINER_VERSION = 1

    /** Room schema version understood by this backup payload. */
    const val DATABASE_SCHEMA_VERSION = 4

    const val FILE_EXTENSION = "rkbak"

    const val MAX_CONTAINER_BYTES: Long = 1L * 1024L * 1024L * 1024L
    const val MAX_PAYLOAD_BYTES: Long = 1L * 1024L * 1024L * 1024L
    const val MAX_RECORDS_PER_TABLE = 1_000_000
    const val MAX_STRING_BYTES = 1_048_576
    const val MAX_PDF_BYTES = MAX_DOCUMENT_SIZE_BYTES
}

/** Resolves a SAF export destination lazily so failures are handled safely. */
data class BackupExportTarget(
    val displayName: String?,
    val openOutputStream: () -> OutputStream?,
)

/** Resolves a SAF backup source lazily for streaming validation. */
data class BackupImportSource(
    val displayName: String?,
    val openInputStream: () -> InputStream?,
)

/** User-facing metadata and counts of a validated backup. */
data class BackupSummary(
    val createdAt: Long,
    val appVersion: String,
    val databaseSchemaVersion: Int,
    val deckCount: Int,
    val flashcardCount: Int,
    val reviewStateCount: Int,
    val reviewEventCount: Int,
    val documentCount: Int,
    val quizAttemptCount: Int,
    val quizQuestionCount: Int,
    val totalPdfBytes: Long,
)

enum class BackupError {
    UNREADABLE_TARGET,
    DATABASE_FAILURE,
    MISSING_PDF,
    CORRUPTED_PDF,
    METADATA_INVALID,
    WRITE_FAILED,
}

sealed interface BackupResult {
    data class Success(
        val summary: BackupSummary,
        val sizeBytes: Long,
    ) : BackupResult

    data class Failure(val error: BackupError) : BackupResult
}

enum class RestoreError {
    UNREADABLE_SOURCE,
    INVALID_FORMAT,
    UNSUPPORTED_VERSION,
    CORRUPTED_ARCHIVE,
    INVALID_CONTENT,
    PATH_TRAVERSAL,
    MISSING_PDF,
    PDF_HASH_MISMATCH,
    INVALID_PDF,
    STORAGE_FAILURE,
    NOT_PREPARED,
    APPLY_FAILED,
}

/** A fully validated backup staged privately and awaiting explicit confirmation. */
data class PreparedRestore(
    val id: String,
    val summary: BackupSummary,
)

sealed interface RestorePreparationResult {
    data class Ready(val prepared: PreparedRestore) : RestorePreparationResult

    data class Rejected(val error: RestoreError) : RestorePreparationResult
}

sealed interface RestoreApplyResult {
    data class Success(val summary: BackupSummary) : RestoreApplyResult

    data class Failure(val error: RestoreError) : RestoreApplyResult
}
