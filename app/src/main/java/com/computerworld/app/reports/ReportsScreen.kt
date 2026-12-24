@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.reports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.billing.ShareUtil
import com.computerworld.app.core.formatDateShort
import com.computerworld.app.core.formatRupees
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReportsScreen(
    onBack: () -> Unit,
    viewModel: ReportsViewModel = hiltViewModel()
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val period by viewModel.selected.collectAsStateWithLifecycle()
    val r = ui.report
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    val msgExportFailed = stringResource(R.string.reports_export_failed)

    fun export(kind: ExportKind) {
        scope.launch {
            val file = withContext(Dispatchers.IO) { ReportExport.write(context, kind, r, ui.shopName) }
            val mime = if (kind == ExportKind.SUMMARY_PDF) "application/pdf" else "text/csv"
            val shared = file != null && ShareUtil.shareFile(context, file, mime, ui.shopName)
            if (!shared) snackbar.showSnackbar(msgExportFailed)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.reports_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (r.allowed) {
                        Box {
                            TextButton(onClick = { menuOpen = true }) { Text(stringResource(R.string.reports_export)) }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.reports_export_pdf)) },
                                    onClick = { menuOpen = false; export(ExportKind.SUMMARY_PDF) }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.reports_export_bills)) },
                                    onClick = { menuOpen = false; export(ExportKind.BILLS_CSV) }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.reports_export_items)) },
                                    onClick = { menuOpen = false; export(ExportKind.ITEMS_CSV) }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (r.loaded && !r.allowed) {
            Column(modifier = Modifier.padding(padding).fillMaxSize().padding(32.dp)) {
                Text(stringResource(R.string.reports_not_allowed), style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    PeriodChip(ReportPeriod.TODAY, R.string.reports_today, period, viewModel)
                    PeriodChip(ReportPeriod.LAST_7, R.string.reports_7days, period, viewModel)
                    PeriodChip(ReportPeriod.THIS_MONTH, R.string.reports_this_month, period, viewModel)
                    PeriodChip(ReportPeriod.LAST_MONTH, R.string.reports_last_month, period, viewModel)
                }
                if (r.loaded) {
                    Text(
                        formatDateShort(r.start) + " - " + formatDateShort(r.end - 1),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                ReportCard {
                    Stat(stringResource(R.string.day_total), formatRupees(r.totalPaise), strong = true)
                    Stat(stringResource(R.string.day_bills_count, r.activeCount), "")
                    if (r.cancelledCount > 0) Stat(stringResource(R.string.day_cancelled, r.cancelledCount), "")
                    if (r.discountPaise > 0) Stat(stringResource(R.string.day_discounts), formatRupees(r.discountPaise))
                    HorizontalDivider()
                    Stat(stringResource(R.string.day_cash), formatRupees(r.cashPaise))
                    Stat(stringResource(R.string.day_upi), formatRupees(r.upiPaise))
                    Stat(stringResource(R.string.day_due), formatRupees(r.duePaise))
                    if (r.collectedCashPaise + r.collectedUpiPaise > 0) {
                        Stat(stringResource(R.string.day_collected_cash), formatRupees(r.collectedCashPaise))
                        Stat(stringResource(R.string.day_collected_upi), formatRupees(r.collectedUpiPaise))
                    }
                    HorizontalDivider()
                    Stat(stringResource(R.string.day_services), formatRupees(r.servicesPaise))
                    Stat(stringResource(R.string.day_products), formatRupees(r.productsPaise))
                    if (r.extraPaise > 0) Stat(stringResource(R.string.day_extra), formatRupees(r.extraPaise))
                }
            }
            if (r.canSeeProfit) {
                item {
                    ReportCard {
                        Title(stringResource(R.string.reports_profit))
                        Stat(stringResource(R.string.reports_profit_value), formatRupees(r.profitPaise), strong = true)
                        Stat(stringResource(R.string.reports_profit_base), formatRupees(r.profitBasePaise))
                        Text(
                            stringResource(R.string.reports_profit_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (r.perUser.isNotEmpty()) {
                item {
                    ReportCard {
                        Title(stringResource(R.string.day_by_user))
                        r.perUser.forEach { Stat(it.name + " (" + it.count + ")", formatRupees(it.totalPaise)) }
                    }
                }
            }
            if (r.topItems.isNotEmpty()) {
                item {
                    ReportCard {
                        Title(stringResource(R.string.reports_top_items))
                        r.topItems.forEach {
                            val label = if (it.details.isBlank()) it.name else it.name + " " + it.details
                            Stat(label + " x" + it.qty, formatRupees(it.totalPaise))
                        }
                    }
                }
            }
            if (r.categories.isNotEmpty()) {
                item {
                    ReportCard {
                        Title(stringResource(R.string.reports_by_category))
                        r.categories.forEach { Stat(it.name, formatRupees(it.totalPaise)) }
                    }
                }
            }
            if (r.days.size > 1) {
                item {
                    ReportCard {
                        Title(stringResource(R.string.reports_by_day))
                        r.days.forEach {
                            Stat(formatDateShort(it.dayStart) + " (" + it.count + ")", formatRupees(it.totalPaise))
                        }
                    }
                }
            }
            if (r.loaded && r.activeCount == 0) {
                item {
                    Text(
                        stringResource(R.string.reports_empty),
                        modifier = Modifier.padding(24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodChip(value: ReportPeriod, label: Int, selected: ReportPeriod, viewModel: ReportsViewModel) {
    FilterChip(
        selected = selected == value,
        onClick = { viewModel.setPeriod(value) },
        label = { Text(stringResource(label)) },
        modifier = Modifier.padding(end = 8.dp)
    )
}

@Composable
private fun ReportCard(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            content()
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}

@Composable
private fun Stat(label: String, value: String, strong: Boolean = false) {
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
