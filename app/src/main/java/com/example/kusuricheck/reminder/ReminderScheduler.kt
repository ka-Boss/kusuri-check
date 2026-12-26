package com.example.kusuricheck.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.kusuricheck.data.MedGroup
import com.example.kusuricheck.data.Repo
import java.time.LocalTime
import java.time.ZonedDateTime

/** セットごと・時刻ごとに AlarmManager で次の1回を予約する */
object ReminderScheduler {
    const val ACTION_REMIND = "com.example.kusuricheck.REMIND"
    const val EXTRA_GROUP_ID = "groupId"
    const val EXTRA_TIME = "time"

    /** セット ID と時刻から、重ならない番号を作る（PendingIntent と通知の ID に使う） */
    fun requestCode(groupId: Long, time: LocalTime): Int =
        (groupId * 1440 + time.hour * 60 + time.minute).toInt()

    /** 正確な時刻で予約できるか（Android 12 以降は「アラームとリマインダー」の許可が要る） */
    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** 次にその時刻が来る日時。after より後で一番近いもの */
    fun nextTrigger(time: LocalTime, after: ZonedDateTime = ZonedDateTime.now()): Long {
        var t = after.with(time).withSecond(0).withNano(0)
        if (!t.isAfter(after)) t = t.plusDays(1)
        return t.toInstant().toEpochMilli()
    }

    /** 飲む日（周期）に合う日のうち、after より後で一番近いその時刻。1年先まで無ければ null */
    fun nextTrigger(group: MedGroup, time: LocalTime, after: ZonedDateTime = ZonedDateTime.now()): Long? {
        val start = after.toLocalDate()
        for (d in 0..366L) {
            val date = start.plusDays(d)
            if (!group.isDue(date)) continue
            val t = date.atTime(time).atZone(after.zone)
            if (t.isAfter(after)) return t.toInstant().toEpochMilli()
        }
        return null
    }

    private fun pendingIntent(context: Context, groupId: Long, time: LocalTime, flags: Int): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra(EXTRA_GROUP_ID, groupId)
            putExtra(EXTRA_TIME, time.toString())
        }
        return PendingIntent.getBroadcast(
            context, requestCode(groupId, time), intent, flags or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, group: MedGroup, time: LocalTime, after: ZonedDateTime = ZonedDateTime.now()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = nextTrigger(group, time, after) ?: return
        val pi = pendingIntent(context, group.id, time, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            // 許可がないときは「だいたいその時刻」で出す（数分〜遅れることがある）
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(context: Context, groupId: Long, time: LocalTime) {
        val pi = pendingIntent(context, groupId, time, PendingIntent.FLAG_NO_CREATE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pi)
        pi.cancel()
    }

    /** 全部のセットを予約し直す（起動時・再起動後・時刻変更後・許可が変わったとき） */
    suspend fun scheduleAll(context: Context) {
        Repo(context).groups().forEach { g ->
            g.timeList().forEach { schedule(context, g, it) }
        }
        scheduleDayChange(context)
    }

    /** 日付が変わったらウィジェットを「今日」に切り替えるための予約 */
    fun scheduleDayChange(context: Context) {
        val intent = Intent(context, DayChangeReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = nextTrigger(LocalTime.of(0, 0)) + 5_000
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}
