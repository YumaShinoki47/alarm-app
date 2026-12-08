package jp.otacon.alarmapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import jp.otacon.alarmapp.data.SettingsRepository
import jp.otacon.alarmapp.ui.theme.THEME_COLOR_OPTIONS
import jp.otacon.alarmapp.ui.theme.themeColorName

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    overlayGranted: Boolean,
    onRequestOverlay: () -> Unit,
    onBack: () -> Unit
) {
    val themeColor by viewModel.themeColor.collectAsState()
    val quizEnabled by viewModel.quizEnabled.collectAsState()
    val quizRequired by viewModel.quizRequired.collectAsState()
    var showPalette by remember { mutableStateOf(false) }
    var showQuizRequired by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                }
                Text(
                    "設定",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            SettingRow(title = "テーマカラー変更", onClick = { showPalette = true }) {
                SettingValueText(themeColorName(themeColor))
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(Color(themeColor), CircleShape)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // 端末使用中でもアラームを全画面で出すための許可 (「他のアプリの上に重ねて表示」)
            SettingRow(title = "全画面表示の許可", onClick = onRequestOverlay) {
                if (overlayGranted) {
                    SettingValueText("許可済み")
                } else {
                    SettingValueText("未許可 ＞", color = MaterialTheme.colorScheme.error)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "許可すると、スマホを使用中にアラームが鳴っても通知ではなく全画面で表示します。" +
                    "（ロック中は許可がなくても全画面で表示されます）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )

            // ---- 解除クイズ ----
            Text(
                "アラームの解除",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 24.dp, bottom = 4.dp)
            )
            SettingRow(title = "クイズに正解して停止", onClick = { viewModel.setQuizEnabled(!quizEnabled) }) {
                GreenSwitch(checked = quizEnabled, onCheckedChange = { viewModel.setQuizEnabled(it) })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingRow(
                title = "必要な正解数",
                onClick = { if (quizEnabled) showQuizRequired = true }
            ) {
                SettingValueText(
                    "${quizRequired}問",
                    color = if (quizEnabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.outline
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "ONにすると、アラームを止めるにはメタルギアシリーズのクイズ (4択・全30問からランダム) に" +
                    "決められた数だけ正解する必要があります。間違えても次の問題に進めます。" +
                    "スヌーズはクイズなしでできます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }

    if (showQuizRequired) {
        AlertDialog(
            onDismissRequest = { showQuizRequired = false },
            title = { Text("必要な正解数") },
            text = {
                Column {
                    SettingsRepository.QUIZ_REQUIRED_OPTIONS.forEach { n ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setQuizRequired(n)
                                    showQuizRequired = false
                                }
                        ) {
                            RadioButton(
                                selected = quizRequired == n,
                                onClick = {
                                    viewModel.setQuizRequired(n)
                                    showQuizRequired = false
                                }
                            )
                            Text("${n}問", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQuizRequired = false }) { Text("閉じる") } }
        )
    }

    if (showPalette) {
        ThemePaletteDialog(
            selectedArgb = themeColor,
            onSelect = { viewModel.setThemeColor(it) },
            onDismiss = { showPalette = false }
        )
    }
}

/** カラーパレット。色をタップすると即座にアプリ全体へ反映される */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePaletteDialog(
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("テーマカラー") },
        text = {
            Column {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    maxItemsInEachRow = 5
                ) {
                    THEME_COLOR_OPTIONS.forEach { option ->
                        ColorSwatch(
                            color = option.color,
                            name = option.name,
                            selected = option.argb == selectedArgb,
                            onClick = { onSelect(option.argb) }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    themeColorName(selectedArgb),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } }
    )
}

@Composable
private fun ColorSwatch(color: Color, name: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = color,
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
        modifier = Modifier
            .size(44.dp)
            .semantics {
                contentDescription = name
                this.selected = selected
            }
    ) {
        if (selected) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
