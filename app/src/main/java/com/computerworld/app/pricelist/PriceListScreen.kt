@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.pricelist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.billing.ShareUtil
import com.computerworld.app.checklist.ChecklistDialog
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.core.formatRupees
import com.computerworld.app.core.ui.rememberScanAction
import com.computerworld.app.data.local.ItemEntity
import com.computerworld.app.data.local.ItemTypes
import com.computerworld.app.sync.SyncInfo
import com.computerworld.app.sync.syncErrorMessage
import com.computerworld.app.sync.toUserMessage

@Composable
fun PriceListScreen(
    announcement: String,
    onOpenSettings: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenCart: () -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenApplications: () -> Unit,
    onOpenDay: () -> Unit,
    onOpenStock: () -> Unit,
    onOpenReports: () -> Unit,
    viewModel: PriceListViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editUi by viewModel.editUi.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var editing by remember { mutableStateOf<ItemEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var showChecklist by remember { mutableStateOf(false) }
    // Kept here (not inside the grid) so the scroll position survives opening and closing a category.
    val gridState = rememberLazyGridState()
    var menuOpen by remember { mutableStateOf(false) }

    val msgSaved = stringResource(R.string.msg_saved)
    val msgScanFailed = stringResource(R.string.msg_scan_failed)
    val msgCartFull = stringResource(R.string.msg_cart_full)
    val msgNeedLogin = stringResource(R.string.msg_need_login_bill)

    val scan = rememberScanAction(
        onResult = { viewModel.onBarcodeScanned(it) },
        onFail = { viewModel.onScanFailed() }
    )

    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is PriceListEvent.SyncDone ->
                    snackbarHostState.showSnackbar(event.outcome.toUserMessage(context))
                is PriceListEvent.BarcodeNotFound ->
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.msg_barcode_not_found, event.code)
                    )
                PriceListEvent.ScanFailed -> snackbarHostState.showSnackbar(msgScanFailed)
                is PriceListEvent.AddedToCart -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(context.getString(R.string.msg_added_to_cart, event.name))
                }
                PriceListEvent.CartFull -> snackbarHostState.showSnackbar(msgCartFull)
                PriceListEvent.NeedLogin -> snackbarHostState.showSnackbar(msgNeedLogin)
                PriceListEvent.EditSaved -> {
                    editing = null
                    adding = false
                    snackbarHostState.showSnackbar(msgSaved)
                }
            }
        }
    }

    val editItem = editing
    if (state.access.canManage && (adding || editItem != null)) {
        ItemFormDialog(
            item = editItem,
            defaultType = if (state.tab == ItemTab.SERVICES) ItemTypes.SERVICE else ItemTypes.SALE,
            categoriesByType = state.categoriesByType,
            ui = editUi,
            onSave = { form -> viewModel.saveItem(editItem?.id, form) },
            onRemove = { id -> viewModel.removeItem(id) },
            onDismiss = {
                viewModel.clearEditError()
                editing = null
                adding = false
            }
        )
    } else if (editItem != null) {
        EditItemDialog(
            item = editItem,
            canEditPrice = state.access.canEditPrice,
            canAssignBarcode = state.access.canAssignBarcode,
            ui = editUi,
            onSave = { priceText, barcode -> viewModel.saveEdit(editItem.id, priceText, barcode) },
            onDismiss = {
                viewModel.clearEditError()
                editing = null
            }
        )
    }

    val checklistScope = state.scope
    if (showChecklist && checklistScope is Scope.Category) {
        val docs = remember(checklistScope.name) { viewModel.checklistFor(checklistScope.name) }
        if (docs.isNotEmpty()) {
            ChecklistDialog(
                category = checklistScope.name,
                docs = docs,
                onDismiss = { showChecklist = false },
                onShare = { text -> ShareUtil.shareTextWhatsApp(context, text, "") }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(state.syncInfo.shopName.ifBlank { stringResource(R.string.app_name) })
                },
                actions = {
                    if (state.syncing) {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        IconButton(onClick = viewModel::onRefresh) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.cd_refresh))
                        }
                    }
                    val session = state.access.session
                    TextButton(onClick = if (session == null) onOpenLogin else onOpenSettings) {
                        Text(session?.displayName ?: stringResource(R.string.button_login))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.cd_settings))
                    }
                    if (session != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_menu))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (state.access.canManage) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_add_item)) },
                                        onClick = { menuOpen = false; adding = true }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_customers)) },
                                    onClick = { menuOpen = false; onOpenCustomers() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_applications)) },
                                    onClick = { menuOpen = false; onOpenApplications() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_day)) },
                                    onClick = { menuOpen = false; onOpenDay() }
                                )
                                if (state.access.canStock) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_stock)) },
                                        onClick = { menuOpen = false; onOpenStock() }
                                    )
                                }
                                if (state.access.canReports) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_reports)) },
                                        onClick = { menuOpen = false; onOpenReports() }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.access.canBill && state.cartCount > 0) {
                CartBar(count = state.cartCount, totalPaise = state.cartTotalPaise, onOpen = onOpenCart)
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {

            AnnouncementCard(announcement)

            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    Row {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = stringResource(R.string.cd_clear_search)
                                )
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
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
            )

            TabRow(selectedTabIndex = state.tab.ordinal) {
                Tab(
                    selected = state.tab == ItemTab.SERVICES,
                    onClick = { viewModel.onTabChange(ItemTab.SERVICES) },
                    text = { Text(stringResource(R.string.tab_services)) }
                )
                Tab(
                    selected = state.tab == ItemTab.PRODUCTS,
                    onClick = { viewModel.onTabChange(ItemTab.PRODUCTS) },
                    text = { Text(stringResource(R.string.tab_products)) }
                )
            }

            val isServices = state.tab == ItemTab.SERVICES
            val inCategory = state.scope is Scope.Category
            val showGrid = isServices && !inCategory && state.query.isBlank() && state.categories.isNotEmpty()

            // System back from a category returns to the tile grid.
            BackHandler(enabled = inCategory) { viewModel.onScopeChange(Scope.All) }

            if (!isServices) {
                val chipColors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.scope is Scope.All,
                            onClick = { viewModel.onScopeChange(Scope.All) },
                            label = { Text(stringResource(R.string.chip_all)) },
                            colors = chipColors
                        )
                    }
                    items(state.categories) { category ->
                        FilterChip(
                            selected = (state.scope as? Scope.Category)?.name == category,
                            onClick = { viewModel.onScopeChange(Scope.Category(category)) },
                            label = { Text(category) },
                            colors = chipColors
                        )
                    }
                }
            } else if (inCategory) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { viewModel.onScopeChange(Scope.All) }) {
                        Text(stringResource(R.string.cat_all_categories))
                    }
                    Text(
                        (state.scope as Scope.Category).name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { showChecklist = true }) {
                        Text(stringResource(R.string.checklist_button))
                    }
                }
            }

            StatusLine(state.syncInfo)

            if (showGrid) {
                val counts = remember(state.rows) {
                    state.rows.groupingBy { it.item.category }.eachCount()
                }
                // A category with only one item is shown as that item: tap adds it to the bill.
                val singles = remember(state.rows) {
                    state.rows.groupBy { it.item.category }
                        .filterValues { it.size == 1 }
                        .mapValues { it.value.first() }
                }
                CategoryGrid(
                    categories = state.categories,
                    counts = counts,
                    singles = singles,
                    gridState = gridState,
                    canBill = state.access.canBill,
                    onAddSingle = { viewModel.onAddToCart(it) },
                    onPick = { viewModel.onScopeChange(Scope.Category(it)) }
                )
            } else if (state.rows.isEmpty()) {
                EmptyState(state)
            } else {
                val canEdit = state.access.canEdit
                val canBill = state.access.canBill
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.rows, key = { it.item.id }, contentType = { "item" }) { row ->
                        ItemListRow(
                            row = row,
                            onClick = when {
                                canBill -> ({ viewModel.onAddToCart(row.item) })
                                canEdit -> ({ editing = row.item })
                                else -> null
                            },
                            onEdit = if (canBill && canEdit) ({ editing = row.item }) else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementCard(message: String) {
    if (message.isBlank()) return
    var dismissed by rememberSaveable(message) { mutableStateOf(false) }
    if (dismissed) return
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            TextButton(onClick = { dismissed = true }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.button_dismiss))
            }
        }
    }
}

