package com.berlin2100.recallkit.core.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.core.pdf.PdfDocumentRenderer
import com.berlin2100.recallkit.core.pdf.PdfDocumentSession
import com.berlin2100.recallkit.core.pdf.PdfPageImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class AndroidPdfDocumentRendererTest {

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var renderer: PdfDocumentRenderer

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        tempDir = File(context.cacheDir, "pdf_renderer_test")
        tempDir.mkdirs()
        renderer = AndroidPdfDocumentRenderer()
    }

    @After
    fun tearDown() {
        if (tempDir.exists()) {
            tempDir.listFiles()?.forEach { it.delete() }
            tempDir.delete()
        }
    }

    private fun createTestPdf(name: String, pageCount: Int): File {
        val file = File(tempDir, name)
        val pdfDocument = PdfDocument()
        try {
            repeat(pageCount) { pageIndex ->
                val pageInfo = PdfDocument.PageInfo.Builder(200, 300, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                page.canvas.drawColor(Color.WHITE)
                // Draw a simple marker so pages differ
                page.canvas.drawText("Page ${pageIndex + 1}", 50f, 150f, android.graphics.Paint().apply { color = Color.BLACK; textSize = 24f })
                pdfDocument.finishPage(page)
            }
            FileOutputStream(file).use { output ->
                pdfDocument.writeTo(output)
            }
        } finally {
            pdfDocument.close()
        }
        return file
    }

    @Test
    fun opensValidPdfAndReportsPageCount() {
        val file = createTestPdf("valid.pdf", 3)

        val session = renderer.open(file)

        try {
            assertEquals(3, session.pageCount)
        } finally {
            session.close()
        }
    }

    @Test
    fun rendersPagesWithCorrectDimensions() {
        val file = createTestPdf("render.pdf", 2)

        val session = renderer.open(file)
        try {
            val page0 = session.renderPage(0, 400)
            assertEquals(0, page0.pageIndex)
            assertTrue(page0.widthPx > 0)
            assertTrue(page0.heightPx > 0)
            assertNotNull(page0.image)
            page0.release()

            val page1 = session.renderPage(1, 400)
            assertEquals(1, page1.pageIndex)
            assertTrue(page1.widthPx > 0)
            assertTrue(page1.heightPx > 0)
            assertNotNull(page1.image)
            page1.release()
        } finally {
            session.close()
        }
    }

    @Test
    fun rendersPagesAtRequestedWidthClamped() {
        val file = createTestPdf("clamp.pdf", 1)

        val session = renderer.open(file)
        try {
            // Below minimum
            val narrow = session.renderPage(0, 100)
            assertTrue(narrow.widthPx >= 240)

            // Above maximum
            val wide = session.renderPage(0, 2000)
            assertTrue(wide.widthPx <= 1440)
        } finally {
            session.close()
        }
    }

    @Test
    fun throwsOnMissingFile() {
        val missing = File(tempDir, "missing.pdf")

        val error = runCatching { renderer.open(missing) }.exceptionOrNull()

        assertNotNull(error)
        assertTrue(error is java.io.IOException || error?.cause is java.io.IOException)
    }

    @Test
    fun throwsOnCorruptPdf() {
        val corrupt = File(tempDir, "corrupt.pdf")
        FileOutputStream(corrupt).use { it.write("not a pdf".toByteArray()) }

        val error = runCatching { renderer.open(corrupt) }.exceptionOrNull()

        assertNotNull(error)
    }

    @Test
    fun sessionCloseReleasesResources() {
        val file = createTestPdf("close.pdf", 1)

        val session = renderer.open(file)
        session.close()

        // Second close should be safe (idempotent)
        session.close()
    }

    @Test
    fun renderPageReleasesBitmapOnRelease() {
        val file = createTestPdf("release.pdf", 1)

        val session = renderer.open(file)
        try {
            val page = session.renderPage(0, 400)
            val bitmap = (page as PdfPageImage).image
            page.release()
            // Bitmap should be recycled - accessing it may throw or return invalid
            // We just verify release() doesn't crash
        } finally {
            session.close()
        }
    }

    @Test
    fun multipleSessionsCanOpenSameFile() {
        val file = createTestPdf("multi.pdf", 2)

        val session1 = renderer.open(file)
        val session2 = renderer.open(file)

        assertEquals(2, session1.pageCount)
        assertEquals(2, session2.pageCount)

        session1.close()
        session2.close()
    }

    @Test
    fun pageIndexOutOfBoundsThrows() {
        val file = createTestPdf("bounds.pdf", 1)

        val session = renderer.open(file)
        try {
            val error = runCatching { session.renderPage(5, 400) }.exceptionOrNull()
            assertNotNull(error)
            assertTrue(error is IllegalArgumentException || error is IndexOutOfBoundsException)
        } finally {
            session.close()
        }
    }
}