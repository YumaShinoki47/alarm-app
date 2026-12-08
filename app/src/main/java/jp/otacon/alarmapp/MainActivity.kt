package jp.otacon.alarmapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import jp.otacon.alarmapp.ui.SettingsScreen
import jp.otacon.alarmapp.ui.theme.AlarmAppTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** 「他のアプリの上に重ねて表示」の許可 (端末使用中でもアラームを全画面で出すのに必要)。設定から戻るたびに確認し直す */
    private var overlayGranted by mutableStateOf(true)

    override fun onResume() {
        super.onResume()
        overlayGranted = Settings.canDrawOverlays(this)
    }

    private fun openOverlaySettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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

    @Composable
    private fun WarningBanner(text: String, buttonText: String, onClick: () -> Unit) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onClick) { Text(buttonText) }
            }
        }
    }

    @Composable
    private fun AlarmAppRoot() {
        val vm: MainViewModel = viewModel()
        var editing by remember { mutableStateOf<Alarm?>(null) }
        var showEdit by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }

        if (showSettings) {
            SettingsScreen(
                viewModel = vm,
                overlayGranted = overlayGranted,
                onRequestOverlay = { openOverlaySettings() },
                onBack = { showSettings = false }
            )
        } else if (showEdit) {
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
            AlarmListScreen(
                viewModel = vm,
                onAddAlarm = {
                    editing = null
                    showEdit = true
                },
                onEditAlarm = { alarm ->
                    editing = alarm
                    showEdit = true
                },
                onOpenSettings = { showSettings = true },
                banner = {
                    if (!vm.canScheduleExact()) {
                        WarningBanner(
                            text = "正確なアラームの許可がありません。アラームが数分遅れる場合があります。",
                            buttonText = "設定を開く",
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:$packageName")
                                        }
                                    )
                                }
                            }
                        )
                    }
                    if (!overlayGranted) {
                        WarningBanner(
                            text = "スマホを使用中にアラームが鳴ったとき、全画面ではなく通知で表示されます。" +
                                "全画面で表示するには「他のアプリの上に重ねて表示」を許可してください。",
                            buttonText = "許可する",
                            onClick = { openOverlaySettings() }
                        )
                    }
                }
            )
        }
    }
}
