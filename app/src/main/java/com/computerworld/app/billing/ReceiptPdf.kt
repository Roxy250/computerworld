package com.computerworld.app.billing

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.computerworld.app.core.formatDateTime
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.BillLineEntity
import com.computerworld.app.data.local.BillStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Draws a narrow receipt (about 10 cm wide) as a one-page PDF whose height fits the content.
 * The same drawing code runs twice: first to measure the height, then to paint.
 */
object ReceiptPdf {

    private const val PAGE_W = 300
    private const val MARGIN = 16f
    private const val RIGHT = PAGE_W - MARGIN
    private const val X_QTY = 152f
    private const val X_RATE = 208f
    private const val NAME_W = X_QTY - MARGIN - 22f

    private fun paint(size: Float, bold: Boolean = false, color: Int = Color.BLACK) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    suspend fun create(
        context: Context,
        bill: BillEntity,
        lines: List<BillLineEntity>,
        shopName: String,
        shopPhone: String
    ): File = withContext(Dispatchers.IO) {
        val height = (draw(null, bill, lines, shopName, shopPhone) + 20f).toInt().coerceAtLeast(200)

        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, height, 1).create())
            page.canvas.drawColor(Color.WHITE)
            draw(page.canvas, bill, lines, shopName, shopPhone)
            doc.finishPage(page)

            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            // Keep the cache small: remove receipts older than 3 days.
            val cutoff = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000
            dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }

            val file = File(dir, safeName(bill.billNumber) + ".pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }

    private fun safeName(s: String): String = s.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { "bill" }

    /** Draws on [c] (or only measures when null) and returns the y position after the last line. */
    private fun draw(
        c: Canvas?,
        bill: BillEntity,
        lines: List<BillLineEntity>,
        shopName: String,
        shopPhone: String
    ): Float {
        val title = paint(16f, bold = true)
        val normal = paint(10f)
        val bold = paint(10f, bold = true)
        val small = paint(8.5f, color = Color.DKGRAY)
        val big = paint(12f, bold = true)
        val line = Paint().apply { color = Color.GRAY; strokeWidth = 0.7f }

        var y = 26f

        fun center(text: String, p: Paint) {
            c?.drawText(text, (PAGE_W - p.measureText(text)) / 2f, y, p)
        }
        fun left(text: String, p: Paint) {
            c?.drawText(text, MARGIN, y, p)
        }
        fun right(text: String, p: Paint, x: Float = RIGHT) {
            c?.drawText(text, x - p.measureText(text), y, p)
        }
        fun rule() {
            c?.drawLine(MARGIN, y, RIGHT, y, line)
        }

        val shop = shopName.ifBlank { "Computer World" }
        for (part in wrap(shop, title, PAGE_W - 2 * MARGIN)) {
            center(part, title)
            y += 20f
        }
        if (shopPhone.isNotBlank()) {
            center("Ph: $shopPhone", normal)
            y += 14f
        }
        y += 2f
        rule()
        y += 14f

        left("Bill: ${bill.billNumber}", bold)
        y += 13f
        left(formatDateTime(bill.createdAt), normal)
        y += 13f
        if (bill.customerName.isNotBlank()) {
            left("Customer: ${bill.customerName}", normal)
            y += 13f
        }
        if (bill.customerPhone.isNotBlank()) {
            left("Phone: ${bill.customerPhone}", normal)
            y += 13f
        }
        if (bill.status == BillStatus.CANCELLED) {
            y += 4f
            center("*** CANCELLED ***", big)
            y += 16f
        }
        y += 2f
        rule()
        y += 13f

        left("Item", bold)
        right("Qty", bold, X_QTY)
        right("Rate", bold, X_RATE)
        right("Amount", bold)
        y += 6f
        rule()
        y += 14f

        for (l in lines) {
            val nameLines = wrap(l.name, normal, NAME_W)
            var first = true
            for (part in nameLines) {
                left(part, normal)
                if (first) {
                    right(l.qty.toString(), normal, X_QTY)
                    right(plain(l.unitPaise), normal, X_RATE)
                    right(plain(l.lineTotalPaise), normal)
                    first = false
                }
                y += 12f
            }
            if (l.details.isNotBlank()) {
                for (part in wrap(l.details, small, NAME_W + 20f).take(2)) {
                    left(part, small)
                    y += 10.5f
                }
            }
            y += 4f
        }

        rule()
        y += 15f

        fun row(label: String, value: String, p: Paint) {
            left(label, p)
            right(value, p)
            y += 15f
        }
        if (bill.discountPaise > 0) {
            row("Subtotal", formatRupees(bill.subtotalPaise), normal)
            row("Discount", "-" + formatRupees(bill.discountPaise), normal)
        }
        row("TOTAL", formatRupees(bill.totalPaise), big)
        if (bill.paidCashPaise > 0) row("Paid (cash)", formatRupees(bill.paidCashPaise), normal)
        if (bill.paidUpiPaise > 0) row("Paid (UPI)", formatRupees(bill.paidUpiPaise), normal)
        if (bill.duePaise > 0) row("DUE", formatRupees(bill.duePaise), bold)

        y += 2f
        rule()
        y += 14f
        left("Served by: ${bill.userName}", small)
        y += 14f
        center("Thank you! Visit again.", normal)
        y += 6f
        return y
    }

    /** Amounts inside the table: no rupee sign, saves width. */
    private fun plain(paise: Long): String {
        val s = formatRupees(paise)
        return s.removePrefix("₹")
    }

    private fun wrap(text: String, p: Paint, maxWidth: Float): List<String> {
        val out = ArrayList<String>()
        var rest = text.trim()
        if (rest.isEmpty()) return listOf("")
        while (rest.isNotEmpty()) {
            val fit = p.breakText(rest, true, maxWidth, null)
            if (fit >= rest.length) {
                out.add(rest)
                break
            }
            var cut = fit.coerceAtLeast(1)
            val space = rest.lastIndexOf(' ', cut)
            if (space > 0) cut = space
            out.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        return out
    }
}
