package com.jwoglom.controlx2.shared.util

import com.jwoglom.pumpx2.pump.messages.response.control.InitiateBolusResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentBolusStatusResponse

// PumpX2 returns null from these enum getters when the pump sends a code it doesn't know,
// so never dereference statusType / status directly.

fun InitiateBolusResponse.statusTypeName(): String =
    statusType?.name ?: "UNKNOWN($statusTypeId)"

fun CurrentBolusStatusResponse.statusName(): String =
    status?.name ?: "UNKNOWN($statusId)"

/**
 * The pump acknowledged the request but with an unrecognized status type, so we can't tell
 * whether insulin is being delivered. Must not be presented to the user as a rejection.
 */
fun InitiateBolusResponse.isOutcomeUnknown(): Boolean = status == 0 && statusType == null

const val BOLUS_OUTCOME_UNKNOWN_MESSAGE =
    "ControlX2 could not tell whether the bolus started. " +
        "Check your pump before taking any more insulin."
