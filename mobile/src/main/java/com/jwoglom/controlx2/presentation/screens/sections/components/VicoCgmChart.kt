package com.jwoglom.controlx2.presentation.screens.sections.components

/**
 * CGM Chart using Vico charting library.
 */

import android.graphics.Typeface
import android.text.Layout
import java.text.SimpleDateFormat
import java.util.Date
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwoglom.controlx2.LocalDataStore
import com.jwoglom.controlx2.Prefs
import com.jwoglom.controlx2.db.historylog.HistoryLogItem
import com.jwoglom.controlx2.db.historylog.HistoryLogViewModel
import com.jwoglom.controlx2.presentation.theme.CardBackground
import com.jwoglom.controlx2.presentation.theme.ControlX2Theme
import com.jwoglom.controlx2.presentation.theme.Elevation
import com.jwoglom.controlx2.presentation.theme.GlucoseColors
import com.jwoglom.controlx2.presentation.theme.GridLineColor
import com.jwoglom.controlx2.presentation.theme.Spacing
import com.jwoglom.controlx2.presentation.theme.SurfaceBackground
import com.jwoglom.controlx2.presentation.theme.TargetRangeColor
import com.jwoglom.controlx2.presentation.theme.InsulinColors
import com.jwoglom.controlx2.presentation.theme.CarbColor
import com.jwoglom.controlx2.presentation.theme.ModeColors
import com.jwoglom.controlx2.shared.enums.GlucoseUnit
import com.jwoglom.controlx2.shared.util.GlucoseConverter
import com.jwoglom.controlx2.shared.util.pumpTimeToLocalTz
import com.jwoglom.pumpx2.pump.messages.helpers.Dates
import com.jwoglom.pumpx2.pump.messages.models.InsulinUnit
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.ControlIQInfoAbstractResponse.UserModeType
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.LastBolusStatusAbstractResponse
import com.jwoglom.pumpx2.pump.messages.response.historyLog.BasalDeliveryHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.BasalRateChangeHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.BolusDeliveryHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.DexcomG6CGMHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.DexcomG7CGMHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.CgmDataFsl2HistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.CgmDataFsl3HistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.CgmDataGxHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.CarbEnteredHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.ControlIQUserModeChangeHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.DailyBasalHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HistoryLogParser
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HypoMinimizerResumeHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.HypoMinimizerSuspendHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.PumpingResumedHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.PumpingSuspendedHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.TempRateActivatedHistoryLog
import com.jwoglom.pumpx2.pump.messages.response.historyLog.TempRateCompletedHistoryLog
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.compose.common.shape.toVicoShape
import com.patrykandpatrick.vico.core.cartesian.Scroll
import com.patrykandpatrick.vico.core.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.core.cartesian.CartesianMeasuringContext
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarkerVisibilityListener
import com.patrykandpatrick.vico.core.cartesian.marker.LineCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.core.cartesian.CartesianChart
import com.patrykandpatrick.vico.core.cartesian.CartesianChart.PersistentMarkerScope
import com.patrykandpatrick.vico.core.cartesian.layer.CartesianLayerDimensions
import com.patrykandpatrick.vico.core.cartesian.layer.CartesianLayerMargins
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.common.Insets
import com.patrykandpatrick.vico.core.common.component.Component
import com.patrykandpatrick.vico.core.common.component.TextComponent
import com.patrykandpatrick.vico.core.common.data.ExtraStore
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import timber.log.Timber

// Data models
data class CgmDataPoint(
    val timestamp: Long,
    val value: Float
)

internal fun HistoryLog.toChartTimestampSeconds(): Long {
    return pumpTimeToLocalTz(Dates.fromJan12008EpochSecondsToDate(pumpTimeSec)).epochSecond
}

internal fun HistoryLogItem.toCgmDataPoint(): CgmDataPoint? {
    val parsed = parse()
    // PumpX2 1.8.8+: FSL2/FSL3 use the same post-header layout as Gx (see parse() in pumpx2-messages).
    val value = when (parsed) {
        is DexcomG6CGMHistoryLog -> parsed.currentGlucoseDisplayValue.toFloat()
        is DexcomG7CGMHistoryLog -> parsed.currentGlucoseDisplayValue.toFloat()
        is CgmDataGxHistoryLog -> parsed.value.toFloat()
        is CgmDataFsl2HistoryLog -> parsed.value.toFloat()
        is CgmDataFsl3HistoryLog -> parsed.value.toFloat()
        else -> null
    }

    if (value == null || value <= 0f) {
        return null
    }

    // Tandem history-log times need the same pump-local timezone correction used elsewhere.
    val timestamp = parsed.toChartTimestampSeconds()
    return CgmDataPoint(
        timestamp = timestamp,
        value = value
    )
}

internal fun formatChartTimestamp(timestampSeconds: Long, timeFormat: SimpleDateFormat): String {
    return timeFormat.format(Date(timestampSeconds * 1000L))
}

private fun formatDebugTimestamp(timestampSeconds: Long): String {
    return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampSeconds * 1000L))
}

private fun formatBasalAxisLabel(unitsPerHour: Double): String {
    return "${String.format(Locale.US, "%.1f", unitsPerHour).trimEnd('0').trimEnd('.')}u"
}

private const val BASAL_LOOKBACK_SECONDS = 30L * 60L

internal fun snapTimestampToBucket(
    timestampSeconds: Long,
    startTimeSeconds: Long,
    bucketSeconds: Long,
    bucketCount: Int
): Long {
    val bucketIndex = ((timestampSeconds - startTimeSeconds).toDouble() / bucketSeconds.toDouble())
        .roundToLong()
        .coerceIn(0L, (bucketCount - 1).toLong())
    return startTimeSeconds + (bucketIndex * bucketSeconds)
}

data class BolusEvent(
    val timestamp: Long,       // Pump time in seconds
    val units: Float,          // Insulin units delivered
    val isAutomated: Boolean,  // True if Control-IQ auto-bolus
    val bolusType: String      // Type identifier
)

private data class BolusChartData(
    val events: List<BolusEvent>,
    val rawLogCount: Int,
    val zeroUnitCount: Int,
    val parseFailureCount: Int,
    val sampleFailureSeqIds: List<Long>
)

private data class BasalChartData(
    val events: List<BasalDataPoint>,
    val rawLogCount: Int,
    val parseFailureCount: Int,
    val sampleFailureSeqIds: List<Long>,
    val rawEntries: List<BasalHistoryDebugEntry>
)

private data class BasalHistoryDebugEntry(
    val seqId: Long,
    val timestamp: Long,
    val details: String
)

data class BasalDataPoint(
    val timestamp: Long,       // Pump time in seconds
    val rate: Float,           // Units per hour
    val isTemp: Boolean,       // True if temporary basal
    val duration: Int?         // Duration in minutes (for temp basal)
)

internal fun activeBasalAtTimestamp(
    basalDataPoints: List<BasalDataPoint>,
    timestampSeconds: Long
): BasalDataPoint? {
    return basalDataPoints
        .asSequence()
        .filter { it.timestamp <= timestampSeconds }
        .maxByOrNull { it.timestamp }
}

internal fun hoveredChartTimestampFromTargets(
    targets: List<CartesianMarker.Target>
): Long? {
    val lineTarget = targets.filterIsInstance<LineCartesianLayerMarkerTarget>().firstOrNull()
    val entry = lineTarget?.points?.firstOrNull()?.entry ?: return null
    if (entry.x.isNaN()) return null
    return entry.x.toLong()
}

internal fun formatBasalRate(rate: Float): String {
    return "${String.format(Locale.US, "%.2f", rate).trimEnd('0').trimEnd('.')}u/h"
}

private fun formatHoverGlucoseLabel(
    timestamp: Long,
    glucoseValueByTimestamp: Map<Long, Double?>,
    glucoseUnit: GlucoseUnit,
    timeFormatter: SimpleDateFormat
): String? {
    val glucoseAtTimestamp = glucoseValueByTimestamp[timestamp] ?: return null
    if (glucoseAtTimestamp <= 0.0) return null
    val timeText = formatChartTimestamp(timestamp, timeFormatter)
    val glucoseValue = glucoseAtTimestamp.roundToInt()
    val glucoseText = when (glucoseUnit) {
        GlucoseUnit.MGDL -> "$glucoseValue mg/dL"
        GlucoseUnit.MMOL -> "${String.format("%.1f", glucoseValue * GlucoseConverter.MGDL_TO_MMOL_FACTOR)} mmol/L"
    }
    return "$timeText\n$glucoseText"
}

internal fun hoverTimestampForPosition(
    x: Float,
    width: Float,
    startTimeSeconds: Long,
    currentTimeSeconds: Long,
    bucketSeconds: Long,
    bucketCount: Int
): Long {
    if (width <= 0f) return startTimeSeconds
    val ratio = (x / width).coerceIn(0f, 1f)
    val rawTimestamp = startTimeSeconds + (((currentTimeSeconds - startTimeSeconds).toDouble()) * ratio.toDouble()).roundToLong()
    return snapTimestampToBucket(
        timestampSeconds = rawTimestamp,
        startTimeSeconds = startTimeSeconds,
        bucketSeconds = bucketSeconds,
        bucketCount = bucketCount
    )
}

internal fun BasalDeliveryHistoryLog.toBasalDataPoint(): BasalDataPoint? {
    val commandedRateUnits = commandedRate / 1000f
    return BasalDataPoint(
        timestamp = toChartTimestampSeconds(),
        rate = commandedRateUnits,
        isTemp = tempRate > 0,
        duration = null
    )
}

internal fun BasalRateChangeHistoryLog.toBasalDataPoint(): BasalDataPoint? {
    val effectiveRate = when (getChangeType()) {
        BasalRateChangeHistoryLog.ChangeType.TIMED_SEGMENT,
        BasalRateChangeHistoryLog.ChangeType.NEW_PROFILE,
        BasalRateChangeHistoryLog.ChangeType.TEMP_RATE_END,
        BasalRateChangeHistoryLog.ChangeType.PUMP_RESUMED -> {
            if (commandBasalRate > 0f) commandBasalRate else baseBasalRate
        }
        BasalRateChangeHistoryLog.ChangeType.TEMP_RATE_START -> {
            commandBasalRate
        }
        BasalRateChangeHistoryLog.ChangeType.PUMP_SUSPENDED,
        BasalRateChangeHistoryLog.ChangeType.PUMP_SHUT_DOWN,
        null -> {
            commandBasalRate
        }
    }

    if (effectiveRate < 0f) return null

    return BasalDataPoint(
        timestamp = toChartTimestampSeconds(),
        rate = effectiveRate,
        isTemp = getChangeType() == BasalRateChangeHistoryLog.ChangeType.TEMP_RATE_START,
        duration = null
    )
}

data class CarbEvent(
    val timestamp: Long,       // Pump time in seconds
    val grams: Int,            // Carbohydrate grams
    val note: String? = null   // Optional note (e.g., "meal", "snack")
)

data class ModeEvent(
    val timestamp: Long,       // Pump time in seconds
    val mode: TherapyMode,     // Sleep, Exercise, or Standard
    val duration: Int?         // Duration in minutes (null = ongoing)
)

enum class TherapyMode {
    SLEEP,
    EXERCISE,
    STANDARD
}

private class FixedYAxisRangeProvider(
    private val minYLimit: Double,
    private val maxYLimit: Double
) : CartesianLayerRangeProvider {
    override fun getMinX(minX: Double, maxX: Double, extraStore: ExtraStore): Double = minX
    override fun getMaxX(minX: Double, maxX: Double, extraStore: ExtraStore): Double = maxX
    override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double = minYLimit
    override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double = maxYLimit
}

