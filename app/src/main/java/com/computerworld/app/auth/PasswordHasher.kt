package com.computerworld.app.auth

import at.favre.lib.crypto.bcrypt.BCrypt

/** bcrypt with a random salt per hash. Never store or log the plain password/PIN. */
object PasswordHasher {
    private const val COST = 11

    fun hash(secret: String): String =
        BCrypt.withDefaults().hashToString(COST, secret.toCharArray())

    fun verify(secret: String, hash: String): Boolean {
        if (hash.isEmpty()) return false
        return try {
            BCrypt.verifyer().verify(secret.toCharArray(), hash).verified
        } catch (e: Exception) {
            false
        }
    }
}
