package com.berlin2100.recallkit.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallKitRoutesTest {

    @Test
    fun routePatternsAreStable() {
        assertEquals("dashboard", RecallKitRoutes.DASHBOARD)
        assertEquals("decks", RecallKitRoutes.DECKS)
        assertEquals("decks?openCreate={openCreate}", RecallKitRoutes.DECKS_PATTERN)
        assertEquals("deck/{deckId}", RecallKitRoutes.DECK_DETAILS_PATTERN)
        assertEquals(
            "deck/{deckId}/card?flashcardId={flashcardId}",
            RecallKitRoutes.FLASHCARD_EDITOR_PATTERN,
        )
        assertEquals("deck/{deckId}/study", RecallKitRoutes.FLASHCARD_STUDY_PATTERN)
        assertEquals("review", RecallKitRoutes.REVIEW_QUEUE)
        assertEquals("review/session", RecallKitRoutes.REVIEW_SESSION)
        assertEquals("review/history", RecallKitRoutes.REVIEW_HISTORY)
        assertEquals("documents", RecallKitRoutes.DOCUMENTS)
        assertEquals("documents/{documentId}/reader", RecallKitRoutes.PDF_READER_PATTERN)
        assertEquals("quiz", RecallKitRoutes.QUIZ_CENTER)
        assertEquals("quiz/session/{deckId}?count={count}", RecallKitRoutes.QUIZ_SESSION_PATTERN)
        assertEquals("quiz/history", RecallKitRoutes.QUIZ_HISTORY)
        assertEquals("quiz/attempt/{attemptId}", RecallKitRoutes.QUIZ_ATTEMPT_DETAIL_PATTERN)
        assertEquals("statistics", RecallKitRoutes.STATISTICS)
        assertEquals("settings", RecallKitRoutes.SETTINGS)
        assertEquals("search", RecallKitRoutes.SEARCH)
        assertEquals("search?deckId={deckId}", RecallKitRoutes.SEARCH_PATTERN)
        assertEquals("-1", RecallKitRoutes.DEFAULT_SEARCH_DECK_ID)
        assertEquals(5, RecallKitRoutes.DEFAULT_QUESTION_COUNT)
    }

    @Test
    fun buildersProduceExpectedRoutes() {
        assertEquals("decks", RecallKitRoutes.decks())
        assertEquals("decks", RecallKitRoutes.decks(openCreate = false))
        assertEquals("decks?openCreate=true", RecallKitRoutes.decks(openCreate = true))
        assertEquals("deck/42", RecallKitRoutes.deckDetails(42L))
        assertEquals("deck/42/card", RecallKitRoutes.flashcardEditor(42L))
        assertEquals(
            "deck/42/card?flashcardId=7",
            RecallKitRoutes.flashcardEditor(42L, 7L),
        )
        assertEquals("deck/42/study", RecallKitRoutes.flashcardStudy(42L))
        assertEquals("review", RecallKitRoutes.reviewQueue())
        assertEquals("review/session", RecallKitRoutes.reviewSession())
        assertEquals("review/history", RecallKitRoutes.reviewHistory())
        assertEquals("documents", RecallKitRoutes.documents())
        assertEquals("documents/7/reader", RecallKitRoutes.documentReader(7L))
        assertEquals("quiz", RecallKitRoutes.quizCenter())
        assertEquals("quiz/session/42?count=5", RecallKitRoutes.quizSession(42L))
        assertEquals("quiz/session/42?count=9", RecallKitRoutes.quizSession(42L, 9))
        assertEquals("quiz/history", RecallKitRoutes.quizHistory())
        assertEquals("quiz/attempt/12", RecallKitRoutes.quizAttemptDetail(12L))
        assertEquals("statistics", RecallKitRoutes.statistics())
        assertEquals("settings", RecallKitRoutes.settings())
        assertEquals("search", RecallKitRoutes.search())
        assertEquals("search", RecallKitRoutes.search(null))
        assertEquals("search?deckId=42", RecallKitRoutes.search(42L))
    }

    @Test
    fun buildersRejectNonPositiveIds() {
        val invalidActions = listOf<() -> Unit>(
            { RecallKitRoutes.deckDetails(0L) },
            { RecallKitRoutes.deckDetails(-1L) },
            { RecallKitRoutes.flashcardEditor(0L) },
            { RecallKitRoutes.flashcardEditor(1L, 0L) },
            { RecallKitRoutes.flashcardStudy(-9L) },
            { RecallKitRoutes.documentReader(0L) },
            { RecallKitRoutes.documentReader(-1L) },
            { RecallKitRoutes.quizSession(0L) },
            { RecallKitRoutes.quizSession(-1L) },
            { RecallKitRoutes.quizSession(1L, 0) },
            { RecallKitRoutes.quizSession(1L, -5) },
            { RecallKitRoutes.quizAttemptDetail(0L) },
            { RecallKitRoutes.quizAttemptDetail(-2L) },
            { RecallKitRoutes.search(0L) },
            { RecallKitRoutes.search(-5L) },
        )
        invalidActions.forEach { action ->
            val error = runCatching(action).exceptionOrNull()
            assertTrue("Expected IllegalArgumentException but was $error", error is IllegalArgumentException)
        }
    }

    @Test
    fun parsePositiveIdRejectsMalformedOrNonPositiveValues() {
        assertEquals(42L, RecallKitRoutes.parsePositiveId("42"))
        assertNull(RecallKitRoutes.parsePositiveId(null))
        assertNull(RecallKitRoutes.parsePositiveId(""))
        assertNull(RecallKitRoutes.parsePositiveId("abc"))
        assertNull(RecallKitRoutes.parsePositiveId("0"))
        assertNull(RecallKitRoutes.parsePositiveId("-3"))
        assertNull(RecallKitRoutes.parsePositiveId(" 5"))
        assertNull(RecallKitRoutes.parsePositiveId("999999999999999999999999999"))
    }

    @Test
    fun parseQuestionCountRejectsMalformedOrNonPositiveValues() {
        assertEquals(1, RecallKitRoutes.parseQuestionCount("1"))
        assertEquals(25, RecallKitRoutes.parseQuestionCount("25"))
        assertNull(RecallKitRoutes.parseQuestionCount(null))
        assertNull(RecallKitRoutes.parseQuestionCount(""))
        assertNull(RecallKitRoutes.parseQuestionCount("abc"))
        assertNull(RecallKitRoutes.parseQuestionCount("0"))
        assertNull(RecallKitRoutes.parseQuestionCount("-4"))
        assertNull(RecallKitRoutes.parseQuestionCount(" 5"))
        assertNull(RecallKitRoutes.parseQuestionCount("999999999999999999999"))
    }

    @Test
    fun parseOpenCreateUsesStrictBooleanParsing() {
        assertTrue(RecallKitRoutes.parseOpenCreate("true"))
        assertFalse(RecallKitRoutes.parseOpenCreate("false"))
        assertFalse(RecallKitRoutes.parseOpenCreate("TRUE"))
        assertFalse(RecallKitRoutes.parseOpenCreate("1"))
        assertFalse(RecallKitRoutes.parseOpenCreate(null))
    }
}
