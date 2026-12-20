package com.computerworld.app.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Small encrypted key-value store (Android Keystore backed) for license state.
 * If the keystore is damaged (rare, some phones after restore/OS update) the file is
 * recreated, which simply forces one online license check.
 */
@Singleton
class SecureStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences by lazy { createPrefs() }

    private fun createPrefs(): SharedPreferences {
        fun build(): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
        return try {
            build()
        } catch (e: Exception) {
            Log.w(TAG, "Encrypted prefs failed, recreating", e)
            try {
                context.deleteSharedPreferences(FILE)
                build()
            } catch (e2: Exception) {
                Log.e(TAG, "Encrypted prefs unavailable, using plain fallback", e2)
                context.getSharedPreferences(FILE_PLAIN, Context.MODE_PRIVATE)
            }
        }
    }

    /** Server time (epoch ms) of the last conclusive license check. 0 = never verified. */
    var lastVerifiedAt: Long
        get() = prefs.getLong(K_VERIFIED, 0L)
        set(v) { prefs.edit().putLong(K_VERIFIED, v).apply() }

    /** Highest clock value seen; used to detect the phone clock moving backwards. */
    var lastSeenAt: Long
        get() = prefs.getLong(K_SEEN, 0L)
        set(v) { prefs.edit().putLong(K_SEEN, v).apply() }

    /** Raw text of the last valid key.json. */
    var keyJson: String?
        get() = prefs.getString(K_KEY, null)
        set(v) { prefs.edit().putString(K_KEY, v).apply() }

    /** True if the last conclusive check found the key file missing / access denied. */
    var keyMissing: Boolean
        get() = prefs.getBoolean(K_MISSING, false)
        set(v) { prefs.edit().putBoolean(K_MISSING, v).apply() }

    private companion object {
        const val TAG = "SecureStore"
        const val FILE = "cw_secure"
        const val FILE_PLAIN = "cw_secure_plain"
        const val K_VERIFIED = "last_verified_at"
        const val K_SEEN = "last_seen_at"
        const val K_KEY = "key_json"
        const val K_MISSING = "key_missing"
    }
}
