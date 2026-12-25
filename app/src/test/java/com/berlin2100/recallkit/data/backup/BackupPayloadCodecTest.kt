package com.berlin2100.recallkit.data.backup

import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.BackupFormat
import com.berlin2100.recallkit.domain.model.RestoreError
import com.berlin2100.recallkit.testing.BackupFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class BackupPayloadCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun snapshotFrom(
        data: com.berlin2100.recallkit.testing.FakeBackupData,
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

    private fun sourcesFrom(
        data: com.berlin2100.recallkit.testing.FakeBackupData,
        pdf: ByteArray,
    ): List<BackupPdfSource> = data.documents.map { document ->
        BackupPdfSource(
            storedFileName = document.storedFileName,
            sha256 = document.sha256,
            sizeBytes = document.fileSizeBytes,
            openStream = { ByteArrayInputStream(pdf) },
        )
    }

    private fun writePayloadFile(
        snapshot: BackupSnapshot,
        sources: List<BackupPdfSource>,
        payloadFile: File = File(tempFolder.newFolder(), "payload.bin"),
    ): File {
        FileOutputStream(payloadFile).use { output ->
            BackupPayloadCodec.writePayload(snapshot, sources, output)
        }
        return payloadFile
    }

    private fun writeContainerBytes(
        snapshot: BackupSnapshot,
        sources: List<BackupPdfSource>,
    ): ByteArray {
        val payload = writePayloadFile(snapshot, sources)
        val out = ByteArrayOutputStream()
        BackupPayloadCodec.writeContainer(payload, out)
        return out.toByteArray()
    }

    private fun readPayloadFromBytes(bytes: ByteArray): DecodedBackup {
        val payload = File(tempFolder.newFolder(), "read-payload.bin")
        BackupPayloadCodec.readContainer(ByteArrayInputStream(bytes), payload)
        return BackupPayloadCodec.readPayload(payload, File(tempFolder.newFolder(), "pdfs"))
    }

    private fun expectFormatError(expected: RestoreError, block: () -> Unit) {
        try {
            block()
            fail("Expected BackupFormatException with $expected")
        } catch (error: BackupFormatException) {
            assertEquals(expected, error.error)
        }
    }

    @Test
    fun roundTripPreservesAllTablesSettingsAndPdfBytes() {
        val pdf = BackupFixtures.pdfBytes("roundtrip")
        val data = BackupFixtures.sampleData(pdf = pdf)
        val snapshot = snapshotFrom(data)
        val sources = sourcesFrom(data, pdf)
        val bytes = writeContainerBytes(snapshot, sources)

        val header = DataInputStream(ByteArrayInputStream(bytes))
        val magic = ByteArray(4)
        header.readFully(magic)
        assertEquals("RKBK", String(magic, Charsets.US_ASCII))
        assertEquals(BackupFormat.CONTAINER_VERSION, header.readInt())
        val payloadLength = header.readLong()
        assertTrue(payloadLength > 0L)
        val expectedHash = ByteArray(32)
        header.readFully(expectedHash)
        assertTrue(expectedHash.any { it != 0.toByte() })
        assertEquals((bytes.size - 48).toLong(), payloadLength)

        val decoded = readPayloadFromBytes(bytes)

        assertEquals(4, decoded.snapshot.databaseSchemaVersion)
        assertEquals(9_000L, decoded.snapshot.createdAt)
        assertEquals("0.5.0", decoded.snapshot.appVersion)
        assertEquals(BackupFixtures.sampleSettings(), decoded.snapshot.settings)
        assertEquals(data.decks, decoded.snapshot.decks)
        assertEquals(data.flashcards, decoded.snapshot.flashcards)
        assertEquals(data.reviewStates, decoded.snapshot.reviewStates)
        assertEquals(data.reviewEvents, decoded.snapshot.reviewEvents)
        assertEquals(data.documents, decoded.snapshot.documents)
        assertEquals(data.quizAttempts, decoded.snapshot.quizAttempts)
        assertEquals(data.quizQuestions, decoded.snapshot.quizQuestions)
        assertEquals(1, decoded.pdfFiles.size)
        assertEquals("document-test.pdf", decoded.pdfFiles.single().storedFileName)
        assertEquals(snapshot.documents.single().sha256, decoded.pdfFiles.single().sha256)
        assertEquals(pdf.size.toLong(), decoded.pdfFiles.single().sizeBytes)
        assertEquals(pdf.toList(), decoded.pdfFiles.single().file.readBytes().toList())
    }

    @Test
    fun emptyBackupRoundTrips() {
        val snapshot = snapshotFrom(
            data = com.berlin2100.recallkit.testing.FakeBackupData(),
            appVersion = "0.5.0",
        )
        val bytes = writeContainerBytes(snapshot, emptyList())

        val decoded = readPayloadFromBytes(bytes)

        assertTrue(decoded.snapshot.decks.isEmpty())
        assertTrue(decoded.snapshot.flashcards.isEmpty())
        assertTrue(decoded.snapshot.documents.isEmpty())
        assertTrue(decoded.pdfFiles.isEmpty())
    }

    @Test
    fun legacyZeroContainerVersionIsRejectedAsUnsupported() {
        val pdf = BackupFixtures.pdfBytes()
        val data = BackupFixtures.sampleData(pdf = pdf)
        val bytes = writeContainerBytes(snapshotFrom(data), sourcesFrom(data, pdf))
        bytes[4] = 0
        bytes[5] = 0
        bytes[6] = 0
        bytes[7] = 0

        val target = File(tempFolder.newFolder(), "out.bin")
        expectFormatError(RestoreError.UNSUPPORTED_VERSION) {
            BackupPayloadCodec.readContainer(ByteArrayInputStream(bytes), target)
        }
        assertFalse(target.exists())
    }

    @Test
    fun futureContainerVersionIsRejectedAsUnsupported() {
        val pdf = BackupFixtures.pdfBytes()
        val data = BackupFixtures.sampleData(pdf = pdf)
        val bytes = writeContainerBytes(snapshotFrom(data), sourcesFrom(data, pdf))
        bytes[7] = 99

        expectFormatError(RestoreError.UNSUPPORTED_VERSION) {
            BackupPayloadCodec.readContainer(
                ByteArrayInputStream(bytes),
                File(tempFolder.newFolder(), "out.bin"),
            )
        }
    }

    @Test
    fun unsupportedSchemaVersionIsRejected() {
        val payload = writePayloadFile(
            snapshotFrom(com.berlin2100.recallkit.testing.FakeBackupData(), schemaVersion = 3),
            emptyList(),
        )
        expectFormatError(RestoreError.UNSUPPORTED_VERSION) {
            BackupPayloadCodec.readPayload(payload, File(tempFolder.newFolder(), "pdfs"))
        }
    }

    @Test
    fun invalidMagicIsRejected() {
        val pdf = BackupFixtures.pdfBytes()
        val data = BackupFixtures.sampleData(pdf = pdf)
        val bytes = writeContainerBytes(snapshotFrom(data), sourcesFrom(data, pdf))
        bytes[0] = 'X'.code.toByte()

        expectFormatError(RestoreError.INVALID_FORMAT) {
            BackupPayloadCodec.readContainer(
                ByteArrayInputStream(bytes),
                File(tempFolder.newFolder(), "out.bin"),
            )
        }
    }

    @Test
    fun truncatedHeaderIsRejectedAsInvalidFormat() {
        expectFormatError(RestoreError.INVALID_FORMAT) {
            BackupPayloadCodec.readContainer(
                ByteArrayInputStream("RK".toByteArray()),
                File(tempFolder.newFolder(), "out.bin"),
            )
        }
    }

    @Test
    fun truncatedPayloadIsRejectedAndStagedPayloadIsDeleted() {
        val pdf = BackupFixtures.pdfBytes()
        val data = BackupFixtures.sampleData(pdf = pdf)
        val bytes = writeContainerBytes(snapshotFrom(data), sourcesFrom(data, pdf))
        val truncated = bytes.copyOf(bytes.size - 5)
        val target = File(tempFolder.newFolder(), "out.bin")

        expectFormatError(RestoreError.CORRUPTED_ARCHIVE) {
            BackupPayloadCodec.readContainer(ByteArrayInputStream(truncated), target)
        }
        assertFalse(target.exists())
    }

    @Test
    fun corruptedPayloadHashIsRejectedAndStagedPayloadIsDeleted() {
        val pdf = BackupFixtures.pdfBytes()
        val data = BackupFixtures.sampleData(pdf = pdf)
        val bytes = writeContainerBytes(snapshotFrom(data), sourcesFrom(data, pdf))
        bytes[bytes.size - 1] = (bytes.last().toInt() xor 0x01).toByte()
        val target = File(tempFolder.newFolder(), "out.bin")

        expectFormatError(RestoreError.CORRUPTED_ARCHIVE) {
            BackupPayloadCodec.readContainer(ByteArrayInputStream(bytes), target)
        }
        assertFalse(target.exists())
    }

    @Test
    fun trailingContainerBytesAreRejected() {
        val pdf = BackupFixtures.pdfBytes()
        val data = BackupFixtures.sampleData(pdf = pdf)
        val bytes = writeContainerBytes(snapshotFrom(data), sourcesFrom(data, pdf)) + byteArrayOf(7)
        val target = File(tempFolder.newFolder(), "out.bin")

        expectFormatError(RestoreError.CORRUPTED_ARCHIVE) {
            BackupPayloadCodec.readContainer(ByteArrayInputStream(bytes), target)
        }
        assertFalse(target.exists())
    }

    @Test
    fun oversizedPayloadLengthIsRejected() {
        val out = ByteArrayOutputStream()
        val header = DataOutputStream(out)
        header.writeBytes("RKBK")
        header.writeInt(BackupFormat.CONTAINER_VERSION)
        header.writeLong(BackupFormat.MAX_PAYLOAD_BYTES + 1L)
        header.write(ByteArray(32))
        header.flush()

        expectFormatError(RestoreError.INVALID_FORMAT) {
            BackupPayloadCodec.readContainer(
                ByteArrayInputStream(out.toByteArray()),
                File(tempFolder.newFolder(), "out.bin"),
            )
        }
    }

    @Test
    fun payloadWithValidContainerHashButTruncatedContentIsRejected() {
        val pdf = BackupFixtures.pdfBytes()
        val data = BackupFixtures.sampleData(pdf = pdf)
        val payload = writePayloadFile(snapshotFrom(data), sourcesFrom(data, pdf))
        val payloadBytes = payload.readBytes()
        val cutPayload = File(tempFolder.newFolder(), "cut.bin")
        cutPayload.writeBytes(payloadBytes.copyOf(payloadBytes.size / 2))
        val container = ByteArrayOutputStream()
        BackupPayloadCodec.writeContainer(cutPayload, container)

        val payloadTarget = File(tempFolder.newFolder(), "staged.bin")
        BackupPayloadCodec.readContainer(ByteArrayInputStream(container.toByteArray()), payloadTarget)
        expectFormatError(RestoreError.INVALID_FORMAT) {
            BackupPayloadCodec.readPayload(payloadTarget, File(tempFolder.newFolder(), "pdfs"))
        }
    }

    @Test
    fun trailingPayloadBytesAreRejected() {
        val payload = writePayloadFile(
            snapshotFrom(com.berlin2100.recallkit.testing.FakeBackupData()),
            emptyList(),
        )
        val extended = File(tempFolder.newFolder(), "extended.bin")
        extended.writeBytes(payload.readBytes() + byteArrayOf(1))
        val container = ByteArrayOutputStream()
        BackupPayloadCodec.writeContainer(extended, container)
        val payloadTarget = File(tempFolder.newFolder(), "staged.bin")
        BackupPayloadCodec.readContainer(ByteArrayInputStream(container.toByteArray()), payloadTarget)

        expectFormatError(RestoreError.CORRUPTED_ARCHIVE) {
            BackupPayloadCodec.readPayload(payloadTarget, File(tempFolder.newFolder(), "pdfs"))
        }
    }

    @Test
    fun pathTraversalPdfNameIsRejectedWithoutWritingOutsideStaging() {
        val pdf = BackupFixtures.pdfBytes("traversal")
        val data = BackupFixtures.sampleData(pdf = pdf, storedFileName = "../escape.pdf")
        val snapshot = snapshotFrom(data)
        val sources = sourcesFrom(data, pdf)
        val bytes = writeContainerBytes(snapshot, sources)
        val outputParent = tempFolder.newFolder()
        val pdfOutput = File(outputParent, "pdfs")

        val payloadTarget = File(tempFolder.newFolder(), "staged.bin")
        BackupPayloadCodec.readContainer(ByteArrayInputStream(bytes), payloadTarget)
        expectFormatError(RestoreError.PATH_TRAVERSAL) {
            BackupPayloadCodec.readPayload(payloadTarget, pdfOutput)
        }
        assertFalse(File(outputParent, "escape.pdf").exists())
        assertFalse(File(pdfOutput, "escape.pdf").exists())
    }

    @Test
    fun declaredPdfHashMismatchIsRejected() {
        val pdf = BackupFixtures.pdfBytes("hash")
        val data = BackupFixtures.sampleData(pdf = pdf)
        val snapshot = snapshotFrom(data)
        val wrongHash = "0".repeat(64)
        val sources = listOf(
            BackupPdfSource(
                storedFileName = data.documents.single().storedFileName,
                sha256 = wrongHash,
                sizeBytes = pdf.size.toLong(),
                openStream = { ByteArrayInputStream(pdf) },
            ),
        )
        val bytes = writeContainerBytes(snapshot, sources)

        expectFormatError(RestoreError.PDF_HASH_MISMATCH) {
            readPayloadFromBytes(bytes)
        }
    }

    @Test
    fun nonPdfSignatureIsRejected() {
        val fakePdf = "not a pdf at all".toByteArray()
        val data = BackupFixtures.sampleData(pdf = fakePdf)
        val bytes = writeContainerBytes(snapshotFrom(data), sourcesFrom(data, fakePdf))

        expectFormatError(RestoreError.INVALID_PDF) {
            readPayloadFromBytes(bytes)
        }
    }

    @Test
    fun malformedNegativeRecordCountIsRejected() {
        val payload = File(tempFolder.newFolder(), "bad-count.bin")
        DataOutputStream(FileOutputStream(payload)).use { out ->
            out.writeInt(BackupFormat.DATABASE_SCHEMA_VERSION)
            out.writeLong(9_000L)
            writeString(out, "0.5.0")
            writeString(out, "en")
            writeString(out, "system")
            out.writeInt(-1)
        }
        expectFormatError(RestoreError.INVALID_FORMAT) {
            BackupPayloadCodec.readPayload(payload, File(tempFolder.newFolder(), "pdfs"))
        }
    }

    @Test
    fun oversizedStringLengthIsRejected() {
        val payload = File(tempFolder.newFolder(), "bad-string.bin")
        DataOutputStream(FileOutputStream(payload)).use { out ->
            out.writeInt(BackupFormat.DATABASE_SCHEMA_VERSION)
            out.writeLong(9_000L)
            out.writeInt(BackupFormat.MAX_STRING_BYTES + 1)
        }
        expectFormatError(RestoreError.INVALID_FORMAT) {
            BackupPayloadCodec.readPayload(payload, File(tempFolder.newFolder(), "pdfs"))
        }
    }

    @Test
    fun unknownStoredLanguageOrThemeCodeIsRejected() {
        val badLanguagePayload = File(tempFolder.newFolder(), "bad-language.bin")
        DataOutputStream(FileOutputStream(badLanguagePayload)).use { out ->
            out.writeInt(BackupFormat.DATABASE_SCHEMA_VERSION)
            out.writeLong(9_000L)
            writeString(out, "0.5.0")
            writeString(out, "xx")
            writeString(out, "system")
        }
        expectFormatError(RestoreError.INVALID_CONTENT) {
            BackupPayloadCodec.readPayload(
                badLanguagePayload,
                File(tempFolder.newFolder(), "pdfs"),
            )
        }

        val badThemePayload = File(tempFolder.newFolder(), "bad-theme.bin")
        DataOutputStream(FileOutputStream(badThemePayload)).use { out ->
            out.writeInt(BackupFormat.DATABASE_SCHEMA_VERSION)
            out.writeLong(9_000L)
            writeString(out, "0.5.0")
            writeString(out, "fa")
            writeString(out, "neon")
        }
        expectFormatError(RestoreError.INVALID_CONTENT) {
            BackupPayloadCodec.readPayload(
                badThemePayload,
                File(tempFolder.newFolder(), "pdfs"),
            )
        }
    }

    @Test
    fun safeStoredFileNameValidationRejectsTraversalAndSeparators() {
        assertTrue(BackupPayloadCodec.isSafeStoredFileName("document-123.pdf"))
        assertFalse(BackupPayloadCodec.isSafeStoredFileName(""))
        assertFalse(BackupPayloadCodec.isSafeStoredFileName("."))
        assertFalse(BackupPayloadCodec.isSafeStoredFileName(".."))
        assertFalse(BackupPayloadCodec.isSafeStoredFileName("../escape.pdf"))
        assertFalse(BackupPayloadCodec.isSafeStoredFileName("a/b.pdf"))
        assertFalse(BackupPayloadCodec.isSafeStoredFileName("a\\b.pdf"))
        assertFalse(BackupPayloadCodec.isSafeStoredFileName("bad\u0000.pdf"))
    }

    @Test
    fun writePayloadFailsSafelyWhenPdfSourceCannotOpen() {
        val data = BackupFixtures.sampleData()
        val snapshot = snapshotFrom(data)
        val source = BackupPdfSource(
            storedFileName = data.documents.single().storedFileName,
            sha256 = data.documents.single().sha256,
            sizeBytes = data.documents.single().fileSizeBytes,
            openStream = { throw java.io.IOException("gone") },
        )
        val payloadFile = File(tempFolder.newFolder(), "payload.bin")
        expectFormatError(RestoreError.STORAGE_FAILURE) {
            FileOutputStream(payloadFile).use { output ->
                BackupPayloadCodec.writePayload(snapshot, listOf(source), output)
            }
        }
    }

    @Test
    fun writePayloadFailsWhenPdfStreamIsShorterThanDeclaredSize() {
        val data = BackupFixtures.sampleData()
        val snapshot = snapshotFrom(data)
        val source = BackupPdfSource(
            storedFileName = data.documents.single().storedFileName,
            sha256 = data.documents.single().sha256,
            sizeBytes = data.documents.single().fileSizeBytes,
            openStream = { ByteArrayInputStream(ByteArray(2)) },
        )
        val payloadFile = File(tempFolder.newFolder(), "payload.bin")
        expectFormatError(RestoreError.INVALID_PDF) {
            FileOutputStream(payloadFile).use { output ->
                BackupPayloadCodec.writePayload(snapshot, listOf(source), output)
            }
        }
    }

    @Test
    fun containerWrittenFromPayloadFileCanBeReadFromFileStream() {
        val pdf = BackupFixtures.pdfBytes("file")
        val data = BackupFixtures.sampleData(pdf = pdf)
        val payload = writePayloadFile(snapshotFrom(data), sourcesFrom(data, pdf))
        val backup = File(tempFolder.newFolder(), "backup.rkbak")
        FileOutputStream(backup).use { BackupPayloadCodec.writeContainer(payload, it) }

        val staged = File(tempFolder.newFolder(), "staged.bin")
        FileInputStream(backup).use { BackupPayloadCodec.readContainer(it, staged) }
        val decoded = BackupPayloadCodec.readPayload(staged, File(tempFolder.newFolder(), "pdfs"))

        assertEquals(pdf.toList(), decoded.pdfFiles.single().file.readBytes().toList())
        assertNull(BackupValidator.validateSnapshot(decoded.snapshot))
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        out.writeInt(bytes.size)
        out.write(bytes)
    }
}
