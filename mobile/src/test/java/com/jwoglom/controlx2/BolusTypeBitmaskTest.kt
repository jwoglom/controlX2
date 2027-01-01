package com.jwoglom.controlx2

import com.jwoglom.pumpx2.pump.messages.response.historyLog.BolusDeliveryHistoryLog.BolusType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the bits that sendServiceBolusRequest (phone and watch MainActivity) puts
 * in InitiateBolusRequest's bolus type bitmask. pumpX2 has renamed these enum
 * values before (FOOD2 -> CORRECTION, FOOD1 -> NOW, CORRECTION -> LATER,
 * EXTENDED -> OVERRIDE in 1.9.3)
 * without changing the bits ControlX2 means to send; a future renumbering must
 * fail here instead of silently changing what goes to the pump.
 */
class BolusTypeBitmaskTest {
    @Test
    fun baseBolusIsBit8() {
        assertEquals(8, BolusType.toBitmask(BolusType.CORRECTION))
    }

    @Test
    fun carbsAddBit1() {
        assertEquals(9, BolusType.toBitmask(BolusType.CORRECTION, BolusType.NOW))
    }

    @Test
    fun correctionAddsBit2() {
        assertEquals(10, BolusType.toBitmask(BolusType.CORRECTION, BolusType.LATER))
    }

    @Test
    fun carbsAndCorrection() {
        assertEquals(11, BolusType.toBitmask(BolusType.CORRECTION, BolusType.NOW, BolusType.LATER))
    }

    @Test
    fun extendedAddsBit4() {
        // 12 is what Tandem's own app sends for an extended bolus in pumpX2's captures.
        assertEquals(12, BolusType.toBitmask(BolusType.CORRECTION, BolusType.OVERRIDE))
    }
}
