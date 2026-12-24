package com.jwoglom.controlx2.db.historylog

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.jwoglom.controlx2.db.util.Converters
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HistoryLogParser


@Database(entities = [HistoryLogItem::class], version = 4, exportSchema = false)
@TypeConverters(Converters::class)
abstract class HistoryLogDatabase : RoomDatabase() {
    abstract fun historyLogDao(): HistoryLogDao

    companion object {
        @Volatile
        private var INSTANCE: HistoryLogDatabase? = null

        fun getDatabase(context: Context): HistoryLogDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                        context.applicationContext,
                        HistoryLogDatabase::class.java,
                        HistoryLogTable
                    ).addMigrations(*HistoryLogMigrations)
                    .build()
                INSTANCE = instance
                return instance
            }
        }
    }
}

val HistoryLogMigrations: Array<Migration> get() = arrayOf(DbMigration1_2, DbMigration2_3, DbMigration3_4)

val DbMigration1_2: Migration = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE $HistoryLogTable "
                + " ADD COLUMN pumpTime INTEGER NOT NULL DEFAULT(0)");
    }
}

val DbMigration2_3: Migration = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Add the raw pump clock column (local wall-clock seconds since 2008-01-01).
        database.execSQL(
            "ALTER TABLE $HistoryLogTable ADD COLUMN pumpTimeSec INTEGER NOT NULL DEFAULT 0"
        )
        // Backfill from the existing pumpTime column. pumpTime is stored as fake-UTC
        // epoch millis by Room's TypeConverter, where:
        //   storedMillis = (pumpTimeSec + JANUARY_1_2008_UNIX_EPOCH) * 1000
        // So: pumpTimeSec = (storedMillis / 1000) - 1199145600
        database.execSQL(
            "UPDATE $HistoryLogTable SET pumpTimeSec = (pumpTime / 1000) - 1199145600"
        )
    }
}

val DbMigration3_4: Migration = object : Migration(3, 4) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // PumpX2 before 1.9.5 read some records as another type with the same low byte, and they were
        // stored under it. Relabel those from the record's own header.
        val mislabeled = mutableListOf<LongArray>()
        database.query("SELECT seqId, pumpSid, typeId, cargo FROM $HistoryLogTable").use {
            while (it.moveToNext()) {
                val typeId = HistoryLogParser.typeIdOf(it.getBlob(3))
                if (typeId != it.getInt(2)) {
                    mislabeled.add(longArrayOf(typeId.toLong(), it.getLong(0), it.getLong(1)))
                }
            }
        }
        database.compileStatement(
            "UPDATE $HistoryLogTable SET typeId = ? WHERE seqId = ? AND pumpSid = ?"
        ).use { update ->
            mislabeled.forEach { row ->
                row.forEachIndexed { i, value -> update.bindLong(i + 1, value) }
                update.executeUpdateDelete()
            }
        }
    }
}
