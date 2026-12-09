package com.kotlin_compose_minimal

import com.funkatronics.encoders.Base58
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.net.URI

class PocketSenseUnitTest {

    @Test
    fun coinLensSuggestsDistinctTokensForTheSameRecognizedTheme() {
        val labels = listOf(
            DetectedLabel("Person", 99, "solana", "Generic"),
            DetectedLabel("Dog", 98, "bonk", "Dog theme"),
            DetectedLabel("Pet", 92, "bonk", "Pet theme"),
        )
        assertEquals(listOf("bonk", "wif"), ObjectDetector.suggestions(labels).map { it.mappedQuery })
    }

    @Test
    fun collectionQrUsesIndividualSharesAndTheRoundedTotalIsConserved() {
        val quote = SplitQuote(10.0, "USD", 3, 10.0 / 3, 10.0 / 3, "USDC", 1.0, 10.0 / 3, "Test")
        val collection = requireNotNull(BillCollection.create(BigDecimal("10.00"), "USD", 3, quote))
        val shares = collection.shares()
        assertEquals(listOf("3.34", "3.33", "3.33"), shares.map { it.fiat.toPlainString() })
        assertEquals(listOf("3.340000", "3.330000", "3.330000"), shares.map { it.usdc.toPlainString() })
        assertEquals(collection.totalUsdc, shares.sumOf { it.usdc })
        assertNull(BillCollection.create(BigDecimal("10.01"), "USD", 3, quote))
        val recipient = "11111111111111111111111111111111"
        assertTrue(requireNotNull(QrCodeHelper.buildShareUri(recipient, shares[1].usdc, message = "Share 2")).contains("amount=3.33&"))
        assertNull(QrCodeHelper.buildShareUri(recipient, BigDecimal.ZERO, message = "No payment"))
    }

    @Test
    fun fractionalUsdcRoundingAndZeroFiatSharesStayConsistent() {
        val quote = SplitQuote(0.02, "USD", 3, 0.02 / 3, 0.0070002, "USDC", null, null, "Test")
        val collection = requireNotNull(BillCollection.create(BigDecimal("0.02"), "USD", 3, quote))
        val shares = collection.shares()
        assertEquals(BigDecimal("0.021001"), shares.sumOf { it.usdc })
        assertEquals(BigDecimal("0.000000"), shares.last().usdc)
        assertFalse(collection.matchesBill(BigDecimal("0.02"), "EUR", 3))
    }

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

        assertEquals(1_000_000.0, portA.holdingForMint(realBonkMint), 1e-6)
        assertEquals(200.0, portA.holdingForMint(fakeBonkMint), 1e-6)
        assertEquals(940.0, portA.paperUsdc, 1e-6)
        assertEquals(2, portA.recentIntents.size)

