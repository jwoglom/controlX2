package com.jwoglom.controlx2.shared.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.TimeZone

class PumpTimeToLocalTzTest {
    private val originalTimeZone = TimeZone.getDefault()

    @After
    fun restoreTimeZone() = TimeZone.setDefault(originalTimeZone)

    private fun assertConverts(pumpClock: String, expectedUtc: String, now: String = expectedUtc) {
        val reported = LocalDateTime.parse(pumpClock).toInstant(ZoneOffset.UTC)
        assertEquals(Instant.parse(expectedUtc), pumpTimeToLocalTz(reported, Instant.parse(now)))
    }

    private fun useZone(id: String) = TimeZone.setDefault(TimeZone.getTimeZone(id))

    @Test
    fun summerEvent_sameInstantInSummerAndWinter() {
        useZone("America/New_York")
        assertConverts("2026-07-04T12:00:00", "2026-07-04T16:00:00Z")
        assertConverts("2026-07-04T12:00:00", "2026-07-04T16:00:00Z", now = "2026-12-22T12:00:00Z")
    }

    @Test
    fun winterEvent_sameInstantInWinterAndSummer() {
        useZone("America/New_York")
        assertConverts("2026-01-15T12:00:00", "2026-01-15T17:00:00Z")
        assertConverts("2026-01-15T12:00:00", "2026-01-15T17:00:00Z", now = "2026-07-04T12:00:00Z")
    }

    @Test
    fun hoursAroundSpringChange() {
        useZone("America/New_York")
        assertConverts("2026-03-08T01:59:00", "2026-03-08T06:59:00Z")
        assertConverts("2026-03-08T03:00:00", "2026-03-08T07:00:00Z")
        assertConverts("2026-03-08T05:30:00", "2026-03-08T09:30:00Z")
    }

    @Test
    fun hoursAroundAutumnChange() {
        useZone("America/New_York")
        assertConverts("2026-11-01T00:59:00", "2026-11-01T04:59:00Z")
        assertConverts("2026-11-01T02:00:00", "2026-11-01T07:00:00Z")
        assertConverts("2026-11-01T04:30:00", "2026-11-01T09:30:00Z")
    }

    @Test
    fun hoursAroundChanges_aheadOfUtc() {
        useZone("Europe/Berlin")
        assertConverts("2026-03-29T01:59:00", "2026-03-29T00:59:00Z")
        assertConverts("2026-03-29T03:00:00", "2026-03-29T01:00:00Z")
        assertConverts("2026-10-25T01:59:00", "2026-10-24T23:59:00Z")
        assertConverts("2026-10-25T03:00:00", "2026-10-25T02:00:00Z")
    }

    @Test
    fun skippedSpringHour_movesForward() {
        useZone("America/New_York")
        assertConverts("2026-03-08T02:30:00", "2026-03-08T07:30:00Z")
    }

    @Test
    fun repeatedAutumnHour_currentEventsStayCurrent() {
        useZone("America/New_York")
        assertConverts("2026-11-01T01:30:00", "2026-11-01T05:30:00Z")
        assertConverts("2026-11-01T01:30:00", "2026-11-01T06:30:00Z")
        // Pump clock ten minutes fast, during the second pass.
        assertConverts("2026-11-01T01:30:00", "2026-11-01T06:30:00Z", now = "2026-11-01T06:20:00Z")
    }

    @Test
    fun repeatedAutumnHour_oldEventsUseSecondPass() {
        useZone("America/New_York")
        assertConverts("2026-11-01T01:30:00", "2026-11-01T06:30:00Z", now = "2026-12-22T12:00:00Z")
    }

    @Test
    fun zoneWithoutClockChanges() {
        useZone("America/Phoenix")
        assertConverts("2026-07-04T12:00:00", "2026-07-04T19:00:00Z", now = "2026-12-22T12:00:00Z")
        assertConverts("2026-01-15T12:00:00", "2026-01-15T19:00:00Z", now = "2026-07-04T12:00:00Z")
    }
}
