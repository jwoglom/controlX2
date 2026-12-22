package com.jwoglom.controlx2.util

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import com.jwoglom.pumpx2.pump.messages.models.PairingCodeType

/** How the receiving phone takes over the pump. */
enum class PumpTransferMode(val wireValue: String) {
    /**
     * The receiving phone pairs with the pump from scratch (full JPAKE
     * bootstrap, pump in pairing mode). The sending phone forgets the pump.
     */
    REPAIR("repair"),

    /**
     * Experimental: the receiving phone resumes the sending phone's pairing via
     * the short JPAKE confirm handshake, using the transferred derived secret,
     * without putting the pump into pairing mode. The sending phone keeps its
     * pairing and bond so it can take the pump back if this doesn't work.
     */
    CONTINUE("continue"),
    ;

    companion object {
        fun fromWire(value: String?): PumpTransferMode? = values().firstOrNull { it.wireValue == value }
    }
}

/**
 * What a second phone needs to take over this phone's pump connection.
 *
 * The OS-level Bluetooth bond cannot be exported, so the receiving phone always
 * bonds on its own; what this carries is the pump's identity and, depending on
 * [mode], the pumpX2 authentication state.
 *
 * - [PumpTransferMode.REPAIR]: [pairingCode] is set only when it is reusable
 *   (the Mobi's fixed PIN); [jpakeDerivedSecret] is always null so the
 *   receiver runs a full pairing.
 * - [PumpTransferMode.CONTINUE]: [pairingCode] is always set, and
 *   [jpakeDerivedSecret] is set for SHORT_6CHAR pumps so the receiver runs the
 *   short confirm handshake. LONG_16CHAR (pre-v7.7 t:slim X2) pumps have no
 *   JPAKE secret and authenticate with the saved code alone.
 */
data class PumpTransferPayload(
    val mode: PumpTransferMode,
    val mac: String,
    val pairingCodeType: String,
    val pairingCode: String?,
    val jpakeDerivedSecret: String?,
    val pumpModelName: String?,
    val createdAtMs: Long,
    val expiresAtMs: Long,
)

/**
 * Text encoding for [PumpTransferPayload] as carried in the transfer QR code:
 * `controlx2-transfer:` followed by a compact JSON object.
 *
 * The expiry is enforced only by ControlX2 on the receiving end. It limits
 * accidental reuse of a stale code; it does not protect the secret from
 * someone who photographs the code.
 */
object PumpTransferCodec {
    const val PREFIX = "controlx2-transfer:"
    const val VERSION = 1
    const val DEFAULT_VALIDITY_MS = 10 * 60 * 1000L

    /** Two phones' clocks can disagree slightly; don't reject a fresh code over that. */
    const val CLOCK_SKEW_TOLERANCE_MS = 2 * 60 * 1000L

    private val MAC_REGEX = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$")
    private val HEX_REGEX = Regex("^[0-9a-fA-F]+$")
    private val gson = Gson()

    sealed class DecodeResult {
        data class Ok(val payload: PumpTransferPayload) : DecodeResult()
        data class Error(val message: String) : DecodeResult()
    }

    const val ERROR_NOT_TRANSFER_CODE = "This QR code isn't a ControlX2 transfer code."
    const val ERROR_UNREADABLE = "This transfer code can't be read. Show a new code on the other phone."
    const val ERROR_WRONG_VERSION = "This transfer code is from a different version of ControlX2. Update both phones and try again."
    const val ERROR_EXPIRED = "This transfer code has expired. Show a new code on the other phone."

    private data class Wire(
        @SerializedName("v") val version: Int? = null,
        @SerializedName("mode") val mode: String? = null,
        @SerializedName("mac") val mac: String? = null,
        @SerializedName("type") val pairingCodeType: String? = null,
        @SerializedName("code") val pairingCode: String? = null,
        @SerializedName("secret") val jpakeDerivedSecret: String? = null,
        @SerializedName("model") val pumpModelName: String? = null,
        @SerializedName("created") val createdAtMs: Long? = null,
        @SerializedName("expires") val expiresAtMs: Long? = null,
    )

