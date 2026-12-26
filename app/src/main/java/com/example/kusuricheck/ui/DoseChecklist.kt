package com.example.kusuricheck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kusuricheck.data.Dose
import com.example.kusuricheck.data.Medicine

/**
 * 1回分（時間）の薬を箇条書きで並べ、薬ごとにチェックできるようにする。
 * enabled = false（先の日）のときは、チェックできない一覧だけ出す。
 */
@Composable
fun DoseChecklist(
    dose: Dose,
    onToggleMed: (Medicine) -> Unit,
    onToggleAll: () -> Unit,
    enabled: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(dose.time.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = when {
                    dose.taken -> "　✓ 全部飲んだ"
                    dose.partial -> "　△ 一部だけ"
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (enabled) {
                TextButton(onClick = onToggleAll) { Text(if (dose.taken) "取り消す" else "全部飲んだ") }
            }
        }
        dose.group.meds.forEach { med ->
            if (enabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onToggleMed(med) },
                ) {
                    Checkbox(checked = dose.isTaken(med), onCheckedChange = { onToggleMed(med) })
                    Text("${med.name}　${med.count}錠", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                MedBullet(med)
            }
        }
    }
}

/** チェックなしの箇条書き1行 */
@Composable
fun MedBullet(med: Medicine) {
    Text(
        "・${med.name}　${med.count}錠",
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}
