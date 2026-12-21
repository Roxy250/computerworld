package com.computerworld.app.tracker

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.computerworld.app.R
import com.computerworld.app.core.formatDateShort
import com.computerworld.app.data.local.AppStatuses
import com.computerworld.app.data.local.ApplicationEntity

fun statusLabel(context: Context, status: String): String = context.getString(
    when (status) {
        AppStatuses.APPLIED -> R.string.status_applied
        AppStatuses.PROCESSING -> R.string.status_processing
        AppStatuses.READY -> R.string.status_ready
        AppStatuses.DELIVERED -> R.string.status_delivered
        AppStatuses.REJECTED -> R.string.status_rejected
        else -> R.string.status_applied
    }
)

@Composable
fun statusLabel(status: String): String = statusLabel(LocalContext.current, status)

fun appErrorText(context: Context, error: AppError): String = context.getString(
    when (error) {
        AppError.NOT_ALLOWED -> R.string.bill_err_not_allowed
        AppError.NOT_FOUND -> R.string.cust_err_not_found
        AppError.SERVICE_EMPTY -> R.string.app_err_service
        AppError.NAME_EMPTY -> R.string.cust_err_name
        AppError.PHONE_INVALID -> R.string.bill_err_phone
        AppError.REF_INVALID -> R.string.app_err_ref
        AppError.REF_LOOKS_LIKE_AADHAAR -> R.string.app_err_ref_aadhaar
        AppError.BAD_STATUS -> R.string.app_err_ref
    }
)

/** WhatsApp message for the customer, matching the application's current status. */
fun customerMessage(context: Context, app: ApplicationEntity, shopName: String, shopPhone: String): String {
    val shop = shopName.ifBlank { "Computer World" }
    val name = app.customerName.ifBlank { context.getString(R.string.cust_default_name) }
    val refPart = if (app.refNo.isBlank()) "" else " (Ref: ${app.refNo})"
    return when (app.status) {
        AppStatuses.READY -> context.getString(R.string.msg_app_ready, name, app.serviceName, refPart, shop)
        AppStatuses.DELIVERED -> context.getString(R.string.msg_app_delivered, name, app.serviceName, refPart, shop)
        AppStatuses.REJECTED -> context.getString(
            R.string.msg_app_rejected, name, app.serviceName, refPart,
            if (shopPhone.isBlank()) shop else "$shop ($shopPhone)"
        )
        else -> {
            val expected = if (app.expectedAt > 0) context.getString(R.string.msg_expected_by, formatDateShort(app.expectedAt)) else ""
            context.getString(R.string.msg_app_processing, name, app.serviceName, refPart, expected, shop)
        }
    }
}
