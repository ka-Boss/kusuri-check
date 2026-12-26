package com.example.kusuricheck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.kusuricheck.data.DayMark
import com.example.kusuricheck.data.GroupWithMeds
import com.example.kusuricheck.data.Repeat
import com.example.kusuricheck.widget.MarkColors
import java.time.LocalDate

/** セットごとの記録カレンダー。日をタップするとその日の回分が出て、記録を直せる */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(vm: MainViewModel, group: GroupWithMeds, onBack: () -> Unit) {
    val month by vm.calendarMonth.collectAsStateWithLifecycle()
    val marks by vm.calendarMarks.collectAsStateWithLifecycle()
    val selected by vm.selectedDay.collectAsStateWithLifecycle()
    val doses by vm.selectedDoses.collectAsStateWithLifecycle()
    val today = LocalDate.now()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(group.group.name) },
                navigationIcon = { TextButton(onClick = onBack) { Text("＜ 戻る") } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    "${group.group.repeatRule().label()}・${group.group.timeList().joinToString("・")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(group.medsText(), style = MaterialTheme.typography.bodyMedium)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.moveMonth(-1) }) { Text("‹ 前の月") }
                    Text(
                        "${month.year}年${month.monthValue}月",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    TextButton(onClick = { vm.moveMonth(1) }) { Text("次の月 ›") }
                }

                Row(Modifier.fillMaxWidth()) {
                    listOf("日", "月", "火", "水", "木", "金", "土").forEachIndexed { i, w ->
                        Text(
                            w,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = when (i) {
                                0 -> Color(0xFFD32F2F)
                                6 -> Color(0xFF1976D2)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                val offset = month.atDay(1).dayOfWeek.value % 7 // 日曜始まり
                val cells = List(offset) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        (week + List(7 - week.size) { null }).forEach { date ->
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                                if (date != null) {
                                    DayCell(
                                        date = date,
                                        mark = marks[date] ?: DayMark.NONE,
                                        isToday = date == today,
                                        isSelected = date == selected,
                                        onClick = { vm.selectDay(date) },
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Legend(MarkColors.allBg, "全部チェック")
                    Legend(MarkColors.partBg, "一部だけ")
                    Legend(MarkColors.missBg, "チェックなし")
                }

                Spacer(Modifier.height(16.dp))
                val w = Repeat.WEEK[selected.dayOfWeek.value - 1]
                Text("${selected.monthValue}月${selected.dayOfMonth}日（$w）", style = MaterialTheme.typography.titleMedium)
                if (doses.isEmpty()) {
                    Text("この日は飲む日ではありません", style = MaterialTheme.typography.bodyMedium)
                }
                // 過去の日も、押せば記録を直せる。先の日は一覧だけ
                doses.forEach { d ->
                    DoseChecklist(
                        dose = d,
                        onToggleMed = { med -> vm.toggleMed(d, med) },
                        onToggleAll = { vm.toggleDose(d) },
                        enabled = !selected.isAfter(today),
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, mark: DayMark, isToday: Boolean, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val (bg, fg) = when (mark) {
        DayMark.ALL -> MarkColors.allBg to MarkColors.allFg
        DayMark.PART -> MarkColors.partBg to MarkColors.partFg
        DayMark.MISSED -> MarkColors.missBg to MarkColors.missFg
        else -> Color.Transparent to MaterialTheme.colorScheme.onSurface
    }
    var modifier = Modifier.fillMaxSize().background(bg, shape).clickable(onClick = onClick)
    if (isSelected) modifier = modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                color = fg,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.bodyMedium,
            )
            val sym = when (mark) {
                DayMark.ALL -> "✓"
                DayMark.PART -> "△"
                DayMark.MISSED -> "✕"
                DayMark.PENDING -> "・"
                DayMark.NONE -> ""
            }
            if (sym.isNotEmpty()) Text(sym, color = fg, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).background(color, RoundedCornerShape(3.dp)))
        Text(" $label", style = MaterialTheme.typography.bodySmall)
    }
}
