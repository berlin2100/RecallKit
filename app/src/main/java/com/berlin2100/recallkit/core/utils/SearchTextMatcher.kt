package com.berlin2100.recallkit.core.utils

/**
 * Finds non-overlapping occurrences of a query inside display text for
 * highlighting. Matching is trimmed and case-insensitive, which handles
 * English letter case and literal Persian substring matching.
 */
object SearchTextMatcher {

    fun findMatchRanges(text: String, query: String): List<IntRange> {
        val needle = query.trim()
        if (needle.isEmpty() || text.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var startIndex = 0
        while (startIndex <= text.length - needle.length) {
            val index = text.indexOf(needle, startIndex, ignoreCase = true)
            if (index < 0) break
            matches += index until (index + needle.length)
            startIndex = index + needle.length
        }
        return matches
    }
}
