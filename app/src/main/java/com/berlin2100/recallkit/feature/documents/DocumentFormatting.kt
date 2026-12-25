package com.berlin2100.recallkit.feature.documents

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.berlin2100.recallkit.R
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Formats an import timestamp using the device locale and time zone. */
internal fun formatDocumentDate(timestamp: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(Date(timestamp))

/** Formats a byte count using compact localized units. */
@Composable
internal fun formatDocumentSize(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    val kb = 1024.0
    val mb = kb * 1024.0
    return when {
        safeBytes >= mb -> stringResource(
            R.string.documents_size_mb,
            formatDecimal(safeBytes / mb),
        )
        safeBytes >= kb -> stringResource(
            R.string.documents_size_kb,
            formatDecimal(safeBytes / kb),
        )
        else -> stringResource(R.string.documents_size_bytes, safeBytes)
    }
}

private fun formatDecimal(value: Double): String =
    String.format(Locale.getDefault(), "%.1f", value)
