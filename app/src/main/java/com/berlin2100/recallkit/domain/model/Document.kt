package com.berlin2100.recallkit.domain.model

/**
 * Maximum accepted PDF size for offline imports (100 MiB).
 */
const val MAX_DOCUMENT_SIZE_BYTES: Long = 100L * 1024L * 1024L

/**
 * Metadata and reading progress for an imported PDF document.
 *
 * The PDF binary is stored separately in app-managed internal storage and is
 * referenced through [storedFileName]. [pageCount] is `0` until the reader has
 * opened the file and determined the page count. [lastPageIndex] is zero-based.
 */
data class Document(
    val id: Long,
    val title: String,
    val storedFileName: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val lastPageIndex: Int,
    val importedAt: Long,
    val lastOpenedAt: Long?,
) {
    val hasStartedReading: Boolean
        get() = lastOpenedAt != null && pageCount > 0

    /** One-based reading position, or `0` when the document has not been opened. */
    val currentPageNumber: Int
        get() = if (pageCount > 0) {
            lastPageIndex.coerceIn(0, pageCount - 1) + 1
        } else {
            0
        }

    /** Practical reading completion from `0f` to `1f`. */
    val progress: Float
        get() = if (hasStartedReading) {
            currentPageNumber.toFloat() / pageCount.toFloat()
        } else {
            0f
        }
}
