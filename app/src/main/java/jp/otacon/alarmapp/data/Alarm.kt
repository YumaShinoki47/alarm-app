package jp.otacon.alarmapp.data

import java.util.Calendar

/** アラーム音の種別 */
enum class SoundType {
    /** 端末のデフォルトアラーム音 */
    DEFAULT,

    /** アプリ内蔵音 (res/raw/builtin_chime.wav) */
    BUILT_IN,

    /** ユーザーが端末からインポートした mp3 */
    IMPORTED
}

data class Alarm(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val enabled: Boolean = true,
    /** 繰り返し曜日。Calendar.SUNDAY(1) .. Calendar.SATURDAY(7)。空 = 繰り返しなし (単発) */
    val daysOfWeek: Set<Int> = emptySet(),
    /** スヌーズ間隔 (分) */
    val snoozeIntervalMinutes: Int = 5,
    /** スヌーズ最大回数。0 = スヌーズ不可 */
    val snoozeMaxCount: Int = 3,
    /** 音量フェードインを使うか */
    val fadeIn: Boolean = true,
    /** フェードイン時間 (秒) */
    val fadeInDurationSec: Int = 30,
    val soundType: SoundType = SoundType.DEFAULT,
    /** soundType == IMPORTED のときに参照する ImportedSound.id */
    val importedSoundId: Long? = null
) {
    val isRepeating: Boolean get() = daysOfWeek.isNotEmpty()

    companion object {
        val DAY_LABELS: List<Pair<Int, String>> = listOf(
            Calendar.MONDAY to "月",
            Calendar.TUESDAY to "火",
            Calendar.WEDNESDAY to "水",
            Calendar.THURSDAY to "木",
            Calendar.FRIDAY to "金",
            Calendar.SATURDAY to "土",
            Calendar.SUNDAY to "日"
        )
    }
}

/** ユーザーがインポートした音源。実ファイルは内部ストレージ filesDir/sounds/ にコピーされる */
data class ImportedSound(
    val id: Long,
    val displayName: String,
    /** 内部ストレージ内のファイル名 (例: "sound_123.mp3") */
    val fileName: String
)
