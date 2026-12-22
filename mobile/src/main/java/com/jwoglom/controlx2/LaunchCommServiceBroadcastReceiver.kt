package com.jwoglom.controlx2

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jwoglom.controlx2.shared.enums.DeviceRole
import timber.log.Timber

/**
 * Starts the background service when the phone finishes booting, and after the app is
 * updated (installing an update stops the running service), so the pump reconnects
 * without the app being opened. Only an app that has been set up with its service
 * turned on is started, in the same mode (pump host or client) MainActivity would use.
 */
class LaunchCommServiceBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = Prefs(context)
        if (!prefs.tosAccepted() || !prefs.serviceEnabled()) {
            Timber.i("LaunchCommServiceBroadcastReceiver: service not enabled, not starting (${intent.action})")
            return
        }
        val service = when (prefs.deviceRole()) {
            DeviceRole.PUMP_HOST -> CommService::class.java
            DeviceRole.CLIENT -> MobileClientService::class.java
        }
        Timber.i("LaunchCommServiceBroadcastReceiver: starting ${service.simpleName} (${intent.action})")
        context.startForegroundService(Intent(context, service))
    }
}
