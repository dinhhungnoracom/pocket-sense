package com.kotlin_compose_minimal

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PulseRemovals(val usd: Double, val count: Int, val firstAtMs: Long, val lastAtMs: Long, val partial: Boolean)

data class PulsePool(
    val address: String,
    val name: String,
    val liquidityUsd: Double?,
    val eventsAvailable: Boolean,
    val removals: PulseRemovals?,
)

internal const val PULSE_WINDOW_MS = 300_000L
internal const val PULSE_MIN_REMOVAL_USD = 500.0

data class PulsePoolChange(val pool: PulsePool, val baselineUsd: Double?, val baselineAtMs: Long?, val atMs: Long) {
    val declineUsd: Double? get() {
        val current = pool.liquidityUsd ?: return null
        return baselineUsd?.minus(current)?.coerceAtLeast(0.0)
    }
    val declinePercent: Double? get() = baselineUsd?.takeIf { it > 0 }?.let { old -> declineUsd?.div(old)?.times(100) }
    val notable: Boolean get() = (pool.removals?.usd ?: 0.0) >= PULSE_MIN_REMOVAL_USD ||
        ((declineUsd ?: 0.0) >= PULSE_MIN_REMOVAL_USD && (declinePercent ?: 0.0) >= 15)
}

data class PulseFrame(
    val atMs: Long,
    val bpm: Int?,
    val change5m: Double?,
    val sellShare5m: Double?,
    val pools: List<PulsePoolChange>,
) {
    fun isAlert(threshold: Int): Boolean = (bpm ?: 0) >= threshold || pools.any { it.notable }
}

data class PulseEpisode(val startedAtMs: Long, val simulated: Boolean, val frames: List<PulseFrame>)

data class PulseAlertSettings(
    val enabled: Boolean = false,
    val threshold: Int = PulseSnapshot.ALERT_BPM,
    val strength: Int = 2,
    val cooldownSeconds: Int = 30,
)

internal fun pulseVibration(bpm: Int, strength: Int): Pair<LongArray, IntArray> {
    val amplitude = when (strength) {
        1 -> 75
        3 -> 235
        else -> 155
    }
    val beat = 60_000L / bpm.coerceIn(60, 170)
    return LongArray(12) { index ->
        when (index % 4) {
            0 -> if (index == 0) 0 else beat - 105
            1 -> 32
            2 -> 50
            else -> 23
        }
    } to IntArray(12) { index ->
        when (index % 4) {
            1 -> amplitude
            3 -> amplitude / 2
            else -> 0
        }
    }
}

internal class PulseMonitor {
    private val samples = mutableMapOf<String, List<PulseSnapshot>>()
    private val previous = mutableMapOf<String, PulseFrame>()
    private val active = mutableMapOf<String, Long>()

    fun observe(snapshot: PulseSnapshot): PulseFrame {
        val history = samples[snapshot.mint].orEmpty().filter {
            snapshot.observedAtMs - it.observedAtMs in 1..PULSE_WINDOW_MS
        }
        val frame = PulseFrame(
            snapshot.observedAtMs, snapshot.bpm, snapshot.change5m, snapshot.sellShare5m,
            snapshot.pools.map { pool ->
                val baseline = history.mapNotNull { sample ->
                    sample.pools.firstOrNull { it.address == pool.address }?.liquidityUsd
                        ?.let { sample.observedAtMs to it }
                }.maxByOrNull { it.second }
                PulsePoolChange(pool, baseline?.second, baseline?.first, snapshot.observedAtMs)
            },
        )
        samples[snapshot.mint] = (history + snapshot).takeLast(16)
        return frame
    }

    fun journal(mint: String, frame: PulseFrame, threshold: Int, episodes: List<PulseEpisode>): List<PulseEpisode> {
        val prior = previous[mint]
        if (prior != null && frame.atMs <= prior.atMs) return episodes
        previous[mint] = frame
        val startedAt = active[mint]
        val activeEpisode = episodes.firstOrNull { !it.simulated && it.startedAtMs == startedAt }
            ?.takeIf { frame.atMs - it.frames.last().atMs in 1..120_000 }
        if (!frame.isAlert(threshold) && activeEpisode == null) {
            active.remove(mint)
            return episodes
        }
        val event = if (activeEpisode != null) {
            val frames = activeEpisode.frames + frame
            activeEpisode.copy(frames = frames.take(1) + frames.drop(1).takeLast(15))
        } else {
            PulseEpisode(frame.atMs, false, listOfNotNull(prior?.takeIf { frame.atMs - it.atMs in 1..120_000 }, frame))
        }
        if (frame.isAlert(threshold)) active[mint] = event.startedAtMs else active.remove(mint)
        return (listOf(event) + episodes.filterNot { !it.simulated && it.startedAtMs == event.startedAtMs }).take(12)
    }

    fun forget(mint: String) {
        samples.remove(mint)
        previous.remove(mint)
        active.remove(mint)
    }
}

