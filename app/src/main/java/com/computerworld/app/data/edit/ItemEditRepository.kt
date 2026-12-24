package com.computerworld.app.data.edit

import com.computerworld.app.auth.AuditLogger
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.core.Config
import com.computerworld.app.core.RemoteFetcher
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.ItemDao
import com.computerworld.app.data.local.ItemEntity
import com.computerworld.app.data.local.ItemStore
import com.computerworld.app.data.local.ItemTypes
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class EditError {
    NOT_LOGGED_IN,
    NOT_ALLOWED,
    ITEM_NOT_FOUND,
    INVALID_PRICE,
    INVALID_BARCODE,
    INVALID_NAME,
    INVALID_CATEGORY,
    INVALID_COST,
    INVALID_TEXT,
    NO_FREE_ID,
    DUPLICATE_ITEM,
    BARCODE_IN_USE,
    NOT_CONFIGURED,
    NETWORK,
    SERVER,
    REJECTED
}

sealed interface EditResult {
    data object Success : EditResult
    data object NoChange : EditResult
    data class Failure(val error: EditError, val detail: String = "") : EditResult
}

/** What the add/edit form produces. Money is in paise. */
data class ItemDraft(
    val type: String,
    val category: String,
    val name: String,
    val details: String,
    val pricePaise: Long,
    val priceNote: String,
    val costPaise: Long,
    val barcode: String
)

private sealed interface Reply {
    data class Ok(val body: JsonObject) : Reply
    data class Fail(val failure: EditResult.Failure) : Reply
}

/**
 * Changes a price and/or barcode. The change is written to the Google Sheet first (through the
 * Apps Script) and only if that works is the phone's own copy updated, so phones never disagree
 * with the sheet. Needs internet. Permission is checked here, not just in the UI.
 */
