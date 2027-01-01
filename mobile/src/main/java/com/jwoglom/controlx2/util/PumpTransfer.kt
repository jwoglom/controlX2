package com.jwoglom.controlx2.util

import android.content.Context
import com.google.android.gms.wearable.Wearable
import com.jwoglom.controlx2.Prefs
import com.jwoglom.controlx2.pump.util.removeBondCompat
import com.jwoglom.controlx2.shared.enums.DeviceRole
import com.jwoglom.controlx2.shared.util.runAppReloadShutdownHooks
import com.jwoglom.pumpx2.pump.PumpState
import com.jwoglom.pumpx2.pump.messages.models.PairingCodeType
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * Phone-to-phone pump transfer.
 *
 * Sending phone: [buildPumpTransferPayload] → show QR → [releasePumpForTransfer]
 * → triggerAppReload. Receiving phone: scan QR → [applyPumpTransfer] →
 * triggerAppReload, which starts CommService in standard mode against the
 * transferred MAC and lands on PumpSetup to show connection progress.
 *
 * Never log the payload: it can carry the pump's pairing code and JPAKE secret.
 */

/** Long enough for the pump to acknowledge the disconnect on a busy link. */
private const val RELEASE_DISCONNECT_TIMEOUT_MS = 2_000L

/**
 * The Mobi's PIN is printed on the pump and never changes, so it stays valid
 * for a fresh pairing on another phone. A t:slim X2 shows a new code each time
 * Pair Device is opened, so a saved X2 code is useless for a re-pair.
 */
fun isMobiModelName(pumpModelName: String?): Boolean =
    pumpModelName?.contains("Mobi", ignoreCase = true) == true

/**
 * Builds a transfer payload from this phone's saved pump pairing, or returns
 * null if this phone can't offer [mode]: no saved MAC for either mode, or, for
 * [PumpTransferMode.CONTINUE], no pairing code or (for JPAKE pumps) no derived
 * secret to continue from.
 */
fun buildPumpTransferPayload(
    context: Context,
    mode: PumpTransferMode,
    nowMs: Long = System.currentTimeMillis(),
): PumpTransferPayload? {
    val prefs = Prefs(context)
    val mac = prefs.pumpFinderPumpMac().orEmpty()
        .ifBlank { PumpState.getSavedBluetoothMAC(context).orEmpty() }
    // Blank matches CommService's own default when starting in standard mode.
    val pairingCodeType = prefs.pumpFinderPairingCodeType().orEmpty()
        .ifBlank { PairingCodeType.SHORT_6CHAR.label }
    val pairingCode = PumpState.getPairingCode(context)?.takeIf { it.isNotBlank() }
    val secret = PumpState.getJpakeDerivedSecret(context)?.takeIf { it.isNotBlank() }
    val pumpModelName = prefs.pumpModelName()

    if (mac.isBlank()) {
        Timber.w("buildPumpTransferPayload($mode): no saved pump MAC")
        return null
    }
    if (mode == PumpTransferMode.CONTINUE) {
        val needsSecret = PairingCodeType.fromLabel(pairingCodeType) == PairingCodeType.SHORT_6CHAR
        if (pairingCode == null || (needsSecret && secret == null)) {
            Timber.w("buildPumpTransferPayload($mode): no session to continue (hasPairingCode=${pairingCode != null} hasJpakeSecret=${secret != null})")
            return null
        }
    }

    return PumpTransferPayload(
        mode = mode,
        mac = mac.uppercase(),
        pairingCodeType = pairingCodeType,
        pairingCode = when (mode) {
            PumpTransferMode.CONTINUE -> pairingCode
            PumpTransferMode.REPAIR -> pairingCode.takeIf { isMobiModelName(pumpModelName) }
        },
        jpakeDerivedSecret = secret.takeIf { mode == PumpTransferMode.CONTINUE },
        pumpModelName = pumpModelName,
        createdAtMs = nowMs,
        expiresAtMs = nowMs + PumpTransferCodec.DEFAULT_VALIDITY_MS,
    )
}

/**
 * Hands the pump off from this phone. Blocks for a few seconds: call off the
 * main thread, then triggerAppReload.
 *
 * Both modes first persist "service off" (so nothing reconnects after the
 * reload, even if a later step fails), then run the app-reload shutdown hooks
 * so CommService drops the GATT link cleanly instead of leaving the pump with a
 * vanished peer.
 *
 * - [PumpTransferMode.REPAIR] then forgets the pump: removes the OS bond so the
 *   pump will pair with the receiving phone, and wipes the stored pairing.
 * - [PumpTransferMode.CONTINUE] stops there. The bond and pairing stay, so
 *   turning the service back on takes the pump back if the receiving phone
 *   can't continue the session.
 */
