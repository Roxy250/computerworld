@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.auth.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.computerworld.app.R
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.data.local.AuditDao
import com.computerworld.app.data.local.AuditEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AuditUi(val allowed: Boolean = false, val entries: List<AuditEntity> = emptyList())

@HiltViewModel
class AuditViewModel @Inject constructor(
    auth: AuthManager,
    auditDao: AuditDao
) : ViewModel() {

    /** Entries are only passed on when the current user holds the VIEW_AUDIT_LOG permission. */
    val ui: StateFlow<AuditUi> = combine(auth.permissions, auditDao.observeRecent(300)) { perms, list ->
        if (Permission.VIEW_AUDIT_LOG in perms) AuditUi(true, list) else AuditUi(false, emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuditUi())
}

@Composable
fun AuditScreen(
    onBack: () -> Unit,
    viewModel: AuditViewModel = hiltViewModel()
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.audit_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        }
    ) { padding ->
        when {
            !ui.allowed -> Text(
                stringResource(R.string.user_error_not_allowed),
                modifier = Modifier.padding(padding).padding(16.dp)
            )
            ui.entries.isEmpty() -> Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { Text(stringResource(R.string.audit_empty)) }
            else -> LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
                items(ui.entries, key = { it.id }) { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            entry.action + " · " + entry.actor,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (entry.details.isNotBlank()) {
                            Text(
                                entry.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            formatDateTime(entry.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
