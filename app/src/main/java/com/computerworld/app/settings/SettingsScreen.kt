@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.computerworld.app.R
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.auth.Role
import com.computerworld.app.auth.SettingsStore
import com.computerworld.app.auth.UserError
import com.computerworld.app.auth.UserOpResult
import com.computerworld.app.auth.ui.roleText
import com.computerworld.app.auth.ui.userErrorText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val auth: AuthManager,
    settings: SettingsStore
) : ViewModel() {

    val session = auth.session
    val permissions = auth.permissions

    val autoLockMinutes: StateFlow<Int> = settings.autoLockMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsStore.DEFAULT_AUTO_LOCK_MINUTES)

    val priceLimit: StateFlow<Int> = settings.priceAdjustLimitRupees
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsStore.DEFAULT_PRICE_LIMIT_RUPEES)

    val billSeries: StateFlow<String> = settings.billSeries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsStore.DEFAULT_BILL_SERIES)

    fun setPriceLimit(text: String, onResult: (UserOpResult) -> Unit) {
        val rupees = text.trim().toIntOrNull()
        if (rupees == null) {
            onResult(UserOpResult.Error(UserError.NOT_ALLOWED))
            return
        }
        viewModelScope.launch { onResult(auth.setPriceAdjustLimit(rupees)) }
    }

    fun setBillSeries(text: String, onResult: (UserOpResult) -> Unit) {
        viewModelScope.launch { onResult(auth.setBillSeries(text)) }
    }

    fun logout() = auth.logout()

    fun setAutoLock(minutes: Int) {
        viewModelScope.launch { auth.setAutoLockMinutes(minutes) }
    }

    fun changePin(password: String, newPin: String, onResult: (UserOpResult) -> Unit) {
        viewModelScope.launch { onResult(auth.changeOwnPin(password, newPin)) }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenUsers: () -> Unit,        
    onOpenPermissions: () -> Unit,
    onOpenAudit: () -> Unit,
    onOpenSyncInfo: () -> Unit,
    onOpenDay: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val autoLock by viewModel.autoLockMinutes.collectAsStateWithLifecycle()
    val priceLimit by viewModel.priceLimit.collectAsStateWithLifecycle()
    val billSeries by viewModel.billSeries.collectAsStateWithLifecycle()
    var showLimitDialog by remember { mutableStateOf(false) }
    var showSeriesDialog by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showPinDialog by remember { mutableStateOf(false) }
    var showLockDialog by remember { mutableStateOf(false) }
    val pinChanged = stringResource(R.string.msg_pin_changed)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            SectionTitle(stringResource(R.string.section_account))
            val s = session
            if (s == null) {
                Text(
                    stringResource(R.string.settings_not_logged_in),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onLogin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(52.dp)
                ) { Text(stringResource(R.string.button_login)) }
            } else {
                Text(
                    stringResource(R.string.settings_logged_in_as, s.displayName, roleText(s.role)),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                SettingsRow(stringResource(R.string.button_change_pin), onClick = { showPinDialog = true })
                OutlinedButton(
                    onClick = {
                        viewModel.logout()
                        onBack()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(52.dp)
                ) { Text(stringResource(R.string.button_logout)) }
            }

            if (s != null && (Permission.CREATE_BILLS in permissions || Permission.VIEW_REPORTS in permissions)) {
                SectionTitle(stringResource(R.string.section_billing))
                SettingsRow(stringResource(R.string.settings_day), onOpenDay)
            }

            if (s?.role == Role.ADMIN) {
                SectionTitle(stringResource(R.string.section_admin))
                SettingsRow(stringResource(R.string.settings_users), onOpenUsers)
                SettingsRow(stringResource(R.string.settings_permissions), onOpenPermissions)
                SettingsRow(
                    stringResource(R.string.settings_auto_lock),
                    onClick = { showLockDialog = true },
                    subtitle = lockText(autoLock)
                )
                SettingsRow(
                    stringResource(R.string.settings_price_limit),
                    onClick = { showLimitDialog = true },
                    subtitle = stringResource(R.string.price_limit_value, priceLimit)
                )
                SettingsRow(
                    stringResource(R.string.settings_bill_series),
                    onClick = { showSeriesDialog = true },
                    subtitle = stringResource(R.string.bill_series_value, billSeries)
                )
            }
            if (Permission.VIEW_AUDIT_LOG in permissions) {
                SettingsRow(stringResource(R.string.settings_audit), onOpenAudit)
            }

            SectionTitle(stringResource(R.string.section_app))
            SettingsRow(stringResource(R.string.settings_sync_license), onOpenSyncInfo)
        }
    }

    if (showPinDialog) {
        ChangePinDialog(
            onDismiss = { showPinDialog = false },
            onSubmit = { password, pin, onResult ->
                viewModel.changePin(password, pin) { result ->
                    if (result == UserOpResult.Ok) {
                        showPinDialog = false
                        scope.launch { snackbar.showSnackbar(pinChanged) }
                    }
                    onResult(result)
                }
            }
        )
    }
    if (showLimitDialog) {
        SimpleInputDialog(
            title = stringResource(R.string.settings_price_limit),
            label = stringResource(R.string.field_price_limit),
            initial = priceLimit.toString(),
            keyboardType = KeyboardType.Number,
            onDismiss = { showLimitDialog = false },
            onSubmit = { text, onResult ->
                viewModel.setPriceLimit(text) { r ->
                    if (r == UserOpResult.Ok) showLimitDialog = false
                    onResult(r)
                }
            }
        )
    }
    if (showSeriesDialog) {
        SimpleInputDialog(
            title = stringResource(R.string.settings_bill_series),
            label = stringResource(R.string.field_bill_series),
            initial = billSeries,
            keyboardType = KeyboardType.Ascii,
            onDismiss = { showSeriesDialog = false },
            onSubmit = { text, onResult ->
                viewModel.setBillSeries(text) { r ->
                    if (r == UserOpResult.Ok) showSeriesDialog = false
                    onResult(r)
                }
            }
        )
    }
    if (showLockDialog) {
        AutoLockDialog(
            current = autoLock,
            onDismiss = { showLockDialog = false },
            onPick = {
                viewModel.setAutoLock(it)
                showLockDialog = false
            }
        )
    }
}

@Composable
private fun lockText(minutes: Int): String =
    if (minutes <= 0) stringResource(R.string.auto_lock_never)
    else stringResource(R.string.auto_lock_minutes, minutes)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsRow(title: String, onClick: () -> Unit, subtitle: String? = null) {
    Column {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun AutoLockDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val options = listOf(1, 2, 5, 10, 30, 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_auto_lock)) },
        text = {
            Column {
                options.forEach { minutes ->
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(minutes) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = current == minutes, onClick = { onPick(minutes) })
                        Text(lockText(minutes))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, (UserOpResult) -> Unit) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<UserError?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_pin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text(stringResource(R.string.field_current_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.field_new_pin)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(userErrorText(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = null
                onSubmit(password, pin) { result ->
                    if (result is UserOpResult.Error) error = result.error
                }
            }) { Text(stringResource(R.string.button_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}

@Composable
private fun SimpleInputDialog(
    title: String,
    label: String,
    initial: String,
    keyboardType: KeyboardType,
    onDismiss: () -> Unit,
    onSubmit: (String, (UserOpResult) -> Unit) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<UserError?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(8); error = null },
                    label = { Text(label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(userErrorText(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = null
                onSubmit(text) { result ->
                    if (result is UserOpResult.Error) error = result.error
                }
            }) { Text(stringResource(R.string.button_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_cancel)) } }
    )
}
