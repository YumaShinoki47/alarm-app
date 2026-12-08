package jp.otacon.alarmapp.quiz

import kotlin.random.Random

/** 画面に出す1問 (選択肢をシャッフル済み) */
data class PresentedQuestion(
    val question: QuizQuestion,
    /** 表示順の選択肢 */
    val choices: List<String>,
    /** [choices] の中での正解の位置 */
    val correctIndex: Int
)

/**
 * アラーム解除クイズの進行 (純粋ロジック・単体テスト対象)。
 * - 問題はランダムな順で出題し、全問出し切るまで同じ問題は出さない (出し切ったら混ぜ直す)
 * - 選択肢の並び順も毎回シャッフルする
 * - 正解が [requiredCorrect] 問 (連続でなくてよい) に達したらクリア
 */
class QuizSession(
    private val questions: List<QuizQuestion>,
    val requiredCorrect: Int,
    private val random: Random = Random.Default
) {
    init {
        require(questions.isNotEmpty()) { "問題がありません" }
        require(requiredCorrect >= 1) { "必要な正解数は1以上" }
    }

    private val deck = ArrayDeque<QuizQuestion>()

    var correctCount: Int = 0
        private set

    val isCleared: Boolean get() = correctCount >= requiredCorrect

    var current: PresentedQuestion = draw(previous = null)
        private set

    /** 現在の問題に回答する。正解なら true */
    fun answer(choiceIndex: Int): Boolean {
        val correct = choiceIndex == current.correctIndex
        if (correct) correctCount++
        return correct
    }

    /** 次の問題へ進む */
    fun next() {
        current = draw(previous = current.question)
    }

    private fun draw(previous: QuizQuestion?): PresentedQuestion {
        if (deck.isEmpty()) {
            val shuffled = questions.shuffled(random).toMutableList()
            // 混ぜ直した直後に、直前と同じ問題が続かないようにする
            if (shuffled.size > 1 && shuffled.first() == previous) {
                shuffled.add(shuffled.removeAt(0))
            }
            deck.addAll(shuffled)
        }
        val q = deck.removeFirst()
        val order = q.choices.indices.shuffled(random)
        return PresentedQuestion(
            question = q,
            choices = order.map { q.choices[it] },
            correctIndex = order.indexOf(q.answerIndex)
        )
    }
}
