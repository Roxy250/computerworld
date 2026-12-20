package com.computerworld.app.license

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.computerworld.app.R
import com.computerworld.app.core.Config

@Composable
fun CheckingScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.checking_license), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun BlockedScreen(
    state: LicenseState.Blocked,
    retrying: Boolean,
    onRetry: () -> Unit
) {
    val context = LocalContext.current
    val canRetry = state.reason != BlockReason.NOT_CONFIGURED

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.blocked_title),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                reasonText(state.reason),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            if (state.message.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    state.message,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.blocked_contact),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { dial(context, state.contact) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.button_call))
                }
                OutlinedButton(
                    onClick = { openWhatsApp(context, state.contact) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text(stringResource(R.string.button_whatsapp))
                }
            }
            if (canRetry) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onRetry,
                    enabled = !retrying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (retrying) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.button_retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun reasonText(reason: BlockReason): String = when (reason) {
    BlockReason.KEY_MISSING -> stringResource(R.string.blocked_reason_key_missing)
    BlockReason.INACTIVE -> stringResource(R.string.blocked_reason_inactive)
    BlockReason.EXPIRED -> stringResource(R.string.blocked_reason_expired)
    BlockReason.UPDATE_REQUIRED -> stringResource(R.string.blocked_reason_update_required)
    BlockReason.CLOCK_TAMPERED -> stringResource(R.string.blocked_reason_clock)
    BlockReason.GRACE_EXPIRED -> stringResource(R.string.blocked_reason_grace, Config.GRACE_DAYS)
    BlockReason.NEEDS_FIRST_CHECK -> stringResource(R.string.blocked_reason_first_check)
    BlockReason.NOT_CONFIGURED -> stringResource(R.string.blocked_reason_not_configured)
}

private fun dial(context: Context, number: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
    } catch (e: ActivityNotFoundException) {
        // No dialer on this device; nothing else to do.
    }
}

private fun openWhatsApp(context: Context, number: String) {
    var digits = number.filter { it.isDigit() }
    if (digits.length == 10) digits = "91$digits" // assume India when no country code
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")))
    } catch (e: ActivityNotFoundException) {
        // No app can open the link.
    }
}
