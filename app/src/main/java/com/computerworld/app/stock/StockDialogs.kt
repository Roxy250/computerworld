package com.computerworld.app.stock

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.computerworld.app.R
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.StockKinds
import com.computerworld.app.data.local.StockMovementEntity
import com.computerworld.app.data.local.SupplierEntity

@Composable
fun stockErrorText(error: StockError): String = when (error) {
    StockError.NOT_ALLOWED -> stringResource(R.string.stock_error_not_allowed)
    StockError.ITEM_NOT_FOUND -> stringResource(R.string.stock_error_item)
    StockError.QTY_INVALID -> stringResource(R.string.stock_error_qty)
    StockError.COST_INVALID -> stringResource(R.string.stock_error_cost)
    StockError.COUNT_INVALID -> stringResource(R.string.stock_error_count)
    StockError.NAME_INVALID -> stringResource(R.string.stock_error_name)
    StockError.PHONE_INVALID -> stringResource(R.string.stock_error_phone)
    StockError.NAME_IN_USE -> stringResource(R.string.stock_error_name_used)
    StockError.NO_CHANGE -> stringResource(R.string.stock_error_no_change)
}

@Composable
private fun ErrorLine(op: StockOpUi) {
    if (op.error != null) {
        Spacer(Modifier.height(8.dp))
        Text(
            stockErrorText(op.error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun SaveButton(op: StockOpUi, onClick: () -> Unit) {
    TextButton(enabled = !op.saving, onClick = onClick) {
        if (op.saving) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(stringResource(R.string.button_save))
        }
    }
}

/** Shows one product's stock with its recent history and the two actions. */
@Composable
fun ItemStockDialog(
    row: StockRow,
    lowLimit: Int,
    history: List<StockMovementEntity>,
    suppliers: List<SupplierEntity>,
    onPurchase: () -> Unit,
    onCount: () -> Unit,
    onDismiss: () -> Unit
) {
    val supplierNames = suppliers.associate { it.id to it.name }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.item.name) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (row.item.details.isNotBlank()) {
                    Text(
                        row.item.details,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.stock_on_hand, row.onHand),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (row.onHand <= lowLimit) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPurchase) { Text(stringResource(R.string.stock_add_purchase)) }
                    OutlinedButton(onClick = onCount) { Text(stringResource(R.string.stock_set_count)) }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.stock_history),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (history.isEmpty()) {
                    Text(
                        stringResource(R.string.stock_no_history),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                history.forEach { m ->
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(movementTitle(m), style = MaterialTheme.typography.bodyMedium)
                            val sub = buildString {
                                append(formatDateTime(m.createdAt)).append(" · ").append(m.userName)
                                if (m.kind == StockKinds.PURCHASE) {
                                    supplierNames[m.supplierId]?.let { append(" · ").append(it) }
                                    if (m.unitCostPaise > 0) append(" · ").append(formatRupees(m.unitCostPaise))
                                }
                                if (m.note.isNotBlank()) append(" · ").append(m.note)
                            }
                            Text(
                                sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            (if (m.delta > 0) "+" else "") + m.delta,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_close)) }
        }
    )
}

