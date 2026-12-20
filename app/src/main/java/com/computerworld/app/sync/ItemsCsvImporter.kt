package com.computerworld.app.sync

import com.computerworld.app.data.local.ItemEntity
import com.computerworld.app.data.local.ItemTypes
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

sealed interface ImportResult {
    data class Success(val items: List<ItemEntity>) : ImportResult
    data class Failure(val errors: List<String>) : ImportResult
}

/**
 * Parses and validates the flat "items" CSV completely in memory.
 * Nothing touches the database unless the WHOLE file is valid.
 *
 * Columns are found by header name, so column order does not matter:
 * id, type, category, name, details, price, price_note, cost_price, stock, active, barcode (optional)
 * Required: id, type, name, price.
 */
object ItemsCsvImporter {

    private val REQUIRED = listOf("id", "type", "name", "price")
    private const val MAX_ERRORS = 20

    fun parse(text: String): ImportResult {
        val rows = try {
            CsvParser.parse(text)
        } catch (e: CsvFormatException) {
            return ImportResult.Failure(listOf(e.message ?: "The file could not be read."))
        }
        if (rows.isEmpty()) return ImportResult.Failure(listOf("The file is empty."))

        val header = rows[0].map { it.trim().lowercase(Locale.ROOT) }
        val missing = REQUIRED.filter { it !in header }
        if (missing.isNotEmpty()) {
            return ImportResult.Failure(listOf("Missing column(s): " + missing.joinToString(", ")))
        }
        if (rows.size < 2) return ImportResult.Failure(listOf("The file has no items."))

        val index = HashMap<String, Int>()
        header.forEachIndexed { i, name -> if (name !in index) index[name] = i }

        val errors = ArrayList<String>()
        val items = ArrayList<ItemEntity>()
        val seenIds = HashSet<Int>()
        val seenBarcodes = HashSet<String>()

        for (r in 1 until rows.size) {
            if (errors.size >= MAX_ERRORS) break
            val row = rows[r]
            fun cell(name: String): String =
                index[name]?.let { row.getOrNull(it) }?.trim().orEmpty()

            val label = "Row $r"

            val id = cell("id").removeSuffix(".0").toIntOrNull()
            if (id == null || id <= 0) {
                errors.add("$label: id '${cell("id")}' must be a whole number above 0.")
                continue
            }
            val rowLabel = "$label (id $id)"

            val type = when (cell("type").lowercase(Locale.ROOT)) {
                "service", "services" -> ItemTypes.SERVICE
                "sale", "sales", "product", "products" -> ItemTypes.SALE
                else -> {
                    errors.add("$rowLabel: type '${cell("type")}' must be 'service' or 'sale'.")
                    continue
                }
            }
            if (type == ItemTypes.SERVICE && id !in 1..99) {
                errors.add("$rowLabel: service ids must be 1 to 99.")
                continue
            }
            if (type == ItemTypes.SALE && id < 101) {
                errors.add("$rowLabel: sale ids must start at 101.")
                continue
            }
            if (!seenIds.add(id)) {
                errors.add("$rowLabel: this id appears more than once.")
                continue
            }

            val name = cell("name")
            if (name.isEmpty()) {
                errors.add("$rowLabel: name is empty.")
                continue
            }

            var priceNote = cell("price_note")
            val priceText = cell("price")
            var pricePaise = 0L
            if (priceText.isNotEmpty()) {
                val parsed = parseMoneyToPaise(priceText)
                if (parsed != null) {
                    pricePaise = parsed
                } else if (priceNote.isEmpty()) {
                    // e.g. someone typed "No Charges" in the price column: keep it as the note
                    priceNote = priceText
                } else {
                    errors.add("$rowLabel: price '$priceText' is not a number.")
                    continue
                }
            } else if (priceNote.isEmpty()) {
                errors.add("$rowLabel: price is empty (use price_note for text such as 'No Charges').")
                continue
            }

            val costText = cell("cost_price")
            var costPaise = 0L
            if (costText.isNotEmpty()) {
                val parsedCost = parseMoneyToPaise(costText)
                if (parsedCost == null) {
                    errors.add("$rowLabel: cost_price '$costText' is not a number.")
                    continue
                }
                costPaise = parsedCost
            }

            val stockText = cell("stock").removeSuffix(".0")
            var stock = 0
            if (stockText.isNotEmpty()) {
                val parsedStock = stockText.toIntOrNull()
                if (parsedStock == null || parsedStock < 0) {
                    errors.add("$rowLabel: stock '$stockText' must be a whole number, 0 or more.")
                    continue
                }
                stock = parsedStock
            }

            val barcode = cell("barcode")
            if (barcode.length > 64) {
                errors.add("$rowLabel: barcode is longer than 64 characters.")
                continue
            }
            if (barcode.isNotEmpty() && !seenBarcodes.add(barcode)) {
                errors.add("$rowLabel: barcode '$barcode' is used by another item.")
                continue
            }

            val activeText = cell("active").lowercase(Locale.ROOT)
            val active = when (activeText) {
                "", "1", "true", "yes", "y" -> true
                "0", "false", "no", "n" -> false
                else -> {
                    errors.add("$rowLabel: active '$activeText' must be 1 or 0.")
                    continue
                }
            }

            items.add(
                ItemEntity(
                    id = id,
                    type = type,
                    category = cell("category").ifEmpty { "Other" },
                    name = name,
                    details = cell("details"),
                    pricePaise = pricePaise,
                    priceNote = priceNote,
                    costPaise = costPaise,
                    stock = stock,
                    active = active,
                    barcode = barcode
                )
            )
        }

        return if (errors.isNotEmpty()) ImportResult.Failure(errors) else ImportResult.Success(items)
    }

    /** "₹1,250.50", "Rs. 30", "30" -> paise. Returns null if not a valid non-negative amount. */
    fun parseMoneyToPaise(raw: String): Long? {
        val cleaned = raw
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("INR", "", ignoreCase = true)
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            val value = BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP)
            if (value.signum() < 0) null else value.multiply(BigDecimal(100)).longValueExact()
        } catch (e: Exception) {
            null
        }
    }
}
