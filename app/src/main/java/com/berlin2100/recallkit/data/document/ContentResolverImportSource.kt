package com.berlin2100.recallkit.data.document

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.berlin2100.recallkit.domain.model.DocumentImportSource

/**
 * Builds a lazily-opened import source from a Storage Access Framework URI.
 * The stream is opened only while copying so the selected PDF never has to be
 * loaded into memory at once.
 */
fun ContentResolver.createDocumentImportSource(uri: Uri): DocumentImportSource {
    val displayName = runCatching {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    val mimeType = runCatching { getType(uri) }.getOrNull()
    return DocumentImportSource(
        displayName = displayName,
        mimeType = mimeType,
        openInputStream = { openInputStream(uri) },
    )
}
