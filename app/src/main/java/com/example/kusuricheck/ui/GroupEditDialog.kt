package com.example.kusuricheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.kusuricheck.data.GroupWithMeds
import com.example.kusuricheck.data.MedGroup
import com.example.kusuricheck.data.Medicine
import com.example.kusuricheck.data.Repeat
import java.time.LocalDate
import java.time.LocalTime

/** 周期の選び方 */
private enum class RepeatMode(val label: String) { DAILY("毎日"), WEEKLY("曜日"), EVERY("◯日ごと") }

/** 編集中の薬の1行 */
private data class EditMed(val key: Int, val name: String, val count: Int, val id: Long = 0)

/** セットの追加・編集。名前・飲む日の周期・飲む時間・中の薬（名前と錠数）を決める */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupEditDialog(
    initial: GroupWithMeds,
    onSave: (MedGroup, List<Medicine>) -> Unit,
    onDelete: (MedGroup) -> Unit,
    onDismiss: () -> Unit,
) {
    val g = initial.group
    val rule = g.repeatRule()
    var name by remember { mutableStateOf(g.name) }
    var times by remember { mutableStateOf(g.timeList()) }
    var nextKey by remember { mutableIntStateOf(initial.meds.size + 1) }
    var meds by remember {
        mutableStateOf(
            initial.meds.mapIndexed { i, m -> EditMed(i, m.name, m.count, m.id) }
                .ifEmpty { listOf(EditMed(0, "", 1)) },
        )
    }
    var mode by remember {
        mutableStateOf(
            when (rule) {
                is Repeat.Weekly -> RepeatMode.WEEKLY
                is Repeat.Every -> RepeatMode.EVERY
                else -> RepeatMode.DAILY
            },
        )
    }
    var weekDays by remember { mutableStateOf((rule as? Repeat.Weekly)?.days ?: setOf(1, 2, 3, 4, 5)) }
    var everyN by remember { mutableIntStateOf((rule as? Repeat.Every)?.n ?: 2) }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isNew = g.id == 0L
    val oldEvery = rule as? Repeat.Every

    fun buildRepeat(): Repeat = when (mode) {
        RepeatMode.DAILY -> Repeat.Daily
        RepeatMode.WEEKLY -> Repeat.Weekly(weekDays)
        // 日数を変えていなければ数え始めの日はそのまま。変えたら今日から数える
        RepeatMode.EVERY -> Repeat.Every(everyN, if (oldEvery?.n == everyN) oldEvery.start else LocalDate.now())
    }

    val validMeds = meds.filter { it.name.isNotBlank() }
    val canSave = name.isNotBlank() && times.isNotEmpty() && validMeds.isNotEmpty() &&
        (mode != RepeatMode.WEEKLY || weekDays.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "セットを追加" else "セットを編集") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("セットの名前（例：朝の薬）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))
                Text("飲む日", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RepeatMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
                    }
                }
                when (mode) {
                    RepeatMode.DAILY -> {}
                    RepeatMode.WEEKLY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Repeat.WEEK.forEachIndexed { i, w ->
                            val day = i + 1
                            FilterChip(
                                selected = day in weekDays,
                                onClick = { weekDays = if (day in weekDays) weekDays - day else weekDays + day },
                                label = { Text(w) },
                            )
                        }
                    }
                    RepeatMode.EVERY -> Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { everyN = (everyN - 1).coerceAtLeast(2) }) { Text("－") }
                        Text("${everyN}日ごと", style = MaterialTheme.typography.bodyLarge)
                        TextButton(onClick = { everyN = (everyN + 1).coerceAtMost(60) }) { Text("＋") }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (oldEvery?.n == everyN) "（${oldEvery.start.monthValue}/${oldEvery.start.dayOfMonth} から）" else "（今日から）",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("飲む時間", style = MaterialTheme.typography.labelLarge)
                if (times.isEmpty()) Text("まだありません", style = MaterialTheme.typography.bodyMedium)
                times.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.toString(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { times = times - t }) { Text("削除") }
                    }
                }
                OutlinedButton(onClick = { picking = true }) { Text("＋ 時間を追加") }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text("セットの中の薬（1回に飲む錠数）", style = MaterialTheme.typography.labelLarge)
                meds.forEach { m ->
                    key(m.key) {
                        OutlinedTextField(
                            value = m.name,
                            onValueChange = { v -> meds = meds.map { if (it.key == m.key) it.copy(name = v) else it } },
                            label = { Text("薬の名前") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                meds = meds.map { if (it.key == m.key) it.copy(count = (it.count - 1).coerceAtLeast(1)) else it }
                            }) { Text("－") }
                            Text("${m.count}錠", style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = {
                                meds = meds.map { if (it.key == m.key) it.copy(count = (it.count + 1).coerceAtMost(20)) else it }
                            }) { Text("＋") }
                            TextButton(onClick = { meds = meds.filter { it.key != m.key } }) { Text("削除") }
                        }
                    }
                }
                OutlinedButton(onClick = { meds = meds + EditMed(nextKey, "", 1); nextKey++ }) { Text("＋ 薬を追加") }

                if (!isNew) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("このセットを削除", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        g.copy(
                            name = name.trim(),
                            times = times.sorted().joinToString(","),
                            repeat = buildRepeat().encode(),
                        ),
                        // 残す薬は ID を引き継ぐ（薬ごとの記録が切れないように）
                        validMeds.map { Medicine(id = it.id, groupId = g.id, name = it.name.trim(), count = it.count) },
                    )
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )

    if (picking) {
        TimePickDialog(
            onPicked = { t -> if (t !in times) times = (times + t).sorted(); picking = false },
            onDismiss = { picking = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("削除しますか？") },
            text = { Text("「${g.name}」と、その記録を削除します。") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(g) }) {
                    Text("削除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("キャンセル") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickDialog(onPicked: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("飲む時間") },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onPicked(LocalTime.of(state.hour, state.minute)) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}
