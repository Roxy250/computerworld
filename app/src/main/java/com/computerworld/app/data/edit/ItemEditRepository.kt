package com.computerworld.app.data.edit

import com.computerworld.app.auth.AuditLogger
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.core.Config
import com.computerworld.app.core.RemoteFetcher
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.ItemDao
import com.computerworld.app.data.local.ItemStore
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

    private companion object {
        const val MAX_PRICE_PAISE = 100_000_000L // ₹10 lakh sanity limit
    }
}
