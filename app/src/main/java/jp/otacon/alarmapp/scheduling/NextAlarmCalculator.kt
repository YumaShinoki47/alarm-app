package jp.otacon.alarmapp.scheduling

import jp.otacon.alarmapp.data.Alarm
import java.util.Calendar

/** 次回鳴動時刻の計算 (純粋ロジック、単体テスト対象) */
object NextAlarmCalculator {

    /**
     * @param now 基準時刻
     * @return 次に鳴るべき epoch millis。enabled でない場合は null。
     *         単発アラームは「今日のその時刻 (過ぎていれば明日)」。
     *         繰り返しは daysOfWeek に含まれる最も近い未来の曜日。
     */
    fun nextTriggerMillis(alarm: Alarm, now: Calendar = Calendar.getInstance()): Long? {
        if (!alarm.enabled) return null
        val candidate = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alarm.daysOfWeek.isEmpty()) {
            if (!candidate.after(now)) candidate.add(Calendar.DAY_OF_YEAR, 1)
            return candidate.timeInMillis
        }
        // 今日から最大7日先まで探索
        repeat(8) {
            val day = candidate.get(Calendar.DAY_OF_WEEK)
            if (day in alarm.daysOfWeek && candidate.after(now)) {
                return candidate.timeInMillis
            }
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        return null
    }
}
