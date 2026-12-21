package com.computerworld.app.core

import java.text.DateFormat
import java.util.Date

/** Formats paise as rupees with Indian digit grouping, e.g. 12345000 -> ₹1,23,450 */
fun formatRupees(paise: Long): String {
    val rupees = paise / 100
    val rem = (paise % 100).toInt()
    val digits = rupees.toString()
    val grouped = if (digits.length <= 3) {
        digits
    } else {
        val last3 = digits.takeLast(3)
        var rest = digits.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) {
            parts.add(0, rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        parts.joinToString(",") + "," + last3
    }
    return if (rem == 0) "₹" + grouped else "₹" + grouped + "." + rem.toString().padStart(2, '0')
}

fun formatDateTime(millis: Long): String {
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    return fmt.format(Date(millis))
}

fun formatDate(millis: Long): String =
    DateFormat.getDateInstance(DateFormat.LONG).format(Date(millis))

fun formatTime(millis: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))

fun formatDateShort(millis: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))
