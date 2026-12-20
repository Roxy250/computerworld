package com.computerworld.app.billing

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.BillStatus
import com.computerworld.app.sync.SyncStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class BillUiState(
    val loading: Boolean = true,
    val data: BillWithLines? = null,
    val canCancel: Boolean = false,
    val busy: Boolean = false,
    val cancelResult: CancelResult? = null
)

@HiltViewModel
class BillViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val repository: BillRepository,
    private val syncStateStore: SyncStateStore
) : ViewModel() {

    private val billId: Long = savedStateHandle.get<Long>("billId") ?: -1L

    private val _state = MutableStateFlow(BillUiState())
    val state: StateFlow<BillUiState> = _state.asStateFlow()

    init {
        reload()
    }

    private fun reload() {
        viewModelScope.launch {
            val data = repository.loadBill(billId)
            _state.update {
                it.copy(loading = false, data = data, canCancel = data != null && repository.canCancel())
            }
        }
    }

    fun caption(): String {
        val d = _state.value.data ?: return ""
        return appContext.getString(
            com.computerworld.app.R.string.bill_caption,
            d.bill.billNumber,
            formatRupees(d.bill.totalPaise)
        )
    }

    /** Creates the PDF, then hands the file to [onReady] (or null when it failed). */
    fun preparePdf(onReady: (File?) -> Unit) {
        val d = _state.value.data ?: return onReady(null)
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val file = try {
                val info = syncStateStore.info.first()
                ReceiptPdf.create(appContext, d.bill, d.lines, info.shopName, info.shopPhone)
            } catch (e: Exception) {
                null
            }
            _state.update { it.copy(busy = false) }
            onReady(file)
        }
    }

    fun textReceipt(onReady: (String) -> Unit) {
        val d = _state.value.data ?: return
        viewModelScope.launch {
            val info = syncStateStore.info.first()
            onReady(ReceiptText.build(d.bill, d.lines, info.shopName, info.shopPhone))
        }
    }

    fun cancel(reason: String) {
        viewModelScope.launch {
            val result = repository.cancelBill(billId, reason)
            _state.update { it.copy(cancelResult = result) }
            if (result == CancelResult.Ok || result == CancelResult.AlreadyCancelled) reload()
        }
    }

    fun clearCancelResult() = _state.update { it.copy(cancelResult = null) }

    val isActive: Boolean get() = _state.value.data?.bill?.status == BillStatus.ACTIVE
}
