package com.computerworld.app.auth

import com.computerworld.app.data.local.AuditDao
import com.computerworld.app.data.local.AuditEntity
import javax.inject.Inject
import javax.inject.Singleton

/** Writes the audit trail: logins, lockouts, price/barcode changes, user and permission changes. */
@Singleton
class AuditLogger @Inject constructor(private val dao: AuditDao) {

    suspend fun log(actor: String, action: String, details: String = "") {
        dao.insert(
            AuditEntity(
                timestamp = System.currentTimeMillis(),
                actor = actor,
                action = action,
                details = details
            )
        )
    }
}
