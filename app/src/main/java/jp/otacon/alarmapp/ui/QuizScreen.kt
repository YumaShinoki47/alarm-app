package jp.otacon.alarmapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import jp.otacon.alarmapp.quiz.QuizBank
import jp.otacon.alarmapp.quiz.QuizSession

/** 鳴動画面のクイズ状態。画面の回転などで作り直されても正解数が消えないよう ViewModel に持つ */
class QuizViewModel : ViewModel() {
    var session: QuizSession? = null
        private set

    /** 回答済みなら選んだ選択肢の位置 (未回答は null) */
    var answeredIndex: Int? = null

    fun sessionFor(requiredCorrect: Int): QuizSession =
        session?.takeIf { it.requiredCorrect == requiredCorrect }
            ?: QuizSession(QuizBank.questions, requiredCorrect).also {
                session = it
                answeredIndex = null
            }
}

/**
 * アラーム解除クイズ。必要数に正解したら [onCleared] を呼ぶ。
 * 間違えても正解と解説を見て次の問題に進める。
 */
@Composable
fun QuizContent(
    viewModel: QuizViewModel,
    requiredCorrect: Int,
    snoozeLabel: String?,
    onSnooze: () -> Unit,
    onCleared: () -> Unit
) {
    val session = remember(requiredCorrect) { viewModel.sessionFor(requiredCorrect) }
    // QuizSession 自体は監視できないため、進行のたびにこの値を変えて再描画する
    var revision by remember { mutableIntStateOf(0) }
    var answered by remember { mutableStateOf(viewModel.answeredIndex) }

    val colors = MaterialTheme.colorScheme
    val presented = remember(revision) { session.current }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 進捗
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "クイズに答えて停止",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                "正解 ${session.correctCount} / ${session.requiredCorrect}",
                style = MaterialTheme.typography.titleMedium,
                color = colors.primary,
                fontWeight = FontWeight.Bold
            )
        }
        LinearProgressIndicator(
            progress = { session.correctCount.toFloat() / session.requiredCorrect },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(4.dp))
        Text(presented.question.question, fontSize = 20.sp, lineHeight = 28.sp)
        Spacer(Modifier.height(4.dp))

        // 選択肢
        presented.choices.forEachIndexed { index, choice ->
            val isCorrect = index == presented.correctIndex
            val (container, content, border) = when {
                answered == null -> Triple(colors.surface, colors.onSurface, colors.outline)
                isCorrect -> Triple(colors.primary, colors.onPrimary, colors.primary)
                index == answered -> Triple(colors.errorContainer, colors.onErrorContainer, colors.error)
                else -> Triple(colors.surface, colors.onSurfaceVariant, colors.outlineVariant)
            }
            Surface(
                onClick = {
                    if (answered != null) return@Surface
                    val correct = session.answer(index)
                    answered = index
                    viewModel.answeredIndex = index
                    // 必要数に達したらその場で停止する
                    if (correct && session.isCleared) onCleared()
                },
                enabled = answered == null,
                shape = RoundedCornerShape(16.dp),
                color = container,
                contentColor = content,
                border = BorderStroke(1.dp, border),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        "${'A' + index}.  ",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(choice, fontSize = 17.sp, lineHeight = 24.sp)
                }
            }
        }

        // 回答後: 正誤と解説、次の問題へ
        answered?.let { a ->
            val correct = a == presented.correctIndex
            Text(
                if (correct) "正解！" else "不正解… 正解は ${'A' + presented.correctIndex}",
                style = MaterialTheme.typography.titleLarge,
                color = if (correct) colors.primary else colors.error,
                fontWeight = FontWeight.Bold
            )
            Text(
                presented.question.explanation,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant
            )
            if (!session.isCleared) {
                Button(
                    onClick = {
                        session.next()
                        answered = null
                        viewModel.answeredIndex = null
                        revision++
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) { Text("次の問題", fontSize = 18.sp) }
            }
        }

        if (snoozeLabel != null) {
            TextButton(onClick = onSnooze, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(snoozeLabel)
            }
        }
    }
}
