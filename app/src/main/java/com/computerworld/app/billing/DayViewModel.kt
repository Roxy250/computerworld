package com.computerworld.app.billing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DayUiState(
    val dayStart: Long = startOfDay(System.currentTimeMillis()),
    val isToday: Boolean = true,
    val summary: DaySummary = DaySummary(),
    val loaded: Boolean = false
)

@HiltViewModel
class DayViewModel @Inject constructor(repository: BillRepository) : ViewModel() {

    private val day = MutableStateFlow(startOfDay(System.currentTimeMillis()))

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<DayUiState> = day
        .flatMapLatest { d ->
            repository.observeDay(d).map { s ->
                DayUiState(
                    dayStart = d,
                    isToday = d >= startOfDay(System.currentTimeMillis()),
                    summary = s,
                    loaded = true
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayUiState())

    fun previous() {
        day.value = addDays(day.value, -1)
    }

    fun next() {
        if (day.value < startOfDay(System.currentTimeMillis())) day.value = addDays(day.value, 1)
    }

    fun today() {
        day.value = startOfDay(System.currentTimeMillis())
    }
}
