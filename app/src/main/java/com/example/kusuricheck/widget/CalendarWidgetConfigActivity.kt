package com.example.kusuricheck.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.lifecycleScope
import com.example.kusuricheck.data.GroupWithMeds
import com.example.kusuricheck.data.Repo
import com.example.kusuricheck.ui.KusuriTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** カレンダーのウィジェットを置くとき（と長押しの「設定」）に、出すセットを選ぶ画面 */
class CalendarWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, result)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish(); return
        }

        setContent {
            KusuriTheme {
                Surface(Modifier.fillMaxSize()) {
                    var groups by remember { mutableStateOf<List<GroupWithMeds>?>(null) }
                    LaunchedEffect(Unit) { groups = Repo(this@CalendarWidgetConfigActivity).groupsFlow().first() }
                    Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                        Text("カレンダーに出すセット", style = MaterialTheme.typography.titleLarge)
                        val list = groups
                        when {
                            list == null -> Unit
                            list.isEmpty() -> {
                                Text("先にアプリでセットを作ってください。", Modifier.padding(vertical = 12.dp))
                                TextButton(onClick = { finish() }) { Text("閉じる") }
                            }
                            else -> LazyColumn {
                                items(list) { g ->
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { choose(appWidgetId, g.group.id, result) }
                                            .padding(vertical = 14.dp),
                                    ) {
                                        Text(g.group.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${g.group.repeatRule().label()}・${g.group.timeList().joinToString("・")}",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun choose(appWidgetId: Int, groupId: Long, result: Intent) {
        lifecycleScope.launch {
            val ctx = this@CalendarWidgetConfigActivity
            val glanceId = GlanceAppWidgetManager(ctx).getGlanceIdBy(appWidgetId)
            updateAppWidgetState(ctx, glanceId) { it[CALENDAR_GROUP_KEY] = groupId }
            CalendarWidget().update(ctx, glanceId)
            setResult(RESULT_OK, result)
            finish()
        }
    }
}
