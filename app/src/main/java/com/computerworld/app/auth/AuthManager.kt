package com.computerworld.app.auth

import android.os.SystemClock
import com.computerworld.app.data.local.PermissionDao
import com.computerworld.app.data.local.RolePermissionEntity
import com.computerworld.app.data.local.UserDao
import com.computerworld.app.data.local.UserEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Login, PIN, roles, permissions, lockout and idle auto-logout.
 * Every sensitive operation re-checks the session and the permission here (data layer),
 * so hiding a button is never the only protection.
 *
 * Honest limit: this protects against casual misuse on a shared phone. Someone who can
 * root the phone and edit the app's database is outside what a local login can stop.
 */
@Singleton
class AuthManager @Inject constructor(
    private val userDao: UserDao,
    private val permissionDao: PermissionDao,
    private val audit: AuditLogger,
    private val settings: SettingsStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    /** Permissions of the current session (empty when nobody is logged in). */
    val permissions: StateFlow<Set<Permission>> = combine(
        _session,
        permissionDao.observeAll()
    ) { s, rows ->
        when {
            s == null -> emptySet()
            s.role == Role.ADMIN -> Permission.values().toSet()
            else -> rows
                .filter { it.role == s.role.name && it.allowed }
                .mapNotNull { row -> Permission.values().firstOrNull { it.name == row.permission } }
                .toSet()
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    @Volatile
    private var lastActivity = SystemClock.elapsedRealtime()

    fun touch() {
        lastActivity = SystemClock.elapsedRealtime()
    }

    /** Inserts default permission rows that are missing (safe to call on every start). */
    suspend fun ensureDefaults() {
        val rows = ArrayList<RolePermissionEntity>()
        for (p in Permission.values()) {
            for (r in listOf(Role.MANAGER, Role.STAFF)) {
                rows.add(RolePermissionEntity(r.name, p.name, p.defaultFor(r)))
            }
        }
        permissionDao.insertAllIgnore(rows)
    }

    suspend fun hasUsers(): Boolean = userDao.count() > 0

    // ---------------------------------------------------------------- permission checks

    suspend fun hasPermission(role: Role, permission: Permission): Boolean {
        if (role == Role.ADMIN) return true
        return permissionDao.isAllowed(role.name, permission.name) ?: permission.defaultFor(role)
    }

    /**
     * Returns the current session only if the user is still active and holds [permission].
     * Repositories call this before every protected write.
     */
    suspend fun sessionWith(permission: Permission): Session? {
        val s = _session.value ?: return null
        val user = userDao.byId(s.userId)
        if (user == null || !user.active) {
            logout()
            return null
        }
        return if (hasPermission(s.role, permission)) s else null
    }

    private suspend fun adminSession(): Session? {
        val s = _session.value ?: return null
        if (s.role != Role.ADMIN) return null
        val user = userDao.byId(s.userId)
        return if (user != null && user.active && user.role == Role.ADMIN.name) s else null
    }

    // ---------------------------------------------------------------- login / logout

    suspend fun loginWithPassword(userId: Long, password: String): LoginResult =
        attempt(userId, password, usePin = false)

    suspend fun loginWithPin(userId: Long, pin: String): LoginResult =
        attempt(userId, pin, usePin = true)

    private suspend fun attempt(userId: Long, secret: String, usePin: Boolean): LoginResult =
        withContext(Dispatchers.Default) {
            val user = userDao.byId(userId)
            if (user == null || !user.active) return@withContext LoginResult.Unavailable
            val now = System.currentTimeMillis()
            if (user.lockedUntil > now) return@withContext LoginResult.Locked(user.lockedUntil)

            val hash = if (usePin) user.pinHash else user.passwordHash
            if (PasswordHasher.verify(secret, hash)) {
                userDao.update(user.copy(failedAttempts = 0, lockedUntil = 0))
                _session.value = Session(
                    userId = user.id,
                    username = user.username,
                    displayName = user.displayName,
                    role = roleOf(user),
                    needsPin = user.pinHash.isEmpty()
                )
                touch()
                audit.log(user.displayName, "LOGIN", if (usePin) "PIN" else "Password")
                LoginResult.Success(needsPin = user.pinHash.isEmpty())
            } else {
                val failed = user.failedAttempts + 1
                if (failed >= MAX_ATTEMPTS) {
                    val until = now + LOCK_MS
                    userDao.update(user.copy(failedAttempts = 0, lockedUntil = until))
                    audit.log(user.displayName, "LOCKED", "Too many wrong attempts")
                    LoginResult.Locked(until)
                } else {
                    userDao.update(user.copy(failedAttempts = failed))
                    audit.log(user.displayName, "LOGIN_FAILED", if (usePin) "PIN" else "Password")
                    LoginResult.WrongSecret(MAX_ATTEMPTS - failed)
                }
            }
        }

    fun logout() {
        val s = _session.value ?: return
        _session.value = null
        scope.launch { audit.log(s.displayName, "LOGOUT") }
    }

    /** Called regularly and on app start: logs out after the configured idle time. */
    suspend fun checkIdle() {
        val s = _session.value ?: return
        val minutes = settings.autoLockMinutes.first()
        if (minutes <= 0) return
        val idleMs = SystemClock.elapsedRealtime() - lastActivity
        if (idleMs > minutes * 60_000L) {
            _session.value = null
            audit.log(s.displayName, "AUTO_LOCK", "Idle for $minutes minutes")
        }
    }

    // ---------------------------------------------------------------- first Admin

    suspend fun createFirstAdmin(
        displayName: String,
        username: String,
        password: String,
        pin: String
    ): UserOpResult = withContext(Dispatchers.Default) {
        if (userDao.count() > 0) return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
        val name = displayName.trim()
        val uname = username.trim().lowercase()
        validateNew(name, uname, password)?.let { return@withContext UserOpResult.Error(it) }
        if (!validPin(pin)) return@withContext UserOpResult.Error(UserError.PIN_INVALID)

        val id = userDao.insert(
            UserEntity(
                username = uname,
                displayName = name,
                role = Role.ADMIN.name,
                passwordHash = PasswordHasher.hash(password),
                pinHash = PasswordHasher.hash(pin),
                active = true,
                failedAttempts = 0,
                lockedUntil = 0,
                createdAt = System.currentTimeMillis()
            )
        )
        _session.value = Session(id, uname, name, Role.ADMIN, needsPin = false)
        touch()
        audit.log(name, "ADMIN_CREATED", "First Admin account created")
        UserOpResult.Ok
    }

    // ---------------------------------------------------------------- Admin operations

    suspend fun createUser(
        displayName: String,
        username: String,
        role: Role,
        password: String
    ): UserOpResult = withContext(Dispatchers.Default) {
        val admin = adminSession() ?: return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
        if (role == Role.ADMIN) return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
        val name = displayName.trim()
        val uname = username.trim().lowercase()
        validateNew(name, uname, password)?.let { return@withContext UserOpResult.Error(it) }
        userDao.insert(
            UserEntity(
                username = uname,
                displayName = name,
                role = role.name,
                passwordHash = PasswordHasher.hash(password),
                pinHash = "",
                active = true,
                failedAttempts = 0,
                lockedUntil = 0,
                createdAt = System.currentTimeMillis()
            )
        )
        audit.log(admin.displayName, "USER_CREATED", "$name ($uname) as ${role.name}")
        UserOpResult.Ok
    }

    /** New password; the user's PIN is cleared so they set a new PIN at the next login. */
    suspend fun resetPassword(userId: Long, newPassword: String): UserOpResult =
        withContext(Dispatchers.Default) {
            val admin = adminSession() ?: return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
            if (newPassword.length < MIN_PASSWORD) {
                return@withContext UserOpResult.Error(UserError.PASSWORD_WEAK)
            }
            val user = userDao.byId(userId) ?: return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
            userDao.update(
                user.copy(
                    passwordHash = PasswordHasher.hash(newPassword),
                    pinHash = "",
                    failedAttempts = 0,
                    lockedUntil = 0
                )
            )
            audit.log(admin.displayName, "PASSWORD_RESET", user.displayName)
            UserOpResult.Ok
        }

    suspend fun unlockUser(userId: Long): UserOpResult {
        val admin = adminSession() ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        val user = userDao.byId(userId) ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        userDao.update(user.copy(failedAttempts = 0, lockedUntil = 0))
        audit.log(admin.displayName, "USER_UNLOCKED", user.displayName)
        return UserOpResult.Ok
    }

    suspend fun setUserActive(userId: Long, active: Boolean): UserOpResult {
        val admin = adminSession() ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        if (userId == admin.userId) return UserOpResult.Error(UserError.NOT_ALLOWED)
        val user = userDao.byId(userId) ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        userDao.update(user.copy(active = active))
        audit.log(admin.displayName, if (active) "USER_ENABLED" else "USER_DISABLED", user.displayName)
        return UserOpResult.Ok
    }

    suspend fun setAutoLockMinutes(minutes: Int): UserOpResult {
        val admin = adminSession() ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        settings.setAutoLockMinutes(minutes)
        audit.log(admin.displayName, "AUTO_LOCK_CHANGED", "$minutes minutes")
        return UserOpResult.Ok
    }

    suspend fun setPriceAdjustLimit(rupees: Int): UserOpResult {
        val admin = adminSession() ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        if (rupees < 0 || rupees > 10_000) return UserOpResult.Error(UserError.NOT_ALLOWED)
        settings.setPriceAdjustLimitRupees(rupees)
        audit.log(admin.displayName, "PRICE_LIMIT_CHANGED", "Staff limit Rs $rupees")
        return UserOpResult.Ok
    }

    suspend fun setBillSeries(series: String): UserOpResult {
        val admin = adminSession() ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        val clean = series.trim().uppercase()
        if (!Regex("^[A-Z0-9]{1,3}$").matches(clean)) return UserOpResult.Error(UserError.NOT_ALLOWED)
        settings.setBillSeries(clean)
        audit.log(admin.displayName, "BILL_SERIES_CHANGED", clean)
        return UserOpResult.Ok
    }

    suspend fun setPermission(role: Role, permission: Permission, allowed: Boolean): UserOpResult {
        val admin = adminSession() ?: return UserOpResult.Error(UserError.NOT_ALLOWED)
        if (role == Role.ADMIN) return UserOpResult.Error(UserError.NOT_ALLOWED)
        permissionDao.upsert(RolePermissionEntity(role.name, permission.name, allowed))
        audit.log(admin.displayName, "PERMISSION_CHANGED", "${role.name} ${permission.name} = $allowed")
        return UserOpResult.Ok
    }

    // ---------------------------------------------------------------- manager approval

    sealed interface ApprovalResult {
        data class Approved(val by: String) : ApprovalResult
        data object Wrong : ApprovalResult
        data object Blocked : ApprovalResult
    }

    @Volatile private var approverFails = 0
    @Volatile private var approverBlockedUntil = 0L

    /**
     * Checks a Manager or Admin PIN (for example to approve a price change beyond the Staff limit).
     * Five wrong tries block approvals for 5 minutes.
     */
    suspend fun verifyApproverPin(pin: String): ApprovalResult = withContext(Dispatchers.Default) {
        val now = System.currentTimeMillis()
        if (approverBlockedUntil > now) return@withContext ApprovalResult.Blocked
        val match = userDao.approvers().firstOrNull { PasswordHasher.verify(pin, it.pinHash) }
        if (match != null) {
            approverFails = 0
            ApprovalResult.Approved(match.displayName)
        } else {
            approverFails++
            val who = _session.value?.displayName ?: "-"
            if (approverFails >= MAX_ATTEMPTS) {
                approverFails = 0
                approverBlockedUntil = now + LOCK_MS
                audit.log(who, "APPROVAL_BLOCKED", "Too many wrong approver PINs")
                ApprovalResult.Blocked
            } else {
                audit.log(who, "APPROVAL_FAILED", "Wrong approver PIN")
                ApprovalResult.Wrong
            }
        }
    }

    // ---------------------------------------------------------------- own PIN

    /** Only valid right after a password login when the user has no PIN yet. */
    suspend fun setInitialPin(pin: String): UserOpResult = withContext(Dispatchers.Default) {
        val s = _session.value ?: return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
        if (!s.needsPin) return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
        if (!validPin(pin)) return@withContext UserOpResult.Error(UserError.PIN_INVALID)
        val user = userDao.byId(s.userId) ?: return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
        if (user.pinHash.isNotEmpty()) return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
        userDao.update(user.copy(pinHash = PasswordHasher.hash(pin)))
        _session.value = s.copy(needsPin = false)
        audit.log(s.displayName, "PIN_SET")
        UserOpResult.Ok
    }

    suspend fun changeOwnPin(currentPassword: String, newPin: String): UserOpResult =
        withContext(Dispatchers.Default) {
            val s = _session.value ?: return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
            if (!validPin(newPin)) return@withContext UserOpResult.Error(UserError.PIN_INVALID)
            val user = userDao.byId(s.userId) ?: return@withContext UserOpResult.Error(UserError.NOT_ALLOWED)
            if (!PasswordHasher.verify(currentPassword, user.passwordHash)) {
                audit.log(s.displayName, "PIN_CHANGE_FAILED", "Wrong password")
                return@withContext UserOpResult.Error(UserError.WRONG_PASSWORD)
            }
            userDao.update(user.copy(pinHash = PasswordHasher.hash(newPin)))
            _session.value = s.copy(needsPin = false)
            audit.log(s.displayName, "PIN_CHANGED")
            UserOpResult.Ok
        }

    // ---------------------------------------------------------------- helpers

    private suspend fun validateNew(name: String, username: String, password: String): UserError? {
        if (name.isEmpty()) return UserError.NAME_EMPTY
        if (!USERNAME_REGEX.matches(username)) return UserError.USERNAME_INVALID
        if (password.length < MIN_PASSWORD) return UserError.PASSWORD_WEAK
        if (userDao.byUsername(username) != null) return UserError.USERNAME_TAKEN
        return null
    }

    private fun validPin(pin: String): Boolean = pin.length in 4..6 && pin.all { it.isDigit() }

    private fun roleOf(user: UserEntity): Role =
        Role.values().firstOrNull { it.name == user.role } ?: Role.STAFF

    companion object {
        const val MAX_ATTEMPTS = 5
        const val LOCK_MS = 5L * 60 * 1000
        const val MIN_PASSWORD = 6
        private val USERNAME_REGEX = Regex("^[a-z0-9._]{3,20}$")
    }
}
