package com.kotlin_compose_minimal

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

data class PulseToken(val mint: String, val symbol: String)

data class PulseSnapshot(
    val mint: String,
    val pool: String,
    val observedAtMs: Long,
    val priceUsd: Double?,
    val change5m: Double?,
    val change1h: Double?,
    val sellShare5m: Double?,
    val liquidityUsd: Double?,
    val pools: List<PulsePool> = emptyList(),
) {
    val bpm: Int?
        get() {
            val five = change5m?.takeIf { it.isFinite() } ?: return null
            val hour = change1h?.takeIf { it.isFinite() } ?: return null
            val sells = sellShare5m?.takeIf { it in 0.0..1.0 } ?: return null
            val liquidity = liquidityUsd?.takeIf { it.isFinite() && it > 0 } ?: return null
            val shortMove = (abs(five) * 3).coerceAtMost(34.0)
            val hourlyMove = abs(hour).coerceAtMost(22.0)
            val selling = ((sells - 0.5) * 66).coerceIn(0.0, 33.0)
            val thinPool = (1 - liquidity / 150_000).coerceIn(0.0, 1.0) * 21
            return 60 + (shortMove + hourlyMove + selling + thinPool).roundToInt()
        }

    fun isFresh(nowMs: Long = System.currentTimeMillis()): Boolean =
        isFresh(observedAtMs, nowMs)

    companion object {
        const val ALERT_BPM = 140
        internal fun isFresh(observedAtMs: Long, nowMs: Long): Boolean =
            observedAtMs > 0L && nowMs - observedAtMs in -5_000..90_000

        val stableDemo = PulseSnapshot("", "", 0L, null, 0.0, 0.0, 0.5, 500_000.0)
        val dumpDemo = PulseSnapshot("", "", 0L, null, -22.0, -39.0, 0.96, 8_000.0)
    }
}

internal class PulseWatchlist(context: Context) {
    private val preferences = context.getSharedPreferences("pulse_watchlist", Context.MODE_PRIVATE)

    fun load(): List<PulseToken> = runCatching {
        val json = JSONArray(preferences.getString("tokens", "[]"))
        (0 until json.length()).map { index ->
            val token = json.getJSONObject(index)
            PulseToken(token.getString("mint"), token.getString("symbol"))
        }.filter { isSolanaWalletAddress(it.mint) }.take(12)
    }.getOrDefault(emptyList())

    fun save(tokens: List<PulseToken>) {
        val json = JSONArray(tokens.map { JSONObject().put("mint", it.mint).put("symbol", it.symbol) })
        preferences.edit().putString("tokens", json.toString()).apply()
    }
}

internal class PulseShakeDetector {
    private var lastPeakMs: Long? = null
    private var lastShakeMs: Long? = null
    private var aboveThreshold = false

    fun sample(acceleration: Float, timeMs: Long): Boolean {
        if (acceleration < 17f) aboveThreshold = false
        if (acceleration < 24f || aboveThreshold) return false
        aboveThreshold = true
        if (lastShakeMs?.let { timeMs - it < 2_500 } == true) return false
        val previous = lastPeakMs
        if (previous != null && timeMs - previous < 100) return false
        lastPeakMs = timeMs
        if (previous == null || timeMs - previous > 650) return false
        lastPeakMs = null
        lastShakeMs = timeMs
        return true
    }
}
