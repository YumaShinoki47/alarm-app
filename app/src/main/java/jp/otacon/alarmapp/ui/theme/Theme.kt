package jp.otacon.alarmapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import jp.otacon.alarmapp.data.SettingsRepository

/** 設定画面のカラーパレットで選べるテーマカラー */
data class ThemeColorOption(val name: String, val argb: Int) {
    val color: Color get() = Color(argb)
}

val THEME_COLOR_OPTIONS: List<ThemeColorOption> = listOf(
    ThemeColorOption("グリーン", 0xFF3F7A4E.toInt()),
    ThemeColorOption("ティール", 0xFF2E7D78.toInt()),
    ThemeColorOption("ブルー", 0xFF3A6EA5.toInt()),
    ThemeColorOption("インディゴ", 0xFF4F5BA8.toInt()),
    ThemeColorOption("パープル", 0xFF7A5199.toInt()),
    ThemeColorOption("ピンク", 0xFFB04C78.toInt()),
    ThemeColorOption("レッド", 0xFFB3473F.toInt()),
    ThemeColorOption("オレンジ", 0xFFB5652A.toInt()),
    ThemeColorOption("ブラウン", 0xFF7D5D45.toInt()),
    ThemeColorOption("グレー", 0xFF5F6670.toInt())
)

fun themeColorName(argb: Int): String =
    THEME_COLOR_OPTIONS.firstOrNull { it.argb == argb }?.name ?: "カスタム"

/**
 * 直近に読み込んだテーマカラー。画面を開いた直後 (DataStore 読み込み前) に
 * デフォルト色が一瞬見えるのを防ぐため、プロセス内で保持しておく。
 */
private object ThemeColorCache {
    @Volatile
    var argb: Int = SettingsRepository.DEFAULT_THEME_COLOR
}

/** テーマカラー 1 色から、背景・カード・枠線などをその色味に寄せた配色を作る */
fun colorSchemeFor(seed: Color, dark: Boolean): ColorScheme {
    fun tint(base: Long, amount: Float) = lerp(Color(base), seed, amount)
    return if (!dark) {
        lightColorScheme(
            primary = seed,
            onPrimary = Color.White,
            primaryContainer = lerp(seed, Color.White, 0.78f),
            onPrimaryContainer = lerp(seed, Color.Black, 0.6f),
            secondary = tint(0xFF5F6360, 0.35f),
            onSecondary = Color.White,
            secondaryContainer = tint(0xFFFFFFFF, 0.2f),
            onSecondaryContainer = lerp(seed, Color.Black, 0.6f),
            tertiary = seed,
            tertiaryContainer = lerp(seed, Color.White, 0.78f),
            onTertiaryContainer = lerp(seed, Color.Black, 0.6f),
            background = tint(0xFFFFFFFF, 0.035f),
            onBackground = Color(0xFF1B1D1B),
            surface = tint(0xFFFFFFFF, 0.035f),
            onSurface = Color(0xFF1B1D1B),
            surfaceVariant = tint(0xFFFFFFFF, 0.12f),
            onSurfaceVariant = tint(0xFF5E5E5E, 0.15f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = tint(0xFFFFFFFF, 0.05f),
            surfaceContainer = tint(0xFFFFFFFF, 0.07f),
            surfaceContainerHigh = tint(0xFFFFFFFF, 0.08f),
            surfaceContainerHighest = tint(0xFFFFFFFF, 0.12f),
            outline = tint(0xFFBDBDBD, 0.15f),
            outlineVariant = tint(0xFFDADADA, 0.1f)
        )
    } else {
        val light = lerp(seed, Color.White, 0.45f)
        darkColorScheme(
            primary = light,
            onPrimary = lerp(seed, Color.Black, 0.65f),
            primaryContainer = lerp(seed, Color.Black, 0.35f),
            onPrimaryContainer = lerp(seed, Color.White, 0.8f),
            secondary = tint(0xFFBDBDBD, 0.2f),
            secondaryContainer = tint(0xFF2A2A2A, 0.25f),
            onSecondaryContainer = lerp(seed, Color.White, 0.8f),
            tertiary = light,
            tertiaryContainer = lerp(seed, Color.Black, 0.35f),
            onTertiaryContainer = lerp(seed, Color.White, 0.8f),
            background = tint(0xFF121212, 0.04f),
            onBackground = Color(0xFFE2E3E1),
            surface = tint(0xFF121212, 0.04f),
            onSurface = Color(0xFFE2E3E1),
            surfaceVariant = tint(0xFF1E1E1E, 0.12f),
            onSurfaceVariant = tint(0xFFB0B0B0, 0.12f),
            surfaceContainerLowest = Color(0xFF0D0D0D),
            surfaceContainerLow = tint(0xFF161616, 0.05f),
            surfaceContainer = tint(0xFF1A1A1A, 0.06f),
            surfaceContainerHigh = tint(0xFF1F1F1F, 0.08f),
            surfaceContainerHighest = tint(0xFF262626, 0.1f),
            outline = tint(0xFF5A5A5A, 0.15f),
            outlineVariant = tint(0xFF3A3A3A, 0.1f)
        )
    }
}

@Composable
fun AlarmAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val flow = remember { SettingsRepository(context).themeColorFlow }
    val argb by flow.collectAsState(initial = ThemeColorCache.argb)
    ThemeColorCache.argb = argb
    val scheme = remember(argb, darkTheme) { colorSchemeFor(Color(argb), darkTheme) }
    MaterialTheme(colorScheme = scheme, content = content)
}
