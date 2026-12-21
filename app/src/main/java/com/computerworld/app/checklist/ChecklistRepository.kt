package com.computerworld.app.checklist

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Documents a customer should bring, per category. Read from assets/doc_checklists.txt
 * (lines of "Category|Document"; the category "*" is the default list).
 * This is a general guide: requirements change, so staff should confirm on the official portal.
 */
@Singleton
class ChecklistRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val map: Map<String, List<String>> by lazy { load() }

    private fun load(): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        try {
            context.assets.open("doc_checklists.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val i = line.indexOf('|')
                    if (i <= 0) continue
                    val cat = line.substring(0, i).trim().lowercase()
                    val doc = line.substring(i + 1).trim()
                    if (doc.isNotEmpty()) out.getOrPut(cat) { ArrayList() }.add(doc)
                }
            }
        } catch (e: Exception) {
            // Missing or unreadable file: no checklists, the app keeps working.
        }
        return out
    }

    /** Documents for [category], or the default list when the category has none. Empty if nothing is defined. */
    fun forCategory(category: String): List<String> =
        map[category.trim().lowercase()] ?: map["*"] ?: emptyList()
}
