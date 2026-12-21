package com.computerworld.app.tracker

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.data.local.AppStatuses
import com.computerworld.app.data.local.ApplicationEntity
import com.computerworld.app.sync.SyncStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

enum class AppFilter { ACTIVE, READY, DELIVERED, ALL }

data class ApplicationsUi(
    val loaded: Boolean = false,
    val allowed: Boolean = true,
    val apps: List<ApplicationEntity> = emptyList(),
    /** Everything, regardless of filter (so an open dialog survives a status change). */
    val all: List<ApplicationEntity> = emptyList(),
    val query: String = "",
    val filter: AppFilter = AppFilter.ACTIVE,
    val readyCount: Int = 0
)

@HiltViewModel
class ApplicationsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: ApplicationRepository,
    private val syncStateStore: SyncStateStore
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(AppFilter.ACTIVE)

    val state: StateFlow<ApplicationsUi> = combine(repository.observeAll(), query, filter) { all, q, f ->
        if (all == null) {
            ApplicationsUi(loaded = true, allowed = false, query = q, filter = f)
        } else {
            val terms = q.trim().lowercase(Locale.getDefault()).split(Regex("\\s+")).filter { it.isNotEmpty() }
            val shown = all.filter { a ->
                val statusOk = when (f) {
                    AppFilter.ACTIVE -> a.status == AppStatuses.APPLIED || a.status == AppStatuses.PROCESSING || a.status == AppStatuses.READY
                    AppFilter.READY -> a.status == AppStatuses.READY
                    AppFilter.DELIVERED -> a.status == AppStatuses.DELIVERED || a.status == AppStatuses.REJECTED
                    AppFilter.ALL -> true
                }
                val hay = (a.serviceName + " " + a.customerName + " " + a.customerPhone + " " + a.refNo)
                    .lowercase(Locale.getDefault())
                statusOk && terms.all { it in hay }
            }
            ApplicationsUi(
                loaded = true,
                allowed = true,
                apps = shown,
                all = all,
                query = q,
                filter = f,
                readyCount = all.count { it.status == AppStatuses.READY }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ApplicationsUi())

    fun setQuery(text: String) = query.update { text.take(40) }

    fun setFilter(value: AppFilter) = filter.update { value }

    fun create(
        service: String,
        ref: String,
        expectedAt: Long,
        name: String,
        phone: String,
        onResult: (AppResult) -> Unit
    ) {
        viewModelScope.launch { onResult(repository.create(service, ref, expectedAt, name, phone, 0)) }
    }

    fun setStatus(id: Long, status: String) {
        viewModelScope.launch { repository.setStatus(id, status) }
    }

    fun saveDetails(id: Long, ref: String, expectedAt: Long, onResult: (AppResult) -> Unit) {
        viewModelScope.launch { onResult(repository.updateDetails(id, ref, expectedAt)) }
    }

    /** Builds the WhatsApp text for the application's current status. */
    fun messageFor(app: ApplicationEntity, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val info = syncStateStore.info.first()
            onReady(customerMessage(appContext, app, info.shopName, info.shopPhone))
        }
    }
}
