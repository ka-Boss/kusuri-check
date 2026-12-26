package com.example.kusuricheck.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.kusuricheck.data.Dose
import com.example.kusuricheck.data.GroupWithMeds
import com.example.kusuricheck.data.MedGroup
import com.example.kusuricheck.data.Medicine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    vm: MainViewModel,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val today by vm.today.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val doses by vm.doses.collectAsStateWithLifecycle()
    val canExact by vm.canExact.collectAsStateWithLifecycle()
    val canNotify by vm.canNotify.collectAsStateWithLifecycle()
    val calendarGroup by vm.calendarGroup.collectAsStateWithLifecycle()

    // 編集中のセット（新規は id = 0）。null なら編集ダイアログを出さない
    var editing by remember { mutableStateOf<GroupWithMeds?>(null) }

    // カレンダーを開いているときは、カレンダーの画面だけ出す
    val calGroup = groups?.firstOrNull { it.group.id == calendarGroup }
    if (calendarGroup != null && calGroup != null) {
        BackHandler { vm.closeCalendar() }
        CalendarScreen(vm = vm, group = calGroup, onBack = vm::closeCalendar)
        return
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("くすりチェック") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = {
                editing = GroupWithMeds(MedGroup(name = "", times = ""), emptyList())
            }) { Text("＋ セットを追加") }
        },
    ) { padding ->
        // 折りたたみを開いたときなど、横幅が広い画面ではカードを2列以上に並べる
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 320.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!canNotify) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Notice(
                        text = "通知がオフになっています。飲む時間に通知を出すには、通知を許可してください。",
                        button = "通知の設定を開く",
                        onClick = onOpenNotificationSettings,
                    )
                }
            }
            if (!canExact) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Notice(
                        text = "「アラームとリマインダー」が許可されていないため、通知が数分以上遅れることがあります。",
                        button = "設定を開く",
                        onClick = onOpenExactAlarmSettings,
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = "今日（${today.monthValue}月${today.dayOfMonth}日）",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            val list = groups.takeIf { doses != null }
            if (list != null && list.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "右下の「セットを追加」から、一緒に飲む薬をセットにして登録してください。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(list.orEmpty(), key = { it.group.id }) { g ->
                GroupCard(
                    group = g,
                    doses = doses.orEmpty().filter { it.group.group.id == g.group.id },
                    onToggleMed = vm::toggleMed,
                    onToggleDose = vm::toggleDose,
                    onEdit = { editing = g },
                    onCalendar = { vm.openCalendar(g.group.id) },
                )
            }
        }
    }

    editing?.let { target ->
        GroupEditDialog(
            initial = target,
            onSave = { group, meds -> vm.save(group, meds); editing = null },
            onDelete = { vm.delete(it); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun GroupCard(
    group: GroupWithMeds,
    doses: List<Dose>,
    onToggleMed: (Dose, Medicine) -> Unit,
    onToggleDose: (Dose) -> Unit,
    onEdit: () -> Unit,
    onCalendar: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = group.group.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = group.group.repeatRule().label(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onCalendar) { Text("カレンダー") }
                TextButton(onClick = onEdit) { Text("編集") }
            }
            if (doses.isEmpty()) {
                // 今日は飲まない日：中の薬を箇条書きで出すだけ
                group.meds.forEach { MedBullet(it) }
                Text(
                    "今日は飲まない日です",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            doses.forEachIndexed { i, dose ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                DoseChecklist(
                    dose = dose,
                    onToggleMed = { med -> onToggleMed(dose, med) },
                    onToggleAll = { onToggleDose(dose) },
                )
            }
        }
    }
}

@Composable
private fun Notice(text: String, button: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onClick) { Text(button) }
        }
    }
}
