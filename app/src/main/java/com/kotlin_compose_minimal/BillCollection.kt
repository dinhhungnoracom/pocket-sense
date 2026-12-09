package com.kotlin_compose_minimal

import android.content.Context
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class CollectionShare(val number: Int, val fiat: BigDecimal, val usdc: BigDecimal)

internal data class BillCollection(
    val id: String,
    val amount: BigDecimal,
    val currency: String,
    val people: Int,
    val totalUsdc: BigDecimal,
    val received: Set<Int> = emptySet(),
) {
    fun matchesBill(amount: BigDecimal?, currency: String, people: Int): Boolean =
        amount != null && this.amount.compareTo(amount) == 0 && this.currency == currency && this.people == people

    fun shares(): List<CollectionShare> {
        val fiat = splitFiat(amount, people)
        var fiatSoFar = BigDecimal.ZERO
        var usdcSoFar = BigDecimal.ZERO
        return (1..people).map { number ->
            val shareFiat = if (number <= fiat.extraShareCount) fiat.extraShare else fiat.baseShare
            fiatSoFar += shareFiat
            val nextUsdc = totalUsdc.multiply(fiatSoFar).divide(amount, 6, RoundingMode.HALF_UP)
            CollectionShare(number, shareFiat, nextUsdc - usdcSoFar).also { usdcSoFar = nextUsdc }
        }
    }

    companion object {
        fun create(amount: BigDecimal, currency: String, people: Int, quote: SplitQuote): BillCollection? {
            val perPerson = quote.perPersonUsdc?.takeIf { it.isFinite() && it > 0 } ?: return null
            if (quote.currency != currency || quote.people != people || quote.totalFiat != amount.toDouble()) return null
            val total = BigDecimal.valueOf(perPerson).multiply(BigDecimal.valueOf(people.toLong()))
                .setScale(6, RoundingMode.HALF_UP)
            if (total.signum() == 0) return null
            return BillCollection(UUID.randomUUID().toString().take(8), amount, currency, people, total)
        }
    }
}

internal class BillCollectionStore(context: Context) {
    private val preferences = context.getSharedPreferences("billsnap_collections", Context.MODE_PRIVATE)

    fun read(wallet: String): BillCollection? = preferences.getString(wallet, null)?.let { saved ->
        runCatching {
            val data = JSONObject(saved)
            val received = data.getJSONArray("received")
            BillCollection(
                id = data.getString("id"),
                amount = data.getString("amount").toBigDecimal(),
                currency = data.getString("currency"),
                people = data.getInt("people"),
                totalUsdc = data.getString("totalUsdc").toBigDecimal(),
                received = (0 until received.length()).map { received.getInt(it) }.toSet(),
            )
        }.getOrNull()
    }

    fun save(wallet: String, collection: BillCollection) {
        val data = JSONObject()
            .put("id", collection.id)
            .put("amount", collection.amount.toPlainString())
            .put("currency", collection.currency)
            .put("people", collection.people)
            .put("totalUsdc", collection.totalUsdc.toPlainString())
            .put("received", JSONArray(collection.received.sorted()))
        preferences.edit().putString(wallet, data.toString()).apply()
    }
}
