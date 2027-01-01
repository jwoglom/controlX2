package com.jwoglom.controlx2

import android.Manifest
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.ActivityCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.common.base.Strings
import com.jwoglom.controlx2.db.historylog.HistoryLogDatabase
import com.jwoglom.controlx2.messaging.MessageBusFactory
import com.jwoglom.controlx2.shared.messaging.MessageBus
import com.jwoglom.controlx2.shared.messaging.MessageBusSender
import com.jwoglom.controlx2.shared.messaging.MessageListener
import com.jwoglom.controlx2.db.historylog.HistoryLogRepo
import com.jwoglom.controlx2.db.historylog.HistoryLogViewModel
import com.jwoglom.controlx2.db.historylog.HistoryLogViewModelFactory
import com.jwoglom.controlx2.presentation.DataStore
import com.jwoglom.controlx2.presentation.MobileApp
import com.jwoglom.controlx2.presentation.navigation.BolusInputPrefill
import com.jwoglom.controlx2.presentation.navigation.Screen
import com.jwoglom.controlx2.presentation.navigation.SheetLaunchRequest
import com.jwoglom.controlx2.presentation.navigation.SheetLaunchTarget
import com.jwoglom.controlx2.presentation.navigation.TempRateInputPrefill
import com.jwoglom.controlx2.presentation.screens.PumpSetupStage
import com.jwoglom.controlx2.presentation.screens.sections.messagePairToJson
import com.jwoglom.controlx2.presentation.screens.sections.verbosePumpMessage
import com.jwoglom.controlx2.presentation.util.ShouldLogToFile
import com.jwoglom.controlx2.shared.MessagePaths
import com.jwoglom.controlx2.shared.PumpMessageSerializer
import com.jwoglom.pumpx2.shared.Hex
import com.jwoglom.controlx2.shared.enums.DeviceRole
import com.jwoglom.controlx2.shared.enums.BasalStatus
import com.jwoglom.controlx2.shared.enums.CGMSessionState
import com.jwoglom.controlx2.shared.enums.GlucoseUnit
import com.jwoglom.controlx2.shared.enums.UserMode
import com.jwoglom.controlx2.shared.util.SendType
import com.jwoglom.controlx2.shared.util.pumpTimeToLocalTz
import com.jwoglom.controlx2.shared.util.setupTimber
import com.jwoglom.controlx2.shared.util.triggerAppReload
import com.jwoglom.controlx2.shared.util.shortTime
import com.jwoglom.controlx2.shared.util.shortTimeAgo
import com.jwoglom.controlx2.shared.util.twoDecimalPlaces1000Unit
import com.jwoglom.controlx2.shared.util.extractPumpSid
import com.jwoglom.controlx2.pump.pairing.PairingCodeEntry
import com.jwoglom.pumpx2.pump.PumpState
import com.jwoglom.pumpx2.pump.bluetooth.PumpReadyState
import com.jwoglom.pumpx2.pump.messages.Message
import com.jwoglom.pumpx2.pump.messages.bluetooth.PumpStateSupplier
import com.jwoglom.pumpx2.pump.messages.builders.IDPManager
import com.jwoglom.pumpx2.pump.messages.calculator.BolusCalcUnits
import com.jwoglom.pumpx2.pump.messages.calculator.BolusParameters
import com.jwoglom.pumpx2.pump.messages.models.InsulinUnit
import com.jwoglom.pumpx2.pump.messages.models.NotificationBundle
import com.jwoglom.pumpx2.pump.messages.models.PairingCodeType
import com.jwoglom.pumpx2.pump.messages.models.StatusMessage
import com.jwoglom.pumpx2.pump.messages.request.control.InitiateBolusRequest
import com.jwoglom.pumpx2.pump.messages.request.control.RemoteBgEntryRequest
import com.jwoglom.pumpx2.pump.messages.request.control.RemoteCarbEntryRequest
import com.jwoglom.pumpx2.pump.messages.response.control.BolusPermissionResponse
import com.jwoglom.pumpx2.pump.messages.response.control.CancelBolusResponse
import com.jwoglom.pumpx2.pump.messages.response.control.EnterChangeCartridgeModeResponse
import com.jwoglom.pumpx2.pump.messages.response.control.EnterFillTubingModeResponse
import com.jwoglom.pumpx2.pump.messages.response.control.ExitChangeCartridgeModeResponse
import com.jwoglom.pumpx2.pump.messages.response.control.ExitFillTubingModeResponse
import com.jwoglom.pumpx2.pump.messages.response.control.InitiateBolusResponse
import com.jwoglom.pumpx2.pump.messages.response.control.RemoteCarbEntryResponse
import com.jwoglom.pumpx2.pump.messages.response.controlStream.DetectingCartridgeStateStreamResponse
import com.jwoglom.pumpx2.pump.messages.response.controlStream.EnterChangeCartridgeModeStateStreamResponse
import com.jwoglom.pumpx2.pump.messages.response.controlStream.ExitFillTubingModeStateStreamResponse
import com.jwoglom.pumpx2.pump.messages.response.controlStream.FillCannulaStateStreamResponse
import com.jwoglom.pumpx2.pump.messages.response.controlStream.FillTubingStateStreamResponse
import com.jwoglom.pumpx2.pump.messages.response.controlStream.PumpingStateStreamResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.BolusCalcDataSnapshotResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CGMStatusResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.ControlIQIOBResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.BasalLimitSettingsResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.ControlIQInfoAbstractResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.ControlIQSleepScheduleResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentBasalStatusResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentBatteryAbstractResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentBolusStatusResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.CurrentEGVGuiDataResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.GetSavedG7PairingCodeResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.GlobalMaxBolusSettingsResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.HistoryLogStatusResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.HomeScreenMirrorResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.InsulinStatusResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.PumpFeaturesV2Response
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.LastBGResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.LastBolusStatusAbstractResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.LoadStatusResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.PumpGlobalsResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.TempRateResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.TimeSinceResetResponse
import com.jwoglom.pumpx2.pump.messages.response.historyLog.BolusDeliveryHistoryLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import timber.log.Timber
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Objects
import java.util.function.Supplier
import kotlin.system.exitProcess


