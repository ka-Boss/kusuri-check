package com.example.kusuricheck.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.kusuricheck.data.Dose
import com.example.kusuricheck.data.Repo
import com.example.kusuricheck.ui.MainActivity
import java.time.LocalDate
import java.time.LocalTime

private val KEY_GROUP = ActionParameters.Key<Long>("groupId")
private val KEY_TIME = ActionParameters.Key<String>("time")

class KusuriWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = Repo(context)
        val today = LocalDate.now()
        provideContent {
            val doses by remember { repo.dosesFlow(today) }.collectAsState(initial = null)
            GlanceTheme {
                WidgetContent(today, doses)
            }
        }
    }
}

@Composable
private fun WidgetContent(today: LocalDate, doses: List<Dose>?) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp),
    ) {
        Text(
            text = "今日の薬（${today.monthValue}/${today.dayOfMonth}）",
            style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
            modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
        )
        Spacer(GlanceModifier.height(6.dp))
        when {
            doses == null -> Unit
            doses.isEmpty() -> Text(
                text = "今日飲む薬はありません",
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
            )
            else -> LazyColumn {
                items(doses) { dose -> DoseRow(dose) }
            }
        }
    }
}

@Composable
private fun DoseRow(dose: Dose) {
    val color = if (dose.taken) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(
                actionRunCallback<ToggleDoseAction>(
                    actionParametersOf(KEY_GROUP to dose.group.group.id, KEY_TIME to dose.time.toString()),
                ),
            ),
    ) {
        Text(
            text = when {
                dose.taken -> "✓"
                dose.partial -> "△"
                else -> "○"
            },
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (dose.taken) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant,
            ),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(text = dose.time.toString(), style = TextStyle(fontSize = 14.sp, color = color))
        Spacer(GlanceModifier.width(8.dp))
        Column {
            Text(text = dose.group.group.name, style = TextStyle(fontSize = 14.sp, color = color), maxLines = 1)
            // 1つだけの薬でセット名と同じなら、錠数だけ出す
            val single = dose.group.meds.singleOrNull()?.takeIf { it.name == dose.group.group.name }
            Text(
                // 飲んだ薬には ✓ を付ける
                text = single?.let { "${it.count}錠" }
                    ?: dose.group.meds.joinToString("・") { (if (dose.isTaken(it)) "✓" else "") + "${it.name} ${it.count}錠" },
                style = TextStyle(fontSize = 11.sp, color = GlanceTheme.colors.onSurfaceVariant),
                maxLines = 1,
            )
        }
    }
}

/** ウィジェットの行をタップ → 飲んだ／まだ を切り替える */
class ToggleDoseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[KEY_GROUP] ?: return
        val time = parameters[KEY_TIME]?.let { LocalTime.parse(it) } ?: return
        Repo(context).toggleDose(id, time)
    }
}

class KusuriWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KusuriWidget()
}
