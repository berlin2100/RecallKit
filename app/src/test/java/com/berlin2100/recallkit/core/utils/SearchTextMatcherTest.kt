package com.berlin2100.recallkit.core.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextMatcherTest {

    @Test
    fun findsEnglishMatchesCaseInsensitively() {
        val ranges = SearchTextMatcher.findMatchRanges(
            text = "Cell Biology: CELLular structure",
            query = "cell",
        )

        assertEquals(listOf(0..3, 14..17), ranges)
    }

    @Test
    fun findsPersianSubstringMatchesLiterally() {
        val ranges = SearchTextMatcher.findMatchRanges(
            text = "پایتخت ایران تهران است و تهران بزرگ است",
            query = "تهران",
        )

        assertEquals(2, ranges.size)
        assertEquals("تهران", "پایتخت ایران تهران است و تهران بزرگ است".substring(ranges[0]))
    }

    @Test
    fun trimsQueryBeforeHighlighting() {
        val ranges = SearchTextMatcher.findMatchRanges("Photosynthesis", "  syn  ")

        assertEquals(listOf(5..7), ranges)
    }

    @Test
    fun returnsEmptyForBlankQueryOrEmptyTextOrMissingMatch() {
        assertTrue(SearchTextMatcher.findMatchRanges("Some text", "").isEmpty())
        assertTrue(SearchTextMatcher.findMatchRanges("Some text", "   ").isEmpty())
        assertTrue(SearchTextMatcher.findMatchRanges("", "text").isEmpty())
        assertTrue(SearchTextMatcher.findMatchRanges("Some text", "absent").isEmpty())
    }

    @Test
    fun findsNonOverlappingOccurrences() {
        val ranges = SearchTextMatcher.findMatchRanges("aaaaa", "aa")

        assertEquals(listOf(0..1, 2..3), ranges)
    }

    @Test
    fun handlesSpecialCharactersAsLiteralText() {
        val ranges = SearchTextMatcher.findMatchRanges("100% _match_ \\path", "% _m")

        assertEquals(1, ranges.size)
        assertEquals("% _m", "100% _match_ \\path".substring(ranges.single()))
    }
}
