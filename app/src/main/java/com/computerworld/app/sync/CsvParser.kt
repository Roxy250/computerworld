package com.computerworld.app.sync

class CsvFormatException(message: String) : Exception(message)

class DataException(message: String) : Exception(message)

class HttpStatusException(val code: Int) : Exception("HTTP $code")

/** Small RFC 4180 parser: quotes, escaped quotes (""), commas and line breaks inside quotes, BOM. */
object CsvParser {

    fun parse(input: String): List<List<String>> {
        val text = input.removePrefix("\uFEFF")
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append(c)
                    ',' -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }
                    '\n' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        rows.add(row)
                        row = ArrayList()
                    }
                    '\r' -> Unit
                    else -> field.append(c)
                }
            }
            i++
        }
        if (inQuotes) {
            throw CsvFormatException("The file ends inside quoted text (it may be cut short).")
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }
}