data class ChartPreviewData(
    val cgmDataPoints: List<CgmDataPoint>,
    val bolusEvents: List<BolusEvent> = emptyList(),
    val basalDataPoints: List<BasalDataPoint> = emptyList(),
    val carbEvents: List<CarbEvent> = emptyList(),
    val modeEvents: List<ModeEvent> = emptyList(),
    val currentTimeSeconds: Long? = null
)

private data class ChartBucket(
    val timestamp: Long,
    val value: Double?
)

private data class ChartSeries(
    val xValues: List<Long>,  // Timestamps in seconds
    val yValues: List<Double>  // Y-axis values (glucose or basal rate)
)

private const val BOLUS_MARKER_DIAMETER_DP = 12f
private const val BOLUS_MARKER_STROKE_DP = 2f
private const val BOLUS_LABEL_TEXT_SIZE_SP = 12f
private const val CARB_MARKER_SIZE_DP = 14f
private const val CARB_MARKER_CORNER_RADIUS_DP = 3f
private const val CARB_MARKER_STROKE_DP = 2f
private const val CARB_LABEL_TEXT_SIZE_SP = 12f
private const val CGM_CHART_HEIGHT_DP = 240
private const val BASAL_CHART_HEIGHT_DP = 90
private const val CHART_Y_AXIS_WIDTH_DP = 40
// Hueco fijo arriba del grafico de glucosa para la etiqueta del marcador (3 lineas)
private const val CHART_TOP_INSET_DP = 80f

private data class BolusMarkerPoint(
    val markerTimestamp: Long,  // Snapped chart X position (timestamp in seconds)
    val event: BolusEvent
)

private data class CarbMarkerPoint(
    val markerTimestamp: Long,  // Snapped chart X position (timestamp in seconds)
    val event: CarbEvent
)

private data class BasalSeriesResult(
    val series: ChartSeries?
)

internal data class BasalInterval(
    val startTimestamp: Long,
    val endTimestamp: Long,
    val rate: Float,
    val isTemp: Boolean
)

enum class TimeRange(val label: String, val hours: Int) {
    THREE_HOURS("3h", 3),
    SIX_HOURS("6h", 6),
    TWELVE_HOURS("12h", 12),
    TWENTY_FOUR_HOURS("24h", 24)
}

private fun String.toTimeRangeOrNull(): TimeRange? {
    return TimeRange.values().firstOrNull { it.name == this }
}

// Helper function to fetch and convert CGM data
@Composable
private fun rememberCgmChartData(
    historyLogViewModel: HistoryLogViewModel?,
    timeRange: TimeRange
): List<CgmDataPoint> {
    val cgmData = historyLogViewModel?.latestItemsForTypes(
        CgmReadingHistoryLogs,
        // Calculate how many data points we need (CGM reading every 5 min)
        (timeRange.hours * 60 / 5) + 20  // Extra buffer
    )?.observeAsState(emptyList())

    val liveContext = LocalContext.current
    // Clave de minuto: se recalcula al recomponer (p. ej. al entrar en la pantalla)
    val minuteKey = System.currentTimeMillis() / 60_000L
    return remember(cgmData?.value, timeRange, minuteKey) {
        val fromHistory = cgmData?.value?.mapNotNull { dao -> dao.toCgmDataPoint() }?.reversed() ?: emptyList()
        // Lecturas en directo que el historial de la bomba aun no tiene (a mas de 2 min de cualquier punto)
        val since = System.currentTimeMillis() / 1000 - timeRange.hours * 3600L
        val live = com.jwoglom.controlx2.util.CgmLiveHistory.since(liveContext, since)
            .filter { (t, _) -> fromHistory.none { Math.abs(it.timestamp - t) <= 120L } }
            .map { (t, v) -> CgmDataPoint(t, v.toFloat()) }
        (fromHistory + live).sortedBy { it.timestamp }
    }
}


private fun formatBolusUnits(units: Float): String {
    val pattern = if (units >= 1f) "%.1fU" else "%.2fU"
    return String.format(Locale.getDefault(), pattern, units)
}

private fun formatCarbGrams(grams: Int): String {
    return "${grams}g"
}

private fun formatBolusTooltip(units: Float, isAutomated: Boolean, timestamp: Long): String {
    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val timeStr = timeFormat.format(Date(timestamp * 1000))
    val typeStr = if (isAutomated) "Auto" else "Bolus"
    val pattern = if (units >= 1f) "%.1fU" else "%.2fU"
    val unitsStr = String.format(Locale.getDefault(), pattern, units)
    return "$unitsStr\n$typeStr @ $timeStr"
}

private fun formatCarbTooltip(grams: Int, timestamp: Long): String {
    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val timeStr = timeFormat.format(Date(timestamp * 1000))
    return "${grams}g\n@ $timeStr"
}

private fun createBolusMarker(
    labelComponent: TextComponent,
    indicatorComponent: Component,
    labelText: String
): DefaultCartesianMarker {
    return IndicatorOnlyPersistentMarker(
        label = labelComponent,
        indicator = { indicatorComponent },
        indicatorSizeDp = BOLUS_MARKER_DIAMETER_DP
    )
}

private fun createCarbMarker(
    labelComponent: TextComponent,
    indicatorComponent: Component,
    labelText: String
): DefaultCartesianMarker {
    return IndicatorOnlyPersistentMarker(
        label = labelComponent,
        indicator = { indicatorComponent },
        indicatorSizeDp = CARB_MARKER_SIZE_DP
    )
}

private class IndicatorOnlyPersistentMarker(
    label: TextComponent,
    indicator: (Int) -> Component,
    indicatorSizeDp: Float
) : DefaultCartesianMarker(
    label = label,
    valueFormatter = DefaultCartesianMarker.ValueFormatter { _, _ -> "" },
    labelPosition = LabelPosition.Top,
    indicator = indicator,
    indicatorSizeDp = indicatorSizeDp,
    guideline = null
) {
    override fun drawOverLayers(
        context: CartesianDrawingContext,
        targets: List<CartesianMarker.Target>
    ) {
        with(context) {
            val halfIndicatorSize = dpToPx(indicatorSizeDp) / 2f
            targets.forEach { target ->
                when (target) {
                    is LineCartesianLayerMarkerTarget -> {
                        // The chart has CGM and basal line series at the same X. Anchor event dots
                        // to the topmost point only so a bolus/carb doesn't also render on basal.
                        val point = target.points.minByOrNull { it.canvasY } ?: return@forEach
                        drawIndicator(target.canvasX, point.canvasY, point.color, halfIndicatorSize)
                    }
                }
            }
        }
    }

    override fun updateLayerMargins(
        context: CartesianMeasuringContext,
        layerMargins: CartesianLayerMargins,
        layerDimensions: CartesianLayerDimensions,
        model: CartesianChartModel
    ) {
        // Indicator-only persistent markers should not reserve label space.
    }
}

/**
 * Envuelve el marcador que sale al arrastrar el dedo y fija el hueco que reserva arriba para su
 * etiqueta (hora, glucosa e IOB: 3 lineas) en [CHART_TOP_INSET_DP]. Asi el hueco es un valor
 * conocido y las etiquetas del eje Y se colocan con el mismo calculo. Antes el hueco dependia del
 * tamano de la etiqueta (mas lineas = mas hueco) y la linea se comprimia sin que el eje lo supiera.
 */
private class FixedTopInsetMarker(
    private val base: CartesianMarker,
    private val topInsetDp: Float
) : CartesianMarker by base {
    override fun updateLayerMargins(
        context: CartesianMeasuringContext,
        layerMargins: CartesianLayerMargins,
        layerDimensions: CartesianLayerDimensions,
        model: CartesianChartModel
    ) {
        layerMargins.ensureValuesAtLeast(top = with(context) { dpToPx(topInsetDp) })
    }
}

/** Coloca el composable centrado en [xPx] (en pixeles dentro del padre), sin salirse por los lados. */
private fun Modifier.centeredAtX(xPx: Float): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0))
    layout(placeable.width, placeable.height) {
        val maxX = (constraints.maxWidth - placeable.width).coerceAtLeast(0)
        placeable.placeRelative((xPx - placeable.width / 2f).roundToInt().coerceIn(0, maxX), 0)
    }
}

// Helper function to fetch and convert Bolus data
@Composable
private fun rememberBolusData(
    historyLogViewModel: HistoryLogViewModel?,
    timeRange: TimeRange
): BolusChartData {
    val bolusHistoryLogs = historyLogViewModel?.latestItemsForTypes(
        listOf(BolusDeliveryHistoryLog::class.java),
        // Estimate: ~10-30 boluses per day, get enough for time range
        (timeRange.hours * 2) + 10
    )?.observeAsState()

    val bolusChartData = remember(bolusHistoryLogs?.value, timeRange) {
        val rawLogs = bolusHistoryLogs?.value ?: emptyList()
        val events = mutableListOf<BolusEvent>()
        var zeroUnitCount = 0
        var parseFailureCount = 0
        val sampleFailureSeqIds = mutableListOf<Long>()

        rawLogs.forEach { dao ->
            try {
                val parsed = dao.parse()
                if (parsed is BolusDeliveryHistoryLog) {
                    val units = parsed.deliveredTotal / 1000f
                    if (units > 0f) {
                        val bolusSource = parsed.bolusSource
                        val isAutomated = bolusSource == BolusDeliveryHistoryLog.BolusSource.CONTROL_IQ_AUTO_BOLUS
                        val bolusType = parsed.bolusTypes.toString()
                        val timestamp = parsed.toChartTimestampSeconds()
                        events += BolusEvent(
                            timestamp = timestamp,
                            units = units,
                            isAutomated = isAutomated,
                            bolusType = bolusType
                        )
                    } else {
                        zeroUnitCount++
                    }
                } else {
                    parseFailureCount++
                    if (sampleFailureSeqIds.size < 5) sampleFailureSeqIds += dao.seqId
                }
            } catch (e: Exception) {
                parseFailureCount++
                if (sampleFailureSeqIds.size < 5) sampleFailureSeqIds += dao.seqId
            }
        }

        BolusChartData(
            events = events.reversed(),
            rawLogCount = rawLogs.size,
            zeroUnitCount = zeroUnitCount,
            parseFailureCount = parseFailureCount,
            sampleFailureSeqIds = sampleFailureSeqIds
        )
    }

    val sourceLogSignature = remember(bolusChartData, timeRange) {
        listOf(
            timeRange.label,
            bolusChartData.rawLogCount,
            bolusChartData.events.size,
            bolusChartData.zeroUnitCount,
            bolusChartData.parseFailureCount,
            bolusChartData.sampleFailureSeqIds.joinToString(",")
        ).joinToString("|")
    }
    var lastSourceLogSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sourceLogSignature) {
        if (lastSourceLogSignature == sourceLogSignature) return@LaunchedEffect
        lastSourceLogSignature = sourceLogSignature
        Timber.i(
            "VicoCgmChart bolus source: range=%s rawLogs=%d parsedEvents=%d zeroUnits=%d parseFailures=%d sampleFailureSeqIds=%s",
            timeRange.label,
            bolusChartData.rawLogCount,
            bolusChartData.events.size,
            bolusChartData.zeroUnitCount,
            bolusChartData.parseFailureCount,
            bolusChartData.sampleFailureSeqIds
        )
        bolusChartData.events.take(5).forEachIndexed { index, event ->
            Timber.i(
                "VicoCgmChart bolus event[%d]: ts=%d (%s) units=%.3f auto=%s type=%s",
                index,
                event.timestamp,
                formatDebugTimestamp(event.timestamp),
                event.units,
                event.isAutomated,
                event.bolusType
            )
        }
    }

    return bolusChartData
}

