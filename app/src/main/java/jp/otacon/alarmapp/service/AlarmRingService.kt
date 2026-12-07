package jp.otacon.alarmapp.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import jp.otacon.alarmapp.R
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.data.SoundPreviewPlayer
import jp.otacon.alarmapp.scheduling.AlarmScheduler
import jp.otacon.alarmapp.ui.AlarmRingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 鳴動中サービス。
 * - フォアグラウンドサービスとして動き、フルスクリーンインテントで鳴動画面を出す
 * - 音量フェードイン、バイブレーション、スヌーズ/停止アクションを担当
 * - 最大鳴動時間 (10分) を過ぎたら自動停止する
 */
class AlarmRingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var fadeRunnable: Runnable? = null
    private var timeoutRunnable: Runnable? = null

    private var currentAlarm: Alarm? = null
    private var currentSnoozeCount: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SNOOZE -> {
                handleSnooze()
                return START_NOT_STICKY
            }
            ACTION_DISMISS -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val alarmId = intent?.getLongExtra(EXTRA_ALARM_ID, -1L) ?: -1L
        currentSnoozeCount = intent?.getIntExtra(EXTRA_SNOOZE_COUNT, 0) ?: 0
        if (alarmId < 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        // FGS は起動から数秒以内に startForeground が必要なため、DB 読み込み前に仮通知で昇格しておく
        goForeground(buildPlaceholderNotification())
        scope.launch {
            val repo = AlarmRepository(applicationContext)
            val alarm = repo.getAlarm(alarmId)
            if (alarm == null) {
                stopSelf()
                return@launch
            }
            val sounds = repo.getSounds()
            val primaryUri = SoundPreviewPlayer.uriFor(applicationContext, alarm, sounds)
            handler.post {
                currentAlarm = alarm
                goForeground(buildNotification(alarm))
                startRinging(alarm, primaryUri)
            }
        }
        return START_NOT_STICKY
    }

    private fun goForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "アラーム", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    private fun buildPlaceholderNotification(): Notification {
        ensureChannel()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle("アラーム")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .build()
    }

    private fun buildNotification(alarm: Alarm): Notification {
        ensureChannel()
        val fullScreenIntent = PendingIntent.getActivity(
            this, alarm.id.toInt(),
            Intent(this, AlarmRingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra(AlarmRingActivity.EXTRA_ALARM_ID, alarm.id)
                putExtra(AlarmRingActivity.EXTRA_SNOOZE_COUNT, currentSnoozeCount)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozePi = PendingIntent.getService(
            this, (alarm.id + 10).toInt(),
            Intent(this, AlarmRingService::class.java).apply { action = ACTION_SNOOZE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissPi = PendingIntent.getService(
            this, (alarm.id + 20).toInt(),
            Intent(this, AlarmRingService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val timeText = "%02d:%02d".format(alarm.hour, alarm.minute)
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(if (alarm.label.isBlank()) "アラーム" else alarm.label)
            .setContentText(timeText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenIntent, true)
            .setContentIntent(fullScreenIntent)
            .setOngoing(true)
            .addAction(0, "停止", dismissPi)
        if (currentSnoozeCount < alarm.snoozeMaxCount) {
            builder.addAction(0, "スヌーズ (${alarm.snoozeIntervalMinutes}分)", snoozePi)
        }
        return builder.build()
    }

    private fun startRinging(alarm: Alarm, primaryUri: Uri) {
        stopPlayer()
        // 指定音 → 内蔵音 → 端末デフォルトの順に試し、どれか鳴らせたものを使う
        // (インポート音源が壊れている・端末にアラーム音がない等でも無音にしない)
        val candidates = listOf(
            primaryUri,
            SoundPreviewPlayer.builtInUri(applicationContext),
            SoundPreviewPlayer.defaultAlarmUri()
        ).distinct()
        val initialVolume = if (alarm.fadeIn) 0f else 1f
        player = candidates.firstNotNullOfOrNull { uri -> createPlayer(uri, initialVolume) }
        if (alarm.fadeIn && alarm.fadeInDurationSec > 0) {
            val steps = 20
            val stepMillis = alarm.fadeInDurationSec * 1000L / steps
            var current = 0
            fadeRunnable = object : Runnable {
                override fun run() {
                    current++
                    val volume = (current.toFloat() / steps).coerceAtMost(1f)
                    runCatching { player?.setVolume(volume, volume) }
                    if (current < steps) handler.postDelayed(this, stepMillis)
                }
            }
            handler.postDelayed(fadeRunnable!!, stepMillis)
        }
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500), 0))

        timeoutRunnable = Runnable { stopSelf() }
        handler.postDelayed(timeoutRunnable!!, MAX_RING_MILLIS)
    }

    private fun createPlayer(uri: Uri, volume: Float): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(applicationContext, uri)
            mp.isLooping = true
            mp.setVolume(volume, volume)
            mp.setOnErrorListener { _, _, _ -> true }
            mp.prepare()
            mp.start()
            mp
        } catch (e: Exception) {
            Log.w(TAG, "再生に失敗したため次の音源を試します: $uri", e)
            mp.release()
            null
        }
    }

    private fun handleSnooze() {
        val alarm = currentAlarm ?: run { stopSelf(); return }
        if (currentSnoozeCount < alarm.snoozeMaxCount) {
            AlarmScheduler(applicationContext).scheduleSnooze(alarm, currentSnoozeCount + 1)
        }
        stopSelf()
    }

    private fun stopPlayer() {
        fadeRunnable?.let { handler.removeCallbacks(it) }
        timeoutRunnable?.let { handler.removeCallbacks(it) }
        fadeRunnable = null
        timeoutRunnable = null
        player?.let {
            runCatching { if (it.isPlaying) it.stop() }
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
    }

    override fun onDestroy() {
        stopPlayer()
        scope.cancel()
        // 鳴動画面が開いていれば閉じてもらう (通知からの停止・自動停止時など)
        sendBroadcast(Intent(ACTION_RING_FINISHED).setPackage(packageName))
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ALARM_ID = "ring_alarm_id"
        const val EXTRA_SNOOZE_COUNT = "ring_snooze_count"
        const val ACTION_SNOOZE = "jp.otacon.alarmapp.action.SNOOZE"
        const val ACTION_DISMISS = "jp.otacon.alarmapp.action.DISMISS"
        const val ACTION_RING_FINISHED = "jp.otacon.alarmapp.action.RING_FINISHED"
        private const val TAG = "AlarmRingService"
        private const val CHANNEL_ID = "alarm_ringing"
        private const val NOTIFICATION_ID = 1001
        private const val MAX_RING_MILLIS = 10 * 60_000L
    }
}
