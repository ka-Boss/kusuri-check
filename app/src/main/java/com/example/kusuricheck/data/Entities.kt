package com.example.kusuricheck.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * セット（グループ）。飲む時間と周期はセットで決め、中の薬はまとめて飲む。
 * times：飲む時間を "08:00,20:00" のようにカンマ区切りで持つ
 * repeat：飲む日の周期。"daily"（毎日）／"weekly:1,3,5"（曜日。1=月〜7=日）／"every:3:2026-12-26"（その日から3日ごと）
 * since：登録した日。これより前の日はカレンダーで「飲み忘れ」にしない
 */
@Entity(tableName = "med_groups")
data class MedGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val times: String,
    @ColumnInfo(defaultValue = "daily") val repeat: String = "daily",
    @ColumnInfo(defaultValue = "") val since: String = LocalDate.now().toString(),
) {
    fun timeList(): List<LocalTime> =
        times.split(",").filter { it.isNotBlank() }.map { LocalTime.parse(it.trim().substringBefore("=")) }
            .distinct().sorted()

    fun repeatRule(): Repeat = Repeat.parse(repeat)

    fun sinceDate(): LocalDate? = since.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** その日に飲む日か（登録より前の日は飲む日にしない） */
    fun isDue(date: LocalDate): Boolean {
        val s = sinceDate()
        return (s == null || !date.isBefore(s)) && repeatRule().isDue(date)
    }
}

/** セットの中の薬。名前と1回の錠数だけ持つ */
@Entity(tableName = "medicines")
data class Medicine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val name: String,
    @ColumnInfo(defaultValue = "1") val count: Int = 1,
)

/** 飲んだ記録。1日・1薬・1時刻につき1行（groupId は集計用） */
@Entity(tableName = "dose_logs", primaryKeys = ["medicineId", "date", "time"])
data class DoseLog(
    val groupId: Long,
    val medicineId: Long,
    val date: String, // 2026-12-26
    val time: String, // 08:00
    val takenAt: Long,
)

/** セットと、その中の薬 */
data class GroupWithMeds(val group: MedGroup, val meds: List<Medicine>) {
    /** 「ビタミンC 2錠・胃腸薬 1錠」 */
    fun medsText(): String = meds.joinToString("・") { "${it.name} ${it.count}錠" }
}

/** 画面とウィジェットに出す「その日の1回分」。takenMeds は飲んだ薬の ID */
data class Dose(
    val group: GroupWithMeds,
    val date: LocalDate,
    val time: LocalTime,
    val takenMeds: Set<Long>,
) {
    /** セットの薬を全部飲んだ */
    val taken: Boolean get() = group.meds.isNotEmpty() && group.meds.all { it.id in takenMeds }

    /** 一部だけ飲んだ */
    val partial: Boolean get() = !taken && group.meds.any { it.id in takenMeds }

    fun isTaken(med: Medicine): Boolean = med.id in takenMeds
}

/** カレンダーの1日の状態 */
enum class DayMark { NONE, ALL, PART, MISSED, PENDING }

/** 飲む日の周期 */
sealed class Repeat {
    abstract fun isDue(date: LocalDate): Boolean
    abstract fun encode(): String
    abstract fun label(): String

    data object Daily : Repeat() {
        override fun isDue(date: LocalDate) = true
        override fun encode() = "daily"
        override fun label() = "毎日"
    }

    /** 曜日を選ぶ（1=月〜7=日） */
    data class Weekly(val days: Set<Int>) : Repeat() {
        override fun isDue(date: LocalDate) = date.dayOfWeek.value in days
        override fun encode() = "weekly:" + days.sorted().joinToString(",")
        override fun label() = "毎週 " + days.sorted().joinToString("・") { WEEK[it - 1] }
    }

    /** start の日から n 日ごと */
    data class Every(val n: Int, val start: LocalDate) : Repeat() {
        override fun isDue(date: LocalDate): Boolean {
            val d = ChronoUnit.DAYS.between(start, date)
            return d >= 0 && d % n == 0L
        }
        override fun encode() = "every:$n:$start"
        override fun label() = "${n}日ごと"
    }

    companion object {
        val WEEK = listOf("月", "火", "水", "木", "金", "土", "日")

        fun parse(s: String): Repeat = runCatching {
            val p = s.split(":")
            when (p[0]) {
                "weekly" -> Weekly(p[1].split(",").map { it.toInt() }.filter { it in 1..7 }.toSet())
                    .takeIf { it.days.isNotEmpty() } ?: Daily
                "every" -> Every(p[1].toInt().coerceAtLeast(1), LocalDate.parse(p[2]))
                else -> Daily
            }
        }.getOrDefault(Daily)
    }
}
