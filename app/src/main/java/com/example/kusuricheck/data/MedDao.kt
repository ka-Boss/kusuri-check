package com.example.kusuricheck.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MedDao {
    // セット
    @Query("SELECT * FROM med_groups ORDER BY id")
    fun groupsFlow(): Flow<List<MedGroup>>

    @Query("SELECT * FROM med_groups ORDER BY id")
    suspend fun groups(): List<MedGroup>

    @Query("SELECT * FROM med_groups WHERE id = :id")
    suspend fun group(id: Long): MedGroup?

    @Insert
    suspend fun insertGroup(group: MedGroup): Long

    @Update
    suspend fun updateGroup(group: MedGroup)

    @Query("DELETE FROM med_groups WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    // 薬
    @Query("SELECT * FROM medicines ORDER BY id")
    fun medicinesFlow(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines WHERE groupId = :groupId ORDER BY id")
    suspend fun medicinesOf(groupId: Long): List<Medicine>

    @Insert
    suspend fun insertMedicine(med: Medicine): Long

    @Update
    suspend fun updateMedicine(med: Medicine)

    @Query("DELETE FROM medicines WHERE id = :id")
    suspend fun deleteMedicine(id: Long)

    @Query("DELETE FROM medicines WHERE groupId = :groupId")
    suspend fun deleteMedicinesOf(groupId: Long)

    /** セットの中の薬を入れ替える。残す薬は ID をそのまま使う（薬ごとの記録が切れないように） */
    @Transaction
    suspend fun replaceMedicines(groupId: Long, meds: List<Medicine>) {
        val keep = meds.filter { it.id != 0L }.map { it.id }.toSet()
        medicinesOf(groupId).filter { it.id !in keep }.forEach {
            deleteLogsOfMedicine(it.id)
            deleteMedicine(it.id)
        }
        meds.forEach { m ->
            val row = m.copy(groupId = groupId)
            if (row.id == 0L) insertMedicine(row) else updateMedicine(row)
        }
    }

    // 飲んだ記録
    @Query("SELECT * FROM dose_logs WHERE date = :date")
    fun logsFlow(date: String): Flow<List<DoseLog>>

    @Query("SELECT * FROM dose_logs WHERE groupId = :groupId AND date BETWEEN :from AND :to")
    fun logsBetweenFlow(groupId: Long, from: String, to: String): Flow<List<DoseLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<DoseLog>)

    @Query("DELETE FROM dose_logs WHERE medicineId = :medicineId AND date = :date AND time = :time")
    suspend fun deleteLog(medicineId: Long, date: String, time: String)

    @Query("DELETE FROM dose_logs WHERE groupId = :groupId AND date = :date AND time = :time")
    suspend fun deleteLogsAt(groupId: Long, date: String, time: String)

    @Query("SELECT medicineId FROM dose_logs WHERE groupId = :groupId AND date = :date AND time = :time")
    suspend fun takenMedIds(groupId: Long, date: String, time: String): List<Long>

    @Query("DELETE FROM dose_logs WHERE medicineId = :medicineId")
    suspend fun deleteLogsOfMedicine(medicineId: Long)

    @Query("DELETE FROM dose_logs WHERE groupId = :groupId")
    suspend fun deleteLogs(groupId: Long)
}
