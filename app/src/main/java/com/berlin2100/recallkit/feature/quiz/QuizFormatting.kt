package com.berlin2100.recallkit.feature.quiz

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Formats a quiz timestamp using the device locale and time zone. */
internal fun formatQuizTimestamp(timestamp: Long): String =
    DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM,
        DateFormat.SHORT,
        Locale.getDefault(),
    ).format(Date(timestamp))

/** Rounds a stored percentage to a whole number in the 0..100 range. */
internal fun roundedPercent(percentage: Double): Int =
    percentage.roundToInt().coerceIn(0, 100)

/** Marker shown next to an option; answers are always four options. */
internal fun optionMarker(index: Int): String =
    ('A' + index.coerceIn(0, 25)).toString()
