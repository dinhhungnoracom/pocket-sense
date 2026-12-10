package com.kotlin_compose_minimal

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DetectedLabel(
    val text: String,
    val confidencePercent: Int,
    val mappedQuery: String,
    val matchReason: String,
)

data class VisionMatchResult(
    val query: String,
    val explanation: String,
    val matchedLabel: DetectedLabel,
)

object ObjectDetector {
    private val genericLabels = setOf(
        "person", "smile", "face", "skin", "hair", "room", "wall",
        "eyelash", "chin", "forehead", "jaw", "ceiling", "floor", "indoor",
    )

    private val labeler by lazy {
        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.55f)
            .build()
        ImageLabeling.getClient(options)
    }

    suspend fun detectLabels(bitmap: Bitmap): List<DetectedLabel> =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            labeler.process(image)
                .addOnSuccessListener { labels ->
                    val top = labels
                        .sortedByDescending { it.confidence }
                        .take(4)
                        .map { label ->
                            val (query, reason) = mapLabelToAsset(label.text)
                            DetectedLabel(
                                text = label.text,
                                confidencePercent = (label.confidence * 100).toInt(),
                                mappedQuery = query,
                                matchReason = reason,
                            )
                        }
                    if (cont.isActive) cont.resume(top)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    /**
     * Trả về null nếu không nhận dạng được vật thể rõ ràng —
     * KHÔNG tự động ép về SOL để tránh gây hiểu nhầm cho người dùng.
     */
    fun pickBestMatch(labels: List<DetectedLabel>): VisionMatchResult? {
        if (labels.isEmpty()) return null

        val specific = labels.firstOrNull { it.text.lowercase() !in genericLabels }
            ?: return null

        return VisionMatchResult(
            query = specific.mappedQuery,
            explanation = "Detected \"${specific.text}\" (${specific.confidencePercent}% image confidence) → ${specific.matchReason}",
            matchedLabel = specific,
        )
    }

    internal fun suggestions(labels: List<DetectedLabel>): List<DetectedLabel> {
        val specific = labels.filterNot { it.text.lowercase() in genericLabels }
        val related = specific.mapNotNull { label ->
            when (label.mappedQuery) {
                "bonk" -> label.copy(mappedQuery = "wif", matchReason = "Suggested WIF (Solana dog meme) by theme")
                "wif" -> label.copy(mappedQuery = "bonk", matchReason = "Suggested BONK (Solana dog meme) by theme")
                else -> null
            }
        }
        return (specific + related).distinctBy { it.mappedQuery }
    }

    fun mapLabelToAsset(rawLabel: String): Pair<String, String> {
        val lower = rawLabel.lowercase()
        return when {
            listOf("gold", "jewelry", "watch", "ring", "necklace", "bracelet", "coin", "clock", "metal").any { it in lower } ->
                "gold" to "Suggested PAXG (Gold RWA) by theme"
            listOf("dog", "puppy", "canine", "hound", "shiba", "pet").any { it in lower } ->
                "bonk" to "Suggested BONK (Solana dog meme) by theme"
            listOf("cat", "kitten", "feline").any { it in lower } ->
                "popcat" to "Suggested POPCAT (Solana cat meme) by theme"
            listOf("hat", "cap", "headwear", "beanie", "helmet", "sunglasses", "glasses", "eyewear").any { it in lower } ->
                "wif" to "Suggested WIF (dogwifhat) by theme"
            listOf("coffee", "cup", "mug", "tea", "drink", "cafe", "beverage", "bottle", "food", "tableware").any { it in lower } ->
                "jup" to "Suggested JUP (Solana DeFi) by theme"
            listOf("plant", "leaf", "tree", "flower", "grass", "houseplant", "garden", "pot").any { it in lower } ->
                "grass" to "Suggested GRASS (Solana DePIN) by theme"
            listOf("phone", "mobile", "computer", "laptop", "keyboard", "electronics", "screen", "gadget", "monitor").any { it in lower } ->
                "solana" to "Suggested SOL (Solana Mobile / Tech) by theme"
            listOf("car", "vehicle", "wheel", "truck", "auto").any { it in lower } ->
                "tesla" to "Searched CoinGecko for automotive asset"
            else ->
                lower to "Live CoinGecko keyword search for \"$rawLabel\""
        }
    }
}
