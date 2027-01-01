package com.jwoglom.controlx2

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.jwoglom.controlx2.db.historylog.HistoryLogDatabase
import com.jwoglom.controlx2.db.historylog.HistoryLogItem
import com.jwoglom.controlx2.shared.enums.DeviceRole
import com.jwoglom.controlx2.db.historylog.HistoryLogRepo
import com.jwoglom.controlx2.messaging.MessageBusFactory
import com.jwoglom.controlx2.presentation.util.ShouldLogToFile
import com.jwoglom.controlx2.pump.BleChangeReceiver
import com.jwoglom.controlx2.pump.BolusManager
import com.jwoglom.controlx2.pump.CommServiceCallbacks
import com.jwoglom.controlx2.pump.PumpCommHandler
import com.jwoglom.controlx2.pump.PumpCommState
import com.jwoglom.controlx2.pump.PumpFinderCommHandler
import com.jwoglom.controlx2.pump.PumpHistoryLogFetcher
import com.jwoglom.controlx2.pump.PumpHistoryLogSyncWorker
import com.jwoglom.controlx2.pump.PumpSession
import com.jwoglom.controlx2.shared.enums.GlucoseUnit
import com.jwoglom.controlx2.shared.util.SendType
import com.jwoglom.controlx2.sync.nightscout.NightscoutSyncWorker
import com.jwoglom.controlx2.sync.xdrip.XdripMessageDispatcher
import com.jwoglom.controlx2.util.DataClientState
import com.jwoglom.controlx2.util.HistoryLogFetcher
import com.jwoglom.controlx2.util.HistoryLogSyncWorker
import com.jwoglom.pumpx2.pump.TandemError
import com.jwoglom.controlx2.shared.CommServiceCodes
import com.jwoglom.controlx2.shared.FeatureFlags
import com.jwoglom.controlx2.shared.InitiateConfirmedBolusSerializer
import com.jwoglom.controlx2.shared.MessagePaths
import com.jwoglom.controlx2.shared.PumpMessageSerializer
import com.jwoglom.controlx2.shared.messaging.MessageBus
import com.jwoglom.controlx2.shared.messaging.MessageBusSender
import com.jwoglom.controlx2.shared.messaging.MessageListener
import com.jwoglom.controlx2.shared.util.GlucoseConverter
import com.jwoglom.controlx2.shared.util.registerAppReloadShutdownHook
import com.jwoglom.controlx2.shared.util.setupTimber
import com.jwoglom.controlx2.shared.util.triggerAppReload
import com.jwoglom.controlx2.shared.util.shortTime
import com.jwoglom.controlx2.shared.util.unregisterAppReloadShutdownHook
import com.jwoglom.controlx2.util.AppVersionCheck
import com.jwoglom.pumpx2.pump.PumpState
import com.jwoglom.pumpx2.pump.messages.bluetooth.Characteristic
import com.jwoglom.pumpx2.pump.messages.builders.CurrentBatteryRequestBuilder
import com.jwoglom.pumpx2.pump.messages.models.ApiVersion
import com.jwoglom.pumpx2.pump.messages.models.InsulinUnit
import com.jwoglom.pumpx2.pump.messages.models.KnownApiVersion
import com.jwoglom.pumpx2.pump.messages.models.PairingCodeType
import com.jwoglom.pumpx2.pump.messages.request.control.InitiateBolusRequest
import com.jwoglom.pumpx2.pump.messages.request.currentStatus.ControlIQIOBRequest
import com.jwoglom.pumpx2.pump.messages.request.currentStatus.CurrentEGVGuiDataRequest
import com.jwoglom.pumpx2.pump.messages.request.currentStatus.HistoryLogStatusRequest
import com.jwoglom.pumpx2.pump.messages.request.currentStatus.HomeScreenMirrorRequest
import com.jwoglom.pumpx2.pump.messages.request.currentStatus.InsulinStatusRequest
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.ControlIQIOBResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentBatteryAbstractResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentEGVGuiDataResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.HomeScreenMirrorResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.InsulinStatusResponse
import com.welie.blessed.BluetoothPeripheral
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import timber.log.Timber
import java.time.Instant


class CommService : Service(), CommServiceCallbacks {
    override val supervisorJob = SupervisorJob()
    private val scope = CoroutineScope(supervisorJob + Dispatchers.Main.immediate)

    private var serviceLooper: Looper? = null
    private var pumpCommHandler: PumpCommHandler? = null
    private var pumpFinderCommHandler: PumpFinderCommHandler? = null

    private lateinit var messageBus: MessageBus
    var httpDebugApiService: HttpDebugApiService? = null
        private set

    @androidx.annotation.VisibleForTesting
    internal fun setMessageBusForTesting(bus: MessageBus) {
        messageBus = bus
    }

    @androidx.annotation.VisibleForTesting
    internal fun simulateConnectedPump(peripheral: BluetoothPeripheral) {
        pumpCommHandler!!.simulateConnectedPump(peripheral)
    }

    private lateinit var bolusManager: BolusManager

    // Hook used by triggerAppReload to give pumpx2 a chance to drop the GATT
    // link cleanly before Runtime.exit(0). Held as a field so we can
    // unregister in onDestroy and avoid duplicate registrations on
    // service-restart cycles.
    private val appReloadShutdownHook: (Long) -> Unit = { timeoutMs ->
        try {
            val ok = pumpCommHandler?.shutdownAndAwaitDisconnect(timeoutMs) ?: false
            Timber.i("appReloadShutdownHook: graceful BLE shutdown ok=$ok timeoutMs=$timeoutMs")
        } catch (t: Throwable) {
            Timber.w(t, "appReloadShutdownHook: graceful BLE shutdown threw")
        }
    }

