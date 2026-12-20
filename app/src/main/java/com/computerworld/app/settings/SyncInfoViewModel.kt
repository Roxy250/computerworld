package com.computerworld.app.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.license.LicenseRepository
import com.computerworld.app.license.LicenseState
import com.computerworld.app.sync.SyncInfo
import com.computerworld.app.sync.SyncOutcome
import com.computerworld.app.sync.SyncRepository
import com.computerworld.app.sync.SyncStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SyncInfoViewModel @Inject constructor(
    syncStateStore: SyncStateStore,
    licenseRepository: LicenseRepository,
    private val syncRepository: SyncRepository
) : ViewModel() {

    private val events = Channel<SyncOutcome>(Channel.BUFFERED)
    val syncEvents: Flow<SyncOutcome> = events.receiveAsFlow()

    val syncInfo: StateFlow<SyncInfo> = syncStateStore.info
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncInfo())

    val licenseState: StateFlow<LicenseState> = licenseRepository.state
    val syncing: StateFlow<Boolean> = syncRepository.isSyncing

    fun onRefresh() {
        viewModelScope.launch {
            events.send(syncRepository.sync(checkLicense = true))
        }
    }
}
