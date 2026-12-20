package com.computerworld.app.core

import java.net.URLEncoder

/**
 * ONE place for everything you must fill in. See README.md for how to get each link.
 */
object Config {

    /** Published-to-web CSV link of the "items" tab (used when SCRIPT_URL is not set). */
    const val ITEMS_CSV_URL = 
        "https://docs.google.com/spreadsheets/d/e/2PACX-1vQuJJN6WYHLdbrfH1XGVvutUV8wx09cGzDKzhNN5MBHoNYzom2hY6pH2mWP69H9OWawkcH1D_xUCYPS/pub?gid=885478742&single=true&output=csv"

    /** Published-to-web CSV link of the "meta" tab (used when SCRIPT_URL is not set). */
    const val META_CSV_URL = 
        "https://docs.google.com/spreadsheets/d/e/2PACX-1vQuJJN6WYHLdbrfH1XGVvutUV8wx09cGzDKzhNN5MBHoNYzom2hY6pH2mWP69H9OWawkcH1D_xUCYPS/pub?gid=2129661088&single=true&output=csv"

    /** Direct-download link of key.json, e.g. https://drive.google.com/uc?export=download&id=FILE_ID */
    const val KEY_JSON_URL =
        "https://drive.google.com/uc?export=download&id=1dhWVxa2DvOWEZGdfO2rx4WaHNLw--Rao"

    /**
     * Google Apps Script web app link (ends with /exec). When set, the app reads prices from it
     * and Admin/Manager can change prices and barcodes from the app. See README.md, part 4.
     */
    const val SCRIPT_URL = "PASTE_SCRIPT_URL_HERE"

    /** Must be exactly the same text as TOKEN at the top of Code.gs. */
    const val SCRIPT_TOKEN = "PASTE_SCRIPT_TOKEN_HERE"

    /** Used on the "Access disabled" screen when key.json cannot be read. Include country code. */
    const val FALLBACK_CONTACT = "+910000000000"

    /** Days the app keeps working offline after the last successful license check. */
    const val GRACE_DAYS = 14

    /** Background price sync interval. */
    const val SYNC_INTERVAL_DAYS = 7L

    /** Largest file the app will download (protects against wrong links). */
    const val MAX_DOWNLOAD_BYTES = 2L * 1024 * 1024

    fun isConfigured(url: String): Boolean = url.startsWith("https://") && !url.contains("PASTE_")

    fun scriptReady(): Boolean = isConfigured(SCRIPT_URL) &&
        SCRIPT_TOKEN.isNotBlank() && !SCRIPT_TOKEN.contains("PASTE_")

    /** URL for a read action of the Apps Script ("meta" or "items"). */
    fun scriptReadUrl(action: String): String =
        SCRIPT_URL + "?action=" + action + "&t=" + URLEncoder.encode(SCRIPT_TOKEN, "UTF-8")
}
