package com.example.kusuricheck.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.kusuricheck.R
import com.example.kusuricheck.data.GroupWithMeds
import com.example.kusuricheck.ui.MainActivity
import java.time.LocalTime

object Notifications {
    private const val CHANNEL_ID = "reminder"
    const val ACTION_TAKEN = "com.example.kusuricheck.TAKEN"

    fun notificationId(groupId: Long, time: LocalTime): Int = ReminderScheduler.requestCode(groupId, time)

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "飲む時間の通知", NotificationManager.IMPORTANCE_HIGH)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun showReminder(context: Context, group: GroupWithMeds, time: LocalTime) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val id = notificationId(group.group.id, time)

        // 通知をタップ → アプリを開く
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // 「飲んだ」ボタン → セットをまとめて記録して通知を消す
        val takenIntent = Intent(context, TakenReceiver::class.java).apply {
            action = ACTION_TAKEN
            putExtra(ReminderScheduler.EXTRA_GROUP_ID, group.group.id)
            putExtra(ReminderScheduler.EXTRA_TIME, time.toString())
        }
        val taken = PendingIntent.getBroadcast(
            context, id, takenIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val text = "$time の分：${group.medsText()}"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${group.group.name}を飲む時間です")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "飲んだ", taken)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
