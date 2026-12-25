package com.berlin2100.recallkit.data.document

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.core.database.DocumentDao
import com.berlin2100.recallkit.core.database.DocumentEntity
import com.berlin2100.recallkit.core.database.RecallKitDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentRoomIntegrationTest {

    private lateinit var database: RecallKitDatabase
    private lateinit var documentDao: DocumentDao

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            RecallKitDatabase::class.java,
        ).build()
        documentDao = database.documentDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun documentCrudWorks() = runBlocking {
        val now = 10_000L
        val docId = documentDao.insert(
            DocumentEntity(
                title = "Test PDF",
                storedFileName = "doc-test.pdf",
                sha256 = "abc123",
                fileSizeBytes = 1024,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = now,
                lastOpenedAt = null,
            ),
        )

        assertTrue(docId > 0L)

        val doc = requireNotNull(documentDao.getDocument(docId))
        assertEquals("Test PDF", doc.title)
        assertEquals("doc-test.pdf", doc.storedFileName)
        assertEquals("abc123", doc.sha256)
        assertEquals(1024, doc.fileSizeBytes)
        assertEquals(0, doc.pageCount)
        assertEquals(0, doc.lastPageIndex)
        assertEquals(now, doc.importedAt)
        assertNull(doc.lastOpenedAt)

        val updatedRows = documentDao.updatePageCount(docId, 5)
        assertEquals(1, updatedRows)
        val updatedDoc = requireNotNull(documentDao.getDocument(docId))
        assertEquals(5, updatedDoc.pageCount)

        val progressRows = documentDao.updateReadingProgress(docId, 2, now + 1000)
        assertEquals(1, progressRows)
        val progressedDoc = requireNotNull(documentDao.getDocument(docId))
        assertEquals(2, progressedDoc.lastPageIndex)
        assertEquals(now + 1000, progressedDoc.lastOpenedAt)

        assertEquals(1, documentDao.deleteById(docId))
        assertNull(documentDao.getDocument(docId))
    }

    @Test
    fun observeDocumentsReturnsImportedAtDescOrder() = runBlocking {
        val olderId = documentDao.insert(
            DocumentEntity(
                title = "Older",
                storedFileName = "doc-1.pdf",
                sha256 = "sha1",
                fileSizeBytes = 100,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = 1000L,
                lastOpenedAt = null,
            ),
        )
        val newerId = documentDao.insert(
            DocumentEntity(
                title = "Newer",
                storedFileName = "doc-2.pdf",
                sha256 = "sha2",
                fileSizeBytes = 200,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = 2000L,
                lastOpenedAt = null,
            ),
        )

        val docs = documentDao.observeDocuments().first()

        assertEquals(listOf(newerId, olderId), docs.map { it.id })
    }

    @Test
    fun observeDocumentEmitsUpdates() = runBlocking {
        val docId = documentDao.insert(
            DocumentEntity(
                title = "Original",
                storedFileName = "doc.pdf",
                sha256 = "sha",
                fileSizeBytes = 100,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = 1000L,
                lastOpenedAt = null,
            ),
        )

        val initial = documentDao.observeDocument(docId).first()
        assertEquals("Original", initial?.title)
        assertEquals(0, initial?.pageCount)

        assertEquals(1, documentDao.updatePageCount(docId, 10))
        val updated = documentDao.observeDocument(docId).first()
        assertEquals(10, updated?.pageCount)
    }

    @Test
    fun getDocumentBySha256Works() = runBlocking {
        val now = 10_000L
        documentDao.insert(
            DocumentEntity(
                title = "Find Me",
                storedFileName = "doc-find.pdf",
                sha256 = "find-sha256",
                fileSizeBytes = 500,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = now,
                lastOpenedAt = null,
            ),
        )

        val found = documentDao.getDocumentBySha256("find-sha256")
        val notFound = documentDao.getDocumentBySha256("missing-sha")

        assertNotNull(found)
        assertEquals("Find Me", found!!.title)
        assertNull(notFound)
    }

    @Test
    fun uniqueConstraintsRejectDuplicateSha256() = runBlocking {
        val now = 10_000L
        documentDao.insert(
            DocumentEntity(
                title = "First",
                storedFileName = "doc-1.pdf",
                sha256 = "shared-sha",
                fileSizeBytes = 100,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = now,
                lastOpenedAt = null,
            ),
        )

        val error = runCatching {
            runBlocking {
                documentDao.insert(
                    DocumentEntity(
                        title = "Second",
                        storedFileName = "doc-2.pdf",
                        sha256 = "shared-sha",
                        fileSizeBytes = 200,
                        pageCount = 0,
                        lastPageIndex = 0,
                        importedAt = now + 1,
                        lastOpenedAt = null,
                    ),
                )
            }
        }.exceptionOrNull()

        assertNotNull(error)
        assertTrue(
            "Expected SQLiteConstraintException but was $error",
            error is android.database.sqlite.SQLiteConstraintException || error?.cause is android.database.sqlite.SQLiteConstraintException,
        )
    }

    @Test
    fun uniqueConstraintsRejectDuplicateStoredFileName() = runBlocking {
        val now = 10_000L
        documentDao.insert(
            DocumentEntity(
                title = "First",
                storedFileName = "doc-1.pdf",
                sha256 = "sha1",
                fileSizeBytes = 100,
                pageCount = 0,
                lastPageIndex = 0,
                importedAt = now,
                lastOpenedAt = null,
            ),
        )

        val error = runCatching {
            runBlocking {
                documentDao.insert(
                    DocumentEntity(
                        title = "Second",
                        storedFileName = "doc-1.pdf",
                        sha256 = "sha2",
                        fileSizeBytes = 200,
                        pageCount = 0,
                        lastPageIndex = 0,
                        importedAt = now + 1,
                        lastOpenedAt = null,
                    ),
                )
            }
        }.exceptionOrNull()

        assertNotNull(error)
        assertTrue(
            "Expected SQLiteConstraintException but was $error",
            error is android.database.sqlite.SQLiteConstraintException || error?.cause is android.database.sqlite.SQLiteConstraintException,
        )
    }
}