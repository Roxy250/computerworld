@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.billing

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
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.core.formatDate
import com.computerworld.app.core.formatRupees
import com.computerworld.app.core.formatTime
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.BillStatus

@Composable
fun DayScreen(
    onBack: () -> Unit,
    onOpenBill: (Long) -> Unit,
    viewModel: DayViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state.summary

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.day_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        }
    ) { padding ->
        if (state.loaded && !s.loggedIn) {
            Column(modifier = Modifier.padding(padding).fillMaxSize().padding(32.dp)) {
                Text(stringResource(R.string.day_login), style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = viewModel::previous) { Text(stringResource(R.string.day_prev)) }
                    Text(
                        formatDate(state.dayStart),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    TextButton(onClick = viewModel::next, enabled = !state.isToday) {
                        Text(stringResource(R.string.day_next))
                    }
                }
                if (!state.isToday) {
                    TextButton(onClick = viewModel::today, modifier = Modifier.padding(start = 8.dp)) {
                        Text(stringResource(R.string.day_today))
                    }
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!s.allUsers) {
                            Text(
                                stringResource(R.string.day_own_only),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatRow(stringResource(R.string.day_total), formatRupees(s.totalPaise), strong = true)
                        StatRow(stringResource(R.string.day_bills_count, s.activeCount), "")
                        if (s.cancelledCount > 0) {
                            StatRow(stringResource(R.string.day_cancelled, s.cancelledCount), "")
                        }
                        HorizontalDivider()
                        StatRow(stringResource(R.string.day_cash), formatRupees(s.cashPaise))
                        StatRow(stringResource(R.string.day_upi), formatRupees(s.upiPaise))
                        StatRow(stringResource(R.string.day_due), formatRupees(s.duePaise))
                        if (s.collectedCashPaise + s.collectedUpiPaise > 0) {
                            StatRow(stringResource(R.string.day_collected_cash), formatRupees(s.collectedCashPaise))
                            StatRow(stringResource(R.string.day_collected_upi), formatRupees(s.collectedUpiPaise))
                        }
                        if (s.discountPaise > 0) {
                            StatRow(stringResource(R.string.day_discounts), formatRupees(s.discountPaise))
                        }
                        HorizontalDivider()
                        StatRow(stringResource(R.string.day_services), formatRupees(s.servicesPaise))
                        StatRow(stringResource(R.string.day_products), formatRupees(s.productsPaise))
                        if (s.extraPaise > 0) {
                            StatRow(stringResource(R.string.day_extra), formatRupees(s.extraPaise))
                        }
                        Text(
                            stringResource(R.string.day_split_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (s.allUsers && s.perUser.isNotEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(R.string.day_by_user),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            s.perUser.forEach { u ->
                                StatRow(u.name + " (" + u.count + ")", formatRupees(u.totalPaise))
                            }
                        }
                    }
                }
            }
            if (s.bills.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.day_no_bills),
                        modifier = Modifier.padding(24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(s.bills, key = { it.id }) { bill ->
                    BillRow(bill) { onOpenBill(bill.id) }
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String, strong: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal
        )
        if (value.isNotEmpty()) {
            Text(
                value,
                style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun BillRow(bill: BillEntity, onClick: () -> Unit) {
    val cancelled = bill.status == BillStatus.CANCELLED
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(bill.billNumber, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                val sub = buildString {
                    append(formatTime(bill.createdAt))
                    append(" · ").append(bill.userName)
                    if (bill.customerName.isNotBlank()) append(" · ").append(bill.customerName)
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text(
                formatRupees(bill.totalPaise),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        HorizontalDivider()
    }
}