// Helper function to fetch and convert Basal data
@Composable
private fun rememberBasalData(
    historyLogViewModel: HistoryLogViewModel?,
    timeRange: TimeRange,
    startTimeSeconds: Long,
    currentTimeSeconds: Long
): BasalChartData {
    // Use all basal-related history log types so logging and charting reflect actual delivery records.
    val basalClasses = listOf(
        BasalDeliveryHistoryLog::class.java,
        BasalRateChangeHistoryLog::class.java,
        TempRateActivatedHistoryLog::class.java,
        TempRateCompletedHistoryLog::class.java,
        PumpingSuspendedHistoryLog::class.java,
        PumpingResumedHistoryLog::class.java,
        HypoMinimizerSuspendHistoryLog::class.java,
        HypoMinimizerResumeHistoryLog::class.java,
        DailyBasalHistoryLog::class.java
    )

    val dataStore = LocalDataStore.current
    val currentPumpTimeSec = dataStore.timeSinceResetResponse.observeAsState().value?.currentTime
        ?: HistoryLogViewModel.estimateCurrentPumpTimeSec()
    val rangeSeconds = currentTimeSeconds - startTimeSeconds
    val minPumpTimeSec = currentPumpTimeSec - rangeSeconds - BASAL_LOOKBACK_SECONDS
    // La consulta se recreaba en cada recomposicion (minPumpTimeSec cambia cada segundo porque se
    // estima con la hora actual), y la grafica podia quedarse sin datos hasta salir y volver a entrar.
    // Se fija con una clave de 5 min y se conserva el ultimo resultado mientras llega el nuevo.
    val basalQueryKey = minPumpTimeSec / 300L
    val basalLiveData = remember(historyLogViewModel, basalQueryKey) {
        historyLogViewModel?.itemsForTypesSince(basalClasses, basalQueryKey * 300L)
    }
    val lastBasalLogs = remember { mutableStateOf<List<HistoryLogItem>?>(null) }
    val basalHistoryLogs = basalLiveData?.observeAsState(lastBasalLogs.value)
    androidx.compose.runtime.SideEffect {
        basalHistoryLogs?.value?.let { lastBasalLogs.value = it }
    }

    val basalLiveContext = LocalContext.current
    val basalMinuteKey = System.currentTimeMillis() / 60_000L
    val basalChartData = remember(basalHistoryLogs?.value, timeRange, startTimeSeconds, currentTimeSeconds, basalMinuteKey) {
        val rawLogs = basalHistoryLogs?.value ?: emptyList()
        val lookbackStartTimeSeconds = startTimeSeconds - BASAL_LOOKBACK_SECONDS
        val events = mutableListOf<BasalDataPoint>()
        val rawEntries = mutableListOf<BasalHistoryDebugEntry>()
        var parseFailureCount = 0
        val sampleFailureSeqIds = mutableListOf<Long>()

        rawLogs.forEach { dao: HistoryLogItem ->
            try {
                val parsed = dao.parse()

                when (parsed) {
                    is BasalDeliveryHistoryLog -> {
                        val timestamp = parsed.toChartTimestampSeconds()
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = timestamp,
                            details = "type=BasalDeliveryHistoryLog commandedRateSource=${parsed.commandedRateSource} commandedRate=${parsed.commandedRate} profileBasalRate=${parsed.profileBasalRate} algorithmRate=${parsed.algorithmRate} tempRate=${parsed.tempRate}"
                        )
                        parsed.toBasalDataPoint()
                            ?.takeIf { it.timestamp in lookbackStartTimeSeconds..currentTimeSeconds }
                            ?.let(events::add)
                    }
                    is BasalRateChangeHistoryLog -> {
                        val timestamp = parsed.toChartTimestampSeconds()
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = timestamp,
                            details = "type=BasalRateChangeHistoryLog changeType=${parsed.changeType} changeTypeId=${parsed.changeTypeId} commandBasalRate=${parsed.commandBasalRate} baseBasalRate=${parsed.baseBasalRate} maxBasalRate=${parsed.maxBasalRate} insulinDeliveryProfile=${parsed.insulinDeliveryProfile}"
                        )
                        parsed.toBasalDataPoint()
                            ?.takeIf { it.timestamp in lookbackStartTimeSeconds..currentTimeSeconds }
                            ?.let(events::add)
                    }
                    is TempRateActivatedHistoryLog -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=TempRateActivatedHistoryLog percent=${parsed.percent} duration=${parsed.duration} tempRateId=${parsed.tempRateId}"
                        )
                    }
                    is TempRateCompletedHistoryLog -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=TempRateCompletedHistoryLog tempRateId=${parsed.tempRateId} timeLeft=${parsed.timeLeft}"
                        )
                    }
                    is PumpingSuspendedHistoryLog -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=PumpingSuspendedHistoryLog reason=${parsed.reason} reasonId=${parsed.reasonId} insulinAmount=${parsed.insulinAmount}"
                        )
                    }
                    is PumpingResumedHistoryLog -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=PumpingResumedHistoryLog insulinAmount=${parsed.insulinAmount}"
                        )
                    }
                    is HypoMinimizerSuspendHistoryLog -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=HypoMinimizerSuspendHistoryLog"
                        )
                    }
                    is HypoMinimizerResumeHistoryLog -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=HypoMinimizerResumeHistoryLog"
                        )
                    }
                    is DailyBasalHistoryLog -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=DailyBasalHistoryLog dailyTotalBasal=${parsed.dailyTotalBasal} lastBasalRate=${parsed.lastBasalRate} iob=${parsed.iob} finalEventForDay=${parsed.finalEventForDay} batteryChargeRaw=${parsed.batteryChargeRaw} lipoMv=${parsed.lipoMv}"
                        )
                    }
                    else -> {
                        rawEntries += BasalHistoryDebugEntry(
                            seqId = dao.seqId,
                            timestamp = parsed.toChartTimestampSeconds(),
                            details = "type=${parsed.javaClass.simpleName} unexpectedForBasal=true"
                        )
                        parseFailureCount++
                        if (sampleFailureSeqIds.size < 5) sampleFailureSeqIds += dao.seqId
                    }
                }
            } catch (e: Exception) {
                rawEntries += BasalHistoryDebugEntry(
                    seqId = dao.seqId,
                    timestamp = dao.pumpTimeLocal().atZone(ZoneId.systemDefault()).toEpochSecond(),
                    details = "parseFailure=${e.javaClass.simpleName}:${e.message ?: ""}"
                )
                parseFailureCount++
                if (sampleFailureSeqIds.size < 5) sampleFailureSeqIds += dao.seqId
            }
        }

        val historyEvents = events
            .filter { it.timestamp in lookbackStartTimeSeconds..currentTimeSeconds }
            .distinctBy { Triple(it.timestamp, it.rate, it.isTemp) }
            .sortedBy { it.timestamp }
        // Basal en directo posterior al ultimo registro del historial (que llega con retraso)
        val lastHistoryTs = historyEvents.maxOfOrNull { it.timestamp } ?: 0L
        val liveEvents = com.jwoglom.controlx2.util.BasalLiveHistory.since(basalLiveContext, lookbackStartTimeSeconds)
            .filter { it.first > lastHistoryTs && it.first <= currentTimeSeconds }
            .map { BasalDataPoint(timestamp = it.first, rate = it.second.toFloat(), isTemp = false, duration = null) }

        BasalChartData(
            events = historyEvents + liveEvents,
            rawLogCount = rawLogs.size,
            parseFailureCount = parseFailureCount,
            sampleFailureSeqIds = sampleFailureSeqIds,
            rawEntries = rawEntries
                .filter { it.timestamp in lookbackStartTimeSeconds..currentTimeSeconds }
                .sortedBy { it.timestamp }
        )
    }

    val sourceLogSignature = remember(basalChartData, timeRange) {
        listOf(
            timeRange.label,
            basalChartData.rawLogCount,
            basalChartData.events.size,
            basalChartData.parseFailureCount,
            basalChartData.sampleFailureSeqIds.joinToString(",")
        ).joinToString("|")
    }
    var lastSourceLogSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sourceLogSignature) {
        if (lastSourceLogSignature == sourceLogSignature) return@LaunchedEffect
        lastSourceLogSignature = sourceLogSignature
        Timber.i(
            "VicoCgmChart basal source: range=%s leadInSeconds=%d rawLogs=%d parsedEvents=%d parseFailures=%d sampleFailureSeqIds=%s",
            timeRange.label,
            BASAL_LOOKBACK_SECONDS,
            basalChartData.rawLogCount,
            basalChartData.events.size,
            basalChartData.parseFailureCount,
            basalChartData.sampleFailureSeqIds
        )
        basalChartData.events.take(8).forEachIndexed { index, event ->
            Timber.i(
                "VicoCgmChart basal event[%d]: ts=%d (%s) rate=%.3f temp=%s duration=%s",
                index,
                event.timestamp,
                formatDebugTimestamp(event.timestamp),
                event.rate,
                event.isTemp,
                event.duration?.toString() ?: "null"
            )
        }
    }

    return basalChartData
}

// Helper function to fetch and convert Carb data
@Composable
private fun rememberCarbData(
    historyLogViewModel: HistoryLogViewModel?,
    timeRange: TimeRange
): List<CarbEvent> {
    // Carbs are recorded in CarbEnteredHistoryLog
    val carbHistoryLogs = historyLogViewModel?.latestItemsForTypes(
        listOf(CarbEnteredHistoryLog::class.java),
        (timeRange.hours * 2) + 10
    )?.observeAsState()

    return remember(carbHistoryLogs?.value, timeRange) {
        carbHistoryLogs?.value?.mapNotNull { dao ->
            try {
                val parsed = dao.parse()
                if (parsed is CarbEnteredHistoryLog) {
                    val carbs = parsed.carbs.toInt()

                    if (carbs > 0) {
                        val timestamp = parsed.toChartTimestampSeconds()
                        CarbEvent(
                            timestamp = timestamp,
                            grams = carbs,
                            note = null
                        )
                    } else null
                } else null
            } catch (e: Exception) {
                null
            }
        }?.reversed() ?: emptyList()
    }
}

// Helper function to fetch and convert Mode data (Sleep/Exercise)
@Composable
private fun rememberModeData(
    historyLogViewModel: HistoryLogViewModel?,
    timeRange: TimeRange
): List<ModeEvent> {
    // Use ControlIQUserModeChangeHistoryLog to track mode changes
    val modeClasses = listOf(
        ControlIQUserModeChangeHistoryLog::class.java
    )

    val modeHistoryLogs = historyLogViewModel?.latestItemsForTypes(
        modeClasses,
        (timeRange.hours * 2) + 10
    )?.observeAsState()

    return remember(modeHistoryLogs?.value, timeRange) {
        modeHistoryLogs?.value?.mapNotNull { dao: HistoryLogItem ->
            try {
                val parsed = dao.parse()
                if (parsed is ControlIQUserModeChangeHistoryLog) {
                    // Get the current user mode using the typed accessor
                    val userModeId = parsed.currentUserMode
                    val userModeType = UserModeType.fromId(userModeId)

                    // Map UserModeType to TherapyMode
                    val mode = when (userModeType) {
                        UserModeType.SLEEP -> TherapyMode.SLEEP
                        UserModeType.EXERCISE -> TherapyMode.EXERCISE
                        else -> TherapyMode.STANDARD
                    }

                    val timestamp = parsed.toChartTimestampSeconds()

                    // Only return mode events for Sleep/Exercise activations
                    // We don't have duration data in this history log, so use null
                    if (mode == TherapyMode.SLEEP || mode == TherapyMode.EXERCISE) {
                        ModeEvent(
                            timestamp = timestamp,
                            mode = mode,
                            duration = null  // Duration not available in ControlIQUserModeChangeHistoryLog
                        )
                    } else null
                } else null
            } catch (e: Exception) {
                null
            }
        }?.reversed() ?: emptyList()
    }
}

