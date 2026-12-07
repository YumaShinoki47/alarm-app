package jp.otacon.alarmapp.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.service.AlarmRingService
import jp.otacon.alarmapp.ui.theme.AlarmAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 鳴動中画面。ロック画面上にも表示され、停止 / スヌーズができる */
class AlarmRingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        val snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)

        setContent {
            AlarmAppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var alarm by remember { mutableStateOf<Alarm?>(null) }
                    LaunchedEffect(alarmId) {
                        alarm = withContext(Dispatchers.IO) {
                            AlarmRepository(applicationContext).getAlarm(alarmId)
                        }
                    }
                    RingContent(
                        alarm = alarm,
                        snoozeCount = snoozeCount,
                        onSnooze = {
                            sendToService(AlarmRingService.ACTION_SNOOZE, alarmId, snoozeCount)
                            finish()
                        },
                        onDismiss = {
                            sendToService(AlarmRingService.ACTION_DISMISS, alarmId, snoozeCount)
                            finish()
                        }
                    )
                }
            }
        }
    }

    /**
     * 画面表示中 (フォアグラウンド) なので通常の startService で送る。
     * startForegroundService だと、サービスが既に終了していた場合 (10分タイムアウト後など)
     * startForeground が呼ばれずクラッシュするため使わない。
     */
    private fun sendToService(action: String, alarmId: Long, snoozeCount: Int) {
        runCatching {
            startService(
                Intent(this, AlarmRingService::class.java).apply {
                    this.action = action
                    putExtra(AlarmRingService.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmRingService.EXTRA_SNOOZE_COUNT, snoozeCount)
                }
            )
        }
    }

    companion object {
        const val EXTRA_ALARM_ID = "ring_activity_alarm_id"
        const val EXTRA_SNOOZE_COUNT = "ring_activity_snooze_count"
    }
}

@Composable
private fun RingContent(
    alarm: Alarm?,
    snoozeCount: Int,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            alarm?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "--:--",
            style = MaterialTheme.typography.displayLarge
        )
        if (!alarm?.label.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(alarm!!.label, style = MaterialTheme.typography.titleLarge)
        }
        Spacer(modifier = Modifier.height(48.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (alarm != null && snoozeCount < alarm.snoozeMaxCount) {
                OutlinedButton(onClick = onSnooze) {
                    Text("スヌーズ (${alarm.snoozeIntervalMinutes}分)")
                }
            }
            Button(onClick = onDismiss) { Text("停止") }
        }
    }
}
