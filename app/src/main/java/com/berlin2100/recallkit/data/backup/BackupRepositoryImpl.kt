package com.berlin2100.recallkit.data.backup

import com.berlin2100.recallkit.core.database.BackupDao
import com.berlin2100.recallkit.data.repository.TransactionRunner
import com.berlin2100.recallkit.domain.model.BackupError
import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupFormat
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.repository.BackupRepository
import com.berlin2100.recallkit.domain.model.BackupResult
import com.berlin2100.recallkit.domain.model.BackupSummary
import com.berlin2100.recallkit.domain.model.PreparedRestore
import com.berlin2100.recallkit.domain.model.RestoreApplyResult
import com.berlin2100.recallkit.domain.model.RestoreError
import com.berlin2100.recallkit.domain.model.RestorePreparationResult
import com.berlin2100.recallkit.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

/**
 * Offline backup/restore implementation.
 *
 * Export streams all Room tables, DataStore settings, and managed PDF files
 * into a versioned container after validating PDF existence, signature, size,
 * and SHA-256. Restore first validates and extracts everything into a private
 * staging directory, then applies only after explicit confirmation. Existing
 * database rows are replaced in a single Room transaction and existing PDFs
 * are moved aside so any failure restores the original database, files, and
 * settings.
 */
class BackupRepositoryImpl(
    private val backupDao: BackupDao,
    private val transactionRunner: TransactionRunner,
    private val settingsRepository: SettingsRepository,
    private val documentsDirectory: File,
    private val stagingRoot: File,
    private val appVersion: String,
    private val databaseSchemaVersion: Int = BackupFormat.DATABASE_SCHEMA_VERSION,
    private val timeProvider: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BackupRepository {

    override suspend fun createBackup(target: BackupExportTarget): BackupResult =
        withContext(ioDispatcher) {
            val workDirectory = createWorkDirectory("export")
                ?: return@withContext BackupResult.Failure(BackupError.WRITE_FAILED)
            try {
                val snapshot = try {
                    readSnapshot()
                } catch (_: Exception) {
                    return@withContext BackupResult.Failure(BackupError.DATABASE_FAILURE)
                }
                val validationError = BackupValidator.validateSnapshot(snapshot)
                if (validationError != null) {
                    return@withContext BackupResult.Failure(validationError.toBackupError())
                }

                val pdfSources = try {
                    collectValidatedPdfs(snapshot)
                } catch (e: BackupFormatException) {
                    return@withContext BackupResult.Failure(e.error.toBackupError())
                } ?: return@withContext BackupResult.Failure(BackupError.CORRUPTED_PDF)

                val consistencyError = BackupValidator.validatePdfConsistency(
                    documents = snapshot.documents,
                    pdfFiles = pdfSources.map {
                        PdfFact(it.storedFileName, it.sha256, it.sizeBytes)
                    },
                )
                if (consistencyError != null) {
                    return@withContext BackupResult.Failure(consistencyError.toBackupError())
                }

                val payloadFile = File(workDirectory, "payload.bin")
                try {
                    FileOutputStream(payloadFile).use { output ->
                        BackupPayloadCodec.writePayload(snapshot, pdfSources, output)
                    }
                } catch (e: BackupFormatException) {
                    return@withContext BackupResult.Failure(e.error.toBackupError())
                } catch (_: IOException) {
                    return@withContext BackupResult.Failure(BackupError.WRITE_FAILED)
                }

                val output = try {
                    target.openOutputStream()
                } catch (_: Exception) {
                    null
                } ?: return@withContext BackupResult.Failure(BackupError.UNREADABLE_TARGET)

                val sizeBytes = try {
                    output.use { stream ->
                        BackupPayloadCodec.writeContainer(payloadFile, stream)
                    }
                } catch (e: BackupFormatException) {
                    return@withContext BackupResult.Failure(e.error.toBackupError())
                } catch (_: Exception) {
                    return@withContext BackupResult.Failure(BackupError.WRITE_FAILED)
                }

                val summary = buildSummary(snapshot, pdfSources.sumOf { it.sizeBytes })
                BackupResult.Success(summary = summary, sizeBytes = sizeBytes)
            } finally {
                deleteRecursively(workDirectory)
            }
        }

    override suspend fun prepareRestore(source: BackupImportSource): RestorePreparationResult =
        withContext(ioDispatcher) {
            val id = UUID.randomUUID().toString()
            val stageDirectory = File(stagingRoot, id)
            try {
                if (!stageDirectory.mkdirs()) {
                    return@withContext RestorePreparationResult.Rejected(
                        RestoreError.STORAGE_FAILURE,
                    )
                }
                val input = try {
                    source.openInputStream()
                } catch (_: Exception) {
                    null
                } ?: return@withContext rejectAndClean(
                    stageDirectory,
                    RestoreError.UNREADABLE_SOURCE,
                )

                val payloadFile = File(stageDirectory, PAYLOAD_FILE_NAME)
                try {
                    input.use { stream ->
                        BackupPayloadCodec.readContainer(stream, payloadFile)
                    }
                } catch (e: BackupFormatException) {
                    return@withContext rejectAndClean(stageDirectory, e.error)
                } catch (_: IOException) {
                    return@withContext rejectAndClean(
                        stageDirectory,
                        RestoreError.UNREADABLE_SOURCE,
                    )
                }

                val decoded = try {
                    BackupPayloadCodec.readPayload(payloadFile, pdfDirectory(stageDirectory))
                } catch (e: BackupFormatException) {
                    return@withContext rejectAndClean(stageDirectory, e.error)
                }

                val validationError = BackupValidator.validateSnapshot(decoded.snapshot)
                    ?: validateStagedPdfs(decoded)
                if (validationError != null) {
                    return@withContext rejectAndClean(stageDirectory, validationError)
                }

                val totalPdfBytes = decoded.pdfFiles.sumOf { it.sizeBytes }
                val summary = buildSummary(decoded.snapshot, totalPdfBytes)
                RestorePreparationResult.Ready(PreparedRestore(id = id, summary = summary))
            } catch (e: CancellationException) {
                deleteRecursively(stageDirectory)
                throw e
            } catch (_: Exception) {
                rejectAndClean(stageDirectory, RestoreError.STORAGE_FAILURE)
            }
        }

    override suspend fun applyRestore(preparedRestoreId: String): RestoreApplyResult =
        withContext(ioDispatcher) {
            val stageDirectory = resolveStagingDirectory(preparedRestoreId)
                ?: return@withContext RestoreApplyResult.Failure(RestoreError.NOT_PREPARED)
            if (!stageDirectory.isDirectory ||
                !File(stageDirectory, PAYLOAD_FILE_NAME).isFile
            ) {
                return@withContext RestoreApplyResult.Failure(RestoreError.NOT_PREPARED)
            }

            val appliedPdfDirectory = File(stageDirectory, "apply-pdfs")
            deleteRecursively(appliedPdfDirectory)
            val decoded = try {
                BackupPayloadCodec.readPayload(
                    File(stageDirectory, PAYLOAD_FILE_NAME),
                    appliedPdfDirectory,
                )
            } catch (e: BackupFormatException) {
                return@withContext RestoreApplyResult.Failure(e.error)
            } catch (_: Exception) {
                return@withContext RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
            }

            val validationError = BackupValidator.validateSnapshot(decoded.snapshot)
                ?: validateStagedPdfs(decoded)
            if (validationError != null) {
                return@withContext RestoreApplyResult.Failure(validationError)
            }
            val snapshot = decoded.snapshot

            val oldSnapshot = try {
                readSnapshot()
            } catch (_: Exception) {
                return@withContext RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
            }
            val oldSettings = try {
                settingsRepository.getSettings()
            } catch (_: Exception) {
                return@withContext RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
            }

            val documentsRoot = try {
                documentsDirectory.canonicalFile
            } catch (_: IOException) {
                return@withContext RestoreApplyResult.Failure(RestoreError.STORAGE_FAILURE)
            }
            val oldDocumentsBackup = File(stageDirectory, "old-documents")
            val hadOldDocuments = documentsDirectory.exists()
            var oldDocumentsMoved = false
            if (hadOldDocuments) {
                if (!documentsDirectory.isDirectory) {
                    return@withContext RestoreApplyResult.Failure(RestoreError.STORAGE_FAILURE)
                }
                deleteRecursively(oldDocumentsBackup)
                if (!documentsDirectory.renameTo(oldDocumentsBackup)) {
                    return@withContext RestoreApplyResult.Failure(RestoreError.STORAGE_FAILURE)
                }
                oldDocumentsMoved = true
            }

            fun restoreOldDocuments() {
                deleteRecursively(documentsDirectory)
                if (oldDocumentsMoved) {
                    if (documentsDirectory.exists()) {
                        deleteRecursively(documentsDirectory)
                    }
                    if (!oldDocumentsBackup.renameTo(documentsDirectory)) {
                        // Keep the backup directory intact if restoration fails.
                        return
                    }
                    oldDocumentsMoved = false
                }
            }

            try {
                if (!documentsDirectory.exists() && !documentsDirectory.mkdirs()) {
                    restoreOldDocuments()
                    return@withContext RestoreApplyResult.Failure(RestoreError.STORAGE_FAILURE)
                }
                val canonicalDocumentsRoot = try {
                    documentsDirectory.canonicalFile
                } catch (_: IOException) {
                    restoreOldDocuments()
                    return@withContext RestoreApplyResult.Failure(RestoreError.STORAGE_FAILURE)
                }
                if (canonicalDocumentsRoot != documentsRoot) {
                    restoreOldDocuments()
                    return@withContext RestoreApplyResult.Failure(RestoreError.PATH_TRAVERSAL)
                }

                try {
                    copyStagedPdfs(decoded.pdfFiles, canonicalDocumentsRoot)
                } catch (_: Exception) {
                    restoreOldDocuments()
                    return@withContext RestoreApplyResult.Failure(RestoreError.STORAGE_FAILURE)
                }

                try {
                    transactionRunner.run {
                        backupDao.replaceAll(
                            decks = snapshot.decks,
                            flashcards = snapshot.flashcards,
                            reviewStates = snapshot.reviewStates,
                            reviewEvents = snapshot.reviewEvents,
                            documents = snapshot.documents,
                            quizAttempts = snapshot.quizAttempts,
                            quizQuestions = snapshot.quizQuestions,
                        )
                    }
                } catch (e: CancellationException) {
                    withContext(NonCancellable) { restoreOldDocuments() }
                    throw e
                } catch (_: Exception) {
                    restoreOldDocuments()
                    return@withContext RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
                }

                val settingsFailed = try {
                    settingsRepository.replaceSettings(snapshot.settings)
                    false
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        rollbackAfterSettingsFailure(oldSnapshot, oldSettings)
                        restoreOldDocuments()
                    }
                    throw e
                } catch (_: Exception) {
                    true
                }
                if (settingsFailed) {
                    withContext(NonCancellable) {
                        rollbackAfterSettingsFailure(oldSnapshot, oldSettings)
                        restoreOldDocuments()
                    }
                    return@withContext RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
                }

                // Success: old documents and staging data can now be removed.
                val oldBackupPreserved = !oldDocumentsMoved && oldDocumentsBackup.exists()
                if (!oldBackupPreserved) {
                    deleteRecursively(oldDocumentsBackup)
                }
                val summary = buildSummary(snapshot, decoded.pdfFiles.sumOf { it.sizeBytes })
                if (oldBackupPreserved) {
                    // Never delete an old-data backup directory that failed to move back;
                    // only the temporary payload/apply directories are cleaned.
                    deleteRecursively(appliedPdfDirectory)
                } else {
                    deleteRecursively(stageDirectory)
                }
                RestoreApplyResult.Success(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                restoreOldDocuments()
                RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
            }
        }

    override suspend fun cancelRestore(preparedRestoreId: String) {
        withContext(ioDispatcher) {
            val directory = resolveStagingDirectory(preparedRestoreId) ?: return@withContext
            deleteRecursively(directory)
        }
    }

    private suspend fun rollbackAfterSettingsFailure(
        oldSnapshot: BackupSnapshot,
        oldSettings: com.berlin2100.recallkit.domain.model.AppSettings,
    ) {
        runCatching {
            transactionRunner.run {
                backupDao.replaceAll(
                    decks = oldSnapshot.decks,
                    flashcards = oldSnapshot.flashcards,
                    reviewStates = oldSnapshot.reviewStates,
                    reviewEvents = oldSnapshot.reviewEvents,
                    documents = oldSnapshot.documents,
                    quizAttempts = oldSnapshot.quizAttempts,
                    quizQuestions = oldSnapshot.quizQuestions,
                )
            }
        }
        runCatching { settingsRepository.replaceSettings(oldSettings) }
    }

    private fun copyStagedPdfs(
        pdfFiles: List<StagedPdfFile>,
        canonicalDocumentsRoot: File,
    ) {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        for (pdf in pdfFiles) {
            if (!BackupPayloadCodec.isSafeStoredFileName(pdf.storedFileName)) {
                throw IOException("Unsafe PDF file name")
            }
            val target = File(canonicalDocumentsRoot, pdf.storedFileName).canonicalFile
            if (target.parentFile != canonicalDocumentsRoot || target.name != pdf.storedFileName) {
                throw IOException("PDF path escapes managed directory")
            }
            if (target.exists()) {
                throw IOException("Duplicate PDF target")
            }
            FileInputStream(pdf.file).use { input ->
                FileOutputStream(target).use { output ->
                    var remaining = pdf.sizeBytes
                    while (remaining > 0L) {
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read < 0) throw IOException("Staged PDF truncated")
                        output.write(buffer, 0, read)
                        remaining -= read
                    }
                    output.flush()
                }
            }
        }
    }

    private fun validateStagedPdfs(decoded: DecodedBackup): RestoreError? {
        val consistency = BackupValidator.validatePdfConsistency(
            documents = decoded.snapshot.documents,
            pdfFiles = decoded.pdfFiles.map {
                PdfFact(it.storedFileName, it.sha256, it.sizeBytes)
            },
        )
        if (consistency != null) return consistency
        for (pdf in decoded.pdfFiles) {
            if (!pdf.file.isFile || pdf.file.length() != pdf.sizeBytes) {
                return RestoreError.PDF_HASH_MISMATCH
            }
        }
        return null
    }

    private fun collectValidatedPdfs(snapshot: BackupSnapshot): List<BackupPdfSource>? {
        val root = try {
            documentsDirectory.canonicalFile
        } catch (_: IOException) {
            return null
        }
        return snapshot.documents.map { document ->
            if (!BackupPayloadCodec.isSafeStoredFileName(document.storedFileName)) {
                throw BackupFormatException(RestoreError.PATH_TRAVERSAL, "Unsafe file name")
            }
            val file = File(root, document.storedFileName).canonicalFile
            if (file.parentFile != root || file.name != document.storedFileName) {
                throw BackupFormatException(RestoreError.PATH_TRAVERSAL, "File escapes directory")
            }
            if (!file.isFile || !file.canRead()) {
                throw BackupFormatException(RestoreError.MISSING_PDF, "Managed PDF is missing")
            }
            if (file.length() != document.fileSizeBytes) {
                throw BackupFormatException(RestoreError.PDF_HASH_MISMATCH, "PDF size mismatch")
            }
            val (sha256, hasSignature) = hashPdf(file)
            if (!hasSignature) {
                throw BackupFormatException(RestoreError.INVALID_PDF, "Invalid PDF signature")
            }
            if (sha256 != document.sha256) {
                throw BackupFormatException(RestoreError.PDF_HASH_MISMATCH, "PDF hash mismatch")
            }
            BackupPdfSource(
                storedFileName = document.storedFileName,
                sha256 = document.sha256,
                sizeBytes = document.fileSizeBytes,
                openStream = { FileInputStream(file) },
            )
        }
    }

    private fun hashPdf(file: File): Pair<String, Boolean> {
        val digest = MessageDigest.getInstance("SHA-256")
        val signature = "%PDF-".toByteArray(Charsets.US_ASCII)
        val header = ByteArray(signature.size)
        var headerRead = 0
        try {
            FileInputStream(file).use { input ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (headerRead < header.size) {
                        val copy = minOf(header.size - headerRead, read)
                        System.arraycopy(buffer, 0, header, headerRead, copy)
                        headerRead += copy
                    }
                    digest.update(buffer, 0, read)
                }
            }
        } catch (_: IOException) {
            throw BackupFormatException(
                RestoreError.MISSING_PDF,
                "Managed PDF is unreadable",
            )
        }
        val hex = buildString(64) {
            for (byte in digest.digest()) {
                val value = byte.toInt() and 0xFF
                append(HEX_DIGITS[value ushr 4])
                append(HEX_DIGITS[value and 0x0F])
            }
        }
        return hex to (headerRead == signature.size && header.contentEquals(signature))
    }

    private suspend fun readSnapshot(): BackupSnapshot =
        BackupSnapshot(
            databaseSchemaVersion = databaseSchemaVersion,
            createdAt = timeProvider().coerceAtLeast(1L),
            appVersion = appVersion.ifBlank { "unknown" },
            settings = settingsRepository.getSettings(),
            decks = backupDao.getAllDecks(),
            flashcards = backupDao.getAllFlashcards(),
            reviewStates = backupDao.getAllReviewStates(),
            reviewEvents = backupDao.getAllReviewEvents(),
            documents = backupDao.getAllDocuments(),
            quizAttempts = backupDao.getAllQuizAttempts(),
            quizQuestions = backupDao.getAllQuizQuestions(),
        )

    private fun buildSummary(snapshot: BackupSnapshot, totalPdfBytes: Long): BackupSummary =
        BackupSummary(
            createdAt = snapshot.createdAt,
            appVersion = snapshot.appVersion,
            databaseSchemaVersion = snapshot.databaseSchemaVersion,
            deckCount = snapshot.decks.size,
            flashcardCount = snapshot.flashcards.size,
            reviewStateCount = snapshot.reviewStates.size,
            reviewEventCount = snapshot.reviewEvents.size,
            documentCount = snapshot.documents.size,
            quizAttemptCount = snapshot.quizAttempts.size,
            quizQuestionCount = snapshot.quizQuestions.size,
            totalPdfBytes = totalPdfBytes,
        )

    private fun createWorkDirectory(prefix: String): File? {
        return try {
            if (!stagingRoot.exists() && !stagingRoot.mkdirs() && !stagingRoot.isDirectory) {
                return null
            }
            val directory = File(stagingRoot, "$prefix-${UUID.randomUUID()}")
            if (directory.mkdirs()) directory else null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun resolveStagingDirectory(id: String): File? {
        if (!PREPARED_ID_REGEX.matches(id)) return null
        return try {
            val root = stagingRoot.canonicalFile
            val candidate = File(root, id).canonicalFile
            if (candidate.parentFile == root && candidate.name == id) candidate else null
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun pdfDirectory(stageDirectory: File): File = File(stageDirectory, "pdfs")

    private fun rejectAndClean(
        stageDirectory: File,
        error: RestoreError,
    ): RestorePreparationResult {
        deleteRecursively(stageDirectory)
        return RestorePreparationResult.Rejected(error)
    }

    private fun deleteRecursively(file: File) {
        try {
            if (!file.exists()) return
            if (file.isDirectory) {
                file.listFiles()?.forEach { child -> deleteRecursively(child) }
            }
            file.delete()
        } catch (_: SecurityException) {
            // Best-effort cleanup; never touch files outside the managed directory.
        }
    }

    private fun RestoreError.toBackupError(): BackupError = when (this) {
        RestoreError.MISSING_PDF -> BackupError.MISSING_PDF
        RestoreError.INVALID_PDF, RestoreError.PDF_HASH_MISMATCH -> BackupError.CORRUPTED_PDF
        RestoreError.PATH_TRAVERSAL, RestoreError.INVALID_CONTENT,
        RestoreError.UNSUPPORTED_VERSION -> BackupError.METADATA_INVALID
        else -> BackupError.WRITE_FAILED
    }

    private companion object {
        const val PAYLOAD_FILE_NAME = "payload.bin"
        const val COPY_BUFFER_BYTES = 16 * 1024
        const val HEX_DIGITS = "0123456789abcdef"
        val PREPARED_ID_REGEX = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    }
}
