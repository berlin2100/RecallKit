package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.QuizQuestion
import com.berlin2100.recallkit.domain.quiz.QuizScoring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizScoringTest {

    private fun question(
        question: String = "Question",
        options: List<String> = listOf("A", "B", "C", "D"),
        correctIndex: Int = 0,
        correctAnswer: String = options.getOrElse(correctIndex) { "A" },
        flashcardId: Long? = 1L,
    ) = QuizQuestion(
        flashcardId = flashcardId,
        question = question,
        options = options,
        correctOptionIndex = correctIndex,
        correctAnswer = correctAnswer,
    )

    @Test
    fun percentageReturnsZeroForNoQuestions() {
        assertEquals(0.0, QuizScoring.percentage(correctCount = 0, totalQuestions = 0), 0.0)
    }

    @Test
    fun percentageComputesStandardValues() {
        assertEquals(0.0, QuizScoring.percentage(0, 5), 0.0)
        assertEquals(100.0, QuizScoring.percentage(5, 5), 0.0)
        assertEquals(25.0, QuizScoring.percentage(1, 4), 0.0)
        assertEquals(33.3333333333, QuizScoring.percentage(1, 3), 0.0000001)
        assertEquals(66.6666666667, QuizScoring.percentage(2, 3), 0.0000001)
        assertEquals(75.0, QuizScoring.percentage(3, 4), 0.0)
        assertEquals(100.0, QuizScoring.percentage(1, 1), 0.0)
    }

    @Test
    fun percentageRejectsNegativeCountsAndCorrectExceedingTotal() {
        val invalidInputs = listOf(
            -1 to 5,
            0 to -1,
            6 to 5,
            1 to 0,
            -2 to -3,
        )
        invalidInputs.forEach { (correct, total) ->
            val error = runCatching {
                QuizScoring.percentage(correct, total)
            }.exceptionOrNull()
            assertTrue(
                "Expected IllegalArgumentException for $correct/$total but was $error",
                error is IllegalArgumentException,
            )
        }
    }

    @Test
    fun evaluateReturnsCorrectOutcomeForCorrectSelection() {
        val question = question(
            question = "Capital of France?",
            options = listOf("Paris", "Rome", "Berlin", "Madrid"),
            correctIndex = 0,
            flashcardId = 9L,
        )

        val outcome = QuizScoring.evaluate(question, selectedOptionIndex = 0)

        assertTrue(outcome.isCorrect)
        assertEquals(0, outcome.selectedOptionIndex)
        assertEquals("Paris", outcome.selectedAnswer)
        assertEquals(0, outcome.correctOptionIndex)
        assertEquals("Paris", outcome.correctAnswer)
        assertEquals(question, outcome.question)
    }

    @Test
    fun evaluateReturnsIncorrectOutcomeAndSelectedAnswerForWrongSelection() {
        val question = question(
            options = listOf("Paris", "Rome", "Berlin", "Madrid"),
            correctIndex = 0,
        )

        val outcome = QuizScoring.evaluate(question, selectedOptionIndex = 2)

        assertFalse(outcome.isCorrect)
        assertEquals(2, outcome.selectedOptionIndex)
        assertEquals("Berlin", outcome.selectedAnswer)
        assertEquals("Paris", outcome.correctAnswer)
    }

    @Test
    fun evaluateRejectsOutOfRangeOptionIndices() {
        val question = question()

        listOf(-1, 4, 99).forEach { selection ->
            assertValidationError(ValidationError.INVALID_QUIZ_OPTION_INDEX) {
                QuizScoring.evaluate(question, selection)
            }
        }
    }

    @Test
    fun validateQuestionRejectsBlankQuestion() {
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            QuizScoring.validateQuestion(question(question = "   "))
        }
    }

    @Test
    fun validateQuestionRejectsWrongOptionCount() {
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            QuizScoring.validateQuestion(
                question(options = listOf("A", "B", "C"), correctIndex = 0, correctAnswer = "A"),
            )
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            QuizScoring.validateQuestion(
                question(
                    options = listOf("A", "B", "C", "D", "E"),
                    correctIndex = 0,
                    correctAnswer = "A",
                ),
            )
        }
    }

    @Test
    fun validateQuestionRejectsBlankOptions() {
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            QuizScoring.validateQuestion(
                question(
                    options = listOf("A", "   ", "C", "D"),
                    correctIndex = 0,
                    correctAnswer = "A",
                ),
            )
        }
    }

    @Test
    fun validateQuestionRejectsDuplicateOptionsIgnoringCaseAndWhitespace() {
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            QuizScoring.validateQuestion(
                question(
                    options = listOf("Answer", "  answer ", "Other", "Last"),
                    correctIndex = 0,
                    correctAnswer = "Answer",
                ),
            )
        }
    }

    @Test
    fun validateQuestionRejectsCorrectOptionIndexOutOfRange() {
        listOf(-1, 4).forEach { index ->
            assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
                QuizScoring.validateQuestion(
                    question(correctIndex = index, correctAnswer = "A"),
                )
            }
        }
    }

    @Test
    fun validateQuestionRejectsCorrectAnswerMismatch() {
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            QuizScoring.validateQuestion(
                question(
                    options = listOf("A", "B", "C", "D"),
                    correctIndex = 0,
                    correctAnswer = "B",
                ),
            )
        }
    }

    @Test
    fun validateQuestionAcceptsNormalizedCorrectAnswerMatch() {
        QuizScoring.validateQuestion(
            question(
                options = listOf(" Alpha ", "Beta", "Gamma", "Delta"),
                correctIndex = 0,
                correctAnswer = "alpha",
            ),
        )
    }

    @Test
    fun gradeEvaluatesAllQuestionsInOrderAndComputesTotals() {
        val questions = listOf(
            question(question = "Q1", options = listOf("A1", "B1", "C1", "D1"), correctIndex = 0),
            question(question = "Q2", options = listOf("A2", "B2", "C2", "D2"), correctIndex = 3),
            question(question = "Q3", options = listOf("A3", "B3", "C3", "D3"), correctIndex = 2),
        )

        val grade = QuizScoring.grade(questions, listOf(0, 1, 2))

        assertEquals(3, grade.totalQuestions)
        assertEquals(2, grade.correctCount)
        assertEquals(1, grade.incorrectCount)
        assertEquals(66.6666666667, grade.percentage, 0.0000001)
        assertEquals(listOf("Q1", "Q2", "Q3"), grade.outcomes.map { it.question.question })
        assertEquals(listOf(true, false, true), grade.outcomes.map { it.isCorrect })
        assertEquals(listOf("A1", "B2", "C3"), grade.outcomes.map { it.selectedAnswer })
        assertEquals(listOf("A1", "D2", "C3"), grade.outcomes.map { it.correctAnswer })
        assertEquals(listOf(0, 3, 2), grade.outcomes.map { it.correctOptionIndex })
    }

    @Test
    fun gradeHandlesAllCorrectAndAllIncorrectSubmissions() {
        val questions = List(4) { index ->
            question(
                question = "Question $index",
                options = listOf("A", "B", "C", "D"),
                correctIndex = index % 4,
            )
        }

        val allCorrect = QuizScoring.grade(questions, questions.map { it.correctOptionIndex })
        assertEquals(4, allCorrect.totalQuestions)
        assertEquals(4, allCorrect.correctCount)
        assertEquals(0, allCorrect.incorrectCount)
        assertEquals(100.0, allCorrect.percentage, 0.0)
        assertTrue(allCorrect.outcomes.all { it.isCorrect })

        val allIncorrect = QuizScoring.grade(
            questions,
            questions.map { (it.correctOptionIndex + 1) % 4 },
        )
        assertEquals(4, allIncorrect.totalQuestions)
        assertEquals(0, allIncorrect.correctCount)
        assertEquals(4, allIncorrect.incorrectCount)
        assertEquals(0.0, allIncorrect.percentage, 0.0)
        assertTrue(allIncorrect.outcomes.none { it.isCorrect })
    }

    @Test
    fun gradeRejectsEmptyQuestionsOrMismatchedSelectionCounts() {
        val questions = listOf(question(), question(question = "Q2"))

        val invalidInputs = listOf(
            emptyList<QuizQuestion>() to emptyList<Int>(),
            emptyList<QuizQuestion>() to listOf(0),
            questions to listOf(0),
            questions to listOf(0, 1, 2),
            questions to emptyList(),
        )
        invalidInputs.forEach { (questionList, selections) ->
            assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
                QuizScoring.grade(questionList, selections)
            }
        }
    }

    @Test
    fun gradeRejectsInvalidSelectionOrInvalidQuestion() {
        val questions = listOf(question(question = "Q1"), question(question = "Q2"))

        assertValidationError(ValidationError.INVALID_QUIZ_OPTION_INDEX) {
            QuizScoring.grade(questions, listOf(0, 7))
        }

        val invalidQuestion = question(
            question = "Bad",
            options = listOf("A", "A", "C", "D"),
            correctIndex = 0,
        )
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            QuizScoring.grade(listOf(invalidQuestion), listOf(0))
        }
    }

    private fun assertValidationError(
        expected: ValidationError,
        block: () -> Unit,
    ) {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("Expected ValidationException but was $error", error is ValidationException)
        assertEquals(expected, (error as ValidationException).error)
    }
}