        assertEquals(0.0, portB.holdingForMint(realBonkMint), 1e-6)
        assertEquals(1000.0, portB.paperUsdc, 1e-6)
        assertTrue(portB.recentIntents.isEmpty())
    }

    @Test
    fun receiptScannerExtractsTotalAndCurrencyAccurately() {
        val vndReceipt = """
            HIGHLANDS COFFEE
            Latte x2          110.000
            Banh Mi x2        130.000
            TỔNG CỘNG: 240.000 VND
        """.trimIndent()
        val parsedVnd = ReceiptScanner.parseReceiptText(vndReceipt)
        assertEquals(240_000.0, parsedVnd.detectedAmount ?: 0.0, 0.01)
        assertEquals("VND", parsedVnd.detectedCurrency)

        val usdReceipt = """
            TOKYO SUSHI BAR
            Subtotal $112.00
            TOTAL DUE: $128.50 USD
        """.trimIndent()
        val parsedUsd = ReceiptScanner.parseReceiptText(usdReceipt)
        assertEquals(128.50, parsedUsd.detectedAmount ?: 0.0, 0.01)
        assertEquals("USD", parsedUsd.detectedCurrency)

        val empty = ReceiptScanner.parseReceiptText("")
        assertNull(empty.detectedAmount)
    }

    @Test
    fun receiptScannerReadsRealTwoColumnVietnameseCoffeeReceiptCorrectly() {
        // Mô phỏng chính xác hóa đơn 2 cột HI 4 COFFEE & SPACE (Đà Nẵng)
        val boxes = listOf(
            OcrLineBox("HỘ KINH DOANH HI 4 COFFEE & SPACE", centerY = 100f, height = 30f, left = 40f),
            OcrLineBox("0906558291", centerY = 180f, height = 28f, left = 180f),
            OcrLineBox("HÓA ĐƠN THANH TOÁN", centerY = 230f, height = 34f, left = 100f),
            OcrLineBox("Số: 2603115144", centerY = 280f, height = 28f, left = 160f),
            OcrLineBox("Tiền hàng", centerY = 500f, height = 28f, left = 40f),
            OcrLineBox("39.000d", centerY = 502f, height = 28f, left = 420f),
            OcrLineBox("Tổng thanh toán", centerY = 560f, height = 34f, left = 40f),
            OcrLineBox("39.000đ", centerY = 562f, height = 34f, left = 410f),
            OcrLineBox("Tiền mặt", centerY = 620f, height = 28f, left = 40f),
            OcrLineBox("201.000đ", centerY = 622f, height = 28f, left = 410f),
            OcrLineBox("Trả lại khách", centerY = 680f, height = 30f, left = 40f),
            OcrLineBox("162.000đ", centerY = 682f, height = 30f, left = 410f),
            OcrLineBox("Pass wifi: 24242424", centerY = 760f, height = 28f, left = 120f),
        )

        val parsed = ReceiptScanner.parseReceiptBoxes(boxes)
        assertEquals(39_000.0, parsed.detectedAmount ?: 0.0, 0.01)
        assertEquals("VND", parsed.detectedCurrency)
    }

    @Test
    fun receiptDoesNotUseCashWhenTheTotalAmountIsMissing() {
        val boxes = listOf(
            OcrLineBox("Tổng thanh toán", centerY = 100f, height = 34f, left = 40f),
            OcrLineBox("Tiền mặt", centerY = 130f, height = 28f, left = 40f),
            OcrLineBox("201.000đ", centerY = 130f, height = 28f, left = 410f),
        )

        val parsed = ReceiptScanner.parseReceiptBoxes(boxes)
        assertNull(parsed.detectedAmount)
        assertEquals("Tổng thanh toán", parsed.rawSnippet)
        assertNull(ReceiptScanner.parseReceiptText("Subtotal 8.00 USD\nTotal\nCash 20.00 USD").detectedAmount)
    }

    @Test
    fun startingALensScanRemovesPreviousTradeActions() {
        val asset = ProxyClient.parseLensAssetJson(JSONObject("""{"symbol":"SOL","mint":"So11111111111111111111111111111111111111112","priceUsd":10}"""))
        val updated = WalletUiState(scannedAsset = asset, pendingOrderAsset = asset).startLensScan()

        assertTrue(updated.isScanning)
        assertNull(updated.scannedAsset)
        assertNull(updated.pendingOrderAsset)
    }

    @Test
    fun splitQuoteWithMissingRatesIsMarkedInvalid() {
        val sparse = JSONObject(
            """
            {
              "totalFiat": 240000,
              "currency": "VND",
              "people": 4,
              "perPersonFiat": 60000,
              "tokenSymbol": "SOL"
            }
            """.trimIndent()
        )
        val quote = ProxyClient.parseSplitQuoteJson(sparse)
        assertNull(quote.perPersonUsdc)
        assertNull(quote.perPersonTokenAmount)
        assertFalse(quote.hasValidQuote)
    }
    @Test
    fun solanaPayQrRequestsOnlyPositiveDevnetUsdc() {
        val recipient = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU"
        val uri = requireNotNull(
            QrCodeHelper.buildSolanaPayUri(recipient, 3.3333333, message = "Bill & tip"),
        )
        val parsed = URI(uri)
        assertEquals("solana", parsed.scheme)
        assertEquals(recipient, parsed.rawSchemeSpecificPart.substringBefore('?'))
        val params = parsed.rawSchemeSpecificPart.substringAfter('?').split('&').associate {
            it.substringBefore('=') to it.substringAfter('=')
        }
        assertEquals("3.333333", params["amount"])
        assertEquals("4zMMC9srt5Ri5X14GAgXhaHii3GnPAEERYPJgZJDncDU", params["spl-token"])
        assertEquals("Pocket%20Sense%20BillSnap", params["label"])
        assertEquals("Bill%20%26%20tip", params["message"])

        listOf(null, 0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, 0.0000001).forEach {
            assertNull(QrCodeHelper.buildSolanaPayUri(recipient, it))
        }
    }

    @Test
    fun walletAddressMustDecodeToExactly32Bytes() {
        assertTrue(isSolanaWalletAddress("  7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU  "))
        assertTrue(isSolanaWalletAddress("1".repeat(32)))
        assertFalse(isSolanaWalletAddress("1".repeat(31)))
        assertFalse(isSolanaWalletAddress("1".repeat(33)))
        assertFalse(isSolanaWalletAddress("1".repeat(31) + "0"))
        assertFalse(isSolanaWalletAddress("z".repeat(44)))
    }

    @Test
    fun receiptScannerPreservesEuropeanDecimalAndDetectedLine() {
        val parsed = ReceiptScanner.parseReceiptText("Café\nTotal 12,50 €\nCash 20,00 €")
        assertEquals(12.50, requireNotNull(parsed.detectedAmount), 0.0)
        assertEquals("EUR", parsed.detectedCurrency)
        assertEquals("Total 12,50 €", parsed.rawSnippet)
        val fallback = ReceiptScanner.parseReceiptText("Café\nReference 5927\n12,50 €")
        assertEquals(12.50, requireNotNull(fallback.detectedAmount), 0.0)
        assertEquals("12,50 €", fallback.rawSnippet)

        val mixed = ReceiptScanner.parseReceiptText("Total 1.234,50 €")
        assertEquals(1234.50, requireNotNull(mixed.detectedAmount), 0.0)
        val grouped = ReceiptScanner.parseReceiptText("Total 39.000 VND")
        assertEquals(39_000.0, requireNotNull(grouped.detectedAmount), 0.0)
    }

    @Test
    fun offlineFiatSplitAllocatesEveryMinorUnit() {
        val vnd = splitFiat(requireNotNull(parseBillAmount("100000", "VND")), 3)
        assertEquals(FiatSplit(BigDecimal("33333"), 1, 3), vnd)
        assertEquals(BigDecimal("33334"), vnd.extraShare)
        assertEquals(2, vnd.regularShareCount)

        val usd = splitFiat(requireNotNull(parseBillAmount("10,00", "USD")), 3)
        assertEquals(FiatSplit(BigDecimal("3.33"), 1, 3), usd)
        assertEquals(BigDecimal("3.34"), usd.extraShare)
        assertEquals(BigDecimal("10.00"), usd.extraShare + usd.baseShare * BigDecimal(2))

        val oneCent = splitFiat(BigDecimal("0.01"), 3)
        assertEquals(BigDecimal("0.00"), oneCent.baseShare)
        assertEquals(1, oneCent.extraShareCount)
        assertEquals(0, splitFiat(BigDecimal("12.00"), 3).extraShareCount)
        assertNull(parseBillAmount("12,50", "VND"))
    }

    @Test
    fun signedProofExportsTheFullDetachedSignature() {
        val message = "Pocket Sense IOU for Minh".encodeToByteArray()
        val signature = ByteArray(64) { it.toByte() }

        assertArrayEquals(signature, Base58.decode(encodeDetachedMessageSignature(message, message + signature)))
        assertArrayEquals(signature, Base58.decode(encodeDetachedMessageSignature(message, signature)))
        assertThrows(IllegalStateException::class.java) {
            encodeDetachedMessageSignature(message, "different message".encodeToByteArray() + signature)
        }
    }

    @Test
    fun changingAnySplitInputClearsQuoteAndSignedProof() {
        val quote = SplitQuote(10.0, "USD", 3, 10.0 / 3, 3.33, "SOL", 100.0, 0.033, "CoinGecko")
        val state = WalletUiState(
            splitBillAmount = "10.00",
            splitCurrency = "USD",
            splitPeople = 3,
            splitQuote = quote,
            lastSplitReceipt = "previous proof",
            isFetchingSplitQuote = true,
        )
        val updatedStates = listOf(
            state.withSplitInputs(amount = "11.00"),
            state.withSplitInputs(currency = "EUR"),
            state.withSplitInputs(people = 4),
            state.withSplitInputs(token = "USDC"),
        )
        updatedStates.forEach {
            assertNull(it.splitQuote)
            assertNull(it.lastSplitReceipt)
            assertFalse(it.isFetchingSplitQuote)
        }
    }
}
