package com.kotlin_compose_minimal

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketSenseUnitTest {

    @Test
    fun missingDataDoesNotFabricateZeroOrSafetyScore() {
        val sparseJson = JSONObject(
            """
            {
              "objectLabel": "Unknown Token",
              "name": "Mystery",
              "symbol": "MYS",
              "mint": "11111111111111111111111111111111"
            }
            """.trimIndent()
        )

        val asset = ProxyClient.parseLensAssetJson(sparseJson, nowMs = 1_700_000_000_000L)

        assertNull(asset.priceUsd)
        assertNull(asset.liquidityUsd)
        assertNull(asset.volume24hUsd)
        assertNull(asset.safety)
        assertFalse(asset.hasValidTradeData)
    }

    @Test
    fun objectDetectorReturnsNullWhenUnrecognizedInsteadOfForcingSol() {
        assertNull(ObjectDetector.pickBestMatch(emptyList()))

        val onlyGeneric = listOf(
            DetectedLabel("Person", 95, "solana", "Generic"),
            DetectedLabel("Room", 88, "room", "Generic"),
        )
        assertNull(ObjectDetector.pickBestMatch(onlyGeneric))

        val dogLabel = DetectedLabel("Dog", 92, "bonk", "Suggested BONK (Solana dog meme) by theme")
        val match = ObjectDetector.pickBestMatch(listOf(onlyGeneric.first(), dogLabel))
        assertNotNull(match)
        assertEquals("bonk", match!!.query)
        assertTrue(match.explanation.contains("92% image confidence"))
    }

    @Test
    fun paperPortfolioIsolatesWalletsAndKeysTokensByMintNotSymbol() {
        val store = PaperPortfolioStore()
        val chain = "solana:devnet"
        val walletA = "WalletA111111111111111111111111111111111111"
        val walletB = "WalletB222222222222222222222222222222222222"
        val realBonkMint = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
        val fakeBonkMint = "FakeBonkMint99999999999999999999999999999999"

        store.recordSignedIntent(
            chain,
            walletA,
            SignedOrderReceipt(TradeSide.BUY, realBonkMint, "BONK", 50.0, 1_000_000.0, 0.5, "sig1"),
        )
        store.recordSignedIntent(
            chain,
            walletA,
            SignedOrderReceipt(TradeSide.BUY, fakeBonkMint, "BONK", 10.0, 200.0, 0.5, "sig2"),
        )

        val portA = store.get(chain, walletA)
        val portB = store.get(chain, walletB)

        // Hai token cùng ký hiệu BONK nhưng khác mint phải tách riêng
        assertEquals(1_000_000.0, portA.holdingForMint(realBonkMint), 1e-6)
        assertEquals(200.0, portA.holdingForMint(fakeBonkMint), 1e-6)
        assertEquals(940.0, portA.paperUsdc, 1e-6)
        assertEquals(2, portA.recentIntents.size)

        // Ví B hoàn toàn sạch, không dính số dư hay lịch sử của ví A
        assertEquals(0.0, portB.holdingForMint(realBonkMint), 1e-6)
        assertEquals(1000.0, portB.paperUsdc, 1e-6)
        assertTrue(portB.recentIntents.isEmpty())
    }
}
