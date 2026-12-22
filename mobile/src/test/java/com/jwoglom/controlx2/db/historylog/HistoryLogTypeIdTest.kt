package com.jwoglom.controlx2.db.historylog

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jwoglom.controlx2.util.HistoryLogFetcher
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HistoryLogParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Each stored record has the type in its own header, whatever PumpX2 read it as. All records are made up. */
@RunWith(RobolectricTestRunner::class)
class HistoryLogTypeIdTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val sid = 164

    private fun record(typeId: Int, seqId: Long): ByteArray =
        ByteBuffer.allocate(26).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(typeId.toShort()).putInt(1_000).putInt(seqId.toInt()).array()

    @Test
    fun aFetchedRecordIsStoredUnderItsOwnType() = runBlocking {
        val repo = HistoryLogRepo(HistoryLogDummyDao(mutableListOf()))
        val fetcher = HistoryLogFetcher(historyLogRepo = repo, pumpSid = sid, commandSender = { _, _ -> })

        fetcher.onStreamResponse(HistoryLogParser.parse(record(327, 1)))
        fetcher.onStreamResponse(HistoryLogParser.parse(record(280, 2)))

        assertEquals(listOf(327, 280), repo.getAll(sid).first().map { it.typeId })
    }

    @Test
    fun upgradingRelabelsTheRecordsStoredUnderAnotherType() = runBlocking {
        // seqId, pumpSid, the type version 3 stored, the first two bytes of the record's header
        val rows = listOf(
            listOf(1, sid, 71, 327),
            listOf(2, sid, 486, 230),
            listOf(3, sid, 280, 280),
            listOf(4, sid, 71, 71),
            listOf(1, 165, 2, 258),
            listOf(2, 165, 399, 399),
            // A G7 reading with a bit set above the type: it stays 399.
            listOf(3, 165, 399, 0x1000 or 399),
        )
        context.openOrCreateDatabase(HistoryLogTable, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL(
                "CREATE TABLE $HistoryLogTable (seqId INTEGER NOT NULL, pumpSid INTEGER NOT NULL, " +
                    "typeId INTEGER NOT NULL, cargo BLOB NOT NULL, pumpTimeSec INTEGER NOT NULL, " +
                    "pumpTime INTEGER NOT NULL, addedTime INTEGER NOT NULL, PRIMARY KEY(seqId, pumpSid))"
            )
            rows.forEach { (seqId, pumpSid, stored, own) ->
                db.execSQL(
                    "INSERT INTO $HistoryLogTable VALUES (?, ?, ?, ?, 1000, 2000, 3000)",
                    arrayOf<Any>(seqId, pumpSid, stored, record(own, seqId.toLong())),
                )
            }
            db.version = 3
        }

        // Not getDatabase: it keeps the first database any test in this JVM opened.
        val db = Room.databaseBuilder(context, HistoryLogDatabase::class.java, HistoryLogTable)
            .addMigrations(*HistoryLogMigrations).build()
        try {
            val upgraded = rows.map { it[1] }.distinct().flatMap { db.historyLogDao().getAll(it).first() }

            assertEquals(rows.map { listOf(it[0], it[1], it[3] and 0xFFF) }, upgraded.map { listOf(it.seqId.toInt(), it.pumpSid, it.typeId) })
            upgraded.zip(rows).forEach { (item, row) ->
                assertArrayEquals(record(row[3], item.seqId), item.cargo)
                assertEquals(1000L, item.pumpTimeSec)
            }
        } finally {
            db.close()
        }
    }
}
