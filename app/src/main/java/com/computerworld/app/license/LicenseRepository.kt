package com.computerworld.app.license

import android.util.Log
import com.computerworld.app.BuildConfig
import com.computerworld.app.core.Config
import com.computerworld.app.core.RemoteFetcher
import com.computerworld.app.core.SecureStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remote license / kill switch based on key.json in Google Drive.
 *
 * Honest limits: this runs on the phone, so a determined person with tools can bypass it.
 * It is a practical deterrent, not strong DRM.
 *
 * Rules:
 *  - File missing / access denied / HTML page  -> locked (conclusive).
 *  - Network failure or broken JSON            -> NOT a missing key; allowed for GRACE_DAYS since last good check.
 *  - active=false, expired, or app too old     -> locked.
 *  - Phone clock moved backwards               -> locked until an online check re-syncs time (server Date header).
 *  - Never verified online even once           -> locked until the first successful check.
 */
@Singleton
class LicenseRepository @Inject constructor(
    private val fetcher: RemoteFetcher,
    private val secure: SecureStore
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mutex = Mutex()
    private val _state = MutableStateFlow<LicenseState>(LicenseState.Checking)
    val state: StateFlow<LicenseState> = _state.asStateFlow()

    /** Shows a result from stored data immediately (works offline). Stays "Checking" if never verified. */
    suspend fun loadCached() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_state.value is LicenseState.Checking && Config.isConfigured(Config.KEY_JSON_URL)) {
                if (secure.lastVerifiedAt != 0L) {
                    _state.value = evaluate(System.currentTimeMillis())
                }
            }
        }
    }

    /** Downloads key.json and updates [state]. Never throws for network problems. */
    suspend fun refresh(): LicenseState = withContext(Dispatchers.IO) {
        mutex.withLock { doRefresh() }
    }

    private suspend fun doRefresh(): LicenseState {
        if (!Config.isConfigured(Config.KEY_JSON_URL)) {
            // Debug builds can run without a key link; a release build must have one.
            val s: LicenseState = if (BuildConfig.DEBUG) {
                LicenseState.Allowed("", "", 0L)
            } else {
                LicenseState.Blocked(BlockReason.NOT_CONFIGURED, "", Config.FALLBACK_CONTACT)
            }
            _state.value = s
            return s
        }

        var verifiedAt: Long? = null
        try {
            val r = fetcher.fetch(Config.KEY_JSON_URL)
            val serverNow = r.serverTimeMillis ?: System.currentTimeMillis()
            when {
                r.code == 401 || r.code == 403 || r.code == 404 || r.code == 410 ||
                    (r.isSuccess && r.looksLikeHtml) -> {
                    secure.keyMissing = true
                    verifiedAt = serverNow
                }
                r.isSuccess -> {
                    if (parseKey(r.body) != null) {
                        secure.keyJson = r.body
                        secure.keyMissing = false
                        verifiedAt = serverNow
                    } else {
                        Log.w(TAG, "key.json is not valid, treating as a failed check")
                    }
                }
                else -> Log.w(TAG, "key.json check failed with HTTP ${r.code}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "key.json check failed (network)", e)
        } catch (e: Exception) {
            Log.w(TAG, "key.json check failed", e)
        }

        verifiedAt?.let {
            secure.lastVerifiedAt = it
            // Server time is the truth: this also repairs a clock that had been set far ahead.
            secure.lastSeenAt = it
        }
        val result = evaluate(verifiedAt ?: System.currentTimeMillis())
        _state.value = result
        return result
    }

    /** Pure decision from stored data and the given "now". */
    private fun evaluate(now: Long): LicenseState {
        val lastVerified = secure.lastVerifiedAt
        if (lastVerified == 0L) {
            return LicenseState.Blocked(BlockReason.NEEDS_FIRST_CHECK, "", Config.FALLBACK_CONTACT)
        }

        val key = secure.keyJson?.let { parseKey(it) }
        val contact = key?.contact?.takeIf { it.isNotBlank() } ?: Config.FALLBACK_CONTACT
        val message = key?.message.orEmpty()

        val lastSeen = secure.lastSeenAt
        if (now + CLOCK_TOLERANCE_MS < lastSeen) {
            return LicenseState.Blocked(BlockReason.CLOCK_TAMPERED, message, contact)
        }
        if (now > lastSeen) secure.lastSeenAt = now

        if (secure.keyMissing) {
            return LicenseState.Blocked(BlockReason.KEY_MISSING, message, contact)
        }
        if (key == null) {
            return LicenseState.Blocked(BlockReason.NEEDS_FIRST_CHECK, "", contact)
        }
        if (!key.active) {
            return LicenseState.Blocked(BlockReason.INACTIVE, message, contact)
        }
        if (BuildConfig.VERSION_CODE < key.minAppVersion) {
            return LicenseState.Blocked(BlockReason.UPDATE_REQUIRED, message, contact)
        }
        val expiryEnd = parseExpiryEnd(key.expires)
        if (expiryEnd != null && now > expiryEnd) {
            return LicenseState.Blocked(BlockReason.EXPIRED, message, contact)
        }
        if (now - lastVerified > Config.GRACE_DAYS * DAY_MS) {
            return LicenseState.Blocked(BlockReason.GRACE_EXPIRED, message, contact)
        }
        return LicenseState.Allowed(message, key.expires, lastVerified)
    }

    /** Returns null when the text is not a usable key file. */
    private fun parseKey(text: String): KeyFile? = try {
        val key = json.decodeFromString<KeyFile>(text.trimStart('\uFEFF'))
        val expiresOk = key.expires.isBlank() || parseExpiryEnd(key.expires) != null
        if (expiresOk) key else null
    } catch (e: Exception) {
        null
    }

    /** End of the given yyyy-MM-dd day in India time, or null if blank/invalid. */
    private fun parseExpiryEnd(date: String): Long? {
        if (date.isBlank()) return null
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
                isLenient = false
            }
            val parsed = fmt.parse(date.trim()) ?: return null
            parsed.time + DAY_MS - 1
        } catch (e: ParseException) {
            null
        }
    }

    private companion object {
        const val TAG = "LicenseRepository"
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val CLOCK_TOLERANCE_MS = 10L * 60 * 1000
    }
}
