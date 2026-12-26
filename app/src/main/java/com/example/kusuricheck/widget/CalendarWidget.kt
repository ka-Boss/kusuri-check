package com.example.kusuricheck.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.currentState
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.kusuricheck.data.DayMark
import com.example.kusuricheck.data.GroupWithMeds
import com.example.kusuricheck.data.Repo
import com.example.kusuricheck.ui.MainActivity
import java.time.LocalDate
import java.time.YearMonth

/** ウィジェットごとに、どのセットを出すかを Glance の状態に覚えておく */
val CALENDAR_GROUP_KEY = longPreferencesKey("groupId")

/** カレンダーのマークの色（アプリの画面と共通） */
object MarkColors {
    val allBg = Color(0xFFA5D6A7); val allFg = Color(0xFF1B5E20)
    val partBg = Color(0xFFFFE082); val partFg = Color(0xFF6D4C00)
    val missBg = Color(0xFFFFCDD2); val missFg = Color(0xFFB71C1C)
}

/** セットの「今月の記録」をカレンダーで出すウィジェット */
class CalendarWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = Repo(context)
        val month = YearMonth.now()
        provideContent {
            // 設定画面でセットを選ぶと、ここが新しい値で描き直される
            val groupId = currentState(CALENDAR_GROUP_KEY) ?: -1L
            val group by remember(groupId) { repo.groupFlow(groupId) }.collectAsState(initial = null)
            val marks by remember(groupId) { repo.monthFlow(groupId, month) }.collectAsState(initial = emptyMap())
            GlanceTheme { CalendarContent(context, groupId, group, month, marks) }
        }
    }
}

@Composable
private fun CalendarContent(
    context: Context,
    groupId: Long,
    group: GroupWithMeds?,
    month: YearMonth,
    marks: Map<LocalDate, DayMark>,
) {
    // タップ → アプリのカレンダーを開く
    val open = actionStartActivity(
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_CALENDAR_GROUP, groupId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(10.dp)
            .clickable(open),
    ) {
        if (group == null) {
            // 読み込み中は何も出さない。セットを選んでいない（または削除した）ときだけ案内を出す
            if (groupId >= 0) return@Column
            Text(
                text = "ウィジェットを長押しして、表示するセットを選んでください",
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant),
            )
            return@Column
        }
        Text(
            text = "${group.group.name}（${month.monthValue}月）",
            style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(4.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            listOf("日", "月", "火", "水", "木", "金", "土").forEachIndexed { i, w ->
                Text(
                    text = w,
                    style = TextStyle(
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        color = when (i) {
                            0 -> ColorProvider(Color(0xFFD32F2F))
                            6 -> ColorProvider(Color(0xFF1976D2))
                            else -> GlanceTheme.colors.onSurfaceVariant
                        },
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                )
            }
        }
        val today = LocalDate.now()
        val offset = month.atDay(1).dayOfWeek.value % 7 // 日曜始まり
        val cells = List(offset) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        cells.chunked(7).forEach { week ->
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                (week + List(7 - week.size) { null }).forEach { date ->
                    Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(1.dp)) {
                        if (date != null) DayCell(date, marks[date] ?: DayMark.NONE, date == today)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, mark: DayMark, isToday: Boolean) {
    val (bg, fg) = when (mark) {
        DayMark.ALL -> ColorProvider(MarkColors.allBg) to ColorProvider(MarkColors.allFg)
        DayMark.PART -> ColorProvider(MarkColors.partBg) to ColorProvider(MarkColors.partFg)
        DayMark.MISSED -> ColorProvider(MarkColors.missBg) to ColorProvider(MarkColors.missFg)
        else -> null to GlanceTheme.colors.onSurface
    }
    var modifier = GlanceModifier.fillMaxSize().cornerRadius(6.dp)
    if (bg != null) modifier = modifier.background(bg)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = date.dayOfMonth.toString(),
            style = TextStyle(
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = fg,
            ),
        )
    }
}

class CalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}
