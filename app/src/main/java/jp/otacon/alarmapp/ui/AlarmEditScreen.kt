package jp.otacon.alarmapp.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.ImportedSound
import jp.otacon.alarmapp.data.SoundPreviewPlayer
import jp.otacon.alarmapp.data.SoundType
import java.util.Calendar

/** 編集画面の曜日ボタンは日曜始まりで並べる */
private val DAY_CIRCLES = listOf(
    Calendar.SUNDAY to "日",
    Calendar.MONDAY to "月",
    Calendar.TUESDAY to "火",
    Calendar.WEDNESDAY to "水",
    Calendar.THURSDAY to "木",
    Calendar.FRIDAY to "金",
    Calendar.SATURDAY to "土"
)

private enum class EditDialog { NONE, TIME, LABEL, SOUND, SNOOZE, FADE, DELETE }

@Composable
fun AlarmEditScreen(
    initial: Alarm?,
    viewModel: MainViewModel,
    onDone: () -> Unit,
    onDelete: (Alarm) -> Unit
) {
    val context = LocalContext.current
    val sounds by viewModel.sounds.collectAsState()

    val base = initial ?: Alarm(
        id = remember { viewModel.newAlarmId() },
        hour = 7, minute = 0
    )
    var hour by remember { mutableIntStateOf(base.hour) }
    var minute by remember { mutableIntStateOf(base.minute) }
    var label by remember { mutableStateOf(base.label) }
    var days by remember { mutableStateOf(base.daysOfWeek) }
    var snoozeInterval by remember { mutableIntStateOf(base.snoozeIntervalMinutes) }
    var snoozeMax by remember { mutableIntStateOf(base.snoozeMaxCount) }
    var fadeIn by remember { mutableStateOf(base.fadeIn) }
    var fadeDuration by remember { mutableIntStateOf(base.fadeInDurationSec) }
    var soundType by remember { mutableStateOf(base.soundType) }
    var importedSoundId by remember { mutableStateOf(base.importedSoundId) }

    var dialog by remember { mutableStateOf(EditDialog.NONE) }
    // 削除確認中の音源 (音源ダイアログの上に重ねて表示する)
    var pendingDeleteSound by remember { mutableStateOf<ImportedSound?>(null) }

    // 試聴中のサウンド key (null = 停止中)
    var previewKey by remember { mutableStateOf<String?>(null) }
    fun stopPreview() {
        SoundPreviewPlayer.stop()
        previewKey = null
    }
    fun togglePreview(type: SoundType, soundId: Long?) {
        val key = previewKeyOf(type, soundId)
        val uri = SoundPreviewPlayer.uriFor(
            context,
            Alarm(id = 0, hour = 0, minute = 0, soundType = type, importedSoundId = soundId),
            sounds
        )
        previewKey = if (previewKey == key) null else key
        SoundPreviewPlayer.toggle(context, key, uri) { previewKey = null }
    }
    DisposableEffect(Unit) { onDispose { SoundPreviewPlayer.stop() } }

    // 端末の戻る操作で一覧に戻る (未保存の変更は破棄)
    BackHandler(onBack = onDone)

    // 選択中の音源が削除された場合はデフォルト扱いで表示する
    val effectiveType = if (soundType == SoundType.IMPORTED && sounds.none { it.id == importedSoundId }) {
        SoundType.DEFAULT
    } else soundType

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importSound(uri) { sound ->
                if (sound != null) {
                    soundType = SoundType.IMPORTED
                    importedSoundId = sound.id
                    Toast.makeText(context, "「${sound.displayName}」を取り込みました", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "取り込みに失敗しました", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun currentAlarm(): Alarm = base.copy(
        hour = hour, minute = minute, label = label.trim(),
        daysOfWeek = days,
        snoozeIntervalMinutes = snoozeInterval, snoozeMaxCount = snoozeMax,
        fadeIn = fadeIn, fadeInDurationSec = fadeDuration,
        soundType = effectiveType,
        importedSoundId = if (effectiveType == SoundType.IMPORTED) importedSoundId else null,
        enabled = true
    )

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // ヘッダー: ← タイトル (削除)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                IconButton(onClick = onDone) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                }
                Text(
                    if (initial == null) "アラームを追加" else "アラームを編集",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (initial != null) {
                    IconButton(onClick = { dialog = EditDialog.DELETE }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "このアラームを削除",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 時刻
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clickable { dialog = EditDialog.TIME }
                    .padding(vertical = 4.dp)
            ) {
                Text(AlarmFormat.time(hour, minute), fontSize = 76.sp, lineHeight = 84.sp)
                Text(
                    "時刻をタップして変更",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 曜日
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 20.dp)
            ) {
                DAY_CIRCLES.forEach { (day, dayLabel) ->
                    DayCircle(label = dayLabel, selected = day in days) {
                        days = if (day in days) days - day else days + day
                    }
                }
            }

            // 設定行
            SettingRow(title = "ラベル", onClick = { dialog = EditDialog.LABEL }) {
                SettingValueText(label.ifBlank { "なし" })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingRow(title = "アラーム音", onClick = { dialog = EditDialog.SOUND }) {
                Text(
                    AlarmFormat.soundName(effectiveType, importedSoundId, sounds),
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val playing = previewKey == previewKeyOf(effectiveType, importedSoundId)
                // 他の行の値と右端を揃えるため IconButton ではなく小さめのタップ領域にする
                Icon(
                    if (playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "試聴を停止" else "試聴",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { togglePreview(effectiveType, importedSoundId) }
                        .padding(4.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingRow(
                title = "音源をインポート",
                onClick = { importLauncher.launch(arrayOf("audio/mpeg", "audio/*")) }
            ) {
                SettingValueText("MP3を選択 ＞")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingRow(title = "スヌーズ", onClick = { dialog = EditDialog.SNOOZE }) {
                SettingValueText(AlarmFormat.snooze(snoozeInterval, snoozeMax))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingRow(title = "音量フェードイン", onClick = { dialog = EditDialog.FADE }) {
                SettingValueText(AlarmFormat.fadeIn(fadeIn, fadeDuration))
            }

            // 保存
            Button(
                onClick = {
                    stopPreview()
                    viewModel.saveAlarm(currentAlarm())
                    onDone()
                },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 28.dp, bottom = 32.dp)
                    .width(180.dp)
                    .height(52.dp)
            ) { Text("保存", fontSize = 18.sp) }
        }
    }

    when (dialog) {
        EditDialog.NONE -> Unit
        EditDialog.DELETE -> ConfirmDeleteDialog(
            title = "削除しますか？",
            message = "${AlarmFormat.time(base.hour, base.minute)}" +
                (if (base.label.isNotBlank()) "（${base.label}）" else "") +
                " のアラームを削除します。この操作は元に戻せません。",
            onDismiss = { dialog = EditDialog.NONE },
            onConfirm = {
                dialog = EditDialog.NONE
                stopPreview()
                initial?.let(onDelete)
            }
        )
        EditDialog.TIME -> TimeDialog(
            hour = hour, minute = minute,
            onDismiss = { dialog = EditDialog.NONE },
            onConfirm = { h, m -> hour = h; minute = m; dialog = EditDialog.NONE }
        )
        EditDialog.LABEL -> LabelDialog(
            initial = label,
            onDismiss = { dialog = EditDialog.NONE },
            onConfirm = { label = it; dialog = EditDialog.NONE }
        )
        EditDialog.SOUND -> SoundDialog(
            selectedType = effectiveType,
            selectedSoundId = importedSoundId,
            sounds = sounds,
            previewKey = previewKey,
            onPreview = { type, id -> togglePreview(type, id) },
            onSelect = { type, id -> soundType = type; importedSoundId = id },
            onDeleteSound = { sound -> pendingDeleteSound = sound },
            onDismiss = { stopPreview(); dialog = EditDialog.NONE }
        )
        EditDialog.SNOOZE -> SnoozeDialog(
            interval = snoozeInterval, maxCount = snoozeMax,
            onDismiss = { dialog = EditDialog.NONE },
            onConfirm = { i, c -> snoozeInterval = i; snoozeMax = c; dialog = EditDialog.NONE }
        )
        EditDialog.FADE -> FadeDialog(
            enabled = fadeIn, durationSec = fadeDuration,
            onDismiss = { dialog = EditDialog.NONE },
            onSelect = { sec ->
                fadeIn = sec > 0
                if (sec > 0) fadeDuration = sec
                dialog = EditDialog.NONE
            }
        )
    }

    pendingDeleteSound?.let { sound ->
        ConfirmDeleteDialog(
            title = "削除しますか？",
            message = "「${sound.displayName}」を削除します。この音を使っているアラームは端末のデフォルト音に戻ります。",
            onDismiss = { pendingDeleteSound = null },
            onConfirm = {
                pendingDeleteSound = null
                if (previewKey == previewKeyOf(SoundType.IMPORTED, sound.id)) stopPreview()
                if (importedSoundId == sound.id) {
                    soundType = SoundType.DEFAULT
                    importedSoundId = null
                }
                viewModel.deleteSound(sound)
            }
        )
    }
}

private fun previewKeyOf(type: SoundType, soundId: Long?): String = when (type) {
    SoundType.DEFAULT -> "default"
    SoundType.BUILT_IN -> "builtin"
    SoundType.IMPORTED -> "imported_$soundId"
}

// ---- ダイアログ ----

/** 削除前の確認。削除ボタンはエラー色で目立たせる */
@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("削除") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    hour: Int,
    minute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
        text = { TimePicker(state = state) }
    )
}

@Composable
private fun LabelDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    // 開いたらすぐ入力できるようフォーカスを当てる
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ラベル") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("例: 朝の準備") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } }
    )
}

@Composable
private fun SoundDialog(
    selectedType: SoundType,
    selectedSoundId: Long?,
    sounds: List<ImportedSound>,
    previewKey: String?,
    onPreview: (SoundType, Long?) -> Unit,
    onSelect: (SoundType, Long?) -> Unit,
    onDeleteSound: (ImportedSound) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("アラーム音") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SoundOption(
                    title = "端末のデフォルト",
                    selected = selectedType == SoundType.DEFAULT,
                    playing = previewKey == previewKeyOf(SoundType.DEFAULT, null),
                    onSelect = { onSelect(SoundType.DEFAULT, null) },
                    onPreview = { onPreview(SoundType.DEFAULT, null) }
                )
                SoundOption(
                    title = "内蔵チャイム",
                    selected = selectedType == SoundType.BUILT_IN,
                    playing = previewKey == previewKeyOf(SoundType.BUILT_IN, null),
                    onSelect = { onSelect(SoundType.BUILT_IN, null) },
                    onPreview = { onPreview(SoundType.BUILT_IN, null) }
                )
                sounds.forEach { sound ->
                    SoundOption(
                        title = sound.displayName,
                        selected = selectedType == SoundType.IMPORTED && selectedSoundId == sound.id,
                        playing = previewKey == previewKeyOf(SoundType.IMPORTED, sound.id),
                        onSelect = { onSelect(SoundType.IMPORTED, sound.id) },
                        onPreview = { onPreview(SoundType.IMPORTED, sound.id) },
                        onDelete = { onDeleteSound(sound) }
                    )
                }
                if (sounds.isEmpty()) {
                    Text(
                        "「音源をインポート」から MP3 を追加できます",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}

@Composable
private fun SoundOption(
    title: String,
    selected: Boolean,
    playing: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect)
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onPreview) {
            Icon(
                if (playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (playing) "試聴を停止" else "試聴",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "音源を削除",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnoozeDialog(
    interval: Int,
    maxCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var i by remember { mutableIntStateOf(interval) }
    var c by remember { mutableIntStateOf(maxCount) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("スヌーズ") },
        text = {
            Column {
                Text("間隔", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 5, 10, 15, 20, 30).forEach { m ->
                        GreenChip(selected = i == m, text = "${m}分", enabled = c > 0) { i = m }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("最大回数", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 3, 5, 10).forEach { n ->
                        GreenChip(selected = c == n, text = if (n == 0) "なし" else "${n}回") { c = n }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(i, c) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } }
    )
}

@Composable
private fun FadeDialog(
    enabled: Boolean,
    durationSec: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val current = if (enabled) durationSec else 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("音量フェードイン") },
        text = {
            Column {
                listOf(0, 10, 30, 60, 120).forEach { sec ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(sec) }
                    ) {
                        RadioButton(selected = current == sec, onClick = { onSelect(sec) })
                        Text(if (sec == 0) "OFF" else "${sec}秒", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } }
    )
}

@Composable
private fun GreenChip(selected: Boolean, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(text) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        )
    )
}