var dataStore = DataStore()
val LocalDataStore = compositionLocalOf { dataStore }

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_OPEN_BOLUS = "com.jwoglom.controlx2.action.OPEN_BOLUS"
        const val ACTION_OPEN_TEMP_RATE = "com.jwoglom.controlx2.action.OPEN_TEMP_RATE"
        const val EXTRA_OPEN_BOLUS = "open_bolus"
        const val EXTRA_OPEN_TEMP_RATE = "open_temp_rate"
        const val EXTRA_BOLUS_UNITS = "units"
        const val EXTRA_BOLUS_CARBS = "carbs"
        const val EXTRA_BOLUS_BG = "bg"
        const val EXTRA_TEMP_RATE_PERCENT = "percent"
        const val EXTRA_TEMP_RATE_HOURS = "hours"
        const val EXTRA_TEMP_RATE_MINUTES = "minutes"

        private const val REQUEST_BT_PERMISSIONS = 2
    }

    private lateinit var messageBus: MessageBus
    private lateinit var messageListener: MessageListener
    private val sheetLaunchRequestState = mutableStateOf<SheetLaunchRequest?>(null)
    private var btPermissionsRequestInFlight = false
    private var notificationPermissionRequestInFlight = false

    private val applicationScope = CoroutineScope(SupervisorJob())
    private val historyLogDb by lazy { HistoryLogDatabase.getDatabase(this) }
    private val historyLogRepo by lazy { HistoryLogRepo(historyLogDb.historyLogDao()) }
    // hack: the ViewModel references the current pumpSid, so that streaming works in the UI, which we store lazily in the app preferences
    private val historyLogViewModel: HistoryLogViewModel by viewModels {
        HistoryLogViewModelFactory(historyLogRepo, Prefs(applicationContext).currentPumpSid())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Timber.d("mobile UIActivity onCreate $savedInstanceState")
        super.onCreate(savedInstanceState)
        setupTimber(
            "MUA",
            context = this,
            logToFile = true,
            shouldLog = ShouldLogToFile(this),
            writeCharacteristicFailedCallback = writeCharacteristicFailedCallback
        )
        val startDestination = determineStartDestination()
        Timber.d("startDestination=%s", startDestination)
        logIncomingIntent("onCreate", intent)
        if (startDestination == Screen.Landing.route) {
            sheetLaunchRequestState.value = parseSheetLaunchRequest(intent, "onCreate")
        }

        setContent {
            MobileApp(
                startDestination = startDestination,
                sendMessage = { path, message -> sendMessage(path, message) },
                sendPumpCommands = { type, messages -> sendPumpCommands(type, messages) },
                sendServiceBolusRequest = { bolusId, bolusParameters, unitBreakdown, dataSnapshot, timeSinceReset ->
                    sendServiceBolusRequest(
                        bolusId,
                        bolusParameters,
                        unitBreakdown,
                        dataSnapshot,
                        timeSinceReset
                    )
                },
                sendServiceBolusCancel = {
                    sendMessage(
                        MessagePaths.TO_SERVER_BOLUS_CANCEL,
                        "".toByteArray()
                    )
                },
                historyLogViewModel = historyLogViewModel,
                sheetLaunchRequest = sheetLaunchRequestState.value,
                onSheetLaunchHandled = { handledRequestId ->
                    if (sheetLaunchRequestState.value?.requestId == handledRequestId) {
                        sheetLaunchRequestState.value = null
                    }
                }
            )
        }

        // Load glucose unit preference into DataStore
        val savedGlucoseUnit = Prefs(applicationContext).glucoseUnit()
        if (savedGlucoseUnit != null) {
            dataStore.glucoseUnitPreference.value = savedGlucoseUnit
        } else {
            // Default to mg/dL if not set
            dataStore.glucoseUnitPreference.value = GlucoseUnit.MGDL
        }

        // Only the pump-finder UI sets setupPairingCodeType. A standard-mode
        // start that never ran the finder (a pump transfer, or a restart midway
        // through setup) would otherwise leave PumpSetup with no pairing-code
        // field if the pump asks for a code.
        if (dataStore.setupPairingCodeType.value == null) {
            Prefs(applicationContext).pumpFinderPairingCodeType()
                ?.takeIf { it.isNotBlank() }
                ?.let { PairingCodeType.fromLabel(it) }
                ?.let { dataStore.setupPairingCodeType.value = it }
        }

        // Always initialize MessageBus (factory handles Play Services fallback internally)
        messageBus = MessageBusFactory.createMessageBus(this)
        messageListener = object : MessageListener {
            override fun onMessageReceived(path: String, data: ByteArray, sourceNodeId: String) {
                handleMessageReceived(path, data, sourceNodeId)
            }
        }
        messageBus.addMessageListener(messageListener)
        // Show warning dialog if Play Services missing (non-blocking)
        checkPlayServicesAndInitialize()

        startCommServiceWithPreconditions()
    }

    private val writeCharacteristicFailedCallback: (String) -> Unit = { uuid ->
        sendMessage(MessagePaths.TO_SERVER_WRITE_CHARACTERISTIC_FAILED_CALLBACK, uuid.toByteArray())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        logIncomingIntent("onNewIntent", intent)

        if (determineStartDestination() != Screen.Landing.route) {
            Timber.i("Ignoring sheet launch while app is not in Landing flow")
            return
        }

        parseSheetLaunchRequest(intent, "onNewIntent")?.let {
            sheetLaunchRequestState.value = it
        }
    }

    override fun onResume() {
        Timber.i("activity onResume")
//        if (!mApiClient.isConnected && !mApiClient.isConnecting) {
//            mApiClient.connect()
//        }

        if (!Prefs(applicationContext).tosAccepted()) {
            Timber.i("BTPermissionsCheck not started because TOS not accepted")
        } else if (!Prefs(applicationContext).serviceEnabled()) {
            Timber.i("BTPermissionsCheck not started because service not enabled")
        } else if (notificationPermissionRequestInFlight || btPermissionsRequestInFlight) {
            Timber.i("BTPermissionsCheck not started because a permission request is already in flight")
        } else {
            startBTPermissionsCheck()
        }

        // Request service status when resuming, in case app was started in background
        if (dataStore.pumpSetupStage.value == PumpSetupStage.WAITING_PUMP_FINDER_INIT &&
            Prefs(applicationContext).serviceEnabled()) {
            Timber.i("onResume: requesting service status (currently in WAITING_PUMP_FINDER_INIT)")
            sendMessage(MessagePaths.TO_SERVER_REQUEST_SERVICE_STATUS, "".toByteArray())
        }

        // The service announces pump-connected once, when it connects. If it connected before
        // this screen was listening (after a reboot or an app update), ask, so the screen does not
        // show the pump as disconnected while it is connected.
        sendMessage(MessagePaths.TO_SERVER_IS_PUMP_CONNECTED, "onResume".toByteArray())

        super.onResume()
    }

    override fun onStop() {
        super.onStop()
    }

    override fun onDestroy() {
        if (::messageBus.isInitialized && ::messageListener.isInitialized) {
            messageBus.removeMessageListener(messageListener)
        }
        super.onDestroy()
    }

    private fun startCommServiceWithPreconditions() {
        if (!Prefs(applicationContext).tosAccepted()) {
            Timber.i("commService not started because first TOS not accepted")
        } else if (!Prefs(applicationContext).serviceEnabled()) {
            Timber.i("commService not started because service not enabled")
        } else if (notificationPermissionRequestInFlight) {
            Timber.i("commService not started because notification permission request is in flight")
        } else if (!hasCommServicePermissions()) {
            Timber.i("commService not started because required permissions are not granted yet")
            startBTPermissionsCheck()
        } else {
            startCommService()
        }
    }

    private fun hasCommServicePermissions(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true
        }

        val hasConnectedDevicePermission =
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
        if (!hasConnectedDevicePermission) {
            return false
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            checkSelfPermission(Manifest.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    private fun startCommService() {
        val role = Prefs(applicationContext).deviceRole()
        when (role) {
            DeviceRole.PUMP_HOST -> {
                Timber.i("starting CommService (pump-host mode)")
                val intent = Intent(applicationContext, CommService::class.java)
                if (Build.VERSION.SDK_INT >= 26) {
                    applicationContext.startForegroundService(intent)
                } else {
                    applicationContext.startService(intent)
                }
                applicationContext.bindService(intent, commServiceConnection, BIND_AUTO_CREATE)
            }
            DeviceRole.CLIENT -> {
                Timber.i("starting MobileClientService (client mode)")
                val intent = Intent(applicationContext, MobileClientService::class.java)
                if (Build.VERSION.SDK_INT >= 26) {
                    applicationContext.startForegroundService(intent)
                } else {
                    applicationContext.startService(intent)
                }
                applicationContext.bindService(intent, commServiceConnection, BIND_AUTO_CREATE)
            }
        }
    }

    private val commServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            //retrieve an instance of the service here from the IBinder returned
            //from the onBind method to communicate with
            Timber.i("CommService onServiceConnected")
            // Request service status now that we're ready to receive it
            sendMessage(MessagePaths.TO_SERVER_REQUEST_SERVICE_STATUS, "".toByteArray())
        }

        override fun onServiceDisconnected(name: ComponentName) {
            Timber.i("CommService onServiceDisconnected")
        }
    }


    private fun checkPlayServicesAndInitialize(): Boolean {
        val availability = GoogleApiAvailability.getInstance()
        val resultCode = availability.isGooglePlayServicesAvailable(this)
        if (resultCode == ConnectionResult.SUCCESS) {
            return true
        } else {
            when (resultCode) {
                ConnectionResult.API_UNAVAILABLE -> {
                    AlertDialog.Builder(this)
                        .setMessage(
                            """
                        The 'Wear OS' application is not installed on this device.
                        This is required due to the current implementation.
                        To resolve, install the 'Wear OS' app from Google Play.
                        """.trimIndent()
                        )
                        .setPositiveButton("Install") { _, _ ->
                            openPlayStore("com.google.android.wearable.app")
                        }
                        .show()
                }
                else -> {
                    if (availability.isUserResolvableError(resultCode)) {
                        availability.getErrorDialog(this, resultCode, 1000) {
                            exitProcess(0)
                        }?.show()
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("Error connecting to Google Play Services")
                            .setMessage("Error code: $resultCode")
                            .setPositiveButton("OK") { d, _ -> d.cancel() }
                            .show()
                    }
                }
            }
            return false
        }
    }

    private fun sendMessage(path: String, message: ByteArray) {
        Timber.i("mobile sendMessage: $path ${String(message)}")
        messageBus.sendMessage(path, message, MessageBusSender.MOBILE_UI)
    }

    private fun sendPumpCommands(type: SendType, msgs: List<Message>) {
        if (msgs.isEmpty()) return
        if (dataStore.pumpConnected.value != true) {
            Timber.w("Skipping sendPumpCommands while pump disconnected: %s", msgs)
            return
        }
        if (type == SendType.DEBUG_PROMPT) {
            synchronized (dataStore.debugPromptAwaitingResponses) {
                val awaiting = dataStore.debugPromptAwaitingResponses.value ?: mutableSetOf()
                awaiting.addAll(msgs.map { it.responseClass.name })
                dataStore.debugPromptAwaitingResponses.value = awaiting
                Timber.d("added %s to debugPromptAwaitingResponses = %s", msgs, dataStore.debugPromptAwaitingResponses.value)
            }
        }
        sendMessage("${MessagePaths.PREFIX_TO_PUMP}${type.slug}", PumpMessageSerializer.toBulkBytes(msgs))
    }

    private fun sendServiceBolusRequest(bolusId: Int, params: BolusParameters, unitBreakdown: BolusCalcUnits, dataSnapshot: BolusCalcDataSnapshotResponse, timeSinceReset: TimeSinceResetResponse) {
        val numUnits = InsulinUnit.from1To1000(params.units)
        val numCarbs = params.carbsGrams
        val bgValue = params.glucoseMgdl

        // pumpX2 1.9.3 renamed BolusType's bits (FOOD1=1/CORRECTION=2/FOOD2=8 became
        // NOW=1/LATER=2/CORRECTION=8). These names are picked to keep the bitmask sent
        // to the pump byte-for-byte what it was (base 8, +1 with carbs, +2 with a
        // correction), which matches captures of Tandem's own app. They do not
        // describe the bolus; revisit the bitmask itself separately.
        val bolusTypes = mutableListOf(BolusDeliveryHistoryLog.BolusType.CORRECTION) // bit 8, formerly FOOD2

        val foodVolume = InsulinUnit.from1To1000(unitBreakdown.fromCarbs)
        if (foodVolume > 0) {
            bolusTypes.add(BolusDeliveryHistoryLog.BolusType.NOW) // bit 1, formerly FOOD1
        }

        var corrVolume = InsulinUnit.from1To1000(unitBreakdown.fromBG) + InsulinUnit.from1To1000(unitBreakdown.fromIOB)
        if (corrVolume > 0) {
            bolusTypes.add(BolusDeliveryHistoryLog.BolusType.LATER) // bit 2, formerly CORRECTION
        } else {
            corrVolume = 0 // negative correction volume is not passed through
        }

        val preCommands: MutableList<Message> = mutableListOf()
        if (bgValue > 0 && timeSinceReset.pumpTimeSecondsSinceReset > 0) {
            val autopopBg = when {
                !dataSnapshot.isAutopopAllowed -> false
                dataSnapshot.correctionFactor == 0 -> false
                bgValue != dataSnapshot.correctionFactor -> false
                else -> true
            }
            val remoteBgRequest = RemoteBgEntryRequest(
                bgValue,
                false, // useForCgmCalibration
                autopopBg,
                timeSinceReset.pumpTimeSecondsSinceReset,
                bolusId
            )
            Timber.i("sendServiceBolusRequest: sending remoteBgRequest=$remoteBgRequest")
            preCommands.add(remoteBgRequest)
        }

        if (numCarbs > 0 && timeSinceReset.pumpTimeSecondsSinceReset > 0) {
            val remoteCarbRequest = RemoteCarbEntryRequest(
                numCarbs,
                timeSinceReset.pumpTimeSecondsSinceReset,
                bolusId
            )
            Timber.i("sendServiceBolusRequest: sending remoteCarbRequest=$remoteCarbRequest")
            preCommands.add(remoteCarbRequest)
        }

        if (preCommands.isNotEmpty()) {
            this.sendPumpCommands(SendType.STANDARD, preCommands)
        }

        val iobUnits = dataSnapshot.iob
        val extended = dataStore.bolusFinalExtendedParameters.value
        val bolusRequest = if (extended != null) {
            // Extended ("square wave") bolus: totalVolume is the amount delivered now and
            // extendedVolume is delivered linearly over extendedSeconds. The two volumes were
            // pre-resolved (in milliunits) from the same calculated total, so they sum to it.
            bolusTypes.add(BolusDeliveryHistoryLog.BolusType.OVERRIDE) // bit 4, formerly EXTENDED
            InitiateBolusRequest(
                extended.nowMilliUnits,
                bolusId,
                BolusDeliveryHistoryLog.BolusType.toBitmask(*bolusTypes.toTypedArray()),
                foodVolume,
                corrVolume,
                numCarbs,
                bgValue,
                iobUnits,
                extended.extendedMilliUnits,
                extended.durationSeconds,
                0L // extended3: unknown per pumpx2, set to 0
            )
        } else {
            InitiateBolusRequest(
                numUnits,
                bolusId,
                BolusDeliveryHistoryLog.BolusType.toBitmask(*bolusTypes.toTypedArray()),
                foodVolume,
                corrVolume,
                numCarbs,
                bgValue,
                iobUnits
            )
        }

        Timber.i("sendServiceBolusRequest: numUnits=$numUnits numCarbs=$numCarbs bgValue=$bgValue foodVolume=$foodVolume corrVolume=$corrVolume iobUnits=$iobUnits extended=$extended: bolusRequest=$bolusRequest preCommands=$preCommands")
        this.sendMessage(MessagePaths.TO_SERVER_BOLUS_REQUEST_PHONE, PumpMessageSerializer.toBytes(bolusRequest))
    }


    private var bolusConfirmDialog: AlertDialog? = null

    private fun showBolusConfirmDialog(units: String, requestBytes: ByteArray, source: String, autoApproveTimeout: Int) {
        bolusConfirmDialog?.dismiss()

        val message = if (autoApproveTimeout > 0) {
            "$units units from $source. Will auto-approve in ${autoApproveTimeout}s unless canceled."
        } else {
            "$units units from $source. Press Confirm to deliver."
        }

        bolusConfirmDialog = AlertDialog.Builder(this)
            .setTitle("Bolus Request")
            .setMessage(message)
            .setPositiveButton("Confirm ${units}u") { dialog, _ ->
                val intent = Intent(applicationContext, BolusNotificationBroadcastReceiver::class.java).apply {
                    putExtra("action", "INITIATE")
                    putExtra("request", requestBytes)
                }
                val confirmPendingIntent = android.app.PendingIntent.getBroadcast(
                    this, 2001, intent,
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_ONE_SHOT
                )
                confirmPendingIntent.send()
                dialog.dismiss()
            }
            .setNegativeButton("Reject") { dialog, _ ->
                val intent = Intent(applicationContext, BolusNotificationBroadcastReceiver::class.java).apply {
                    putExtra("action", "REJECT")
                }
                val rejectPendingIntent = android.app.PendingIntent.getBroadcast(
                    this, 2000, intent,
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_ONE_SHOT
                )
                rejectPendingIntent.send()
                dialog.dismiss()
            }
            .setCancelable(false)
            .show()
    }

    // Message received from Wear or CommService via MessageBus
    private fun handleMessageReceived(path: String, data: ByteArray, sourceNodeId: String) {
        Timber.i("phone messageReceived: $path: ${String(data)} from $sourceNodeId")
        val inInitialSetupFlow = !Prefs(applicationContext).pumpSetupComplete() || !Prefs(applicationContext).appSetupComplete()
        when (path) {
            MessagePaths.TO_SERVER_START_COMM -> {
                when (String(data)) {
                    "skip_notif_permission" -> {
                        startBTPermissionsCheck()
                        dataStore.pumpSetupStage.value =
                            dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.WAITING_PUMPX2_INIT)
                    }
                    else -> {
                        launchNotificationPermissionRequest { isGranted ->
                            if (isGranted) {
                                startBTPermissionsCheck()
                                dataStore.pumpSetupStage.value =
                                    dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.WAITING_PUMPX2_INIT)
                            } else {
                                dataStore.pumpSetupStage.value =
                                    dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PERMISSIONS_NOT_GRANTED)
                            }
                        }
                    }
                }
            }

            MessagePaths.TO_SERVER_COMM_STARTED -> {
                if (inInitialSetupFlow) {
                    dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_SEARCHING_FOR_PUMP)
                } else {
                    Timber.i("comm-started: setup complete, skipping setup-stage transition")
                }
                // Acknowledge receipt to stop periodic sender
                sendMessage(MessagePaths.TO_SERVER_SERVICE_STATUS_ACKNOWLEDGED, "".toByteArray())
            }

            MessagePaths.TO_SERVER_START_PUMP_FINDER -> {
                when (String(data)) {
                    "skip_notif_permission" -> {
                        startBTPermissionsCheck()
                        dataStore.pumpSetupStage.value =
                            dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.WAITING_PUMP_FINDER_INIT)
                    }
                    else -> {
                        launchNotificationPermissionRequest { isGranted ->
                            if (isGranted) {
                                startBTPermissionsCheck()
                                dataStore.pumpSetupStage.value =
                                    dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.WAITING_PUMP_FINDER_INIT)
                            } else {
                                dataStore.pumpSetupStage.value =
                                    dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PERMISSIONS_NOT_GRANTED)
                            }
                        }
                    }
                }
            }

            MessagePaths.TO_SERVER_PUMP_FINDER_STARTED -> {
                if (inInitialSetupFlow) {
                    dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMP_FINDER_SEARCHING_FOR_PUMPS)
                } else {
                    Timber.i("pump-finder-started: setup complete, skipping setup-stage transition")
                }
                // Acknowledge receipt to stop periodic sender
                sendMessage(MessagePaths.TO_SERVER_SERVICE_STATUS_ACKNOWLEDGED, "".toByteArray())
            }

            MessagePaths.FROM_PUMP_PUMP_FINDER_FOUND_PUMPS -> {
                dataStore.pumpFinderPumps.value = String(data).split(";").map {
                    Pair(it.substringBefore("="), it.substringAfter("="))
                }
                if (dataStore.pumpSetupStage.value == PumpSetupStage.PUMP_FINDER_SEARCHING_FOR_PUMPS) {
                    dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMP_FINDER_SELECT_PUMP)
                }
            }

            MessagePaths.FROM_PUMP_PUMP_FINDER_PUMP_DISCOVERED -> {
                val payload = String(data)
                val discoveredKey = payload.substringBefore(";;")
                val discoveredName = discoveredKey.substringBefore("=")
                val discoveredMac = Strings.emptyToNull(discoveredKey.substringAfter("=", "")) ?: ""
                val readyStateRaw = Strings.emptyToNull(payload.substringAfter(";;", "UNKNOWN")) ?: "UNKNOWN"
                val readyState = try {
                    PumpReadyState.valueOf(readyStateRaw)
                } catch (_: IllegalArgumentException) {
                    PumpReadyState.UNKNOWN
                }

                Timber.i("pump-finder-pump-discovered: name=$discoveredName mac=$discoveredMac readyState=$readyState")
                if (dataStore.setupDeviceName.value == null || dataStore.setupDeviceName.value == discoveredName) {
                    dataStore.setupDeviceName.value = discoveredName
                    dataStore.pumpReadyState.value = readyState
                }
            }

            MessagePaths.TO_SERVER_SET_PAIRING_CODE -> {
                val pairingCodeText = String(data)
                Toast.makeText(applicationContext, "Set pairing code: $pairingCodeText", Toast.LENGTH_SHORT).show()
                when (dataStore.pumpSetupStage.value) {
                    PumpSetupStage.WAITING_PUMP_FINDER_CLEANUP -> {
                        Prefs(applicationContext).setPumpFinderServiceEnabled(false)
                        PairingCodeEntry.applyForInitialPumpComm(
                            context = applicationContext,
                            code = pairingCodeText,
                            sendMessage = ::sendMessage,
                        )
                    }
                    PumpSetupStage.PUMPX2_WAITING_FOR_PAIRING_CODE -> {
                        PairingCodeEntry.applyForRePair(
                            context = applicationContext,
                            code = pairingCodeText,
                            sendMessage = ::sendMessage,
                        )
                    }
                    else -> {
                        Timber.w(
                            "TO_SERVER_SET_PAIRING_CODE: unexpected stage=%s, ignoring",
                            dataStore.pumpSetupStage.value,
                        )
                    }
                }
            }

            MessagePaths.TO_SERVER_APP_RELOAD -> {
                triggerAppReload(applicationContext)
            }

            MessagePaths.TO_SERVER_CONNECTED -> {
                dataStore.watchConnected.value = true
            }

            MessagePaths.FROM_PUMP_PUMP_DISCOVERED -> {
                val payload = String(data)
                val setupDeviceName = payload.substringBefore(";;")
                val readyState = Strings.emptyToNull(payload.substringAfter(";;", "UNKNOWN")) ?: "UNKNOWN"
                Timber.i("pump-discovered: name=$setupDeviceName readyState=$readyState")
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_PUMP_DISCOVERED)
                dataStore.setupDeviceName.value = setupDeviceName
                dataStore.pumpReadyState.value = PumpReadyState.valueOf(readyState)
                extractPumpSid(setupDeviceName)?.let {
                    dataStore.pumpSid.value = it
                }
            }

            MessagePaths.FROM_PUMP_PUMP_MODEL -> {
                dataStore.setupDeviceModel.value = String(data)
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_PUMP_MODEL_METADATA)
            }

            MessagePaths.FROM_PUMP_INITIAL_PUMP_CONNECTION -> {
                dataStore.setupDeviceName.value = String(data)
                extractPumpSid(String(data))?.let {
                    dataStore.pumpSid.value = it
                }
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_INITIAL_PUMP_CONNECTION)
            }

            MessagePaths.FROM_PUMP_ENTERED_PAIRING_CODE -> {
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_SENDING_PAIRING_CODE)
            }

            MessagePaths.FROM_PUMP_MISSING_PAIRING_CODE -> {
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_WAITING_FOR_PAIRING_CODE)
            }

            MessagePaths.FROM_PUMP_INVALID_PAIRING_CODE -> {
                Timber.w("invalid-pairing-code with code: ${PumpState.getPairingCode(applicationContext)}")
                PumpState.setPairingCode(applicationContext, "")
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_INVALID_PAIRING_CODE)
                sendMessage(MessagePaths.TO_SERVER_STOP_COMM, "invalid_pairing_code".toByteArray())
            }

            MessagePaths.FROM_PUMP_PUMP_CRITICAL_ERROR -> {
                val payload = String(data)
                Timber.w("pump-critical-error: $payload")
                try {
                    val presentation = com.jwoglom.controlx2.pump.ErrorPresentation.fromJson(payload)
                    val now = Instant.now()
                    val prev = dataStore.pumpCriticalError.value
                    val coalesced = if (prev != null && prev.presentation.name == presentation.name) {
                        // Dedupe per (name, retryAttempt) for PAIRING_PROMPT_NOT_ACCEPTED_YET so
                        // pumpx2's per-tick retry storm doesn't inflate the counter.
                        if (presentation.name == "PAIRING_PROMPT_NOT_ACCEPTED_YET" &&
                            prev.presentation.extra == presentation.extra) {
                            prev.copy(lastSeenAt = now)
                        } else {
                            prev.copy(
                                presentation = presentation, // refresh body in case extras changed
                                lastSeenAt = now,
                                occurrences = prev.occurrences + 1,
                            )
                        }
                    } else {
                        com.jwoglom.controlx2.presentation.PumpCriticalErrorState(
                            presentation = presentation,
                            firstSeenAt = now,
                            lastSeenAt = now,
                            occurrences = 1,
                            errorStage = dataStore.pumpSetupStage.value,
                        )
                    }
                    dataStore.pumpCriticalError.value = coalesced
                } catch (e: Exception) {
                    Timber.e(e, "Failed to parse pump-critical-error payload: $payload")
                }
            }

            MessagePaths.FROM_PUMP_PUMP_CONNECTED -> {
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_PUMP_CONNECTED)
                dataStore.setupDeviceName.value = String(data)
                extractPumpSid(String(data))?.let {
                    dataStore.pumpSid.value = it
                }
                dataStore.pumpConnected.value = true
                dataStore.pumpLastConnectionTimestamp.value = Instant.now()
                // Auto-clear any stale critical-error banner once we're successfully connected.
                dataStore.pumpCriticalError.value = null
            }

            // on explicit disconnection
            MessagePaths.FROM_PUMP_PUMP_DISCONNECTED -> {
                dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_PUMP_DISCONNECTED)
                dataStore.setupDeviceModel.value = String(data)
                dataStore.pumpConnected.value = false
            }

            // on implicit disconnection (i.e. we didn't get the explicit disconnect)
            MessagePaths.FROM_PUMP_PUMP_NOT_CONNECTED -> {
                if (dataStore.pumpConnected.value == true) {
                    Timber.i("tracked implicit disconnection (before pump-disconnected)")
                    dataStore.pumpSetupStage.value = dataStore.pumpSetupStage.value?.nextStage(PumpSetupStage.PUMPX2_PUMP_DISCONNECTED)
                    dataStore.pumpConnected.value = false
                }
            }

            MessagePaths.TO_SERVER_BOLUS_CONFIRM_DIALOG -> {
                val parts = String(data).split("|")
                if (parts.size >= 3) {
                    val requestHex = parts[0]
                    val source = parts[1]
                    val autoApproveTimeout = parts[2].toIntOrNull() ?: 0
                    val requestBytes = Hex.decodeHex(requestHex)
                    val request = PumpMessageSerializer.fromBytes(requestBytes) as? com.jwoglom.pumpx2.pump.messages.request.control.InitiateBolusRequest
                    if (request != null) {
                        // Show the full bolus (now + extended), not just the immediate portion.
                        val units = com.jwoglom.controlx2.shared.util.twoDecimalPlaces(
                            com.jwoglom.controlx2.pump.bolusTotalDisplayUnits(request))
                        runOnUiThread {
                            showBolusConfirmDialog(units, requestBytes, source, autoApproveTimeout)
                        }
                    }
                }
            }

            MessagePaths.FROM_PUMP_RECEIVE_MESSAGE -> {
                val pumpMessage = PumpMessageSerializer.fromBytes(data)
                onPumpMessageReceived(pumpMessage, false)
                dataStore.pumpLastMessageTimestamp.value = Instant.now()
            }
            MessagePaths.FROM_PUMP_RECEIVE_CACHED_MESSAGE -> {
                val pumpMessage = PumpMessageSerializer.fromBytes(data)
                onPumpMessageReceived(pumpMessage, true)
                dataStore.pumpLastMessageTimestamp.value = Instant.now()
            }

            MessagePaths.FROM_PUMP_DEBUG_MESSAGE_CACHE -> {
                val processed = PumpMessageSerializer.fromDebugMessageCacheBytes(data)
                dataStore.debugMessageCache.value = processed
            }

            MessagePaths.FROM_PUMP_DEBUG_HISTORYLOG_CACHE -> {
                val processed = PumpMessageSerializer.fromDebugHistoryLogCacheBytes(data)
                var mp = dataStore.historyLogCache.value
                if (mp == null) {
                     mp = mutableMapOf()
                }
                mp.putAll(processed)
                dataStore.historyLogCache.value = mp
            }
        }
    }

    private fun onPumpMessageReceived(message: Message, cached: Boolean) {
        if (dataStore.debugPromptAwaitingResponses.value?.contains(message.javaClass.name) == true) {
            synchronized (dataStore.debugPromptAwaitingResponses) {
                val awaiting = dataStore.debugPromptAwaitingResponses.value ?: mutableSetOf()
                awaiting.remove(message.javaClass.name)
                dataStore.debugPromptAwaitingResponses.value = awaiting
                Timber.d("removed %s from debugPromptAwaitingResponses = %s", message.javaClass.name, dataStore.debugPromptAwaitingResponses.value)
            }
            fun setClipboard(str: String) {
                val clipboard: ClipboardManager =
                    getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText(str, str)
                clipboard.setPrimaryClip(clip)
            }
            val verboseStr = verbosePumpMessage(message)
            AlertDialog.Builder(this)
                .setMessage(verboseStr)
                .setNeutralButton("Copy JSON") { dialog, which ->
                    setClipboard(messagePairToJson(Pair(message, Instant.now())))
                }
                .setNegativeButton("Copy") { dialog, which ->
                    setClipboard(verboseStr)
                }
                .setPositiveButton("OK") { dialog, which -> dialog.cancel() }
                .show()
        }

        // Always process error handlers first
        when (message) {
            is StatusMessage -> {
                if (!message.isStatusOK) {
                    unsuccessfulAlert(message.messageName())
                    return
                }
            }
        }

        if (NotificationBundle.isNotificationResponse(message)) {
            synchronized(dataStore.notificationBundle) {
                val updated = (dataStore.notificationBundle.value ?: NotificationBundle()).add(message)
                // re-create to trigger state update via object change
                dataStore.notificationBundle.value = NotificationBundle(updated)
            }
        }

        if (IDPManager.isIDPManagerResponse(message)) {
            synchronized(dataStore.idpManager) {
                val updated = (dataStore.idpManager.value ?: IDPManager()).processMessage(message)
                // re-create to trigger state update via object change
                val newIdpManager = IDPManager(updated)
                dataStore.idpManager.value = newIdpManager

                // Upload profile to Nightscout when all profile data is loaded
                if (newIdpManager.isComplete) {
                    com.jwoglom.controlx2.sync.nightscout.NightscoutSyncWorker
                        .uploadProfileIfRunning(newIdpManager)
                }
            }
        }
        when (message) {
            is CurrentBatteryAbstractResponse -> {
                dataStore.batteryPercent.value = message.batteryPercent
            }
            is ControlIQIOBResponse -> {
                dataStore.iobUnits.value = InsulinUnit.from1000To1(message.pumpDisplayedIOB)
            }
            is ControlIQInfoAbstractResponse -> {
                dataStore.controlIQMode.value = when (message.currentUserModeType) {
                    ControlIQInfoAbstractResponse.UserModeType.STANDARD -> UserMode.NONE
                    ControlIQInfoAbstractResponse.UserModeType.SLEEP -> UserMode.SLEEP
                    ControlIQInfoAbstractResponse.UserModeType.EXERCISE -> UserMode.EXERCISE
                    else -> UserMode.UNKNOWN
                }
                dataStore.controlIQInfoResponse.value = message
                // Extract CIQ fields via reflection since abstract getters are package-private in Java
                try {
                    val closedLoopMethod = message.javaClass.getMethod("getClosedLoopEnabled")
                    val weightMethod = message.javaClass.getMethod("getWeight")
                    val tdiMethod = message.javaClass.getMethod("getTotalDailyInsulin")
                    dataStore.controlIQEnabled.value = closedLoopMethod.invoke(message) as Boolean
                    dataStore.controlIQWeight.value = weightMethod.invoke(message) as Int
                    // pumpX2 reads this byte as signed, so 128 units and up arrive negative.
                    dataStore.controlIQTotalDailyInsulin.value = (tdiMethod.invoke(message) as Int) and 0xFF
                } catch (e: Exception) {
                    Timber.w(e, "Failed to extract CIQ info fields")
                }
                dataStore.controlIQWeightUnit.value = when (message.weightUnit) {
                    ControlIQInfoAbstractResponse.WeightUnit.POUNDS -> "lbs"
                    ControlIQInfoAbstractResponse.WeightUnit.KILOGRAMS -> "kg"
                    else -> ""
                }
            }
            is ControlIQSleepScheduleResponse -> {
                dataStore.controlIQSleepScheduleResponse.value = message
            }
            is PumpFeaturesV2Response -> {
                // Only the CONTROL_IQ_FEATURES index response populates controlIqFeatures;
                // other index responses leave it null and are ignored here.
                message.controlIqFeatures?.let { features ->
                    dataStore.controlIQExtendedBolusEnabled.value =
                        features.contains(PumpFeaturesV2Response.ControlIqFeatureType.EXTENDED_BOLUS_ENABLED)
                }
            }
            is BasalLimitSettingsResponse -> {
                dataStore.basalLimitSettingsResponse.value = message
            }
            is InsulinStatusResponse -> {
                dataStore.cartridgeRemainingUnits.value = message.currentInsulinAmount
            }
            is LastBolusStatusAbstractResponse -> {

                dataStore.lastBolusStatus.value = if (message.timestamp > 0)
                    "${twoDecimalPlaces1000Unit(message.deliveredVolume)}u at ${shortTime(pumpTimeToLocalTz(message.timestampInstant))}"
                else
                    null
                dataStore.lastBolusStatusResponse.value = message
            }
            is HomeScreenMirrorResponse -> {
                dataStore.controlIQStatus.value = when (message.apControlStateIcon) {
                    HomeScreenMirrorResponse.ApControlStateIcon.STATE_GRAY -> "On"
                    HomeScreenMirrorResponse.ApControlStateIcon.STATE_GRAY_RED_BIQ_CIQ_BASAL_SUSPENDED -> "Suspended"
                    HomeScreenMirrorResponse.ApControlStateIcon.STATE_GRAY_BLUE_CIQ_INCREASE_BASAL -> "Increase"
                    HomeScreenMirrorResponse.ApControlStateIcon.STATE_GRAY_ORANGE_CIQ_ATTENUATION_BASAL -> "Reduced"
                    else -> "CIQ Off"
                }
                dataStore.cgmStatusText.value = when (message.cgmAlertIcon) {
                    HomeScreenMirrorResponse.CGMAlertIcon.STARTUP_1, HomeScreenMirrorResponse.CGMAlertIcon.STARTUP_2, HomeScreenMirrorResponse.CGMAlertIcon.STARTUP_3, HomeScreenMirrorResponse.CGMAlertIcon.STARTUP_4 -> "Starting up"
                    HomeScreenMirrorResponse.CGMAlertIcon.CALIBRATE, HomeScreenMirrorResponse.CGMAlertIcon.STARTUP_CALIBRATE, HomeScreenMirrorResponse.CGMAlertIcon.CHECKMARK_BLOOD_DROP -> "Calibration Needed"
                    HomeScreenMirrorResponse.CGMAlertIcon.ERROR_HIGH_WEDGE, HomeScreenMirrorResponse.CGMAlertIcon.ERROR_LOW_WEDGE -> "Error"
                    HomeScreenMirrorResponse.CGMAlertIcon.REPLACE_SENSOR -> "Replace Sensor"
                    HomeScreenMirrorResponse.CGMAlertIcon.REPLACE_TRANSMITTER -> "Replace Transmitter"
                    HomeScreenMirrorResponse.CGMAlertIcon.OUT_OF_RANGE -> "Out Of Range"
                    HomeScreenMirrorResponse.CGMAlertIcon.FAILED_SENSOR -> "Sensor Failed"
                    HomeScreenMirrorResponse.CGMAlertIcon.TRIPLE_DASHES -> "---"
                    else -> ""
                }
                dataStore.cgmHighLowState.value = when (message.cgmAlertIcon) {
                    HomeScreenMirrorResponse.CGMAlertIcon.LOW -> "LOW"
                    HomeScreenMirrorResponse.CGMAlertIcon.HIGH -> "HIGH"
                    else -> "IN_RANGE"
                }
                dataStore.cgmDeltaArrow.value = message.cgmTrendIcon.arrow()
                dataStore.basalStatus.value = when (message.basalStatusIcon) {
                    HomeScreenMirrorResponse.BasalStatusIcon.BASAL -> BasalStatus.ON
                    HomeScreenMirrorResponse.BasalStatusIcon.ZERO_BASAL -> BasalStatus.ZERO
                    HomeScreenMirrorResponse.BasalStatusIcon.TEMP_RATE -> BasalStatus.TEMP_RATE
                    HomeScreenMirrorResponse.BasalStatusIcon.ZERO_TEMP_RATE -> BasalStatus.ZERO_TEMP_RATE
                    HomeScreenMirrorResponse.BasalStatusIcon.SUSPEND -> BasalStatus.PUMP_SUSPENDED
                    HomeScreenMirrorResponse.BasalStatusIcon.HYPO_SUSPEND_BASAL_IQ -> BasalStatus.BASALIQ_SUSPENDED
                    HomeScreenMirrorResponse.BasalStatusIcon.INCREASE_BASAL -> BasalStatus.CONTROLIQ_INCREASED
                    HomeScreenMirrorResponse.BasalStatusIcon.ATTENUATED_BASAL -> BasalStatus.CONTROLIQ_REDUCED
                    else -> BasalStatus.UNKNOWN
                }
                dataStore.cartridgeRemainingEstimate.value = message.remainingInsulinPlusIcon
            }
            is CurrentBasalStatusResponse -> {
                dataStore.basalRate.value = "${twoDecimalPlaces1000Unit(message.currentBasalRate)}u"
            }
            is TempRateResponse -> {
                dataStore.tempRateActive.value = message.active
                dataStore.tempRateDetails.value = message
            }
            is CGMStatusResponse -> {
                dataStore.cgmSessionState.value = when (message.sessionState) {
                    CGMStatusResponse.SessionState.SESSION_ACTIVE -> CGMSessionState.ACTIVE
                    CGMStatusResponse.SessionState.SESSION_STOPPED -> CGMSessionState.STOPPED
                    CGMStatusResponse.SessionState.SESSION_START_PENDING -> CGMSessionState.STARTING
                    CGMStatusResponse.SessionState.SESSION_STOP_PENDING -> CGMSessionState.STOPPING
                    else -> null
                }
                dataStore.cgmSessionExpireRelative.value = when (message.sessionState) {
                    CGMStatusResponse.SessionState.SESSION_ACTIVE -> shortTimeAgo(
                            pumpTimeToLocalTz(message.sensorStartedTimestampInstant)
                                .plus(10, ChronoUnit.DAYS),
                        suffix = "left")
                    else -> ""
                }
                dataStore.cgmSessionExpireExact.value = when (message.sessionState) {
                    CGMStatusResponse.SessionState.SESSION_ACTIVE -> shortTime(
                        pumpTimeToLocalTz(message.sensorStartedTimestampInstant)
                            .plus(10, ChronoUnit.DAYS))
                    else -> ""
                }
                dataStore.cgmTransmitterStatus.value = when (message.transmitterBatteryStatus) {
                    CGMStatusResponse.TransmitterBatteryStatus.ERROR -> "Error"
                    CGMStatusResponse.TransmitterBatteryStatus.EXPIRED -> "Expired"
                    CGMStatusResponse.TransmitterBatteryStatus.OK -> "OK"
                    CGMStatusResponse.TransmitterBatteryStatus.OUT_OF_RANGE -> "OOR"
                    else -> ""
                }
            }
            is CurrentEGVGuiDataResponse -> {
                dataStore.cgmReading.value = message.cgmReading
                dataStore.cgmDelta.value = message.trendRate
                // Hora de la lectura (no depende del valor: dos lecturas iguales seguidas cuentan como nuevas)
                if (message.bgReadingTimestampSeconds.toLong() > 0L) {
                    dataStore.cgmReadingTimeSeconds.value = pumpTimeToLocalTz(
                        com.jwoglom.pumpx2.pump.messages.helpers.Dates.fromJan12008EpochSecondsToDate(
                            message.bgReadingTimestampSeconds.toLong()
                        )
                    ).epochSecond
                }
            }
            is GetSavedG7PairingCodeResponse -> {
                dataStore.savedG7PairingCode.value = message.pairingCode
            }
            is BolusCalcDataSnapshotResponse -> {
                if (!cached) {
                    dataStore.bolusCalcDataSnapshot.value = message
                }
            }
            is LastBGResponse -> {
                dataStore.bolusCalcLastBG.value = message
            }
            is PumpGlobalsResponse -> {
                dataStore.pumpGlobalsResponse.value = message
            }
            is GlobalMaxBolusSettingsResponse -> {
                dataStore.maxBolusAmount.value = message.maxBolus
                dataStore.globalMaxBolusSettingsResponse.value = message
            }
            is HistoryLogStatusResponse -> {
                dataStore.historyLogStatus.value = message
            }
            is BolusPermissionResponse -> {
                dataStore.bolusPermissionResponse.value = message
                PumpStateSupplier.inProgressBolusId = Supplier { message.bolusId }
            }
            is RemoteCarbEntryResponse -> {
                dataStore.bolusCarbEntryResponse.value = message
            }
            is InitiateBolusResponse -> {
                dataStore.bolusInitiateResponse.value = message
                runOnUiThread { bolusConfirmDialog?.dismiss() }
            }
            is CancelBolusResponse -> {
                if (dataStore.bolusCancelResponse.value == null || message.wasCancelled()) {
                    dataStore.bolusCancelResponse.value = message
                    PumpStateSupplier.inProgressBolusId = Supplier { null }
                } else {
                    Timber.w("skipping population of bolusCancelResponse: $message because a successful cancellation already existed in the state: ${dataStore.bolusCancelResponse.value}");
                }
            }
            is CurrentBolusStatusResponse -> {
                dataStore.bolusCurrentResponse.value = message
            }
            is TimeSinceResetResponse -> {
                dataStore.timeSinceResetResponse.value = message
            }
            is LoadStatusResponse -> {
                dataStore.loadStatusResponse.value = message
            }

            is EnterChangeCartridgeModeStateStreamResponse -> {
                dataStore.enterChangeCartridgeState.value = message
            }
            is DetectingCartridgeStateStreamResponse -> {
                dataStore.detectingCartridgeState.value = message
            }
            is FillTubingStateStreamResponse -> {
                dataStore.fillTubingState.value = message
            }
            is ExitFillTubingModeStateStreamResponse -> {
                dataStore.exitFillTubingState.value = message
            }
            is FillCannulaStateStreamResponse -> {
                dataStore.fillCannulaState.value = message
            }
            is PumpingStateStreamResponse -> {
                dataStore.pumpingState.value = message
            }
            is EnterChangeCartridgeModeResponse -> {
                if (!message.isStatusOK) {
                    unsuccessfulAlert(message.messageName())
                } else {
                    dataStore.inChangeCartridgeMode.value = true
                }
            }
            is ExitChangeCartridgeModeResponse -> {
                if (message.status != 0) {
                    unsuccessfulAlert(message.messageName())
                } else {
                    dataStore.inChangeCartridgeMode.value = false
                }
            }
            is EnterFillTubingModeResponse -> {
                if (!message.isStatusOK) {
                    unsuccessfulAlert(message.messageName())
                } else {
                    dataStore.inFillTubingMode.value = true
                }
            }
            is ExitFillTubingModeResponse -> {
                if (!message.isStatusOK) {
                    unsuccessfulAlert(message.messageName())
                } else {
                    dataStore.inFillTubingMode.value = false
                }
            }

        }
    }

    private fun unsuccessfulAlert(req: String) {
        AlertDialog.Builder(this@MainActivity)
            .setTitle("Failed Pump Request")
            .setMessage("$req was not successful. The pump returned an error fulfilling the request.")
            .setPositiveButton("OK", null)
            .show()
    }

    /**
     * BT permissions
     */

    private fun startBTPermissionsCheck() {
        if (btPermissionsRequestInFlight) {
            Timber.i("startBTPermissionsCheck skipped because a Bluetooth permission request is already in flight")
            return
        }

        val missingPermissions = getMissingPermissions(getRequiredPermissions())
        if (missingPermissions.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                btPermissionsRequestInFlight = true
                requestPermissions(missingPermissions, REQUEST_BT_PERMISSIONS)
            }
            return
        }

        if (getBluetoothManager().getAdapter() != null) {
            if (!isBluetoothEnabled()) {
                val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                if (ActivityCompat.checkSelfPermission(
                        this,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    return
                }
                val REQUEST_ENABLE_BT = 1
                startActivityForResult(
                    enableBtIntent,
                    REQUEST_ENABLE_BT
                )
            } else {
                checkPermissions()
            }
        } else {
            Timber.e("This device has no Bluetooth hardware")
        }
    }

    private fun getBluetoothManager(): BluetoothManager {
        return Objects.requireNonNull(
            getSystemService(BLUETOOTH_SERVICE) as BluetoothManager,
            "cannot get BluetoothManager"
        )
    }

    private fun isBluetoothEnabled(): Boolean {
        val bluetoothAdapter = getBluetoothManager().adapter ?: return false
        return bluetoothAdapter.isEnabled
    }

    private fun checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val missingPermissions = getMissingPermissions(getRequiredPermissions())
            if (missingPermissions.size > 0) {
                val ACCESS_LOCATION_REQUEST = 2
                requestPermissions(
                    missingPermissions,
                    ACCESS_LOCATION_REQUEST
                )
            } else {
                permissionsGranted()
            }
        }
    }

    private fun getMissingPermissions(requiredPermissions: Array<String>): Array<String> {
        val missingPermissions: MutableList<String> = ArrayList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            for (requiredPermission in requiredPermissions) {
                if (applicationContext.checkSelfPermission(requiredPermission) != PackageManager.PERMISSION_GRANTED) {
                    missingPermissions.add(requiredPermission)
                }
            }
        }
        return missingPermissions.toTypedArray()
    }

    private fun getRequiredPermissions(): Array<String> =
        BluetoothPermissions.required(Build.VERSION.SDK_INT, applicationInfo.targetSdkVersion)

    private fun permissionsGranted() {
        // Check if Location services are on because they are required to make scanning work for SDK < 31
        val targetSdkVersion = applicationInfo.targetSdkVersion
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && targetSdkVersion < Build.VERSION_CODES.S) {
            if (checkLocationServices()) {
                startCommServiceWithPreconditions()
            }
        } else {
            startCommServiceWithPreconditions()
        }
    }

    private fun areLocationServicesEnabled(): Boolean {
        val locationManager =
            applicationContext.getSystemService(LOCATION_SERVICE) as LocationManager
        if (locationManager == null) {
            Timber.e("could not get location manager")
            return false
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val isNetworkEnabled =
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            isGpsEnabled || isNetworkEnabled
        }
    }

    private fun checkLocationServices(): Boolean {
        return if (!areLocationServicesEnabled()) {
            AlertDialog.Builder(this)
                .setTitle("Location services are not enabled")
                .setMessage("Scanning for Bluetooth peripherals requires locations services to be enabled.") // Want to enable?
                .setPositiveButton(
                    "Enable"
                ) { dialogInterface, i ->
                    dialogInterface.cancel()
                    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
                .setNegativeButton(
                    "Cancel"
                ) { dialog, which -> // if this button is clicked, just close
                    // the dialog box and do nothing
                    dialog.cancel()
                }
                .create()
                .show()
            false
        } else {
            true
        }
    }

    @Deprecated("This method has been deprecated in favor of using the Activity Result API\n      which brings increased type safety via an {@link ActivityResultContract} and the prebuilt\n      contracts for common intents available in\n      {@link androidx.activity.result.contract.ActivityResultContracts}, provides hooks for\n      testing, and allow receiving results in separate, testable classes independent from your\n      activity. Use\n      {@link #registerForActivityResult(ActivityResultContract, ActivityResultCallback)} passing\n      in a {@link RequestMultiplePermissions} object for the {@link ActivityResultContract} and\n      handling the result in the {@link ActivityResultCallback#onActivityResult(Object) callback}.")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode != REQUEST_BT_PERMISSIONS) {
            Timber.i("Ignoring onRequestPermissionsResult for unrelated requestCode=$requestCode")
            return
        }

        btPermissionsRequestInFlight = false

        // Check if all permission were granted
        var allGranted = true
        for (result in grantResults) {
            if (result != PackageManager.PERMISSION_GRANTED) {
                allGranted = false
                break
            }
        }
        if (allGranted) {
            permissionsGranted()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Permissions required for Bluetooth scanning")
                .setMessage("This app requires Nearby Devices and Location permissions to scan for Bluetooth devices. Please grant all requested permissions.")
                .setPositiveButton(
                    "Retry"
                ) { dialogInterface, i ->
                    dialogInterface.cancel()
                    checkPermissions()
                }
                .create()
                .show()
        }
    }

    /**
     * Notification permission
     */
    private var requestNotificationCallback: (Boolean) -> Unit = {}
    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        notificationPermissionRequestInFlight = false
        val callback = requestNotificationCallback
        requestNotificationCallback = {}
        callback(isGranted)
    }

    private fun launchNotificationPermissionRequest(callback: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            callback(true)
            return
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            callback(true)
            return
        }
        if (notificationPermissionRequestInFlight) {
            Timber.i("Notification permission request already in flight")
            return
        }

        notificationPermissionRequestInFlight = true
        requestNotificationCallback = callback
        requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }



    private fun openPlayStore(pkg: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")))
        }
    }

    private fun parseSheetLaunchRequest(intent: Intent?, source: String): SheetLaunchRequest? {
        if (intent == null) {
            Timber.i("parseSheetLaunchRequest[$source]: null intent")
            return null
        }

        val uri = intent.data
        val path = uri?.path?.trim('/')?.lowercase()

        val openBolus =
            intent.action == ACTION_OPEN_BOLUS ||
                intent.getBooleanExtra(EXTRA_OPEN_BOLUS, false) ||
                path == "bolus"

        val openTempRate =
            intent.action == ACTION_OPEN_TEMP_RATE ||
                intent.getBooleanExtra(EXTRA_OPEN_TEMP_RATE, false) ||
                path == "temp-rate" ||
                path == "temp_rate" ||
                path == "temprate"

        Timber.i("parseSheetLaunchRequest[%s]: action=%s uri=%s path=%s openBolus=%s openTempRate=%s",
            source, intent.action, uri, path, openBolus, openTempRate)

        if (openBolus == openTempRate) {
            Timber.i("parseSheetLaunchRequest[%s]: no unique target selected", source)
            return null
        }

        return when {
            openBolus -> {
                val prefill = parseBolusInputPrefill(intent, uri)
                val target = SheetLaunchTarget.Bolus(
                    prefill = prefill
                )
                SheetLaunchRequest(target = target).also {
                    Timber.i("Parsed bolus sheet launch request [%s] id=%s prefill=%s",
                        source, it.requestId, prefill)
                }
            }
            openTempRate -> {
                val prefill = parseTempRateInputPrefill(intent, uri)
                val target = SheetLaunchTarget.TempRate(
                    prefill = prefill
                )
                SheetLaunchRequest(target = target).also {
                    Timber.i("Parsed temp rate sheet launch request [%s] id=%s prefill=%s",
                        source, it.requestId, prefill)
                }
            }
            else -> null
        }
    }

    private fun logIncomingIntent(source: String, intent: Intent?) {
        if (intent == null) {
            Timber.i("Incoming intent [%s]: null", source)
            return
        }
        val extras = intent.extras
        val extrasSummary = if (extras == null) {
            "none"
        } else {
            extras.keySet().joinToString(prefix = "{", postfix = "}") { key ->
                "$key=${extras.get(key)}"
            }
        }

        Timber.i(
            "Incoming intent [%s]: action=%s data=%s scheme=%s host=%s path=%s query=%s extras=%s",
            source,
            intent.action,
            intent.dataString,
            intent.data?.scheme,
            intent.data?.host,
            intent.data?.path,
            intent.data?.query,
            extrasSummary
        )
    }

    private fun parseBolusInputPrefill(intent: Intent, uri: Uri?): BolusInputPrefill? {
        val unitsRawValue = sanitizeDecimalValue(readLaunchValue(intent, uri, EXTRA_BOLUS_UNITS))
        val carbsRawValue = sanitizeIntegerValue(readLaunchValue(intent, uri, EXTRA_BOLUS_CARBS))
        val glucoseRawValue = sanitizeIntegerValue(readLaunchValue(intent, uri, EXTRA_BOLUS_BG))

        if (unitsRawValue == null && carbsRawValue == null && glucoseRawValue == null) {
            return null
        }
        return BolusInputPrefill(
            unitsRawValue = unitsRawValue,
            carbsRawValue = carbsRawValue,
            glucoseRawValue = glucoseRawValue
        )
    }

    private fun parseTempRateInputPrefill(intent: Intent, uri: Uri?): TempRateInputPrefill? {
        val percentRawValue = sanitizeIntegerValue(readLaunchValue(intent, uri, EXTRA_TEMP_RATE_PERCENT))
        val hoursRawValue = sanitizeIntegerValue(readLaunchValue(intent, uri, EXTRA_TEMP_RATE_HOURS))
        val minutesRawValue = sanitizeIntegerValue(readLaunchValue(intent, uri, EXTRA_TEMP_RATE_MINUTES))

        if (percentRawValue == null && hoursRawValue == null && minutesRawValue == null) {
            return null
        }
        return TempRateInputPrefill(
            percentRawValue = percentRawValue,
            hoursRawValue = hoursRawValue,
            minutesRawValue = minutesRawValue
        )
    }

    private fun readLaunchValue(intent: Intent, uri: Uri?, key: String): String? {
        val fromExtras = intent.extras?.get(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        if (fromExtras != null) {
            return fromExtras
        }
        return uri?.getQueryParameter(key)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun sanitizeIntegerValue(raw: String?): String? {
        val filtered = raw?.filter { it.isDigit() } ?: return null
        if (filtered.isEmpty()) {
            return null
        }
        return filtered.trimStart('0').ifEmpty { "0" }
    }

    private fun sanitizeDecimalValue(raw: String?): String? {
        if (raw == null) {
            return null
        }

        var filtered = raw.filter { it.isDigit() || it == '.' }
        if (filtered.isEmpty()) {
            return null
        }

        val firstDot = filtered.indexOf('.')
        if (firstDot >= 0) {
            val integral = filtered.substring(0, firstDot + 1)
            val fractional = filtered.substring(firstDot + 1).replace(".", "")
            filtered = integral + fractional
            if (filtered.length - firstDot > 3) {
                filtered = filtered.substring(0, firstDot + 3)
            }
        }

        if (filtered == ".") {
            return null
        }

        val parsed = filtered.toDoubleOrNull() ?: return null
        if (parsed < 0) {
            return null
        }
        return filtered
    }

    private fun determineStartDestination(): String {
        val prefs = Prefs(applicationContext)
        return when {
            !prefs.tosAccepted() -> Screen.FirstLaunch.route
            // In CLIENT mode the watch handles pump pairing — the phone has no
            // pump-finder service running, so PumpSetup would wait forever.
            prefs.deviceRole() == DeviceRole.CLIENT ->
                if (!prefs.appSetupComplete()) Screen.AppSetup.route
                else Screen.Landing.route
            !prefs.pumpSetupComplete() -> Screen.PumpSetup.route
            !prefs.appSetupComplete() -> Screen.AppSetup.route
            else -> Screen.Landing.route
        }
    }
}
