package com.computerworld.app.pricelist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.auth.Session
import com.computerworld.app.billing.AddResult
import com.computerworld.app.billing.Cart
import com.computerworld.app.billing.CartManager
import com.computerworld.app.checklist.ChecklistRepository
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.edit.EditError
import com.computerworld.app.data.edit.EditResult
import com.computerworld.app.data.edit.ItemDraft
import com.computerworld.app.data.edit.ItemEditRepository
import com.computerworld.app.data.local.ItemDao
import com.computerworld.app.data.local.ItemEntity
import com.computerworld.app.data.local.ItemTypes
import com.computerworld.app.sync.ItemsCsvImporter
import com.computerworld.app.sync.SyncInfo
import com.computerworld.app.sync.SyncOutcome
import com.computerworld.app.sync.SyncRepository
import com.computerworld.app.sync.SyncStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

enum class ItemTab { SERVICES, PRODUCTS }

sealed interface Scope {
    data object All : Scope
    data class Category(val name: String) : Scope
}

/** Everything a list row needs, prepared once when the data changes (keeps scrolling smooth). */
data class UiItem(
    val item: ItemEntity,
    val priceText: String,
    val noteIsPrice: Boolean,
    val searchText: String
)

data class Access(
    val session: Session? = null,
    val permissions: Set<Permission> = emptySet()
) {
    val canEditPrice: Boolean get() = Permission.EDIT_PRICES in permissions
    val canAssignBarcode: Boolean get() = Permission.ASSIGN_BARCODES in permissions
    val canStock: Boolean get() = Permission.MANAGE_STOCK in permissions
    val canReports: Boolean get() = Permission.VIEW_REPORTS in permissions
    val canManage: Boolean get() = Permission.MANAGE_ITEMS in permissions
    val canEdit: Boolean get() = canEditPrice || canAssignBarcode || canManage
    val canBill: Boolean get() = session != null && Permission.CREATE_BILLS in permissions
}

data class PriceListUiState(
    val tab: ItemTab = ItemTab.SERVICES,
    val query: String = "",
    val scope: Scope = Scope.All,
    val categories: List<String> = emptyList(),
    /** Categories of every active item, by type ('service' / 'sale'), for the add/edit form. */
    val categoriesByType: Map<String, List<String>> = emptyMap(),
    val rows: List<UiItem> = emptyList(),
    val hasAnyItemsInTab: Boolean = false,
    val syncInfo: SyncInfo = SyncInfo(),
    val syncing: Boolean = false,
    val access: Access = Access(),
    val cartCount: Int = 0,
    val cartTotalPaise: Long = 0
)

/** Raw text from the add/edit form. */
data class ItemFormInput(
    val type: String,
    val category: String,
    val name: String,
    val details: String,
    val priceText: String,
    val priceNote: String,
    val costText: String,
    val barcode: String
)

data class EditUi(
    val saving: Boolean = false,
    val error: EditError? = null,
    val detail: String = ""
)

sealed interface PriceListEvent {
    data class SyncDone(val outcome: SyncOutcome) : PriceListEvent
    data class BarcodeNotFound(val code: String) : PriceListEvent
    data object EditSaved : PriceListEvent
    data object ScanFailed : PriceListEvent
    data class AddedToCart(val name: String) : PriceListEvent
    data object CartFull : PriceListEvent
    data object NeedLogin : PriceListEvent
}

private data class Filters(
    val tab: ItemTab = ItemTab.SERVICES,
    val query: String = "",
    val scope: Scope = Scope.All
)

private data class Meta(val info: SyncInfo, val syncing: Boolean, val access: Access, val cart: Cart)

