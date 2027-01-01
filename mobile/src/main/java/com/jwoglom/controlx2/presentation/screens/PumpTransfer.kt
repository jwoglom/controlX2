@file:OptIn(ExperimentalMaterial3Api::class)

package com.jwoglom.controlx2.presentation.screens

import android.app.Activity
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.jwoglom.controlx2.presentation.components.DialogScreen
import com.jwoglom.controlx2.presentation.components.Line
import com.jwoglom.controlx2.presentation.components.QrCode
import com.jwoglom.controlx2.presentation.navigation.Screen
import com.jwoglom.controlx2.shared.enums.DeviceRole
import com.jwoglom.controlx2.shared.util.triggerAppReload
import com.jwoglom.controlx2.util.PumpTransferCodec
import com.jwoglom.controlx2.util.PumpTransferMode
import com.jwoglom.controlx2.util.PumpTransferPayload
import com.jwoglom.controlx2.util.buildPumpTransferPayload
import com.jwoglom.controlx2.util.hasConnectedWatch
import com.jwoglom.controlx2.util.releasePumpForTransfer
import com.jwoglom.controlx2.util.switchDeviceRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PumpTransferStage {
    CHOOSE_DESTINATION,
    CHOOSE_METHOD,
    CONFIRM_PHONE,
    SHOW_CODE,
    RELEASING,
}

/**
 * Wizard for moving this phone's pump connection elsewhere: either to the
 * connected watch (the existing role switch) or to another phone via a QR
 * code that the receiving phone scans from Pump Setup. A phone transfer
 * either re-pairs from scratch or, experimentally, continues this phone's
 * pairing on the other phone without putting the pump into pairing mode
 * (see [PumpTransferMode]).
 */
