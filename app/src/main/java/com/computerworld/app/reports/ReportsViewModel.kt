package com.computerworld.app.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.sync.SyncStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ReportsUi(val report: Report = Report(), val shopName: String = "")

@HiltViewModel
class ReportsViewModel @Inject constructor(
    repository: ReportsRepository,
    syncStateStore: SyncStateStore
) : ViewModel() {

    private val period = MutableStateFlow(ReportPeriod.TODAY)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ReportsUi> = combine(
        period.flatMapLatest { repository.observe(it) },
        syncStateStore.info.map { it.shopName }
    ) { report, shop -> ReportsUi(report, shop) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUi())

    val selected: StateFlow<ReportPeriod> = period

    fun setPeriod(value: ReportPeriod) {
        period.value = value
    }
}
