@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.computerworld.app.auth.Role
import com.computerworld.app.data.local.PermissionDao
import com.computerworld.app.data.local.RolePermissionEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PermissionsViewModel @Inject constructor(
    private val auth: AuthManager,
    permissionDao: PermissionDao
) : ViewModel() {

    val rows: StateFlow<List<RolePermissionEntity>> = permissionDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val session = auth.session

    fun set(role: Role, permission: Permission, allowed: Boolean) {
        viewModelScope.launch { auth.setPermission(role, permission, allowed) }
    }
}

@Composable
fun PermissionsScreen(
    onBack: () -> Unit,
    viewModel: PermissionsViewModel = hiltViewModel()
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()

    fun allowed(role: Role, permission: Permission): Boolean =
        rows.firstOrNull { it.role == role.name && it.permission == permission.name }?.allowed
            ?: permission.defaultFor(role)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.permissions_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        }
    ) { padding ->
        if (session?.role != Role.ADMIN) {
            Text(
                stringResource(R.string.user_error_not_allowed),
                modifier = Modifier.padding(padding).padding(16.dp)
            )
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.permissions_intro), style = MaterialTheme.typography.bodyMedium)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    stringResource(R.string.role_manager),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 28.dp)
                )
                Text(stringResource(R.string.role_staff), style = MaterialTheme.typography.labelLarge)
            }
            HorizontalDivider()
            Permission.values().forEach { permission ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        permissionText(permission),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = allowed(Role.MANAGER, permission),
                        onCheckedChange = { viewModel.set(Role.MANAGER, permission, it) },
                        modifier = Modifier.padding(end = 16.dp)
                    )
                    Switch(
                        checked = allowed(Role.STAFF, permission),
                        onCheckedChange = { viewModel.set(Role.STAFF, permission, it) }
                    )
                }
                HorizontalDivider()
            }
        }
    }
}
