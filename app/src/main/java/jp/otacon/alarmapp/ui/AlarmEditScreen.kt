package jp.otacon.alarmapp.ui

import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.ImportedSound
import jp.otacon.alarmapp.data.SoundPreviewPlayer
import jp.otacon.alarmapp.data.SoundType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    var label by remember { mutableStateOf(base.label) }
    var days by remember { mutableStateOf(base.daysOfWeek) }
    var snoozeInterval by remember { mutableIntStateOf(base.snoozeIntervalMinutes) }
    var snoozeMax by remember { mutableIntStateOf(base.snoozeMaxCount) }
    var fadeIn by remember { mutableStateOf(base.fadeIn) }
    var fadeDuration by remember { mutableIntStateOf(base.fadeInDurationSec) }
    var soundType by remember { mutableStateOf(base.soundType) }
    var importedSoundId by remember { mutableStateOf(base.importedSoundId) }

    var showTimePicker by remember { mutableStateOf(false) }
    val timeState = rememberTimePickerState(
        initialHour = base.hour, initialMinute = base.minute, is24Hour = true
    )
    var hour by remember { mutableIntStateOf(base.hour) }
    var minute by remember { mutableIntStateOf(base.minute) }

    // 試聴中のサウンド key
    var previewKey by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { SoundPreviewPlayer.stop() } }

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
        soundType = soundType,
        importedSoundId = if (soundType == SoundType.IMPORTED) importedSoundId else null,
        enabled = true
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial == null) "アラームを追加" else "アラームを編集") },
                actions = {
                    if (initial != null) {
                        IconButton(onClick = { onDelete(initial) }) {
                            Icon(Icons.Default.Delete, contentDescription = "削除")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 時刻
            Text(
                "%02d:%02d".format(hour, minute),
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.clickable { showTimePicker = true }
            )
            OutlinedButton(onClick = { showTimePicker = true }) { Text("時刻を変更") }

            // ラベル
            OutlinedTextField(
                value = label, onValueChange = { label = it },
                label = { Text("ラベル (任意)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // 曜日繰り返し
            Text("繰り返し", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Alarm.DAY_LABELS.forEach { (day, dayLabel) ->
                    FilterChip(
                        selected = day in days,
                        onClick = { days = if (day in days) days - day else days + day },
                        label = { Text(dayLabel) }
                    )
                }
            }
            if (days.isEmpty()) Text("繰り返しなし (単発)", style = MaterialTheme.typography.bodySmall)

            // スヌーズ
            Text("スヌーズ", style = MaterialTheme.typography.titleMedium)
            Text("間隔", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 5, 10, 15, 20, 30).forEach { m ->
                    FilterChip(
                        selected = snoozeInterval == m,
                        onClick = { snoozeInterval = m },
                        label = { Text("${m}分") }
                    )
                }
            }
            Text("最大回数", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 3, 5, 10).forEach { c ->
                    FilterChip(
                        selected = snoozeMax == c,
                        onClick = { snoozeMax = c },
                        label = { Text(if (c == 0) "なし" else "${c}回") }
                    )
                }
            }

            // フェードイン
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("音量フェードイン", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = fadeIn, onCheckedChange = { fadeIn = it })
            }
            if (fadeIn) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 30, 60, 120).forEach { s ->
                        FilterChip(
                            selected = fadeDuration == s,
                            onClick = { fadeDuration = s },
                            label = { Text("${s}秒") }
                        )
                    }
                }
            }

            // アラーム音
            Text("アラーム音", style = MaterialTheme.typography.titleMedium)
            SoundOptionRow(
                title = "端末のデフォルト",
                selected = soundType == SoundType.DEFAULT,
                onSelect = { soundType = SoundType.DEFAULT },
                previewKey = "default",
                currentPreviewKey = previewKey,
                onPreviewToggle = { key ->
                    previewKey = if (previewKey == key) null else key
                    SoundPreviewPlayer.toggle(
                        context, "default",
                        SoundPreviewPlayer.defaultAlarmUri()
                    ) { previewKey = null }
                }
            )
            SoundOptionRow(
                title = "内蔵音 (やさしいチャイム)",
                selected = soundType == SoundType.BUILT_IN,
                onSelect = { soundType = SoundType.BUILT_IN },
                previewKey = "builtin",
                currentPreviewKey = previewKey,
                onPreviewToggle = { key ->
                    previewKey = if (previewKey == key) null else key
                    SoundPreviewPlayer.toggle(
                        context, "builtin",
                        SoundPreviewPlayer.builtInUri(context)
                    ) { previewKey = null }
                }
            )
            sounds.forEach { sound ->
                SoundOptionRow(
                    title = sound.displayName,
                    selected = soundType == SoundType.IMPORTED && importedSoundId == sound.id,
                    onSelect = {
                        soundType = SoundType.IMPORTED
                        importedSoundId = sound.id
                    },
                    previewKey = "imported_${sound.id}",
                    currentPreviewKey = previewKey,
                    onPreviewToggle = { key ->
                        previewKey = if (previewKey == key) null else key
                        SoundPreviewPlayer.toggle(
                            context, key,
                            SoundPreviewPlayer.uriFor(
                                context,
                                Alarm(id = 0, hour = 0, minute = 0,
                                    soundType = SoundType.IMPORTED, importedSoundId = sound.id),
                                sounds
                            )
                        ) { previewKey = null }
                    },
                    onDelete = {
                        if (previewKey == "imported_${sound.id}") {
                            SoundPreviewPlayer.stop()
                            previewKey = null
                        }
                        if (importedSoundId == sound.id) {
                            soundType = SoundType.DEFAULT
                            importedSoundId = null
                        }
                        viewModel.deleteSound(sound)
                    }
                )
            }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("audio/mpeg", "audio/*")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("mp3 ファイルをインポート") }
            Text(
                "インポートしたファイルはアプリ内にコピーして保存されます",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text("キャンセル") }
                Button(
                    onClick = {
                        SoundPreviewPlayer.stop()
                        viewModel.saveAlarm(currentAlarm())
                        onDone()
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("保存") }
            }
        }
    }

    if (showTimePicker) {
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    hour = timeState.hour
                    minute = timeState.minute
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("キャンセル") }
            },
            text = { TimePicker(state = timeState) }
        )
    }
}

@Composable
private fun SoundOptionRow(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    previewKey: String,
    currentPreviewKey: String?,
    onPreviewToggle: (String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect)
            .padding(vertical = 4.dp)
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = { onPreviewToggle(previewKey) }) {
            Icon(
                if (currentPreviewKey == previewKey) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = "試聴"
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "音源を削除")
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
    }
}
