@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.auth.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.auth.LoginResult
import com.computerworld.app.auth.UserError
import com.computerworld.app.auth.UserOpResult
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.data.local.UserEntity

@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onLoggedIn: () -> Unit,
    onNeedPin: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel()
) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val all = users

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (all != null && all.isEmpty()) R.string.setup_title else R.string.login_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            when {
                all == null -> CircularProgressIndicator()
                all.isEmpty() -> SetupAdminForm(busy = busy, viewModel = viewModel, onDone = onLoggedIn)
                else -> UserLogin(
                    users = all.filter { it.active },
                    busy = busy,
                    viewModel = viewModel,
                    onLoggedIn = onLoggedIn,
                    onNeedPin = onNeedPin
                )
            }
        }
    }
}

@Composable
private fun UserLogin(
    users: List<UserEntity>,
    busy: Boolean,
    viewModel: LoginViewModel,
    onLoggedIn: () -> Unit,
    onNeedPin: () -> Unit
) {
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val selected = users.firstOrNull { it.id == selectedId }

    if (selected == null) {
        Text(stringResource(R.string.login_choose_user), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        users.forEach { user ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { selectedId = user.id },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        roleText(user.role),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    var usePin by remember(selected.id) { mutableStateOf(selected.pinHash.isNotEmpty()) }
    var secret by remember(selected.id, usePin) { mutableStateOf("") }
    var message by remember(selected.id) { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current

    fun submit() {
        if (secret.isEmpty()) return
        viewModel.login(selected.id, secret, usePin) { result ->
            when (result) {
                is LoginResult.Success -> if (result.needsPin) onNeedPin() else onLoggedIn()
                is LoginResult.WrongSecret -> {
                    secret = ""
                    message = context.getString(
                        if (usePin) R.string.login_wrong_pin else R.string.login_wrong_password,
                        result.attemptsLeft
                    )
                }
                is LoginResult.Locked -> {
                    secret = ""
                    message = context.getString(R.string.login_locked, formatDateTime(result.untilMillis))
                }
                LoginResult.Unavailable -> message = context.getString(R.string.login_unavailable)
            }
        }
    }

    Text(selected.displayName, style = MaterialTheme.typography.headlineSmall)
    Text(
        roleText(selected.role),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(16.dp))
    Text(
        stringResource(if (usePin) R.string.login_enter_pin else R.string.login_enter_password),
        style = MaterialTheme.typography.titleMedium
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = secret,
        onValueChange = { new ->
            secret = if (usePin) new.filter { it.isDigit() }.take(6) else new
        },
        label = { Text(stringResource(if (usePin) R.string.login_pin_label else R.string.login_password_label)) },
        singleLine = true,
        enabled = !busy,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (usePin) KeyboardType.NumberPassword else KeyboardType.Password,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        modifier = Modifier.fillMaxWidth()
    )
    if (message != null) {
        Spacer(Modifier.height(8.dp))
        Text(message!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = { submit() },
        enabled = !busy && secret.isNotEmpty(),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        else Text(stringResource(R.string.login_title))
    }
    if (selected.pinHash.isNotEmpty()) {
        TextButton(onClick = { usePin = !usePin; message = null }) {
            Text(stringResource(if (usePin) R.string.login_use_password else R.string.login_use_pin))
        }
    }
    TextButton(onClick = { selectedId = null; message = null }) {
        Text(stringResource(R.string.cd_back))
    }
}

@Composable
private fun SetupAdminForm(busy: Boolean, viewModel: LoginViewModel, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var password2 by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var errorKind by remember { mutableStateOf<UserError?>(null) }
    val differPasswords = stringResource(R.string.err_passwords_differ)
    val differPins = stringResource(R.string.err_pins_differ)

    Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text(stringResource(R.string.field_name)) },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = username, onValueChange = { username = it.lowercase().filter { c -> !c.isWhitespace() } },
            label = { Text(stringResource(R.string.field_username)) },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text(stringResource(R.string.field_password)) },
            singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password2, onValueChange = { password2 = it },
            label = { Text(stringResource(R.string.field_password_confirm)) },
            singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pin, onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
            label = { Text(stringResource(R.string.field_pin)) },
            singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pin2, onValueChange = { pin2 = it.filter { c -> c.isDigit() }.take(6) },
            label = { Text(stringResource(R.string.field_pin_confirm)) },
            singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
    }

    val shownError = error ?: errorKind?.let { userErrorText(it) }
    if (shownError != null) {
        Spacer(Modifier.height(8.dp))
        Text(shownError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(16.dp))
    Button(
        enabled = !busy,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        onClick = {
            error = null
            errorKind = null
            when {
                password != password2 -> error = differPasswords
                pin != pin2 -> error = differPins
                else -> viewModel.createAdmin(name, username, password, pin) { result ->
                    when (result) {
                        UserOpResult.Ok -> onDone()
                        is UserOpResult.Error -> errorKind = result.error
                    }
                }
            }
        }
    ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        else Text(stringResource(R.string.button_create))
    }
}
