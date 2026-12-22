package com.jwoglom.controlx2.db.historylog

import android.util.LruCache
import androidx.room.Entity
import androidx.room.Ignore
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HistoryLogParser
import com.jwoglom.pumpx2.pump.messages.response.historyLog.UnknownHistoryLog
import com.jwoglom.pumpx2.pump.messages.helpers.Bytes
import com.jwoglom.pumpx2.pump.messages.helpers.Dates
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

val itemLruCache = LruCache<Pair<Long, Int>, HistoryLog>(500)

const val HistoryLogTable = "pumpdata_historylog"

/**
 * The type in the header of a raw record. Use this instead of [HistoryLog.typeId], which is another
 * type with the same low byte when PumpX2 has no class for the record's own, and for some from 128 to 255.
 */
fun headerTypeId(cargo: ByteArray): Int = Bytes.readShort(cargo, 0) and 0xFFF

@Entity(
    tableName = HistoryLogTable,
    primaryKeys = ["seqId", "pumpSid"]
)
class HistoryLogItem(
    val seqId: Long,
    // pumpSid is the short pump serial: the final 3 digits of the serial number from the BT device name
    val pumpSid: Int = 0,
    val typeId: Int,
    val cargo: ByteArray,
    // Raw pump clock: local wall-clock seconds since 2008-01-01 00:00:00 as reported by the pump.
    val pumpTimeSec: Long = 0,
    @Deprecated("Replaced with pumpTimeSec. This field has ambiguous timezone encoding.")
    val pumpTime: LocalDateTime,
    val addedTime: LocalDateTime = LocalDateTime.now()
) {

    constructor(message: HistoryLog, addedTime: LocalDateTime = LocalDateTime.now()) : this(
        seqId=message.sequenceNum,
        pumpSid=0,
        typeId=headerTypeId(message.cargo),
        cargo=message.cargo,
        pumpTimeSec=message.pumpTimeSec,
        pumpTime=LocalDateTime.ofInstant(message.pumpTimeSecInstant, ZoneId.systemDefault()),
        addedTime=addedTime
    )

    /**
     * Derive local wall-clock time from [pumpTimeSec].
     * Use this instead of the deprecated [pumpTime] field.
     */
    @Ignore
    fun pumpTimeLocal(): LocalDateTime =
        LocalDateTime.ofEpochSecond(
            pumpTimeSec + Dates.JANUARY_1_2008_UNIX_EPOCH, 0, ZoneOffset.UTC
        )

    @Ignore
    fun parse(): HistoryLog {
        itemLruCache[Pair(seqId, pumpSid)]?.let {
            return it
        }
        val cachedObj = try {
            // HistoryLogParser.parse would read a type it has no class for as the one with its low byte.
            val historyLogClass = HistoryLogParser.LOG_MESSAGE_IDS[typeId] ?: UnknownHistoryLog::class.java
            val historyLog = historyLogClass.getDeclaredConstructor().newInstance()
            historyLog.parse(cargo)
            historyLog
        } catch (_: Exception) {
            HistoryLogParser.parse(cargo)
        }
        itemLruCache.put(Pair(seqId, pumpSid), cachedObj)
        return cachedObj
    }
}