fun releasePumpForTransfer(context: Context, mode: PumpTransferMode) {
    val prefs = Prefs(context)
    val mac = prefs.pumpFinderPumpMac().orEmpty()
        .ifBlank { PumpState.getSavedBluetoothMAC(context).orEmpty() }
    Timber.i("releasePumpForTransfer: mode=$mode hasMac=${mac.isNotBlank()}")

    prefs.setServiceEnabled(false)
    if (mode == PumpTransferMode.REPAIR) {
        prefs.setPumpSetupComplete(false)
        prefs.setPumpFinderServiceEnabled(true)
        prefs.setPumpFinderPumpMac("")
        prefs.setPumpFinderPairingCodeType("")
        prefs.setUnbondOnNextCommInitMac(null)
        prefs.setCurrentPumpSid(-1)
    }

    runAppReloadShutdownHooks(RELEASE_DISCONNECT_TIMEOUT_MS)

    if (mode == PumpTransferMode.CONTINUE) {
        return
    }

    if (mac.isNotBlank()) {
        val unbonded = removeBondCompat(context, mac)
        Timber.i("releasePumpForTransfer: removeBondCompat -> $unbonded")
    }

    PumpState.setPairingCode(context, "")
    PumpState.setJpakeDerivedSecret(context, "")
    PumpState.setJpakeServerNonce(context, "")
    PumpState.setSavedBluetoothMAC(context, "")
}

/**
 * Stores a scanned transfer payload so the next CommService start connects
 * straight to the transferred pump, the same state the pump finder leaves
 * behind when it hands off to init_comm. Call triggerAppReload afterwards.
 *
 * With a saved pairing code, pumpX2 authenticates as soon as it connects:
 * the confirm handshake when a JPAKE secret is present ([PumpTransferMode.CONTINUE]),
 * otherwise a full pairing. Without a code (an X2 re-pair), PumpSetup asks
 * for the code the pump shows.
 */
fun applyPumpTransfer(context: Context, payload: PumpTransferPayload) {
    Timber.i("applyPumpTransfer: mode=${payload.mode} type=${payload.pairingCodeType} hasPairingCode=${payload.pairingCode != null} hasJpakeSecret=${payload.jpakeDerivedSecret != null}")

    PumpState.setJpakeServerNonce(context, "")
    PumpState.setPairingCode(context, payload.pairingCode.orEmpty())
    PumpState.setJpakeDerivedSecret(
        context,
        payload.jpakeDerivedSecret.takeIf { payload.mode == PumpTransferMode.CONTINUE }.orEmpty(),
    )
    PumpState.setSavedBluetoothMAC(context, payload.mac)

    val prefs = Prefs(context)
    prefs.setDeviceRole(DeviceRole.PUMP_HOST)
    prefs.setPumpFinderPumpMac(payload.mac)
    prefs.setPumpFinderPairingCodeType(payload.pairingCodeType)
    payload.pumpModelName?.let { prefs.setPumpModelName(it) }
    prefs.setCurrentPumpSid(-1)
    prefs.setUnbondOnNextCommInitMac(
        when (payload.mode) {
            // Clear any stale bond before pairing fresh, matching the pump
            // finder → init_comm handoff in CommService.
            PumpTransferMode.REPAIR -> payload.mac
            // Keep any bond this phone already has: if it is the phone that
            // originally paired, that bond is still valid on the pump.
            PumpTransferMode.CONTINUE -> null
        }
    )
    prefs.setPumpFinderServiceEnabled(false)
    prefs.setPumpSetupComplete(false)
    prefs.setServiceEnabled(true)
}

/**
 * True if a Wear OS watch is currently reachable over the Data Layer, false
 * if not (or if Wear OS APIs aren't available on this phone).
 */
suspend fun hasConnectedWatch(context: Context, timeoutMs: Long = 3_000L): Boolean {
    return try {
        val nodes = withTimeoutOrNull(timeoutMs) {
            Wearable.getNodeClient(context).connectedNodes.await()
        }
        !nodes.isNullOrEmpty()
    } catch (t: Throwable) {
        Timber.i(t, "hasConnectedWatch: Wear OS unavailable")
        false
    }
}
