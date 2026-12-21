package com.computerworld.app.customers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.computerworld.app.R
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.PayModes
import com.computerworld.app.sync.ItemsCsvImporter

/** Add or edit a customer (name and phone only). */
@Composable
fun CustomerEditDialog(
    title: String,
    initialName: String,
    initialPhone: String,
    onDismiss: () -> Unit,
    onSubmit: (String, String, (CustomerResult) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var error by remember { mutableStateOf<CustomerError?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40); error = null },
                    label = { Text(stringResource(R.string.cart_customer_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() }.take(15); error = null },
                    label = { Text(stringResource(R.string.cart_customer_phone)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.cust_privacy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                error?.let {
                    Text(customerErrorText(context, it), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSubmit(name, phone) { r ->
                    if (r is CustomerResult.Failed) error = r.error else onDismiss()
                }
            }) { Text(stringResource(R.string.button_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceivePaymentDialog(
    balancePaise: Long,
    onDismiss: () -> Unit,
    onSubmit: (Long, String, (CustomerResult) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var amount by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(PayModes.CASH) }
    var error by remember { mutableStateOf<CustomerError?>(null) }
    val colors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cust_receive_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cust_balance_due, formatRupees(balancePaise)))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.take(12); error = null },
                    label = { Text(stringResource(R.string.cust_amount_received)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    amount = if (balancePaise % 100 == 0L) (balancePaise / 100).toString()
                    else (balancePaise / 100).toString() + "." + (balancePaise % 100).toString().padStart(2, '0')
                }) { Text(stringResource(R.string.cust_full_balance)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == PayModes.CASH, onClick = { mode = PayModes.CASH },
                        label = { Text(stringResource(R.string.pay_cash)) }, colors = colors
                    )
                    FilterChip(
                        selected = mode == PayModes.UPI, onClick = { mode = PayModes.UPI },
                        label = { Text(stringResource(R.string.pay_upi)) }, colors = colors
                    )
                }
                error?.let { Text(customerErrorText(context, it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val paise = ItemsCsvImporter.parseMoneyToPaise(amount.trim())
                if (paise == null || paise <= 0) {
                    error = CustomerError.AMOUNT_INVALID
                } else {
                    onSubmit(paise, mode) { r ->
                        if (r is CustomerResult.Failed) error = r.error else onDismiss()
                    }
                }
            }) { Text(stringResource(R.string.cust_receive_button)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}

@Composable
fun VoidPaymentDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, (CustomerResult) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<CustomerError?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cust_void_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(120); error = null },
                    label = { Text(stringResource(R.string.field_cancel_reason)) },
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(customerErrorText(context, it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSubmit(reason) { r ->
                    if (r is CustomerResult.Failed) error = r.error else onDismiss()
                }
            }) { Text(stringResource(R.string.cust_void_button)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}
