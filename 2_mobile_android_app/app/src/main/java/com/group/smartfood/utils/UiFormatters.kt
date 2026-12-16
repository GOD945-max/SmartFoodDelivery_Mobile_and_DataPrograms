package com.group.smartfood.utils

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import java.text.NumberFormat
import java.util.Locale

/**
 * Shared formatting, QR generation, and order status presentation helpers aligned with TV5.
 */
object UiFormatters {

    private val viLocale: Locale = Locale.forLanguageTag("vi-VN")

    /**
     * Formats VND amounts identically to TV5 OrderBook.dong(): "49.000 đ".
     */
    fun formatVnd(amount: Long): String {
        val formatter = NumberFormat.getInstance(viLocale)
        return "${formatter.format(amount)} đ"
    }

    /**
     * Parses formatted VND strings like "49.000 đ" or "180,000 VNĐ" back to Long.
     */
    fun parseVndToLong(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val trimmed = text.trim()
        val isNegative = trimmed.startsWith("-")
        val digitsOnly = buildString(trimmed.length) {
            for (ch in trimmed) {
                if (ch in '0'..'9') append(ch)
            }
        }
        if (digitsOnly.isEmpty()) return 0L
        val value = digitsOnly.toLongOrNull() ?: 0L
        return if (isNegative) -value else value
    }

    /**
     * Pure ZXing matrix generation for order verification tokens (e.g. "FF_QR_...").
     */
    fun encodeOrderQrMatrix(token: String, sizePx: Int = 400): BitMatrix {
        val safeToken = token.trim().ifEmpty { "SMARTFOOD_EMPTY_QR" }
        val safeSize = sizePx.coerceAtLeast(64)
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1
        )
        return QRCodeWriter().encode(safeToken, BarcodeFormat.QR_CODE, safeSize, safeSize, hints)
    }

    /**
     * Generates a crisp black-on-white QR Bitmap (default 400x400px) using ZXing QRCodeWriter.
     */
    fun generateOrderQrBitmap(token: String, sizePx: Int = 400): Bitmap {
        val matrix = encodeOrderQrMatrix(token, sizePx)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    fun normalizeOrderStatus(status: String?): String {
        return when (status?.trim()?.uppercase()) {
            "CONFIRMED" -> "ACCEPTED"
            "PREPARING" -> "COOKING"
            null, "" -> "PENDING"
            else -> status.trim().uppercase()
        }
    }

    fun orderStatusLabel(status: String?): String {
        return when (normalizeOrderStatus(status)) {
            "PENDING" -> "Chờ quán xác nhận"
            "ACCEPTED" -> "Quán đã nhận đơn"
            "COOKING" -> "Đang chế biến"
            "DELIVERING" -> "Tài xế đang giao"
            "COMPLETED" -> "Đã hoàn tất"
            "CANCELLED" -> "Đã hủy"
            else -> status.orEmpty()
        }
    }

    /**
     * Returns 0..4 for the 5-step progress bar (PENDING..COMPLETED), or -1 for CANCELLED.
     */
    fun orderStatusStepIndex(status: String?): Int {
        return when (normalizeOrderStatus(status)) {
            "PENDING" -> 0
            "ACCEPTED" -> 1
            "COOKING" -> 2
            "DELIVERING" -> 3
            "COMPLETED" -> 4
            "CANCELLED" -> -1
            else -> 0
        }
    }

    /**
     * Returns ARGB foreground color int matching SmartFood status tokens.
     */
    fun orderStatusColorInt(status: String?): Int {
        return when (normalizeOrderStatus(status)) {
            "PENDING" -> 0xFFFF6A13.toInt()
            "ACCEPTED" -> 0xFF1976D2.toInt()
            "COOKING" -> 0xFFEF6C00.toInt()
            "DELIVERING" -> 0xFF00897B.toInt()
            "COMPLETED" -> 0xFF2E7D32.toInt()
            "CANCELLED" -> 0xFFD32F2F.toInt()
            else -> 0xFF777777.toInt()
        }
    }

    /**
     * Returns soft ARGB background tint int for order status badges.
     */
    fun orderStatusBadgeBgColorInt(status: String?): Int {
        return when (normalizeOrderStatus(status)) {
            "PENDING" -> 0xFFFFF1E8.toInt()
            "ACCEPTED" -> 0xFFE3F2FD.toInt()
            "COOKING" -> 0xFFFFF3E0.toInt()
            "DELIVERING" -> 0xFFE0F2F1.toInt()
            "COMPLETED" -> 0xFFE8F5E9.toInt()
            "CANCELLED" -> 0xFFFFEBEE.toInt()
            else -> 0xFFEEEEEE.toInt()
        }
    }

    fun isOrderCancellable(status: String?): Boolean {
        val normalized = normalizeOrderStatus(status)
        return normalized == "PENDING" || normalized == "ACCEPTED"
    }

    /**
     * Formats ISO-8601 timestamps like "2026-11-29T14:30:00.000Z" to "29/11 14:30".
     */
    fun formatShortTimestamp(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return ""
        val clean = isoTimestamp.trim()
        val match = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})""").find(clean)
            ?: return clean
        val (_, month, day, hour, minute) = match.destructured
        return "$day/$month $hour:$minute"
    }
}
