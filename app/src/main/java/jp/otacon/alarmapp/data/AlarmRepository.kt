package jp.otacon.alarmapp.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** アプリ共通の DataStore (アラーム・音源・設定) */
internal val Context.dataStore by preferencesDataStore(name = "alarm_store")

/**
 * アラームとインポート音源の永続化。
 * 件数が少なく構造も単純なため、Room ではなく DataStore Preferences に JSON で保存する (README 参照)。
 */
class AlarmRepository(private val context: Context) {

    private val alarmsKey = stringPreferencesKey("alarms_json")
    private val soundsKey = stringPreferencesKey("imported_sounds_json")

    val alarmsFlow: Flow<List<Alarm>> = context.dataStore.data.map { prefs ->
        decodeAlarms(prefs[alarmsKey])
    }

    val soundsFlow: Flow<List<ImportedSound>> = context.dataStore.data.map { prefs ->
        decodeSounds(prefs[soundsKey])
    }

    suspend fun getAlarms(): List<Alarm> = alarmsFlow.first()
    suspend fun getAlarm(id: Long): Alarm? = getAlarms().firstOrNull { it.id == id }
    suspend fun getSounds(): List<ImportedSound> = soundsFlow.first()
    suspend fun getSound(id: Long): ImportedSound? = getSounds().firstOrNull { it.id == id }

    suspend fun upsertAlarm(alarm: Alarm) {
        val list = getAlarms().toMutableList()
        val idx = list.indexOfFirst { it.id == alarm.id }
        if (idx >= 0) list[idx] = alarm else list.add(alarm)
        saveAlarms(list)
    }

    suspend fun deleteAlarm(id: Long) {
        saveAlarms(getAlarms().filterNot { it.id == id })
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        getAlarm(id)?.let { upsertAlarm(it.copy(enabled = enabled)) }
    }

    private suspend fun saveAlarms(list: List<Alarm>) {
        context.dataStore.edit { it[alarmsKey] = encodeAlarms(list) }
    }

    suspend fun addSound(sound: ImportedSound) {
        val list = getSounds() + sound
        context.dataStore.edit { it[soundsKey] = encodeSounds(list) }
    }

    /** 音源を削除する。実ファイルも消し、その音を使っていたアラームはデフォルト音に戻す。 */
    suspend fun deleteSound(sound: ImportedSound) {
        soundFile(context, sound.fileName).delete()
        val list = getSounds().filterNot { it.id == sound.id }
        context.dataStore.edit { it[soundsKey] = encodeSounds(list) }
        val alarms = getAlarms()
        if (alarms.any { it.importedSoundId == sound.id }) {
            saveAlarms(alarms.map {
                if (it.importedSoundId == sound.id) {
                    it.copy(soundType = SoundType.DEFAULT, importedSoundId = null)
                } else it
            })
        }
    }

    companion object {
        fun soundsDir(context: Context): File =
            File(context.filesDir, "sounds").apply { mkdirs() }

        fun soundFile(context: Context, fileName: String): File =
            File(soundsDir(context), fileName)

        // ---- JSON encode/decode (org.json は Android 標準) ----

        private fun encodeAlarms(list: List<Alarm>): String {
            val arr = JSONArray()
            list.forEach { a ->
                arr.put(JSONObject().apply {
                    put("id", a.id)
                    put("hour", a.hour)
                    put("minute", a.minute)
                    put("label", a.label)
                    put("enabled", a.enabled)
                    put("daysOfWeek", JSONArray(a.daysOfWeek.toList()))
                    put("snoozeIntervalMinutes", a.snoozeIntervalMinutes)
                    put("snoozeMaxCount", a.snoozeMaxCount)
                    put("fadeIn", a.fadeIn)
                    put("fadeInDurationSec", a.fadeInDurationSec)
                    put("soundType", a.soundType.name)
                    put("importedSoundId", a.importedSoundId ?: JSONObject.NULL)
                })
            }
            return arr.toString()
        }

        private fun decodeAlarms(json: String?): List<Alarm> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val days = o.optJSONArray("daysOfWeek")?.let { d ->
                        (0 until d.length()).map { d.optInt(it) }.toSet()
                    } ?: emptySet()
                    Alarm(
                        id = o.getLong("id"),
                        hour = o.getInt("hour"),
                        minute = o.getInt("minute"),
                        label = o.optString("label", ""),
                        enabled = o.optBoolean("enabled", true),
                        daysOfWeek = days,
                        snoozeIntervalMinutes = o.optInt("snoozeIntervalMinutes", 5),
                        snoozeMaxCount = o.optInt("snoozeMaxCount", 3),
                        fadeIn = o.optBoolean("fadeIn", true),
                        fadeInDurationSec = o.optInt("fadeInDurationSec", 30),
                        soundType = runCatching {
                            SoundType.valueOf(o.optString("soundType", "DEFAULT"))
                        }.getOrDefault(SoundType.DEFAULT),
                        importedSoundId = if (o.isNull("importedSoundId")) null
                        else o.optLong("importedSoundId").takeIf { it > 0 }
                    )
                }.sortedWith(compareBy({ it.hour }, { it.minute }))
            } catch (e: Exception) {
                emptyList()
            }
        }

        private fun encodeSounds(list: List<ImportedSound>): String {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("displayName", s.displayName)
                    put("fileName", s.fileName)
                })
            }
            return arr.toString()
        }

        private fun decodeSounds(json: String?): List<ImportedSound> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ImportedSound(
                        id = o.getLong("id"),
                        displayName = o.optString("displayName", "sound"),
                        fileName = o.getString("fileName")
                    )
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
}
