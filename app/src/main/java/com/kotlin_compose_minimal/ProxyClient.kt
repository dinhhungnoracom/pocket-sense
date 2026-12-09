package com.kotlin_compose_minimal

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class SafetyReport(
    val score: Int,
    val level: String,
    val reasons: List<String>,
)

data class PresetToken(
    val id: String,
    val objectLabel: String,
    val category: String,
    val symbol: String,
    val name: String,
    val imageUrl: String,
    val priceUsd: Double?,
    val priceChange24h: Double?,
)

data class WalletBalanceInfo(
    val solBalance: Double,
    val solPriceUsd: Double?,
    val solValueUsd: Double?,
    val splTokenCount: Int,
)

data class LensAsset(
    val objectLabel: String,
    val category: String,
    val name: String,
    val symbol: String,
    val mint: String,
    val imageUrl: String,
    val priceUsd: Double?,
    val priceChange24h: Double?,
    val liquidityUsd: Double?,
    val volume24hUsd: Double?,
    val marketCapUsd: Double?,
    val summary: String,
    val safety: SafetyReport?,
    val source: String,
    val attribution: String,
    val fetchedAtMs: Long = System.currentTimeMillis(),
) {
    val hasValidTradeData: Boolean
        get() = priceUsd != null && priceUsd.isFinite() && priceUsd > 0.0 && isSolanaWalletAddress(mint)
}

data class SplitQuote(
    val totalFiat: Double,
    val currency: String,
    val people: Int,
    val perPersonFiat: Double,
    val perPersonUsdc: Double?,
    val tokenSymbol: String,
    val tokenPriceInFiat: Double?,
    val perPersonTokenAmount: Double?,
    val attribution: String,
    val fetchedAtMs: Long = System.currentTimeMillis(),
) {
    val hasValidQuote: Boolean
        get() = perPersonUsdc != null && perPersonUsdc > 0.0 &&
            perPersonTokenAmount != null && perPersonTokenAmount > 0.0
}

object ProxyClient {

    suspend fun fetchPulse(mint: String): PulseSnapshot = withContext(Dispatchers.IO) {
        require(isSolanaWalletAddress(mint))
        val json = JSONObject(httpGet("${FeatureFlags.PROXY_BASE_URL}/api/pulse/snapshot?mint=$mint"))
        parsePulseJson(json, mint)
    }

    internal fun parsePulseJson(json: JSONObject, mint: String): PulseSnapshot {
        require(json.optString("mint") == mint) { "Pulse returned a different mint" }
        val pool = json.optString("pool")
        require(isSolanaWalletAddress(pool)) { "Pulse returned an invalid pool" }
        return PulseSnapshot(
            mint = mint,
            pool = pool,
            observedAtMs = json.optLong("observedAtMs", 0L),
            priceUsd = json.optPositiveDoubleOrNull("priceUsd"),
            change5m = json.optFiniteDoubleOrNull("change5m"),
            change1h = json.optFiniteDoubleOrNull("change1h"),
            sellShare5m = json.optNonNegativeDoubleOrNull("sellShare5m")?.takeIf { it <= 1.0 },
            liquidityUsd = json.optPositiveDoubleOrNull("liquidityUsd"),
            pools = json.optJSONArray("pools")?.objects()?.mapNotNull { poolJson ->
                runCatching { poolJson.toPulsePool() }.getOrNull()?.takeIf { isSolanaWalletAddress(it.address) }
            }.orEmpty().distinctBy { it.address }.take(5),
        )
    }
    private val bitmapCache = ConcurrentHashMap<String, Bitmap>()

