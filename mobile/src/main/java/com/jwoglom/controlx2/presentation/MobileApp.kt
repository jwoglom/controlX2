@file:OptIn(ExperimentalMaterialApi::class, ExperimentalMaterialApi::class)

package com.jwoglom.controlx2.presentation

import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.jwoglom.controlx2.db.historylog.HistoryLogViewModel
import com.jwoglom.pumpx2.pump.messages.Message
import com.jwoglom.pumpx2.pump.messages.calculator.BolusCalcUnits
import com.jwoglom.pumpx2.pump.messages.calculator.BolusParameters
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.BolusCalcDataSnapshotResponse
import com.jwoglom.pumpx2.pump.messages.response.currentStatus.TimeSinceResetResponse
import com.jwoglom.controlx2.presentation.navigation.Screen
import com.jwoglom.controlx2.presentation.navigation.SheetLaunchRequest
import com.jwoglom.controlx2.presentation.screens.AppSetup
import com.jwoglom.controlx2.presentation.screens.FirstLaunch
import com.jwoglom.controlx2.presentation.screens.Landing
import com.jwoglom.controlx2.presentation.screens.PumpSetup
import com.jwoglom.controlx2.presentation.screens.PumpTransfer
import com.jwoglom.controlx2.presentation.screens.sections.FeatureFlags
import androidx.compose.material3.Scaffold
import com.jwoglom.controlx2.presentation.theme.ControlX2Theme
import com.jwoglom.controlx2.shared.util.SendType

@Composable
fun MobileApp(
    navController: NavHostController = rememberNavController(),
    startDestination: String = Screen.FirstLaunch.route,
    sendMessage: (String, ByteArray) -> Unit,
    sendPumpCommands: (SendType, List<Message>) -> Unit,
    sendServiceBolusRequest: (Int, BolusParameters, BolusCalcUnits, BolusCalcDataSnapshotResponse, TimeSinceResetResponse) -> Unit,
    sendServiceBolusCancel: () -> Unit,
    historyLogViewModel: HistoryLogViewModel? = null,
    sheetLaunchRequest: SheetLaunchRequest? = null,
    onSheetLaunchHandled: (Long) -> Unit = {},
) {
    ControlX2Theme {
        NavHost(
            navController = navController,
            startDestination = startDestination,
        ) {
            composable(Screen.FirstLaunch.route) {
                FirstLaunch(
                    navController = navController,
                    sendMessage = sendMessage,
                )
            }

            composable(Screen.PumpSetup.route) {
                PumpSetup(
                    navController = navController,
                    sendMessage = sendMessage,
                )
            }

            composable(Screen.AppSetup.route) {
                AppSetup(
                    navController = navController,
                    sendMessage = sendMessage,
                )
            }

            composable(Screen.Landing.route) {
                Landing(
                    navController = navController,
                    sendMessage = sendMessage,
                    sendPumpCommands = sendPumpCommands,
                    sendServiceBolusRequest = sendServiceBolusRequest,
                    sendServiceBolusCancel = sendServiceBolusCancel,
                    historyLogViewModel = historyLogViewModel,
                    sheetLaunchRequest = sheetLaunchRequest,
                    onSheetLaunchHandled = onSheetLaunchHandled,
                )
            }

            composable(Screen.PumpTransfer.route) {
                PumpTransfer(
                    navController = navController,
                )
            }

            // Standalone copy of the Debug > Feature Flags section, reachable from the
            // setup flow before Landing (and its Debug menu) exists.
            composable(Screen.FeatureFlags.route) {
                Scaffold { innerPadding ->
                    FeatureFlags(
                        innerPadding = innerPadding,
                        navController = navController,
                        navigateBack = { navController.popBackStack() },
                    )
                }
            }
        }

    }
}

@Preview(showBackground = true)
@Composable
fun DefaultPreview() {
    MobileApp(
        startDestination = Screen.FirstLaunch.route,
        sendMessage = {_, _ -> },
        sendPumpCommands = {_, _ -> },
        sendServiceBolusRequest = {_, _, _, _, _ -> },
        sendServiceBolusCancel = {},
        onSheetLaunchHandled = {},
    )
}
