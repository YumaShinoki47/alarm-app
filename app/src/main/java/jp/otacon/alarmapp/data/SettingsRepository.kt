package jp.otacon.alarmapp.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** アプリ設定の永続化 (テーマカラー・解除クイズ) */
class SettingsRepository(private val context: Context) {

    private val themeColorKey = intPreferencesKey("theme_color_argb")
    private val quizEnabledKey = booleanPreferencesKey("quiz_enabled")
    private val quizRequiredKey = intPreferencesKey("quiz_required_correct")

    /** テーマカラー (ARGB)。未設定ならデフォルトのグリーン */
    val themeColorFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[themeColorKey] ?: DEFAULT_THEME_COLOR
    }

    suspend fun setThemeColor(argb: Int) {
        context.dataStore.edit { it[themeColorKey] = argb }
    }

    /** アラーム停止時にクイズへの正解を必須にするか */
    val quizEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[quizEnabledKey] ?: false }

    /** 停止に必要な正解数 */
    val quizRequiredFlow: Flow<Int> = context.dataStore.data.map {
        (it[quizRequiredKey] ?: DEFAULT_QUIZ_REQUIRED).coerceAtLeast(1)
    }

    suspend fun setQuizEnabled(enabled: Boolean) {
        context.dataStore.edit { it[quizEnabledKey] = enabled }
    }

    suspend fun setQuizRequired(count: Int) {
        context.dataStore.edit { it[quizRequiredKey] = count.coerceAtLeast(1) }
    }

    companion object {
        const val DEFAULT_THEME_COLOR: Int = 0xFF3F7A4E.toInt()
        const val DEFAULT_QUIZ_REQUIRED: Int = 3
        val QUIZ_REQUIRED_OPTIONS: List<Int> = listOf(1, 2, 3, 5, 10)
    }
}
