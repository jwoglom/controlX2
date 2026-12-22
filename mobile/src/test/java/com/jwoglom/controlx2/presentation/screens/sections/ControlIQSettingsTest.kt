package com.jwoglom.controlx2.presentation.screens.sections

import com.jwoglom.pumpx2.shared.Hex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Bytes: on/off, weight in pounds (2, low byte first), unit (1 = pounds), daily insulin, changed settings. */
class ControlIQSettingsTest {
    private val on = ControlIQSettings(enabled = true, weightLbs = 150, totalDailyInsulin = 75)
    private val off = on.copy(enabled = false)

    private fun sent(before: ControlIQSettings, after: ControlIQSettings) =
        changeControlIQSettingsRequest(before, after)?.let { Hex.encodeHexString(it.cargo) }

    /** The same bytes as pumpX2's captures of Tandem's Mobi app. */
    @Test
    fun switchingOnOrOff() {
        assertEquals("019600014b01", sent(off, on))
        assertEquals("009600014b01", sent(on, off))
    }

    @Test
    fun weightOnly() {
        assertEquals("01a000014b02", sent(on, on.copy(weightLbs = 160)))
        assertEquals("00a000014b02", sent(off, off.copy(weightLbs = 160)))
        assertEquals("012c01014b02", sent(on, on.copy(weightLbs = 300)))
    }

    @Test
    fun totalDailyInsulinOnly() {
        assertEquals("019600013204", sent(on, on.copy(totalDailyInsulin = 50)))
        assertEquals("01960001c804", sent(on, on.copy(totalDailyInsulin = 200)))
    }

    @Test
    fun severalAtOnce() {
        assertEquals("01a000013206", sent(on, ControlIQSettings(true, 160, 50)))
        assertEquals("01a000014b03", sent(off, ControlIQSettings(true, 160, 75)))
        assertEquals("009600013205", sent(on, ControlIQSettings(false, 150, 50)))
        assertEquals("01a000013207", sent(off, ControlIQSettings(true, 160, 50)))
    }

    @Test
    fun nothingChanged_sendsNothing() {
        assertNull(sent(on, on))
    }

    @Test
    fun limits() {
        for (weight in listOf(20, 440)) assertNull(controlIQSettingsError(on, on.copy(weightLbs = weight)))
        for (weight in listOf(-1, 0, 19, 441, 65686)) {
            assertEquals("Weight must be 20 to 440 lbs", controlIQSettingsError(on, on.copy(weightLbs = weight)))
        }
        for (tdi in listOf(5, 200)) assertNull(controlIQSettingsError(on, on.copy(totalDailyInsulin = tdi)))
        for (tdi in listOf(-1, 0, 4, 201, 300)) {
            assertEquals(
                "Total daily insulin must be 5 to 200 units",
                controlIQSettingsError(on, on.copy(totalDailyInsulin = tdi)),
            )
        }
    }

    @Test
    fun neverConfiguredPump_needsBothValuesToTurnOn() {
        val unset = ControlIQSettings(enabled = false, weightLbs = 0, totalDailyInsulin = 0)
        assertEquals("Weight must be 20 to 440 lbs", controlIQSettingsError(unset, unset.copy(enabled = true)))
        assertEquals(
            "Total daily insulin must be 5 to 200 units",
            controlIQSettingsError(unset, unset.copy(enabled = true, weightLbs = 150)),
        )
        assertNull(controlIQSettingsError(unset, unset.copy(weightLbs = 150)))
        assertNull(controlIQSettingsError(unset.copy(enabled = true), unset))
    }

    @Test
    fun kilogramsBecomePounds() {
        assertEquals(154, weightInPounds(70, "kg"))
        assertEquals(150, weightInPounds(150, "lbs"))
        assertEquals(0, weightInPounds(0, "kg"))
    }
}
