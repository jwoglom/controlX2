package com.jwoglom.controlx2.db.historylog

import com.jwoglom.pumpx2.pump.messages.response.historyLog.BolusCompletedHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.BolusDeliveryHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.ControlIQPcmChangeHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HistoryLogParser
import com.jwoglom.pumpx2.pump.messages.response.historyLog.UnknownHistoryLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HistoryLogItemTest {
    @Before
    fun clearHistoryLogCache() {
        itemLruCache.evictAll()
    }

    @Test
    fun parse_usesStoredTypeIdForBolusDeliveryHistoryLog() {
        val message = BolusDeliveryHistoryLog(
            1_000L,
            4_242L,
            123,
            1,
            setOf(BolusDeliveryHistoryLog.BolusType.FOOD1),
            BolusDeliveryHistoryLog.BolusSource.QUICK_BOLUS,
            0,
            1_500,
            0,
            0,
            0,
            1_500
        )

        val parsed = HistoryLogItem(message).parse()

        assertTrue(parsed is BolusDeliveryHistoryLog)
        assertEquals(1_500, (parsed as BolusDeliveryHistoryLog).deliveredTotal)
    }

    @Test
    fun parse_usesStoredTypeIdForBolusCompletedHistoryLog() {
        val message = BolusCompletedHistoryLog(
            1_000L,
            4_243L,
            321,
            1,
            1.2f,
            1.5f,
            0.4f
        )

        val parsed = HistoryLogItem(message).parse()

        assertTrue(parsed is BolusCompletedHistoryLog)
    }

    /** A made-up 26-byte record as the pump sends it: type, pump time, sequence number, empty body. */
    private fun record(typeId: Int, seqId: Long): ByteArray =
        ByteBuffer.allocate(26).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(typeId.toShort()).putInt(1_000).putInt(seqId.toInt()).array()

    @Test
    fun typeId_isTheRecordsOwnWhenPumpX2HasNoClassForIt() {
        // PumpX2 reads 327 as 71, a profile list.
        val item = HistoryLogItem(HistoryLogParser.parse(record(327, 4_244L)))

        assertEquals(327, item.typeId)
        assertEquals(4_244L, item.seqId)
    }

    @Test
    fun typeId_isTheRecordsOwnFrom128To255() {
        // PumpX2 reads 230 as 486.
        val item = HistoryLogItem(HistoryLogParser.parse(record(230, 4_245L)))

        assertEquals(230, item.typeId)
        assertTrue(item.parse() is ControlIQPcmChangeHistoryLog)
    }

    @Test
    fun typeId_isUnchangedForATypePumpX2Reads() {
        assertEquals(280, HistoryLogItem(HistoryLogParser.parse(record(280, 4_246L))).typeId)
        assertEquals(20, HistoryLogItem(HistoryLogParser.parse(record(20, 4_247L))).typeId)
        assertEquals(399, HistoryLogItem(HistoryLogParser.parse(record(399, 4_248L))).typeId)
    }

    @Test
    fun typeId_leavesOutTheHeadersTopFourBits() {
        // A G7 reading (399) as the pump sends it, with a bit set above the type.
        assertEquals(399, HistoryLogItem(HistoryLogParser.parse(record(0x1000 or 399, 4_251L))).typeId)
    }

    @Test
    fun typeId_isTheRecordsOwnWhenInsertedForAPump() = runBlocking {
        val repo = HistoryLogRepo(HistoryLogDummyDao(mutableListOf()))

        repo.insert(HistoryLogParser.parse(record(327, 4_249L)), 164)

        assertEquals(327, repo.getLatest(164).first()?.typeId)
    }

    @Test
    fun parse_isUnknownWhenPumpX2HasNoClassForTheType() {
        val cargo = record(327, 4_250L)

        val parsed = HistoryLogItem(HistoryLogParser.parse(cargo)).parse()

        assertTrue(parsed is UnknownHistoryLog)
        assertEquals(327, parsed.typeId())
        assertEquals(4_250L, parsed.sequenceNum)
        assertEquals(1_000L, parsed.pumpTimeSec)
        assertArrayEquals(cargo, parsed.cargo)
    }
}
