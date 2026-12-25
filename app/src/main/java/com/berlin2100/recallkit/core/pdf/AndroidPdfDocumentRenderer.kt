package com.berlin2100.recallkit.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException

/**
 * Native Android PDF rendering backed by [PdfRenderer]. No external PDF
 * library is required and PDF text is never extracted or indexed.
 */
class AndroidPdfDocumentRenderer : PdfDocumentRenderer {

    override fun open(file: File): PdfDocumentSession {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = try {
            PdfRenderer(descriptor)
        } catch (error: Throwable) {
            runCatching { descriptor.close() }
            throw error
        }
        return try {
            AndroidPdfDocumentSession(renderer, descriptor)
        } catch (error: Throwable) {
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
            throw error
        }
    }
}

private class AndroidPdfDocumentSession(
    private val renderer: PdfRenderer,
    private val descriptor: ParcelFileDescriptor,
) : PdfDocumentSession {

    private val lock = Any()
    private var closed = false

    override val pageCount: Int = renderer.pageCount

    override fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfPageImage =
        synchronized(lock) {
            check(!closed) { "PDF session is closed" }
            require(pageIndex in 0 until pageCount) {
                "Page index $pageIndex is outside 0 until $pageCount"
            }
            val page = renderer.openPage(pageIndex)
            try {
                val widthPt = page.width.coerceAtLeast(1)
                val heightPt = page.height.coerceAtLeast(1)
                val desiredWidth = targetWidthPx.coerceIn(
                    MIN_RENDER_WIDTH_PX,
                    MAX_RENDER_WIDTH_PX,
                )
                val rawHeight = ((desiredWidth.toLong() * heightPt) / widthPt)
                    .coerceAtLeast(1L)
                val widthPx: Int
                val heightPx: Int
                if (rawHeight > MAX_RENDER_HEIGHT_PX) {
                    val scaledWidth = ((desiredWidth.toLong() * MAX_RENDER_HEIGHT_PX) / rawHeight)
                        .toInt()
                        .coerceAtLeast(1)
                    widthPx = scaledWidth
                    heightPx = MAX_RENDER_HEIGHT_PX.toInt()
                } else {
                    widthPx = desiredWidth
                    heightPx = rawHeight.toInt()
                }

                val bitmap = createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    PdfPageImage(
                        pageIndex = pageIndex,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        image = bitmap.asImageBitmap(),
                        onRelease = {
                            runCatching { bitmap.recycle() }
                        },
                    )
                } catch (error: Throwable) {
                    runCatching { bitmap.recycle() }
                    throw error
                }
            } finally {
                runCatching { page.close() }
            }
        }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            try {
                renderer.close()
            } finally {
                try {
                    descriptor.close()
                } catch (_: IOException) {
                    // Nothing else can be released safely.
                }
            }
        }
    }

    private companion object {
        const val MIN_RENDER_WIDTH_PX = 240
        const val MAX_RENDER_WIDTH_PX = 1440
        const val MAX_RENDER_HEIGHT_PX = 4096L
    }
}
