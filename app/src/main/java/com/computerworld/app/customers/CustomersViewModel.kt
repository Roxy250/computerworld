package com.computerworld.app.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.data.local.CustomerRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class CustomersUi(
    val loaded: Boolean = false,
    val allowed: Boolean = true,
    val rows: List<CustomerRow> = emptyList(),
    val query: String = "",
    val duesOnly: Boolean = false,
    val totalDuePaise: Long = 0
)

@HiltViewModel
class CustomersViewModel @Inject constructor(
    private val repository: CustomerRepository
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val duesOnly = MutableStateFlow(false)

    val state: StateFlow<CustomersUi> = combine(repository.observeAll(), query, duesOnly) { all, q, dues ->
        if (all == null) {
            CustomersUi(loaded = true, allowed = false, query = q, duesOnly = dues)
        } else {
            val terms = q.trim().lowercase(Locale.getDefault()).split(Regex("\\s+")).filter { it.isNotEmpty() }
            val filtered = all.filter { row ->
                val hay = (row.customer.name + " " + row.customer.phone).lowercase(Locale.getDefault())
                terms.all { it in hay } && (!dues || row.balancePaise > 0)
            }
            val sorted = if (dues) filtered.sortedByDescending { it.balancePaise } else filtered
            CustomersUi(
                loaded = true,
                allowed = true,
                rows = sorted,
                query = q,
                duesOnly = dues,
                totalDuePaise = all.sumOf { if (it.balancePaise > 0) it.balancePaise else 0L }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CustomersUi())

    fun setQuery(text: String) = query.update { text.take(40) }

    fun setDuesOnly(value: Boolean) = duesOnly.update { value }

    fun save(id: Long, name: String, phone: String, onResult: (CustomerResult) -> Unit) {
        viewModelScope.launch { onResult(repository.save(id, name, phone)) }
    }
}
