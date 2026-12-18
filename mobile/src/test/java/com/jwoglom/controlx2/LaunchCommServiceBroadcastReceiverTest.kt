package com.jwoglom.controlx2

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jwoglom.controlx2.shared.enums.DeviceRole
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LaunchCommServiceBroadcastReceiverTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = Prefs(app)

    @After fun clear() {
        app.getSharedPreferences("WearX2", 0).edit().clear().commit()
    }

    private fun receive(action: String) {
        LaunchCommServiceBroadcastReceiver().onReceive(app, Intent(action))
    }

    private fun startedService(): String? = shadowOf(app).nextStartedService?.component?.className

    private fun setUp(role: DeviceRole = DeviceRole.PUMP_HOST) {
        prefs.setTosAccepted(true)
        prefs.setServiceEnabled(true)
        prefs.setDeviceRole(role)
    }

    private fun receiversFor(action: String) =
        app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
            .map { it.activityInfo.name }

    @Test fun receiverIsRegisteredForBootAndUpdate() {
        val name = LaunchCommServiceBroadcastReceiver::class.java.name
        assertEquals(listOf(name), receiversFor(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(listOf(name), receiversFor(Intent.ACTION_MY_PACKAGE_REPLACED))
    }

    @Test fun bootStartsCommServiceForPumpHost() {
        setUp()
        receive(Intent.ACTION_BOOT_COMPLETED)
        assertEquals(CommService::class.java.name, startedService())
    }

    @Test fun updateStartsCommServiceForPumpHost() {
        setUp()
        receive(Intent.ACTION_MY_PACKAGE_REPLACED)
        assertEquals(CommService::class.java.name, startedService())
    }

    @Test fun bootStartsMobileClientServiceForClient() {
        setUp(DeviceRole.CLIENT)
        receive(Intent.ACTION_BOOT_COMPLETED)
        assertEquals(MobileClientService::class.java.name, startedService())
    }

    @Test fun appNeverSetUpStartsNothing() {
        receive(Intent.ACTION_BOOT_COMPLETED)
        receive(Intent.ACTION_MY_PACKAGE_REPLACED)
        assertNull(startedService())
    }

    @Test fun serviceTurnedOffStaysOff() {
        setUp()
        prefs.setServiceEnabled(false)
        receive(Intent.ACTION_BOOT_COMPLETED)
        receive(Intent.ACTION_MY_PACKAGE_REPLACED)
        assertNull(startedService())
    }

    @Test fun otherBroadcastsStartNothing() {
        setUp()
        receive(Intent.ACTION_TIMEZONE_CHANGED)
        assertNull(startedService())
    }
}
