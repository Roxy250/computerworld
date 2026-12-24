package com.computerworld.app.auth

enum class Role { ADMIN, MANAGER, STAFF }

/**
 * Permissions the Admin can switch on or off per role (Manager and Staff).
 * Admin always has everything. New permissions added in later phases get these defaults automatically.
 */
enum class Permission(private val defaultManager: Boolean, private val defaultStaff: Boolean) {
    EDIT_PRICES(true, false),
    ASSIGN_BARCODES(true, false),
    VIEW_AUDIT_LOG(false, false),
    CREATE_BILLS(true, true),
    APPLY_DISCOUNT(true, false),
    CANCEL_BILLS(false, false),
    VIEW_REPORTS(true, false),
    VIEW_CUSTOMERS(true, true),
    COLLECT_PAYMENTS(true, true),
    MANAGE_APPLICATIONS(true, true),
    MANAGE_ITEMS(false, false),
    MANAGE_STOCK(true, false),
    VIEW_PROFIT(false, false);

    fun defaultFor(role: Role): Boolean = when (role) {
        Role.ADMIN -> true
        Role.MANAGER -> defaultManager
        Role.STAFF -> defaultStaff
    }
}

data class Session(
    val userId: Long,
    val username: String,
    val displayName: String,
    val role: Role,
    /** True right after a password login when the user has no PIN yet. */
    val needsPin: Boolean
)

enum class UserError {
    NAME_EMPTY,
    USERNAME_INVALID,
    USERNAME_TAKEN,
    PASSWORD_WEAK,
    PIN_INVALID,
    WRONG_PASSWORD,
    NOT_ALLOWED
}

sealed interface UserOpResult {
    data object Ok : UserOpResult
    data class Error(val error: UserError) : UserOpResult
}

sealed interface LoginResult {
    data class Success(val needsPin: Boolean) : LoginResult
    data class WrongSecret(val attemptsLeft: Int) : LoginResult
    data class Locked(val untilMillis: Long) : LoginResult
    data object Unavailable : LoginResult
}