@Composable
private fun StatusLine(info: SyncInfo) {
    val context = LocalContext.current
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        val statusText = if (info.lastSyncMillis == 0L) {
            stringResource(R.string.status_never_synced)
        } else {
            stringResource(
                R.string.status_version_checked,
                info.dataVersion,
                formatDateTime(info.lastSyncMillis)
            )
        }
        Text(
            statusText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (info.lastErrorKind.isNotEmpty()) {
            val errorText = syncErrorMessage(context, info.lastErrorKind, info.lastErrorDetail)
            if (errorText != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        errorText,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(state: PriceListUiState) {
    val text = if (!state.hasAnyItemsInTab && state.query.isEmpty()) {
        stringResource(R.string.empty_no_data)
    } else {
        stringResource(R.string.empty_no_results)
    }
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ItemListRow(row: UiItem, onClick: (() -> Unit)?, onEdit: (() -> Unit)?) {
    val item = row.item
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (item.details.isNotBlank()) {
                    Text(
                        item.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (row.noteIsPrice) {
                    Text(
                        item.priceNote,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        row.priceText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.priceNote.isNotBlank()) {
                        Text(
                            item.priceNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (onEdit != null) {
                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.cd_edit_item))
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun CartBar(count: Int, totalPaise: Long, onOpen: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.cart_items_count, count),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatRupees(totalPaise),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Button(onClick = onOpen, modifier = Modifier.height(48.dp)) {
                Text(stringResource(R.string.button_view_bill))
            }
        }
    }
}


/** Category tiles. A logo image named cat_<category> in res/drawable-nodpi is used when present. */
@Composable
private fun CategoryGrid(
    categories: List<String>,
    counts: Map<String, Int>,
    singles: Map<String, UiItem>,
    gridState: LazyGridState,
    canBill: Boolean,
    onAddSingle: (ItemEntity) -> Unit,
    onPick: (String) -> Unit
) {
    val logos = remember(categories, singles) {
        categories.associateWith { name ->
            val single = singles[name]
            com.computerworld.app.core.icons.ServiceIcons.iconFor(
                name,
                single?.item?.name ?: name,
                single?.item?.type != "sale",
                com.computerworld.app.core.icons.IconStyle.BLACK_WHITE
            ).res
        }
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(categories, key = { it }, contentType = { "tile" }) { name ->
            val single = singles[name]
            CategoryTile(
                name = name,
                count = counts[name] ?: 0,
                priceText = single?.priceText,
                logoRes = logos[name] ?: 0,
                onClick = {
                    if (single != null && canBill) onAddSingle(single.item) else onPick(name)
                }
            )
        }
    }
}

@Composable
private fun CategoryTile(name: String, count: Int, priceText: String?, logoRes: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (logoRes != 0) {
                    Image(
                        painter = painterResource(logoRes),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                        contentScale = ContentScale.Fit, colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onSurface)
                    )
                } else {
                    Text(
                        monogram(name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                minLines = 2
            )
            if (priceText != null) {
                Text(
                    priceText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    stringResource(R.string.cat_count, count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun monogram(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).replaceFirstChar { it.uppercase() }
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}
