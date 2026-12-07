package jp.otacon.alarmapp.ui

import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.ImportedSound
import jp.otacon.alarmapp.data.SoundType
import java.util.Calendar

/** 画面表示用の文字列整形 */
object AlarmFormat {

    private val WEEKDAYS = setOf(
        Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
    )
    private val WEEKEND = setOf(Calendar.SATURDAY, Calendar.SUNDAY)

    /** 例: 7:00 / 22:00 */
    fun time(hour: Int, minute: Int): String = "%d:%02d".format(hour, minute)

    /** 例: 平日 / 毎日 / 土日 / 月・水・金 / 1回のみ */
    fun days(days: Set<Int>): String = when {
        days.isEmpty() -> "1回のみ"
        days.size == 7 -> "毎日"
        days == WEEKDAYS -> "平日"
        days == WEEKEND -> "土日"
        else -> Alarm.DAY_LABELS.filter { it.first in days }.joinToString("・") { it.second }
    }

    fun soundName(type: SoundType, importedSoundId: Long?, sounds: List<ImportedSound>): String =
        when (type) {
            SoundType.DEFAULT -> "端末のデフォルト"
            SoundType.BUILT_IN -> "内蔵チャイム"
            SoundType.IMPORTED ->
                sounds.firstOrNull { it.id == importedSoundId }?.displayName ?: "端末のデフォルト"
        }

    fun snooze(intervalMinutes: Int, maxCount: Int): String =
        if (maxCount <= 0) "なし" else "${intervalMinutes}分 × ${maxCount}回"

    fun fadeIn(enabled: Boolean, durationSec: Int): String =
        if (!enabled || durationSec <= 0) "OFF" else "${durationSec}秒"

    /** 例: あと9時間12分後に鳴ります */
    fun untilRing(triggerMillis: Long, nowMillis: Long): String {
        // 秒は切り上げて「あと0分」にならないようにする
        val totalMinutes = ((triggerMillis - nowMillis + 59_999) / 60_000).coerceAtLeast(1)
        val d = totalMinutes / (24 * 60)
        val h = (totalMinutes % (24 * 60)) / 60
        val m = totalMinutes % 60
        val span = when {
            d > 0 -> if (h > 0) "${d}日${h}時間" else "${d}日"
            h > 0 -> if (m > 0) "${h}時間${m}分" else "${h}時間"
            else -> "${m}分"
        }
        return "あと${span}後に鳴ります"
    }
}
