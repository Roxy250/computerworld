package com.computerworld.app.billing

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.net.URLEncoder

/** Sharing helpers: PDF receipt and text receipt, with WhatsApp first. */
object ShareUtil {

    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** Customer phone as digits with country code (10 digits -> India +91). Empty if unusable. */
    fun whatsappNumber(phone: String): String {
        val d = phone.filter { it.isDigit() }
        return when {
            d.length == 10 -> "91$d"
            d.length in 11..15 -> d
            else -> ""
        }
    }

    private fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)

    /** Sends the PDF to WhatsApp (to the customer's chat when a phone is known). Returns false if nothing could open. */
    fun sharePdfWhatsApp(context: Context, file: File, phone: String, caption: String): Boolean {
        val uri = uriFor(context, file)
        val number = whatsappNumber(phone)
        for (pkg in WHATSAPP_PACKAGES) {
            val intent = pdfIntent(uri, caption).apply {
                setPackage(pkg)
                if (number.isNotEmpty()) putExtra("jid", "$number@s.whatsapp.net")
            }
            if (start(context, intent)) return true
        }
        return sharePdfAny(context, file, caption)
    }

    /** Opens the normal Android share sheet for the PDF (Gmail, Drive, print, ...). */
    fun sharePdfAny(context: Context, file: File, caption: String): Boolean {
        val chooser = Intent.createChooser(pdfIntent(uriFor(context, file), caption), null)
        return start(context, chooser)
    }

    /** Opens the Android share sheet for any file (CSV, PDF, ...). */
    fun shareFile(context: Context, file: File, mime: String, caption: String): Boolean {
        val uri = uriFor(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("report", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return start(context, Intent.createChooser(intent, null))
    }

    private fun pdfIntent(uri: Uri, caption: String): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("receipt", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    /** Sends the text receipt: straight to the customer's WhatsApp chat when a phone is known. */
    fun shareTextWhatsApp(context: Context, text: String, phone: String): Boolean {
        val number = whatsappNumber(phone)
        if (number.isNotEmpty()) {
            val url = "https://wa.me/$number?text=" + URLEncoder.encode(text, "UTF-8")
            if (start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))) return true
        }
        for (pkg in WHATSAPP_PACKAGES) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage(pkg)
            }
            if (start(context, intent)) return true
        }
        val chooser = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            },
            null
        )
        return start(context, chooser)
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
