package com.example.vault

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONObject

/**
 * Offline payment QR payload exchanged between Sender and Receiver without internet.
 * Contains the payment ID, Base64 signed durable-nonce transaction, receiver & sender addresses,
 * amount in lamports, nonce account used, expiry timestamp, and SHA-256 codeHash (never plaintext code).
 */
data class SolPayQrPayload(
    val paymentId: String,
    val txBase64: String,
    val senderAddress: String,
    val receiverAddress: String,
    val amountLamports: Long,
    val nonceAccount: String,
    val codeHash: String,
    val expiresAtMs: Long
) {
    fun toJsonString(): String = JSONObject().apply {
        put("v", 1)
        put("app", "solpay-devnet")
        put("id", paymentId)
        put("tx", txBase64)
        put("from", senderAddress)
        put("to", receiverAddress)
        put("lamports", amountLamports)
        put("nonce", nonceAccount)
        put("codeHash", codeHash)
        put("exp", expiresAtMs)
    }.toString()

    companion object {
        fun parse(raw: String): SolPayQrPayload? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return null
            return try {
                val obj = JSONObject(trimmed)
                if (obj.optString("app") != "solpay-devnet") return null
                val id = obj.getString("id")
                val tx = obj.getString("tx")
                val from = obj.getString("from")
                val to = obj.getString("to")
                val lamports = obj.getLong("lamports")
                val nonce = obj.getString("nonce")
                val codeHash = obj.getString("codeHash")
                val exp = obj.getLong("exp")
                if (id.isBlank() || tx.isBlank() || lamports <= 0L || codeHash.isBlank()) return null
                SolPayQrPayload(
                    paymentId = id,
                    txBase64 = tx,
                    senderAddress = from,
                    receiverAddress = to,
                    amountLamports = lamports,
                    nonceAccount = nonce,
                    codeHash = codeHash,
                    expiresAtMs = exp
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Pure offline ZXing QR Code Bitmap generator styled in Sol Pay's deep obsidian-purple palette.
 */
object QrBitmapGenerator {
    fun generate(
        content: String,
        sizePx: Int = 640,
        darkModuleColor: Int = Color.parseColor("#17101F"),
        lightModuleColor: Int = Color.parseColor("#F3ECFF")
    ): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 2,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) darkModuleColor else lightModuleColor
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * 100% Offline CameraX ImageAnalysis.Analyzer backed by ZXing MultiFormatReader.
 * Works with zero internet or Play Services model downloads.
 */
class OfflineQrAnalyzer(
    private val onQrDetected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    @Volatile
    private var lastDecodedValue: String? = null
    private var lastDecodedAtMs: Long = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val data = ByteArray(buffer.remaining())
            buffer.get(data)

            val width = image.width
            val height = image.height
            val source = PlanarYUVLuminanceSource(
                data,
                plane.rowStride,
                height,
                0,
                0,
                width,
                height,
                false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val result = try {
                reader.decodeWithState(bitmap)
            } catch (_: Exception) {
                null
            } finally {
                reader.reset()
            }

            val text = result?.text
            if (!text.isNullOrBlank()) {
                val now = System.currentTimeMillis()
                if (text != lastDecodedValue || now - lastDecodedAtMs > 2_500L) {
                    lastDecodedValue = text
                    lastDecodedAtMs = now
                    onQrDetected(text)
                }
            }
        } catch (_: Exception) {
            // Ignore malformed frame and continue scanning
        } finally {
            image.close()
        }
    }
}
