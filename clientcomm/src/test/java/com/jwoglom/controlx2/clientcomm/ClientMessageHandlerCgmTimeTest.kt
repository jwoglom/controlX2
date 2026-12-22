package com.jwoglom.controlx2.clientcomm

import com.jwoglom.controlx2.shared.MessagePaths
import com.jwoglom.controlx2.shared.PumpMessageSerializer
import com.jwoglom.controlx2.shared.enums.GlucoseUnit
import com.jwoglom.pumpx2.pump.messages.helpers.Dates
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentEGVGuiDataResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

class ClientMessageHandlerCgmTimeTest {
    private val originalTimeZone = TimeZone.getDefault()
    private var now: Instant = Instant.EPOCH
    private var stored: Pair<String, Instant>? = null
    private val scope = CoroutineScope(Job())

    private val handler = ClientMessageHandler(
        stateStore = object : ClientStateStore {
            override var connectionState = ClientConnectionState.UNKNOWN
            override fun updatePumpBattery(value: String, timestamp: Instant) {}
            override fun updatePumpIOB(value: String, timestamp: Instant) {}
            override fun updateCgmReading(value: String, timestamp: Instant) {
                stored = Pair(value, timestamp)
            }
            override fun updateGlucoseUnit(unit: GlucoseUnit) {}
        },
        sideEffects = object : ClientSideEffects {
            override fun onConnectionStateChanged(state: ClientConnectionState) {}
            override fun onPumpDataUpdated(key: String) {}
            override fun onGlucoseUnitUpdated() {}
            override fun onOpenActivityRequested() {}
            override fun onBolusBlockedSignature() {}
            override fun onBolusNotEnabled() {}
        },
        scope = scope,
        clock = object : Clock() {
            override fun instant() = now
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: ZoneId?) = this
        },
    )

    @After
    fun restoreTimeZone() = TimeZone.setDefault(originalTimeZone)

    private fun useZone(id: String) = TimeZone.setDefault(TimeZone.getTimeZone(id))

    /** Delivers a reading as the pump host sends it and returns the time stored for it. */
    private fun receive(pumpClock: String, at: String): String {
        now = Instant.parse(at)
        stored = null
        val seconds = LocalDateTime.parse(pumpClock).toEpochSecond(ZoneOffset.UTC) -
            Dates.JANUARY_1_2008_UNIX_EPOCH
        handler.handleMessage(
            MessagePaths.TO_CLIENT_SERVICE_RECEIVE_MESSAGE,
            PumpMessageSerializer.toBytes(CurrentEGVGuiDataResponse(seconds, 120, 1, 0)),
        )
        runBlocking { scope.coroutineContext.job.children.forEach { it.join() } }
        assertEquals("120", stored?.first)
        return stored!!.second.toString()
    }

    @Test
    fun westOfUtc() {
        useZone("America/New_York")
        assertEquals("2026-12-22T17:00:00Z", receive("2026-12-22T12:00:00", at = "2026-12-22T17:02:00Z"))
        assertEquals("2026-07-04T16:00:00Z", receive("2026-07-04T12:00:00", at = "2026-07-04T16:02:00Z"))
    }

    @Test
    fun eastOfUtc() {
        useZone("Europe/Berlin")
        assertEquals("2026-12-22T11:00:00Z", receive("2026-12-22T12:00:00", at = "2026-12-22T11:02:00Z"))
    }

    @Test
    fun farEastOfUtc() {
        useZone("Australia/Sydney")
        assertEquals("2026-12-22T01:00:00Z", receive("2026-12-22T12:00:00", at = "2026-12-22T01:02:00Z"))
    }

    @Test
    fun oldReading_keepsItsAgeAcrossSpringChange() {
        useZone("America/New_York")
        assertEquals("2026-03-08T06:55:00Z", receive("2026-03-08T01:55:00", at = "2026-03-08T06:57:00Z"))
        assertEquals("2026-03-08T06:55:00Z", receive("2026-03-08T01:55:00", at = "2026-03-08T07:30:00Z"))
    }

    @Test
    fun repeatedAutumnHour_oldReadingStaysOld() {
        useZone("America/New_York")
        assertEquals("2026-11-01T05:30:00Z", receive("2026-11-01T01:30:00", at = "2026-11-01T05:32:00Z"))
        // An hour later the clock reads 1:32 again, and the pump still has the same reading.
        assertEquals("2026-11-01T05:30:00Z", receive("2026-11-01T01:30:00", at = "2026-11-01T06:32:00Z"))
        assertEquals("2026-11-01T06:35:00Z", receive("2026-11-01T01:35:00", at = "2026-11-01T06:37:00Z"))
    }
}
