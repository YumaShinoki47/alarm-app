package jp.otacon.alarmapp.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.data.SettingsRepository
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.first
import jp.otacon.alarmapp.service.AlarmRingService
import jp.otacon.alarmapp.ui.theme.AlarmAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 鳴動中画面。ロック画面上にも表示され、停止 / スヌーズができる */
class AlarmRingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // 画面消灯中 (onStop 後) でも終了通知を受けられるよう onCreate〜onDestroy で登録する
        ContextCompat.registerReceiver(
            this, finishedReceiver,
            IntentFilter(AlarmRingService.ACTION_RING_FINISHED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // 鳴動中は戻る操作で画面を閉じない (クイズ解除の抜け道にもなるため)。停止・スヌーズで閉じる
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        val snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)

        setContent {
            AlarmAppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var alarm by remember { mutableStateOf<Alarm?>(null) }
                    /** クイズ設定 (読み込み前は null)。null の間は停止できないようにする */
                    var quiz by remember { mutableStateOf<QuizSettings?>(null) }
                    var showQuiz by rememberSaveable { mutableStateOf(false) }
                    val quizViewModel: QuizViewModel = viewModel()
                    LaunchedEffect(alarmId) {
                        withContext(Dispatchers.IO) {
                            alarm = AlarmRepository(applicationContext).getAlarm(alarmId)
                            val settings = SettingsRepository(applicationContext)
                            quiz = QuizSettings(
                                enabled = settings.quizEnabledFlow.first(),
                                required = settings.quizRequiredFlow.first()
                            )
                        }
                    }
                    val snoozeLabel = alarm?.takeIf { snoozeCount < it.snoozeMaxCount }
                        ?.let { "スヌーズ (${it.snoozeIntervalMinutes}分)" }
                    val q = quiz
                    if (showQuiz && q != null && q.enabled) {
                        QuizContent(
                            viewModel = quizViewModel,
                            requiredCorrect = q.required,
                            snoozeLabel = snoozeLabel,
                            onSnooze = { sendToService(AlarmRingService.ACTION_SNOOZE) },
                            onCleared = { sendToService(AlarmRingService.ACTION_DISMISS) }
                        )
                    } else {
                        RingContent(
                            alarm = alarm,
                            snoozeLabel = snoozeLabel,
                            quiz = q,
                            onSnooze = { sendToService(AlarmRingService.ACTION_SNOOZE) },
                            onDismiss = {
                                // クイズ ON ならクイズへ。設定の読み込み前は何もしない
                                when {
                                    q == null -> Unit
                                    q.enabled -> showQuiz = true
                                    else -> sendToService(AlarmRingService.ACTION_DISMISS)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 表示されたことを鳴動サービスへ知らせ、画面に重なる通知のポップアップを止めてもらう
        runCatching {
            startService(
                Intent(this, AlarmRingService::class.java).setAction(AlarmRingService.ACTION_SCREEN_SHOWN)
            )
        }
    }

    override fun onDestroy() {
        unregisterReceiver(finishedReceiver)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // 同じ鳴動で二重に開かれた場合 (直接起動 + 全画面通知) は作り直さない。
        // 別のアラーム・別のスヌーズ回が鳴った場合だけ表示内容を差し替える
        val same = intent.getLongExtra(EXTRA_ALARM_ID, -1L) == this.intent.getLongExtra(EXTRA_ALARM_ID, -1L) &&
            intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0) == this.intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)
        if (same) return
        setIntent(intent)
        recreate()
    }

    /** 鳴動画面はフォアグラウンドにあるので通常の startService で操作を送れる
     *  (startForegroundService だと、サービス側で startForeground しない操作でクラッシュし得る) */
    private fun sendToService(action: String) {
        runCatching {
            startService(Intent(this, AlarmRingService::class.java).setAction(action))
        }
        finish()
    }

    /** 通知からの停止や自動停止でサービスが終わったら画面も閉じる */
    private val finishedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    companion object {
        /** 鳴動画面を開くインテント (鳴動サービスからの直接起動と全画面通知で共用) */
        fun intent(context: Context, alarmId: Long, snoozeCount: Int): Intent =
            Intent(context, AlarmRingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
            }

        const val EXTRA_ALARM_ID = "ring_activity_alarm_id"
        const val EXTRA_SNOOZE_COUNT = "ring_activity_snooze_count"
    }
}

private data class QuizSettings(val enabled: Boolean, val required: Int)

@Composable
private fun RingContent(
    alarm: Alarm?,
    snoozeLabel: String?,
    quiz: QuizSettings?,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            alarm?.let { AlarmFormat.time(it.hour, it.minute) } ?: "--:--",
            fontSize = 88.sp,
            lineHeight = 96.sp
        )
        if (!alarm?.label.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(alarm!!.label, style = MaterialTheme.typography.titleLarge)
        }
        Spacer(modifier = Modifier.height(48.dp))
        // 寝ぼけていても押しやすいよう大きめのボタンを縦に並べる
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(onClick = onDismiss, modifier = Modifier.width(260.dp).height(60.dp)) {
                Text(
                    if (quiz?.enabled == true) "クイズに答えて停止" else "停止",
                    fontSize = 20.sp
                )
            }
            if (quiz?.enabled == true) {
                Text(
                    "${quiz.required}問正解で停止",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (snoozeLabel != null) {
                OutlinedButton(onClick = onSnooze, modifier = Modifier.width(260.dp).height(60.dp)) {
                    Text(snoozeLabel, fontSize = 18.sp)
                }
            }
        }
    }
}
