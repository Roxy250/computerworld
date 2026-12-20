package com.computerworld.app.sync

import java.util.Locale

data class RemoteMeta(
    val dataVersion: Int,
    val updatedOn: String,
    val shopName: String,
    val shopPhone: String
)

/** Parses the "meta" tab: header row + one data row (data_version, updated_on, shop_name, shop_phone). */
object MetaCsvParser {

    fun parse(text: String): RemoteMeta {
        val rows = try {
            CsvParser.parse(text)
        } catch (e: CsvFormatException) {
            throw DataException("meta sheet: " + (e.message ?: "unreadable"))
        }
        if (rows.size < 2) {
            throw DataException("The meta sheet needs a header row and one data row.")
        }
        val header = rows[0].map { it.trim().lowercase(Locale.ROOT) }
        val data = rows[1]
        fun cell(name: String): String {
            val i = header.indexOf(name)
            return if (i < 0) "" else data.getOrNull(i)?.trim().orEmpty()
        }
        val version = cell("data_version").removeSuffix(".0").toIntOrNull()
        if (version == null || version < 1) {
            throw DataException("meta sheet: data_version must be a whole number, 1 or more.")
        }
        return RemoteMeta(
            dataVersion = version,
            updatedOn = cell("updated_on"),
            shopName = cell("shop_name"),
            shopPhone = cell("shop_phone")
        )
    }
}
