package com.example.kusuricheck.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.kusuricheck.data.Repo
import com.example.kusuricheck.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** onReceive の中で suspend 関数を呼ぶための小道具 */
private fun BroadcastReceiver.launchAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

private fun Intent.groupAndTime(): Pair<Long, LocalTime>? {
    val id = getLongExtra(ReminderScheduler.EXTRA_GROUP_ID, -1)
    val time = getStringExtra(ReminderScheduler.EXTRA_TIME) ?: return null
    return if (id < 0) null else id to LocalTime.parse(time)
}

/** 予約した時刻が来た */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val (id, time) = intent.groupAndTime() ?: return
        launchAsync {
            val repo = Repo(context)
            val group = repo.groupWithMeds(id) ?: return@launchAsync
            if (time !in group.group.timeList()) return@launchAsync
            // 次に飲む日の同じ時刻を予約（早めに起きても今日の分を二重に予約しないよう1分あける）
            ReminderScheduler.schedule(context, group.group, time, ZonedDateTime.now().plusMinutes(1))
            // 今日が飲む日でない（周期を変えた直後など）か、もう飲んでいたら通知しない
            if (group.group.isDue(LocalDate.now()) && !repo.isTaken(id, time)) {
                Notifications.showReminder(context, group, time)
            }
        }
    }
}

/** 通知の「飲んだ」 */
class TakenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val (id, time) = intent.groupAndTime() ?: return
        launchAsync { Repo(context).setDoseTaken(id, time, true) }
    }
}

/** 再起動・アプリ更新・時刻変更・アラーム許可の変更 → 予約し直す */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        launchAsync {
            ReminderScheduler.scheduleAll(context)
            Widgets.updateAll(context)
        }
    }
}

/** 日付が変わった → ウィジェットを今日の表示に */
class DayChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        launchAsync {
            Widgets.updateAll(context)
            ReminderScheduler.scheduleDayChange(context)
        }
    }
}
