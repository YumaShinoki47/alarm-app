package jp.otacon.alarmapp.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
                AlarmFiring.fire(context, alarmId, snoozeCount, isSnooze)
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