    suspend fun fetchWalletBalances(address: String): WalletBalanceInfo =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(address.trim(), "UTF-8")
            val body = httpGet("${FeatureFlags.PROXY_BASE_URL}/api/wallet/$encoded/balances")
            val json = JSONObject(body)
            WalletBalanceInfo(
                solBalance = json.optDouble("solBalance", 0.0),
                solPriceUsd = json.optPositiveDoubleOrNull("solPriceUsd"),
                solValueUsd = json.optNonNegativeDoubleOrNull("solValueUsd"),
                splTokenCount = json.optInt("splTokenCount", 0),
            )
        }

    suspend fun fetchSplitQuote(
        amount: Double,
        currency: String,
        people: Int,
        tokenSymbol: String,
    ): SplitQuote = withContext(Dispatchers.IO) {
        val url = "${FeatureFlags.PROXY_BASE_URL}/api/split/quote" +
            "?amount=$amount&currency=${URLEncoder.encode(currency, "UTF-8")}" +
            "&people=$people&token=${URLEncoder.encode(tokenSymbol, "UTF-8")}"
        val body = httpGet(url)
        parseSplitQuoteJson(JSONObject(body))
    }

    internal fun parseSplitQuoteJson(
        json: JSONObject,
        nowMs: Long = System.currentTimeMillis(),
    ): SplitQuote {
        return SplitQuote(
            totalFiat = json.optDouble("totalFiat", 0.0),
            currency = json.optString("currency", "USD"),
            people = json.optInt("people", 2),
            perPersonFiat = json.optDouble("perPersonFiat", 0.0),
            perPersonUsdc = json.optPositiveDoubleOrNull("perPersonUsdc"),
            tokenSymbol = json.optString("tokenSymbol", "SOL"),
            tokenPriceInFiat = json.optPositiveDoubleOrNull("tokenPriceInFiat"),
            perPersonTokenAmount = json.optPositiveDoubleOrNull("perPersonTokenAmount"),
            attribution = json.optString("attribution", "Data powered by CoinGecko"),
            fetchedAtMs = nowMs,
        )
    }

    suspend fun fetchPresets(): List<PresetToken> = withContext(Dispatchers.IO) {
        val body = httpGet("${FeatureFlags.PROXY_BASE_URL}/api/lens/presets")
        val json = JSONObject(body)
        val arr = json.optJSONArray("presets") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                add(
                    PresetToken(
                        id = item.optString("id"),
                        objectLabel = item.optString("objectLabel"),
                        category = item.optString("category"),
                        symbol = item.optString("symbol"),
                        name = item.optString("name"),
                        imageUrl = item.optString("imageUrl", ""),
                        priceUsd = item.optPositiveDoubleOrNull("priceUsd"),
                        priceChange24h = item.optFiniteDoubleOrNull("priceChange24h"),
                    )
                )
            }
        }
    }

    suspend fun scanAsset(query: String): LensAsset = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val body = httpGet("${FeatureFlags.PROXY_BASE_URL}/api/lens/scan?query=$encoded")
        parseLensAssetJson(JSONObject(body))
    }

    /**
     * Tách thành hàm thuần để viết unit test kiểm chứng xử lý thiếu dữ liệu.
     * Không bao giờ bịa giá = 0 hoặc safety = CAUTION 50 khi API thiếu dữ liệu.
     */
    internal fun parseLensAssetJson(json: JSONObject, nowMs: Long = System.currentTimeMillis()): LensAsset {
        val safetyJson = if (json.isNull("safety")) null else json.optJSONObject("safety")
        val safety = if (safetyJson != null && !safetyJson.isNull("score") && !safetyJson.isNull("level")) {
            val score = safetyJson.optInt("score", -1)
            val level = safetyJson.optString("level", "")
            val reasonsArr = safetyJson.optJSONArray("reasons")
            val reasons = buildList {
                if (reasonsArr != null) {
                    for (i in 0 until reasonsArr.length()) {
                        val r = reasonsArr.optString(i)
                        if (r.isNotBlank()) add(r)
                    }
                }
            }
            if (score in 0..100 && level.isNotBlank()) {
                SafetyReport(score = score, level = level, reasons = reasons)
            } else null
        } else null

        return LensAsset(
            objectLabel = json.optString("objectLabel", "Scanned Object"),
            category = json.optString("category", "Solana"),
            name = json.optString("name", "Unknown Token"),
            symbol = json.optString("symbol", "UNKNOWN"),
            mint = json.optString("mint", "").trim(),
            imageUrl = json.optString("imageUrl", ""),
            priceUsd = json.optPositiveDoubleOrNull("priceUsd"),
            priceChange24h = json.optFiniteDoubleOrNull("priceChange24h"),
            liquidityUsd = json.optPositiveDoubleOrNull("liquidityUsd"),
            volume24hUsd = json.optPositiveDoubleOrNull("volume24hUsd"),
            marketCapUsd = json.optPositiveDoubleOrNull("marketCapUsd"),
            summary = json.optString("summary", ""),
            safety = safety,
            source = json.optString("source", "CoinGecko API"),
            attribution = json.optString("attribution", "Data powered by CoinGecko"),
            fetchedAtMs = nowMs,
        )
    }

    suspend fun loadBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        bitmapCache[url]?.let { return@withContext it }
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "PocketSense/1.1")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val bmp = BitmapFactory.decodeStream(conn.inputStream)
                    if (bmp != null) bitmapCache[url] = bmp
                    bmp
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun httpGet(endpoint: String): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(body).optString("error") }.getOrNull()
                throw IllegalStateException(
                    if (!msg.isNullOrBlank()) msg else "Proxy returned HTTP $code"
                )
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun JSONObject.optPositiveDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isFinite() && v > 0.0) v else null
    }

    private fun JSONObject.optNonNegativeDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isFinite() && v >= 0.0) v else null
    }

    private fun JSONObject.optFiniteDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isFinite()) v else null
    }
}
