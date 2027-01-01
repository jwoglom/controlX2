package com.jwoglom.controlx2.complications

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import com.jwoglom.controlx2.clientcomm.ClientConnectionState
import com.jwoglom.controlx2.clientcomm.ClientMessageHandler
import com.jwoglom.controlx2.clientcomm.ClientSideEffects
import com.jwoglom.controlx2.shared.MessagePaths
import com.jwoglom.controlx2.shared.PumpMessageSerializer
import com.jwoglom.controlx2.util.StatePrefs
import com.jwoglom.pumpx2.pump.messages.helpers.Dates
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentEGVGuiDataResponse
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

/** Follows a reading from the pump host's message to what the watch face is given. */
@RunWith(AndroidJUnit4::class)
class CGMReadingComplicationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val originalTimeZone = TimeZone.getDefault()

    @After
    fun restoreTimeZone() = TimeZone.setDefault(originalTimeZone)

    private fun ComplicationText?.string() =
        this?.getTextAt(context.resources, Instant.now())?.toString()

    /** @return the complication's description, value and title for a reading of this age. */
    private fun shown(zone: String, age: Duration): Triple<String?, String?, String?> {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        val pumpClock = LocalDateTime.ofInstant(Instant.now().minus(age), ZoneId.of(zone))
        val seconds = pumpClock.toEpochSecond(ZoneOffset.UTC) - Dates.JANUARY_1_2008_UNIX_EPOCH

        runBlocking {
            ClientMessageHandler(StatePrefs(context), NoSideEffects, this).handleMessage(
                MessagePaths.TO_CLIENT_SERVICE_RECEIVE_MESSAGE,
                PumpMessageSerializer.toBytes(CurrentEGVGuiDataResponse(seconds, 120, 1, 0)),
            )
        }
        val service = Robolectric.buildService(CGMReadingComplicationDataSourceService::class.java).create().get()
        val data = runBlocking {
            service.onComplicationRequest(ComplicationRequest(1, ComplicationType.SHORT_TEXT, false))
        } as ShortTextComplicationData
        return Triple(data.contentDescription.string(), data.text.string(), data.title.string())
    }

    private val zones = listOf("America/Los_Angeles", "America/New_York", "UTC", "Europe/Berlin", "Australia/Sydney")

    @Test
    fun recentReading_isCurrentInEveryZone() = zones.forEach { zone ->
        assertEquals(zone, Triple("CGM Reading (normal): 120", "120", null), shown(zone, Duration.ofMinutes(3)))
    }

    @Test
    fun oldReading_showsItsAgeInEveryZone() = zones.forEach { zone ->
        for (hours in listOf(1L, 11L)) {
            val (description, value, title) = shown(zone, Duration.ofHours(hours))
            assertEquals(zone, "CGM Reading (oldData): 120", description)
            assertEquals(zone, "120", value)
            assertTrue("$zone: $title", title.orEmpty().startsWith("${hours}h"))
        }
    }

    @Test
    fun readingAheadOfNow_isNotCurrent() {
        assertEquals(
            Triple("CGM Reading (oldData): 120", "120", "?"),
            shown("America/New_York", Duration.ofHours(-1)),
        )
    }

    private object NoSideEffects : ClientSideEffects {
        override fun onConnectionStateChanged(state: ClientConnectionState) {}
        override fun onPumpDataUpdated(key: String) {}
        override fun onGlucoseUnitUpdated() {}
        override fun onOpenActivityRequested() {}
        override fun onBolusBlockedSignature() {}
        override fun onBolusNotEnabled() {}
    }
}