// Calculate Time-in-Range percentage from CGM data
fun calculateTimeInRange(
    cgmDataPoints: List<CgmDataPoint>,
    lowTarget: Float = 70f,
    highTarget: Float = 180f
): Float? {
    if (cgmDataPoints.isEmpty()) return null

    val validReadings = cgmDataPoints.filter { it.value > 0 }
    if (validReadings.isEmpty()) return null

    val inRange = validReadings.count { it.value >= lowTarget && it.value <= highTarget }
    return (inRange.toFloat() / validReadings.size.toFloat()) * 100f
}

// Calculate Carbs-on-Board using exponential decay model
// Default absorption time is 3 hours (180 minutes)
fun calculateCarbsOnBoard(
    carbEvents: List<CarbEvent>,
    currentTimeSeconds: Long,
    absorptionTimeMinutes: Int = 180
): Float? {
    if (carbEvents.isEmpty()) return null

    val absorptionTimeSeconds = absorptionTimeMinutes * 60L
    val tau = absorptionTimeSeconds / 3.0 // Time constant for exponential decay

    var totalCob = 0f
    carbEvents.forEach { carb ->
        val elapsedSeconds = currentTimeSeconds - carb.timestamp
        if (elapsedSeconds >= 0 && elapsedSeconds < absorptionTimeSeconds * 2) {
            // Exponential decay: COB = carbs * e^(-t/tau)
            val remaining = carb.grams * kotlin.math.exp(-elapsedSeconds / tau)
            totalCob += remaining.toFloat()
        }
    }

    return if (totalCob > 0.5f) totalCob else null
}

private fun buildBasalSeries(
    bucketTimes: List<Long>,
    basalDataPoints: List<BasalDataPoint>
): BasalSeriesResult {
    if (bucketTimes.isEmpty() || basalDataPoints.isEmpty()) {
        return BasalSeriesResult(null)
    }

    val xValues = mutableListOf<Long>()
    val yValues = mutableListOf<Double>()

    bucketTimes.forEach { bucketTime ->
        val activeBasal = activeBasalAtTimestamp(basalDataPoints, bucketTime) ?: return@forEach
        xValues += bucketTime
        yValues += activeBasal.rate.toDouble()
    }

    return BasalSeriesResult(series = if (xValues.isNotEmpty()) ChartSeries(xValues, yValues) else null)
}

internal fun buildBasalIntervals(
    startTimeSeconds: Long,
    currentTimeSeconds: Long,
    basalDataPoints: List<BasalDataPoint>
): List<BasalInterval> {
    if (basalDataPoints.isEmpty()) return emptyList()

    val sortedPoints = basalDataPoints.sortedBy { it.timestamp }
    val inWindowPoints = sortedPoints.filter { it.timestamp in startTimeSeconds..currentTimeSeconds }
    if (inWindowPoints.isEmpty()) return emptyList()

    var activePoint = sortedPoints.lastOrNull { it.timestamp <= startTimeSeconds }
    var intervalStart = startTimeSeconds
    val intervals = mutableListOf<BasalInterval>()

    inWindowPoints.forEach { point ->
        if (activePoint != null && point.timestamp > intervalStart) {
            intervals += BasalInterval(
                startTimestamp = intervalStart,
                endTimestamp = point.timestamp,
                rate = activePoint!!.rate,
                isTemp = activePoint!!.isTemp
            )
        }
        activePoint = point
        intervalStart = max(point.timestamp, startTimeSeconds)
    }

    if (activePoint != null && intervalStart < currentTimeSeconds) {
        intervals += BasalInterval(
            startTimestamp = intervalStart,
            endTimestamp = currentTimeSeconds,
            rate = activePoint!!.rate,
            isTemp = activePoint!!.isTemp
        )
    }

    return intervals
}


