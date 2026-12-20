package com.computerworld.app.sync

enum class SyncErrorKind { NETWORK, SERVER, INVALID_DATA, LICENSE_BLOCKED, NOT_CONFIGURED }

sealed interface SyncOutcome {
    data class Updated(val version: Int, val count: Int) : SyncOutcome
    data class UpToDate(val version: Int) : SyncOutcome
    data class Failed(val kind: SyncErrorKind, val detail: String = "") : SyncOutcome
    data object Busy : SyncOutcome
}