@Singleton
class ItemEditRepository @Inject constructor(
    private val auth: AuthManager,
    private val itemDao: ItemDao,
    private val itemStore: ItemStore,
    private val fetcher: RemoteFetcher,
    private val audit: AuditLogger
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * @param newPricePaise null = do not change the price
     * @param newBarcode null = do not change the barcode, "" = remove the barcode
     */
    suspend fun update(itemId: Int, newPricePaise: Long?, newBarcode: String?): EditResult {
        val session = auth.session.value ?: return EditResult.Failure(EditError.NOT_LOGGED_IN)
        val item = itemDao.byId(itemId) ?: return EditResult.Failure(EditError.ITEM_NOT_FOUND)

        val code = newBarcode?.trim()
        val priceChanged = newPricePaise != null && newPricePaise != item.pricePaise
        val barcodeChanged = code != null && code != item.barcode
        if (!priceChanged && !barcodeChanged) return EditResult.NoChange

        if (priceChanged) {
            if (auth.sessionWith(Permission.EDIT_PRICES) == null) {
                return EditResult.Failure(EditError.NOT_ALLOWED)
            }
            if (newPricePaise!! < 0 || newPricePaise > MAX_PRICE_PAISE) {
                return EditResult.Failure(EditError.INVALID_PRICE)
            }
        }
        if (barcodeChanged) {
            if (auth.sessionWith(Permission.ASSIGN_BARCODES) == null) {
                return EditResult.Failure(EditError.NOT_ALLOWED)
            }
            if (code!!.isNotEmpty()) {
                if (code.length !in 4..64 || code.any { it.isWhitespace() || it.isISOControl() }) {
                    return EditResult.Failure(EditError.INVALID_BARCODE)
                }
                val other = itemDao.findByBarcode(code)
                if (other != null && other.id != itemId) {
                    return EditResult.Failure(EditError.BARCODE_IN_USE, other.name)
                }
            }
        }
        if (!Config.scriptReady()) return EditResult.Failure(EditError.NOT_CONFIGURED)

        val request = buildJsonObject {
            put("token", Config.SCRIPT_TOKEN)
            put("action", "update_item")
            put("id", itemId)
            put("user", session.displayName)
            if (priceChanged) put("price", newPricePaise!! / 100.0)
            if (barcodeChanged) put("barcode", code!!)
        }

        val reply: JsonObject = try {
            val r = fetcher.postJson(Config.SCRIPT_URL, request.toString())
            if (!r.isSuccess) return EditResult.Failure(EditError.SERVER, r.code.toString())
            if (r.looksLikeHtml) {
                return EditResult.Failure(
                    EditError.REJECTED,
                    "The script link did not answer. Check the web app is deployed for 'Anyone'."
                )
            }
            json.parseToJsonElement(r.body).jsonObject
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return EditResult.Failure(EditError.NETWORK)
        } catch (e: Exception) {
            return EditResult.Failure(EditError.REJECTED, e.message.orEmpty())
        }

        val ok = reply["ok"]?.jsonPrimitive?.booleanOrNull == true
        if (!ok) {
            val error = reply["error"]?.jsonPrimitive?.contentOrNull.orEmpty()
            return when (error) {
                "barcode_in_use" -> EditResult.Failure(EditError.BARCODE_IN_USE)
                "item_not_found" -> EditResult.Failure(EditError.ITEM_NOT_FOUND)
                "bad_price" -> EditResult.Failure(EditError.INVALID_PRICE)
                "bad_barcode" -> EditResult.Failure(EditError.INVALID_BARCODE)
                else -> EditResult.Failure(EditError.REJECTED, error)
            }
        }

        // The sheet accepted it: now update this phone's copy and write the audit trail.
        if (priceChanged) {
            itemStore.setPrice(itemId, newPricePaise!!)
            audit.log(
                session.displayName,
                "PRICE_CHANGE",
                "#${item.id} ${item.name} ${item.details}: ${formatRupees(item.pricePaise)} -> ${formatRupees(newPricePaise)}"
            )
        }
        if (barcodeChanged) {
            itemStore.setBarcode(itemId, code!!)
            audit.log(
                session.displayName,
                "BARCODE_CHANGE",
                "#${item.id} ${item.name} ${item.details}: '${item.barcode}' -> '$code'"
            )
        }
        return EditResult.Success
    }

    // ------------------------------------------------------------ add / edit / remove whole items

    /** Adds a new product or service. The sheet picks the permanent ID. */
    suspend fun add(draft: ItemDraft): EditResult {
        val session = requireManager() ?: return notAllowed()
        validate(draft, null)?.let { return it }
        if (!Config.scriptReady()) return EditResult.Failure(EditError.NOT_CONFIGURED)

        val request = buildJsonObject {
            put("token", Config.SCRIPT_TOKEN)
            put("action", "add_item")
            put("user", session.displayName)
            put("type", draft.type)
            put("category", draft.category.trim())
            put("name", draft.name.trim())
            put("details", draft.details.trim())
            put("price", draft.pricePaise / 100.0)
            put("price_note", draft.priceNote.trim())
            put("cost_price", draft.costPaise / 100.0)
            put("barcode", draft.barcode.trim())
        }
        val body = when (val r = call(request)) {
            is Reply.Fail -> return r.failure
            is Reply.Ok -> r.body
        }
        val newId = body["id"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.toInt()
            ?: return EditResult.Failure(EditError.REJECTED, "The sheet did not return an id.")

        val entity = ItemEntity(
            id = newId,
            type = draft.type,
            category = draft.category.trim(),
            name = draft.name.trim(),
            details = draft.details.trim(),
            pricePaise = draft.pricePaise,
            priceNote = draft.priceNote.trim(),
            costPaise = draft.costPaise,
            stock = 0,
            active = true,
            barcode = draft.barcode.trim()
        )
        itemStore.upsert(entity)
        audit.log(session.displayName, "ITEM_ADD", "#$newId ${entity.name} ${entity.details} (${entity.category}) ${formatRupees(entity.pricePaise)}")
        return EditResult.Success
    }

    /** Changes any field of an existing item (not its type or id). */
    suspend fun edit(itemId: Int, draft: ItemDraft): EditResult {
        val session = requireManager() ?: return notAllowed()
        val item = itemDao.byId(itemId) ?: return EditResult.Failure(EditError.ITEM_NOT_FOUND)
        validate(draft, itemId)?.let { return it }

        val updated = item.copy(
            category = draft.category.trim(),
            name = draft.name.trim(),
            details = draft.details.trim(),
            pricePaise = draft.pricePaise,
            priceNote = draft.priceNote.trim(),
            costPaise = draft.costPaise,
            barcode = draft.barcode.trim()
        )
        if (updated == item) return EditResult.NoChange
        if (!Config.scriptReady()) return EditResult.Failure(EditError.NOT_CONFIGURED)

        val request = buildJsonObject {
            put("token", Config.SCRIPT_TOKEN)
            put("action", "edit_item")
            put("id", itemId)
            put("user", session.displayName)
            put("category", updated.category)
            put("name", updated.name)
            put("details", updated.details)
            put("price", updated.pricePaise / 100.0)
            put("price_note", updated.priceNote)
            put("cost_price", updated.costPaise / 100.0)
            put("barcode", updated.barcode)
        }
        when (val r = call(request)) {
            is Reply.Fail -> return r.failure
            is Reply.Ok -> Unit
        }
        itemStore.upsert(updated)

        val changes = ArrayList<String>()
        if (item.name != updated.name) changes.add("name '${item.name}' -> '${updated.name}'")
        if (item.details != updated.details) changes.add("details '${item.details}' -> '${updated.details}'")
        if (item.category != updated.category) changes.add("category '${item.category}' -> '${updated.category}'")
        if (item.pricePaise != updated.pricePaise) changes.add("price ${formatRupees(item.pricePaise)} -> ${formatRupees(updated.pricePaise)}")
        if (item.priceNote != updated.priceNote) changes.add("note '${item.priceNote}' -> '${updated.priceNote}'")
        if (item.costPaise != updated.costPaise) changes.add("cost ${formatRupees(item.costPaise)} -> ${formatRupees(updated.costPaise)}")
        if (item.barcode != updated.barcode) changes.add("barcode '${item.barcode}' -> '${updated.barcode}'")
        audit.log(session.displayName, "ITEM_EDIT", "#${item.id} ${item.name}: " + changes.joinToString("; "))
        return EditResult.Success
    }

    /** Hides an item from the lists. It is never deleted: old bills still refer to its id. */
    suspend fun remove(itemId: Int): EditResult {
        val session = requireManager() ?: return notAllowed()
        val item = itemDao.byId(itemId) ?: return EditResult.Failure(EditError.ITEM_NOT_FOUND)
        if (!item.active) return EditResult.NoChange
        if (!Config.scriptReady()) return EditResult.Failure(EditError.NOT_CONFIGURED)

        val request = buildJsonObject {
            put("token", Config.SCRIPT_TOKEN)
            put("action", "edit_item")
            put("id", itemId)
            put("user", session.displayName)
            put("active", 0)
        }
        when (val r = call(request)) {
            is Reply.Fail -> return r.failure
            is Reply.Ok -> Unit
        }
        itemStore.upsert(item.copy(active = false))
        audit.log(session.displayName, "ITEM_REMOVE", "#${item.id} ${item.name} ${item.details}")
        return EditResult.Success
    }

    private suspend fun requireManager() = auth.sessionWith(Permission.MANAGE_ITEMS)

    private fun notAllowed(): EditResult.Failure =
        EditResult.Failure(if (auth.session.value == null) EditError.NOT_LOGGED_IN else EditError.NOT_ALLOWED)

    private suspend fun validate(draft: ItemDraft, selfId: Int?): EditResult.Failure? {
        if (draft.type != ItemTypes.SERVICE && draft.type != ItemTypes.SALE) {
            return EditResult.Failure(EditError.REJECTED, "Unknown type.")
        }
        if (draft.name.trim().isEmpty() || draft.name.trim().length > 100) return EditResult.Failure(EditError.INVALID_NAME)
        if (draft.category.trim().isEmpty() || draft.category.trim().length > 60) return EditResult.Failure(EditError.INVALID_CATEGORY)
        if (draft.details.trim().length > 200 || draft.priceNote.trim().length > 60) return EditResult.Failure(EditError.INVALID_TEXT)
        if (draft.pricePaise < 0 || draft.pricePaise > MAX_PRICE_PAISE) return EditResult.Failure(EditError.INVALID_PRICE)
        if (draft.costPaise < 0 || draft.costPaise > MAX_PRICE_PAISE) return EditResult.Failure(EditError.INVALID_COST)
        val code = draft.barcode.trim()
        if (code.isNotEmpty()) {
            if (code.length !in 4..64 || code.any { it.isWhitespace() || it.isISOControl() }) {
                return EditResult.Failure(EditError.INVALID_BARCODE)
            }
            val other = itemDao.findByBarcode(code)
            if (other != null && other.id != selfId) return EditResult.Failure(EditError.BARCODE_IN_USE, other.name)
        }
        return null
    }

    private suspend fun call(request: JsonObject): Reply {
        val reply: JsonObject = try {
            val r = fetcher.postJson(Config.SCRIPT_URL, request.toString())
            if (!r.isSuccess) return Reply.Fail(EditResult.Failure(EditError.SERVER, r.code.toString()))
            if (r.looksLikeHtml) {
                return Reply.Fail(
                    EditResult.Failure(
                        EditError.REJECTED,
                        "The script link did not answer. Check the web app is deployed for 'Anyone'."
                    )
                )
            }
            json.parseToJsonElement(r.body).jsonObject
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return Reply.Fail(EditResult.Failure(EditError.NETWORK))
        } catch (e: Exception) {
            return Reply.Fail(EditResult.Failure(EditError.REJECTED, e.message.orEmpty()))
        }
        val ok = reply["ok"]?.jsonPrimitive?.booleanOrNull == true
        if (ok) return Reply.Ok(reply)
        val error = reply["error"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val failure = when (error) {
            "barcode_in_use" -> EditResult.Failure(EditError.BARCODE_IN_USE)
            "item_not_found" -> EditResult.Failure(EditError.ITEM_NOT_FOUND)
            "bad_price" -> EditResult.Failure(EditError.INVALID_PRICE)
            "bad_cost" -> EditResult.Failure(EditError.INVALID_COST)
            "bad_barcode" -> EditResult.Failure(EditError.INVALID_BARCODE)
            "bad_name" -> EditResult.Failure(EditError.INVALID_NAME)
            "bad_category" -> EditResult.Failure(EditError.INVALID_CATEGORY)
            "bad_details", "bad_note" -> EditResult.Failure(EditError.INVALID_TEXT)
            "no_free_id" -> EditResult.Failure(EditError.NO_FREE_ID)
            "duplicate_item" -> EditResult.Failure(EditError.DUPLICATE_ITEM)
            else -> EditResult.Failure(EditError.REJECTED, error)
        }
        return Reply.Fail(failure)
    }

    private companion object {
        const val MAX_PRICE_PAISE = 100_000_000L // ₹10 lakh sanity limit
    }
}