@Composable
private fun movementTitle(m: StockMovementEntity): String = when (m.kind) {
    StockKinds.PURCHASE -> stringResource(R.string.stock_kind_purchase)
    StockKinds.SALE -> stringResource(R.string.stock_kind_sale)
    StockKinds.SALE_CANCEL -> stringResource(R.string.stock_kind_sale_cancel)
    else -> stringResource(R.string.stock_kind_adjust)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseDialog(
    itemName: String,
    suppliers: List<SupplierEntity>,
    op: StockOpUi,
    onSave: (qty: String, cost: String, supplierId: Long, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var qty by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var supplierId by remember { mutableStateOf(0L) }
    AlertDialog(
        onDismissRequest = { if (!op.saving) onDismiss() },
        title = { Text(stringResource(R.string.stock_add_purchase)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = qty,
                    onValueChange = { qty = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.stock_qty_received)) },
                    singleLine = true,
                    enabled = !op.saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = cost,
                    onValueChange = { cost = it },
                    label = { Text(stringResource(R.string.stock_unit_cost)) },
                    singleLine = true,
                    enabled = !op.saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (suppliers.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.stock_supplier), style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        suppliers.forEach { s ->
                            FilterChip(
                                selected = supplierId == s.id,
                                onClick = { supplierId = if (supplierId == s.id) 0L else s.id },
                                label = { Text(s.name) },
                                enabled = !op.saving,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(60) },
                    label = { Text(stringResource(R.string.stock_note)) },
                    singleLine = true,
                    enabled = !op.saving,
                    modifier = Modifier.fillMaxWidth()
                )
                ErrorLine(op)
            }
        },
        confirmButton = { SaveButton(op) { onSave(qty, cost, supplierId, note) } },
        dismissButton = {
            TextButton(enabled = !op.saving, onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) }
        }
    )
}

@Composable
fun CountDialog(
    itemName: String,
    current: Int,
    op: StockOpUi,
    onSave: (count: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var count by remember { mutableStateOf(current.coerceAtLeast(0).toString()) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!op.saving) onDismiss() },
        title = { Text(stringResource(R.string.stock_set_count)) },
        text = {
            Column {
                Text(itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.stock_count_hint, current),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = count,
                    onValueChange = { count = it.filter { c -> c.isDigit() }.take(7) },
                    label = { Text(stringResource(R.string.stock_counted)) },
                    singleLine = true,
                    enabled = !op.saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(60) },
                    label = { Text(stringResource(R.string.stock_note)) },
                    singleLine = true,
                    enabled = !op.saving,
                    modifier = Modifier.fillMaxWidth()
                )
                ErrorLine(op)
            }
        },
        confirmButton = { SaveButton(op) { onSave(count, note) } },
        dismissButton = {
            TextButton(enabled = !op.saving, onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) }
        }
    )
}

@Composable
fun LowLimitDialog(
    current: Int,
    op: StockOpUi,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(current.toString()) }
    AlertDialog(
        onDismissRequest = { if (!op.saving) onDismiss() },
        title = { Text(stringResource(R.string.stock_low_title)) },
        text = {
            Column {
                Text(stringResource(R.string.stock_low_hint), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { c -> c.isDigit() }.take(4) },
                    singleLine = true,
                    enabled = !op.saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                ErrorLine(op)
            }
        },
        confirmButton = { SaveButton(op) { onSave(text) } },
        dismissButton = {
            TextButton(enabled = !op.saving, onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) }
        }
    )
}

@Composable
fun SuppliersDialog(
    suppliers: List<SupplierEntity>,
    op: StockOpUi,
    onAdd: (name: String, phone: String) -> Unit,
    onDelete: (SupplierEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!op.saving) onDismiss() },
        title = { Text(stringResource(R.string.stock_suppliers)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (suppliers.isEmpty()) {
                    Text(
                        stringResource(R.string.stock_no_suppliers),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                suppliers.forEach { s ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.bodyLarge)
                            if (s.phone.isNotBlank()) {
                                Text(
                                    s.phone,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { onDelete(s) }) {
                            Text(stringResource(R.string.button_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider()
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.stock_supplier_name)) },
                    singleLine = true,
                    enabled = !op.saving,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(15) },
                    label = { Text(stringResource(R.string.stock_supplier_phone)) },
                    singleLine = true,
                    enabled = !op.saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                ErrorLine(op)
                TextButton(
                    enabled = !op.saving,
                    onClick = { onAdd(name, phone) },
                    modifier = Modifier.padding(top = 4.dp)
                ) { Text(stringResource(R.string.stock_add_supplier)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_close)) }
        }
    )
}
