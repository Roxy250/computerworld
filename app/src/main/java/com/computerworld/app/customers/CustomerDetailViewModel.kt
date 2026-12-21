package com.computerworld.app.customers

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.R
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.CustomerRow
import com.computerworld.app.data.local.LedgerPaymentEntity
import com.computerworld.app.sync.SyncStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CustomerDetailUi(
    val loaded: Boolean = false,
    val row: CustomerRow? = null,
    val bills: List<BillEntity> = emptyList(),
    val payments: List<LedgerPaymentEntity> = emptyList(),
    val canCollect: Boolean = false,
    val canVoid: Boolean = false
)

private data class Parts(
    val row: CustomerRow?,
    val bills: List<BillEntity>,
    val payments: List<LedgerPaymentEntity>
)

@HiltViewModel
class CustomerDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val repository: CustomerRepository,
    private val syncStateStore: SyncStateStore,
    auth: AuthManager
) : ViewModel() {

    private val customerId: Long = savedStateHandle.get<Long>("customerId") ?: -1L

    private val parts = combine(
        repository.observeRow(customerId),
        repository.observeBills(customerId),
        repository.observePayments(customerId)
    ) { row, bills, payments -> Parts(row, bills, payments) }

    val state: StateFlow<CustomerDetailUi> = combine(parts, auth.permissions) { p, perms ->
        CustomerDetailUi(
            loaded = true,
            row = p.row,
            bills = p.bills,
            payments = p.payments,
            canCollect = Permission.COLLECT_PAYMENTS in perms,
            canVoid = Permission.CANCEL_BILLS in perms
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CustomerDetailUi())

    fun save(name: String, phone: String, onResult: (CustomerResult) -> Unit) {
        viewModelScope.launch { onResult(repository.save(customerId, name, phone)) }
    }

    fun receive(amountPaise: Long, mode: String, onResult: (CustomerResult) -> Unit) {
        viewModelScope.launch { onResult(repository.receivePayment(customerId, amountPaise, mode)) }
    }

    fun void(paymentId: Long, reason: String, onResult: (CustomerResult) -> Unit) {
        viewModelScope.launch { onResult(repository.voidPayment(paymentId, reason)) }
    }

    /** Text for a WhatsApp reminder about the amount still due. */
    fun reminderText(onReady: (String) -> Unit) {
        val row = state.value.row ?: return
        viewModelScope.launch {
            val shop = syncStateStore.info.first().shopName.ifBlank { "Computer World" }
            val name = row.customer.name.ifBlank { appContext.getString(R.string.cust_default_name) }
            onReady(appContext.getString(R.string.msg_ledger_reminder, name, formatRupees(row.balancePaise), shop))
        }
    }
}
