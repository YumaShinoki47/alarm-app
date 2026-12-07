package jp.otacon.alarmapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.scheduling.AlarmScheduler
import jp.otacon.alarmapp.scheduling.NextAlarmCalculator
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmListScreen(
    viewModel: MainViewModel,
    onAddAlarm: () -> Unit,
    onEditAlarm: (Alarm) -> Unit
) {
    val alarms by viewModel.alarms.collectAsState()
    Scaffold(
        topBar = { TopAppBar(title = { Text("Otacon Alarm") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddAlarm) {
                Icon(Icons.Default.Add, contentDescription = "アラームを追加")
            }
        }
    ) { padding ->
        if (alarms.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("アラームがありません", style = MaterialTheme.typography.titleMedium)
                Text("右下の + から追加してください", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(alarms, key = { it.id }) { alarm ->
                    AlarmRow(
                        alarm = alarm,
                        onToggle = { viewModel.toggleEnabled(alarm, it) },
                        onClick = { onEditAlarm(alarm) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmRow(alarm: Alarm, onToggle: (Boolean) -> Unit, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "%02d:%02d".format(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                val sub = buildString {
                    if (alarm.label.isNotBlank()) append(alarm.label).append(" ・ ")
                    if (alarm.isRepeating) {
                        append(Alarm.DAY_LABELS.filter { it.first in alarm.daysOfWeek }
                            .joinToString("") { it.second })
                    } else {
                        append("繰り返しなし")
                    }
                    if (alarm.enabled) {
                        NextAlarmCalculator.nextTriggerMillis(alarm, Calendar.getInstance())?.let {
                            append(" ・ 次回 ").append(AlarmScheduler.formatNextTrigger(it))
                        }
                    }
                }
                Text(sub, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = alarm.enabled, onCheckedChange = onToggle)
        }
    }
}
