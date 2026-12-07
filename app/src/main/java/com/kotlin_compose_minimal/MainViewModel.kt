package com.kotlin_compose_minimal

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.funkatronics.encoders.Base58
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalletUiState(
    val chain: String = "solana:devnet",
    val address: String? = null,
    val isLoading: Boolean = false,
    val isRefreshingWallet: Boolean = false,
    val isAirdropping: Boolean = false,
    val walletStatusNote: String? = null,
    // Số dư thật on-chain (Solana Devnet RPC)
    val onChainSolBalance: Double? = null,
    val solPriceUsd: Double? = null,
    // Danh mục mô phỏng (tách riêng theo địa chỉ ví và mint)
    val paperPortfolio: WalletPaperPortfolio = WalletPaperPortfolio(),
    val message: String? = null,
    val isScanning: Boolean = false,
    val scanError: String? = null,
    val presets: List<PresetToken> = emptyList(),
    val scannedAsset: LensAsset? = null,
    val capturedPhoto: Bitmap? = null,
    val detectedLabels: List<DetectedLabel> = emptyList(),
    val visionBanner: String? = null,
    val visionUnrecognized: Boolean = false,
    val selectedTab: Int = 0,
    val language: AppLanguage = AppLanguage.EN,
    val pendingOrderAsset: LensAsset? = null,
    val pendingOrderSide: TradeSide = TradeSide.BUY,
    val lastReceipt: SignedOrderReceipt? = null,
) {
    fun paperHoldingForMint(mint: String): Double =
        paperPortfolio.holdingForMint(mint)
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()
    private val activeChain = "solana:devnet"
    private val portfolioStore = PaperPortfolioStore()

    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("Pocket Sense", "https://pocketsense.app", "favicon.ico"),
            chain = activeChain,
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val _uiState = MutableStateFlow(WalletUiState(chain = activeChain))
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    // Chống race condition khi quét liên tiếp hoặc đổi ví nhanh
    private var scanJob: Job? = null
    private var scanSeq: Long = 0L
    private var walletBalanceJob: Job? = null
    private var walletSeq: Long = 0L

    init {
        seekerConnect.authorization
            .onEach { authorization ->
                val newAddr = authorization?.accounts?.first()?.address
                handleWalletChanged(newAddr)
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { seekerConnect.restore() }
        loadPresets()
    }

    private fun handleWalletChanged(newAddr: String?) {
        val prevAddr = _uiState.value.address
        if (newAddr == prevAddr && _uiState.value.onChainSolBalance != null) return

        // Hủy mọi request tải số dư cũ của ví trước đó
        walletBalanceJob?.cancel()
        walletSeq++

        val portfolioForWallet = portfolioStore.get(activeChain, newAddr)
        _uiState.update {
            it.copy(
                address = newAddr,
                onChainSolBalance = null,
                walletStatusNote = null,
                isRefreshingWallet = false,
                paperPortfolio = portfolioForWallet,
                lastReceipt = null,
                pendingOrderAsset = null,
                message = null,
            )
        }
        if (newAddr != null) {
            refreshWalletBalances(newAddr)
        }
    }

    fun loadPresets() = viewModelScope.launch {
        if (FeatureFlags.PROXY_BASE_URL.isBlank()) return@launch
        runCatching { ProxyClient.fetchPresets() }
            .onSuccess { list ->
                if (list.isNotEmpty()) {
                    _uiState.update { it.copy(presets = list) }
                }
            }
    }

    fun refreshWalletBalances(addressOverride: String? = null) {
        val addr = addressOverride ?: _uiState.value.address ?: return
        if (FeatureFlags.PROXY_BASE_URL.isBlank()) {
            _uiState.update { it.copy(walletStatusNote = "Release HTTPS proxy URL not configured") }
            return
        }
        walletBalanceJob?.cancel()
        val requestId = ++walletSeq
        walletBalanceJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingWallet = true) }
            try {
                val info = ProxyClient.fetchWalletBalances(addr)
                if (requestId == walletSeq && _uiState.value.address == addr) {
                    _uiState.update {
                        it.copy(
                            onChainSolBalance = info.solBalance,
                            solPriceUsd = info.solPriceUsd,
                            walletStatusNote = null,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId == walletSeq && _uiState.value.address == addr) {
                    _uiState.update { it.copy(walletStatusNote = e.message) }
                }
            } finally {
                if (requestId == walletSeq) {
                    _uiState.update { it.copy(isRefreshingWallet = false) }
                }
            }
        }
    }

    fun requestDevnetAirdrop() {
        val addr = _uiState.value.address ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAirdropping = true, walletStatusNote = "Requesting 1 SOL on Devnet…") }
            runCatching { ProxyClient.requestDevnetAirdrop(addr) }
                .onSuccess { sig ->
                    if (_uiState.value.address == addr) {
                        _uiState.update {
                            it.copy(walletStatusNote = "✓ +1 SOL Devnet Airdrop (${sig.take(10)}…)")
                        }
                        refreshWalletBalances(addr)
                    }
                }
                .onFailure { err ->
                    if (_uiState.value.address == addr) {
                        _uiState.update {
                            it.copy(walletStatusNote = "Devnet faucet busy: ${err.message?.take(60)}")
                        }
                    }
                }
            _uiState.update { it.copy(isAirdropping = false) }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
    }

    fun openTradeSheet(asset: LensAsset, side: TradeSide) {
        if (!asset.hasValidTradeData) {
            _uiState.update {
                it.copy(message = "Cannot sign intent: valid price or mint data is unavailable.")
            }
            return
        }
        _uiState.update {
            it.copy(
                pendingOrderAsset = asset,
                pendingOrderSide = side,
                message = null,
            )
        }
    }

    fun setPendingTradeSide(side: TradeSide) {
        _uiState.update { it.copy(pendingOrderSide = side, message = null) }
    }

    fun dismissOrderSheet() {
        _uiState.update { it.copy(pendingOrderAsset = null, message = null) }
    }

    fun onPhotoCaptured(bitmap: Bitmap?) {
        if (bitmap == null) return
        scanJob?.cancel()
        val requestId = ++scanSeq
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    capturedPhoto = bitmap,
                    isScanning = true,
                    scanError = null,
                    visionBanner = "Analyzing photo on-device with AI Vision…",
                    visionUnrecognized = false,
                    detectedLabels = emptyList(),
                    lastReceipt = null,
                )
            }
            try {
                val labels = ObjectDetector.detectLabels(bitmap)
                if (requestId != scanSeq) return@launch

                val match = ObjectDetector.pickBestMatch(labels)
                if (match == null) {
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            detectedLabels = labels,
                            visionUnrecognized = true,
                            visionBanner = "No specific object recognized — retake photo or pick a sample below.",
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        detectedLabels = labels,
                        visionUnrecognized = false,
                        visionBanner = match.explanation,
                    )
                }
                executeScanInternal(match.query, requestId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId == scanSeq) {
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            visionUnrecognized = true,
                            visionBanner = "Vision analysis failed — retake photo or pick a sample.",
                        )
                    }
                }
            }
        }
    }

    fun onSelectDetectedLabel(label: DetectedLabel) {
        _uiState.update {
            it.copy(
                visionUnrecognized = false,
                visionBanner = "Detected \"${label.text}\" (${label.confidencePercent}% image confidence) → ${label.matchReason}",
            )
        }
        scanAsset(label.mappedQuery)
    }

    fun scanAsset(query: String) {
        scanJob?.cancel()
        val requestId = ++scanSeq
        scanJob = viewModelScope.launch {
            executeScanInternal(query, requestId)
        }
    }

    private suspend fun executeScanInternal(query: String, requestId: Long) {
        if (FeatureFlags.PROXY_BASE_URL.isBlank()) {
            if (requestId == scanSeq) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanError = "Release HTTPS proxy URL is not configured yet.",
                    )
                }
            }
            return
        }

        _uiState.update { it.copy(isScanning = true, scanError = null, lastReceipt = null) }
        try {
            val asset = ProxyClient.scanAsset(query)
            if (requestId != scanSeq) return
            _uiState.update { it.copy(scannedAsset = asset, scanError = null) }
            if (_uiState.value.presets.isEmpty()) loadPresets()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (requestId != scanSeq) return
            _uiState.update {
                it.copy(scanError = e.message ?: "Cannot reach backend proxy")
            }
        } finally {
            if (requestId == scanSeq) {
                _uiState.update { it.copy(isScanning = false) }
            }
        }
    }

    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        perform { seekerConnect.connect(host); null }
    }

    fun confirmAndSignIntent(
        host: ComponentActivity,
        asset: LensAsset,
        side: TradeSide,
        inputAmount: Double,
        slippagePercent: Double,
    ) = host.lifecycleScope.launch {
        perform {
            val livePrice = asset.priceUsd
            if (!asset.hasValidTradeData || livePrice == null) {
                throw IllegalStateException("Valid live price or mint address is required")
            }
            if (inputAmount <= 0.0) {
                throw IllegalArgumentException("Please enter an amount greater than 0")
            }

            if (_uiState.value.address == null) {
                seekerConnect.connect(host)
            }
            val address = _uiState.value.address
                ?: throw IllegalStateException("Solana wallet not connected")

            val portfolio = portfolioStore.get(activeChain, address)
            val sym = asset.symbol.uppercase()
            val usdAmount: Double
            val tokenAmount: Double

            if (side == TradeSide.BUY) {
                usdAmount = inputAmount
                if (usdAmount > portfolio.paperUsdc + 1e-6) {
                    throw IllegalArgumentException("Insufficient simulated Paper USDC balance")
                }
                tokenAmount = usdAmount / livePrice
            } else {
                tokenAmount = inputAmount
                val available = portfolio.holdingForMint(asset.mint)
                if (tokenAmount > available + 1e-9) {
                    throw IllegalArgumentException("Insufficient simulated $sym balance for this mint")
                }
                usdAmount = tokenAmount * livePrice
            }

            val actionVerb = if (side == TradeSide.BUY) "BUY_INTENT" else "SELL_INTENT"
            val intentText =
                "Pocket Sense $actionVerb (Off-chain signed, no funds moved) | ${"%.4f".format(tokenAmount)} $sym ($${"%.2f".format(usdAmount)} Paper USDC) | Slippage: ${slippagePercent}% | Mint: ${asset.mint} | Data by CoinGecko"

            val signature = seekerConnect
                .signMessages(host, listOf(address), listOf(intentText.encodeToByteArray()))
                .single()
            val sigB58 = Base58.encodeToString(signature)

            val receipt = SignedOrderReceipt(
                side = side,
                mint = asset.mint,
                symbol = sym,
                usdAmount = usdAmount,
                tokenAmount = tokenAmount,
                slippagePercent = slippagePercent,
                signature = sigB58,
            )

            // Chỉ cập nhật danh mục mô phỏng sau khi ví ký thành công (hủy ký -> không đổi số dư)
            val updatedPortfolio = portfolioStore.recordSignedIntent(activeChain, address, receipt)
            if (_uiState.value.address == address) {
                _uiState.update {
                    it.copy(
                        paperPortfolio = updatedPortfolio,
                        pendingOrderAsset = null,
                        lastReceipt = receipt,
                    )
                }
            }
            null
        }
    }

    fun disconnect() = viewModelScope.launch {
        perform { seekerConnect.disconnect(); null }
    }

    private suspend fun perform(action: suspend () -> String?) {
        _uiState.update { it.copy(isLoading = true, message = null) }
        try {
            val message = action()
            _uiState.update { it.copy(message = message) }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(message = "Signing cancelled or failed: ${e.code}") }
        } catch (e: Exception) {
            _uiState.update { it.copy(message = e.message ?: "Action failed") }
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }
}
