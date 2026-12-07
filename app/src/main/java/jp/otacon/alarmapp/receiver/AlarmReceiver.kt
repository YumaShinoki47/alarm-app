package jp.otacon.alarmapp.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.scheduling.AlarmScheduler
import jp.otacon.alarmapp.service.AlarmRingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** AlarmManager から発火を受けるレシーバー。鳴動サービスを起動し、繰り返しの次回分を再登録する */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        if (alarmId < 0) return
        val snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)
        val isSnooze = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = AlarmRepository(context.applicationContext)
                val alarm = repo.getAlarm(alarmId) ?: return@launch
                // 単発アラームは鳴動時に OFF になるため、スヌーズ分は enabled を問わず鳴らす
                // (ユーザーが明示的に OFF/削除した場合は AlarmScheduler.cancel でスヌーズも解除済み)
                if (!alarm.enabled && !isSnooze) return@launch

                val serviceIntent = Intent(context, AlarmRingService::class.java).apply {
                    putExtra(AlarmRingService.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmRingService.EXTRA_SNOOZE_COUNT, snoozeCount)
                }
                ContextCompat.startForegroundService(context, serviceIntent)

                val scheduler = AlarmScheduler(context.applicationContext)
                if (!isSnooze) {
                    if (alarm.isRepeating) {
                        // 繰り返し: 次の曜日分を再登録
                        scheduler.schedule(alarm)
                    } else {
                        // 単発: 鳴ったら自動で OFF。時刻変更等の再登録と競合して
                        // 残った登録があれば解除する (ステータスバーの時計表示も消える)
                        repo.setEnabled(alarmId, false)
                        scheduler.cancelRegular(alarmId)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "jp.otacon.alarmapp.action.FIRE"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    }
}
