package jp.otacon.alarmapp.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.AlarmRepository
import jp.otacon.alarmapp.data.ImportedSound
import jp.otacon.alarmapp.data.SettingsRepository
import jp.otacon.alarmapp.data.SoundImporter
import jp.otacon.alarmapp.scheduling.AlarmScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = AlarmRepository(app.applicationContext)
    private val scheduler = AlarmScheduler(app.applicationContext)
    private val settings = SettingsRepository(app.applicationContext)

    val themeColor: StateFlow<Int> = settings.themeColorFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsRepository.DEFAULT_THEME_COLOR)

    fun setThemeColor(argb: Int) {
        viewModelScope.launch { settings.setThemeColor(argb) }
    }

    val quizEnabled: StateFlow<Boolean> = settings.quizEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val quizRequired: StateFlow<Int> = settings.quizRequiredFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsRepository.DEFAULT_QUIZ_REQUIRED)

    fun setQuizEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setQuizEnabled(enabled) }
    }

    fun setQuizRequired(count: Int) {
        viewModelScope.launch { settings.setQuizRequired(count) }
    }

    val alarms: StateFlow<List<Alarm>> = repo.alarmsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sounds: StateFlow<List<ImportedSound>> = repo.soundsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun canScheduleExact(): Boolean = scheduler.canScheduleExact()

    fun toggleEnabled(alarm: Alarm, enabled: Boolean) {
        viewModelScope.launch {
            val updated = alarm.copy(enabled = enabled)
            repo.upsertAlarm(updated)
            if (enabled) scheduler.schedule(updated) else scheduler.cancel(alarm.id)
        }
    }

    fun saveAlarm(alarm: Alarm) {
        viewModelScope.launch {
            repo.upsertAlarm(alarm)
            if (alarm.enabled) scheduler.schedule(alarm) else scheduler.cancel(alarm.id)
        }
    }

    fun deleteAlarm(alarm: Alarm) {
        viewModelScope.launch {
            scheduler.cancel(alarm.id)
            repo.deleteAlarm(alarm.id)
        }
    }

    /** mp3 を内部ストレージへ取り込む。成功したら onImported に新しい音源が渡る */
    fun importSound(uri: Uri, onImported: (ImportedSound?) -> Unit) {
        viewModelScope.launch {
            val sound = SoundImporter.importFromUri(getApplication(), uri)
            if (sound != null) repo.addSound(sound)
            onImported(sound)
        }
    }

    fun deleteSound(sound: ImportedSound) {
        viewModelScope.launch { repo.deleteSound(sound) }
    }

    fun newAlarmId(): Long = System.currentTimeMillis()
}
