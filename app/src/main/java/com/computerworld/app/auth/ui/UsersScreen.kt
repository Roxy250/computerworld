@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.computerworld.app.R
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Role
import com.computerworld.app.auth.UserOpResult
import com.computerworld.app.data.local.UserDao
import com.computerworld.app.data.local.UserEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UsersViewModel @Inject constructor(
    private val auth: AuthManager,
    userDao: UserDao
) : ViewModel() {

    val users: StateFlow<List<UserEntity>> = userDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val session = auth.session

    fun createUser(
        name: String,
        username: String,
        role: Role,
        password: String,
        onResult: (UserOpResult) -> Unit
    ) {
        viewModelScope.launch { onResult(auth.createUser(name, username, role, password)) }
    }

    fun resetPassword(userId: Long, password: String, onResult: (UserOpResult) -> Unit) {
        viewModelScope.launch { onResult(auth.resetPassword(userId, password)) }
    }

    fun unlock(userId: Long, onResult: (UserOpResult) -> Unit) {
        viewModelScope.launch { onResult(auth.unlockUser(userId)) }
    }

    fun setActive(userId: Long, active: Boolean, onResult: (UserOpResult) -> Unit) {
        viewModelScope.launch { onResult(auth.setUserActive(userId, active)) }
    }
}

@Composable
fun UsersScreen(
    onBack: () -> Unit,
    viewModel: UsersViewModel = hiltViewModel()
) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var resetFor by remember { mutableStateOf<UserEntity?>(null) }
    val doneText = stringResource(R.string.msg_done)
    val notAllowed = stringResource(R.string.user_error_not_allowed)

    fun report(result: UserOpResult) {
        scope.launch {
            snackbar.showSnackbar(if (result is UserOpResult.Error) notAllowed else doneText)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.users_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (session?.role != Role.ADMIN) {
            Text(
                stringResource(R.string.user_error_not_allowed),
                modifier = Modifier.padding(padding).padding(16.dp)
            )
            return@Scaffold
        }
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(52.dp)
            ) { Text(stringResource(R.string.users_add)) }

            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(users, key = { it.id }) { user ->
                    UserCard(
                        user = user,
                        isSelf = user.id == session?.userId,
                        onUnlock = { viewModel.unlock(user.id) { report(it) } },
                        onReset = { resetFor = user },
                        onToggleActive = { viewModel.setActive(user.id, !user.active) { report(it) } }
                    )
                }
            }
        }
    }

    if (showAdd) {
        AddUserDialog(
            onDismiss = { showAdd = false },
            onCreate = { name, username, role, password, onResult ->
                viewModel.createUser(name, username, role, password) { result ->
                    if (result == UserOpResult.Ok) {
                        showAdd = false
                        report(result)
                    }
                    onResult(result)
                }
            }
        )
    }

    val reset = resetFor
    if (reset != null) {
        ResetPasswordDialog(
            user = reset,
            onDismiss = { resetFor = null },
            onReset = { password, onResult ->
                viewModel.resetPassword(reset.id, password) { result ->
                    if (result == UserOpResult.Ok) {
                        resetFor = null
                        report(result)
                    }
                    onResult(result)
                }
            }
        )
    }
}

@Composable
private fun UserCard(
    user: UserEntity,
    isSelf: Boolean,
    onUnlock: () -> Unit,
    onReset: () -> Unit,
    onToggleActive: () -> Unit
) {
    val locked = user.lockedUntil > System.currentTimeMillis()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(user.displayName, style = MaterialTheme.typography.titleMedium)
            Text(
                roleText(user.role) + " · " + user.username + " · " + when {
                    !user.active -> stringResource(R.string.users_status_disabled)
                    locked -> stringResource(R.string.users_status_locked)
                    else -> stringResource(R.string.users_status_active)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (locked) TextButton(onClick = onUnlock) { Text(stringResource(R.string.users_unlock)) }
                TextButton(onClick = onReset) { Text(stringResource(R.string.users_reset_password)) }
                if (!isSelf) {
                    TextButton(onClick = onToggleActive) {
                        Text(stringResource(if (user.active) R.string.users_disable else R.string.users_enable))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddUserDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, Role, String, (UserOpResult) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(Role.STAFF) }
    var errorText by remember { mutableStateOf<com.computerworld.app.auth.UserError?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.users_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.lowercase().filter { c -> !c.isWhitespace() } },
                    label = { Text(stringResource(R.string.field_username)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text(stringResource(R.string.users_initial_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.users_role), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                    FilterChip(
                        selected = role == Role.MANAGER, onClick = { role = Role.MANAGER },
                        label = { Text(stringResource(R.string.role_manager)) }, colors = colors
                    )
                    FilterChip(
                        selected = role == Role.STAFF, onClick = { role = Role.STAFF },
                        label = { Text(stringResource(R.string.role_staff)) }, colors = colors
                    )
                }
                errorText?.let {
                    Text(userErrorText(it), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                errorText = null
                onCreate(name, username, role, password) { result ->
                    if (result is UserOpResult.Error) errorText = result.error
                }
            }) { Text(stringResource(R.string.button_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) }
        }
    )
}

@Composable
private fun ResetPasswordDialog(
    user: UserEntity,
    onDismiss: () -> Unit,
    onReset: (String, (UserOpResult) -> Unit) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<com.computerworld.app.auth.UserError?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.users_reset_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text(stringResource(R.string.users_new_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.users_reset_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                errorText?.let { Text(userErrorText(it), color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                errorText = null
                onReset(password) { result ->
                    if (result is UserOpResult.Error) errorText = result.error
                }
            }) { Text(stringResource(R.string.button_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) }
        }
    )
}
