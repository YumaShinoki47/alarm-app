package jp.otacon.alarmapp.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.scheduling.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 再起動・アプリ更新・時刻変更後に、有効なアラームをすべて再登録する */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> Unit
            else -> return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = AlarmRepository(context.applicationContext)
                val scheduler = AlarmScheduler(context.applicationContext)
                repo.getAlarms().filter { it.enabled }.forEach { scheduler.schedule(it) }
            } finally {
                pending.finish()
            }
        }
    }
}
