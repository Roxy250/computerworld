package com.computerworld.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Returns a function that opens Google's barcode scanner screen.
 * No camera permission is needed: Google's own scanner UI does the scanning.
 */
@Composable
fun rememberScanAction(
    onResult: (String) -> Unit,
    onFail: () -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnFail by rememberUpdatedState(onFail)
    return remember(context) {
        {
            val options = GmsBarcodeScannerOptions.Builder().build()
            GmsBarcodeScanning.getClient(context, options)
                .startScan()
                .addOnSuccessListener { barcode ->
                    val value = barcode.rawValue
                    if (!value.isNullOrBlank()) currentOnResult(value.trim())
                }
                .addOnFailureListener { currentOnFail() }
            Unit
        }
    }
}
