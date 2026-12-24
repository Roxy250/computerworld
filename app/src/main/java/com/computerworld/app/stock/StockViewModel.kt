package com.computerworld.app.stock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.data.local.StockMovementEntity
import com.computerworld.app.data.local.SupplierEntity
import com.computerworld.app.sync.ItemsCsvImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

enum class StockFilter { ALL, LOW, OUT }

data class StockUi(
    val loaded: Boolean = false,
    val allowed: Boolean = true,
    val rows: List<StockRow> = emptyList(),
    val query: String = "",
    val filter: StockFilter = StockFilter.ALL,
    val lowLimit: Int = 5,
    val lowCount: Int = 0,
    val outCount: Int = 0,
    val suppliers: List<SupplierEntity> = emptyList()
)

data class StockOpUi(val saving: Boolean = false, val error: StockError? = null)

@HiltViewModel
class StockViewModel @Inject constructor(
    private val repository: StockRepository
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(StockFilter.ALL)

    val state: StateFlow<StockUi> = combine(
        repository.observeRows(),
        repository.lowLimit,
        repository.observeSuppliers(),
        query,
        filter
    ) { rows, limit, suppliers, q, f ->
        if (rows == null) {
            StockUi(loaded = true, allowed = false)
        } else {
            val terms = q.trim().lowercase(Locale.getDefault()).split(Regex("\\s+")).filter { it.isNotEmpty() }
            val shown = rows.filter { row ->
                val hay = (row.item.name + " " + row.item.category + " " + row.item.details + " " + row.item.barcode)
                    .lowercase(Locale.getDefault())
                val textOk = terms.all { it in hay }
                val filterOk = when (f) {
                    StockFilter.ALL -> true
                    StockFilter.LOW -> row.onHand <= limit
                    StockFilter.OUT -> row.onHand <= 0
                }
                textOk && filterOk
            }.sortedWith(compareBy({ it.onHand > limit }, { it.onHand }, { it.item.name.lowercase(Locale.getDefault()) }))
            StockUi(
                loaded = true,
                allowed = true,
                rows = shown,
                query = q,
                filter = f,
                lowLimit = limit,
                lowCount = rows.count { it.onHand <= limit },
                outCount = rows.count { it.onHand <= 0 },
                suppliers = suppliers
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StockUi())

    private val _op = MutableStateFlow(StockOpUi())
    val op: StateFlow<StockOpUi> = _op.asStateFlow()

    fun history(itemId: Int): Flow<List<StockMovementEntity>> = repository.observeHistory(itemId)

    fun setQuery(text: String) = query.update { text.take(40) }

    fun setFilter(value: StockFilter) = filter.update { value }

    fun clearError() {
        _op.value = StockOpUi()
    }

    private fun run(onDone: () -> Unit, block: suspend () -> StockResult) {
        if (_op.value.saving) return
        viewModelScope.launch {
            _op.value = StockOpUi(saving = true)
            when (val r = block()) {
                StockResult.Ok -> {
                    _op.value = StockOpUi()
                    onDone()
                }
                is StockResult.Failed -> _op.value = StockOpUi(error = r.error)
            }
        }
    }

    fun purchase(
        itemId: Int,
        qtyText: String,
        costText: String,
        supplierId: Long,
        note: String,
        onDone: () -> Unit
    ) {
        val qty = qtyText.trim().toIntOrNull()
        if (qty == null) {
            _op.value = StockOpUi(error = StockError.QTY_INVALID)
            return
        }
        val cost = if (costText.isBlank()) 0L else ItemsCsvImporter.parseMoneyToPaise(costText.trim())
        if (cost == null) {
            _op.value = StockOpUi(error = StockError.COST_INVALID)
            return
        }
        run(onDone) { repository.addPurchase(itemId, qty, cost, supplierId, note) }
    }

    fun setCount(itemId: Int, countText: String, note: String, onDone: () -> Unit) {
        val count = countText.trim().toIntOrNull()
        if (count == null) {
            _op.value = StockOpUi(error = StockError.COUNT_INVALID)
            return
        }
        run(onDone) { repository.setCount(itemId, count, note) }
    }

    fun setLowLimit(text: String, onDone: () -> Unit) {
        val limit = text.trim().toIntOrNull()
        if (limit == null) {
            _op.value = StockOpUi(error = StockError.COUNT_INVALID)
            return
        }
        run(onDone) { repository.setLowLimit(limit) }
    }

    fun addSupplier(name: String, phone: String, onDone: () -> Unit) =
        run(onDone) { repository.addSupplier(name, phone) }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch { repository.deleteSupplier(supplier.id, supplier.name) }
    }
}
