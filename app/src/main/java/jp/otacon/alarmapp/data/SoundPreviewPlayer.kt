package jp.otacon.alarmapp.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import jp.otacon.alarmapp.R
import java.io.File

/** 編集画面での試聴用プレイヤー (単一インスタンスで排他再生) */
object SoundPreviewPlayer {

    private var player: MediaPlayer? = null

    var playingKey: String? = null
        private set

    fun defaultAlarmUri(): Uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    fun builtInUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.builtin_chime}")

    fun uriFor(context: Context, alarm: Alarm, sounds: List<ImportedSound>): Uri {
        return when (alarm.soundType) {
            SoundType.DEFAULT -> defaultAlarmUri()
            SoundType.BUILT_IN -> builtInUri(context)
            SoundType.IMPORTED -> {
                val sound = sounds.firstOrNull { it.id == alarm.importedSoundId }
                val file = sound?.let { AlarmRepository.soundFile(context, it.fileName) }
                if (file != null && file.exists()) Uri.fromFile(file) else defaultAlarmUri()
            }
        }
    }

    fun fileFor(context: Context, sound: ImportedSound): File =
        AlarmRepository.soundFile(context, sound.fileName)

    /** key は再生中トラックの識別子。同じ key を再タップしたら停止する */
    fun toggle(context: Context, key: String, uri: Uri, onStopped: () -> Unit = {}) {
        if (playingKey == key) {
            stop()
            onStopped()
            return
        }
        stop()
        val mp = MediaPlayer()
        try {
            mp.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = false
                setOnCompletionListener {
                    stop()
                    onStopped()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onStopped()
                    true
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            // 壊れたファイル・非対応形式などで再生できない場合はクラッシュさせず停止扱いにする
            mp.release()
            onStopped()
            return
        }
        player = mp
        playingKey = key
    }

    fun stop() {
        player?.let {
            runCatching { if (it.isPlaying) it.stop() }
            it.release()
        }
        player = null
        playingKey = null
    }
}
