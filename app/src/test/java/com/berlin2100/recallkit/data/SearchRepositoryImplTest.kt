package com.berlin2100.recallkit.data

import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.data.repository.SearchRepositoryImpl
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.CardMatchField
import com.berlin2100.recallkit.testing.FakeSearchDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchRepositoryImplTest {

    private val dao = FakeSearchDao()
    private val repository = SearchRepositoryImpl(dao)

    private fun seedDeck(
        id: Long,
        title: String,
        description: String = "Description",
    ): DeckEntity = DeckEntity(
        id = id,
        title = title,
        description = description,
        createdAt = id * 10L,
        updatedAt = id * 10L + 1L,
    ).also(dao::addDeck)

    private fun seedCard(
        id: Long,
        deckId: Long,
        question: String,
        answer: String,
        createdAt: Long = id,
    ): FlashcardEntity = FlashcardEntity(
        id = id,
        deckId = deckId,
        question = question,
        answer = answer,
        createdAt = createdAt,
        updatedAt = createdAt,
    ).also(dao::addCard)

    @Test
    fun partialDeckTitleMatchReturnsDeckWithCardCount() = runTest {
        seedDeck(1L, "Cell Biology", "Cells")
        seedDeck(2L, "World History", "Dates")
        seedCard(10L, 1L, "What is a cell?", "Basic unit")
        seedCard(11L, 1L, "Organelle?", "Nucleus")

        val results = repository.search("biolog").first()

        assertEquals(1, results.deckMatches.size)
        assertEquals("Cell Biology", results.deckMatches.single().deck.title)
        assertEquals(2, results.deckMatches.single().cardCount)
        assertTrue(results.cardMatches.isEmpty())
    }

    @Test
    fun partialQuestionAndAnswerMatchesClassifyMatchedFields() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "What is a cell?", "Smallest unit of life")
        seedCard(11L, 1L, "Powerhouse?", "The cell membrane")
        seedCard(12L, 1L, "What is a cell?", "The cell is basic")
        seedCard(13L, 1L, "Unrelated", "Nothing here")

        val results = repository.search("cell").first()

        assertEquals(listOf(11L, 10L, 12L), results.cardMatches.map { it.flashcard.id })
        assertEquals(CardMatchField.ANSWER, results.cardMatches[0].matchField)
        assertEquals(CardMatchField.QUESTION, results.cardMatches[1].matchField)
        assertEquals(CardMatchField.QUESTION_AND_ANSWER, results.cardMatches[2].matchField)
        assertEquals("Biology", results.cardMatches[0].deckTitle)
    }

    @Test
    fun englishSearchIsCaseInsensitive() = runTest {
        seedDeck(1L, "Cell Biology")
        seedCard(10L, 1L, "WHAT IS A CELL?", "Smallest unit")

        val results = repository.search("CELL").first()

        assertEquals(listOf("Cell Biology"), results.deckMatches.map { it.deck.title })
        assertEquals(listOf(10L), results.cardMatches.map { it.flashcard.id })
        assertEquals(CardMatchField.QUESTION, results.cardMatches.single().matchField)
    }

    @Test
    fun persianSearchMatchesDeckTitlesQuestionsAndAnswers() = runTest {
        seedDeck(1L, "زیست‌شناسی پایه", "دستۀ درسی")
        seedDeck(2L, "تاریخ", "رویدادها")
        seedCard(10L, 1L, "پایتخت ایران کجاست؟", "تهران")
        seedCard(11L, 2L, "جنگ جهانی چندم بود؟", "دوم")

        val answerResults = repository.search("تهران").first()
        assertEquals(listOf(10L), answerResults.cardMatches.map { it.flashcard.id })
        assertEquals(CardMatchField.ANSWER, answerResults.cardMatches.single().matchField)

        val questionResults = repository.search("ایران").first()
        assertEquals(listOf(10L), questionResults.cardMatches.map { it.flashcard.id })
        assertEquals(CardMatchField.QUESTION, questionResults.cardMatches.single().matchField)

        val deckResults = repository.search("زیست").first()
        assertEquals(listOf(1L), deckResults.deckMatches.map { it.deck.id })
        assertTrue(deckResults.cardMatches.isEmpty())
    }

    @Test
    fun globalSearchSpansAllDecksAndCombinesDeckAndCardMatches() = runTest {
        seedDeck(1L, "Cell Biology")
        seedDeck(2L, "Chemistry")
        seedCard(10L, 1L, "Cell structure", "Membrane")
        seedCard(11L, 2L, "Atoms", "Cell of chemistry")

        val results = repository.search("cell").first()

        assertEquals(1, results.deckMatches.size)
        assertEquals(2, results.cardMatches.size)
        assertEquals(3, results.totalCount)
        assertEquals(1, dao.searchDecksCalls)
        assertEquals(1, dao.searchFlashcardsCalls)
        assertEquals(0, dao.searchFlashcardsInDeckCalls)
        assertEquals("%cell%", dao.lastPattern)
    }

    @Test
    fun deckScopedSearchReturnsOnlyMatchingCardsFromThatDeck() = runTest {
        seedDeck(1L, "Biology")
        seedDeck(2L, "Chemistry")
        seedCard(10L, 1L, "Cell structure", "Membrane")
        seedCard(11L, 1L, "Photosynthesis", "Chloroplast")
        seedCard(12L, 2L, "Cell chemistry", "Atoms")

        val results = repository.search("cell", deckId = 1L).first()

        assertTrue(results.deckMatches.isEmpty())
        assertEquals(listOf(10L), results.cardMatches.map { it.flashcard.id })
        assertEquals(0, dao.searchDecksCalls)
        assertEquals(0, dao.searchFlashcardsCalls)
        assertEquals(1, dao.searchFlashcardsInDeckCalls)
        assertEquals(1L, dao.lastScopedDeckId)
        assertEquals("%cell%", dao.lastScopedPattern)
    }

    @Test
    fun deckScopedSearchDoesNotMatchDeckTitleOnly() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "Photosynthesis", "Chloroplast")

        val results = repository.search("biol", deckId = 1L).first()

        assertTrue(results.isEmpty)
        assertEquals(1, dao.searchFlashcardsInDeckCalls)
    }

    @Test
    fun emptyAndWhitespaceQueriesReturnEmptyWithoutDatabaseCalls() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "Cell", "Unit")

        assertTrue(repository.search("").first().isEmpty)
        assertTrue(repository.search("   ").first().isEmpty)
        assertTrue(repository.search("\t\n").first().isEmpty)

        assertEquals(0, dao.searchDecksCalls)
        assertEquals(0, dao.searchFlashcardsCalls)
        assertEquals(0, dao.searchFlashcardsInDeckCalls)
    }

    @Test
    fun nonPositiveDeckScopeReturnsEmptyWithoutDatabaseCalls() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "Cell", "Unit")

        assertTrue(repository.search("cell", deckId = 0L).first().isEmpty)
        assertTrue(repository.search("cell", deckId = -7L).first().isEmpty)

        assertEquals(0, dao.searchDecksCalls)
        assertEquals(0, dao.searchFlashcardsCalls)
        assertEquals(0, dao.searchFlashcardsInDeckCalls)
    }

    @Test
    fun queryIsTrimmedBeforeBuildingPattern() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "Cell", "Unit")

        repository.search("  cell  ").first()

        assertEquals("%cell%", dao.lastPattern)
    }

    @Test
    fun specialLikeCharactersAreEscapedAsLiterals() {
        assertEquals("%50\\%\\_off\\\\path%", SearchRepositoryImpl.likePattern("50%_off\\path"))
        assertEquals("%normal%", SearchRepositoryImpl.likePattern("normal"))
        assertEquals("%\\%%", SearchRepositoryImpl.likePattern("%"))
        assertEquals("%\\_%", SearchRepositoryImpl.likePattern("_"))
        assertEquals("%\\\\%", SearchRepositoryImpl.likePattern("\\"))
    }

    @Test
    fun wildcardCharactersInQueryMatchLiterally() = runTest {
        seedDeck(1L, "Percent 100% guide")
        seedDeck(2L, "Percent 100x guide")
        seedCard(10L, 1L, "Use 50_off", "Literal underscore")

        val percentResults = repository.search("100%").first()
        assertEquals(listOf(1L), percentResults.deckMatches.map { it.deck.id })

        val underscoreResults = repository.search("50_off").first()
        assertEquals(listOf(10L), underscoreResults.cardMatches.map { it.flashcard.id })
    }

    @Test
    fun emptyResultsEmitEmptySearchResults() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "Cell", "Unit")

        val results = repository.search("astronomy").first()

        assertTrue(results.isEmpty)
        assertEquals(0, results.totalCount)
        assertTrue(results.deckMatches.isEmpty())
        assertTrue(results.cardMatches.isEmpty())
    }

    @Test
    fun resultsAreReactiveToDatabaseChangesForSameQuery() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "Cell", "Unit")
        val emissions = mutableListOf<Int>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.search("cell").collect { results ->
                emissions += results.totalCount
            }
        }

        advanceUntilIdle()
        seedCard(11L, 1L, "Cell division", "Mitosis")
        advanceUntilIdle()

        assertFalse(job.isCompleted)
        assertEquals(1, emissions.first())
        assertEquals(2, emissions.last())
    }

    @Test
    fun daoFailureIsWrappedInDataAccessException() = runTest {
        seedDeck(1L, "Biology")
        seedCard(10L, 1L, "Cell", "Unit")
        dao.observeFailure = IllegalStateException("database closed")

        val error = runCatching { repository.search("cell").first() }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }
}
