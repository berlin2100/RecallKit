package com.berlin2100.recallkit.domain.model

import java.io.InputStream

/**
 * Description of a PDF selected through the Android Storage Access Framework.
 * The stream is opened lazily so repositories can copy it on a background
 * thread without ever loading the whole file into memory.
 */
data class DocumentImportSource(
    val displayName: String?,
    val mimeType: String?,
    val openInputStream: () -> InputStream?,
)

/** Expected, user-facing reasons an import can be rejected. */
enum class DocumentImportError {
    UNSUPPORTED_TYPE,
    INVALID_PDF,
    EMPTY_FILE,
    FILE_TOO_LARGE,
    UNREADABLE,
    STORAGE_FAILURE,
}

sealed interface DocumentImportResult {
    /** The PDF was stored and its metadata row was inserted. */
    data class Success(val document: Document) : DocumentImportResult

    /** An identical PDF (same SHA-256) already exists; no second copy is kept. */
    data class Duplicate(val existingDocument: Document) : DocumentImportResult

    /** The file was rejected or could not be stored. */
    data class Failure(val error: DocumentImportError) : DocumentImportResult
}
