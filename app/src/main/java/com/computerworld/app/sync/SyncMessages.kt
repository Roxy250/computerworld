package com.computerworld.app.sync

import android.content.Context
import com.computerworld.app.R

fun SyncOutcome.toUserMessage(context: Context): String = when (this) {
    is SyncOutcome.Updated -> context.getString(R.string.sync_updated, version, count)
    is SyncOutcome.UpToDate -> context.getString(R.string.sync_up_to_date, version)
    is SyncOutcome.Failed -> syncErrorMessage(context, kind, detail)
    SyncOutcome.Busy -> context.getString(R.string.sync_busy)
}

fun syncErrorMessage(context: Context, kind: SyncErrorKind, detail: String): String = when (kind) {
    SyncErrorKind.NETWORK -> context.getString(R.string.sync_failed_network)
    SyncErrorKind.SERVER -> context.getString(R.string.sync_failed_server, detail)
    SyncErrorKind.INVALID_DATA -> context.getString(R.string.sync_failed_invalid, detail)
    SyncErrorKind.LICENSE_BLOCKED -> context.getString(R.string.sync_failed_license)
    SyncErrorKind.NOT_CONFIGURED -> context.getString(R.string.sync_failed_not_configured)
}

fun syncErrorMessage(context: Context, kindName: String, detail: String): String? {
    val kind = runCatching { SyncErrorKind.valueOf(kindName) }.getOrNull() ?: return null
    return syncErrorMessage(context, kind, detail)
}