internal fun simulatedPulseFrames(now: Long): List<PulseFrame> {
    val pool1 = PulsePool("demo-1", "BONK / SOL · Demo pool A", 105_000.0, true, null)
    val pool2 = PulsePool("demo-2", "BONK / USDC · Demo pool B", 72_000.0, false, null)
    val baseline = now - 68_000
    val first = PulseFrame(baseline, 60, 0.0, 0.5, listOf(pool1, pool2).map { PulsePoolChange(it, null, null, baseline) })
    val dump = PulseFrame(now, PulseSnapshot.dumpDemo.bpm, -22.0, 0.96, listOf(
        PulsePoolChange(pool1.copy(liquidityUsd = 62_000.0,
            removals = PulseRemovals(31_500.0, 2, now - 29_000, now - 5_000, false)), pool1.liquidityUsd, baseline, now),
        PulsePoolChange(pool2.copy(liquidityUsd = 49_000.0), pool2.liquidityUsd, baseline, now),
    ))
    return listOf(first, dump)
}

internal class PulseJournal(context: Context) {
    private val preferences = context.getSharedPreferences("pulse_alerts", Context.MODE_PRIVATE)

    fun settings(mint: String): PulseAlertSettings = runCatching {
        val json = JSONObject(preferences.getString("rules:$mint", "{}").orEmpty())
        PulseAlertSettings(
            json.optBoolean("enabled"), json.optInt("threshold", 140).coerceIn(90, 170),
            json.optInt("strength", 2).coerceIn(1, 3), json.optInt("cooldown", 30).coerceIn(15, 120),
        )
    }.getOrDefault(PulseAlertSettings())

    fun saveSettings(mint: String, value: PulseAlertSettings) {
        val json = JSONObject().put("enabled", value.enabled).put("threshold", value.threshold)
            .put("strength", value.strength).put("cooldown", value.cooldownSeconds)
        preferences.edit().putString("rules:$mint", json.toString()).apply()
    }

    fun load(mint: String): List<PulseEpisode> = runCatching {
        val stored = JSONArray(preferences.getString("history:$mint", "[]"))
        stored.objects().mapNotNull { event ->
            val frames = event.getJSONArray("frames").objects().map { frame ->
                val atMs = frame.getLong("at")
                val pools = frame.getJSONArray("pools").objects().map {
                    PulsePoolChange(it.toPulsePool(), it.pulseNumber("baseline"), it.optLong("baselineAt").takeIf { at -> at > 0 }, atMs)
                }
                PulseFrame(atMs, frame.optInt("bpm").takeIf { it > 0 }, frame.pulseNumber("move"), frame.pulseNumber("sell"), pools)
            }
            frames.takeIf { it.isNotEmpty() }?.let { PulseEpisode(event.getLong("start"), event.getBoolean("demo"), it) }
        }
    }.getOrDefault(emptyList())

    fun save(mint: String, episodes: List<PulseEpisode>) {
        val json = JSONArray(episodes.map { event ->
            val frames = JSONArray(event.frames.map { frame ->
                val pools = JSONArray(frame.pools.map { change ->
                    val pool = change.pool
                    JSONObject().put("address", pool.address).put("name", pool.name)
                        .put("liquidityUsd", pool.liquidityUsd).put("eventsAvailable", pool.eventsAvailable)
                        .put("removals", pool.removals?.let {
                            JSONObject().put("usd", it.usd).put("count", it.count).put("firstAtMs", it.firstAtMs)
                                .put("lastAtMs", it.lastAtMs).put("partial", it.partial)
                        })
                        .put("baseline", change.baselineUsd).put("baselineAt", change.baselineAtMs)
                })
                JSONObject().put("at", frame.atMs).put("bpm", frame.bpm).put("move", frame.change5m)
                    .put("sell", frame.sellShare5m).put("pools", pools)
            })
            JSONObject().put("start", event.startedAtMs).put("demo", event.simulated).put("frames", frames)
        })
        preferences.edit().putString("history:$mint", json.toString()).apply()
    }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

internal fun JSONObject.pulseNumber(key: String): Double? = optDouble(key).takeIf { it.isFinite() }

internal fun JSONObject.toPulsePool(): PulsePool = PulsePool(
    address = getString("address"),
    name = optString("name").ifBlank { getString("address") },
    liquidityUsd = pulseNumber("liquidityUsd")?.takeIf { it >= 0 },
    eventsAvailable = optBoolean("eventsAvailable"),
    removals = optJSONObject("removals")?.let {
        val usd = it.pulseNumber("usd") ?: 0.0
        val first = it.optLong("firstAtMs")
        val last = it.optLong("lastAtMs")
        val count = it.optInt("count")
        if (usd > 0 && count > 0 && first > 0 && last >= first) PulseRemovals(usd, count, first, last, it.optBoolean("partial"))
        else null
    },
)
