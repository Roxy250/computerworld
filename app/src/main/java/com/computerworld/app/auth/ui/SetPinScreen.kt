@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.auth.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.R
import com.computerworld.app.auth.UserError
import com.computerworld.app.auth.UserOpResult

/** Shown right after a first password login so the user can use a quick PIN from then on. */
@Composable
fun SetPinScreen(
    onDone: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel()
) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var errorKind by remember { mutableStateOf<UserError?>(null) }
    val differ = stringResource(R.string.err_pins_differ)

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.setpin_title)) }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.setpin_intro), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = pin, onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text(stringResource(R.string.field_pin)) },
                singleLine = true, enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pin2, onValueChange = { pin2 = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text(stringResource(R.string.field_pin_confirm)) },
                singleLine = true, enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            val shown = error ?: errorKind?.let { userErrorText(it) }
            if (shown != null) {
                Spacer(Modifier.height(8.dp))
                Text(shown, color = MaterialTheme.colorScheme.error)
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
                    if (pin != pin2) {
                        error = differ
                    } else {
                        viewModel.setInitialPin(pin) { result ->
                            when (result) {
                                UserOpResult.Ok -> onDone()
                                is UserOpResult.Error -> errorKind = result.error
                            }
                        }
                    }
                }
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.button_save_pin))
            }
        }
    }
}
