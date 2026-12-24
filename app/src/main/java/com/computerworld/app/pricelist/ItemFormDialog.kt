package com.computerworld.app.pricelist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.computerworld.app.R
import com.computerworld.app.core.ui.rememberScanAction
import com.computerworld.app.data.local.ItemEntity
import com.computerworld.app.data.local.ItemTypes

/**
 * Add a new item (item == null) or edit every field of an existing one.
 * The type cannot be changed after the item exists, because its ID range depends on it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemFormDialog(
    item: ItemEntity?,
    defaultType: String,
    categoriesByType: Map<String, List<String>>,
    ui: EditUi,
    onSave: (ItemFormInput) -> Unit,
    onRemove: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val key = item?.id ?: -1
    var type by remember(key) { mutableStateOf(item?.type ?: defaultType) }
    var category by remember(key) { mutableStateOf(item?.category ?: "") }
    var name by remember(key) { mutableStateOf(item?.name ?: "") }
    var details by remember(key) { mutableStateOf(item?.details ?: "") }
    var priceText by remember(key) {
        mutableStateOf(if (item == null) "" else plainRupees(item.pricePaise))
    }
    var priceNote by remember(key) { mutableStateOf(item?.priceNote ?: "") }
    var costText by remember(key) {
        mutableStateOf(if (item == null || item.costPaise == 0L) "" else plainRupees(item.costPaise))
    }
    var barcode by remember(key) { mutableStateOf(item?.barcode ?: "") }
    var confirmRemove by remember(key) { mutableStateOf(false) }

    val scan = rememberScanAction(onResult = { barcode = it }, onFail = { })
    val suggestions = categoriesByType[type].orEmpty()
    val enabled = !ui.saving

    if (confirmRemove && item != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.item_remove_title)) },
            text = { Text(stringResource(R.string.item_remove_message)) },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; onRemove(item.id) }) {
                    Text(stringResource(R.string.item_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.button_cancel))
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = { if (!ui.saving) onDismiss() },
        title = {
            Text(
                if (item == null) stringResource(R.string.item_form_add_title)
                else stringResource(R.string.item_form_edit_title, item.id)
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (item == null) {
                    Row {
                        FilterChip(
                            selected = type == ItemTypes.SERVICE,
                            onClick = { type = ItemTypes.SERVICE },
                            label = { Text(stringResource(R.string.item_type_service)) },
                            enabled = enabled
                        )
                        Spacer(Modifier.width(8.dp))
                        FilterChip(
                            selected = type == ItemTypes.SALE,
                            onClick = { type = ItemTypes.SALE },
                            label = { Text(stringResource(R.string.item_type_product)) },
                            enabled = enabled
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.item_field_name)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text(stringResource(R.string.item_field_details)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(stringResource(R.string.item_field_category)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                )
                if (suggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        suggestions.forEach { c ->
                            FilterChip(
                                selected = c == category,
                                onClick = { category = c },
                                label = { Text(c) },
                                enabled = enabled,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text(stringResource(R.string.item_field_price)) },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = priceNote,
                    onValueChange = { priceNote = it },
                    label = { Text(stringResource(R.string.item_field_price_note)) },
                    supportingText = { Text(stringResource(R.string.item_field_price_note_hint)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text(stringResource(R.string.item_field_cost)) },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text(stringResource(R.string.edit_barcode_label)) },
                    supportingText = { Text(stringResource(R.string.edit_barcode_hint)) },
                    singleLine = true,
                    enabled = enabled,
                    trailingIcon = {
                        IconButton(onClick = scan, enabled = enabled) {
                            Icon(
                                painter = painterResource(R.drawable.ic_barcode),
                                contentDescription = stringResource(R.string.cd_scan)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.item_online_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item != null) {
                    TextButton(onClick = { confirmRemove = true }, enabled = enabled) {
                        Text(stringResource(R.string.item_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
                if (ui.error != null) {
                    Spacer(Modifier.height(4.dp))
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
                enabled = enabled,
                onClick = {
                    onSave(
                        ItemFormInput(
                            type = type,
                            category = category,
                            name = name,
                            details = details,
                            priceText = priceText,
                            priceNote = priceNote,
                            costText = costText,
                            barcode = barcode
                        )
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
            TextButton(enabled = enabled, onClick = onDismiss) {
                Text(stringResource(R.string.button_cancel))
            }
        }
    )
}
