package jp.otacon.alarmapp.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import jp.otacon.alarmapp.MainActivity
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.receiver.AlarmReceiver
import java.util.Calendar

/**
 * AlarmManager への登録/解除。
 * USE_EXACT_ALARM (アラーム時計アプリ向け権限) をマニフェストで宣言しているため、
 * Android 12〜14 でも exact alarm が利用できる。万一 canScheduleExactAlarms() が
 * false の環境 (権限が剥奪された等) では setAndAllowWhileIdle にフォールバックする。
 */
class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /** 次回分を登録する。戻り値は登録した epoch millis (無効/計算不能なら null) */
    fun schedule(alarm: Alarm): Long? {
        if (!alarm.enabled) {
            cancel(alarm.id)
            return null
        }
        val trigger = NextAlarmCalculator.nextTriggerMillis(alarm) ?: return null
        scheduleAt(alarm.id, trigger, snoozeCount = 0)
        return trigger
    }

    fun scheduleSnooze(alarm: Alarm, snoozeCount: Int) {
        val trigger = System.currentTimeMillis() + alarm.snoozeIntervalMinutes * 60_000L
        scheduleAt(alarm.id, trigger, snoozeCount, isSnooze = true)
    }

    private fun scheduleAt(alarmId: Long, triggerMillis: Long, snoozeCount: Int, isSnooze: Boolean = false) {
        val pi = pendingIntent(alarmId, snoozeCount, isSnooze)
        try {
            if (canScheduleExact()) {
                // setAlarmClock は目覚まし用途向け: Doze 中でも確実に発火し、ステータスバーに時計アイコンが出る。
                // operation に画面 (Activity) を直接指定する方式は、バックグラウンドからの画面起動制限で
                // ブロックされ鳴らなくなるため使わない。鳴動画面は鳴動サービスから開く (AlarmRingService 参照)
                val showIntent = PendingIntent.getActivity(
                    context, 0,
                    Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMillis, showIntent), pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
    }

    fun cancel(alarmId: Long) {
        cancelRegular(alarmId)
        alarmManager.cancel(pendingIntent(alarmId, 0, true))
    }

    /** 通常分の登録だけを解除する (スヌーズ分は残す) */
    fun cancelRegular(alarmId: Long) {
        alarmManager.cancel(pendingIntent(alarmId, 0, false))
    }

    private fun pendingIntent(alarmId: Long, snoozeCount: Int, isSnooze: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_FIRE
            putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, snoozeCount)
            putExtra(AlarmReceiver.EXTRA_IS_SNOOZE, isSnooze)
        }
        // 通常用とスヌーズ用で requestCode を分ける
        val requestCode = (alarmId % Int.MAX_VALUE).toInt() + if (isSnooze) SNOOZE_OFFSET else 0
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val SNOOZE_OFFSET = 1_000_000

        fun formatNextTrigger(triggerMillis: Long): String {
            val cal = Calendar.getInstance().apply { timeInMillis = triggerMillis }
            val dayNames = arrayOf("", "日", "月", "火", "水", "木", "金", "土")
            return "%d/%d(%s) %02d:%02d".format(
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
                dayNames[cal.get(Calendar.DAY_OF_WEEK)],
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE)
            )
        }
    }
}
