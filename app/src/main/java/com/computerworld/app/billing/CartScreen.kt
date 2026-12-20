@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.billing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.core.formatRupees

@Composable
fun CartScreen(
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    viewModel: CartViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var priceDialogFor by remember { mutableStateOf<CartLine?>(null) }
    var showExtra by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val fullMsg = stringResource(R.string.msg_cart_full)

    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is CartEvent.Saved -> onSaved(event.billId)
                CartEvent.CartFull -> snackbar.showSnackbar(fullMsg)
            }
        }
    }

    // Logged out (for example after the idle timeout): the bill is gone, leave this screen.
    LaunchedEffect(state.session == null) {
        if (state.session == null) onBack()
    }

    priceDialogFor?.let { line ->
        PriceDialog(
            line = line,
            onDismiss = { priceDialogFor = null },
            onApply = { text, pin, onResult -> viewModel.overridePrice(line.key, text, pin) { r ->
                if (r == OverrideResult.Ok) priceDialogFor = null
                onResult(r)
            } }
        )
    }
    if (showExtra) {
        ExtraChargeDialog(
            onDismiss = { showExtra = false },
            onAdd = { name, price ->
                viewModel.addCustom(name, price)
                showExtra = false
            }
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.cart_clear_title)) },
            text = { Text(stringResource(R.string.cart_clear_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    viewModel.clearCart()
                    onBack()
                }) { Text(stringResource(R.string.cart_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.button_cancel)) }
            }
        )
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.cart_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (!state.cart.isEmpty) {
                        TextButton(onClick = { confirmClear = true }) { Text(stringResource(R.string.cart_clear)) }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!state.cart.isEmpty) SaveBar(state = state, onSave = viewModel::save)
        }
    ) { padding ->
        if (state.cart.isEmpty) {
            Column(
                modifier = Modifier.padding(padding).fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.cart_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text(stringResource(R.string.button_back_to_prices)) }
            }
        } else {
            LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
                items(state.cart.lines, key = { it.key }) { line ->
                    CartLineRow(
                        line = line,
                        onMinus = { if (line.qty > 1) viewModel.changeQty(line.key, -1) else viewModel.remove(line.key) },
                        onPlus = { viewModel.changeQty(line.key, 1) },
                        onRemove = { viewModel.remove(line.key) },
                        onPrice = { priceDialogFor = line }
                    )
                }
                item {
                    OutlinedButton(
                        onClick = { showExtra = true },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(48.dp)
                    ) { Text(stringResource(R.string.cart_add_extra)) }
                }
                item { CustomerAndDiscount(state, viewModel) }
                item { PaymentSection(state, viewModel) }
                item {
                    state.error?.let {
                        Text(
                            billErrorText(context, it, state.errorDetail),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun SaveBar(state: CartUiState, onSave: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            if (state.cart.discountPaise > 0 && !state.discountTooHigh) {
                AmountRow(stringResource(R.string.cart_subtotal), formatRupees(state.cart.subtotalPaise))
                AmountRow(stringResource(R.string.cart_discount_label), "-" + formatRupees(state.cart.discountPaise))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.cart_total),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    formatRupees(state.cart.totalPaise),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            if (state.duePaise > 0) {
                Text(
                    stringResource(R.string.pay_due, formatRupees(state.duePaise)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (state.needsCustomer) {
                Text(
                    stringResource(R.string.bill_err_customer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onSave,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(stringResource(R.string.button_save_bill)) }
        }
    }
}

@Composable
private fun AmountRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CartLineRow(
    line: CartLine,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onRemove: () -> Unit,
    onPrice: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(line.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (line.details.isNotBlank()) {
                    Text(
                        line.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.cd_remove_line))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).clickable(onClick = onPrice)) {
                Text(
                    stringResource(R.string.cart_line_each, formatRupees(line.unitPaise)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    if (line.unitPaise != line.listPaise && !line.isCustom)
                        stringResource(R.string.cart_price_changed, formatRupees(line.listPaise))
                    else stringResource(R.string.cart_tap_price),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onMinus,
                modifier = Modifier.size(44.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) { Text("−", style = MaterialTheme.typography.titleLarge) }
            Text(
                line.qty.toString(),
                modifier = Modifier.width(40.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium
            )
            FilledTonalButton(
                onClick = onPlus,
                modifier = Modifier.size(44.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) { Text("+", style = MaterialTheme.typography.titleLarge) }
            Text(
                formatRupees(line.totalPaise),
                modifier = Modifier.width(84.dp),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        HorizontalDivider()
    }
}

@Composable
private fun CustomerAndDiscount(state: CartUiState, vm: CartViewModel) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.customerName,
            onValueChange = vm::setCustomerName,
            label = { Text(stringResource(R.string.cart_customer_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.customerPhone,
            onValueChange = vm::setCustomerPhone,
            label = { Text(stringResource(R.string.cart_customer_phone)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        if (state.canDiscount) {
            OutlinedTextField(
                value = state.discountText,
                onValueChange = vm::setDiscountText,
                label = { Text(stringResource(R.string.cart_discount_field)) },
                singleLine = true,
                isError = state.discountTooHigh,
                supportingText = if (state.discountTooHigh) {
                    { Text(stringResource(R.string.bill_err_discount_high)) }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PaymentSection(state: CartUiState, vm: CartViewModel) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
    )
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.pay_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.mode == PayMode.CASH, onClick = { vm.setMode(PayMode.CASH) },
                label = { Text(stringResource(R.string.pay_cash)) }, colors = chipColors
            )
            FilterChip(
                selected = state.mode == PayMode.UPI, onClick = { vm.setMode(PayMode.UPI) },
                label = { Text(stringResource(R.string.pay_upi)) }, colors = chipColors
            )
            FilterChip(
                selected = state.mode == PayMode.SPLIT, onClick = { vm.setMode(PayMode.SPLIT) },
                label = { Text(stringResource(R.string.pay_split)) }, colors = chipColors
            )
        }
        if (state.mode == PayMode.SPLIT) {
            OutlinedTextField(
                value = state.cashText,
                onValueChange = vm::setCashText,
                label = { Text(stringResource(R.string.pay_cash_amount)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.upiText,
                onValueChange = vm::setUpiText,
                label = { Text(stringResource(R.string.pay_upi_amount)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            if (!state.paymentValid) {
                Text(
                    stringResource(R.string.pay_invalid),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            } else if (state.duePaise > 0) {
                Text(
                    stringResource(R.string.pay_due, formatRupees(state.duePaise)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PriceDialog(
    line: CartLine,
    onDismiss: () -> Unit,
    onApply: (String, String?, (OverrideResult) -> Unit) -> Unit
) {
    var price by remember { mutableStateOf(plainAmount(line.unitPaise)) }
    var pin by remember { mutableStateOf("") }
    var needsPin by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<OverrideResult?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.override_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(line.name, fontWeight = FontWeight.SemiBold)
                if (!line.isCustom) {
                    Text(
                        stringResource(R.string.override_list, formatRupees(line.listPaise)),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it.take(12); needsPin = false; result = null },
                    label = { Text(stringResource(R.string.field_price)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (needsPin) {
                    Text(stringResource(R.string.override_need_pin), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text(stringResource(R.string.field_approver_pin)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val msg = when (result) {
                    OverrideResult.WrongPin -> stringResource(R.string.override_wrong_pin)
                    OverrideResult.Blocked -> stringResource(R.string.override_blocked)
                    OverrideResult.Invalid -> stringResource(R.string.override_invalid)
                    OverrideResult.NoAccess -> stringResource(R.string.bill_err_not_allowed)
                    else -> null
                }
                if (msg != null) Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApply(price, if (needsPin) pin else null) { r ->
                    if (r == OverrideResult.NeedsApproval) {
                        needsPin = true
                        result = null
                    } else {
                        result = r
                        if (r == OverrideResult.WrongPin) pin = ""
                    }
                }
            }) { Text(stringResource(R.string.button_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}

@Composable
private fun ExtraChargeDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    val priceOk = (com.computerworld.app.sync.ItemsCsvImporter.parseMoneyToPaise(price.trim()) ?: 0L) > 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.extra_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text(stringResource(R.string.field_extra_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it.take(12) },
                    label = { Text(stringResource(R.string.field_price)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name, price) }, enabled = name.isNotBlank() && priceOk) {
                Text(stringResource(R.string.button_add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}

private fun plainAmount(paise: Long): String =
    if (paise % 100 == 0L) (paise / 100).toString()
    else (paise / 100).toString() + "." + (paise % 100).toString().padStart(2, '0')

fun billErrorText(context: android.content.Context, error: BillError, detail: String): String = when (error) {
    BillError.NOT_ALLOWED -> context.getString(R.string.bill_err_not_allowed)
    BillError.EMPTY_CART -> context.getString(R.string.bill_err_empty)
    BillError.DISCOUNT_NOT_ALLOWED -> context.getString(R.string.bill_err_discount_not_allowed)
    BillError.DISCOUNT_TOO_HIGH -> context.getString(R.string.bill_err_discount_high)
    BillError.PRICE_NOT_APPROVED -> context.getString(R.string.bill_err_price_not_approved, detail)
    BillError.ITEM_UNAVAILABLE -> context.getString(R.string.bill_err_item_unavailable, detail)
    BillError.INVALID_LINE -> context.getString(R.string.bill_err_invalid_line, detail)
    BillError.INVALID_PAYMENT -> context.getString(R.string.pay_invalid)
    BillError.CUSTOMER_REQUIRED -> context.getString(R.string.bill_err_customer)
    BillError.PHONE_INVALID -> context.getString(R.string.bill_err_phone)
    BillError.SAVE_FAILED -> context.getString(R.string.bill_err_save)
}
