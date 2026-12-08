package jp.otacon.alarmapp

import jp.otacon.alarmapp.quiz.QuizBank
import jp.otacon.alarmapp.quiz.QuizQuestion
import jp.otacon.alarmapp.quiz.QuizSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuizTest {

    @Test
    fun `question bank matches the answer key`() {
        // 問題集の「正解一覧」(A〜D) と一致すること
        val key = "BDCDABCDABCDABCBDACBBDACBADCBA"
        val qs = QuizBank.questions
        assertEquals(30, qs.size)
        assertEquals((1..30).toList(), qs.map { it.id })
        qs.forEachIndexed { i, q ->
            assertEquals("第${q.id}問の選択肢数", 4, q.choices.size)
            assertEquals("第${q.id}問の正解", key[i] - 'A', q.answerIndex)
            assertTrue(q.question.isNotBlank() && q.explanation.isNotBlank())
        }
    }

    @Test
    fun `shuffled choices keep the correct answer`() {
        val session = QuizSession(QuizBank.questions, requiredCorrect = 3, random = Random(1))
        repeat(100) {
            val p = session.current
            assertEquals(
                p.question.choices[p.question.answerIndex],
                p.choices[p.correctIndex]
            )
            assertEquals(p.question.choices.toSet(), p.choices.toSet())
            session.next()
        }
    }

    @Test
    fun `no repeats until every question has been asked`() {
        val session = QuizSession(QuizBank.questions, requiredCorrect = 3, random = Random(7))
        val seen = mutableListOf<Int>()
        repeat(30) {
            seen += session.current.question.id
            session.next()
        }
        assertEquals(30, seen.toSet().size)
    }

    @Test
    fun `never asks the same question twice in a row across reshuffles`() {
        val two = QuizBank.questions.take(2)
        val session = QuizSession(two, requiredCorrect = 1, random = Random(3))
        var prev = session.current.question
        repeat(50) {
            session.next()
            assertNotEquals(prev, session.current.question)
            prev = session.current.question
        }
    }

    @Test
    fun `cleared after required number of correct answers, wrong answers do not count`() {
        val session = QuizSession(QuizBank.questions, requiredCorrect = 3, random = Random(5))
        assertFalse(session.answer(wrongIndex(session)))
        session.next()
        repeat(2) {
            assertTrue(session.answer(session.current.correctIndex))
            session.next()
        }
        assertFalse(session.isCleared)
        assertEquals(2, session.correctCount)
        assertTrue(session.answer(session.current.correctIndex))
        assertTrue(session.isCleared)
    }

    @Test
    fun `works with a single question`() {
        val one = listOf(QuizQuestion(1, "Q", listOf("a", "b", "c", "d"), 2, "e"))
        val session = QuizSession(one, requiredCorrect = 2)
        assertTrue(session.answer(session.current.correctIndex))
        session.next()
        assertTrue(session.answer(session.current.correctIndex))
        assertTrue(session.isCleared)
    }

    private fun wrongIndex(s: QuizSession) = (s.current.correctIndex + 1) % s.current.choices.size
}
