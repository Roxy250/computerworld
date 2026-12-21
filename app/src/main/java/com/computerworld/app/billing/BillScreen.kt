@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.billing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.BillStatus
import com.computerworld.app.tracker.AppResult
import com.computerworld.app.tracker.NewApplicationDialog
import kotlinx.coroutines.launch

@Composable
fun BillScreen(
    onBack: () -> Unit,
    viewModel: BillViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showCancel by remember { mutableStateOf(false) }
    var showTrack by remember { mutableStateOf(false) }
    val trackedMsg = stringResource(R.string.app_added)

    val shareFailed = stringResource(R.string.share_failed)
    val pdfFailed = stringResource(R.string.pdf_failed)
    val cancelledMsg = stringResource(R.string.msg_bill_cancelled)
    val reasonShort = stringResource(R.string.cancel_reason_short)
    val alreadyCancelled = stringResource(R.string.cancel_already)
    val notAllowed = stringResource(R.string.bill_err_not_allowed)

    LaunchedEffect(state.cancelResult) {
        val r = state.cancelResult ?: return@LaunchedEffect
        when (r) {
            CancelResult.Ok -> {
                showCancel = false
                snackbar.showSnackbar(cancelledMsg)
            }
            CancelResult.ReasonNeeded -> snackbar.showSnackbar(reasonShort)
            CancelResult.AlreadyCancelled -> {
                showCancel = false
                snackbar.showSnackbar(alreadyCancelled)
            }
            CancelResult.NotAllowed -> {
                showCancel = false
                snackbar.showSnackbar(notAllowed)
            }
        }
        viewModel.clearCancelResult()
    }

    if (showCancel) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCancel = false },
            title = { Text(stringResource(R.string.cancel_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(120) },
                    label = { Text(stringResource(R.string.field_cancel_reason)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.cancel(reason) }) {
                    Text(stringResource(R.string.bill_cancel_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancel = false }) { Text(stringResource(R.string.button_cancel)) }
            }
        )
    }

    val data = state.data
    if (showTrack && data != null) {
        NewApplicationDialog(
            serviceOptions = viewModel.serviceNames(),
            initialName = data.bill.customerName,
            initialPhone = data.bill.customerPhone,
            onDismiss = { showTrack = false },
            onSubmit = { service, ref, expected, name, phone, cb ->
                viewModel.trackApplication(service, ref, expected, name, phone) { r ->
                    if (r is AppResult.Ok) scope.launch { snackbar.showSnackbar(trackedMsg) }
                    cb(r)
                }
            }
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (data != null) stringResource(R.string.bill_title, data.bill.billNumber)
                        else stringResource(R.string.bill_title, "")
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (data == null) {
            Column(modifier = Modifier.padding(padding).fillMaxSize().padding(32.dp)) {
                Text(
                    if (state.loading) "" else stringResource(R.string.bill_not_found),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            return@Scaffold
        }
        val bill = data.bill
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (bill.status == BillStatus.CANCELLED) {
                Text(
                    stringResource(R.string.bill_cancelled_banner),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    stringResource(R.string.bill_cancel_info, bill.cancelledBy, bill.cancelReason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(formatDateTime(bill.createdAt), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.bill_served_by, bill.userName), style = MaterialTheme.typography.bodyMedium)
            if (bill.customerName.isNotBlank()) {
                Text(stringResource(R.string.bill_customer, bill.customerName), style = MaterialTheme.typography.bodyMedium)
            }
            if (bill.customerPhone.isNotBlank()) {
                Text(stringResource(R.string.bill_phone, bill.customerPhone), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            for (l in data.lines) {
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(l.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            l.qty.toString() + " × " + formatRupees(l.unitPaise),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        formatRupees(l.lineTotalPaise),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.End
                    )
                }
                HorizontalDivider()
            }
            Spacer(Modifier.height(8.dp))
            if (bill.discountPaise > 0) {
                TotalRow(stringResource(R.string.cart_subtotal), formatRupees(bill.subtotalPaise), false)
                TotalRow(stringResource(R.string.cart_discount_label), "-" + formatRupees(bill.discountPaise), false)
            }
            TotalRow(stringResource(R.string.cart_total), formatRupees(bill.totalPaise), true)
            if (bill.paidCashPaise > 0) TotalRow(stringResource(R.string.bill_paid_cash), formatRupees(bill.paidCashPaise), false)
            if (bill.paidUpiPaise > 0) TotalRow(stringResource(R.string.bill_paid_upi), formatRupees(bill.paidUpiPaise), false)
            if (bill.duePaise > 0) TotalRow(stringResource(R.string.bill_due), formatRupees(bill.duePaise), true)

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    viewModel.preparePdf { file ->
                        if (file == null) scope.launch { snackbar.showSnackbar(pdfFailed) }
                        else if (!ShareUtil.sharePdfWhatsApp(context, file, bill.customerPhone, viewModel.caption())) {
                            scope.launch { snackbar.showSnackbar(shareFailed) }
                        }
                    }
                },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(stringResource(R.string.share_whatsapp_pdf)) }
            OutlinedButton(
                onClick = {
                    viewModel.textReceipt { text ->
                        if (!ShareUtil.shareTextWhatsApp(context, text, bill.customerPhone)) {
                            scope.launch { snackbar.showSnackbar(shareFailed) }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(stringResource(R.string.share_whatsapp_text)) }
            OutlinedButton(
                onClick = {
                    viewModel.preparePdf { file ->
                        if (file == null) scope.launch { snackbar.showSnackbar(pdfFailed) }
                        else if (!ShareUtil.sharePdfAny(context, file, viewModel.caption())) {
                            scope.launch { snackbar.showSnackbar(shareFailed) }
                        }
                    }
                },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(stringResource(R.string.share_other)) }
            if (state.canTrack && bill.status == BillStatus.ACTIVE) {
                OutlinedButton(
                    onClick = { showTrack = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text(stringResource(R.string.app_track_button)) }
            }
            if (state.canCancel && bill.status == BillStatus.ACTIVE) {
                TextButton(
                    onClick = { showCancel = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.bill_cancel_button), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun TotalRow(label: String, value: String, strong: Boolean) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            value,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal
        )
    }
}
