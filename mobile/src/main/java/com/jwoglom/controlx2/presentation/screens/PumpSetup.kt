@file:OptIn(ExperimentalMaterial3Api::class)

package com.jwoglom.controlx2.presentation.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.navigation.NavHostController
import com.jwoglom.pumpx2.pump.PumpState
import com.jwoglom.pumpx2.pump.messages.builders.PumpChallengeRequestBuilder
import com.jwoglom.controlx2.LocalDataStore
import com.jwoglom.controlx2.Prefs
import com.jwoglom.controlx2.presentation.components.DialogScreen
import com.jwoglom.controlx2.presentation.components.HeaderLine
import com.jwoglom.controlx2.presentation.components.Line
import com.jwoglom.controlx2.presentation.components.PumpSetupStageDescription
import com.jwoglom.controlx2.presentation.components.PumpSetupStageProgress
import com.jwoglom.controlx2.presentation.components.ServiceDisabledMessage
import com.jwoglom.controlx2.presentation.components.input.LongPairingCodeInput
import com.jwoglom.controlx2.presentation.components.input.ShortPairingCodeInput
import com.jwoglom.controlx2.presentation.navigation.Screen
import com.jwoglom.controlx2.presentation.theme.ControlX2Theme
import com.jwoglom.controlx2.shared.util.determinePumpModel
import com.jwoglom.controlx2.shared.FeatureFlag
import com.jwoglom.controlx2.shared.util.triggerAppReload
import com.jwoglom.controlx2.util.PumpTransferCodec
import com.jwoglom.controlx2.util.PumpTransferMode
import com.jwoglom.controlx2.util.PumpTransferPayload
import com.jwoglom.controlx2.util.applyPumpTransfer
import com.jwoglom.controlx2.util.isMobiModelName
import com.jwoglom.controlx2.util.scanPumpTransferCode
import com.jwoglom.pumpx2.pump.messages.models.KnownDeviceModel
import com.jwoglom.pumpx2.pump.messages.models.PairingCodeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.jwoglom.controlx2.shared.MessagePaths
import timber.log.Timber

