package jp.otacon.alarmapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.data.ImportedSound
import jp.otacon.alarmapp.data.SoundType
import jp.otacon.alarmapp.scheduling.NextAlarmCalculator
import kotlinx.coroutines.delay
import java.util.Calendar

@Composable
fun AlarmListScreen(
    viewModel: MainViewModel,
    onAddAlarm: () -> Unit,
    onEditAlarm: (Alarm) -> Unit,
    onOpenSettings: () -> Unit,
    banner: @Composable () -> Unit = {}
) {
    val alarms by viewModel.alarms.collectAsState()
    val sounds by viewModel.sounds.collectAsState()

    // 「あと◯時間◯分」を分の切り替わりで更新する
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            val current = System.currentTimeMillis()
            value = current
            delay(60_000 - current % 60_000 + 50)
        }
    }
    val nowCal = Calendar.getInstance().apply { timeInMillis = now }
    val triggers = alarms.associate { it.id to NextAlarmCalculator.nextTriggerMillis(it, nowCal) }
    // 次に鳴るアラーム (有効なもののうち最も近いもの) にだけ残り時間を出す
    val soonestId = triggers.filterValues { it != null }.minByOrNull { it.value!! }?.key

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddAlarm,
                shape = RoundedCornerShape(22.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier.size(64.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "アラームを追加", modifier = Modifier.size(32.dp))
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                "アラーム",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp)
            )
            banner()
            if (alarms.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("アラームがありません", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "右下の + から追加してください",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(alarms, key = { it.id }) { alarm ->
                        AlarmCard(
                            alarm = alarm,
                            sounds = sounds,
                            untilText = if (alarm.id == soonestId) {
                                triggers[alarm.id]?.let { AlarmFormat.untilRing(it, now) }
                            } else null,
                            onToggle = { viewModel.toggleEnabled(alarm, it) },
                            onClick = { onEditAlarm(alarm) }
                        )
                    }
                }
            }
        }
        // 左下: 設定 (歯車)。右下の + と左右対称になるよう、端からの余白 (16dp) と
        // 占有サイズ (64dp) を + ボタンと揃え、その中央に置く
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).size(64.dp)
        ) {
            FloatingActionButton(
                onClick = onOpenSettings,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Default.Settings, contentDescription = "設定")
            }
        }
        }
    }
}

@Composable
private fun AlarmCard(
    alarm: Alarm,
    sounds: List<ImportedSound>,
    untilText: String?,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceVariant,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 18.dp, bottom = 18.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    AlarmFormat.time(alarm.hour, alarm.minute),
                    fontSize = 40.sp,
                    lineHeight = 46.sp,
                    color = if (alarm.enabled) colors.onSurface else colors.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildAnnotatedString {
                        append(AlarmFormat.days(alarm.daysOfWeek))
                        val extras = buildList {
                            if (alarm.label.isNotBlank()) add(alarm.label)
                        }
                        val sound = if (alarm.soundType != SoundType.DEFAULT) {
                            AlarmFormat.soundName(alarm.soundType, alarm.importedSoundId, sounds)
                        } else null
                        if (extras.isNotEmpty() || sound != null) {
                            withStyle(SpanStyle(color = colors.outline)) { append(" ｜ ") }
                            append(extras.joinToString(" "))
                            if (sound != null) {
                                if (extras.isNotEmpty()) append(" ")
                                append("♪ "); append(sound)
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (untilText != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(untilText, style = MaterialTheme.typography.bodyLarge, color = colors.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            GreenSwitch(checked = alarm.enabled, onCheckedChange = onToggle)
        }
    }
}