@Composable
fun VicoCgmChart(
    historyLogViewModel: HistoryLogViewModel?,
    modifier: Modifier = Modifier,
    timeRange: TimeRange = TimeRange.SIX_HOURS,
    previewData: ChartPreviewData? = null
) {
    val dataStore = LocalDataStore.current
    val glucoseUnit by dataStore.glucoseUnitPreference.observeAsState(GlucoseUnit.MGDL)
    val basalLimitSettings by dataStore.basalLimitSettingsResponse.observeAsState()

    // Fetch all chart data
    // La hora de "ahora" se recalcula al volver a la app/pantalla (ON_START) y al cambiar el rango.
    // Antes solo se calculaba la primera vez y se quedaba parada.
    var resumeTick by remember { mutableStateOf(0) }
    com.jwoglom.controlx2.presentation.util.LifecycleStateObserver(
        onStop = {},
        onStart = { resumeTick++ }
    )
    val currentTimeSeconds = remember(timeRange, resumeTick) {
        previewData?.currentTimeSeconds ?: Instant.now().epochSecond
    }
    val rangeSeconds = timeRange.hours * 3600L
    val startTimeSeconds = currentTimeSeconds - rangeSeconds

    val cgmDataPoints = previewData?.cgmDataPoints ?: rememberCgmChartData(historyLogViewModel, timeRange)
    val bolusChartData = if (previewData != null) {
        BolusChartData(
            events = previewData.bolusEvents,
            rawLogCount = previewData.bolusEvents.size,
            zeroUnitCount = 0,
            parseFailureCount = 0,
            sampleFailureSeqIds = emptyList()
        )
    } else {
        rememberBolusData(historyLogViewModel, timeRange)
    }
    val bolusEvents = bolusChartData.events
    val basalChartData = if (previewData != null) {
        BasalChartData(
            events = previewData.basalDataPoints,
            rawLogCount = previewData.basalDataPoints.size,
            parseFailureCount = 0,
            sampleFailureSeqIds = emptyList(),
            rawEntries = emptyList()
        )
    } else {
        rememberBasalData(
            historyLogViewModel = historyLogViewModel,
            timeRange = timeRange,
            startTimeSeconds = startTimeSeconds,
            currentTimeSeconds = currentTimeSeconds
        )
    }
    val basalDataPoints = basalChartData.events
    val carbEvents = previewData?.carbEvents ?: rememberCarbData(historyLogViewModel, timeRange)
    val modeEvents = previewData?.modeEvents ?: rememberModeData(historyLogViewModel, timeRange)

    // Escala del eje Y: hasta 310 mg/dL normalmente; si alguna lectura visible supera 300 se
    // amplia a 410 para que no se corte por arriba.
    val needsHighGlucoseRange = cgmDataPoints.any {
        it.timestamp in startTimeSeconds..currentTimeSeconds && it.value > 300f
    }
    val fixedGlucoseRange = if (needsHighGlucoseRange) Pair(30f, 410f) else Pair(30f, 310f)
    val yAxisMgdlValues = if (needsHighGlucoseRange) {
        listOf(400, 360, 320, 280, 240, 200, 160, 120, 80, 40)
    } else {
        listOf(300, 280, 240, 200, 160, 120, 80, 40)
    }
    // indices con etiqueta visible (se omiten las que quedarian demasiado juntas)
    val yAxisSparseIndices = if (needsHighGlucoseRange) setOf(0, 3, 5, 6, 7, 8, 9) else setOf(0, 2, 3, 4, 5, 6, 7)
    val fixedMaxGlucose = fixedGlucoseRange.second
    val fixedMinGlucose = fixedGlucoseRange.first
    val fixedGlucoseSpan = fixedMaxGlucose - fixedMinGlucose

    val bucketSeconds = 5L * 60L
    val bucketCount = max(1, (rangeSeconds / bucketSeconds).toInt() + 1)
    val bucketTimes = List(bucketCount) { startTimeSeconds + it * bucketSeconds }

    val chartBuckets = remember(cgmDataPoints, currentTimeSeconds, timeRange) {
        val values = MutableList(bucketCount) { Double.NaN }
        cgmDataPoints.forEach { point ->
            if (point.timestamp in startTimeSeconds..currentTimeSeconds) {
                val index = ((point.timestamp - startTimeSeconds) / bucketSeconds).toInt().coerceIn(0, bucketCount - 1)
                values[index] = point.value.toDouble()
            }
        }
        bucketTimes.mapIndexed { index, ts ->
            ChartBucket(ts, values[index].takeUnless { it.isNaN() })
        }
    }
    val glucoseValueByTimestamp = remember(chartBuckets) {
        chartBuckets.associate { it.timestamp to it.value }
    }

    // Split CGM data into segments to avoid drawing lines across gaps > 5 minutes
    // Each segment contains explicit X (timestamp) and Y (glucose) values
    // Using separate X,Y lists allows proper positioning on time axis
    val cgmSegments = remember(chartBuckets, bucketTimes) {
        val segments = mutableListOf<ChartSeries>()
        var currentSegmentStart: Int? = null

        chartBuckets.forEachIndexed { index, bucket ->
            val hasValue = bucket.value != null

            if (hasValue) {
                // Start a new segment if we don't have one, or continue current segment
                if (currentSegmentStart == null) {
                    currentSegmentStart = index
                }
            } else {
                // Gap detected - close current segment if exists
                if (currentSegmentStart != null) {
                    // Create series with explicit X (timestamps) and Y (values) for this segment
                    val xValues = mutableListOf<Long>()
                    val yValues = mutableListOf<Double>()

                    (currentSegmentStart until index).forEach { idx ->
                        xValues.add(bucketTimes[idx])
                        yValues.add(chartBuckets[idx].value ?: Double.NaN)
                    }

                    if (xValues.isNotEmpty()) {
                        segments.add(ChartSeries(xValues, yValues))
                    }
                    currentSegmentStart = null
                }
            }
        }

        // Close any remaining open segment
        if (currentSegmentStart != null) {
            val xValues = mutableListOf<Long>()
            val yValues = mutableListOf<Double>()

            (currentSegmentStart until chartBuckets.size).forEach { idx ->
                xValues.add(bucketTimes[idx])
                yValues.add(chartBuckets[idx].value ?: Double.NaN)
            }

            if (xValues.isNotEmpty()) {
                segments.add(ChartSeries(xValues, yValues))
            }
        }

        segments
    }

    val hasValidCgmData = cgmSegments.isNotEmpty() && cgmSegments.any { segment ->
        segment.yValues.any { !it.isNaN() }
    }
    val basalMaxUnitsPerHour = remember(basalLimitSettings) {
        val configuredMax = basalLimitSettings?.let { InsulinUnit.from1000To1(it.basalLimit).toDouble() }
        (configuredMax ?: 5.0).coerceAtLeast(1.0)
    }
    val basalSeriesResult = remember(bucketTimes, basalDataPoints) {
        buildBasalSeries(bucketTimes, basalDataPoints)
    }
    val visibleBasalHistoryEntries = remember(
        basalChartData.rawEntries,
        startTimeSeconds,
        currentTimeSeconds
    ) {
        basalChartData.rawEntries.filter { it.timestamp in startTimeSeconds..currentTimeSeconds }
    }
    val hasBasalSeries = basalSeriesResult.series != null
    var hoveredChartTimestamp by remember { mutableStateOf<Long?>(null) }
    var hoveredChartCanvasX by remember { mutableStateOf<Float?>(null) }
    var hoverDrivenByBasal by remember { mutableStateOf(false) }
    val hoveredBasalDataPoint = remember(hoveredChartTimestamp, basalDataPoints) {
        hoveredChartTimestamp?.let { activeBasalAtTimestamp(basalDataPoints, it) }
    }
    val basalIntervals = remember(startTimeSeconds, currentTimeSeconds, basalDataPoints) {
        buildBasalIntervals(startTimeSeconds, currentTimeSeconds, basalDataPoints)
    }
    val hoverContext = LocalContext.current
    val hoveredGlucoseLabel = remember(hoveredChartTimestamp, glucoseValueByTimestamp, glucoseUnit, hoveredBasalDataPoint, bolusEvents, carbEvents) {
        hoveredChartTimestamp?.let { timestamp ->
            var timeText = formatChartTimestamp(timestamp, SimpleDateFormat("h:mm a", Locale.getDefault()))
            // Si hay bolo o hidratos cerca del punto tocado (tolerancia del dedo segun el rango),
            // se anaden en la linea de la hora para no cambiar la altura de la etiqueta.
            val eventTolerance = maxOf(bucketSeconds, rangeSeconds / 60L)
            // Se toma el evento mas cercano al dedo y se muestran juntos todos los que estan a
            // menos de un intervalo (5 min) de el, para que bolo e hidratos salgan a la vez.
            val closestEventTs = (bolusEvents.map { it.timestamp } + carbEvents.map { it.timestamp })
                .filter { Math.abs(it - timestamp) <= eventTolerance }
                .minByOrNull { Math.abs(it - timestamp) }
            if (closestEventTs != null) {
                bolusEvents.filter { Math.abs(it.timestamp - closestEventTs) <= bucketSeconds }
                    .forEach { timeText += " \u00B7 " + (if (it.isAutomated) "Auto " else "Bolus ") + formatBolusUnits(it.units) }
                carbEvents.filter { Math.abs(it.timestamp - closestEventTs) <= bucketSeconds }
                    .forEach { timeText += " \u00B7 " + formatCarbGrams(it.grams) + " carbs" }
            }
            // Lectura exacta o la mas cercana (max. 10 min); si no hay, "--" (la etiqueta nunca desaparece).
            val g = glucoseValueByTimestamp[timestamp]?.takeIf { it > 0.0 }
                ?: glucoseValueByTimestamp.entries
                    .filter { (it.value ?: 0.0) > 0.0 && Math.abs(it.key - timestamp) <= 600L }
                    .minByOrNull { Math.abs(it.key - timestamp) }?.value
            val glucoseText = when {
                g == null -> if (glucoseUnit == GlucoseUnit.MGDL) "-- mg/dL" else "-- mmol/L"
                glucoseUnit == GlucoseUnit.MGDL -> "${g.roundToInt()} mg/dL"
                else -> "${String.format("%.1f", g.roundToInt() * GlucoseConverter.MGDL_TO_MMOL_FACTOR)} mmol/L"
            }
            val iob = com.jwoglom.controlx2.util.IobHistory.valueAt(hoverContext, timestamp)
            val iobText = if (iob != null) String.format("%.2fu IOB", iob) else "-- IOB"
            val basalText = hoveredBasalDataPoint?.let { formatBasalRate(it.rate) } ?: "-- u/h"
            "$timeText\n$glucoseText\n$iobText\n$basalText"
        }
    }
    val hoveredBasalRatio = remember(hoveredChartTimestamp, startTimeSeconds, currentTimeSeconds) {
        hoveredChartTimestamp?.let { hoveredTimestamp ->
            ((hoveredTimestamp - startTimeSeconds).toFloat() / (currentTimeSeconds - startTimeSeconds).toFloat())
                .coerceIn(0f, 1f)
        }
    }
    val basalRenderLogSignature = remember(
        timeRange,
        startTimeSeconds,
        currentTimeSeconds,
        basalDataPoints,
        basalSeriesResult
    ) {
        buildString {
            append(timeRange.label)
            append('|')
            append(startTimeSeconds)
            append('|')
            append(currentTimeSeconds)
            append('|')
            append(basalDataPoints.size)
            append('|')
            append(basalSeriesResult.series?.xValues?.size ?: 0)
            append('|')
            append(
                basalDataPoints.take(5).joinToString(";") {
                    "${it.timestamp}:${it.rate}:${it.isTemp}"
                }
            )
        }
    }
    var lastBasalRenderLogSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(basalRenderLogSignature) {
        if (lastBasalRenderLogSignature == basalRenderLogSignature) return@LaunchedEffect
        lastBasalRenderLogSignature = basalRenderLogSignature
        Timber.i(
            "VicoCgmChart basal render: range=%s window=%d..%d totalEvents=%d columnPoints=%d",
            timeRange.label,
            startTimeSeconds,
            currentTimeSeconds,
            basalDataPoints.size,
            basalSeriesResult.series?.xValues?.size ?: 0
        )
        basalDataPoints.take(8).forEachIndexed { index, event ->
            Timber.i(
                "VicoCgmChart basal visible[%d]: ts=%d (%s) rate=%.3f temp=%s duration=%s",
                index,
                event.timestamp,
                formatDebugTimestamp(event.timestamp),
                event.rate,
                event.isTemp,
                event.duration?.toString() ?: "null"
            )
        }
        basalSeriesResult.series?.xValues?.zip(basalSeriesResult.series.yValues)?.take(8)?.forEachIndexed { index, (ts, rate) ->
            Timber.i(
                "VicoCgmChart basal columnPoint[%d]: ts=%d (%s) rate=%.3f",
                index,
                ts,
                formatDebugTimestamp(ts),
                rate
            )
        }
    }
    val basalHistoryLogSignature = remember(
        timeRange,
        startTimeSeconds,
        currentTimeSeconds,
        visibleBasalHistoryEntries
    ) {
        buildString {
            append(timeRange.label)
            append('|')
            append(startTimeSeconds)
            append('|')
            append(currentTimeSeconds)
            append('|')
            append(visibleBasalHistoryEntries.size)
            append('|')
            append(
                visibleBasalHistoryEntries.joinToString(";") {
                    "${it.seqId}:${it.timestamp}:${it.details}"
                }
            )
        }
    }
    var lastBasalHistoryLogSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(basalHistoryLogSignature) {
        if (lastBasalHistoryLogSignature == basalHistoryLogSignature) return@LaunchedEffect
        lastBasalHistoryLogSignature = basalHistoryLogSignature
        Timber.i(
            "VicoCgmChart basal history: range=%s window=%d..%d visibleRawLogs=%d",
            timeRange.label,
            startTimeSeconds,
            currentTimeSeconds,
            visibleBasalHistoryEntries.size
        )
        visibleBasalHistoryEntries.forEachIndexed { index, entry ->
            Timber.i(
                "VicoCgmChart basal history[%d]: seqId=%d ts=%d (%s) %s",
                index,
                entry.seqId,
                entry.timestamp,
                formatDebugTimestamp(entry.timestamp),
                entry.details
            )
        }
    }

    val circleShape = remember { CircleShape.toVicoShape() }
    val bolusLabelColor = MaterialTheme.colorScheme.onSurface
    val bolusLabelComponent = remember(bolusLabelColor) {
        TextComponent(
            color = bolusLabelColor.toArgb(),
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
            textSizeSp = BOLUS_LABEL_TEXT_SIZE_SP,
            textAlignment = Layout.Alignment.ALIGN_CENTER,
            lineHeightSp = null,
            lineCount = 1,
            truncateAt = null,
            margins = Insets(0f, 0f, 0f, 4f),
            padding = Insets(6f, 2f, 6f, 2f),
            background = null,
            minWidth = TextComponent.MinWidth.Companion.fixed(0f)
        )
    }

    val manualIndicatorComponent = rememberShapeComponent(
        fill(InsulinColors.Bolus),
        circleShape,
        Insets(),
        fill(ComposeColor.White),
        BOLUS_MARKER_STROKE_DP.dp,
        null
    )
    val autoIndicatorComponent = rememberShapeComponent(
        fill(InsulinColors.AutoBolus),
        circleShape,
        Insets(),
        fill(ComposeColor.White),
        BOLUS_MARKER_STROKE_DP.dp,
        null
    )

    // Carb marker components (orange rounded square)
    val carbRoundedSquareShape = remember { RoundedCornerShape(CARB_MARKER_CORNER_RADIUS_DP.dp).toVicoShape() }
    val carbLabelComponent = remember(bolusLabelColor) {
        TextComponent(
            color = bolusLabelColor.toArgb(),
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
            textSizeSp = CARB_LABEL_TEXT_SIZE_SP,
            textAlignment = Layout.Alignment.ALIGN_CENTER,
            lineHeightSp = null,
            lineCount = 1,
            truncateAt = null,
            margins = Insets(0f, 0f, 0f, 4f),
            padding = Insets(6f, 2f, 6f, 2f),
            background = null,
            minWidth = TextComponent.MinWidth.Companion.fixed(0f)
        )
    }
    val carbIndicatorComponent = rememberShapeComponent(
        fill(CarbColor),
        carbRoundedSquareShape,
        Insets(),
        fill(ComposeColor.White),
        CARB_MARKER_STROKE_DP.dp,
        null
    )

    // Separate model producers keep the CGM/bolus chart and the basal chart aligned on X
    // while allowing each chart to have its own Y range.
    val cgmModelProducer = remember { CartesianChartModelProducer() }
    val basalModelProducer = remember { CartesianChartModelProducer() }

    val axisTimeFormatter = remember {
        SimpleDateFormat("h:mm a", Locale.getDefault())
    }
    val markerContext = LocalContext.current
    val markerValueFormatter = remember(glucoseUnit, glucoseValueByTimestamp) {
        DefaultCartesianMarker.ValueFormatter { _, targets ->
            val lineTarget = targets.filterIsInstance<LineCartesianLayerMarkerTarget>().firstOrNull()
            val entry = lineTarget?.points?.firstOrNull()?.entry ?: return@ValueFormatter ""
            // Handle NaN values and invalid data safely
            if (entry.x.isNaN() || entry.y.isNaN()) {
                return@ValueFormatter ""
            }
            // entry.x is now a timestamp in seconds
            val timestamp = entry.x.toLong()
            // Si justo ese instante no tiene lectura, usa la mas cercana (max. 10 min) en vez de
            // devolver "" (antes la etiqueta, el IOB y la linea desaparecian).
            val glucoseAtTimestamp = glucoseValueByTimestamp[timestamp]?.takeIf { it > 0.0 }
                ?: glucoseValueByTimestamp.entries
                    .filter { (it.value ?: 0.0) > 0.0 && Math.abs(it.key - timestamp) <= 600L }
                    .minByOrNull { Math.abs(it.key - timestamp) }?.value
                ?: return@ValueFormatter ""
            val timeText = formatChartTimestamp(timestamp, axisTimeFormatter)
            val glucoseValue = glucoseAtTimestamp.roundToInt()
            val glucoseText = when (glucoseUnit) {
                GlucoseUnit.MGDL -> "$glucoseValue mg/dL"
                GlucoseUnit.MMOL -> "${String.format("%.1f", glucoseValue * GlucoseConverter.MGDL_TO_MMOL_FACTOR)} mmol/L"
            }
            // IOB real de la bomba registrado en ese momento ("--" si no hay dato, p. ej. antes de instalar)
            val iobAtTimestamp = com.jwoglom.controlx2.util.IobHistory.valueAt(markerContext, timestamp)
            val iobText = if (iobAtTimestamp != null) String.format("%.2fu IOB", iobAtTimestamp) else "-- IOB"
            "$timeText\n$glucoseText\n$iobText"
        }
    }
    val dragMarkerLabelColor = MaterialTheme.colorScheme.onSurface
    val dragMarkerLabel = remember(dragMarkerLabelColor) {
        TextComponent(
            color = dragMarkerLabelColor.toArgb(),
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
            textSizeSp = 12f,
            textAlignment = Layout.Alignment.ALIGN_CENTER,
            lineHeightSp = null,
            lineCount = 4,
            truncateAt = null,
            margins = Insets(4f, 4f, 4f, 4f),
            padding = Insets(6f, 4f, 6f, 4f),
            background = null,
            minWidth = TextComponent.MinWidth.Companion.fixed(0f)
        )
    }
    // Re-enable the drag marker with the NaN-safe fork
    val dragMarker = rememberDefaultCartesianMarker(
        label = dragMarkerLabel,
        valueFormatter = DefaultCartesianMarker.ValueFormatter { _, _ -> "" },
        guideline = null
    )
    val dragMarkerNoInset = remember(dragMarker) { FixedTopInsetMarker(dragMarker, CHART_TOP_INSET_DP) }
    // El estado del toque lo gestiona un detector de puntero propio (misma conversion tiempo<->x
    // para linea, etiqueta e IOB); el marcador de Vico ya no pinta linea ni texto.
    val cgmMarkerVisibilityListener = remember {
        object : CartesianMarkerVisibilityListener {
            override fun onShown(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {}
            override fun onUpdated(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {}
            override fun onHidden(marker: CartesianMarker) {}
        }
    }
    val axisLabels = remember(startTimeSeconds, currentTimeSeconds) {
        val offsets = listOf(0L, rangeSeconds / 2, rangeSeconds)
        offsets.map { offset ->
            val ts = startTimeSeconds + offset
            axisTimeFormatter.format(Date(ts * 1000))
        }
    }

    LaunchedEffect(cgmSegments, hasValidCgmData) {
        if (hasValidCgmData && cgmSegments.isNotEmpty()) {
            cgmModelProducer.runTransaction {
                lineSeries {
                    cgmSegments.forEach { segment ->
                        series(segment.xValues, segment.yValues)
                    }
                }
            }
        }
    }
    LaunchedEffect(basalSeriesResult, hasBasalSeries) {
        if (hasBasalSeries) {
            basalModelProducer.runTransaction {
                columnSeries {
                    basalSeriesResult.series?.let { basalSeries ->
                        series(basalSeries.xValues, basalSeries.yValues)
                    }
                }
            }
        }
    }

    // Solo se oculta todo si no hay ni glucosa ni basal; si falla el sensor, la basal se sigue dibujando.
    if ((cgmDataPoints.isEmpty() || !hasValidCgmData) && !hasBasalSeries) {
        // Show placeholder when no data
        Text(
            text = "CGM data unavailable",
            modifier = modifier.fillMaxWidth().height(300.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    } else {
        val yAxisLabels = remember(fixedGlucoseRange, glucoseUnit) {
            val mgdlValues = yAxisMgdlValues
            val sparseIndices = yAxisSparseIndices // indices to show labels for
            when (glucoseUnit) {
                GlucoseUnit.MGDL -> mgdlValues.mapIndexed { i, v ->
                    if (i in sparseIndices) "$v" else " "
                }
                GlucoseUnit.MMOL -> mgdlValues.mapIndexed { i, v ->
                    if (i in sparseIndices) String.format("%.1f", v * GlucoseConverter.MGDL_TO_MMOL_FACTOR) else " "
                }
            }
        }
        val basalYAxisLabels = remember(basalMaxUnitsPerHour) {
            listOf(
                formatBasalAxisLabel(basalMaxUnitsPerHour),
                formatBasalAxisLabel(basalMaxUnitsPerHour / 2.0),
                formatBasalAxisLabel(0.0)
            )
        }

        // Create persistent markers for bolus events
        // Use actual timestamps as X positions for markers
        val bolusMarkerPoints = remember(bolusEvents, startTimeSeconds, currentTimeSeconds, hasValidCgmData) {
            if (bolusEvents.isEmpty() || !hasValidCgmData) {
                emptyList<BolusMarkerPoint>()
            } else {
                bolusEvents.mapNotNull { bolus ->
                    // Only include boluses within the time range
                    if (bolus.timestamp in startTimeSeconds..currentTimeSeconds) {
                        BolusMarkerPoint(
                            markerTimestamp = snapTimestampToBucket(
                                timestampSeconds = bolus.timestamp,
                                startTimeSeconds = startTimeSeconds,
                                bucketSeconds = bucketSeconds,
                                bucketCount = bucketCount
                            ),
                            event = bolus
                        )
                    } else {
                        null
                    }
                }
            }
        }
        val renderLogSignature = remember(
            bolusMarkerPoints,
            bolusEvents,
            startTimeSeconds,
            currentTimeSeconds,
            hasValidCgmData,
            timeRange
        ) {
            buildString {
                append(timeRange.label)
                append('|')
                append(hasValidCgmData)
                append('|')
                append(startTimeSeconds)
                append('|')
                append(currentTimeSeconds)
                append('|')
                append(bolusEvents.size)
                append('|')
                append(bolusMarkerPoints.size)
                append('|')
                append(bolusMarkerPoints.take(5).joinToString(";") {
                    "${it.event.timestamp}->${it.markerTimestamp}:${it.event.units}"
                })
            }
        }
        var lastRenderLogSignature by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(renderLogSignature) {
            if (lastRenderLogSignature == renderLogSignature) return@LaunchedEffect
            lastRenderLogSignature = renderLogSignature
            Timber.i(
                "VicoCgmChart bolus render: range=%s hasValidCgmData=%s window=%d..%d totalEvents=%d visibleMarkers=%d",
                timeRange.label,
                hasValidCgmData,
                startTimeSeconds,
                currentTimeSeconds,
                bolusEvents.size,
                bolusMarkerPoints.size
            )
            bolusMarkerPoints.take(5).forEachIndexed { index, markerPoint ->
                Timber.i(
                    "VicoCgmChart bolus marker[%d]: eventTs=%d (%s) markerTs=%d (%s) units=%.3f auto=%s type=%s",
                    index,
                    markerPoint.event.timestamp,
                    formatDebugTimestamp(markerPoint.event.timestamp),
                    markerPoint.markerTimestamp,
                    formatDebugTimestamp(markerPoint.markerTimestamp),
                    markerPoint.event.units,
                    markerPoint.event.isAutomated,
                    markerPoint.event.bolusType
                )
            }
        }
        
        // Enhanced label component for detailed tooltips (multi-line)
        val detailedBolusLabelComponent = remember(bolusLabelColor) {
            TextComponent(
                color = bolusLabelColor.toArgb(),
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
                textSizeSp = 10f,  // Slightly smaller for multi-line
                textAlignment = Layout.Alignment.ALIGN_CENTER,
                lineHeightSp = null,
                lineCount = 2,  // Allow 2 lines
                truncateAt = null,
                margins = Insets(0f, 0f, 0f, 4f),
                padding = Insets(6f, 2f, 6f, 2f),
                background = null,
                minWidth = TextComponent.MinWidth.Companion.fixed(0f)
            )
        }

        val detailedCarbLabelComponent = remember(bolusLabelColor) {
            TextComponent(
                color = bolusLabelColor.toArgb(),
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
                textSizeSp = 10f,
                textAlignment = Layout.Alignment.ALIGN_CENTER,
                lineHeightSp = null,
                lineCount = 2,
                truncateAt = null,
                margins = Insets(0f, 0f, 0f, 4f),
                padding = Insets(6f, 2f, 6f, 2f),
                background = null,
                minWidth = TextComponent.MinWidth.Companion.fixed(0f)
            )
        }

        val bolusMarkers = remember(
            bolusMarkerPoints,
            detailedBolusLabelComponent,
            manualIndicatorComponent,
            autoIndicatorComponent
        ) {
            bolusMarkerPoints.map { markerPoint ->
                val indicator = if (markerPoint.event.isAutomated) {
                    autoIndicatorComponent
                } else {
                    manualIndicatorComponent
                }
                val marker = createBolusMarker(
                    labelComponent = detailedBolusLabelComponent,
                    indicatorComponent = indicator,
                    labelText = formatBolusTooltip(
                        markerPoint.event.units,
                        markerPoint.event.isAutomated,
                        markerPoint.event.timestamp
                    )
                )
                markerPoint.markerTimestamp.toDouble() to marker
            }
        }

        // Create carb marker points
        val carbMarkerPoints = remember(carbEvents, startTimeSeconds, currentTimeSeconds, hasValidCgmData) {
            if (carbEvents.isEmpty() || !hasValidCgmData) {
                emptyList<CarbMarkerPoint>()
            } else {
                carbEvents.mapNotNull { carb ->
                    if (carb.timestamp in startTimeSeconds..currentTimeSeconds) {
                        CarbMarkerPoint(
                            markerTimestamp = snapTimestampToBucket(
                                timestampSeconds = carb.timestamp,
                                startTimeSeconds = startTimeSeconds,
                                bucketSeconds = bucketSeconds,
                                bucketCount = bucketCount
                            ),
                            event = carb
                        )
                    } else {
                        null
                    }
                }
            }
        }

        val carbMarkers = remember(
            carbMarkerPoints,
            detailedCarbLabelComponent,
            carbIndicatorComponent
        ) {
            carbMarkerPoints.map { markerPoint ->
                val marker = createCarbMarker(
                    labelComponent = detailedCarbLabelComponent,
                    indicatorComponent = carbIndicatorComponent,
                    labelText = formatCarbTooltip(markerPoint.event.grams, markerPoint.event.timestamp)
                )
                markerPoint.markerTimestamp.toDouble() to marker
            }
        }

        val persistentMarkers = remember(bolusMarkers, carbMarkers) {
            if (bolusMarkers.isEmpty() && carbMarkers.isEmpty()) {
                null
            } else {
                { scope: PersistentMarkerScope, _: ExtraStore ->
                    bolusMarkers.forEach { (xValue, marker) ->
                        with(scope) {
                            marker.at(xValue)
                        }
                    }
                    carbMarkers.forEach { (xValue, marker) ->
                        with(scope) {
                            marker.at(xValue)
                        }
                    }
                }
            }
        }
        
        // Eje X fijo = todo el rango de tiempo (primer a ultimo bucket). Antes era "de la primera a la
        // ultima lectura", asi que si faltaban lecturas al principio o al final (p. ej. en 24 h), la curva
        // se estiraba y no coincidia con las horas del eje ni con la basal.
        val fixedMinX = bucketTimes.first().toDouble()
        val fixedMaxX = bucketTimes.last().toDouble()
        val cgmLineRangeProvider = remember(fixedMinX, fixedMaxX) {
            object : CartesianLayerRangeProvider {
                override fun getMinX(minX: Double, maxX: Double, extraStore: ExtraStore): Double = fixedMinX
                override fun getMaxX(minX: Double, maxX: Double, extraStore: ExtraStore): Double = fixedMaxX
                override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double = fixedMinGlucose.toDouble()
                override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double = fixedMaxGlucose.toDouble()
            }
        }
        val basalLineRangeProvider = remember(basalMaxUnitsPerHour, fixedMinX, fixedMaxX) {
            object : CartesianLayerRangeProvider {
                override fun getMinX(minX: Double, maxX: Double, extraStore: ExtraStore): Double = fixedMinX
                override fun getMaxX(minX: Double, maxX: Double, extraStore: ExtraStore): Double = fixedMaxX
                override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double = 0.0
                override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double = basalMaxUnitsPerHour
            }
        }
        val cgmLineLayer = rememberLineCartesianLayer(
            rangeProvider = cgmLineRangeProvider
        )
        val basalColumnLayer = rememberColumnCartesianLayer(
            columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                rememberLineComponent(
                    fill(InsulinColors.Basal),
                    thickness = 28.dp
                )
            ),
            columnCollectionSpacing = 0.dp,
            rangeProvider = basalLineRangeProvider
        )
        val cgmScrollState = rememberVicoScrollState(
            scrollEnabled = false,
            initialScroll = Scroll.Absolute.End
        )
        val basalScrollState = rememberVicoScrollState(
            scrollEnabled = false,
            initialScroll = Scroll.Absolute.End
        )

        LaunchedEffect(timeRange, currentTimeSeconds) {
            cgmScrollState.scroll(Scroll.Absolute.End)
            basalScrollState.scroll(Scroll.Absolute.End)
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(CGM_CHART_HEIGHT_DP.dp)
        ) {
            if (modeEvents.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .align(Alignment.TopCenter)
                ) {
                    val chartWidth = size.width
                    val bandHeight = size.height

                    modeEvents.forEach { modeEvent ->
                        val modeStartRatio = ((modeEvent.timestamp - startTimeSeconds).toFloat() / rangeSeconds).coerceIn(0f, 1f)
                        val startX = modeStartRatio * chartWidth
                        val durationSeconds = (modeEvent.duration ?: 120) * 60L
                        val modeEndTime = modeEvent.timestamp + durationSeconds
                        val modeEndRatio = ((modeEndTime - startTimeSeconds).toFloat() / rangeSeconds).coerceIn(0f, 1f)
                        val endX = modeEndRatio * chartWidth

                        if (endX > 0 && startX < chartWidth) {
                            val bandColor = when (modeEvent.mode) {
                                TherapyMode.SLEEP -> ModeColors.SleepBand
                                TherapyMode.EXERCISE -> ModeColors.ExerciseBand
                                else -> ComposeColor.Transparent
                            }

                            drawRect(
                                color = bandColor,
                                topLeft = androidx.compose.ui.geometry.Offset(startX.coerceAtLeast(0f), 0f),
                                size = androidx.compose.ui.geometry.Size(
                                    width = (endX - startX).coerceAtLeast(8f),
                                    height = bandHeight
                                )
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxSize()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(CHART_Y_AXIS_WIDTH_DP.dp)
                        .padding(end = 1.dp)
                ) {
                    // Misma escala que la linea: 30..310 (o 410) mg/dL sobre la altura libre (sin el hueco de arriba)
                    val plotHeight = maxHeight - CHART_TOP_INSET_DP.dp
                    val yAxisValues = yAxisMgdlValues
                    yAxisLabels.forEachIndexed { i, label ->
                        if (label.isNotBlank()) {
                            val fromTop = (fixedMaxGlucose - yAxisValues[i]) / fixedGlucoseSpan
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(y = CHART_TOP_INSET_DP.dp + plotHeight * fromTop)
                                    // Centra el texto en su valor con su altura REAL (antes se
                                    // suponian 16 dp, y con letra grande quedaba ~2-3 dp mas abajo)
                                    .layout { measurable, constraints ->
                                        val p = measurable.measure(constraints)
                                        layout(p.width, p.height) { p.placeRelative(0, -p.height / 2) }
                                    }
                            )
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(1f)
                        .pointerInput(startTimeSeconds, currentTimeSeconds, bucketSeconds, bucketCount) {
                            awaitPointerEventScope {
                                while (true) {
                                    // Pasada Initial y sin consumir: solo observa, Vico sigue a lo suyo.
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull()
                                    if (change == null || !change.pressed) {
                                        hoverDrivenByBasal = false
                                        hoveredChartTimestamp = null
                                    } else {
                                        hoverDrivenByBasal = false
                                        hoveredChartTimestamp = hoverTimestampForPosition(
                                            x = change.position.x,
                                            width = size.width.toFloat(),
                                            startTimeSeconds = startTimeSeconds,
                                            currentTimeSeconds = currentTimeSeconds,
                                            bucketSeconds = bucketSeconds,
                                            bucketCount = bucketCount
                                        )
                                    }
                                }
                            }
                        }
                ) {
                    val hoveredCgmOffset = hoveredBasalRatio?.let { ratio ->
                        (maxWidth * ratio) - 26.dp
                    }
                    val guidelineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)

                    // Sin lecturas validas no se dibuja el grafico: el productor conservaba el modelo
                    // anterior (otro rango) y mostraba lecturas viejas bajo "CGM data unavailable".
                    if (hasValidCgmData) {
                        CartesianChartHost(
                            chart = rememberCartesianChart(
                                cgmLineLayer,
                                marker = dragMarkerNoInset,
                                markerVisibilityListener = cgmMarkerVisibilityListener,
                                persistentMarkers = persistentMarkers
                            ),
                            scrollState = cgmScrollState,
                            consumeMoveEvents = true,
                            modelProducer = cgmModelProducer,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // x exacto del marcador de Vico (coincide con su propia linea, asi no hay dos);
                    // si se arrastra sobre la basal, se usa la proporcion de tiempo.
                    if (cgmDataPoints.isEmpty() || !hasValidCgmData) {
                        Text(
                            text = "CGM data unavailable",
                            modifier = Modifier.align(Alignment.Center),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (hoveredBasalRatio != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val x = size.width * hoveredBasalRatio
                            drawLine(
                                color = guidelineColor,
                                start = androidx.compose.ui.geometry.Offset(x, 0f),
                                end = androidx.compose.ui.geometry.Offset(x, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }

                    if (hoveredGlucoseLabel != null && hoveredBasalRatio != null) {
                        Text(
                            text = hoveredGlucoseLabel,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .centeredAtX(constraints.maxWidth * hoveredBasalRatio)
                                .padding(top = 2.dp),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(BASAL_CHART_HEIGHT_DP.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(CHART_Y_AXIS_WIDTH_DP.dp)
                    .padding(end = 1.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                basalYAxisLabels.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f)
                    .pointerInput(startTimeSeconds, currentTimeSeconds, bucketSeconds, bucketCount) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                hoverDrivenByBasal = true
                                hoveredChartTimestamp = hoverTimestampForPosition(
                                    x = offset.x,
                                    width = size.width.toFloat(),
                                    startTimeSeconds = startTimeSeconds,
                                    currentTimeSeconds = currentTimeSeconds,
                                    bucketSeconds = bucketSeconds,
                                    bucketCount = bucketCount
                                )
                            },
                            onDragEnd = {
                                hoverDrivenByBasal = false
                                hoveredChartTimestamp = null
                            },
                            onDragCancel = {
                                hoverDrivenByBasal = false
                                hoveredChartTimestamp = null
                            }
                        ) { change, _ ->
                            hoverDrivenByBasal = true
                            hoveredChartTimestamp = hoverTimestampForPosition(
                                x = change.position.x,
                                width = size.width.toFloat(),
                                startTimeSeconds = startTimeSeconds,
                                currentTimeSeconds = currentTimeSeconds,
                                bucketSeconds = bucketSeconds,
                                bucketCount = bucketCount
                            )
                            change.consume()
                        }
                    }
            ) {
                val hoveredBasalOffset = hoveredBasalRatio?.let { ratio ->
                    (maxWidth * ratio) - 18.dp
                }
                val guidelineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val chartWidth = size.width
                    val chartHeight = size.height
                    val rangeSpan = (currentTimeSeconds - startTimeSeconds).toFloat().coerceAtLeast(1f)

                    basalIntervals.forEach { interval ->
                        val startRatio = ((interval.startTimestamp - startTimeSeconds).toFloat() / rangeSpan).coerceIn(0f, 1f)
                        val endRatio = ((interval.endTimestamp - startTimeSeconds).toFloat() / rangeSpan).coerceIn(0f, 1f)
                        val left = startRatio * chartWidth
                        val right = endRatio * chartWidth
                        val normalizedRate = (interval.rate / basalMaxUnitsPerHour.toFloat()).coerceIn(0f, 1f)
                        val top = chartHeight * (1f - normalizedRate)

                        if (right > left) {
                            drawRect(
                                color = if (interval.isTemp) InsulinColors.TempBasal else InsulinColors.Basal,
                                topLeft = androidx.compose.ui.geometry.Offset(left, top),
                                size = androidx.compose.ui.geometry.Size(right - left, chartHeight - top)
                            )
                        }
                    }
                }

                if (hoveredBasalRatio != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val x = size.width * hoveredBasalRatio
                        drawLine(
                            color = guidelineColor,
                            start = androidx.compose.ui.geometry.Offset(x, 0f),
                            end = androidx.compose.ui.geometry.Offset(x, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }

            }
        }

        if (axisLabels.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.Small))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(Modifier.width(CHART_Y_AXIS_WIDTH_DP.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    axisLabels.forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Mode legend if modes are present
        if (modeEvents.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.ExtraSmall))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasSleep = modeEvents.any { it.mode == TherapyMode.SLEEP }
                val hasExercise = modeEvents.any { it.mode == TherapyMode.EXERCISE }

                if (hasSleep) {
                    Surface(
                        modifier = Modifier.width(16.dp).height(8.dp),
                        color = ModeColors.SleepBand,
                        shape = RoundedCornerShape(2.dp)
                    ) {}
                    Spacer(Modifier.width(Spacing.ExtraSmall))
                    Text(
                        "Sleep",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasSleep && hasExercise) {
                    Spacer(Modifier.width(Spacing.Medium))
                }
                if (hasExercise) {
                    Surface(
                        modifier = Modifier.width(16.dp).height(8.dp),
                        color = ModeColors.ExerciseBand,
                        shape = RoundedCornerShape(2.dp)
                    ) {}
                    Spacer(Modifier.width(Spacing.ExtraSmall))
                    Text(
                        "Exercise",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// Chart Legend Component
@Composable
fun ChartLegend(
    showCarbs: Boolean = true,
    showBasal: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendItem(
            color = GlucoseColors.InRange,
            label = "Glucose",
            shape = LegendShape.LINE
        )
        LegendItem(
            color = InsulinColors.Bolus,
            label = "Bolus",
            shape = LegendShape.CIRCLE
        )
        if (showCarbs) {
            LegendItem(
                color = CarbColor,
                label = "Carbs",
                shape = LegendShape.SQUARE
            )
        }
        if (showBasal) {
            LegendItem(
                color = InsulinColors.Basal,
                label = "Basal",
                shape = LegendShape.LINE
            )
        }
    }
}

enum class LegendShape {
    LINE, CIRCLE, SQUARE
}

@Composable
private fun LegendItem(
    color: ComposeColor,
    label: String,
    shape: LegendShape,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ExtraSmall)
    ) {
        when (shape) {
            LegendShape.LINE -> {
                Surface(
                    modifier = Modifier
                        .width(16.dp)
                        .height(3.dp),
                    color = color,
                    shape = RoundedCornerShape(1.dp)
                ) {}
            }
            LegendShape.CIRCLE -> {
                Surface(
                    modifier = Modifier.width(10.dp).height(10.dp),
                    color = color,
                    shape = CircleShape
                ) {}
            }
            LegendShape.SQUARE -> {
                Surface(
                    modifier = Modifier.width(10.dp).height(10.dp),
                    color = color,
                    shape = RoundedCornerShape(2.dp)
                ) {}
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Time range selector component
@Composable
fun ChartTimeRangeSelector(
    selectedRange: TimeRange,
    onRangeSelected: (TimeRange) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ExtraSmall)
    ) {
        TimeRange.values().forEach { range ->
            FilterChip(
                modifier = Modifier.height(28.dp),
                selected = range == selectedRange,
                onClick = { onRangeSelected(range) },
                label = {
                    Text(
                        range.label,
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                leadingIcon = if (range == selectedRange) {
                    {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.width(12.dp).height(12.dp)
                        )
                    }
                } else null
            )
        }
    }
}

@Composable
fun VicoCgmChartCard(
    historyLogViewModel: HistoryLogViewModel?,
    modifier: Modifier = Modifier,
    previewData: ChartPreviewData? = null
) {
    val context = LocalContext.current
    val prefs = remember(context) { Prefs(context) }
    var selectedTimeRange by remember {
        mutableStateOf(
            prefs.dashboardChartTimeRange()?.toTimeRangeOrNull() ?: TimeRange.SIX_HOURS
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.Small, vertical = Spacing.Small),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = Elevation.Card),
        shape = RoundedCornerShape(Spacing.CardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = Spacing.ExtraSmall,
                    end = Spacing.CardPadding,
                    top = Spacing.Small,
                    bottom = Spacing.CardPadding
                )
        ) {
            // Header with time range selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartTimeRangeSelector(
                    selectedRange = selectedTimeRange,
                    onRangeSelected = {
                        selectedTimeRange = it
                        prefs.setDashboardChartTimeRange(it.name)
                    }
                )
            }

            Spacer(Modifier.height(Spacing.Medium))

            // The chart
            VicoCgmChart(
                historyLogViewModel = historyLogViewModel,
                timeRange = selectedTimeRange,
                previewData = previewData
            )

        }
    }
}

private fun createCgmPreviewData(values: List<Int>, baseTimestamp: Long = 1700000000L): List<CgmDataPoint> {
    return values.mapIndexed { index, mgdl ->
        CgmDataPoint(
            timestamp = baseTimestamp + (index * 300L),
            value = mgdl.toFloat()
        )
    }
}

private fun createBolusPreviewData(
    baseTimestamp: Long,
    entries: List<Triple<Int, Float, Boolean>>
): List<BolusEvent> {
    return entries.mapIndexed { idx, (fiveMinuteIndex, units, automated) ->
        BolusEvent(
            timestamp = baseTimestamp + (fiveMinuteIndex * 300L),
            units = units,
            isAutomated = automated,
            bolusType = if (automated) "AUTO" else "MANUAL-$idx"
        )
    }
}

private fun createCarbPreviewData(
    baseTimestamp: Long,
    entries: List<Pair<Int, Int>>  // Pair of (fiveMinuteIndex, grams)
): List<CarbEvent> {
    return entries.map { (fiveMinuteIndex, grams) ->
        CarbEvent(
            timestamp = baseTimestamp + (fiveMinuteIndex * 300L),
            grams = grams,
            note = null
        )
    }
}

private fun createModePreviewData(
    baseTimestamp: Long,
    entries: List<Triple<Int, TherapyMode, Int?>>  // Triple of (fiveMinuteIndex, mode, durationMinutes)
): List<ModeEvent> {
    return entries.map { (fiveMinuteIndex, mode, duration) ->
        ModeEvent(
            timestamp = baseTimestamp + (fiveMinuteIndex * 300L),
            mode = mode,
            duration = duration
        )
    }
}

@Preview(showBackground = true, name = "Normal Range")
@Composable
internal fun VicoCgmChartCardNormalPreview() {
    ControlX2Theme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SurfaceBackground
        ) {
            val sampleValues = listOf(
                120, 125, 130, 128, 125, 122, 118, 115, 120, 125, 130, 135, 140, 145, 142, 138, 135, 130, 125, 120,
                118, 115, 112, 110, 115, 120, 125, 130, 135, 138, 140, 142, 145, 148, 150, 152, 155, 158, 160, 162
            )
            val cgmDataPoints = createCgmPreviewData(sampleValues)
            val previewData = ChartPreviewData(
                cgmDataPoints = cgmDataPoints,
                currentTimeSeconds = cgmDataPoints.lastOrNull()?.timestamp
            )

            VicoCgmChartCard(
                historyLogViewModel = null,
                previewData = previewData
            )
        }
    }
}

@Preview(showBackground = true, name = "High Glucose Spike")
@Composable
internal fun VicoCgmChartCardHighPreview() {
    ControlX2Theme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SurfaceBackground
        ) {
            val sampleValues = listOf(
                140, 145, 150, 160, 175, 190, 205, 220, 235, 250, 265, 280, 290, 295, 290, 280, 270, 255, 240, 225,
                210, 195, 180, 170, 160, 155, 150, 145, 140, 135, 130, 125, 120, 118, 115, 120, 125, 130, 128, 125
            )
            val cgmDataPoints = createCgmPreviewData(sampleValues)
            val previewData = ChartPreviewData(
                cgmDataPoints = cgmDataPoints,
                currentTimeSeconds = cgmDataPoints.lastOrNull()?.timestamp
            )

            VicoCgmChartCard(
                historyLogViewModel = null,
                previewData = previewData
            )
        }
    }
}

@Preview(showBackground = true, name = "Low Glucose")
@Composable
internal fun VicoCgmChartCardLowPreview() {
    val sampleValues = listOf(
        120, 115, 110, 105, 100, 95, 90, 85, 80, 75, 70, 65, 60, 58, 55, 58, 62, 68, 75, 82,
        90, 98, 105, 112, 118, 125, 130, 135, 138, 140, 142, 140, 138, 135, 132, 130, 128, 125, 122, 120
    )

    ControlX2Theme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SurfaceBackground
        ) {
            val cgmDataPoints = createCgmPreviewData(sampleValues)
            val previewData = ChartPreviewData(
                cgmDataPoints = cgmDataPoints,
                currentTimeSeconds = cgmDataPoints.lastOrNull()?.timestamp
            )
            VicoCgmChartCard(
                historyLogViewModel = null,
                previewData = previewData
            )
        }
    }
}

@Preview(showBackground = true, name = "Volatile Glucose")
@Composable
internal fun VicoCgmChartCardVolatilePreview() {
    val sampleValues = listOf(
        150, 165, 145, 170, 140, 180, 135, 190, 130, 200, 125, 210, 120, 205, 125, 195, 135, 180, 145, 165,
        155, 150, 160, 145, 170, 140, 175, 138, 180, 135, 185, 132, 180, 135, 170, 140, 160, 145, 150, 148
    )

    ControlX2Theme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SurfaceBackground
        ) {
            val cgmDataPoints = createCgmPreviewData(sampleValues)
            val previewData = ChartPreviewData(
                cgmDataPoints = cgmDataPoints,
                currentTimeSeconds = cgmDataPoints.lastOrNull()?.timestamp
            )
            VicoCgmChartCard(
                historyLogViewModel = null,
                previewData = previewData
            )
        }
    }
}

@Preview(showBackground = true, name = "Steady Trend")
@Composable
internal fun VicoCgmChartCardSteadyPreview() {
    val sampleValues = listOf(
        110, 110, 111, 111, 112, 112, 113, 113, 114, 114, 115, 115, 116, 116, 117, 117, 118, 118, 119, 119,
        120, 120, 121, 121, 122, 122, 123, 123, 124, 124, 125, 125, 126, 126, 127, 127, 128, 128, 129, 129
    )

    ControlX2Theme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SurfaceBackground
        ) {
            val cgmDataPoints = createCgmPreviewData(sampleValues)
            val previewData = ChartPreviewData(
                cgmDataPoints = cgmDataPoints,
                currentTimeSeconds = cgmDataPoints.lastOrNull()?.timestamp
            )
            VicoCgmChartCard(
                historyLogViewModel = null,
                previewData = previewData
            )
        }
    }
}


@Preview(showBackground = true, name = "With Boluses, Basal, and Carbs")
@Composable
internal fun VicoCgmChartCardWithBolusPreview() {

    val baseTimestamp = 1700000000L

    // CGM data
    val cgmValues = listOf(
        120, 125, 130, 135, 140, 150, 160, 170, 180, 190, 200, 210, 220, 225, 220, 210, 200, 190, 180, 170,
        160, 155, 150, 145, 140, 135, 130, 125, 120, 118, 115, 120, 125, 130, 128, 125, 122, 120, 118, 115
    )

    val bolusEvents = createBolusPreviewData(
        baseTimestamp = baseTimestamp,
        entries = listOf(
            Triple(5, 5.2f, false),   // Manual bolus at 25 minutes
            Triple(10, 1.5f, true),   // Auto bolus at 50 minutes
            Triple(15, 2.0f, true),   // Auto bolus at 75 minutes
            Triple(30, 4.0f, false)   // Manual bolus at 150 minutes
        )
    )

    // Basal data - mix of scheduled and temp basals
    val basalDataPoints = listOf(
        BasalDataPoint(timestamp = baseTimestamp, rate = 1.0f, isTemp = false, duration = null),
        BasalDataPoint(timestamp = baseTimestamp + (15 * 300L), rate = 0.5f, isTemp = true, duration = 30),  // Temp basal at 75 min
        BasalDataPoint(timestamp = baseTimestamp + (21 * 300L), rate = 1.0f, isTemp = false, duration = null), // Back to scheduled at 105 min
        BasalDataPoint(timestamp = baseTimestamp + (28 * 300L), rate = 1.5f, isTemp = false, duration = null)  // Scheduled increase at 140 min
    )

    // Carb data - meals and snacks
    val carbEvents = createCarbPreviewData(
        baseTimestamp = baseTimestamp,
        entries = listOf(
            Pair(4, 45),    // 45g carbs at 20 minutes (breakfast)
            Pair(25, 30),   // 30g carbs at 125 minutes (snack)
            Pair(35, 60)    // 60g carbs at 175 minutes (lunch)
        )
    )

    // Mode events - Sleep and Exercise modes
    val modeEvents = createModePreviewData(
        baseTimestamp = baseTimestamp,
        entries = listOf(
            Triple(0, TherapyMode.SLEEP, 60),      // Sleep mode at start for 60 min
            Triple(20, TherapyMode.EXERCISE, 45)  // Exercise mode at 100 min for 45 min
        )
    )

    ControlX2Theme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SurfaceBackground
        ) {
            val cgmDataPoints = createCgmPreviewData(cgmValues, baseTimestamp)
            val previewData = ChartPreviewData(
                cgmDataPoints = cgmDataPoints,
                bolusEvents = bolusEvents,
                basalDataPoints = basalDataPoints,
                carbEvents = carbEvents,
                modeEvents = modeEvents,
                currentTimeSeconds = cgmDataPoints.lastOrNull()?.timestamp
            )
            VicoCgmChartCard(
                historyLogViewModel = null,
                previewData = previewData
            )
        }
    }
}
