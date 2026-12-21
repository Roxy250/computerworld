@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.tracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.billing.ShareUtil
import com.computerworld.app.billing.startOfDay
import com.computerworld.app.core.formatDateShort
import com.computerworld.app.data.local.AppStatuses
import com.computerworld.app.data.local.ApplicationEntity
import kotlinx.coroutines.launch

@Composable
fun ApplicationsScreen(
    onBack: () -> Unit,
    viewModel: ApplicationsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showNew by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf<Long?>(null) }
    val shareFailed = stringResource(R.string.share_failed)

    if (showNew) {
        NewApplicationDialog(
            serviceOptions = emptyList(),
            initialName = "",
            initialPhone = "",
            onDismiss = { showNew = false },
            onSubmit = { service, ref, expected, name, phone, cb ->
                viewModel.create(service, ref, expected, name, phone, cb)
            }
        )
    }
    // The dialog always shows the latest saved copy of the application.
    val open = state.all.firstOrNull { it.id == openId }
    if (openId != null && open != null) {
        ApplicationDetailDialog(
            app = open,
            onDismiss = { openId = null },
            onStatus = { viewModel.setStatus(open.id, it) },
            onSaveDetails = { ref, expected, cb -> viewModel.saveDetails(open.id, ref, expected, cb) },
            onNotify = {
                viewModel.messageFor(open) { text ->
                    if (!ShareUtil.shareTextWhatsApp(context, text, open.customerPhone)) {
                        scope.launch { snackbar.showSnackbar(shareFailed) }
                    }
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (state.allowed) {
                        TextButton(onClick = { showNew = true }) { Text(stringResource(R.string.button_add)) }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (state.loaded && !state.allowed) {
            Column(modifier = Modifier.padding(padding).fillMaxSize().padding(32.dp)) {
                Text(stringResource(R.string.cust_login_needed), style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.app_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.cd_clear_search))
                        }
                    }
                }
            )
            val colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
            )
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = state.filter == AppFilter.ACTIVE,
                        onClick = { viewModel.setFilter(AppFilter.ACTIVE) },
                        label = { Text(stringResource(R.string.app_filter_active)) }, colors = colors
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter == AppFilter.READY,
                        onClick = { viewModel.setFilter(AppFilter.READY) },
                        label = { Text(stringResource(R.string.app_filter_ready, state.readyCount)) }, colors = colors
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter == AppFilter.DELIVERED,
                        onClick = { viewModel.setFilter(AppFilter.DELIVERED) },
                        label = { Text(stringResource(R.string.app_filter_done)) }, colors = colors
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter == AppFilter.ALL,
                        onClick = { viewModel.setFilter(AppFilter.ALL) },
                        label = { Text(stringResource(R.string.chip_all)) }, colors = colors
                    )
                }
            }
            if (state.apps.isEmpty()) {
                Text(
                    stringResource(R.string.app_empty),
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val today = remember { startOfDay(System.currentTimeMillis()) }
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.apps, key = { it.id }, contentType = { "app" }) { app ->
                        ApplicationRow(app, today) { openId = app.id }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplicationRow(app: ApplicationEntity, today: Long, onClick: () -> Unit) {
    val context = LocalContext.current
    val open = app.status == AppStatuses.APPLIED || app.status == AppStatuses.PROCESSING
    val overdue = open && app.expectedAt in 1 until today
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(app.serviceName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    app.customerName + if (app.customerPhone.isNotBlank()) " · " + app.customerPhone else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (app.refNo.isNotBlank()) {
                    Text(
                        stringResource(R.string.app_ref_line, app.refNo),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (app.expectedAt > 0 && open) {
                    Text(
                        stringResource(R.string.app_expected, formatDateShort(app.expectedAt)) +
                            if (overdue) " · " + stringResource(R.string.app_overdue) else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                statusLabel(context, app.status),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (app.status == AppStatuses.REJECTED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )
        }
        HorizontalDivider()
    }
}
