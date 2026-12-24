@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.core.ui.rememberScanAction

private enum class StockDialog { NONE, ITEM, PURCHASE, COUNT, SUPPLIERS, LIMIT }

@Composable
fun StockScreen(
    onBack: () -> Unit,
    viewModel: StockViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val op by viewModel.op.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf(StockDialog.NONE) }
    var selected by remember { mutableStateOf<StockRow?>(null) }
    val scan = rememberScanAction(onResult = { viewModel.setQuery(it) }, onFail = { })

    // Keep the open product up to date while its stock changes.
    val current: StockRow? = selected?.let { sel -> state.rows.firstOrNull { it.item.id == sel.item.id } ?: sel }

    fun closeDialog() {
        viewModel.clearError()
        dialog = if (dialog == StockDialog.PURCHASE || dialog == StockDialog.COUNT) StockDialog.ITEM else StockDialog.NONE
    }

    val row = current
    if (row != null && dialog != StockDialog.NONE && dialog != StockDialog.SUPPLIERS && dialog != StockDialog.LIMIT) {
        when (dialog) {
            StockDialog.ITEM -> {
                val historyFlow = remember(row.item.id) { viewModel.history(row.item.id) }
                val history by historyFlow.collectAsState(initial = emptyList())
                ItemStockDialog(
                    row = row,
                    lowLimit = state.lowLimit,
                    history = history,
                    suppliers = state.suppliers,
                    onPurchase = { viewModel.clearError(); dialog = StockDialog.PURCHASE },
                    onCount = { viewModel.clearError(); dialog = StockDialog.COUNT },
                    onDismiss = { dialog = StockDialog.NONE; selected = null }
                )
            }
            StockDialog.PURCHASE -> PurchaseDialog(
                itemName = row.item.name,
                suppliers = state.suppliers,
                op = op,
                onSave = { qty, cost, supplierId, note ->
                    viewModel.purchase(row.item.id, qty, cost, supplierId, note) { dialog = StockDialog.ITEM }
                },
                onDismiss = { closeDialog() }
            )
            StockDialog.COUNT -> CountDialog(
                itemName = row.item.name,
                current = row.onHand,
                op = op,
                onSave = { count, note ->
                    viewModel.setCount(row.item.id, count, note) { dialog = StockDialog.ITEM }
                },
                onDismiss = { closeDialog() }
            )
            else -> Unit
        }
    }
    if (dialog == StockDialog.SUPPLIERS) {
        SuppliersDialog(
            suppliers = state.suppliers,
            op = op,
            onAdd = { name, phone -> viewModel.addSupplier(name, phone) { } },
            onDelete = { viewModel.deleteSupplier(it) },
            onDismiss = { viewModel.clearError(); dialog = StockDialog.NONE }
        )
    }
    if (dialog == StockDialog.LIMIT) {
        LowLimitDialog(
            current = state.lowLimit,
            op = op,
            onSave = { text -> viewModel.setLowLimit(text) { dialog = StockDialog.NONE } },
            onDismiss = { viewModel.clearError(); dialog = StockDialog.NONE }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stock_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (state.allowed) {
                        TextButton(onClick = { viewModel.clearError(); dialog = StockDialog.SUPPLIERS }) {
                            Text(stringResource(R.string.stock_suppliers))
                        }
                        TextButton(onClick = { viewModel.clearError(); dialog = StockDialog.LIMIT }) {
                            Text(stringResource(R.string.stock_low_button))
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (state.loaded && !state.allowed) {
            Column(modifier = Modifier.padding(padding).fillMaxSize().padding(32.dp)) {
                Text(stringResource(R.string.stock_not_allowed), style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.stock_search)) },
                trailingIcon = {
                    Row {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.cd_clear_search))
                            }
                        }
                        IconButton(onClick = scan) {
                            Icon(
                                painter = painterResource(R.drawable.ic_barcode),
                                contentDescription = stringResource(R.string.cd_scan)
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Row(modifier = Modifier.padding(horizontal = 16.dp)) {
                FilterChip(
                    selected = state.filter == StockFilter.ALL,
                    onClick = { viewModel.setFilter(StockFilter.ALL) },
                    label = { Text(stringResource(R.string.stock_filter_all)) },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = state.filter == StockFilter.LOW,
                    onClick = { viewModel.setFilter(StockFilter.LOW) },
                    label = { Text(stringResource(R.string.stock_filter_low, state.lowCount)) },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = state.filter == StockFilter.OUT,
                    onClick = { viewModel.setFilter(StockFilter.OUT) },
                    label = { Text(stringResource(R.string.stock_filter_out, state.outCount)) }
                )
            }
            if (state.loaded && state.rows.isEmpty()) {
                Text(
                    stringResource(R.string.stock_empty),
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.rows, key = { it.item.id }) { r ->
                    val low = r.onHand <= state.lowLimit
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = r
                                    viewModel.clearError()
                                    dialog = StockDialog.ITEM
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                val sub = if (r.item.details.isBlank()) r.item.category else r.item.category + " · " + r.item.details
                                Text(
                                    sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                r.onHand.toString(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
