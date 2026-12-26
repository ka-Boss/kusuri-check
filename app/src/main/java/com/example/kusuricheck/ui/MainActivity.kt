package com.example.kusuricheck.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import com.example.kusuricheck.reminder.Notifications

class MainActivity : ComponentActivity() {
    companion object {
        /** カレンダーのウィジェットから開いたとき、そのセットのカレンダーを出す */
        const val EXTRA_CALENDAR_GROUP = "calendarGroupId"
    }

    private val vm: MainViewModel by viewModels()

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_CALENDAR_GROUP, -1) ?: -1
        if (id >= 0) vm.openCalendar(id)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifications.ensureChannel(this)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            // Android 13 以降は、通知を出す前に許可を求める
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                vm.refresh()
            }
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            KusuriTheme {
                MainScreen(
                    vm = vm,
                    onOpenExactAlarmSettings = ::openExactAlarmSettings,
                    onOpenNotificationSettings = ::openNotificationSettings,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    /** 「アラームとリマインダー」の設定画面を開く */
    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
    }

    /** このアプリの通知設定を開く */
    private fun openNotificationSettings() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        )
    }
}
