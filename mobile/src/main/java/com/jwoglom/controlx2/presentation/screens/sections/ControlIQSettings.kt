package com.jwoglom.controlx2.presentation.screens.sections

import com.jwoglom.pumpx2.pump.messages.request.control.ChangeControlIQSettingsRequest
import com.jwoglom.pumpx2.pump.messages.request.control.ChangeControlIQSettingsRequest.ChangeBitmask
import kotlin.math.roundToInt

/** The settings [ChangeControlIQSettingsRequest] carries, in its units. */
internal data class ControlIQSettings(
    val enabled: Boolean,
    val weightLbs: Int,
    val totalDailyInsulin: Int,
)

// The widest ranges of any Control-IQ version (FDA 510(k) K232382). Older versions accept less.
private val WeightLbsRange = 20..440
private val TotalDailyInsulinRange = 5..200

/** The pump may report kilograms, but the request always declares pounds. */
internal fun weightInPounds(weight: Int, unit: String?): Int =
    if (unit == "kg") (weight * 2.20462262).roundToInt() else weight

/** Why the edit can't be sent, or null. Turning Control-IQ on needs both values set. */
internal fun controlIQSettingsError(before: ControlIQSettings, after: ControlIQSettings): String? {
    val turningOn = after.enabled && !before.enabled
    return when {
        (turningOn || after.weightLbs != before.weightLbs) && after.weightLbs !in WeightLbsRange ->
            "Weight must be ${WeightLbsRange.first} to ${WeightLbsRange.last} lbs"
        (turningOn || after.totalDailyInsulin != before.totalDailyInsulin) &&
            after.totalDailyInsulin !in TotalDailyInsulinRange ->
            "Total daily insulin must be ${TotalDailyInsulinRange.first} to ${TotalDailyInsulinRange.last} units"
        else -> null
    }
}

/**
 * The request for an edit, or null if nothing changed. The pump applies only the settings
 * marked as changed, and ignores the values of the others.
 */
internal fun changeControlIQSettingsRequest(
    before: ControlIQSettings,
    after: ControlIQSettings,
): ChangeControlIQSettingsRequest? {
    val changed = buildSet {
        if (after.enabled != before.enabled) add(ChangeBitmask.ENABLED)
        if (after.weightLbs != before.weightLbs) add(ChangeBitmask.WEIGHT)
        if (after.totalDailyInsulin != before.totalDailyInsulin) add(ChangeBitmask.TOTAL_DAILY_INSULIN)
    }
    if (changed.isEmpty()) return null
    return ChangeControlIQSettingsRequest(after.enabled, after.weightLbs, after.totalDailyInsulin, changed)
}
