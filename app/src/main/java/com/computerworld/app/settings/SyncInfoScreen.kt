@file:OptIn(ExperimentalMaterial3Api::class)

package com.computerworld.app.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.computerworld.app.BuildConfig
import com.computerworld.app.R
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.license.LicenseState
import com.computerworld.app.sync.syncErrorMessage
import com.computerworld.app.sync.toUserMessage

@Composable
fun SyncInfoScreen(
    onBack: () -> Unit,
    viewModel: SyncInfoViewModel = hiltViewModel()
) {
    val info by viewModel.syncInfo.collectAsStateWithLifecycle()
    val license by viewModel.licenseState.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.syncEvents.collect { outcome ->
            snackbarHostState.showSnackbar(outcome.toUserMessage(context))
        }
    }

    val none = stringResource(R.string.value_none)
    val never = stringResource(R.string.value_never)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.info_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SectionTitle(stringResource(R.string.section_shop))
            InfoRow(stringResource(R.string.label_shop_name), info.shopName.ifBlank { none })
            InfoRow(stringResource(R.string.label_shop_phone), info.shopPhone.ifBlank { none })

            Spacer(Modifier.height(12.dp))
            SectionTitle(stringResource(R.string.section_prices))
            InfoRow(
                stringResource(R.string.label_data_version),
                if (info.dataVersion == 0) none else info.dataVersion.toString()
            )
            InfoRow(stringResource(R.string.label_updated_on), info.updatedOn.ifBlank { none })
            InfoRow(
                stringResource(R.string.label_last_checked),
                if (info.lastSyncMillis == 0L) never else formatDateTime(info.lastSyncMillis)
            )
            if (info.lastErrorKind.isNotEmpty()) {
                val errorText = syncErrorMessage(context, info.lastErrorKind, info.lastErrorDetail)
                if (errorText != null) {
                    InfoRow(stringResource(R.string.label_last_error), errorText)
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = viewModel::onRefresh,
                enabled = !syncing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    stringResource(
                        if (syncing) R.string.button_refreshing else R.string.button_refresh_now
                    )
                )
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle(stringResource(R.string.section_license))
            val allowed = license as? LicenseState.Allowed
            InfoRow(
                stringResource(R.string.label_license_status),
                if (allowed != null) stringResource(R.string.license_active) else none
            )
            if (allowed != null) {
                InfoRow(
                    stringResource(R.string.label_license_expires),
                    allowed.expiresOn.ifBlank { stringResource(R.string.license_no_expiry) }
                )
                InfoRow(
                    stringResource(R.string.label_license_verified),
                    if (allowed.lastVerifiedAt == 0L) never else formatDateTime(allowed.lastVerifiedAt)
                )
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle(stringResource(R.string.section_app))
            InfoRow(
                stringResource(R.string.label_app_version),
                BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")"
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.4f)
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.6f)
            )
        }
        HorizontalDivider()
    }
}
