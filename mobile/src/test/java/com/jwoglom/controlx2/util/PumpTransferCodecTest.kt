package com.jwoglom.controlx2.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PumpTransferCodecTest {
    private val now = 1_800_000_000_000L
    private val secretHex = "00112233445566778899aabbccddeeff"

    private fun payload(
        mode: PumpTransferMode = PumpTransferMode.CONTINUE,
        mac: String = "AA:BB:CC:DD:EE:FF",
        pairingCodeType: String = "SHORT_6CHAR",
        pairingCode: String? = "123456",
        secret: String? = secretHex,
        model: String? = "Tandem Mobi",
        createdAtMs: Long = now,
        expiresAtMs: Long = now + PumpTransferCodec.DEFAULT_VALIDITY_MS,
    ) = PumpTransferPayload(mode, mac, pairingCodeType, pairingCode, secret, model, createdAtMs, expiresAtMs)

    private fun decodeOk(text: String, at: Long = now): PumpTransferPayload {
        val result = PumpTransferCodec.decode(text, at)
        assertTrue("expected Ok but got $result", result is PumpTransferCodec.DecodeResult.Ok)
        return (result as PumpTransferCodec.DecodeResult.Ok).payload
    }

    private fun decodeError(text: String, at: Long = now): String {
        val result = PumpTransferCodec.decode(text, at)
        assertTrue("expected Error but got $result", result is PumpTransferCodec.DecodeResult.Error)
        return (result as PumpTransferCodec.DecodeResult.Error).message
    }

    @Test
    fun continue_roundTrip() {
        val original = payload()
        assertEquals(original, decodeOk(PumpTransferCodec.encode(original)))
    }

    @Test
    fun continue_long16CharPumpNeedsNoSecret() {
        val original = payload(pairingCodeType = "LONG_16CHAR", pairingCode = "abcdefghijklmnop", secret = null, model = "t:slim X2")
        assertEquals(original, decodeOk(PumpTransferCodec.encode(original)))
    }

    @Test
    fun continue_rejectsShort6CharWithoutSecret() {
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(PumpTransferCodec.encode(payload(secret = null))))
    }

    @Test
    fun continue_rejectsMissingPairingCode() {
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(PumpTransferCodec.encode(payload(pairingCode = null))))
    }

    @Test
    fun repair_roundTripWithMobiPin() {
        val original = payload(mode = PumpTransferMode.REPAIR, secret = null)
        assertEquals(original, decodeOk(PumpTransferCodec.encode(original)))
    }

    @Test
    fun repair_roundTripWithoutPairingCode() {
        val original = payload(mode = PumpTransferMode.REPAIR, pairingCode = null, secret = null, model = "t:slim X2")
        assertEquals(original, decodeOk(PumpTransferCodec.encode(original)))
    }

    @Test
    fun repair_neverEncodesSecret() {
        val text = PumpTransferCodec.encode(payload(mode = PumpTransferMode.REPAIR, secret = secretHex))
        assertFalse(text.contains(secretHex))
        assertNull(decodeOk(text).jpakeDerivedSecret)
    }

    @Test
    fun repair_dropsSecretFromHandBuiltCode() {
        val text = PumpTransferCodec.encode(payload()).replace("\"mode\":\"continue\"", "\"mode\":\"repair\"")
        assertNull(decodeOk(text).jpakeDerivedSecret)
    }

    @Test
    fun rejectsUnknownMode() {
        val text = PumpTransferCodec.encode(payload()).replace("\"mode\":\"continue\"", "\"mode\":\"teleport\"")
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(text))
    }

    @Test
    fun encodedTextStartsWithPrefix() {
        assertTrue(PumpTransferCodec.encode(payload()).startsWith(PumpTransferCodec.PREFIX))
    }

    @Test
    fun normalizesLowercaseMac() {
        val decoded = decodeOk(PumpTransferCodec.encode(payload(mac = "aa:bb:cc:dd:ee:ff")))
        assertEquals("AA:BB:CC:DD:EE:FF", decoded.mac)
    }

    @Test
    fun blankModelDecodesAsNull() {
        assertNull(decodeOk(PumpTransferCodec.encode(payload(model = " "))).pumpModelName)
    }

    @Test
    fun rejectsUnrelatedQrCode() {
        assertEquals(PumpTransferCodec.ERROR_NOT_TRANSFER_CODE, decodeError("https://example.com"))
    }

    @Test
    fun rejectsMalformedJson() {
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(PumpTransferCodec.PREFIX + "{not json"))
    }

    @Test
    fun rejectsOtherVersion() {
        val text = PumpTransferCodec.encode(payload()).replace("\"v\":1", "\"v\":2")
        assertEquals(PumpTransferCodec.ERROR_WRONG_VERSION, decodeError(text))
    }

    @Test
    fun rejectsInvalidMac() {
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(PumpTransferCodec.encode(payload(mac = "not-a-mac"))))
    }

    @Test
    fun rejectsUnknownPairingCodeType() {
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(PumpTransferCodec.encode(payload(pairingCodeType = "MEDIUM"))))
    }

    @Test
    fun rejectsNonHexSecret() {
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(PumpTransferCodec.encode(payload(secret = "zz"))))
    }

    @Test
    fun rejectsExpiryBeforeCreation() {
        assertEquals(PumpTransferCodec.ERROR_UNREADABLE, decodeError(PumpTransferCodec.encode(payload(expiresAtMs = now - 1))))
    }

    @Test
    fun acceptsWithinClockSkewAfterExpiry() {
        val text = PumpTransferCodec.encode(payload())
        val justPastExpiry = now + PumpTransferCodec.DEFAULT_VALIDITY_MS + PumpTransferCodec.CLOCK_SKEW_TOLERANCE_MS
        decodeOk(text, at = justPastExpiry)
    }

    @Test
    fun rejectsExpiredCode() {
        val text = PumpTransferCodec.encode(payload())
        val expired = now + PumpTransferCodec.DEFAULT_VALIDITY_MS + PumpTransferCodec.CLOCK_SKEW_TOLERANCE_MS + 1
        assertEquals(PumpTransferCodec.ERROR_EXPIRED, decodeError(text, at = expired))
    }
}
