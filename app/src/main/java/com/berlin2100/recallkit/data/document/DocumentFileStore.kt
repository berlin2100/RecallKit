package com.berlin2100.recallkit.data.document

import com.berlin2100.recallkit.domain.model.MAX_DOCUMENT_SIZE_BYTES
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/** Why the managed file store rejected an incoming stream. */
enum class DocumentStoreRejection {
    EMPTY,
    INVALID_PDF,
    TOO_LARGE,
    UNREADABLE,
    STORAGE_FAILURE,
}

sealed interface DocumentStoreResult {
    data class Stored(
        val storedFileName: String,
        val sha256: String,
        val sizeBytes: Long,
    ) : DocumentStoreResult

    data class Rejected(val reason: DocumentStoreRejection) : DocumentStoreResult
}

/**
 * File-system boundary for managed PDF files. It is intentionally separate
 * from the Room metadata DAO and contains no database logic.
 */
interface DocumentFileStore {
    /** Streams a PDF into managed storage and computes its SHA-256 hash. */
    fun store(openStream: () -> InputStream?): DocumentStoreResult

    /**
     * Deletes a managed file after containment checks. Returns `true` when no
     * managed file remains (it was deleted or was already absent).
     */
    fun delete(storedFileName: String): Boolean

    /** Resolves a relative stored file name inside the managed directory. */
    fun resolve(storedFileName: String): File?
}

/**
 * Stores PDFs directly under [rootDirectory] using streamed copies and a
 * bounded 16 KiB buffer. Temporary files are hidden and cleaned up on failure
 * or rejection. File names are relative and cannot escape [rootDirectory].
 */
class ManagedDocumentFileStore(
    rootDirectory: File,
    private val maxFileSizeBytes: Long = MAX_DOCUMENT_SIZE_BYTES,
) : DocumentFileStore {

    private val root = rootDirectory

    private fun rootCanonical(): File? =
        try {
            root.canonicalFile
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }

    private fun ensureRoot(): File? {
        return try {
            if (!root.exists() && !root.mkdirs() && !root.isDirectory) return null
            if (!root.isDirectory) return null
            root.canonicalFile
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    override fun store(openStream: () -> InputStream?): DocumentStoreResult {
        val directory = ensureRoot()
            ?: return DocumentStoreResult.Rejected(DocumentStoreRejection.STORAGE_FAILURE)
        val input = try {
            openStream()
        } catch (_: Exception) {
            null
        } ?: return DocumentStoreResult.Rejected(DocumentStoreRejection.UNREADABLE)

        val tempFile = File(directory, ".import-${UUID.randomUUID()}.tmp")
        var completed = false
        try {
            val output = try {
                tempFile.outputStream().buffered()
            } catch (_: Exception) {
                return DocumentStoreResult.Rejected(DocumentStoreRejection.STORAGE_FAILURE)
            }
            val buffer = ByteArray(BUFFER_SIZE_BYTES)
            val digest = MessageDigest.getInstance("SHA-256")
            val header = ByteArray(PDF_SIGNATURE.size)
            var headerRead = 0
            var totalBytes = 0L

            input.use { stream ->
                output.use { out ->
                    while (true) {
                        val read = try {
                            stream.read(buffer)
                        } catch (_: Exception) {
                            return DocumentStoreResult.Rejected(DocumentStoreRejection.UNREADABLE)
                        }
                        if (read < 0) break
                        if (read == 0) continue
                        val newTotal = totalBytes + read
                        if (newTotal > maxFileSizeBytes) {
                            return DocumentStoreResult.Rejected(DocumentStoreRejection.TOO_LARGE)
                        }
                        if (headerRead < header.size) {
                            val toCopy = minOf(header.size - headerRead, read)
                            System.arraycopy(buffer, 0, header, headerRead, toCopy)
                            headerRead += toCopy
                        }
                        digest.update(buffer, 0, read)
                        try {
                            out.write(buffer, 0, read)
                        } catch (_: Exception) {
                            return DocumentStoreResult.Rejected(DocumentStoreRejection.STORAGE_FAILURE)
                        }
                        totalBytes = newTotal
                    }
                    try {
                        out.flush()
                    } catch (_: Exception) {
                        return DocumentStoreResult.Rejected(DocumentStoreRejection.STORAGE_FAILURE)
                    }
                }
            }

            if (totalBytes == 0L) {
                return DocumentStoreResult.Rejected(DocumentStoreRejection.EMPTY)
            }
            if (headerRead < PDF_SIGNATURE.size || !header.contentEquals(PDF_SIGNATURE)) {
                return DocumentStoreResult.Rejected(DocumentStoreRejection.INVALID_PDF)
            }

            val sha256 = digest.digest().toHexString()
            val storedFileName = "document-${UUID.randomUUID()}.pdf"
            val target = File(directory, storedFileName)
            if (!tempFile.renameTo(target)) {
                return DocumentStoreResult.Rejected(DocumentStoreRejection.STORAGE_FAILURE)
            }
            completed = true
            return DocumentStoreResult.Stored(
                storedFileName = storedFileName,
                sha256 = sha256,
                sizeBytes = totalBytes,
            )
        } finally {
            if (!completed) {
                try {
                    if (tempFile.exists()) tempFile.delete()
                } catch (_: SecurityException) {
                    // Best-effort cleanup only.
                }
            }
        }
    }

    override fun delete(storedFileName: String): Boolean {
        val file = resolve(storedFileName) ?: return false
        return try {
            when {
                !file.exists() -> true
                !file.isFile -> false
                else -> file.delete()
            }
        } catch (_: SecurityException) {
            false
        }
    }

    override fun resolve(storedFileName: String): File? {
        if (!isSafeFileName(storedFileName)) return null
        val directory = rootCanonical() ?: return null
        return try {
            val candidate = File(directory, storedFileName).canonicalFile
            if (candidate.parentFile == directory && candidate.name == storedFileName) {
                candidate
            } else {
                null
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun isSafeFileName(name: String): Boolean =
        name.isNotBlank() &&
            name != "." &&
            name != ".." &&
            '/' !in name &&
            '\\' !in name &&
            '\u0000' !in name

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xFF) }

    companion object {
        const val BUFFER_SIZE_BYTES = 16 * 1024
        val PDF_SIGNATURE = "%PDF-".toByteArray(Charsets.US_ASCII)
    }
}
