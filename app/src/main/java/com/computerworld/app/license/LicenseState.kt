package com.computerworld.app.license

enum class BlockReason {
    KEY_MISSING,
    INACTIVE,
    EXPIRED,
    UPDATE_REQUIRED,
    CLOCK_TAMPERED,
    GRACE_EXPIRED,
    NEEDS_FIRST_CHECK,
    NOT_CONFIGURED
}

sealed interface LicenseState {
    data object Checking : LicenseState

    data class Allowed(
        /** Announcement text from key.json, may be blank. */
        val message: String,
        val expiresOn: String,
        val lastVerifiedAt: Long
    ) : LicenseState

    data class Blocked(
        val reason: BlockReason,
        val message: String,
        val contact: String
    ) : LicenseState
}