    fun encode(payload: PumpTransferPayload): String {
        val wire = Wire(
            version = VERSION,
            mode = payload.mode.wireValue,
            mac = payload.mac,
            pairingCodeType = payload.pairingCodeType,
            pairingCode = payload.pairingCode,
            // A re-pair must never carry the secret: the receiver would run the
            // confirm handshake instead of pairing from scratch.
            jpakeDerivedSecret = payload.jpakeDerivedSecret.takeIf { payload.mode == PumpTransferMode.CONTINUE },
            pumpModelName = payload.pumpModelName,
            createdAtMs = payload.createdAtMs,
            expiresAtMs = payload.expiresAtMs,
        )
        return PREFIX + gson.toJson(wire)
    }

    fun decode(text: String, nowMs: Long): DecodeResult {
        val trimmed = text.trim()
        if (!trimmed.startsWith(PREFIX)) {
            return DecodeResult.Error(ERROR_NOT_TRANSFER_CODE)
        }

        val wire = try {
            gson.fromJson(trimmed.removePrefix(PREFIX), Wire::class.java)
        } catch (e: JsonParseException) {
            null
        } ?: return DecodeResult.Error(ERROR_UNREADABLE)

        if (wire.version != VERSION) {
            return DecodeResult.Error(ERROR_WRONG_VERSION)
        }

        val mode = PumpTransferMode.fromWire(wire.mode)
            ?: return DecodeResult.Error(ERROR_UNREADABLE)

        val mac = wire.mac?.trim()?.uppercase()
        if (mac == null || !MAC_REGEX.matches(mac)) {
            return DecodeResult.Error(ERROR_UNREADABLE)
        }

        val pairingCodeTypeLabel = wire.pairingCodeType?.trim()
        val pairingCodeType = pairingCodeTypeLabel?.let { PairingCodeType.fromLabel(it) }
            ?: return DecodeResult.Error(ERROR_UNREADABLE)

        val pairingCode = wire.pairingCode?.trim()?.takeIf { it.isNotEmpty() }

        val secret = wire.jpakeDerivedSecret?.trim()?.takeIf { it.isNotEmpty() }
        if (secret != null && (secret.length % 2 != 0 || !HEX_REGEX.matches(secret))) {
            return DecodeResult.Error(ERROR_UNREADABLE)
        }

        if (mode == PumpTransferMode.CONTINUE) {
            // Without these the receiver would silently fall back to a full
            // pairing, which is not what the sender chose.
            if (pairingCode == null) {
                return DecodeResult.Error(ERROR_UNREADABLE)
            }
            if (pairingCodeType == PairingCodeType.SHORT_6CHAR && secret == null) {
                return DecodeResult.Error(ERROR_UNREADABLE)
            }
        }

        val createdAtMs = wire.createdAtMs
        val expiresAtMs = wire.expiresAtMs
        if (createdAtMs == null || expiresAtMs == null || expiresAtMs <= createdAtMs) {
            return DecodeResult.Error(ERROR_UNREADABLE)
        }
        if (nowMs > expiresAtMs + CLOCK_SKEW_TOLERANCE_MS) {
            return DecodeResult.Error(ERROR_EXPIRED)
        }

        return DecodeResult.Ok(
            PumpTransferPayload(
                mode = mode,
                mac = mac,
                pairingCodeType = pairingCodeTypeLabel,
                pairingCode = pairingCode,
                jpakeDerivedSecret = secret.takeIf { mode == PumpTransferMode.CONTINUE },
                pumpModelName = wire.pumpModelName?.trim()?.takeIf { it.isNotEmpty() },
                createdAtMs = createdAtMs,
                expiresAtMs = expiresAtMs,
            )
        )
    }
}