@HiltViewModel
class PriceListViewModel @Inject constructor(
    private val itemDao: ItemDao,
    private val syncRepository: SyncRepository,
    private val editRepository: ItemEditRepository,
    private val cartManager: CartManager,
    private val checklistRepository: ChecklistRepository,
    syncStateStore: SyncStateStore,
    auth: AuthManager
) : ViewModel() {

    private val filters = MutableStateFlow(Filters())
    private val events = Channel<PriceListEvent>(Channel.BUFFERED)
    val eventFlow: Flow<PriceListEvent> = events.receiveAsFlow()

    private val _editUi = MutableStateFlow(EditUi())
    val editUi: StateFlow<EditUi> = _editUi.asStateFlow()

    /** Rows are converted once per data change, not on every keystroke. */
    private val allRows: Flow<List<UiItem>> = itemDao.observeActive()
        .map { items ->
            items.map { item ->
                UiItem(
                    item = item,
                    priceText = formatRupees(item.pricePaise),
                    noteIsPrice = item.pricePaise == 0L && item.priceNote.isNotBlank(),
                    searchText = (item.name + " " + item.category + " " + item.details + " " +
                        item.priceNote + " " + item.barcode).lowercase(Locale.getDefault())
                )
            }
        }
        .flowOn(Dispatchers.Default)

    private val meta: Flow<Meta> = combine(
        syncStateStore.info,
        syncRepository.isSyncing,
        auth.session,
        auth.permissions,
        cartManager.cart
    ) { info, syncing, session, permissions, cart ->
        Meta(info, syncing, Access(session, permissions), cart)
    }

    val uiState: StateFlow<PriceListUiState> = combine(allRows, filters, meta) { rows, f, m ->
        buildState(rows, f, m)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PriceListUiState())

    private fun buildState(rows: List<UiItem>, f: Filters, m: Meta): PriceListUiState {
        val typeKey = if (f.tab == ItemTab.SERVICES) ItemTypes.SERVICE else ItemTypes.SALE
        val inTab = rows.filter { it.item.type == typeKey }
        val categories = inTab.map { it.item.category }.distinct()

        val scope = if (f.scope is Scope.Category && f.scope.name !in categories) Scope.All else f.scope
        val terms = f.query.trim().lowercase(Locale.getDefault())
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        val shown = inTab.filter { row ->
            val scopeOk = when (scope) {
                Scope.All -> true
                is Scope.Category -> row.item.category == scope.name
            }
            scopeOk && terms.all { it in row.searchText }
        }

        return PriceListUiState(
            tab = f.tab,
            query = f.query,
            scope = scope,
            categories = categories,
            categoriesByType = rows.groupBy({ it.item.type }, { it.item.category }).mapValues { it.value.distinct() },
            rows = shown,
            hasAnyItemsInTab = inTab.isNotEmpty(),
            syncInfo = m.info,
            syncing = m.syncing,
            access = m.access,
            cartCount = if (m.access.canBill) m.cart.itemCount else 0,
            cartTotalPaise = m.cart.totalPaise
        )
    }

    fun onQueryChange(query: String) = filters.update { it.copy(query = query) }

    fun onTabChange(tab: ItemTab) = filters.update { it.copy(tab = tab, scope = Scope.All) }

    fun onScopeChange(scope: Scope) = filters.update { it.copy(scope = scope) }

    fun onRefresh() {
        viewModelScope.launch {
            events.send(PriceListEvent.SyncDone(syncRepository.sync(checkLicense = true)))
        }
    }

    /** A barcode was scanned: jump to that item (the search also matches barcodes). */
    fun onBarcodeScanned(code: String) {
        viewModelScope.launch {
            val item = itemDao.findByBarcode(code)
            if (item == null || !item.active) {
                events.send(PriceListEvent.BarcodeNotFound(code))
            } else {
                val tab = if (item.type == ItemTypes.SERVICE) ItemTab.SERVICES else ItemTab.PRODUCTS
                filters.value = Filters(tab = tab, query = code, scope = Scope.All)
            }
        }
    }

    fun saveEdit(itemId: Int, priceText: String?, barcode: String?) {
        if (_editUi.value.saving) return
        viewModelScope.launch {
            var paise: Long? = null
            if (priceText != null) {
                paise = ItemsCsvImporter.parseMoneyToPaise(priceText.trim())
                if (paise == null) {
                    _editUi.value = EditUi(error = EditError.INVALID_PRICE)
                    return@launch
                }
            }
            _editUi.value = EditUi(saving = true)
            when (val result = editRepository.update(itemId, paise, barcode)) {
                EditResult.Success, EditResult.NoChange -> {
                    _editUi.value = EditUi()
                    events.send(PriceListEvent.EditSaved)
                }
                is EditResult.Failure -> {
                    _editUi.value = EditUi(error = result.error, detail = result.detail)
                }
            }
        }
    }

    /** Saves the full add/edit form. existingId == null means a new item. */
    fun saveItem(existingId: Int?, form: ItemFormInput) {
        if (_editUi.value.saving) return
        viewModelScope.launch {
            val priceNote = form.priceNote.trim()
            val price = if (form.priceText.isBlank() && priceNote.isNotEmpty()) {
                0L
            } else {
                ItemsCsvImporter.parseMoneyToPaise(form.priceText.trim())
            }
            if (price == null) {
                _editUi.value = EditUi(error = EditError.INVALID_PRICE)
                return@launch
            }
            val cost = if (form.costText.isBlank()) 0L else ItemsCsvImporter.parseMoneyToPaise(form.costText.trim())
            if (cost == null) {
                _editUi.value = EditUi(error = EditError.INVALID_COST)
                return@launch
            }
            val draft = ItemDraft(
                type = form.type,
                category = form.category,
                name = form.name,
                details = form.details,
                pricePaise = price,
                priceNote = priceNote,
                costPaise = cost,
                barcode = form.barcode
            )
            _editUi.value = EditUi(saving = true)
            val result = if (existingId == null) editRepository.add(draft) else editRepository.edit(existingId, draft)
            finishItemOp(result)
        }
    }

    fun removeItem(itemId: Int) {
        if (_editUi.value.saving) return
        viewModelScope.launch {
            _editUi.value = EditUi(saving = true)
            finishItemOp(editRepository.remove(itemId))
        }
    }

    private suspend fun finishItemOp(result: EditResult) {
        when (result) {
            EditResult.Success, EditResult.NoChange -> {
                _editUi.value = EditUi()
                events.send(PriceListEvent.EditSaved)
            }
            is EditResult.Failure -> _editUi.value = EditUi(error = result.error, detail = result.detail)
        }
    }

    fun onAddToCart(item: ItemEntity) {
        viewModelScope.launch {
            when (cartManager.addItem(item)) {
                AddResult.Added -> events.send(PriceListEvent.AddedToCart(item.name))
                AddResult.TooMany -> events.send(PriceListEvent.CartFull)
                AddResult.NoAccess -> events.send(PriceListEvent.NeedLogin)
            }
        }
    }

    fun checklistFor(category: String): List<String> = checklistRepository.forCategory(category)

    fun onScanFailed() {
        viewModelScope.launch { events.send(PriceListEvent.ScanFailed) }
    }

    fun clearEditError() {
        _editUi.value = EditUi()
    }
}
