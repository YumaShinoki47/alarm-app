package jp.otacon.alarmapp.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** アプリ設定の永続化 (現状はテーマカラーのみ) */
class SettingsRepository(private val context: Context) {

    private val themeColorKey = intPreferencesKey("theme_color_argb")

    /** テーマカラー (ARGB)。未設定ならデフォルトのグリーン */
    val themeColorFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[themeColorKey] ?: DEFAULT_THEME_COLOR
    }

    suspend fun setThemeColor(argb: Int) {
        context.dataStore.edit { it[themeColorKey] = argb }
    }

    companion object {
        const val DEFAULT_THEME_COLOR: Int = 0xFF3F7A4E.toInt()
    }
}
