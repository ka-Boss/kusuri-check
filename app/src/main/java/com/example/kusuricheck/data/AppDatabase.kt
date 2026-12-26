package com.example.kusuricheck.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

@Database(entities = [MedGroup::class, Medicine::class, DoseLog::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MedDao

    companion object {
        /**
         * 薬ごとに時間を持つ形（v1・v2）から、セットごとに時間を持つ形（v3）へ。
         * 今までの薬は、1つずつ同じ名前のセットにする（記録もそのセットに移す）。
         */
        private fun toGroups(db: SupportSQLiteDatabase, hasRepeat: Boolean) {
            val today = LocalDate.now().toString()
            db.execSQL(
                "CREATE TABLE med_groups (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                    "times TEXT NOT NULL, repeat TEXT NOT NULL DEFAULT 'daily', since TEXT NOT NULL DEFAULT '')",
            )
            db.execSQL(
                "CREATE TABLE medicines_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, groupId INTEGER NOT NULL, " +
                    "name TEXT NOT NULL, count INTEGER NOT NULL DEFAULT 1)",
            )
            val cols = if (hasRepeat) "id, name, times, repeat" else "id, name, times, 'daily'"
            db.query(
                "SELECT $cols, (SELECT MIN(date) FROM dose_logs WHERE medicineId = medicines.id) FROM medicines",
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val name = c.getString(1)
                    // v2 は "08:00=2" の形。時間はセットへ、錠数は最初の時間のものを薬へ
                    val slots = c.getString(2).split(",").filter { it.isNotBlank() }
                    val times = slots.joinToString(",") { it.trim().substringBefore("=") }
                    val count = slots.firstOrNull()?.substringAfter("=", "1")?.toIntOrNull() ?: 1
                    val since = c.getString(4) ?: today
                    db.execSQL(
                        "INSERT INTO med_groups (id, name, times, repeat, since) VALUES (?, ?, ?, ?, ?)",
                        arrayOf<Any>(id, name, times, c.getString(3), since),
                    )
                    db.execSQL(
                        "INSERT INTO medicines_new (id, groupId, name, count) VALUES (?, ?, ?, ?)",
                        arrayOf<Any>(id, id, name, count),
                    )
                }
            }
            db.execSQL("DROP TABLE medicines")
            db.execSQL("ALTER TABLE medicines_new RENAME TO medicines")
            db.execSQL(
                "CREATE TABLE dose_logs_new (groupId INTEGER NOT NULL, date TEXT NOT NULL, time TEXT NOT NULL, " +
                    "takenAt INTEGER NOT NULL, PRIMARY KEY(groupId, date, time))",
            )
            db.execSQL("INSERT INTO dose_logs_new SELECT medicineId, date, time, takenAt FROM dose_logs")
            db.execSQL("DROP TABLE dose_logs")
            db.execSQL("ALTER TABLE dose_logs_new RENAME TO dose_logs")
        }

        private val MIGRATION_1_3 = object : Migration(1, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = toGroups(db, hasRepeat = false)
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = toGroups(db, hasRepeat = true)
        }

        /** 3→4：記録をセット単位から薬単位へ。今までの記録は、そのセットの薬それぞれの記録にする */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE dose_logs_new (groupId INTEGER NOT NULL, medicineId INTEGER NOT NULL, " +
                        "date TEXT NOT NULL, time TEXT NOT NULL, takenAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(medicineId, date, time))",
                )
                db.execSQL(
                    "INSERT INTO dose_logs_new (groupId, medicineId, date, time, takenAt) " +
                        "SELECT l.groupId, m.id, l.date, l.time, l.takenAt FROM dose_logs l " +
                        "JOIN medicines m ON m.groupId = l.groupId",
                )
                db.execSQL("DROP TABLE dose_logs")
                db.execSQL("ALTER TABLE dose_logs_new RENAME TO dose_logs")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kusuri.db",
                ).addMigrations(MIGRATION_1_3, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
            }
    }
}
