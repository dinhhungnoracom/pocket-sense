package com.kotlin_compose_minimal

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.math.BigDecimal
import java.net.URLEncoder

object QrCodeHelper {

    private const val USDC_DEVNET_MINT = "4zMMC9srt5Ri5X14GAgXhaHii3GnPAEERYPJgZJDncDU"

    fun buildSolanaPayUri(
        recipient: String,
        usdcAmount: Double?,
        label: String = "Pocket Sense BillSnap",
        message: String = "Bill split share",
    ): String? {
        val amount = billSplitUsdcAmount(usdcAmount)?.toBigDecimal() ?: return null
        return buildShareUri(recipient, amount, label, message)
    }

    internal fun buildShareUri(
        recipient: String,
        usdcAmount: BigDecimal,
        label: String = "Pocket Sense BillSnap",
        message: String,
    ): String? {
        val amount = usdcAmount.stripTrailingZeros()
        if (amount.signum() <= 0 || amount.scale() > 6) return null
        val cleanRecipient = recipient.trim()
        if (!isSolanaWalletAddress(cleanRecipient)) return null
        return "solana:$cleanRecipient?amount=${amount.toPlainString()}&spl-token=$USDC_DEVNET_MINT" +
            "&label=${encodeQueryValue(label)}&message=${encodeQueryValue(message)}"
    }

    private fun encodeQueryValue(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? = runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        bmp
    }.getOrNull()

    fun saveQrToGallery(context: Context, bitmap: Bitmap): Boolean {
        val resolver = context.contentResolver
        val pending = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "PocketSense_QR_${System.currentTimeMillis()}.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            if (pending) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PocketSense")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val uri = runCatching {
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
        }.getOrNull() ?: return false
        val saved = runCatching {
            writeQr(context, uri, bitmap) && (!pending || resolver.update(
                uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null,
            ) > 0)
        }.getOrDefault(false)
        if (!saved) runCatching { resolver.delete(uri, null, null) }
        return saved
    }

    fun writeQr(context: Context, uri: Uri, bitmap: Bitmap): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } == true
    }.getOrDefault(false)

    fun shareText(context: Context, title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