@Composable
fun PumpSetup(
    navController: NavHostController? = null,
    sendMessage: (String, ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val ds = LocalDataStore.current
    val coroutineScope = rememberCoroutineScope()
    val clipboardManager: ClipboardManager = LocalClipboardManager.current

    val setupStage = ds.pumpSetupStage.observeAsState()

    var pairingCodeText by remember { mutableStateOf(when (PumpState.getPairingCode(context)) {
        null -> ""
        else -> PumpState.getPairingCode(context)
    }) }

    var showAdvancedPairingSettings by remember { mutableStateOf(false) }
    var showSetupOptionsMenu by remember { mutableStateOf(false) }
    var pendingTransfer by remember { mutableStateOf<PumpTransferPayload?>(null) }
    var pumpStateStatus by remember { mutableStateOf<String?>(null) }
    var pumpStateJson by remember { mutableStateOf(PumpState.exportState(context)) }

    fun resetPumpFinder(context: Context) {
        Prefs(context).setPumpSetupComplete(false)
        Prefs(context).setPumpFinderPumpMac("")
        Prefs(context).setPumpFinderPairingCodeType("")
        Prefs(context).setPumpFinderServiceEnabled(true)
        PumpState.setPairingCode(context, "")
        PumpState.setJpakeDerivedSecret(context, "")
        PumpState.setJpakeServerNonce(context, "")
        PumpState.setSavedBluetoothMAC(context, "")
        coroutineScope.launch {
            delay(500)
            sendMessage(
                MessagePaths.TO_SERVER_APP_RELOAD,
                "".toByteArray()
            )
            delay(500)
            navController?.navigate(Screen.PumpSetup.route)
        }
    }
    DialogScreen(
        "Pump Setup",
        actionContent = {
            Box {
                IconButton(onClick = {
                    showSetupOptionsMenu = true
                }) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = "Setup options",
                    )
                }
                DropdownMenu(
                    expanded = showSetupOptionsMenu,
                    onDismissRequest = { showSetupOptionsMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Advanced pairing") },
                        onClick = {
                            showSetupOptionsMenu = false
                            showAdvancedPairingSettings = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Feature Flags") },
                        onClick = {
                            showSetupOptionsMenu = false
                            navController?.navigate(Screen.FeatureFlags.route)
                        },
                    )
                }
            }
        },
        buttonContent = {
            when (setupStage.value) {
                PumpSetupStage.PERMISSIONS_NOT_GRANTED -> {
                    Button(
                        onClick = {
                            sendMessage(MessagePaths.TO_SERVER_START_PUMP_FINDER, "skip_notif_permission".toByteArray())
                        }
                    ) {
                        Text("Continue Without Permission")
                    }
                }
                else -> {
                    val resettableStages = setOf(
                        PumpSetupStage.PUMP_FINDER_SEARCHING_FOR_PUMPS,
                        PumpSetupStage.PUMP_FINDER_MOBI_PICK_UP_AND_TAP,
                        PumpSetupStage.PUMP_FINDER_MOBI_PLACE_ON_CHARGING_PAD,
                        PumpSetupStage.PUMP_FINDER_MOBI_ENTER_PAIRING_CODE,
                        PumpSetupStage.WAITING_PUMPX2_INIT,
                        PumpSetupStage.PUMPX2_SEARCHING_FOR_PUMP,
                        PumpSetupStage.PUMPX2_PUMP_DISCOVERED,
                        PumpSetupStage.PUMPX2_INITIAL_PUMP_CONNECTION,
                        PumpSetupStage.PUMPX2_INVALID_PAIRING_CODE,
                        PumpSetupStage.PUMPX2_PUMP_MODEL_METADATA,
                        PumpSetupStage.PUMPX2_SENDING_PAIRING_CODE,
                        PumpSetupStage.WAITING_PUMP_FINDER_CLEANUP
                    )
                    Button(
                        onClick = {
                            when (ds.pumpSetupStage.value) {
                                PumpSetupStage.WAITING_PUMP_FINDER_INIT -> {
                                    if (navController?.popBackStack() == false) {
                                        navController.navigate(Screen.FirstLaunch.route)
                                    }
                                    Prefs(context).setPumpSetupComplete(false)
                                }
                                else -> {
                                    if (ds.pumpSetupStage.value in resettableStages) {
                                        resetPumpFinder(context)
                                    } else {
                                        ds.pumpSetupStage.value = setupStage.value?.previousStage()
                                    }
                                }
                            }
                        }
                    ) {
                        if (ds.pumpSetupStage.value in resettableStages) {
                            Text("Reset")
                        } else {
                            Text("Back")
                        }
                    }
                }
            }
            when (setupStage.value) {
                PumpSetupStage.PERMISSIONS_NOT_GRANTED -> {
                    Button(
                        onClick = {
                            sendMessage(MessagePaths.TO_SERVER_START_PUMP_FINDER, "".toByteArray())
                        }
                    ) {
                        Text("Retry")
                    }
                }
                PumpSetupStage.PUMP_FINDER_TSLIM_ENTER_PAIRING_CODE,
                PumpSetupStage.PUMP_FINDER_MOBI_ENTER_PAIRING_CODE,
                PumpSetupStage.PUMPX2_WAITING_FOR_PAIRING_CODE -> {
                    Button(
                        onClick = {
                            try {
                                Timber.i("enterPairingCode: $pairingCodeText ${ds.setupPairingCodeType.value} (${PumpState.getPairingCode(context)})")
                                val code = PumpChallengeRequestBuilder.processPairingCode(pairingCodeText, ds.setupPairingCodeType.value)
                                if (setupStage.value != PumpSetupStage.PUMPX2_WAITING_FOR_PAIRING_CODE) {
                                    ds.pumpSetupStage.value = setupStage.value!!.nextStage(PumpSetupStage.WAITING_PUMP_FINDER_CLEANUP)
                                }
                                sendMessage(MessagePaths.TO_SERVER_SET_PAIRING_CODE, code.toByteArray())
                            } catch (e: Exception) {
                                Timber.w("pairingCodeInput: $e")
                                Toast.makeText(context, e.toString().replaceBefore("$", "").substring(1), Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Pair")
                    }
                }
                PumpSetupStage.PUMPX2_INVALID_PAIRING_CODE -> {
                    Button(
                        onClick = {
                            sendMessage(MessagePaths.TO_SERVER_RESTART_PUMP_FINDER, "".toByteArray())
                        }
                    ) {
                        Text("Retry")
                    }
                }
                PumpSetupStage.PUMPX2_PUMP_CONNECTED -> {
                    Button(
                        onClick = {
                            navController?.navigate(Screen.AppSetup.route)
                            Prefs(context).setPumpSetupComplete(true)
                        }
                    ) {
                        Text("Next")
                    }
                }
                else -> {
                    /*
                    Button(
                        onClick = {
                            ds.setupStage.value = SetupStage.values()[setupStage.value!!.ordinal + 1]
                        }
                    ) {
                        Text("Advance for testing")
                    }
                    */
                }
            }
        }
    ) {
        item {
            ServiceDisabledMessage(sendMessage = sendMessage)
        }
        // Receiving end of a phone-to-phone transfer (see PumpTransfer.kt), behind
        // the same BTHostSwitch flag as the sending side; it can be turned on from
        // the setup options menu. Only offered before a pump is chosen; once the
        // finder hands off to a connection, this phone already has a pump to talk
        // to. The check sits outside item {} so a hidden row doesn't leave an empty
        // spaced slot.
        val transferStages = setOf(
            PumpSetupStage.WAITING_PUMP_FINDER_INIT,
            PumpSetupStage.PUMP_FINDER_SEARCHING_FOR_PUMPS,
            PumpSetupStage.PUMP_FINDER_SELECT_PUMP,
        )
        if (FeatureFlag.enabled(context, FeatureFlag.BTHostSwitch) &&
            setupStage.value in transferStages &&
            Prefs(context).pumpFinderServiceEnabled()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Line("Moving from another phone?", modifier = Modifier.weight(1f))
                    Button(onClick = {
                        scanPumpTransferCode(
                            context = context,
                            onScanned = { text ->
                                when (val result = PumpTransferCodec.decode(text, System.currentTimeMillis())) {
                                    is PumpTransferCodec.DecodeResult.Ok -> pendingTransfer = result.payload
                                    is PumpTransferCodec.DecodeResult.Error ->
                                        Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                                }
                            },
                            onError = { message ->
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            },
                        )
                    }) {
                        Text("Scan transfer code")
                    }
                }
            }
        }
        item {

            if (showAdvancedPairingSettings) {
                Popup(
                    onDismissRequest = { showAdvancedPairingSettings = false }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentSize(Alignment.TopStart)
                            .background(Color.DarkGray.copy(alpha = 0.7f))
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            item {
                                Spacer(Modifier.height(64.dp))
                            }

                            item {
                                HeaderLine("Advanced Pairing")
                            }

                            if (pumpStateStatus != null) {
                                item {
                                    Line("${pumpStateStatus}")
                                }
                            }

                            item {
                                TextField(
                                    value = pumpStateJson,
                                    label = { Text("PumpState") },
                                    onValueChange = {v -> pumpStateJson = v},
                                    modifier = Modifier.fillMaxWidth().height(200.dp).background(Color.White)
                                )
                            }

                            item {
                                LazyRow {
                                    item {
                                        Button(onClick = {
                                            clipboardManager.getText()?.text?.let {
                                                pumpStateJson = it
                                            }
                                        }) {
                                            Text("Read from clipboard")
                                        }
                                    }
                                    item {
                                        Spacer(Modifier.width(16.dp))
                                    }
                                    item {
                                        Button(onClick = {
                                            try {
                                                PumpState.importState(context, pumpStateJson)
                                                pumpStateStatus =
                                                    "Success, application will reload with new state momentarily..."
                                                coroutineScope.launch {
                                                    delay(1000)
                                                    triggerAppReload(context)
                                                }

                                            } catch (e: Exception) {
                                                pumpStateStatus = "Error importing state: ${e}"
                                            }
                                        }) {
                                            Text("Apply")
                                        }
                                    }
                                    item {
                                        Spacer(Modifier.width(16.dp))
                                    }
                                    item {
                                        Button(onClick = {
                                            showAdvancedPairingSettings = false
                                        }) {
                                            Text("Cancel")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

        }
        item {
            PumpSetupStageProgress(initialSetup = true)
        }
        item {
            val setupDeviceName = ds.setupDeviceName.observeAsState()
            val setupPairingCodeType = ds.setupPairingCodeType.observeAsState()
            PumpSetupStageDescription(
                initialSetup = true,
                sendMessage = sendMessage,
                pairingCodeStage = {
                    if (setupStage.value == PumpSetupStage.PUMPX2_INVALID_PAIRING_CODE) {
                        LaunchedEffect(Unit) {
                            pairingCodeText = ""
                            PumpState.setPairingCode(context, "")
                        }
                        Line(buildAnnotatedString {
                            withStyle(style = SpanStyle(color = Color.Red, fontWeight = FontWeight.Bold)) {
                                append("The pairing code was invalid. ")
                            }
                            append("The code was either entered incorrectly or timed out.")
                        })
                        Line(buildAnnotatedString {
                            withStyle(
                                style = SpanStyle(
                                    fontWeight = FontWeight.Bold
                                )
                            ) {
                                append("For t:slim X2: ")
                            }
                            append("Make sure the 'Pair Device' dialog is open on your pump.")
                        })
                    } else {
                        Line("Connecting to '${setupDeviceName.value}'")
                    }
                    Spacer(Modifier.height(16.dp))
                    when (ds.setupDeviceName.value?.let { determinePumpModel(it) }) {
                        KnownDeviceModel.TSLIM_X2 -> {
                            Line(buildAnnotatedString {
                                withStyle(
                                    style = SpanStyle(
                                        fontWeight = FontWeight.Bold
                                    )
                                ) {
                                    append("For t:slim X2: ")
                                }

                                append("Please enter the pairing code displayed at:")
                            })
                            Line("Bluetooth Settings > Pair Device", bold = true)
                        }
                        KnownDeviceModel.MOBI -> {
                            Line(buildAnnotatedString {
                                withStyle(
                                    style = SpanStyle(
                                        fontWeight = FontWeight.Bold
                                    )
                                ) {
                                    append("For Mobi: ")
                                }
                                append("Enter the pairing PIN located adjacent to the cartridge area.")
                            })
                        }
                        else -> {}
                    }

                    Spacer(Modifier.height(32.dp))


                    when (setupPairingCodeType.value) {
                        PairingCodeType.LONG_16CHAR -> {
                            LongPairingCodeInput(
                                value = pairingCodeText,
                                onValueChange = {
                                    pairingCodeText = it
                                    Timber.i("newPairingCode(LONG_16CHAR): $it")
                                }
                            )
                        }
                        PairingCodeType.SHORT_6CHAR -> {
                            ShortPairingCodeInput(
                                value = pairingCodeText,
                                onValueChange = {
                                    pairingCodeText = it
                                    Timber.i("newPairingCode(SHORT_6CHAR): $it")
                                },
                                onClearSavedPin = {
                                    pairingCodeText = ""
                                    PumpState.setPairingCode(context, "")
                                }
                            )
                        }
                        null -> {}
                    }
                }
            )
        }
    }

    pendingTransfer?.let { transfer ->
        val model = transfer.pumpModelName
        val isX2 = model?.contains("X2", ignoreCase = true) == true
        val (title, instruction) = when {
            // A Mobi only accepts a phone it isn't bonded with while in pairing mode, so a
            // session continued on a new phone still needs the pairing-mode gesture.
            transfer.mode == PumpTransferMode.CONTINUE && isMobiModelName(model) ->
                "Continue pump session?" to "Restarts ControlX2 and guides you through putting the Mobi in pairing mode."
            transfer.mode == PumpTransferMode.CONTINUE ->
                "Continue pump session?" to "Keep the pump nearby, then tap Connect."
            isMobiModelName(model) ->
                "Pair with Tandem Mobi?" to "Restarts ControlX2 and guides you through putting the Mobi in pairing mode."
            isX2 ->
                "Pair with t:slim X2?" to "Open Bluetooth Settings > Pair Device on the pump, then tap Connect and enter the code it shows."
            else ->
                "Pair with pump?" to "Put the pump in pairing mode, then tap Connect."
        }
        AlertDialog(
            onDismissRequest = { pendingTransfer = null },
            title = { Text(title) },
            text = { Text(instruction) },
            confirmButton = {
                TextButton(onClick = {
                    pendingTransfer = null
                    val appContext = context.applicationContext
                    applyPumpTransfer(appContext, transfer)
                    coroutineScope.launch(Dispatchers.IO) {
                        triggerAppReload(appContext)
                    }
                }) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTransfer = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

enum class PumpSetupStage(val step: Int, val description: String) {
    PERMISSIONS_NOT_GRANTED(0, "Permissions not granted"),
    WAITING_PUMP_FINDER_INIT(1, "Waiting for PumpFinder init"),
    PUMP_FINDER_SEARCHING_FOR_PUMPS(1, "Searching for Tandem pumps"),
    PUMP_FINDER_SELECT_PUMP(2, "Select a pump to connect to"),

    PUMP_FINDER_TSLIM_CHOOSE_PAIRING_CODE_TYPE(3, "t:slim X2: choose pairing code type"),
    PUMP_FINDER_TSLIM_ENTER_PAIRING_CODE(4, "t:slim X2: enter pairing code"),

    PUMP_FINDER_MOBI_PLACE_ON_CHARGING_PAD(3, "Mobi: place pump on charging pad"),
    PUMP_FINDER_MOBI_PICK_UP_AND_TAP(4, "Mobi: pick up and double-tap"),
    PUMP_FINDER_MOBI_ENTER_PAIRING_CODE(5, "Mobi: enter pairing PIN"),
    WAITING_PUMP_FINDER_CLEANUP(5, "Establishing connection: Waiting for PumpFinder to clean up"),
    WAITING_PUMPX2_INIT(5, "Establishing connection: Waiting for PumpX2 init"),
    PUMPX2_SEARCHING_FOR_PUMP(5, "Establishing connection: Searching for pump"),
    PUMPX2_PUMP_DISCONNECTED(5, "Pump disconnected, reconnecting"),
    PUMPX2_PUMP_DISCOVERED(5, "Establishing connection: Pump discovered, connecting"),
    PUMPX2_PUMP_MODEL_METADATA(5, "Establishing connection: Initial pump metadata received"),
    PUMPX2_INITIAL_PUMP_CONNECTION(6, "Establishing connection: Initial connection established"),
    PUMPX2_WAITING_FOR_PAIRING_CODE(6, "Establishing connection: Waiting to send pairing code"),
    PUMPX2_SENDING_PAIRING_CODE(6, "Establishing connection: Sending pairing code"),
    PUMPX2_INVALID_PAIRING_CODE(4, "Invalid pairing code"),
    PUMPX2_PUMP_CONNECTED(7, "Pairing code accepted"),
    ;

    fun nextStage(stage: PumpSetupStage): PumpSetupStage {
        Timber.d("PumpSetupStage.nextStage(%s) from %s", stage, this)
        if (stage == PUMPX2_INVALID_PAIRING_CODE) {
            return stage
        }

        if (this == PUMPX2_SENDING_PAIRING_CODE && stage == PUMPX2_PUMP_DISCONNECTED) {
            return PUMPX2_INVALID_PAIRING_CODE
        }

        if (this == PUMPX2_INVALID_PAIRING_CODE && stage.ordinal < PUMPX2_INVALID_PAIRING_CODE.ordinal) {
            return this
        }

        if (stage == PUMPX2_PUMP_DISCONNECTED) {
            return stage
        }

        if (ordinal < stage.ordinal) {
            return stage
        }

        return this
    }

    fun previousStage(): PumpSetupStage {
        return when (this) {
            PUMP_FINDER_TSLIM_ENTER_PAIRING_CODE -> PUMP_FINDER_TSLIM_CHOOSE_PAIRING_CODE_TYPE
            PUMP_FINDER_MOBI_PLACE_ON_CHARGING_PAD -> PUMP_FINDER_SELECT_PUMP
            PUMP_FINDER_MOBI_PICK_UP_AND_TAP -> PUMP_FINDER_MOBI_PLACE_ON_CHARGING_PAD
            PUMP_FINDER_MOBI_ENTER_PAIRING_CODE -> PUMP_FINDER_MOBI_PLACE_ON_CHARGING_PAD
            else -> values().getOrElse(ordinal - 1) { this }
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun PumpSetupDefaultPreview() {
    ControlX2Theme() {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.White,
        ) {
            LocalDataStore.current.pumpSetupStage.value = PumpSetupStage.PUMPX2_WAITING_FOR_PAIRING_CODE
            PumpSetup(
                sendMessage = {_, _ -> },
            )
        }
    }
}
