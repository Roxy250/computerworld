@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.customers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.billing.ShareUtil
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.BillStatus
import com.computerworld.app.data.local.LedgerPaymentEntity
import kotlinx.coroutines.launch

@Composable
fun CustomerDetailScreen(
    onBack: () -> Unit,
    onOpenBill: (Long) -> Unit,
    viewModel: CustomerDetailViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showEdit by remember { mutableStateOf(false) }
    var showReceive by remember { mutableStateOf(false) }
    var voidingId by remember { mutableStateOf<Long?>(null) }

    val savedMsg = stringResource(R.string.msg_saved)
    val shareFailed = stringResource(R.string.share_failed)
    val row = state.row

    if (showEdit && row != null) {
        CustomerEditDialog(
            title = stringResource(R.string.cust_edit_title),
            initialName = row.customer.name,
            initialPhone = row.customer.phone,
            onDismiss = { showEdit = false },
            onSubmit = { name, phone, cb ->
                viewModel.save(name, phone) { r ->
                    if (r is CustomerResult.Ok) scope.launch { snackbar.showSnackbar(savedMsg) }
                    cb(r)
                }
            }
        )
    }
    if (showReceive && row != null) {
        ReceivePaymentDialog(
            balancePaise = row.balancePaise,
            onDismiss = { showReceive = false },
            onSubmit = { amount, mode, cb ->
                viewModel.receive(amount, mode) { r ->
                    if (r is CustomerResult.Ok) scope.launch { snackbar.showSnackbar(savedMsg) }
                    cb(r)
                }
            }
        )
    }
    voidingId?.let { pid ->
        VoidPaymentDialog(
            onDismiss = { voidingId = null },
            onSubmit = { reason, cb -> viewModel.void(pid, reason, cb) }
        )
    }

    val screenTitle = if (row != null) {
        row.customer.name.ifBlank { row.customer.phone }
    } else {
        stringResource(R.string.cust_title)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(screenTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (row == null) {
            Column(modifier = Modifier.padding(padding).fillMaxSize().padding(32.dp)) {
                Text(
                    if (state.loaded) stringResource(R.string.cust_not_available) else "",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            return@Scaffold
        }
        val balance = row.balancePaise
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (row.customer.phone.isNotBlank()) {
                            Text(row.customer.phone, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            when {
                                balance > 0 -> stringResource(R.string.cust_balance_due, formatRupees(balance))
                                balance < 0 -> stringResource(R.string.cust_advance, formatRupees(-balance))
                                else -> stringResource(R.string.cust_no_dues)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (balance > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.canCollect && balance > 0) {
                        Button(
                            onClick = { showReceive = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.cust_receive_title)) }
                    }
                    if (balance > 0) {
                        OutlinedButton(
                            onClick = {
                                viewModel.reminderText { text ->
                                    if (!ShareUtil.shareTextWhatsApp(context, text, row.customer.phone)) {
                                        scope.launch { snackbar.showSnackbar(shareFailed) }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.cust_send_reminder)) }
                    }
                    OutlinedButton(
                        onClick = { showEdit = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.cust_edit_title)) }
                }
            }
            item { SectionHeader(stringResource(R.string.cust_bills)) }
            if (state.bills.isEmpty()) {
                item { EmptyLine(stringResource(R.string.cust_no_bills)) }
            } else {
                items(state.bills, key = { "b" + it.id }) { bill -> BillLine(bill) { onOpenBill(bill.id) } }
            }
            item { SectionHeader(stringResource(R.string.cust_payments)) }
            if (state.payments.isEmpty()) {
                item { EmptyLine(stringResource(R.string.cust_no_payments)) }
            } else {
                items(state.payments, key = { "p" + it.id }) { p ->
                    PaymentLine(p, canVoid = state.canVoid) { voidingId = p.id }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
    )
}

@Composable
private fun EmptyLine(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun BillLine(bill: BillEntity, onClick: () -> Unit) {
    val cancelled = bill.status == BillStatus.CANCELLED
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(bill.billNumber, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    formatDateTime(bill.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (cancelled) {
                    Text(
                        stringResource(R.string.status_cancelled),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (bill.duePaise > 0) {
                    Text(
                        stringResource(R.string.pay_due, formatRupees(bill.duePaise)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Text(formatRupees(bill.totalPaise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider()
    }
}

@Composable
private fun PaymentLine(p: LedgerPaymentEntity, canVoid: Boolean, onVoid: () -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    formatRupees(p.amountPaise) + " · " + p.mode,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (p.voided) TextDecoration.LineThrough else null
                )
                Text(
                    formatDateTime(p.createdAt) + " · " + p.userName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (p.voided) {
                    Text(
                        stringResource(R.string.cust_voided, p.voidedBy, p.voidReason),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (canVoid && !p.voided) {
                TextButton(onClick = onVoid) { Text(stringResource(R.string.cust_void_button)) }
            }
        }
        HorizontalDivider()
    }
}
