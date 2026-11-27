package com.example.donation

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import com.example.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object DonationConfig {
    const val PAYPAL_USERNAME = "fieldtraceapp"
    const val KOFI_URL = "https://ko-fi.com/fieldtrace"

    val PAYPAL_PRESETS = listOf("3", "5", "10")

    fun buildPayPalUrl(amountUsd: String?): String {
        val cleaned = amountUsd
            ?.trim()
            ?.replace(",", ".")
            ?.filter { it.isDigit() || it == '.' }
            ?.takeIf { it.isNotEmpty() && (it.toDoubleOrNull() ?: 0.0) > 0.0 }
        return if (cleaned != null) {
            "https://paypal.me/$PAYPAL_USERNAME/${cleaned}USD"
        } else {
            "https://paypal.me/$PAYPAL_USERNAME"
        }
    }
}

enum class DonationTier(
    val productId: String,
    val fallbackPrice: String,
    @param:StringRes val titleResId: Int,
    @param:StringRes val subtitleResId: Int
) {
    TIER_1(
        productId = "fieldtrace_donate_tier1",
        fallbackPrice = "$1.99",
        titleResId = R.string.tier_coffee,
        subtitleResId = R.string.tier_coffee_sub
    ),
    TIER_2(
        productId = "fieldtrace_donate_tier2",
        fallbackPrice = "$4.99",
        titleResId = R.string.tier_kit,
        subtitleResId = R.string.tier_kit_sub
    ),
    TIER_3(
        productId = "fieldtrace_donate_tier3",
        fallbackPrice = "$9.99",
        titleResId = R.string.tier_lab,
        subtitleResId = R.string.tier_lab_sub
    ),
    TIER_4(
        productId = "fieldtrace_donate_tier4",
        fallbackPrice = "$19.99",
        titleResId = R.string.tier_patron,
        subtitleResId = R.string.tier_patron_sub
    )
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun copyToClipboard(context: Context, label: String, text: String, showToast: Boolean = true) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    if (showToast) {
        Toast.makeText(
            context,
            context.getString(R.string.clipboard_copied_fmt, label),
            Toast.LENGTH_SHORT
        ).show()
    }
}

fun openExternalUrlOrCopy(context: Context, url: String, label: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        copyToClipboard(context, label, url, showToast = false)
        Toast.makeText(
            context,
            context.getString(R.string.browser_missing_fmt, label),
            Toast.LENGTH_LONG
        ).show()
        false
    } catch (_: Exception) {
        copyToClipboard(context, label, url, showToast = false)
        Toast.makeText(
            context,
            context.getString(R.string.link_copy_fallback),
            Toast.LENGTH_LONG
        ).show()
        false
    }
}

fun shareDonationLink(context: Context, title: String, url: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, url)
    }
    val chooser = Intent.createChooser(sendIntent, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(chooser)
    } catch (_: Exception) {
        copyToClipboard(context, title, url)
    }
}

object QrCodeGenerator {
    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val bitMatrix = QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                sizePx,
                sizePx,
                hints
            )
            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) {
                        AndroidColor.parseColor("#0A1222")
                    } else {
                        AndroidColor.WHITE
                    }
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}
