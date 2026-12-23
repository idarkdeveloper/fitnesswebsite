package io.github.idarkdeveloper.mizan.data

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/*
 * Reading a barcode with the camera, using Google's code scanner: its screen belongs to Play services, so this app
 * needs no camera permission and never sees a picture, only the number.
 */

sealed class ScanResultCode {
    data class Code(val code: String) : ScanResultCode()
    object Cancelled : ScanResultCode()
    /** No Play services, or the scanner module is not there yet. */
    object Unavailable : ScanResultCode()
}

/** Tests give a fake. */
fun interface CodeScanner { fun scan(context: Context, done: (ScanResultCode) -> Unit) }

object PlayCodeScanner : CodeScanner {
    override fun scan(context: Context, done: (ScanResultCode) -> Unit) {
        try {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)   // the web app's formats
                .enableAutoZoom()
                .build()
            GmsBarcodeScanning.getClient(context, options).startScan()
                .addOnSuccessListener { done(it.rawValue?.let { code -> ScanResultCode.Code(code) } ?: ScanResultCode.Unavailable) }
                .addOnCanceledListener { done(ScanResultCode.Cancelled) }
                .addOnFailureListener { done(ScanResultCode.Unavailable) }
        } catch (e: Exception) {
            done(ScanResultCode.Unavailable)
        }
    }
}

object CameraScan { var scanner: CodeScanner = PlayCodeScanner }
