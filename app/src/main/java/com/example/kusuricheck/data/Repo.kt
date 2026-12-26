package com.example.kusuricheck.data

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.example.kusuricheck.reminder.Notifications
import com.example.kusuricheck.reminder.ReminderScheduler
import com.example.kusuricheck.widget.Widgets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** 画面・通知・ウィジェットから共通で使う窓口 */
class Repo(context: Context) {
    private val app = context.applicationContext
    private val dao = AppDatabase.get(app).dao()

    /** セットと中の薬 */
    fun groupsFlow(): Flow<List<GroupWithMeds>> =
        combine(dao.groupsFlow(), dao.medicinesFlow()) { groups, meds ->
            val byGroup = meds.groupBy { it.groupId }
            groups.map { GroupWithMeds(it, byGroup[it.id].orEmpty()) }
        }

    fun groupFlow(groupId: Long): Flow<GroupWithMeds?> =
        groupsFlow().map { list -> list.firstOrNull { it.group.id == groupId } }

    suspend fun groups(): List<MedGroup> = dao.groups()

    suspend fun groupWithMeds(id: Long): GroupWithMeds? =
        dao.group(id)?.let { GroupWithMeds(it, dao.medicinesOf(id)) }

    /** その日に飲む全回分（時刻順）と、どの薬を飲んだか */
    fun dosesFlow(date: LocalDate): Flow<List<Dose>> =
        combine(groupsFlow(), dao.logsFlow(date.toString())) { groups, logs ->
            val taken = logs.groupBy { "${it.groupId}_${it.time}" }.mapValues { e -> e.value.map { it.medicineId }.toSet() }
            groups.filter { it.group.isDue(date) }.flatMap { g ->
                g.group.timeList().map { t -> Dose(g, date, t, taken["${g.group.id}_$t"].orEmpty()) }
            }.sortedWith(compareBy({ it.time }, { it.group.group.name }))
        }

    /** カレンダー：その月の各日の状態 */
    fun monthFlow(groupId: Long, month: YearMonth): Flow<Map<LocalDate, DayMark>> =
        combine(
            groupFlow(groupId),
            dao.logsBetweenFlow(groupId, month.atDay(1).toString(), month.atEndOfMonth().toString()),
        ) { g, logs ->
            val today = LocalDate.now()
            val times = g?.group?.timeList().orEmpty().map { it.toString() }.toSet()
            val medIds = g?.meds.orEmpty().map { it.id }.toSet()
            // 飲む回数は「時間の数 × 薬の数」。記録も今ある時間・薬の分だけ数える
            val takenByDay = logs.filter { it.time in times && it.medicineId in medIds }
                .groupBy { it.date }.mapValues { it.value.size }
            (1..month.lengthOfMonth()).associate { d ->
                val date = month.atDay(d)
                val due = g != null && g.group.isDue(date)
                val expected = if (due) times.size * medIds.size else 0
                val taken = takenByDay[date.toString()] ?: 0
                date to when {
                    taken > 0 && taken >= expected -> DayMark.ALL
                    taken > 0 -> DayMark.PART
                    expected == 0 -> DayMark.NONE
                    // ひとつもチェックがない日は、今日も含めて赤。まだ来ていない日は色なし
                    !date.isAfter(today) -> DayMark.MISSED
                    else -> DayMark.PENDING
                }
            }
        }

    /** その回の薬を全部飲んだか */
    suspend fun isTaken(groupId: Long, time: LocalTime, date: LocalDate = LocalDate.now()): Boolean {
        val meds = dao.medicinesOf(groupId).map { it.id }.toSet()
        val taken = dao.takenMedIds(groupId, date.toString(), time.toString()).toSet()
        return meds.isNotEmpty() && taken.containsAll(meds)
    }

    /** 薬1つの記録をつける／外す */
    suspend fun setMedTaken(groupId: Long, medicineId: Long, time: LocalTime, taken: Boolean, date: LocalDate = LocalDate.now()) {
        if (taken) {
            dao.insertLogs(listOf(DoseLog(groupId, medicineId, date.toString(), time.toString(), System.currentTimeMillis())))
        } else {
            dao.deleteLog(medicineId, date.toString(), time.toString())
        }
        afterChange(groupId, time, date)
    }

    /** その回の薬をまとめて記録する／外す（通知の「飲んだ」・カードの「全部飲んだ」） */
    suspend fun setDoseTaken(groupId: Long, time: LocalTime, taken: Boolean, date: LocalDate = LocalDate.now()) {
        if (taken) {
            val now = System.currentTimeMillis()
            dao.insertLogs(dao.medicinesOf(groupId).map { DoseLog(groupId, it.id, date.toString(), time.toString(), now) })
        } else {
            dao.deleteLogsAt(groupId, date.toString(), time.toString())
        }
        afterChange(groupId, time, date)
    }

    /** ウィジェットの行をタップ：全部飲んでいたら外す、そうでなければ全部つける */
    suspend fun toggleDose(groupId: Long, time: LocalTime, date: LocalDate = LocalDate.now()) {
        setDoseTaken(groupId, time, !isTaken(groupId, time, date), date)
    }

    /** 全部飲んだら今日の通知を消し、ウィジェットを描き直す */
    private suspend fun afterChange(groupId: Long, time: LocalTime, date: LocalDate) {
        if (date == LocalDate.now() && isTaken(groupId, time, date)) {
            NotificationManagerCompat.from(app).cancel(Notifications.notificationId(groupId, time))
        }
        Widgets.updateAll(app)
    }

    /** セットを保存する。古い時刻の通知予約を消してから、新しい時刻で予約し直す */
    suspend fun save(group: MedGroup, meds: List<Medicine>): Long {
        val old = if (group.id != 0L) dao.group(group.id) else null
        old?.timeList()?.forEach { ReminderScheduler.cancel(app, group.id, it) }
        val id = if (group.id == 0L) dao.insertGroup(group) else group.id.also { dao.updateGroup(group) }
        dao.replaceMedicines(id, meds)
        val saved = group.copy(id = id)
        saved.timeList().forEach { ReminderScheduler.schedule(app, saved, it) }
        Widgets.updateAll(app)
        return id
    }

    suspend fun delete(group: MedGroup) {
        group.timeList().forEach { ReminderScheduler.cancel(app, group.id, it) }
        dao.deleteLogs(group.id)
        dao.deleteMedicinesOf(group.id)
        dao.deleteGroup(group.id)
        Widgets.updateAll(app)
    }
}
