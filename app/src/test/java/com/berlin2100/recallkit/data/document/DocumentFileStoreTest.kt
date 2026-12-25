package com.berlin2100.recallkit.data.document

import com.berlin2100.recallkit.domain.model.MAX_DOCUMENT_SIZE_BYTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

class DocumentFileStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun makeStore(root: File): ManagedDocumentFileStore =
        ManagedDocumentFileStore(root, MAX_DOCUMENT_SIZE_BYTES)

    private fun pdfStream(content: ByteArray = "%PDF-1.4\ncontent".toByteArray()): () -> InputStream? = {
        ByteArrayInputStream(content)
    }

    private fun sha256(input: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(input).joinToString("") { "%02x".format(it) }

    @Test
    fun storeValidPdfReturnsStoredResult() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)
        val content = "%PDF-1.4\n% test PDF".toByteArray()

        val result = store.store(pdfStream(content))

        assertTrue(result is DocumentStoreResult.Stored)
        val stored = result as DocumentStoreResult.Stored
        assertNotNull(stored.storedFileName)
        assertEquals(sha256(content), stored.sha256)
        assertEquals(content.size.toLong(), stored.sizeBytes)
        val file = File(root, stored.storedFileName)
        assertTrue(file.exists() && file.isFile)
    }

    @Test
    fun storeEmptyFileReturnsEmptyRejection() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)

        val result = store.store(pdfStream(ByteArray(0)))

        assertTrue(result is DocumentStoreResult.Rejected)
        assertEquals(DocumentStoreRejection.EMPTY, (result as DocumentStoreResult.Rejected).reason)
    }

    @Test
    fun storeInvalidPdfSignatureReturnsInvalidRejection() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)

        val result = store.store(pdfStream("not a pdf".toByteArray()))

        assertTrue(result is DocumentStoreResult.Rejected)
        assertEquals(DocumentStoreRejection.INVALID_PDF, (result as DocumentStoreResult.Rejected).reason)
    }

    @Test
    fun storeExceedingMaxSizeReturnsTooLargeRejection() {
        val smallLimit = 64L
        val root = tempFolder.newFolder()
        val store = ManagedDocumentFileStore(root, smallLimit)
        val content = "%PDF-1.4\n" + "x".repeat(100)

        val result = store.store(pdfStream(content.toByteArray()))

        assertTrue(result is DocumentStoreResult.Rejected)
        assertEquals(DocumentStoreRejection.TOO_LARGE, (result as DocumentStoreResult.Rejected).reason)
    }

    @Test
    fun storeDuplicateContentProducesSameSha256() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)
        val content = "%PDF-1.4\nidentical content".toByteArray()

        val result1 = store.store(pdfStream(content))
        val result2 = store.store(pdfStream(content))

        assertTrue(result1 is DocumentStoreResult.Stored && result2 is DocumentStoreResult.Stored)
        assertEquals((result1 as DocumentStoreResult.Stored).sha256, (result2 as DocumentStoreResult.Stored).sha256)
        // File names differ (UUID-based) but hash is identical
        assertEquals((result1 as DocumentStoreResult.Stored).sha256, sha256(content))
    }

    @Test
    fun deleteExistingFileReturnsTrue() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)
        val content = "%PDF-1.4\nto delete".toByteArray()
        val stored = store.store(pdfStream(content)) as DocumentStoreResult.Stored

        val deleted = store.delete(stored.storedFileName)

        assertTrue(deleted)
        assertFalse(File(root, stored.storedFileName).exists())
    }

    @Test
    fun deleteMissingFileIsIdempotentAndReturnsTrue() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)

        val deleted = store.delete("document-nonexistent.pdf")

        assertTrue(deleted)
    }

    @Test
    fun deleteRejectsUnsafeNames() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)
        val outside = File(tempFolder.root, "outside.pdf").apply { writeText("%PDF-1.4") }

        assertFalse(store.delete("../outside.pdf"))
        assertTrue(outside.exists())
    }

    @Test
    fun resolveExistingFileReturnsFile() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)
        val content = "%PDF-1.4\nresolve test".toByteArray()
        val stored = store.store(pdfStream(content)) as DocumentStoreResult.Stored

        val file = store.resolve(stored.storedFileName)

        assertNotNull(file)
        assertTrue(file!!.exists() && file!!.isFile)
        assertEquals(stored.storedFileName, file!!.name)
    }

    @Test
    fun resolveMissingFileReturnsContainedPathThatDoesNotExist() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)

        val file = store.resolve("missing.pdf")

        assertNotNull(file)
        assertEquals("missing.pdf", file!!.name)
        assertFalse(file.exists())
    }

    @Test
    fun resolveRejectsUnsafeNames() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)

        assertNull(store.resolve("../escape.pdf"))
        assertNull(store.resolve("sub/escape.pdf"))
        assertNull(store.resolve(""))
        assertNull(store.resolve("."))
        assertNull(store.resolve(".."))
    }

    @Test
    fun storeStreamsIncrementally() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)
        val largeContent = "%PDF-1.4\n" + "x".repeat(50 * 1024)

        val result = store.store(pdfStream(largeContent.toByteArray()))

        assertTrue(result is DocumentStoreResult.Stored)
        assertEquals(largeContent.toByteArray().size.toLong(), (result as DocumentStoreResult.Stored).sizeBytes)
    }

    @Test
    fun storeCleansTempFileOnFailure() {
        val root = tempFolder.newFolder()
        val store = makeStore(root)
        // Simulate a failure by providing an invalid stream (empty)
        store.store(pdfStream(ByteArray(0)))

        val tempFiles = root.listFiles { _, name -> name.startsWith(".import-") && name.endsWith(".tmp") }
        assertTrue(tempFiles?.isEmpty() ?: true)
    }
}