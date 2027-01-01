package com.jwoglom.controlx2.messaging

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jwoglom.controlx2.shared.messaging.MessageBusSender
import com.jwoglom.controlx2.shared.messaging.MessageListener
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication

/**
 * The broadcast bus carries pump commands between the app's screen and its
 * service, so only this app may send into it. These tests lock that in at
 * every supported SDK level:
 *
 * - API 33+: the receiver is registered with RECEIVER_NOT_EXPORTED.
 * - API 26-32: that flag does not exist, so the receiver is registered behind
 *   the signature-level DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION instead
 *   (the androidx.core fallback).
 *
 * Robolectric does not model the sending app's UID, so these tests check how
 * the receiver is registered. They do not send a broadcast from a second app.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36])
class BroadcastMessageBusTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val notExportedPermission = "${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"

    private lateinit var bus: BroadcastMessageBus

    @Before fun setUp() {
        grantNotExportedPermissionAsAtInstall()
        bus = BroadcastMessageBus(app)
    }

    @After fun tearDown() {
        bus.close()
    }

    /**
     * On a device the package manager grants this permission when the app is
     * installed, because the app declares it and requests it. Robolectric
     * grants nothing through Context.checkPermission until a test asks, so
     * do what the package manager does, and only if the manifest allows it.
     */
    private fun grantNotExportedPermissionAsAtInstall() {
        val requested = app.packageManager
            .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions?.toSet().orEmpty()
        assertTrue(
            "the manifest must request $notExportedPermission",
            notExportedPermission in requested,
        )
        shadowOf(app).grantPermissions(notExportedPermission)
    }

    private fun busReceivers(): List<ShadowApplication.Wrapper> =
        shadowOf(app).registeredReceivers.filter { it.intentFilter.hasAction(ACTION_MESSAGE) }

    private fun assertNotExported(receiver: ShadowApplication.Wrapper) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            assertEquals(
                "receiver flags must be RECEIVER_NOT_EXPORTED and not RECEIVER_EXPORTED",
                Context.RECEIVER_NOT_EXPORTED,
                receiver.flags and (Context.RECEIVER_NOT_EXPORTED or Context.RECEIVER_EXPORTED),
            )
            // No sender permission is needed in addition to the flag.
            assertNull(receiver.broadcastPermission)
        } else {
            assertEquals(
                "before API 33 the receiver must require the not-exported permission from senders",
                notExportedPermission,
                receiver.broadcastPermission,
            )
        }
    }

    @Test fun receiverIsNotExported() {
        val receivers = busReceivers()
        assertEquals("the bus registers exactly one receiver", 1, receivers.size)
        assertNotExported(receivers.single())
    }

    /**
     * The API 26-32 fallback is only as strong as this permission: it must be
     * declared by this app with the signature protection level, so that an app
     * signed with another key cannot hold it.
     */
    @Test fun notExportedPermissionIsSignatureLevel() {
        val info = app.packageManager.getPermissionInfo(notExportedPermission, 0)
        assertEquals(app.packageName, info.packageName)
        @Suppress("DEPRECATION")
        assertEquals(
            PermissionInfo.PROTECTION_SIGNATURE,
            info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE,
        )
    }

    /**
     * If the permission is ever not granted, the bus must fail closed. It must
     * not fall back to a receiver that other apps can send to.
     */
    @Test fun withoutThePermissionNoExportedReceiverIsRegistered() {
        bus.close()
        shadowOf(app).denyPermissions(notExportedPermission)

        bus = BroadcastMessageBus(app)

        val receivers = busReceivers()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The flag does not depend on the permission.
            assertEquals(1, receivers.size)
            assertNotExported(receivers.single())
        } else {
            assertEquals(emptyList<ShadowApplication.Wrapper>(), receivers)
        }
    }

    /** The app's own messages must still arrive: the screen and the service depend on them. */
    @Test fun ownMessagesAreDelivered() {
        val received = mutableListOf<Triple<String, ByteArray, String>>()
        bus.addMessageListener(object : MessageListener {
            override fun onMessageReceived(path: String, data: ByteArray, sourceNodeId: String) {
                received.add(Triple(path, data, sourceNodeId))
            }
        })

        bus.sendMessage("/to-pump/command", byteArrayOf(1, 2, 3), MessageBusSender.MOBILE_UI)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, received.size)
        assertEquals("/to-pump/command", received[0].first)
        assertArrayEquals(byteArrayOf(1, 2, 3), received[0].second)
    }

    @Test fun closeUnregistersTheReceiver() {
        bus.close()
        assertEquals(emptyList<ShadowApplication.Wrapper>(), busReceivers())
    }

    private companion object {
        const val ACTION_MESSAGE = "com.jwoglom.controlx2.MESSAGE"
    }
}
