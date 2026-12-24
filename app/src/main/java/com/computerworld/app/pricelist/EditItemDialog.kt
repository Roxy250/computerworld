package com.computerworld.app.pricelist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.computerworld.app.R
import com.computerworld.app.core.ui.rememberScanAction
import com.computerworld.app.data.edit.EditError
import com.computerworld.app.data.local.ItemEntity

@Composable
fun EditItemDialog(
    item: ItemEntity,
    canEditPrice: Boolean,
    canAssignBarcode: Boolean,
    ui: EditUi,
    onSave: (priceText: String?, barcode: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var priceText by remember(item.id) { mutableStateOf(plainRupees(item.pricePaise)) }
    var barcodeText by remember(item.id) { mutableStateOf(item.barcode) }
    val scan = rememberScanAction(
        onResult = { barcodeText = it },
        onFail = { }
    )

    AlertDialog(
        onDismissRequest = { if (!ui.saving) onDismiss() },
        title = { Text(stringResource(R.string.edit_title)) },
        text = {
            Column {
                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (item.details.isNotBlank()) {
                    Text(
                        item.details,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (canEditPrice) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text(stringResource(R.string.edit_price_label)) },
                        singleLine = true,
                        enabled = !ui.saving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (canAssignBarcode) {
                    OutlinedTextField(
                        value = barcodeText,
                        onValueChange = { barcodeText = it },
                        label = { Text(stringResource(R.string.edit_barcode_label)) },
                        supportingText = { Text(stringResource(R.string.edit_barcode_hint)) },
                        singleLine = true,
                        enabled = !ui.saving,
                        trailingIcon = {
                            IconButton(onClick = scan, enabled = !ui.saving) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_barcode),
                                    contentDescription = stringResource(R.string.cd_scan)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (ui.error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        editErrorText(ui.error, ui.detail),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !ui.saving,
                onClick = {
                    onSave(
                        if (canEditPrice) priceText else null,
                        if (canAssignBarcode) barcodeText else null
                    )
                }
            ) {
                if (ui.saving) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.button_save))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !ui.saving, onClick = onDismiss) {
                Text(stringResource(R.string.button_cancel))
            }
        }
    )
}

@Composable
fun editErrorText(error: EditError, detail: String): String = when (error) {
    EditError.NOT_LOGGED_IN -> stringResource(R.string.edit_error_not_logged_in)
    EditError.NOT_ALLOWED -> stringResource(R.string.edit_error_not_allowed)
    EditError.ITEM_NOT_FOUND -> stringResource(R.string.edit_error_item_not_found)
    EditError.INVALID_PRICE -> stringResource(R.string.edit_error_invalid_price)
    EditError.INVALID_BARCODE -> stringResource(R.string.edit_error_invalid_barcode)
    EditError.BARCODE_IN_USE -> stringResource(R.string.edit_error_barcode_in_use, detail)
    EditError.NOT_CONFIGURED -> stringResource(R.string.edit_error_not_configured)
    EditError.NETWORK -> stringResource(R.string.edit_error_network)
    EditError.SERVER -> stringResource(R.string.edit_error_server, detail)
    EditError.REJECTED -> stringResource(R.string.edit_error_rejected, detail)
    EditError.INVALID_NAME -> stringResource(R.string.edit_error_invalid_name)
    EditError.INVALID_CATEGORY -> stringResource(R.string.edit_error_invalid_category)
    EditError.INVALID_COST -> stringResource(R.string.edit_error_invalid_cost)
    EditError.INVALID_TEXT -> stringResource(R.string.edit_error_invalid_text)
    EditError.NO_FREE_ID -> stringResource(R.string.edit_error_no_free_id)
    EditError.DUPLICATE_ITEM -> stringResource(R.string.edit_error_duplicate)
}

/** 3000 paise -> "30", 3050 paise -> "30.50" (for the text field). */
fun plainRupees(paise: Long): String {
    val rupees = paise / 100
    val rem = (paise % 100).toInt()
    return if (rem == 0) rupees.toString() else rupees.toString() + "." + rem.toString().padStart(2, '0')
}
