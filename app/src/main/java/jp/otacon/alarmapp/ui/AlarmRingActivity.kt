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
import androidx.core.content.ContextCompat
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
                            ContextCompat.startForegroundService(
                                this@AlarmRingActivity,
                                Intent(this@AlarmRingActivity, AlarmRingService::class.java).apply {
                                    action = AlarmRingService.ACTION_SNOOZE
                                }
                            )
                            finish()
                        },
                        onDismiss = {
                            ContextCompat.startForegroundService(
                                this@AlarmRingActivity,
                                Intent(this@AlarmRingActivity, AlarmRingService::class.java).apply {
                                    action = AlarmRingService.ACTION_DISMISS
                                }
                            )
                            finish()
                        }
                    )
                }
            }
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
