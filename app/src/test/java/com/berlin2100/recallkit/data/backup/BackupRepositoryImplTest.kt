package com.berlin2100.recallkit.data.backup

import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppThemeOption
import com.berlin2100.recallkit.domain.model.BackupError
import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupFormat
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.model.BackupResult
import com.berlin2100.recallkit.domain.model.RestoreApplyResult
import com.berlin2100.recallkit.domain.model.RestoreError
import com.berlin2100.recallkit.domain.model.RestorePreparationResult
import com.berlin2100.recallkit.testing.BackupFixtures
import com.berlin2100.recallkit.testing.FakeBackupDao
import com.berlin2100.recallkit.testing.FakeBackupData
import com.berlin2100.recallkit.testing.FakeBackupTransactionRunner
import com.berlin2100.recallkit.testing.FakeSettingsRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class BackupRepositoryImplTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var documentsDirectory: File
    private lateinit var stagingRoot: File
    private lateinit var dao: FakeBackupDao
    private lateinit var settings: FakeSettingsRepository
    private lateinit var transactions: FakeBackupTransactionRunner
    private lateinit var repository: BackupRepositoryImpl

    private val existingPdf = BackupFixtures.pdfBytes("existing")
    private val existingSettings = AppSettings(AppLanguage.ENGLISH, AppThemeOption.LIGHT)

    @Before
    fun setUp() {
        documentsDirectory = tempFolder.newFolder()
        stagingRoot = tempFolder.newFolder()
        dao = FakeBackupDao()
        settings = FakeSettingsRepository(existingSettings)
        transactions = FakeBackupTransactionRunner(dao)
        repository = BackupRepositoryImpl(
            backupDao = dao,
            transactionRunner = transactions,
            settingsRepository = settings,
            documentsDirectory = documentsDirectory,
            stagingRoot = stagingRoot,
            appVersion = "0.5.0",
            timeProvider = { 9_000L },
            ioDispatcher = mainDispatcherRule.dispatcher,
        )
    }

    private fun existingData(): FakeBackupData =
        BackupFixtures.sampleData(pdf = existingPdf, storedFileName = "document-old.pdf")
            .let { base ->
                base.copy(
                    decks = base.decks.map { it.copy(title = "Old Deck", description = "Keep me") },
                    flashcards = base.flashcards.map { it.copy(question = "Old question") },
                    reviewEvents = base.reviewEvents.map { it.copy(id = 21L) },
                    documents = base.documents.map {
                        it.copy(id = 31L, title = "Old Document")
                    },
                    quizAttempts = base.quizAttempts.map { it.copy(id = 41L) },
                    quizQuestions = base.quizQuestions.map {
                        it.copy(id = 51L, attemptId = 41L, questionText = "Old quiz question")
                    },
                )
            }

    private fun newData(pdf: ByteArray = BackupFixtures.pdfBytes("new")): FakeBackupData =
        BackupFixtures.sampleData(pdf = pdf, storedFileName = "document-new.pdf")

    private fun writeDocuments(data: FakeBackupData, pdf: ByteArray) {
        documentsDirectory.mkdirs()
        data.documents.forEach { document ->
            File(documentsDirectory, document.storedFileName).writeBytes(pdf)
        }
    }

    private fun seedCurrent(data: FakeBackupData, pdf: ByteArray) {
        dao.seed(data)
        writeDocuments(data, pdf)
    }

    private fun documentNames(): List<String> =
        documentsDirectory.listFiles()?.map { it.name }?.sorted().orEmpty()

    private fun stagingEntries(): List<File> = stagingRoot.listFiles()?.toList().orEmpty()

    private fun BackupSnapshot.sourceList(pdf: ByteArray): List<BackupPdfSource> =
        documents.map { document ->
            BackupPdfSource(
                storedFileName = document.storedFileName,
                sha256 = document.sha256,
                sizeBytes = document.fileSizeBytes,
                openStream = { ByteArrayInputStream(pdf) },
            )
        }

    private fun snapshotFrom(
        data: FakeBackupData,
        schemaVersion: Int = BackupFormat.DATABASE_SCHEMA_VERSION,
        createdAt: Long = 9_000L,
        appVersion: String = "0.5.0",
        settings: AppSettings = BackupFixtures.sampleSettings(),
    ): BackupSnapshot = BackupSnapshot(
        databaseSchemaVersion = schemaVersion,
        createdAt = createdAt,
        appVersion = appVersion,
        settings = settings,
        decks = data.decks,
        flashcards = data.flashcards,
        reviewStates = data.reviewStates,
        reviewEvents = data.reviewEvents,
        documents = data.documents,
        quizAttempts = data.quizAttempts,
        quizQuestions = data.quizQuestions,
    )

    private fun encodeBackup(
        snapshot: BackupSnapshot,
        sources: List<BackupPdfSource>,
    ): ByteArray {
        val payload = File(tempFolder.newFolder(), "manual-payload.bin")
        FileOutputStream(payload).use { output ->
            BackupPayloadCodec.writePayload(snapshot, sources, output)
        }
        val container = ByteArrayOutputStream()
        BackupPayloadCodec.writeContainer(payload, container)
        return container.toByteArray()
    }

    private suspend fun produceBackup(
        data: FakeBackupData,
        pdf: ByteArray,
        settingsToStore: AppSettings = BackupFixtures.sampleSettings(),
    ): ByteArray {
        val sourceDocs = tempFolder.newFolder()
        val sourceStage = tempFolder.newFolder()
        data.documents.forEach { document ->
            File(sourceDocs, document.storedFileName).writeBytes(pdf)
        }
        val sourceDao = FakeBackupDao().apply { seed(data) }
        val sourceSettings = FakeSettingsRepository(settingsToStore)
        val sourceRepository = BackupRepositoryImpl(
            backupDao = sourceDao,
            transactionRunner = FakeBackupTransactionRunner(sourceDao),
            settingsRepository = sourceSettings,
            documentsDirectory = sourceDocs,
            stagingRoot = sourceStage,
            appVersion = "0.5.0",
            timeProvider = { 9_000L },
            ioDispatcher = mainDispatcherRule.dispatcher,
        )
        val output = ByteArrayOutputStream()
        val result = sourceRepository.createBackup(
            BackupExportTarget("source.rkbak") { output },
        )
        assertTrue(result is BackupResult.Success)
        return output.toByteArray()
    }

    private fun importSource(bytes: ByteArray): BackupImportSource =
        BackupImportSource("backup.rkbak") { ByteArrayInputStream(bytes) }

    private fun assertRejectedWithoutChanges(
        result: RestorePreparationResult,
        expected: RestoreError,
        oldData: FakeBackupData,
    ) {
        assertTrue(result is RestorePreparationResult.Rejected)
        assertEquals(expected, (result as RestorePreparationResult.Rejected).error)
        assertEquals(oldData, dao.data)
        assertEquals(existingSettings, settings.settingsFlow.value)
        assertEquals(listOf("document-old.pdf"), documentNames())
        assertTrue(stagingEntries().isEmpty())
    }

    // ---- Export ----

    @Test
    fun createBackupWritesAllDataSettingsPdfsAndSummary() = runTest(mainDispatcherRule.dispatcher) {
        val pdf = BackupFixtures.pdfBytes("export")
        val data = newData(pdf)
        seedCurrent(data, pdf)
        settings.settingsFlow.value = BackupFixtures.sampleSettings()
        val output = ByteArrayOutputStream()

        val result = repository.createBackup(BackupExportTarget("backup.rkbak") { output })

        assertTrue(result is BackupResult.Success)
        val success = result as BackupResult.Success
        assertEquals(output.size().toLong(), success.sizeBytes)
        assertEquals(9_000L, success.summary.createdAt)
        assertEquals("0.5.0", success.summary.appVersion)
        assertEquals(4, success.summary.databaseSchemaVersion)
        assertEquals(1, success.summary.deckCount)
        assertEquals(1, success.summary.flashcardCount)
        assertEquals(1, success.summary.reviewStateCount)
        assertEquals(1, success.summary.reviewEventCount)
        assertEquals(1, success.summary.documentCount)
        assertEquals(1, success.summary.quizAttemptCount)
        assertEquals(1, success.summary.quizQuestionCount)
        assertEquals(pdf.size.toLong(), success.summary.totalPdfBytes)
        assertTrue(stagingEntries().isEmpty())

        val payload = File(tempFolder.newFolder(), "payload.bin")
        BackupPayloadCodec.readContainer(ByteArrayInputStream(output.toByteArray()), payload)
        val decoded = BackupPayloadCodec.readPayload(
            payload,
            File(tempFolder.newFolder(), "pdfs"),
        )
        assertEquals(BackupFixtures.sampleSettings(), decoded.snapshot.settings)
        assertEquals(data.decks, decoded.snapshot.decks)
        assertEquals(data.flashcards, decoded.snapshot.flashcards)
        assertEquals(data.reviewStates, decoded.snapshot.reviewStates)
        assertEquals(data.reviewEvents, decoded.snapshot.reviewEvents)
        assertEquals(data.documents, decoded.snapshot.documents)
        assertEquals(data.quizAttempts, decoded.snapshot.quizAttempts)
        assertEquals(data.quizQuestions, decoded.snapshot.quizQuestions)
        assertEquals(pdf.toList(), decoded.pdfFiles.single().file.readBytes().toList())
    }

    @Test
    fun createBackupFailsSafelyWhenTargetCannotOpenOrReturnsNull() = runTest(mainDispatcherRule.dispatcher) {
        val pdf = BackupFixtures.pdfBytes()
        seedCurrent(newData(pdf), pdf)

        val thrown = repository.createBackup(
            BackupExportTarget("a.rkbak") { throw IOException("denied") },
        )
        assertTrue(thrown is BackupResult.Failure)
        assertEquals(BackupError.UNREADABLE_TARGET, (thrown as BackupResult.Failure).error)

        val nullStream = repository.createBackup(BackupExportTarget("b.rkbak") { null })
        assertTrue(nullStream is BackupResult.Failure)
        assertEquals(BackupError.UNREADABLE_TARGET, (nullStream as BackupResult.Failure).error)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun createBackupFailsSafelyWhenTargetWriteFails() = runTest(mainDispatcherRule.dispatcher) {
        val pdf = BackupFixtures.pdfBytes()
        seedCurrent(newData(pdf), pdf)
        val failing = object : OutputStream() {
            override fun write(b: Int) {
                throw IOException("disk full")
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                throw IOException("disk full")
            }
        }

        val result = repository.createBackup(BackupExportTarget("a.rkbak") { failing })

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.WRITE_FAILED, (result as BackupResult.Failure).error)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun createBackupFailsSafelyWhenDatabaseReadFails() = runTest(mainDispatcherRule.dispatcher) {
        dao.seed(newData())
        dao.getAllFailure = IllegalStateException("db closed")

        val result = repository.createBackup(
            BackupExportTarget("a.rkbak") { ByteArrayOutputStream() },
        )

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.DATABASE_FAILURE, (result as BackupResult.Failure).error)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun createBackupFailsWhenPdfIsMissing() = runTest(mainDispatcherRule.dispatcher) {
        dao.seed(newData())
        // Deliberately do not write the managed PDF file.

        val result = repository.createBackup(
            BackupExportTarget("a.rkbak") { ByteArrayOutputStream() },
        )

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.MISSING_PDF, (result as BackupResult.Failure).error)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun createBackupFailsWhenPdfHashDoesNotMatch() = runTest(mainDispatcherRule.dispatcher) {
        val pdf = BackupFixtures.pdfBytes("hash")
        val tampered = pdf.copyOf().also {
            it[it.lastIndex] = (it.last().toInt() xor 0xFF).toByte()
        }
        seedCurrent(newData(pdf), tampered)

        val result = repository.createBackup(
            BackupExportTarget("a.rkbak") { ByteArrayOutputStream() },
        )

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.CORRUPTED_PDF, (result as BackupResult.Failure).error)
    }

    @Test
    fun createBackupFailsWhenPdfSignatureIsInvalid() = runTest(mainDispatcherRule.dispatcher) {
        val invalidPdf = "this is not a pdf document".toByteArray()
        seedCurrent(newData(invalidPdf), invalidPdf)

        val result = repository.createBackup(
            BackupExportTarget("a.rkbak") { ByteArrayOutputStream() },
        )

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.CORRUPTED_PDF, (result as BackupResult.Failure).error)
    }

    @Test
    fun createBackupRejectsUnsafeStoredFileName() = runTest(mainDispatcherRule.dispatcher) {
        val base = newData()
        val unsafe = base.copy(
            documents = base.documents.map { it.copy(storedFileName = "../escape.pdf") },
        )
        dao.seed(unsafe)

        val result = repository.createBackup(
            BackupExportTarget("a.rkbak") { ByteArrayOutputStream() },
        )

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.METADATA_INVALID, (result as BackupResult.Failure).error)
    }

    @Test
    fun createBackupRejectsInvalidMetadata() = runTest(mainDispatcherRule.dispatcher) {
        val base = newData()
        val invalid = base.copy(
            quizAttempts = base.quizAttempts.map {
                it.copy(totalQuestions = 2, correctCount = 1, incorrectCount = 0)
            },
        )
        dao.seed(invalid)

        val result = repository.createBackup(
            BackupExportTarget("a.rkbak") { ByteArrayOutputStream() },
        )

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.METADATA_INVALID, (result as BackupResult.Failure).error)
    }

    // ---- Restore validation ----

    @Test
    fun prepareRestoreValidatesAndStagesWithoutChangingExistingData() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val newPdf = BackupFixtures.pdfBytes("new")
        val data = newData(newPdf)
        val bytes = produceBackup(data, newPdf)

        val result = repository.prepareRestore(importSource(bytes))

        assertTrue(result is RestorePreparationResult.Ready)
        val prepared = (result as RestorePreparationResult.Ready).prepared
        assertEquals(9_000L, prepared.summary.createdAt)
        assertEquals("0.5.0", prepared.summary.appVersion)
        assertEquals(4, prepared.summary.databaseSchemaVersion)
        assertEquals(1, prepared.summary.deckCount)
        assertEquals(1, prepared.summary.flashcardCount)
        assertEquals(1, prepared.summary.reviewStateCount)
        assertEquals(1, prepared.summary.reviewEventCount)
        assertEquals(1, prepared.summary.documentCount)
        assertEquals(1, prepared.summary.quizAttemptCount)
        assertEquals(1, prepared.summary.quizQuestionCount)
        assertEquals(newPdf.size.toLong(), prepared.summary.totalPdfBytes)

        assertEquals(oldData, dao.data)
        assertEquals(existingSettings, settings.settingsFlow.value)
        assertEquals(listOf("document-old.pdf"), documentNames())
        assertEquals(0, transactions.transactionCount)
        assertEquals(0, dao.replaceCalls)
        val stageDir = File(stagingRoot, prepared.id)
        assertTrue(stageDir.isDirectory)
        assertTrue(File(stageDir, "payload.bin").isFile)

        repository.cancelRestore(prepared.id)

        assertFalse(stageDir.exists())
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun prepareRestoreRejectsUnreadableSourcesAndCleansStaging() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)

        val thrown = repository.prepareRestore(
            BackupImportSource("a.rkbak") { throw IOException("denied") },
        )
        assertRejectedWithoutChanges(thrown, RestoreError.UNREADABLE_SOURCE, oldData)

        val empty = repository.prepareRestore(BackupImportSource("a.rkbak") { null })
        assertRejectedWithoutChanges(empty, RestoreError.UNREADABLE_SOURCE, oldData)
    }

    @Test
    fun prepareRestoreRejectsInvalidFormatAndUnsupportedVersions() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val pdf = BackupFixtures.pdfBytes("format")
        val data = newData(pdf)
        val valid = produceBackup(data, pdf)

        val random = repository.prepareRestore(importSource("not a backup".toByteArray()))
        assertRejectedWithoutChanges(random, RestoreError.INVALID_FORMAT, oldData)

        val badMagic = valid.copyOf().also { it[0] = 'Z'.code.toByte() }
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(badMagic)),
            RestoreError.INVALID_FORMAT,
            oldData,
        )

        val futureVersion = valid.copyOf().also { it[7] = 9 }
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(futureVersion)),
            RestoreError.UNSUPPORTED_VERSION,
            oldData,
        )

        val truncatedHeader = valid.copyOf(12)
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(truncatedHeader)),
            RestoreError.INVALID_FORMAT,
            oldData,
        )
    }

    @Test
    fun prepareRestoreRejectsCorruptedArchiveAndHashMismatch() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val pdf = BackupFixtures.pdfBytes("corrupt")
        val data = newData(pdf)
        val valid = produceBackup(data, pdf)

        val truncated = valid.copyOf(valid.size - 4)
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(truncated)),
            RestoreError.CORRUPTED_ARCHIVE,
            oldData,
        )

        val corrupted = valid.copyOf().also {
            it[it.lastIndex] = (it.last().toInt() xor 0xFF).toByte()
        }
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(corrupted)),
            RestoreError.CORRUPTED_ARCHIVE,
            oldData,
        )

        val trailing = valid + byteArrayOf(1)
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(trailing)),
            RestoreError.CORRUPTED_ARCHIVE,
            oldData,
        )
    }

    @Test
    fun prepareRestoreRejectsUnsupportedSchemaAndInvalidContent() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val pdf = BackupFixtures.pdfBytes("schema")
        val data = newData(pdf)

        val unsupported = encodeBackup(
            snapshotFrom(data, schemaVersion = 3),
            snapshotFrom(data).sourceList(pdf),
        )
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(unsupported)),
            RestoreError.UNSUPPORTED_VERSION,
            oldData,
        )

        val orphanCardData = data.copy(
            flashcards = data.flashcards.map { it.copy(deckId = 999L) },
        )
        val invalidContent = encodeBackup(
            snapshotFrom(orphanCardData),
            snapshotFrom(orphanCardData).sourceList(pdf),
        )
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(invalidContent)),
            RestoreError.INVALID_CONTENT,
            oldData,
        )
    }

    @Test
    fun prepareRestoreRejectsMissingPdfPdfHashMismatchAndInvalidPdf() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val pdf = BackupFixtures.pdfBytes("pdf-check")
        val data = newData(pdf)
        val snapshot = snapshotFrom(data)

        val missingPdf = encodeBackup(snapshot, emptyList())
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(missingPdf)),
            RestoreError.MISSING_PDF,
            oldData,
        )

        val wrongHashSource = listOf(
            BackupPdfSource(
                storedFileName = data.documents.single().storedFileName,
                sha256 = "0".repeat(64),
                sizeBytes = pdf.size.toLong(),
                openStream = { ByteArrayInputStream(pdf) },
            ),
        )
        val badHash = encodeBackup(snapshot, wrongHashSource)
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(badHash)),
            RestoreError.PDF_HASH_MISMATCH,
            oldData,
        )

        val invalidBytes = "not a pdf file content".toByteArray()
        val invalidPdfData = newData(invalidBytes)
        val invalidPdf = encodeBackup(
            snapshotFrom(invalidPdfData),
            snapshotFrom(invalidPdfData).sourceList(invalidBytes),
        )
        assertRejectedWithoutChanges(
            repository.prepareRestore(importSource(invalidPdf)),
            RestoreError.INVALID_PDF,
            oldData,
        )
    }

    @Test
    fun prepareRestoreRejectsPathTraversalWithoutWritingOutsideStaging() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val pdf = BackupFixtures.pdfBytes("traversal")
        val base = newData(pdf)
        val malicious = base.copy(
            documents = base.documents.map { it.copy(storedFileName = "../escape.pdf") },
        )
        val snapshot = snapshotFrom(malicious)
        val source = listOf(
            BackupPdfSource(
                storedFileName = "../escape.pdf",
                sha256 = malicious.documents.single().sha256,
                sizeBytes = pdf.size.toLong(),
                openStream = { ByteArrayInputStream(pdf) },
            ),
        )
        val bytes = encodeBackup(snapshot, source)
        val escapeTarget = File(stagingRoot.parentFile, "escape.pdf")
        escapeTarget.delete()

        val result = repository.prepareRestore(importSource(bytes))

        assertTrue(result is RestorePreparationResult.Rejected)
        assertEquals(RestoreError.PATH_TRAVERSAL, (result as RestorePreparationResult.Rejected).error)
        assertFalse(escapeTarget.exists())
        assertFalse(File(stagingRoot, "escape.pdf").exists())
        assertEquals(oldData, dao.data)
        assertTrue(stagingEntries().isEmpty())
    }

    // ---- Restore apply, rollback, cancel ----

    @Test
    fun applyRestoreReplacesDatabaseSettingsAndDocumentsAfterConfirmation() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        File(documentsDirectory, "old-only.tmp").writeText("stale")
        val newPdf = BackupFixtures.pdfBytes("replace")
        val data = newData(newPdf)
        val newSettings = AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK)
        val bytes = produceBackup(data, newPdf, newSettings)
        val prepared = (repository.prepareRestore(importSource(bytes)) as RestorePreparationResult.Ready).prepared

        val result = repository.applyRestore(prepared.id)

        assertTrue(result is RestoreApplyResult.Success)
        assertEquals(prepared.summary, (result as RestoreApplyResult.Success).summary)
        assertEquals(data, dao.data)
        assertEquals(newSettings, settings.settingsFlow.value)
        assertEquals(listOf("document-new.pdf"), documentNames())
        assertEquals(
            newPdf.toList(),
            File(documentsDirectory, "document-new.pdf").readBytes().toList(),
        )
        assertEquals(1, transactions.transactionCount)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun applyRestoreRevalidatesStagedPayloadAndPreservesDataWhenTampered() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val newPdf = BackupFixtures.pdfBytes("tamper")
        val bytes = produceBackup(newData(newPdf), newPdf)
        val prepared = (repository.prepareRestore(importSource(bytes)) as RestorePreparationResult.Ready).prepared
        val payload = File(File(stagingRoot, prepared.id), "payload.bin")
        val content = payload.readBytes()
        content[content.lastIndex] = (content.last().toInt() xor 0xFF).toByte()
        payload.writeBytes(content)

        val result = repository.applyRestore(prepared.id)

        assertTrue(result is RestoreApplyResult.Failure)
        assertEquals(RestoreError.PDF_HASH_MISMATCH, (result as RestoreApplyResult.Failure).error)
        assertEquals(oldData, dao.data)
        assertEquals(existingSettings, settings.settingsFlow.value)
        assertEquals(listOf("document-old.pdf"), documentNames())
        assertEquals(0, transactions.transactionCount)
        repository.cancelRestore(prepared.id)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun applyRestoreRollsBackDocumentsAndDatabaseWhenTransactionFails() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val newPdf = BackupFixtures.pdfBytes("tx-failure")
        val bytes = produceBackup(newData(newPdf), newPdf)
        val prepared = (repository.prepareRestore(importSource(bytes)) as RestorePreparationResult.Ready).prepared
        dao.replaceFailure = IllegalStateException("constraint violation")

        val result = repository.applyRestore(prepared.id)

        assertTrue(result is RestoreApplyResult.Failure)
        assertEquals(RestoreError.APPLY_FAILED, (result as RestoreApplyResult.Failure).error)
        assertEquals(oldData, dao.data)
        assertEquals(existingSettings, settings.settingsFlow.value)
        assertEquals(listOf("document-old.pdf"), documentNames())
        assertEquals(existingPdf.toList(), File(documentsDirectory, "document-old.pdf").readBytes().toList())
        assertFalse(File(documentsDirectory, "document-new.pdf").exists())
        repository.cancelRestore(prepared.id)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun applyRestoreRollsBackDatabaseDocumentsAndSettingsWhenSettingsWriteFails() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val newPdf = BackupFixtures.pdfBytes("settings-failure")
        val bytes = produceBackup(newData(newPdf), newPdf)
        val prepared = (repository.prepareRestore(importSource(bytes)) as RestorePreparationResult.Ready).prepared
        settings.replaceFailuresRemaining = 1

        val result = repository.applyRestore(prepared.id)

        assertTrue(result is RestoreApplyResult.Failure)
        assertEquals(RestoreError.APPLY_FAILED, (result as RestoreApplyResult.Failure).error)
        assertEquals(oldData, dao.data)
        assertEquals(existingSettings, settings.settingsFlow.value)
        assertEquals(listOf("document-old.pdf"), documentNames())
        assertEquals(existingPdf.toList(), File(documentsDirectory, "document-old.pdf").readBytes().toList())
        assertFalse(File(documentsDirectory, "document-new.pdf").exists())
        assertEquals(2, transactions.transactionCount)
        assertEquals(2, settings.replaceCalls)
        repository.cancelRestore(prepared.id)
        assertTrue(stagingEntries().isEmpty())
    }

    @Test
    fun applyRestoreFailsWhenOldSnapshotOrSettingsCannotBeRead() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val newPdf = BackupFixtures.pdfBytes("read-failure")
        val bytes = produceBackup(newData(newPdf), newPdf)
        val prepared = (repository.prepareRestore(importSource(bytes)) as RestorePreparationResult.Ready).prepared
        settings.getFailure = IllegalStateException("settings unreadable")

        val result = repository.applyRestore(prepared.id)

        assertTrue(result is RestoreApplyResult.Failure)
        assertEquals(RestoreError.APPLY_FAILED, (result as RestoreApplyResult.Failure).error)
        assertEquals(oldData, dao.data)
        assertEquals(listOf("document-old.pdf"), documentNames())
        repository.cancelRestore(prepared.id)
    }

    @Test
    fun cancelRestoreRemovesStagingAndPreventsApply() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val newPdf = BackupFixtures.pdfBytes("cancel")
        val bytes = produceBackup(newData(newPdf), newPdf)
        val prepared = (repository.prepareRestore(importSource(bytes)) as RestorePreparationResult.Ready).prepared
        val stageDir = File(stagingRoot, prepared.id)
        assertTrue(stageDir.isDirectory)

        repository.cancelRestore(prepared.id)

        assertFalse(stageDir.exists())
        assertTrue(stagingEntries().isEmpty())
        assertEquals(oldData, dao.data)
        assertEquals(existingSettings, settings.settingsFlow.value)
        assertEquals(listOf("document-old.pdf"), documentNames())

        val applyResult = repository.applyRestore(prepared.id)
        assertTrue(applyResult is RestoreApplyResult.Failure)
        assertEquals(RestoreError.NOT_PREPARED, (applyResult as RestoreApplyResult.Failure).error)
        assertEquals(oldData, dao.data)
    }

    @Test
    fun applyRestoreRejectsUnknownAndTraversalIdsWithoutTouchingFiles() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val sentinel = File(tempFolder.root, "sentinel.txt").apply { writeText("keep") }
        val outsideDir = File(stagingRoot.parentFile, "outside").apply { mkdirs() }
        val outsideFile = File(outsideDir, "keep.txt").apply { writeText("keep") }

        val ids = listOf(
            "../../sentinel.txt",
            "../outside",
            "not-a-uuid",
            UUID.randomUUID().toString(),
        )
        ids.forEach { id ->
            val result = repository.applyRestore(id)
            assertTrue(result is RestoreApplyResult.Failure)
            assertEquals(RestoreError.NOT_PREPARED, (result as RestoreApplyResult.Failure).error)
            repository.cancelRestore(id)
        }

        assertTrue(sentinel.exists() && sentinel.readText() == "keep")
        assertTrue(outsideFile.exists() && outsideFile.readText() == "keep")
        assertEquals(oldData, dao.data)
        assertEquals(listOf("document-old.pdf"), documentNames())
    }

    @Test
    fun applyRestoreFailsWhenPreparedPayloadFileWasRemoved() = runTest(mainDispatcherRule.dispatcher) {
        val oldData = existingData()
        seedCurrent(oldData, existingPdf)
        val newPdf = BackupFixtures.pdfBytes("removed")
        val bytes = produceBackup(newData(newPdf), newPdf)
        val prepared = (repository.prepareRestore(importSource(bytes)) as RestorePreparationResult.Ready).prepared
        File(File(stagingRoot, prepared.id), "payload.bin").delete()

        val result = repository.applyRestore(prepared.id)

        assertTrue(result is RestoreApplyResult.Failure)
        assertEquals(RestoreError.NOT_PREPARED, (result as RestoreApplyResult.Failure).error)
        assertEquals(oldData, dao.data)
        assertEquals(listOf("document-old.pdf"), documentNames())
        repository.cancelRestore(prepared.id)
    }
}
