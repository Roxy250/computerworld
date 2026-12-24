package com.computerworld.app.reports

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.computerworld.app.core.formatDateShort
import com.computerworld.app.core.formatRupees
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportKind { SUMMARY_PDF, BILLS_CSV, ITEMS_CSV }

/** Builds the files for sharing. They are written to cache/receipts (covered by the FileProvider). */
object ReportExport {

    fun write(context: Context, kind: ExportKind, report: Report, shopName: String): File? {
        if (!report.allowed) return null
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(report.start))
        val name = report.period.name.lowercase(Locale.US)
        return try {
            when (kind) {
                ExportKind.SUMMARY_PDF -> File(dir, "report-$name-$stamp.pdf").also { writePdf(it, report, shopName) }
                ExportKind.BILLS_CSV -> File(dir, "bills-$name-$stamp.csv").also { it.writeText(billsCsv(report), Charsets.UTF_8) }
                ExportKind.ITEMS_CSV -> File(dir, "items-$name-$stamp.csv").also { it.writeText(itemsCsv(report), Charsets.UTF_8) }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun rupees(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val a = Math.abs(paise)
        return sign + (a / 100) + "." + (a % 100).toString().padStart(2, '0')
    }

    private fun csv(value: String): String {
        // Text cells that start with = + - @ could be run as formulas by Excel: prefix a quote.
        val risky = value.isNotEmpty() &&
            (value[0] == '=' || value[0] == '+' || value[0] == '@' ||
                (value[0] == '-' && (value.length == 1 || !value[1].isDigit())))
        val safe = if (risky) "'" + value else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else {
            safe
        }
    }

    private fun row(vararg cells: String): String = cells.joinToString(",") { csv(it) } + "\r\n"

    fun billsCsv(report: Report): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val time = SimpleDateFormat("HH:mm", Locale.US)
        val sb = StringBuilder("\uFEFF")
        sb.append(row("Bill no", "Date", "Time", "Staff", "Customer", "Phone", "Status", "Subtotal", "Discount", "Total", "Cash", "UPI", "Due"))
        report.bills.sortedBy { it.createdAt }.forEach { b ->
            val d = Date(b.createdAt)
            sb.append(
                row(
                    b.billNumber, date.format(d), time.format(d), b.userName, b.customerName, b.customerPhone, b.status,
                    rupees(b.subtotalPaise), rupees(b.discountPaise), rupees(b.totalPaise),
                    rupees(b.paidCashPaise), rupees(b.paidUpiPaise), rupees(b.duePaise)
                )
            )
        }
        return sb.toString()
    }

    fun itemsCsv(report: Report): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val billsById = report.bills.associateBy { it.id }
        val sb = StringBuilder("\uFEFF")
        val head = mutableListOf("Date", "Bill no", "Type", "Category", "Item", "Details", "Qty", "Unit price", "Line total")
        if (report.canSeeProfit) {
            head.add("Cost per unit")
            head.add("Profit")
        }
        sb.append(row(*head.toTypedArray()))
        report.lines.sortedBy { billsById[it.billId]?.createdAt ?: 0L }.forEach { l ->
            val bill = billsById[l.billId]
            val cells = mutableListOf(
                if (bill == null) "" else date.format(Date(bill.createdAt)),
                bill?.billNumber ?: "",
                l.itemType, l.category, l.name, l.details,
                l.qty.toString(), rupees(l.unitPaise), rupees(l.lineTotalPaise)
            )
            if (report.canSeeProfit) {
                cells.add(if (l.costPaise > 0) rupees(l.costPaise) else "")
                cells.add(if (l.costPaise > 0) rupees(l.lineTotalPaise - l.costPaise * l.qty) else "")
            }
            sb.append(row(*cells.toTypedArray()))
        }
        return sb.toString()
    }

    private class PdfLine(val left: String, val right: String = "", val bold: Boolean = false, val gapBefore: Float = 0f)

