package com.kotlin_compose_minimal

import com.funkatronics.encoders.Base58
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

private val billAmountPattern = Regex("""\d*[.,]?\d*""")
private const val SOLANA_SIGNATURE_SIZE = 64

internal fun isSolanaWalletAddress(address: String): Boolean {
    val trimmed = address.trim()
    return trimmed.length in 32..44 && runCatching { Base58.decode(trimmed).size == 32 }.getOrDefault(false)
}

internal data class FiatSplit(
    val baseShare: BigDecimal,
    val extraShareCount: Int,
    val people: Int,
) {
    val regularShareCount: Int get() = people - extraShareCount
    val extraShare: BigDecimal get() = baseShare + baseShare.ulp()
}

internal fun parseBillAmount(input: String, currency: String): BigDecimal? {
    val scale = when (currency) {
        "VND", "JPY", "KRW" -> 0
        else -> 2
    }
    val trimmed = input.trim()
    if (!billAmountPattern.matches(trimmed)) return null
    val amount = trimmed.replace(',', '.').toBigDecimalOrNull() ?: return null
    if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > scale) return null
    return amount.setScale(scale, RoundingMode.UNNECESSARY)
}

internal fun splitFiat(amount: BigDecimal, people: Int): FiatSplit {
    val minorUnits = amount.scaleByPowerOfTen(amount.scale())
    val (baseUnits, extraUnits) = minorUnits.divideAndRemainder(BigDecimal.valueOf(people.toLong()))
    return FiatSplit(baseUnits.movePointLeft(amount.scale()).setScale(amount.scale()), extraUnits.toInt(), people)
}

internal fun formatFiatShare(amount: BigDecimal, currency: String): String {
    val formatted = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = amount.scale()
        maximumFractionDigits = amount.scale()
    }.format(amount)
    return if (currency == "USD") "\$$formatted" else "$formatted $currency"
}

internal fun billSplitUsdcAmount(amount: Double?): String? =
    amount?.takeIf { it.isFinite() && it > 0.0 }
        ?.let { BigDecimal.valueOf(it).setScale(6, RoundingMode.HALF_UP) }
        ?.takeIf { it.signum() > 0 }
        ?.stripTrailingZeros()
        ?.toPlainString()


// MWA returns the message followed by its signature. Some wallets return only the signature.
internal fun billSplitSignature(message: ByteArray, signedPayload: ByteArray): String {
    if (signedPayload.size == SOLANA_SIGNATURE_SIZE) return Base58.encodeToString(signedPayload)

    val signatureOffset = signedPayload.size - SOLANA_SIGNATURE_SIZE
    check(signatureOffset == message.size &&
        signedPayload.copyOfRange(0, signatureOffset).contentEquals(message)
    ) { "The wallet returned a different signed message." }

    return Base58.encodeToString(signedPayload.copyOfRange(signatureOffset, signedPayload.size))
}
