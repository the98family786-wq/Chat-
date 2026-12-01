package com.example.utils

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

object QrUtils {
    fun buildProfileUri(uid: String, the98Code: String, username: String): String =
        "the98chat://user?uid=$uid&code=$the98Code&username=$username"

    fun parseUidFromQr(raw: String): String? {
        if (raw.startsWith("the98chat://user")) {
            val query = raw.substringAfter("?", "")
            val params = query.split("&").mapNotNull {
                val parts = it.split("=", limit = 2)
                if (parts.size == 2) parts[0] to parts[1] else null
            }.toMap()
            return params["uid"]?.takeIf { it.isNotBlank() }
        }
        return raw.trim().takeIf { it.startsWith("T98-") || it.length in 16..64 }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.parseColor("#0B6E4F") else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }
}
