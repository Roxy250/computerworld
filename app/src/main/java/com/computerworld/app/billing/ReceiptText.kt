package com.computerworld.app.billing

import com.computerworld.app.core.formatDateTime
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.BillLineEntity
import com.computerworld.app.data.local.BillStatus

/** Plain-text receipt for WhatsApp (works even when the PDF cannot be attached). */
object ReceiptText {
    fun build(bill: BillEntity, lines: List<BillLineEntity>, shopName: String, shopPhone: String): String {
        val sb = StringBuilder()
        sb.append("*").append(shopName.ifBlank { "Computer World" }).append("*\n")
        if (shopPhone.isNotBlank()) sb.append("Ph: ").append(shopPhone).append('\n')
        sb.append("Bill: ").append(bill.billNumber).append('\n')
        sb.append(formatDateTime(bill.createdAt)).append('\n')
        if (bill.status == BillStatus.CANCELLED) sb.append("*** CANCELLED ***\n")
        sb.append("------------------\n")
        for (l in lines) {
            sb.append(l.name)
            sb.append("\n   ").append(l.qty).append(" x ").append(formatRupees(l.unitPaise))
            sb.append(" = ").append(formatRupees(l.lineTotalPaise)).append('\n')
        }
        sb.append("------------------\n")
        if (bill.discountPaise > 0) {
            sb.append("Subtotal: ").append(formatRupees(bill.subtotalPaise)).append('\n')
            sb.append("Discount: -").append(formatRupees(bill.discountPaise)).append('\n')
        }
        sb.append("*Total: ").append(formatRupees(bill.totalPaise)).append("*\n")
        if (bill.paidCashPaise > 0) sb.append("Paid (cash): ").append(formatRupees(bill.paidCashPaise)).append('\n')
        if (bill.paidUpiPaise > 0) sb.append("Paid (UPI): ").append(formatRupees(bill.paidUpiPaise)).append('\n')
        if (bill.duePaise > 0) sb.append("*Due: ").append(formatRupees(bill.duePaise)).append("*\n")
        sb.append("Thank you!")
        return sb.toString()
    }
}