    private fun summaryLines(report: Report, shopName: String): List<PdfLine> {
        val out = ArrayList<PdfLine>()
        out.add(PdfLine(shopName.ifBlank { "Computer World" }, bold = true))
        out.add(PdfLine(formatDateShort(report.start) + " - " + formatDateShort(report.end - 1)))
        out.add(PdfLine("Sales", formatRupees(report.totalPaise), bold = true, gapBefore = 10f))
        out.add(PdfLine("Bills", report.activeCount.toString()))
        if (report.cancelledCount > 0) out.add(PdfLine("Cancelled bills", report.cancelledCount.toString()))
        if (report.discountPaise > 0) out.add(PdfLine("Discounts given", formatRupees(report.discountPaise)))
        out.add(PdfLine("Paid in cash", formatRupees(report.cashPaise), gapBefore = 8f))
        out.add(PdfLine("Paid by UPI", formatRupees(report.upiPaise)))
        out.add(PdfLine("Credit (due)", formatRupees(report.duePaise)))
        out.add(PdfLine("Credit collected in cash", formatRupees(report.collectedCashPaise)))
        out.add(PdfLine("Credit collected by UPI", formatRupees(report.collectedUpiPaise)))
        out.add(PdfLine("Services", formatRupees(report.servicesPaise), gapBefore = 8f))
        out.add(PdfLine("Products", formatRupees(report.productsPaise)))
        if (report.extraPaise > 0) out.add(PdfLine("Extra charges", formatRupees(report.extraPaise)))
        if (report.canSeeProfit) {
            out.add(PdfLine("Profit (items with a cost price)", formatRupees(report.profitPaise), bold = true, gapBefore = 8f))
            out.add(PdfLine("Sales these figures cover", formatRupees(report.profitBasePaise)))
        }
        if (report.perUser.isNotEmpty()) {
            out.add(PdfLine("By staff", bold = true, gapBefore = 12f))
            report.perUser.forEach { out.add(PdfLine(it.name + " (" + it.count + ")", formatRupees(it.totalPaise))) }
        }
        if (report.topItems.isNotEmpty()) {
            out.add(PdfLine("Top items", bold = true, gapBefore = 12f))
            report.topItems.forEach {
                val label = if (it.details.isBlank()) it.name else it.name + " " + it.details
                out.add(PdfLine(label.take(48) + " x" + it.qty, formatRupees(it.totalPaise)))
            }
        }
        if (report.categories.isNotEmpty()) {
            out.add(PdfLine("By category", bold = true, gapBefore = 12f))
            report.categories.forEach { out.add(PdfLine(it.name, formatRupees(it.totalPaise))) }
        }
        if (report.days.size > 1) {
            out.add(PdfLine("By day", bold = true, gapBefore = 12f))
            report.days.forEach {
                out.add(PdfLine(formatDateShort(it.dayStart) + " (" + it.count + " bills)", formatRupees(it.totalPaise)))
            }
        }
        return out
    }

    private fun writePdf(file: File, report: Report, shopName: String) {
        val width = 595
        val height = 842
        val left = 40f
        val right = width - 40f
        val doc = PdfDocument()
        try {
            val normal = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = Color.BLACK; typeface = Typeface.DEFAULT }
            val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = Color.BLACK; typeface = Typeface.DEFAULT_BOLD }
            val rightNormal = Paint(normal).apply { textAlign = Paint.Align.RIGHT }
            val rightBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT }

            var pageNo = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNo).create())
            var y = 50f
            for (line in summaryLines(report, shopName)) {
                y += line.gapBefore
                if (y > height - 50f) {
                    doc.finishPage(page)
                    pageNo++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNo).create())
                    y = 50f
                }
                page.canvas.drawText(line.left, left, y, if (line.bold) bold else normal)
                if (line.right.isNotEmpty()) {
                    page.canvas.drawText(line.right, right, y, if (line.bold) rightBold else rightNormal)
                }
                y += 18f
            }
            doc.finishPage(page)
            file.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }
}
