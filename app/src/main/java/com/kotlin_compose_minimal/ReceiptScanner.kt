package com.kotlin_compose_minimal

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

data class ScannedReceipt(
    val detectedAmount: Double?,
    val detectedCurrency: String?,
    val rawSnippet: String,
)

data class OcrLineBox(
    val text: String,
    val centerY: Float,
    val height: Float,
    val left: Float,
)

object ReceiptScanner {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun scanReceipt(bitmap: Bitmap): ScannedReceipt =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val boxes = visionText.textBlocks.flatMap { block ->
                        block.lines.mapNotNull { line ->
                            val rect = line.boundingBox ?: return@mapNotNull null
                            OcrLineBox(
                                text = line.text.trim(),
                                centerY = rect.exactCenterY(),
                                height = rect.height().coerceAtLeast(12).toFloat(),
                                left = rect.left.toFloat(),
                            )
                        }
                    }
                    val parsed = if (boxes.isNotEmpty()) {
                        parseReceiptBoxes(boxes)
                    } else {
                        parseReceiptText(visionText.text.trim())
                    }
                    if (cont.isActive) cont.resume(parsed)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(ScannedReceipt(null, null, ""))
                }
        }

    /**
     * Phân tích hóa đơn có tọa độ 2D từ ML Kit (xử lý chuẩn hóa đơn 2 cột trái-phải
     * như "Tổng thanh toán" ở cột trái và "39.000đ" ở cột phải cùng hàng ngang).
     */
    internal fun parseReceiptBoxes(boxes: List<OcrLineBox>): ScannedReceipt {
        if (boxes.isEmpty()) return ScannedReceipt(null, null, "")
        val fullText = boxes.joinToString("\n") { it.text }
        val currency = detectCurrency(fullText)

        // 1. Tìm dòng nhãn Tổng tiền (loại trừ tiêu đề "HÓA ĐƠN THANH TOÁN", "Subtotal", "Tiền mặt", "Trả lại")
        val totalLabelBox = boxes.lastOrNull { isTotalLabelLine(it.text) && !isLineItemAmount(it.text) }
            ?: boxes.lastOrNull { isTotalLabelLine(it.text) }

        if (totalLabelBox != null) {
            // 1a. Nếu số tiền nằm ngay trên cùng dòng với nhãn
            extractMoneyCandidates(totalLabelBox.text).maxOrNull()?.let { amt ->
                return ScannedReceipt(amt, resolveCurrency(currency, amt), totalLabelBox.text)
            }

            // 1b. Tìm con số nằm cùng hàng ngang (cột bên phải) với nhãn "Tổng thanh toán"
            val rowTolerance = totalLabelBox.height * 0.65f
            val sameRowCandidates = boxes
                .filter { other ->
                    other.left > totalLabelBox.left &&
                        abs(other.centerY - totalLabelBox.centerY) <= rowTolerance &&
                        !isNonMoneyLine(other.text) && !isCashOrChangeLine(other.text)
                }
                .sortedBy { abs(it.centerY - totalLabelBox.centerY) }

            for (candidate in sameRowCandidates) {
                extractMoneyCandidates(candidate.text).maxOrNull()?.let { amt ->
                    return ScannedReceipt(
                        amt,
                        resolveCurrency(currency, amt),
                        "${totalLabelBox.text} ${candidate.text}",
                    )
                }
            }

            // A recognized total label without a matching amount needs manual input.
            return ScannedReceipt(null, currency, totalLabelBox.text)
        }

        // 2. Fallback: chỉ xét các dòng hợp lệ (bỏ qua SĐT, Số hóa đơn, Pass wifi, Tiền mặt, Trả lại khách)
        return parseReceiptText(fullText)
    }

    internal fun parseReceiptText(raw: String): ScannedReceipt {
        if (raw.isBlank()) return ScannedReceipt(null, null, "")

        val currency = detectCurrency(raw)
        val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }

        // Ưu tiên dòng chứa nhãn Tổng tiền và có số tiền trên cùng dòng
        val totalLine = lines.lastOrNull { isTotalLabelLine(it) && !isLineItemAmount(it) }
            ?: lines.lastOrNull { isTotalLabelLine(it) }
        if (totalLine != null) {
            val fromTotalLine = extractMoneyCandidates(totalLine).maxOrNull()
            return ScannedReceipt(
                detectedAmount = fromTotalLine,
                detectedCurrency = fromTotalLine?.let { resolveCurrency(currency, it) } ?: currency,
                rawSnippet = totalLine,
            )
        }

        // Fallback an toàn: chỉ lấy số có định dạng tiền tệ, bỏ qua SĐT / Số hóa đơn / Pass wifi / Tiền mặt / Trả lại
        val safeLines = lines.filterNot { isNonMoneyLine(it) || isCashOrChangeLine(it) }
        val formattedMoney = safeLines.mapNotNull { line ->
            extractMoneyCandidates(line, formattedOnly = true).maxOrNull()?.let { it to line }
        }.maxByOrNull { it.first }

        val detected = formattedMoney ?: safeLines.mapNotNull { line ->
            extractMoneyCandidates(line).maxOrNull()?.let { it to line }
        }.maxByOrNull { it.first }

        return ScannedReceipt(
            detectedAmount = detected?.first,
            detectedCurrency = detected?.first?.let { resolveCurrency(currency, it) } ?: currency,
            rawSnippet = detected?.second.orEmpty(),
        )
    }

    private fun detectCurrency(raw: String): String? {
        val upper = raw.uppercase()
        return when {
            upper.contains("VND") || upper.contains("VNĐ") || upper.contains("₫") ||
                upper.contains("ĐỒNG") || upper.contains("VIỆT NAM") ||
                Regex("""\d{1,3}(?:[.,]\d{3})+\s*[đdĐ]\b""").containsMatchIn(raw) -> "VND"
            upper.contains("JPY") || upper.contains("¥") -> "JPY"
            upper.contains("KRW") || upper.contains("₩") -> "KRW"
            upper.contains("EUR") || upper.contains("€") -> "EUR"
            upper.contains("USD") || upper.contains("$") -> "USD"
            else -> null
        }
    }

    private fun resolveCurrency(detected: String?, amount: Double): String =
        detected ?: if (amount >= 10_000.0) "VND" else "USD"

    private fun isTotalLabelLine(line: String): Boolean {
        val l = line.uppercase()
        val isExcluded = l.contains("SUBTOTAL") ||
            l.contains("SUB-TOTAL") ||
            l.contains("TẠM TÍNH") ||
            l.contains("HÓA ĐƠN") ||
            l.contains("HOA DON") ||
            isCashOrChangeLine(line)
        if (isExcluded) return false

        return l.contains("TỔNG THANH TOÁN") ||
            l.contains("TONG THANH TOAN") ||
            l.contains("TỔNG CỘNG") ||
            l.contains("TONG CONG") ||
            l.contains("THÀNH TIỀN") ||
            l.contains("THANH TIEN") ||
            l.contains("TOTAL") ||
            l.contains("AMOUNT DUE") ||
            l.contains("GRAND TOTAL")
    }

    private fun isLineItemAmount(line: String): Boolean {
        val upper = line.uppercase()
        return upper.contains("THÀNH TIỀN") || upper.contains("THANH TIEN")
    }

    private fun isCashOrChangeLine(line: String): Boolean {
        val l = line.uppercase()
        return l.contains("TIỀN MẶT") ||
            l.contains("TIEN MAT") ||
            l.contains("TRẢ LẠI") ||
            l.contains("TRA LAI") ||
            l.contains("TIỀN THỪA") ||
            l.contains("CHANGE") ||
            l.contains("CASH")
    }

    private fun isNonMoneyLine(line: String): Boolean {
        val l = line.uppercase()
        return l.contains("WIFI") ||
            l.contains("PASS") ||
            l.contains("SỐ:") ||
            l.contains("SO:") ||
            l.contains("NGÀY:") ||
            l.contains("NGAY:") ||
            l.contains("ĐỊA CHỈ") ||
            l.contains("LÔ ") ||
            l.contains("PHƯỜNG") ||
            l.contains("HOTLINE") ||
            l.contains("TEL") ||
            l.contains("MST")
    }

    private val amountTokenPattern = Regex("""\d+(?:[.,]\d+)*""")

    private fun extractMoneyCandidates(text: String, formattedOnly: Boolean = false): List<Double> {
        if (isNonMoneyLine(text)) return emptyList()
        return amountTokenPattern.findAll(text)
            .mapNotNull { match ->
                val token = match.value
                if (token.all { it.isDigit() } && (formattedOnly || token.length >= 7)) {
                    return@mapNotNull null
                }
                if (token.startsWith("0") && token.getOrNull(1)?.isDigit() == true) {
                    return@mapNotNull null
                }
                normalizeAmountToken(token)
            }
            .filter { it.isFinite() && it > 0.0 }
            .toList()
    }

    private fun normalizeAmountToken(token: String): Double? {
        val groups = token.split('.', ',')
        if (groups.size == 1) return token.toDoubleOrNull()
        if (groups.last().length == 3 && groups.drop(1).all { it.length == 3 }) {
            return groups.joinToString("").toDoubleOrNull()
        }
        if (groups.last().length in 1..2 && groups.drop(1).dropLast(1).all { it.length == 3 }) {
            return (groups.dropLast(1).joinToString("") + "." + groups.last()).toDoubleOrNull()
        }
        return null
    }
}
