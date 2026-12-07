package com.kotlin_compose_minimal

enum class TradeSide { BUY, SELL }

data class TokenPosition(
    val mint: String,
    val symbol: String,
    val quantity: Double,
)

data class SignedOrderReceipt(
    val side: TradeSide,
    val mint: String,
    val symbol: String,
    val usdAmount: Double,
    val tokenAmount: Double,
    val slippagePercent: Double,
    val signature: String,
)

data class WalletPaperPortfolio(
    val paperUsdc: Double = 1000.0,
    val holdingsByMint: Map<String, TokenPosition> = emptyMap(),
    val recentIntents: List<SignedOrderReceipt> = emptyList(),
) {
    fun holdingForMint(mint: String): Double =
        holdingsByMint[mint]?.quantity ?: 0.0
}

/**
 * Lưu trữ danh mục mô phỏng (Paper Trading) tách biệt tuyệt đối theo (chain, walletAddress)
 * và định danh token theo mint address (không bao giờ gộp nhầm 2 token trùng symbol).
 */
class PaperPortfolioStore {
    private val portfolios = mutableMapOf<String, WalletPaperPortfolio>()

    private fun key(chain: String, address: String): String = "$chain:$address"

    fun get(chain: String, address: String?): WalletPaperPortfolio {
        if (address.isNullOrBlank()) return WalletPaperPortfolio()
        return portfolios.getOrPut(key(chain, address)) { WalletPaperPortfolio() }
    }

    fun recordSignedIntent(
        chain: String,
        address: String,
        receipt: SignedOrderReceipt,
    ): WalletPaperPortfolio {
        val k = key(chain, address)
        val current = portfolios.getOrPut(k) { WalletPaperPortfolio() }
        val updatedHoldings = current.holdingsByMint.toMutableMap()
        val prevQty = updatedHoldings[receipt.mint]?.quantity ?: 0.0

        val newUsdc: Double
        val newQty: Double
        if (receipt.side == TradeSide.BUY) {
            newUsdc = (current.paperUsdc - receipt.usdAmount).coerceAtLeast(0.0)
            newQty = prevQty + receipt.tokenAmount
        } else {
            newUsdc = current.paperUsdc + receipt.usdAmount
            newQty = (prevQty - receipt.tokenAmount).coerceAtLeast(0.0)
        }

        if (newQty > 1e-9) {
            updatedHoldings[receipt.mint] = TokenPosition(
                mint = receipt.mint,
                symbol = receipt.symbol,
                quantity = newQty,
            )
        } else {
            updatedHoldings.remove(receipt.mint)
        }

        val updated = current.copy(
            paperUsdc = newUsdc,
            holdingsByMint = updatedHoldings,
            recentIntents = listOf(receipt) + current.recentIntents.take(9),
        )
        portfolios[k] = updated
        return updated
    }
}
