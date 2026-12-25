package com.berlin2100.recallkit.core.pdf

import androidx.compose.ui.graphics.ImageBitmap
import java.io.Closeable
import java.io.File

/**
 * A rendered PDF page image ready to be drawn by Compose.
 *
 * Call [release] once the image is no longer displayed so the underlying
 * bitmap can be recycled promptly on low-memory devices.
 */
class PdfPageImage(
    val pageIndex: Int,
    val widthPx: Int,
    val heightPx: Int,
    val image: ImageBitmap,
    private val onRelease: () -> Unit = {},
) {
    private var released = false

    fun release() {
        if (!released) {
            released = true
            onRelease()
        }
    }
}

/**
 * Opens PDF sessions for page rendering. Implementations perform blocking file
 * and renderer work; callers invoke them off the main thread.
 */
interface PdfDocumentRenderer {
    /**
     * Opens [file] for reading. Throws if the file is missing, corrupt,
     * unsupported, or password-protected.
     */
    fun open(file: File): PdfDocumentSession
}

/**
 * One open PDF document. Implementations are safe for calls from a background
 * thread and must release native resources in [close].
 */
interface PdfDocumentSession : Closeable {
    val pageCount: Int

    /** Renders the zero-based [pageIndex] near [targetWidthPx] wide. */
    fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfPageImage

    override fun close()
}
