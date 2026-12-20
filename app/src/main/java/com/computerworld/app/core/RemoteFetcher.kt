package com.computerworld.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class FetchResult(
    val code: Int,
    val body: String,
    val contentType: String?,
    /** Server clock from the HTTP Date header (trusted time), or null. */
    val serverTimeMillis: Long?
) {
    val isSuccess: Boolean get() = code in 200..299

    /** Google returns an HTML sign-in/error page when a link is wrong or not public. */
    val looksLikeHtml: Boolean
        get() = contentType?.contains("text/html", ignoreCase = true) == true ||
            body.take(200).trimStart { it.isWhitespace() || it == '\uFEFF' }.startsWith("<")
}

@Singleton
class RemoteFetcher @Inject constructor(private val client: OkHttpClient) {

    /**
     * Downloads [url] as text. Throws IOException for network problems.
     * HTTP error codes are returned in [FetchResult.code], not thrown.
     */
    suspend fun fetch(url: String): FetchResult = withContext(Dispatchers.IO) {
        val httpUrl = url.toHttpUrl().newBuilder()
            .addQueryParameter("cb", System.currentTimeMillis().toString()) // defeat caches
            .build()
        val request = Request.Builder()
            .url(httpUrl)
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(request).execute().use { toResult(it) }
    }

    /**
     * Sends [json] with POST. Google Apps Script answers with a redirect; OkHttp follows it
     * and fetches the answer, which is exactly what Apps Script expects.
     */
    suspend fun postJson(url: String, json: String): FetchResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url.toHttpUrl())
            .post(json.toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()
        client.newCall(request).execute().use { toResult(it) }
    }

    private fun toResult(response: Response): FetchResult {
        val body = response.body
        val text = if (body == null) {
            ""
        } else {
            val source = body.source()
            source.request(Config.MAX_DOWNLOAD_BYTES + 1)
            if (source.buffer.size > Config.MAX_DOWNLOAD_BYTES) {
                throw IOException("Downloaded file is too large")
            }
            source.readUtf8()
        }
        return FetchResult(
            code = response.code,
            body = text,
            contentType = response.header("Content-Type"),
            serverTimeMillis = response.headers.getDate("Date")?.time
        )
    }
}
