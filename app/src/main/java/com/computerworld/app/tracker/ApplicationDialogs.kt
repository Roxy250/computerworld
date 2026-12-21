package com.computerworld.app.tracker

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.computerworld.app.R
import com.computerworld.app.billing.addDays
import com.computerworld.app.billing.startOfDay
import com.computerworld.app.core.formatDateShort
import com.computerworld.app.data.local.AppStatuses
import com.computerworld.app.data.local.ApplicationEntity

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
)

/** Quick "ready in N days" choices. Returns the chosen date (0 = none). */
@Composable
private fun ExpectedDatePicker(value: Long, onChange: (Long) -> Unit) {
    val today = remember { startOfDay(System.currentTimeMillis()) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (value > 0) stringResource(R.string.app_expected, formatDateShort(value))
            else stringResource(R.string.app_expected_none),
            style = MaterialTheme.typography.bodyMedium
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = value == 0L, onClick = { onChange(0) },
                label = { Text(stringResource(R.string.app_expected_clear)) }, colors = chipColors()
            )
            for (days in listOf(3, 7, 15, 30, 60)) {
                val date = addDays(today, days)
                FilterChip(
                    selected = value == date, onClick = { onChange(date) },
                    label = { Text(stringResource(R.string.app_in_days, days)) }, colors = chipColors()
                )
            }
        }
    }
}

/** New application. [serviceOptions] (for example the service lines of a bill) are offered as one-tap choices. */
@Composable
fun NewApplicationDialog(
    serviceOptions: List<String>,
    initialName: String,
    initialPhone: String,
    onDismiss: () -> Unit,
    onSubmit: (service: String, ref: String, expectedAt: Long, name: String, phone: String, (AppResult) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var service by remember { mutableStateOf(serviceOptions.firstOrNull().orEmpty()) }
    var ref by remember { mutableStateOf("") }
    var expected by remember { mutableStateOf(0L) }
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var error by remember { mutableStateOf<AppError?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_new_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (serviceOptions.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        serviceOptions.forEach { option ->
                            FilterChip(
                                selected = service == option,
                                onClick = { service = option; error = null },
                                label = { Text(option) },
                                colors = chipColors()
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = service,
                    onValueChange = { service = it.take(60); error = null },
                    label = { Text(stringResource(R.string.app_service)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ref,
                    onValueChange = { ref = it.take(30); error = null },
                    label = { Text(stringResource(R.string.app_ref)) },
                    singleLine = true,
                    supportingText = { Text(stringResource(R.string.app_ref_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
                ExpectedDatePicker(expected) { expected = it }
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
                error?.let { Text(appErrorText(context, it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSubmit(service, ref, expected, name, phone) { r ->
                    if (r is AppResult.Failed) error = r.error else onDismiss()
                }
            }) { Text(stringResource(R.string.button_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}

/** Change status, edit the reference and date, and message the customer on WhatsApp. */
@Composable
fun ApplicationDetailDialog(
    app: ApplicationEntity,
    onDismiss: () -> Unit,
    onStatus: (String) -> Unit,
    onSaveDetails: (ref: String, expectedAt: Long, (AppResult) -> Unit) -> Unit,
    onNotify: () -> Unit
) {
    val context = LocalContext.current
    var ref by remember(app.id) { mutableStateOf(app.refNo) }
    var expected by remember(app.id) { mutableStateOf(app.expectedAt) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var savedHint by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.serviceName) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    app.customerName + if (app.customerPhone.isNotBlank()) " · " + app.customerPhone else "",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(stringResource(R.string.app_status_label), style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppStatuses.ALL.forEach { st ->
                        FilterChip(
                            selected = app.status == st,
                            onClick = { onStatus(st) },
                            label = { Text(statusLabel(context, st)) },
                            colors = chipColors()
                        )
                    }
                }
                OutlinedTextField(
                    value = ref,
                    onValueChange = { ref = it.take(30); error = null; savedHint = false },
                    label = { Text(stringResource(R.string.app_ref)) },
                    singleLine = true,
                    supportingText = { Text(stringResource(R.string.app_ref_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
                ExpectedDatePicker(expected) { expected = it; savedHint = false }
                error?.let { Text(appErrorText(context, it), color = MaterialTheme.colorScheme.error) }
                if (savedHint) Text(stringResource(R.string.msg_saved), style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = {
                        onSaveDetails(ref, expected) { r ->
                            if (r is AppResult.Failed) error = r.error else savedHint = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.app_save_details)) }
                OutlinedButton(
                    onClick = onNotify,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.app_notify)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_close)) } }
    )
}
