package jp.otacon.alarmapp.receiver

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.scheduling.AlarmScheduler
import jp.otacon.alarmapp.service.AlarmRingService

/** アラーム発火時の処理: 鳴動サービスの起動と、次回分の再登録 / 単発の自動 OFF */
object AlarmFiring {

    enum class Result {
        /** 鳴動を開始した */
        STARTED,

        /** アラームが削除済み・無効なので鳴らさない */
        SKIPPED,

        /** 鳴動サービスを起動できなかった */
        SERVICE_START_FAILED
    }

    suspend fun fire(context: Context, alarmId: Long, snoozeCount: Int, isSnooze: Boolean): Result {
        val app = context.applicationContext
        val repo = AlarmRepository(app)
        val alarm = repo.getAlarm(alarmId) ?: return Result.SKIPPED
        // 単発アラームは鳴動時に OFF になるため、スヌーズ分は enabled を問わず鳴らす
        // (ユーザーが明示的に OFF/削除した場合は AlarmScheduler.cancel でスヌーズも解除済み)
        if (!alarm.enabled && !isSnooze) return Result.SKIPPED

        val started = startRingService(app, alarmId, snoozeCount)

        val scheduler = AlarmScheduler(app)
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
        return if (started) Result.STARTED else Result.SERVICE_START_FAILED
    }

    /** 鳴動サービスを起動する。起動制限で拒否された場合は false */
    fun startRingService(context: Context, alarmId: Long, snoozeCount: Int): Boolean =
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, AlarmRingService::class.java).apply {
                    putExtra(AlarmRingService.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmRingService.EXTRA_SNOOZE_COUNT, snoozeCount)
                }
            )
        }.onFailure { Log.w(TAG, "鳴動サービスを起動できませんでした", it) }.isSuccess

    private const val TAG = "AlarmFiring"
}
