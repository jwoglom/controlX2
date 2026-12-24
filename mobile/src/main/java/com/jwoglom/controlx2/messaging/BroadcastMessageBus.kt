package com.jwoglom.controlx2.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.jwoglom.controlx2.shared.messaging.ConnectionState
import com.jwoglom.controlx2.shared.messaging.MessageBus
import com.jwoglom.controlx2.shared.messaging.MessageBusSender
import com.jwoglom.controlx2.shared.messaging.MessageListener
import com.jwoglom.controlx2.shared.messaging.MessageNode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Cross-process implementation of MessageBus using Android BroadcastReceiver.
 * Enables communication between the components of this app
 * (e.g., foreground app and background service), also across its processes.
 *
 * The bus is private to this app: broadcasts are sent to this package only,
 * and the receiver is registered as not exported. Other apps on the device
 * must not be able to send into it or read from it.
 */
class BroadcastMessageBus(private val context: Context) : MessageBus {
    private val listeners = CopyOnWriteArrayList<MessageListener>()
    private val localNode = MessageNode(
        id = "local-phone-broadcast",
        displayName = "Phone (Broadcast)",
        isLocal = true
    )

    private val _connectionState = MutableStateFlow<ConnectionState>(
        ConnectionState.Connected(listOf(localNode))
    )

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_MESSAGE) return

            val path = intent.getStringExtra(EXTRA_PATH) ?: return
            val data = intent.getByteArrayExtra(EXTRA_DATA) ?: ByteArray(0)
            val sourceNodeId = intent.getStringExtra(EXTRA_SOURCE_NODE_ID) ?: localNode.id

            // Trace-level: intentionally disabled to reduce per-message log spam.
            // Timber.v("BroadcastMessageBus.onReceive: $path from $sourceNodeId")

            // Deliver to all listeners
            listeners.forEach { listener ->
                try {
                    listener.onMessageReceived(path, data, sourceNodeId)
                } catch (e: Exception) {
                    Timber.e(e, "Error delivering broadcast message to listener: $path")
                }
            }
        }
    }

    init {
        Timber.v("BroadcastMessageBus initialized for cross-process communication")
        // Register the receiver for messages from this app only. The bus carries
        // pump commands, so no other app may send into it: every sender is
        // inside this app, and the receiver must stay not exported.
        //
        // ContextCompat is used (not Context.registerReceiver) because it also
        // protects Android 12 and older, where RECEIVER_NOT_EXPORTED does not
        // exist: there it registers the receiver behind the signature-level
        // <applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION that
        // androidx.core merges into the manifest.
        val filter = IntentFilter(ACTION_MESSAGE)
        try {
            ContextCompat.registerReceiver(
                context.applicationContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            Timber.v("BroadcastMessageBus receiver registered")
        } catch (e: Exception) {
            // Fail closed: with no receiver the bus delivers nothing. Do not
            // fall back to a receiver that other apps can send to.
            Timber.e(e, "Failed to register BroadcastMessageBus receiver")
        }
    }

    override fun sendMessage(path: String, data: ByteArray, sender: MessageBusSender) {
        // Trace-level: intentionally disabled to reduce per-message log spam.
        // Timber.v("BroadcastMessageBus.sendMessage: $path (sender: $sender)")

        try {
            val intent = Intent(ACTION_MESSAGE).apply {
                putExtra(EXTRA_PATH, path)
                putExtra(EXTRA_DATA, data)
                putExtra(EXTRA_SOURCE_NODE_ID, localNode.id)
                putExtra(EXTRA_SENDER, sender.name)
                // Make the broadcast explicit to the same app package
                setPackage(context.packageName)
            }

            context.applicationContext.sendBroadcast(intent)
            // Trace-level: intentionally disabled to reduce per-message log spam.
            // Timber.v("BroadcastMessageBus message broadcasted: $path")
        } catch (e: Exception) {
            Timber.e(e, "Failed to broadcast message: $path")
        }
    }

    override fun addMessageListener(listener: MessageListener) {
        Timber.v("BroadcastMessageBus.addMessageListener: $listener")
        listeners.add(listener)
    }

    override fun removeMessageListener(listener: MessageListener) {
        Timber.v("BroadcastMessageBus.removeMessageListener: $listener")
        listeners.remove(listener)
    }

    override suspend fun getConnectedNodes(): List<MessageNode> {
        // In cross-process mode, we always have the local node
        return listOf(localNode)
    }

    override fun observeConnectionState(): Flow<ConnectionState> {
        return _connectionState.asStateFlow()
    }

    override fun close() {
        Timber.v("BroadcastMessageBus.close()")
        try {
            context.applicationContext.unregisterReceiver(receiver)
            Timber.v("BroadcastMessageBus receiver unregistered")
        } catch (e: Exception) {
            Timber.w(e, "Error unregistering BroadcastMessageBus receiver")
        }
        listeners.clear()
    }

    companion object {
        private const val ACTION_MESSAGE = "com.jwoglom.controlx2.MESSAGE"
        private const val EXTRA_PATH = "path"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_SOURCE_NODE_ID = "sourceNodeId"
        private const val EXTRA_SENDER = "sender"
    }
}
