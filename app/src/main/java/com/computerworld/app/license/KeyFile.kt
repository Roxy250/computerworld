package com.computerworld.app.license

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** key.json in Google Drive. Missing fields fall back to the defaults below. */
@Serializable
data class KeyFile(
    val active: Boolean = true,
    /** yyyy-MM-dd, valid through the end of that day (India time). Blank = no expiry. */
    val expires: String = "",
    val message: String = "",
    val contact: String = "",
    @SerialName("min_app_version") val minAppVersion: Int = 1
)