    private var serviceStatusAcknowledged = false
    // With no screen open (after a reboot or an app update) nothing acknowledges, so the sends stop
    // after about 30 s; a screen opened later asks for the status from onResume.
    private var serviceStatusSendsLeft = 15
    private val serviceStatusTask = object : Runnable {
        override fun run() {
            if (!serviceStatusAcknowledged && serviceStatusSendsLeft-- > 0) {
                Timber.i("Periodically sending service status (not yet acknowledged)")
                if (Prefs(applicationContext).pumpFinderServiceEnabled()) {
                    sendWearCommMessage(MessagePaths.TO_SERVER_PUMP_FINDER_STARTED, "".toByteArray())
                } else {
                    sendWearCommMessage(MessagePaths.TO_SERVER_COMM_STARTED, "".toByteArray())
                }
                serviceLooper?.let { looper ->
                    Handler(looper).postDelayed(this, 2000)
                }
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    override val pumpCommState = PumpCommState()

    val historyLogDb by lazy { HistoryLogDatabase.getDatabase(this) }
    val historyLogRepo by lazy { HistoryLogRepo(historyLogDb.historyLogDao()) }


    // PumpCommHandler extracted to pump/PumpCommHandler.kt
    // PumpFinderCommHandler extracted to pump/PumpFinderCommHandler.kt

    override fun sendWearCommMessage(path: String, message: ByteArray) {
        Timber.i("service sendMessage: $path ${String(message)}")
        messageBus.sendMessage(path, message, MessageBusSender.COMM_SERVICE)
    }

    // BleChangeReceiver and BondState extracted to pump/BleChangeReceiver.kt
    private var bleChangeReceiver = BleChangeReceiver()

    private val periodicUpdateIntervalMs: Long = 1000 * 60 * 5 // 5 minutes
    private var periodicUpdateTask: Runnable = Runnable {}
    init {
        periodicUpdateTask = Runnable {
            pumpCommHandler?.postDelayed(periodicUpdateTask, periodicUpdateIntervalMs)

            fun apiVersion(): ApiVersion {
                var apiVersion = PumpState.getPumpAPIVersion()
                if (apiVersion == null) {
                    apiVersion = KnownApiVersion.API_V2_5.get()
                }
                return apiVersion
            }

            Timber.i("running periodicUpdateTask")
            sendPumpCommMessages(PumpMessageSerializer.toBulkBytes(listOf(
                CurrentBatteryRequestBuilder.create(apiVersion()),
                ControlIQIOBRequest(),
                InsulinStatusRequest(),
                // Basal que la bomba esta administrando ahora (incluye los ajustes de Control-IQ)
                com.jwoglom.pumpx2.pump.messages.request.currentStatus.CurrentBasalStatusRequest(),
                CurrentEGVGuiDataRequest(),
                HomeScreenMirrorRequest(),
                HistoryLogStatusRequest()
            )))
        }
    }

    fun isPumpReadyForHistoryFetch(): Boolean {
        return pumpCommHandler?.isPumpReadyForHistoryFetch() == true
    }

    fun getPumpSession(): PumpSession? {
        return pumpCommHandler?.currentSession
    }

    private val checkForUpdatesDelayMs: Long = 1000 * 30 // 30 seconds
    private var checkForUpdatesTask: Runnable = Runnable {
        if (Prefs(applicationContext).checkForUpdates()) {
            AppVersionCheck(applicationContext)
        }
    }

    override fun onCreate() {
        super.onCreate()

        // Timber already set in up MUA, but for good measure:
        setupTimber("MWC",
            context = this,
            logToFile = true,
            shouldLog = ShouldLogToFile(this),
            writeCharacteristicFailedCallback = handleWriteCharacteristicFailedCallback)
        Timber.i("service onCreate")

        registerAppReloadShutdownHook(appReloadShutdownHook)

        // The Wear data layer auto-starts CommService whenever a /to-phone or
        // /from-pump message arrives (see AndroidManifest intent-filter). When
        // the phone is in CLIENT mode the watch is the pump-host and CommService
        // must NOT scan/bond — otherwise the OS pairing popup keeps appearing
        // and the pump's bond stays on the phone, blocking watch-side pairing.
        if (Prefs(applicationContext).deviceRole() != DeviceRole.PUMP_HOST) {
            Timber.w("commService is short-circuiting because deviceRole is CLIENT")
            stopSelf()
            return
        }

        // Listen to BLE state changes
        val intentFilter = IntentFilter()
        intentFilter.addAction("android.bluetooth.adapter.action.STATE_CHANGED")
        intentFilter.addAction("android.bluetooth.device.action.BOND_STATE_CHANGED")
        registerReceiver(bleChangeReceiver, intentFilter)


        if (!Prefs(applicationContext).tosAccepted()) {
            Timber.w("commService is short-circuiting because first TOS not accepted")
            return
        } else if (!Prefs(applicationContext).serviceEnabled()) {
            Timber.w("commService is short-circuiting because service not enabled")
            return
        }

        // Start up the thread running the service. Note that we create a
        // separate thread because the service normally runs in the process's
        // main thread, which we don't want to block. We also make it
        // background priority so CPU-intensive work will not disrupt our UI.
        val handlerThread = HandlerThread("PumpCommServiceThread", Process.THREAD_PRIORITY_FOREGROUND)
        handlerThread.start()
        Timber.d("service thread start")

        // Get the HandlerThread's Looper and use it for our Handler
        serviceLooper = handlerThread.looper

        messageBus = MessageBusFactory.createMessageBus(this)
        messageBus.addMessageListener(object : MessageListener {
            override fun onMessageReceived(path: String, data: ByteArray, sourceNodeId: String) {
                handleMessageReceived(path, data, sourceNodeId)
            }
        })

        bolusManager = BolusManager(applicationContext, ::sendWearCommMessage)

        // Initialize and start HTTP Debug API service
        httpDebugApiService = HttpDebugApiService(applicationContext)
        httpDebugApiService?.getCurrentPumpDataCallback = { getCurrentPumpDataJson() }
        httpDebugApiService?.getCurrentPumpSidCallback = { pumpCommHandler?.getPumpSid() ?: Prefs(applicationContext).currentPumpSid() }
        httpDebugApiService?.sendPumpMessagesCallback = { data -> sendPumpCommMessages(data) }
        httpDebugApiService?.sendMessagingCallback = { path, data -> sendWearCommMessage(path, data) }
        httpDebugApiService?.onHistoryLogInsertedCallback = { item -> httpDebugApiService?.onHistoryLogInserted(item) }
        httpDebugApiService?.start()

        if (Prefs(applicationContext).pumpFinderServiceEnabled()) {
            pumpFinderCommHandler = PumpFinderCommHandler(serviceLooper!!, this)
        } else {
            pumpCommHandler = PumpCommHandler(serviceLooper!!, this)

            pumpCommHandler?.postDelayed(periodicUpdateTask, periodicUpdateIntervalMs)
            pumpCommHandler?.postDelayed(checkForUpdatesTask, checkForUpdatesDelayMs)
        }


        // Start periodic status sender (will stop when acknowledged, or after about 30 s)
        serviceLooper?.let { looper ->
            Handler(looper).postDelayed(serviceStatusTask, 500)
        }
    }

    override fun onBind(intent: Intent?) = null

    @androidx.annotation.VisibleForTesting
    internal fun handleMessageReceived(path: String, data: ByteArray, sourceNodeId: String) {
        // Ignore noisy loopback logs for pump-originated broadcasts.
        if (!path.startsWith(MessagePaths.PREFIX_FROM_PUMP)) {
            Timber.d("service messageReceived: $path ${String(data)} from $sourceNodeId")
        }
        httpDebugApiService?.onMessagingReceived(path, data, sourceNodeId)
        when (path) {
            MessagePaths.TO_SERVER_FORCE_RELOAD -> {
                Timber.i("force-reload")
                triggerAppReload(applicationContext)
            }
            MessagePaths.TO_SERVER_WIZARD_PEER_RESCUED -> {
                if (!com.jwoglom.controlx2.shared.FeatureFlag.enabled(
                        applicationContext,
                        com.jwoglom.controlx2.shared.FeatureFlag.BTHostSwitch,
                    )) {
                    Timber.w("peer-rescued ignored: BTHostSwitch feature flag disabled")
                } else {
                    Timber.i("peer-rescued: peer is taking pump-host, flipping to CLIENT")
                    com.jwoglom.controlx2.util.applyPeerRescueFromService(
                        applicationContext, becomeClient = true,
                    )
                }
            }
            MessagePaths.TO_SERVER_SET_PAIRING_CODE -> {
                Timber.i("set-pairing-code received in service")
            }
            MessagePaths.TO_SERVER_STOP_PUMP_FINDER -> {
                Timber.i("stop-pump-finder")
                sendStopPumpFinderComm()
                if (String(data) == "init_comm") {
                    pumpFinderCommHandler = null
                    pumpCommHandler = PumpCommHandler(serviceLooper!!, this)
                    val filterToMac = Prefs(applicationContext).pumpFinderPumpMac().orEmpty()
                    val pairingCodeType = Prefs(applicationContext).pumpFinderPairingCodeType().orEmpty()
                    val pairingCodeTypeEnum = if (pairingCodeType.isNotEmpty())
                        PairingCodeType.fromLabel(pairingCodeType)
                    else
                        PairingCodeType.SHORT_6CHAR
                    Prefs(applicationContext).setPumpFinderServiceEnabled(false)
                    Prefs(applicationContext).setUnbondOnNextCommInitMac(filterToMac)
                    Timber.i("stop-pump-finder-next: filterToMac=$filterToMac pairingCodeType=$pairingCodeType")

                    pumpCommHandler?.postDelayed(periodicUpdateTask, periodicUpdateIntervalMs)
                    pumpCommHandler?.postDelayed(checkForUpdatesTask, checkForUpdatesDelayMs)
                    sendInitPumpComm(pairingCodeTypeEnum, filterToMac)
                    sendWearCommMessage(MessagePaths.TO_SERVER_COMM_STARTED, "".toByteArray())
                }
            }
            MessagePaths.TO_SERVER_RESTART_PUMP_FINDER -> {
                Timber.i("restart-pump-finder")
                sendStopPumpFinderComm()
                pumpCommHandler = PumpCommHandler(serviceLooper!!, this)
                Prefs(applicationContext).setPumpFinderServiceEnabled(true)
                Timber.i("restart-pump-finder")
                triggerAppReload(applicationContext)
                //sendInitPumpComm()
            }
            MessagePaths.TO_SERVER_CHECK_PUMP_FINDER_FOUND_PUMPS -> {
                Timber.i("check-pump-finder-found-pumps")
                sendCheckPumpFinderFoundPumps()
            }
            MessagePaths.TO_SERVER_REQUEST_SERVICE_STATUS -> {
                Timber.i("request-service-status received, responding with current status")
                if (Prefs(applicationContext).pumpFinderServiceEnabled()) {
                    sendWearCommMessage(MessagePaths.TO_SERVER_PUMP_FINDER_STARTED, "".toByteArray())
                } else {
                    sendWearCommMessage(MessagePaths.TO_SERVER_COMM_STARTED, "".toByteArray())
                }
            }
            MessagePaths.TO_SERVER_REFRESH_HISTORY_LOG_SYNC -> {
                Timber.i("refresh-history-log-sync received")
                pumpCommHandler?.refreshHistoryLogSyncWorker(triggerImmediateSync = true)
            }
            MessagePaths.TO_SERVER_APPLY_RUNTIME_PREFS -> {
                // Soft-apply preference changes to the live pump session so the
                // caller does not have to trigger a process-killing app reload
                // (which leaves the BLE link in a "peer vanished" state and
                // breaks the next CONFIRM-mode JPAKE handshake — see post-pair
                // pairing-failure repro). pumpx2 only exposes one-way enables
                // for these statics, so we can move off→on at runtime; off is
                // still left to the legacy reload path.
                val prefs = Prefs(applicationContext)
                if (prefs.insulinDeliveryActions() && !PumpState.actionsAffectingInsulinDeliveryEnabled()) {
                    Timber.i("apply-runtime-prefs: enabling actionsAffectingInsulinDelivery")
                    PumpState.enableActionsAffectingInsulinDelivery()
                }
                if (FeatureFlags.ConnectionSharing && prefs.connectionSharingEnabled()) {
                    if (!PumpState.tconnectAppConnectionSharing) {
                        Timber.i("apply-runtime-prefs: enabling tconnectAppConnectionSharing")
                        PumpState.tconnectAppConnectionSharing = true
                    }
                    if (!PumpState.sendSharedConnectionResponseMessages) {
                        Timber.i("apply-runtime-prefs: enabling sendSharedConnectionResponseMessages")
                        PumpState.sendSharedConnectionResponseMessages = true
                    }
                }
                if (prefs.onlySnoopBluetoothEnabled() && !PumpState.onlySnoopBluetooth) {
                    Timber.i("apply-runtime-prefs: enabling onlySnoopBluetooth")
                    PumpState.onlySnoopBluetooth = true
                }
                // Rebuild the ongoing notification so toggled quick-action buttons
                // (bolus / temp-rate, issue #152) appear or disappear immediately.
                updateNotification()
            }
            MessagePaths.TO_SERVER_SERVICE_STATUS_ACKNOWLEDGED -> {
                Timber.i("service-status acknowledged, stopping periodic sender")
                serviceStatusAcknowledged = true
            }
            MessagePaths.TO_SERVER_STOP_COMM -> {
                Timber.w("stop-comm")
                sendStopPumpComm()
            }
            MessagePaths.TO_SERVER_IS_PUMP_CONNECTED -> {
                sendCheckPumpConnected()
            }
            MessagePaths.TO_PUMP_PAIR -> {
                sendPumpPairingMessage()
            }
            MessagePaths.TO_SERVER_BOLUS_REQUEST_WEAR -> {
                bolusManager.confirmBolusRequest(PumpMessageSerializer.fromBytes(data) as InitiateBolusRequest, BolusManager.BolusRequestSource.WEAR)
            }
            MessagePaths.TO_SERVER_BOLUS_REQUEST_PHONE -> {
                bolusManager.confirmBolusRequest(PumpMessageSerializer.fromBytes(data) as InitiateBolusRequest, BolusManager.BolusRequestSource.PHONE)
            }
            MessagePaths.TO_SERVER_BOLUS_CANCEL -> {
                Timber.i("bolus state cancelled")
                bolusManager.resetBolusPrefs()
            }
            MessagePaths.TO_SERVER_INITIATE_CONFIRMED_BOLUS -> {
                // removed: initialized check
                val secretKey = prefs(this)?.getString("initiateBolusSecret", "") ?: ""
                val confirmedBolus =
                    InitiateConfirmedBolusSerializer.fromBytes(secretKey, data)

                val messageOk = confirmedBolus.left
                val initiateMessage = confirmedBolus.right
                if (!messageOk) {
                    Timber.e("invalid message -- blocked signature $messageOk $initiateMessage")
                    sendWearCommMessage(MessagePaths.TO_CLIENT_BLOCKED_BOLUS_SIGNATURE,
                        "CommService".toByteArray()
                    )
                    NotificationCompat.Builder(this)
                        .setContentTitle("Bolus Blocked")
                        .setContentText("Bolus message was blocked due to an invalid signature.")
                        .build()
                    return
                }

                Timber.i("sending confirmed bolus request: $initiateMessage")
                sendPumpCommBolusMessage(data)
            }
            MessagePaths.TO_SERVER_WRITE_CHARACTERISTIC_FAILED_CALLBACK -> {
                Timber.i("writeCharacteristicFailedCallback from message")
                handleWriteCharacteristicFailedCallback(String(data))
            }
            MessagePaths.TO_PUMP_COMMAND -> {
                sendPumpCommMessage(data)
            }
            MessagePaths.TO_PUMP_COMMANDS -> {
                sendPumpCommMessages(data)
            }
            MessagePaths.TO_PUMP_DEBUG_COMMANDS -> {
                sendPumpCommDebugMessages(data)
            }
            MessagePaths.TO_PUMP_COMMANDS_BUST_CACHE -> {
                sendPumpCommMessagesBustCache(data)
            }
            MessagePaths.TO_PUMP_CACHED_COMMANDS -> {
                handleCachedCommandsRequest(data)
            }
            MessagePaths.TO_PUMP_DEBUG_MESSAGE_CACHE -> {
                handleDebugGetMessageCache()
            }
            MessagePaths.TO_PUMP_DEBUG_HISTORYLOG_CACHE -> {
                handleDebugGetHistoryLogCache()
            }
            MessagePaths.TO_PUMP_DEBUG_WRITE_BT_CHARACTERISTIC -> {
                sendDebugWriteBtCharacteristic(data)
            }
        }
    }

    // --- Preference accessors ---
    override fun prefAutoFetchHistoryLogs() = Prefs(applicationContext).autoFetchHistoryLogs()
    override fun prefConnectionSharingEnabled() = Prefs(applicationContext).connectionSharingEnabled()
    override fun prefOnlySnoopBluetoothEnabled() = Prefs(applicationContext).onlySnoopBluetoothEnabled()
    override fun prefInsulinDeliveryActions() = Prefs(applicationContext).insulinDeliveryActions()
    override fun prefQualifyingEventToastsEnabled() = Prefs(applicationContext).qualifyingEventToastsEnabled()
    override fun prefGlucoseUnit(): GlucoseUnit? = Prefs(applicationContext).glucoseUnit()
    override fun prefSetPumpModelName(name: String) { Prefs(applicationContext).setPumpModelName(name) }
    override fun prefSetCurrentPumpSid(sid: Int) { Prefs(applicationContext).setCurrentPumpSid(sid) }
    override fun prefPumpFinderPumpMac(): String? = Prefs(applicationContext).pumpFinderPumpMac()
    override fun prefUnbondOnNextCommInitMac(): String? = Prefs(applicationContext).unbondOnNextCommInitMac()
    override fun prefSetUnbondOnNextCommInitMac(mac: String?) { Prefs(applicationContext).setUnbondOnNextCommInitMac(mac) }

    // --- Sync/dispatch callbacks ---
    override fun onPumpConnectedSync(pumpSid: Int) {
        val ctx = applicationContext
        NightscoutSyncWorker.startIfEnabled(ctx, ctx.getSharedPreferences("controlx2", Context.MODE_PRIVATE), pumpSid)
    }

    private val xdripMessageDispatcher by lazy { XdripMessageDispatcher(applicationContext) }
    private val pumpSilenceMonitor by lazy { PumpSilenceMonitor(applicationContext) }

    override fun dispatchExternalMessage(message: com.jwoglom.pumpx2.pump.messages.Message) {
        xdripMessageDispatcher.onReceiveMessage(message)
        // IOB real de la bomba, para mostrarlo al tocar el grafico
        if (message is ControlIQIOBResponse) {
            com.jwoglom.controlx2.util.IobHistory.record(
                applicationContext,
                Instant.now().epochSecond,
                InsulinUnit.from1000To1(message.pumpDisplayedIOB)
            )
        }
        // Basal en directo, para el grafico y el texto al tocar
        if (message is com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentBasalStatusResponse) {
            com.jwoglom.controlx2.util.BasalLiveHistory.record(
                applicationContext,
                InsulinUnit.from1000To1(message.currentBasalRate)
            )
        }
        // Lecturas de glucosa en directo (con la hora real de la lectura), para delta y grafico
        if (message is CurrentEGVGuiDataResponse && message.cgmReading > 0 && message.bgReadingTimestampSeconds.toLong() > 0L) {
            try {
                com.jwoglom.controlx2.util.CgmLiveHistory.record(
                    applicationContext,
                    com.jwoglom.controlx2.shared.util.pumpTimeToLocalTz(
                        com.jwoglom.pumpx2.pump.messages.helpers.Dates.fromJan12008EpochSecondsToDate(
                            message.bgReadingTimestampSeconds.toLong()
                        )
                    ).epochSecond,
                    message.cgmReading
                )
            } catch (e: Exception) {
                Timber.w(e, "No se pudo guardar la lectura en directo")
            }
        }
        pumpSilenceMonitor.onMessage(message)
    }

    override fun updateComplicationData(key: String, value: String, timestamp: Instant) {
        val state = DataClientState(applicationContext)
        val pair = Pair(value, timestamp)
        when (key) {
            "pumpBattery" -> state.pumpBattery = pair
            "pumpIOB" -> state.pumpIOB = pair
            "pumpCartridgeUnits" -> state.pumpCartridgeUnits = pair
            "pumpCurrentBasal" -> state.pumpCurrentBasal = pair
            "cgmReading" -> state.cgmReading = pair
        }
    }

    // --- Debug API callbacks ---
    override fun onPumpMessageReceived(message: com.jwoglom.pumpx2.pump.messages.Message, source: SendType) {
        httpDebugApiService?.onPumpMessageReceived(message, source = source)
    }

    override fun onPumpCriticalError(error: TandemError, source: SendType) {
        httpDebugApiService?.onPumpCriticalError(error, source = source)
    }

    // --- Bolus response broadcasting ---
    override fun broadcastBolusInitiateResponse(responseBytes: ByteArray) {
        val intent = android.content.Intent(applicationContext, BolusNotificationBroadcastReceiver::class.java).apply {
            putExtra("action", "INITIATE_RESPONSE")
            putExtra("response", responseBytes)
        }
        applicationContext.sendBroadcast(intent)
    }

    override fun broadcastBolusStatusUpdate(statusBytes: ByteArray) {
        val intent = android.content.Intent(applicationContext, BolusNotificationBroadcastReceiver::class.java).apply {
            putExtra("action", "STATUS_UPDATE")
            putExtra("status", statusBytes)
        }
        applicationContext.sendBroadcast(intent)
    }

    // --- History log factories ---
    override fun createHistoryLogFetcher(
        pumpSid: Int,
        pumpSession: PumpSession,
        autoFetchEnabled: () -> Boolean,
    ): PumpHistoryLogFetcher {
        return HistoryLogFetcher(
            historyLogRepo = historyLogRepo,
            pumpSid = pumpSid,
            pumpSession = pumpSession,
            autoFetchEnabled = autoFetchEnabled,
            broadcastCallback = { item -> httpDebugApiService?.onHistoryLogInsertedCallback?.invoke(item) }
        )
    }

    override fun createHistoryLogSyncWorker(requestSync: () -> Unit): PumpHistoryLogSyncWorker {
        return HistoryLogSyncWorker(requestSync = requestSync)
    }

    override fun markConnectionTime() {
        currentPumpData.connectionTime = Instant.now()
    }

    override fun showToast(text: String, duration: Int) {
        // Solo lo usan avisos de error (p. ej. bomba aun emparejada) y el de eventos, que es opcional.
        Toast.makeText(this, text, duration).show()
    }

    override fun getWearPrefs(): SharedPreferences? {
        return getSharedPreferences("WearX2", MODE_PRIVATE)
    }

    private var started = false
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Timber.i("CommService onStartCommand $intent $flags $startId")

        if (started) {
            Timber.w("CommService onStartCommand when already running, ignoring")
            return START_STICKY
        }

        started = true
        Timber.i("ControlX2 service starting")
        pumpSilenceMonitor.start()

        updateNotification("Initializing...")

        Timber.i("CommService onStartCommand has pumpFinderCommHandler=${pumpFinderCommHandler} pumpCommHandler=${pumpCommHandler}")

        // For each start request, send a message to start a job and deliver the
        // start ID so we know which request we're stopping when we finish the job
        if (Prefs(applicationContext).pumpFinderServiceEnabled()) {
            Timber.i("Starting CommService in PumpFinder mode")
            sendInitPumpFinderComm()
        } else {
            val pairingCodeType = Prefs(applicationContext).pumpFinderPairingCodeType().orEmpty()
            val pairingCodeTypeEnum = if (!pairingCodeType.isEmpty())
                PairingCodeType.fromLabel(pairingCodeType)
            else
                PairingCodeType.SHORT_6CHAR
            val filterToMac = Prefs(applicationContext).pumpFinderPumpMac().orEmpty()
            Timber.i("Starting CommService in standard mode: filterToMac=$filterToMac pairingCodeType=$pairingCodeType")

            sendInitPumpComm(pairingCodeTypeEnum, filterToMac)
        }

        // If we get killed, after returning from here, restart
        return START_STICKY
    }

    private fun startForegroundWrapped(id: Int, notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(id, notification, FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(id, notification)
            }
            true
        } catch (e: SecurityException) {
            Timber.e(e, "Unable to start foreground service: missing connectedDevice permissions")
            Toast.makeText(
                this,
                "ControlX2 needs Bluetooth permissions before starting the background service",
                Toast.LENGTH_LONG
            ).show()
            stopSelf()
            false
        }
    }


    override fun updateNotification(statusText: String?) {
        if (statusText != null) {
            currentPumpData.statusText = statusText
        }
        var notification = createNotification()
        startForegroundWrapped(1, notification)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Antes: triggerAppReload() + stopSelf(). Cuando Android quita la tarea de recientes
        // (o el usuario la desliza), triggerAppReload() intenta relanzar MainActivity desde
        // segundo plano, Android lo bloquea (BAL_BLOCK) y la app termina con Runtime.exit(0),
        // dejando el servicio de lecturas parado. Android vuelve a entregar onTaskRemoved a los
        // procesos reiniciados y se repite hasta que deja de reiniciar el servicio.
        // Un servicio en primer plano sigue funcionando sin la tarea, asi que solo se anota.
        Timber.w("CommService onTaskRemoved (ignored: service keeps running)")
    }

    private data class DisplayablePumpData(
        var statusText: String = "Initializing...",
        var connectionTime: Instant? = null,
        var lastMessageTime: Instant? = null,
        var batteryPercent: Int? = null,
        var iobUnits: Double? = null,
        var cartridgeRemainingUnits: Int? = null,
        var basalUnitsPerHour: Double? = null,
        var cgmReading: Int? = null,
        var cgmTrendArrow: String? = null,
    )

    private val currentPumpData: DisplayablePumpData = DisplayablePumpData()

    private fun getCurrentPumpDataJson(): String {
        return """{"statusText":"${currentPumpData.statusText}","connectionTime":"${currentPumpData.connectionTime}","lastMessageTime":"${currentPumpData.lastMessageTime}","batteryPercent":${currentPumpData.batteryPercent},"iobUnits":${currentPumpData.iobUnits},"cartridgeRemainingUnits":${currentPumpData.cartridgeRemainingUnits}}"""
    }

    override fun updateNotificationWithPumpData(message: com.jwoglom.pumpx2.pump.messages.Message) {
        var changed = false
        when (message) {
            is CurrentBatteryAbstractResponse -> {
                changed = currentPumpData.batteryPercent != message.batteryPercent
                currentPumpData.batteryPercent = message.batteryPercent
            }
            is ControlIQIOBResponse -> {
                changed = currentPumpData.iobUnits != InsulinUnit.from1000To1(message.pumpDisplayedIOB)
                currentPumpData.iobUnits = InsulinUnit.from1000To1(message.pumpDisplayedIOB)
            }
            is com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentBasalStatusResponse -> {
                val rate = InsulinUnit.from1000To1(message.currentBasalRate)
                changed = currentPumpData.basalUnitsPerHour != rate
                currentPumpData.basalUnitsPerHour = rate
            }
            is InsulinStatusResponse -> {
                changed = currentPumpData.cartridgeRemainingUnits != message.currentInsulinAmount
                currentPumpData.cartridgeRemainingUnits = message.currentInsulinAmount
            }
            is CurrentEGVGuiDataResponse -> {
                if (Prefs(applicationContext).showBGInNotification()) {
                    changed = currentPumpData.cgmReading != message.cgmReading
                }
                currentPumpData.cgmReading = message.cgmReading
            }
            is HomeScreenMirrorResponse -> {
                val arrow = message.cgmTrendIcon.arrow()
                if (Prefs(applicationContext).showBGInNotification()) {
                    changed = currentPumpData.cgmTrendArrow != arrow
                }
                currentPumpData.cgmTrendArrow = arrow
            }
        }

        if (changed) {
            currentPumpData.lastMessageTime = Instant.now()
            updateNotification()
        }
    }

    private fun sendInitPumpFinderComm() {
        pumpFinderCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.INIT_PUMP_FINDER_COMM.ordinal
            pumpFinderCommHandler?.sendMessage(msg)
        }
    }