@Composable
fun PumpTransfer(
    navController: NavHostController? = null,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(PumpTransferStage.CHOOSE_DESTINATION) }
    var mode by remember { mutableStateOf(PumpTransferMode.REPAIR) }
    var watchConnected by remember { mutableStateOf<Boolean?>(null) }
    var payload by remember { mutableStateOf<PumpTransferPayload?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showWatchConfirm by remember { mutableStateOf(false) }
    var showReleaseConfirm by remember { mutableStateOf(false) }
    val canContinueSession = remember {
        buildPumpTransferPayload(context.applicationContext, PumpTransferMode.CONTINUE) != null
    }

    LaunchedEffect(Unit) {
        watchConnected = hasConnectedWatch(context.applicationContext)
    }

    fun exit() {
        if (navController?.popBackStack() == false) {
            navController.navigate(Screen.Landing.route)
        }
    }

    fun showNewCode() {
        val built = buildPumpTransferPayload(context.applicationContext, mode)
        if (built == null) {
            Toast.makeText(context, "This phone has no saved pump pairing to transfer.", Toast.LENGTH_LONG).show()
            stage = PumpTransferStage.CHOOSE_METHOD
            return
        }
        payload = built
        nowMs = System.currentTimeMillis()
        stage = PumpTransferStage.SHOW_CODE
    }

    fun cancelCode() {
        payload = null
        stage = PumpTransferStage.CHOOSE_METHOD
    }

    BackHandler {
        when (stage) {
            PumpTransferStage.CHOOSE_DESTINATION -> exit()
            PumpTransferStage.CHOOSE_METHOD -> stage = PumpTransferStage.CHOOSE_DESTINATION
            PumpTransferStage.CONFIRM_PHONE -> stage = PumpTransferStage.CHOOSE_METHOD
            PumpTransferStage.SHOW_CODE -> cancelCode()
            PumpTransferStage.RELEASING -> {}
        }
    }

    // Keep the code out of screenshots, screen recordings and the recents
    // thumbnail while it is on screen: it grants control of the pump.
    DisposableEffect(stage) {
        val window = (context as? Activity)?.window
        if (stage == PumpTransferStage.SHOW_CODE) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    LaunchedEffect(stage) {
        while (stage == PumpTransferStage.SHOW_CODE) {
            nowMs = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val expired = payload?.let { nowMs >= it.expiresAtMs } ?: false

    DialogScreen(
        "Transfer Pump",
        buttonContent = {
            when (stage) {
                PumpTransferStage.CHOOSE_DESTINATION -> {
                    Button(onClick = { exit() }) { Text("Cancel") }
                }
                PumpTransferStage.CHOOSE_METHOD -> {
                    Button(onClick = { stage = PumpTransferStage.CHOOSE_DESTINATION }) { Text("Back") }
                }
                PumpTransferStage.CONFIRM_PHONE -> {
                    Button(onClick = { stage = PumpTransferStage.CHOOSE_METHOD }) { Text("Back") }
                    Button(onClick = { showNewCode() }) { Text("Show code") }
                }
                PumpTransferStage.SHOW_CODE -> {
                    Button(onClick = { cancelCode() }) { Text("Cancel") }
                    if (expired) {
                        Button(onClick = { showNewCode() }) { Text("Show new code") }
                    } else {
                        Button(onClick = { showReleaseConfirm = true }) { Text("Release pump") }
                    }
                }
                PumpTransferStage.RELEASING -> {}
            }
        }
    ) {
        when (stage) {
            PumpTransferStage.CHOOSE_DESTINATION -> {
                item {
                    Line("Choose where this phone's pump connection should go.")
                }
                item {
                    val watchEnabled = watchConnected == true
                    ListItem(
                        headlineContent = { Text("Watch") },
                        supportingContent = {
                            Text(
                                when (watchConnected) {
                                    null -> "Looking for a connected watch."
                                    true -> "Your connected watch takes over the pump connection."
                                    false -> "No watch is connected."
                                }
                            )
                        },
                        leadingContent = { Icon(Icons.Filled.Watch, contentDescription = null) },
                        modifier = Modifier.clickable(enabled = watchEnabled) {
                            showWatchConfirm = true
                        }
                    )
                    Divider()
                    ListItem(
                        headlineContent = { Text("Another phone") },
                        supportingContent = { Text("Show a QR code for another phone with ControlX2 to scan.") },
                        leadingContent = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
                        modifier = Modifier.clickable {
                            stage = PumpTransferStage.CHOOSE_METHOD
                        }
                    )
                }
            }

            PumpTransferStage.CHOOSE_METHOD -> {
                item {
                    Line("Choose how the other phone connects to the pump.")
                }
                item {
                    ListItem(
                        headlineContent = { Text("With re-pair") },
                        supportingContent = { Text("The other phone pairs with the pump again, and this phone forgets the pump.") },
                        leadingContent = { Icon(Icons.Filled.Sync, contentDescription = null) },
                        modifier = Modifier.clickable {
                            mode = PumpTransferMode.REPAIR
                            stage = PumpTransferStage.CONFIRM_PHONE
                        }
                    )
                    Divider()
                    ListItem(
                        headlineContent = { Text("Without re-pair") },
                        supportingContent = {
                            Text(
                                if (canContinueSession) {
                                    "Experimental. The other phone reuses this phone's pairing, so the pump doesn't pair again."
                                } else {
                                    "Unavailable because this phone has no saved pairing session."
                                }
                            )
                        },
                        leadingContent = { Icon(Icons.Filled.Science, contentDescription = null) },
                        modifier = Modifier.clickable(enabled = canContinueSession) {
                            mode = PumpTransferMode.CONTINUE
                            stage = PumpTransferStage.CONFIRM_PHONE
                        }
                    )
                }
            }

            PumpTransferStage.CONFIRM_PHONE -> {
                item {
                    Line(
                        when (mode) {
                            PumpTransferMode.CONTINUE ->
                                "Anyone who scans this code can control your pump, including insulin delivery. Show it only to a phone you trust."
                            PumpTransferMode.REPAIR ->
                                "Show this code only to a phone you trust."
                        },
                        bold = true,
                    )
                }
                item {
                    Line("On the other phone, open ControlX2 and tap Scan transfer code on the Pump Setup screen.")
                }
                item {
                    Line(
                        when (mode) {
                            PumpTransferMode.CONTINUE ->
                                "This phone keeps its pairing. If the other phone can't connect, turn this phone's service back on to take the pump back."
                            PumpTransferMode.REPAIR ->
                                "This phone forgets the pump when you release it."
                        }
                    )
                }
                item {
                    Line("The code expires after 10 minutes.")
                }
            }

            PumpTransferStage.SHOW_CODE -> {
                val current = payload
                if (current == null || expired) {
                    item {
                        Line("This code expired. Show a new code to keep going.")
                    }
                } else {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            QrCode(
                                content = PumpTransferCodec.encode(current),
                                contentDescription = "Pump transfer code",
                                modifier = Modifier
                                    .widthIn(max = 360.dp)
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                            )
                        }
                    }
                    item {
                        val remainingSec = ((current.expiresAtMs - nowMs) / 1000).coerceAtLeast(0)
                        Line(
                            "Expires in %d:%02d".format(remainingSec / 60, remainingSec % 60),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    item {
                        Line("Scan this code on the other phone, then tap Release pump so the other phone can connect.")
                    }
                }
            }

            PumpTransferStage.RELEASING -> {
                item {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                }
                item {
                    Line("Releasing the pump. ControlX2 restarts when it's done.")
                }
            }
        }
    }

    if (showWatchConfirm) {
        AlertDialog(
            onDismissRequest = { showWatchConfirm = false },
            title = { Text("Transfer to watch?") },
            text = { Text("The phone restarts as client and the watch takes over as pump-host. Place the Mobi on the charging pad to re-pair.") },
            confirmButton = {
                TextButton(onClick = {
                    showWatchConfirm = false
                    val activity = context as? Activity
                    if (activity != null) {
                        switchDeviceRole(activity, DeviceRole.CLIENT)
                    } else {
                        Toast.makeText(context, "Unable to transfer: no activity context", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Transfer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWatchConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReleaseConfirm) {
        AlertDialog(
            onDismissRequest = { showReleaseConfirm = false },
            title = { Text("Release the pump?") },
            text = {
                Text(
                    when (mode) {
                        PumpTransferMode.CONTINUE ->
                            "This phone disconnects and turns off its service so the other phone can connect."
                        PumpTransferMode.REPAIR ->
                            "This phone disconnects and forgets the pump so the other phone can connect."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showReleaseConfirm = false
                    stage = PumpTransferStage.RELEASING
                    payload = null
                    val appContext = context.applicationContext
                    val releaseMode = mode
                    coroutineScope.launch(Dispatchers.IO) {
                        releasePumpForTransfer(appContext, releaseMode)
                        triggerAppReload(appContext)
                    }
                }) {
                    Text("Release")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReleaseConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
