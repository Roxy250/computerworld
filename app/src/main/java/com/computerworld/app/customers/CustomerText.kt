package com.computerworld.app.customers

import android.content.Context
import com.computerworld.app.R

fun customerErrorText(context: Context, error: CustomerError): String = context.getString(
    when (error) {
        CustomerError.NOT_ALLOWED -> R.string.bill_err_not_allowed
        CustomerError.NOT_FOUND -> R.string.cust_err_not_found
        CustomerError.NAME_EMPTY -> R.string.cust_err_name
        CustomerError.PHONE_INVALID -> R.string.bill_err_phone
        CustomerError.PHONE_IN_USE -> R.string.cust_err_phone_in_use
        CustomerError.AMOUNT_INVALID -> R.string.cust_err_amount
        CustomerError.TOO_MUCH -> R.string.cust_err_too_much
        CustomerError.REASON_NEEDED -> R.string.cancel_reason_short
        CustomerError.ALREADY_VOIDED -> R.string.cust_err_already_voided
    }
)