    private fun sendStopPumpFinderComm() {
        pumpFinderCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.STOP_PUMP_FINDER_COMM.ordinal
            pumpFinderCommHandler?.sendMessage(msg)
        }
    }

    private fun sendCheckPumpFinderFoundPumps() {
        pumpFinderCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.CHECK_PUMP_FINDER_FOUND_PUMPS.ordinal
            pumpFinderCommHandler?.sendMessage(msg)
        }
    }

    private fun sendInitPumpComm(pairingCodeType: PairingCodeType, filterToBluetoothMac: String) {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.INIT_PUMP_COMM.ordinal
            if (filterToBluetoothMac.length > 0) {
                msg.obj = "${pairingCodeType.label} $filterToBluetoothMac"
            } else {
                msg.obj = "${pairingCodeType.label}"
            }
            pumpCommHandler?.sendMessage(msg)
        }
    }
    
    private fun sendCheckPumpConnected() {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.CHECK_PUMP_CONNECTED.ordinal
            pumpCommHandler?.sendMessage(msg)
        }
    }

    private fun sendPumpPairingMessage() {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.SEND_PUMP_PAIRING_MESSAGE.ordinal
            pumpCommHandler?.sendMessage(msg)
        }
    }
    private fun sendPumpCommMessage(pumpMsgBytes: ByteArray) {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.SEND_PUMP_COMMAND.ordinal
            msg.obj = pumpMsgBytes
            pumpCommHandler?.sendMessage(msg)
        }
    }
    override fun sendPumpCommMessages(pumpMsgBytes: ByteArray) {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.SEND_PUMP_COMMANDS_BULK.ordinal
            msg.obj = pumpMsgBytes
            pumpCommHandler?.sendMessage(msg)
        }
    }
    private fun sendPumpCommDebugMessages(pumpMsgBytes: ByteArray) {
        try {
            val messages = PumpMessageSerializer.fromBulkBytes(pumpMsgBytes)
            synchronized(pumpCommState.debugPromptResponseCounts) {
                messages.forEach {
                    val key = Pair(it.characteristic, it.responseOpCode)
                    pumpCommState.debugPromptResponseCounts[key] = (pumpCommState.debugPromptResponseCounts[key] ?: 0) + 1
                }
            }
            Timber.i("Registered ${messages.size} debug-prompt request(s) for stream tagging")
        } catch (e: Exception) {
            Timber.w(e, "Failed to register debug-prompt requests")
        }
        sendPumpCommMessages(pumpMsgBytes)
    }
    private fun sendPumpCommMessagesBustCache(pumpMsgBytes: ByteArray) {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.SEND_PUMP_COMMANDS_BUST_CACHE_BULK.ordinal
            msg.obj = pumpMsgBytes
            pumpCommHandler?.sendMessage(msg)
        }
    }
    private fun handleCachedCommandsRequest(rawBytes: ByteArray) {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.CACHED_PUMP_COMMANDS_BULK.ordinal
            msg.obj = rawBytes
            pumpCommHandler?.sendMessage(msg)
        }
    }

    private fun consumeDebugPromptResponse(characteristic: Characteristic, opCode: Byte): Boolean {
        return pumpCommState.consumeDebugPromptResponse(characteristic, opCode)
    }
    private fun sendPumpCommBolusMessage(initiateConfirmedBolusBytes: ByteArray) {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.SEND_PUMP_COMMAND_BOLUS.ordinal
            msg.obj = initiateConfirmedBolusBytes
            pumpCommHandler?.sendMessage(msg)
        }
    }

    private val handleWriteCharacteristicFailedCallback: (String) -> Unit = { uuid ->
        Timber.i("handleWriteCharacteristicFailedCallback($uuid)")
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.WRITE_CHARACTERISTIC_FAILED_CALLBACK.ordinal
            msg.obj = uuid
            pumpCommHandler?.sendMessage(msg)
        }
    }

    private fun handleDebugGetMessageCache() {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.DEBUG_GET_MESSAGE_CACHE.ordinal
            pumpCommHandler?.sendMessage(msg)
        }
    }

    private fun handleDebugGetHistoryLogCache() {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.DEBUG_GET_HISTORYLOG_CACHE.ordinal
            pumpCommHandler?.sendMessage(msg)
        }
    }

    private fun sendDebugWriteBtCharacteristic(jsonBlobBytes: ByteArray) {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.DEBUG_WRITE_BT_CHARACTERISTIC.ordinal
            msg.obj = jsonBlobBytes
            pumpCommHandler?.sendMessage(msg)
        }
    }

    private fun sendStopPumpComm() {
        pumpCommHandler?.obtainMessage()?.also { msg ->
            msg.what = CommServiceCodes.STOP_PUMP_COMM.ordinal
            pumpCommHandler?.sendMessage(msg)
        }
    }


    companion object {
        fun cancelAutoApproveStatic(context: Context?) {
            BolusManager.cancelAutoApproveStatic(context)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterAppReloadShutdownHook(appReloadShutdownHook)
        try {
            unregisterReceiver(bleChangeReceiver)
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "bleChangeReceiver was not registered")
        }
        pumpCommHandler?.stopHistoryLogSyncWorker()
        pumpCommHandler?.apply { post { stopReconnecting() } }
        scope.cancel()
        messageBus.close()
        httpDebugApiService?.stop()
        pumpSilenceMonitor.stop()
        Timber.i("ControlX2 service destroyed")
    }

    private fun createNotification(): Notification {
        val notificationChannelId = "ControlX2 Background Notification"

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager;
        val channel = NotificationChannel(
            notificationChannelId,
            "Endless Service notifications channel",
            NotificationManager.IMPORTANCE_NONE
        ).let {
            it.description = "Endless Service channel"
            it.setShowBadge(false)
            it.lockscreenVisibility = 0

            it
        }
        notificationManager.createNotificationChannel(channel)

        val pendingIntent: PendingIntent =
            Intent(this, MainActivity::class.java).let { notificationIntent ->
                PendingIntent.getActivity(this, 0, notificationIntent,
                    PendingIntent.FLAG_IMMUTABLE)
            }

        val builder: NotificationCompat.Builder = NotificationCompat.Builder(
            this,
            notificationChannelId
        )

        var title = "${currentPumpData.statusText}"
        var atTime = currentPumpData.lastMessageTime
        currentPumpData.connectionTime?.let {
            if (atTime == null || it.isAfter(atTime)) atTime = it
        }
        atTime?.let {
            title += " at ${shortTime(it)}"
        }

        // Orden: glucosa y flecha, IOB, basal, bateria, cartucho
        val longGap = "\u00A0\u00A0\u00A0"
        val shortGap = "\u00A0"
        val loc = java.util.Locale.getDefault()
        var contentText = ""
        // Cada dato lleva delante su separador (corto antes de IOB y de Basal, normal en el resto)
        fun add(text: String, gapBefore: String) {
            contentText += if (contentText.isEmpty()) text else gapBefore + text
        }
        if (Prefs(applicationContext).showBGInNotification() && currentPumpData.cgmReading != null) {
            val glucoseUnit = Prefs(applicationContext).glucoseUnit() ?: GlucoseUnit.MGDL
            val bgText = GlucoseConverter.format(currentPumpData.cgmReading!!, glucoseUnit)
            val arrow = currentPumpData.cgmTrendArrow
            add(if (arrow.isNullOrEmpty()) bgText else "$bgText $arrow", longGap)
        }
        currentPumpData.iobUnits?.let { add("IOB: ${String.format(loc, "%.2f", it)}u", shortGap) }
        currentPumpData.basalUnitsPerHour?.let { add("Basal: ${String.format(loc, "%.2f", it)} u/h", shortGap) }
        currentPumpData.batteryPercent?.let { add("Battery: $it%", longGap) }
        currentPumpData.cartridgeRemainingUnits?.let { add("Cartridge: ${it}u", longGap) }
        currentPumpData.connectionTime?.let {
            contentText += "    \nConnection established at: ${shortTime(it)}"
        }

        builder
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, false)
            .setSmallIcon(IconCompat.createWithResource(this, R.drawable.pump_notif_1d))
            .setTicker(currentPumpData.statusText)
            .setPriority(NotificationCompat.PRIORITY_MAX) // for under android 26 compatibility
            .setOngoing(true)

        // Optional quick-action buttons that deep-link into the bolus / temp-rate
        // entry screens (issue #152). Each is gated by its own preference and reuses
        // MainActivity's exported ACTION_OPEN_* deep links.
        if (Prefs(applicationContext).showBolusNotificationButton()) {
            builder.addAction(
                R.drawable.bolus_icon, "Bolus",
                openActivityAction(MainActivity.ACTION_OPEN_BOLUS, 2010)
            )
        }
        if (Prefs(applicationContext).showTempRateNotificationButton()) {
            builder.addAction(
                R.drawable.bolus_icon_secondary, "Temp Rate",
                openActivityAction(MainActivity.ACTION_OPEN_TEMP_RATE, 2011)
            )
        }

        return builder.build()
    }

    /**
     * Builds a PendingIntent that opens MainActivity for the given deep-link action
     * (e.g. MainActivity.ACTION_OPEN_BOLUS). SINGLE_TOP ensures an already-foreground
     * activity receives it via onNewIntent() instead of spawning a duplicate.
     */
    private fun openActivityAction(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            this.action = action
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            this, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun prefs(context: Context): SharedPreferences? {
        return context.getSharedPreferences("WearX2", MODE_PRIVATE)
    }

}
