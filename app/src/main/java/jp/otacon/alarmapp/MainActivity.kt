package jp.otacon.alarmapp

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.ui.AlarmEditScreen
import jp.otacon.alarmapp.ui.AlarmListScreen
import jp.otacon.alarmapp.ui.MainViewModel
import jp.otacon.alarmapp.ui.theme.AlarmAppTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            AlarmAppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AlarmAppRoot()
                }
            }
        }
    }

    /** Android 14+ では USE_FULL_SCREEN_INTENT が既定で付与されない場合があるため確認する */
    private fun canUseFullScreenIntent(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun openFullScreenIntentSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            }
        }
    }

    @Composable
    private fun AlarmAppRoot() {
        val vm: MainViewModel = viewModel()
        var editing by remember { mutableStateOf<Alarm?>(null) }
        var showEdit by remember { mutableStateOf(false) }

        if (showEdit) {
            AlarmEditScreen(
                initial = editing,
                viewModel = vm,
                onDone = { showEdit = false; editing = null },
                onDelete = { alarm ->
                    vm.deleteAlarm(alarm)
                    showEdit = false
                    editing = null
                }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!vm.canScheduleExact()) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "正確なアラームの許可がありません。アラームが数分遅れる場合があります。",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:$packageName")
                                        }
                                    )
                                }
                            }) { Text("設定を開く") }
                        }
                    }
                }
                if (!canUseFullScreenIntent()) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "全画面通知が許可されていません。ロック中に鳴動画面が表示されず、通知だけになる場合があります。",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = { openFullScreenIntentSettings() }) { Text("設定を開く") }
                        }
                    }
                }
                AlarmListScreen(
                    viewModel = vm,
                    onAddAlarm = {
                        editing = null
                        showEdit = true
                    },
                    onEditAlarm = { alarm ->
                        editing = alarm
                        showEdit = true
                    }
                )
            }
        }
    }
}
