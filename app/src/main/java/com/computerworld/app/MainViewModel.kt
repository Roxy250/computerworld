package com.computerworld.app

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.license.LicenseRepository
import com.computerworld.app.license.LicenseState
import com.computerworld.app.sync.SeedLoader
import com.computerworld.app.sync.SyncRepository
import com.computerworld.app.sync.SyncStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val license: LicenseRepository,
    private val syncRepository: SyncRepository,
    private val seedLoader: SeedLoader,
    private val syncStateStore: SyncStateStore,
    private val auth: AuthManager
) : ViewModel() {

    val licenseState: StateFlow<LicenseState> = license.state

    private val _retrying = MutableStateFlow(false)
    val retrying: StateFlow<Boolean> = _retrying.asStateFlow()

    private var lastLicenseCheckAt = SystemClock.elapsedRealtime()

    init {
        viewModelScope.launch { seedLoader.seedIfEmpty() }
        viewModelScope.launch {
            auth.ensureDefaults()
            while (true) {
                delay(15_000)
                auth.checkIdle()
            }
        }
        viewModelScope.launch {
            license.loadCached()
            afterLicense(license.refresh())
        }
    }

    /** First launch (or all earlier attempts failed): download the price list right away. */
    private suspend fun afterLicense(state: LicenseState) {
        if (state is LicenseState.Allowed && syncStateStore.info.first().lastSyncMillis == 0L) {
            syncRepository.sync(checkLicense = false)
        }
    }

    /** Called from Activity.onStart; re-checks the license if the last check is old. */
    fun onUserInteraction() = auth.touch()

    fun onAppStarted() {
        viewModelScope.launch { auth.checkIdle() }
        val now = SystemClock.elapsedRealtime()
        if (now - lastLicenseCheckAt > RECHECK_AFTER_MS) {
            lastLicenseCheckAt = now
            viewModelScope.launch { license.refresh() }
        }
    }

    fun retryLicense() {
        if (_retrying.value) return
        viewModelScope.launch {
            _retrying.value = true
            try {
                afterLicense(license.refresh())
            } finally {
                _retrying.value = false
            }
        }
    }

    private companion object {
        const val RECHECK_AFTER_MS = 6L * 60 * 60 * 1000
    }
}
