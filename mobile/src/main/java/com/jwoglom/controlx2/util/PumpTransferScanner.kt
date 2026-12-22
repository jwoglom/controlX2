package com.jwoglom.controlx2.util

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import timber.log.Timber

/**
 * Opens the Google Play services code scanner for a pump transfer QR code.
 * The scanner UI runs in Play services, so ControlX2 needs no camera
 * permission. [onScanned] receives the raw QR text; cancelling calls neither
 * callback.
 */
fun scanPumpTransferCode(
    context: Context,
    onScanned: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
        .build()
    GmsBarcodeScanning.getClient(context, options)
        .startScan()
        .addOnSuccessListener { barcode ->
            val raw = barcode.rawValue
            if (raw.isNullOrBlank()) {
                onError("The QR code was empty. Try scanning again.")
            } else {
                onScanned(raw)
            }
        }
        .addOnFailureListener { e ->
            Timber.w(e, "scanPumpTransferCode: scanner failed")
            onError("Couldn't open the QR code scanner: ${e.message ?: e.javaClass.simpleName}")
        }
}
