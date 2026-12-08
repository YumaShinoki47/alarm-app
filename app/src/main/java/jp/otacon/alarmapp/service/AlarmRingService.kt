package jp.otacon.alarmapp.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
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
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import jp.otacon.alarmapp.R
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.data.SettingsRepository
import jp.otacon.alarmapp.data.SoundPreviewPlayer
import jp.otacon.alarmapp.scheduling.AlarmScheduler
import jp.otacon.alarmapp.ui.AlarmRingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
    /** 鳴動の準備中 (アラーム読み込み中) か */
    private var loading = false
    /** 鳴動画面が表示済みか (表示済みなら通知は控えめにする) */
    private var screenShown = false
    /** クイズ解除が ON か (ON なら通知に「停止」を出さない) */
    private var quizEnabled = false
    /** 鳴動画面を開くために一瞬だけ出す重ね表示ウィンドウ */
    private var overlayView: View? = null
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
            ACTION_SCREEN_SHOWN -> {
                handleScreenShown()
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
        loading = true
        screenShown = false
        goForeground(buildPlaceholderNotification())
        scope.launch {
            val repo = AlarmRepository(applicationContext)
            val alarm = repo.getAlarm(alarmId)
            if (alarm == null) {
                stopSelf()
                return@launch
            }
            val sounds = repo.getSounds()
            quizEnabled = SettingsRepository(applicationContext).quizEnabledFlow.first()
            val primaryUri = SoundPreviewPlayer.uriFor(applicationContext, alarm, sounds)
            handler.post {
                currentAlarm = alarm
                loading = false
                goForeground(buildNotification(alarm, headsUp = !screenShown))
                startRinging(alarm, primaryUri)
                openRingScreen(alarm)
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
        // 鳴動画面が表示されている間の控えめな通知 (ポップアップで画面を覆わない)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_QUIET_ID, "アラーム (鳴動画面の表示中)", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    /**
     * 鳴動画面が表示された。通知のポップアップ (ヘッドアップ) が画面に重なって出続けるのを避けるため、
     * 控えめな通知に差し替える (通知シェードには残り、停止・スヌーズはそこからも操作できる)
     */
    private fun handleScreenShown() {
        val alarm = currentAlarm
        when {
            alarm != null -> {
                screenShown = true
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, buildNotification(alarm, headsUp = false))
            }
            // 鳴動の準備中なら、準備完了時に控えめな通知で出す
            loading -> screenShown = true
            // 鳴動していない (古い鳴動画面が残っていた等) なら終了し、画面も閉じてもらう
            else -> stopSelf()
        }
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

    private fun buildNotification(alarm: Alarm, headsUp: Boolean): Notification {
        ensureChannel()
        val fullScreenIntent = PendingIntent.getActivity(
            this, alarm.id.toInt(),
            AlarmRingActivity.intent(this, alarm.id, currentSnoozeCount),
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
        val builder = NotificationCompat.Builder(this, if (headsUp) CHANNEL_ID else CHANNEL_QUIET_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(if (alarm.label.isBlank()) "アラーム" else alarm.label)
            .setContentText(timeText)
            .setPriority(if (headsUp) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(fullScreenIntent)
            .setOnlyAlertOnce(true)
        if (headsUp) builder.setFullScreenIntent(fullScreenIntent, true)
        builder
            .setOngoing(true)
        // クイズ解除が ON のときは通知から止められないようにする (鳴動画面でクイズに正解して止める)
        if (!quizEnabled) builder.addAction(0, "停止", dismissPi)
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

    /**
     * 鳴動画面を全画面で開く。
     * 全画面通知 (FullScreenIntent) は端末の使用中だと通知 (ヘッドアップ) 表示になり、
     * またバックグラウンドからの画面起動は原則禁止されている。
     * 「他のアプリの上に重ねて表示」が許可されていれば、重ね表示のウィンドウを出している間は
     * 画面起動が許可されるため、見えない極小のウィンドウを一瞬出してから鳴動画面を開く。
     * 許可がなければ何もしない (全画面通知での表示になる)。
     */
    private fun openRingScreen(alarm: Alarm) {
        if (!Settings.canDrawOverlays(this)) return
        val wm = getSystemService(WindowManager::class.java)
        val view = View(this)
        val params = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try {
            wm.addView(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "重ね表示ウィンドウを出せませんでした (全画面通知で表示します)", e)
            return
        }
        overlayView = view
        // ウィンドウが実際に表示されてから起動する (表示前だと起動が許可されない)
        handler.postDelayed({
            runCatching { startActivity(AlarmRingActivity.intent(this, alarm.id, currentSnoozeCount)) }
                .onFailure { Log.w(TAG, "鳴動画面を開けませんでした", it) }
            handler.postDelayed({ removeOverlay() }, 1_500)
        }, 300)
    }

    private fun removeOverlay() {
        overlayView?.let { v ->
            runCatching { getSystemService(WindowManager::class.java).removeView(v) }
        }
        overlayView = null
    }

    override fun onDestroy() {
        removeOverlay()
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
        /** 鳴動画面が表示されたことを鳴動サービスへ知らせる */
        const val ACTION_SCREEN_SHOWN = "jp.otacon.alarmapp.action.SCREEN_SHOWN"
        private const val TAG = "AlarmRingService"
        private const val CHANNEL_ID = "alarm_ringing"
        private const val CHANNEL_QUIET_ID = "alarm_ringing_quiet"
        private const val NOTIFICATION_ID = 1001
        private const val MAX_RING_MILLIS = 10 * 60_000L
    }
}
