package com.kotlin_compose_minimal

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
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
import java.util.Locale

enum class SplitRole { I_PAID_COLLECT, FRIEND_PAID_PAYBACK }
enum class RecipientWalletStatus { HAS_WALLET, NO_WALLET_YET }

data class WalletUiState(
    val chain: String = "solana:devnet",
    val address: String? = null,
    val isLoading: Boolean = false,
    val isRefreshingWallet: Boolean = false,
    val walletStatusNote: String? = null,
    val onChainSolBalance: Double? = null,
    val solPriceUsd: Double? = null,
    val paperPortfolio: WalletPaperPortfolio = WalletPaperPortfolio(),
    val message: String? = null,
    // Tab 1: CoinLens
    val isScanning: Boolean = false,
    val scanError: String? = null,
    val presets: List<PresetToken> = emptyList(),
    val scannedAsset: LensAsset? = null,
    val capturedPhoto: Bitmap? = null,
    val detectedLabels: List<DetectedLabel> = emptyList(),
    val selectedVisionQuery: String? = null,
    val visionBanner: String? = null,
    val visionUnrecognized: Boolean = false,
    // Tab 2: BillSnap (Split)
    val splitBillAmount: String = "240000",
    val splitCurrency: String = "VND",
    val splitPeople: Int = 4,
    val splitTokenSymbol: String = "SOL",
    val splitRole: SplitRole = SplitRole.I_PAID_COLLECT,
    val recipientWalletStatus: RecipientWalletStatus = RecipientWalletStatus.HAS_WALLET,
    val friendWalletAddress: String = "",
    val friendName: String = "",
    val splitQuote: SplitQuote? = null,
    val isFetchingSplitQuote: Boolean = false,
    val splitError: String? = null,
    val splitPhoto: Bitmap? = null,
    val splitOcrBanner: String? = null,
    val splitRawSnippet: String = "",
    val isReadingSplitReceipt: Boolean = false,
    val lastSplitReceipt: String? = null,
    val pulseTokens: List<PulseToken> = emptyList(),
    val pulseMint: String? = null,
    val pulseSnapshot: PulseSnapshot? = null,
    val pulseFrame: PulseFrame? = null,
    val pulseEpisodes: List<PulseEpisode> = emptyList(),
    val pulseSettings: PulseAlertSettings = PulseAlertSettings(),
    val pulseLoading: Boolean = false,
    val pulseError: String? = null,
    // Navigation & Sheets
    val selectedTab: Int = 0,
    val language: AppLanguage = AppLanguage.EN,
    val pendingOrderAsset: LensAsset? = null,
    val pendingOrderSide: TradeSide = TradeSide.BUY,
    val pendingOrderFromPulse: Boolean = false,
    val lastReceipt: SignedOrderReceipt? = null,
) {
    internal fun withSplitInputs(
        amount: String = splitBillAmount,
        currency: String = splitCurrency,
        people: Int = splitPeople,
        token: String = splitTokenSymbol,
    ): WalletUiState = copy(
        splitBillAmount = amount,
        splitCurrency = currency,
        splitPeople = people,
        splitTokenSymbol = token,
        splitQuote = null,
        lastSplitReceipt = null,
        isFetchingSplitQuote = false,
        splitError = null,
    )

    internal fun startLensScan(): WalletUiState = copy(
        isScanning = true,
        scannedAsset = null,
        scanError = null,
        pendingOrderAsset = null,
        pendingOrderFromPulse = false,
        lastReceipt = null,
    )

    fun paperHoldingForMint(mint: String): Double =
        paperPortfolio.holdingForMint(mint)
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()
    private val activeChain = "solana:devnet"
    private val portfolioStore = PaperPortfolioStore()
    private val pulseWatchlist = PulseWatchlist(application)
    private val pulseMonitor = PulseMonitor()
    private val pulseJournal = PulseJournal(application)
    private val lastPulseHaptic = mutableMapOf<String, Long>()

    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = if (BuildConfig.WALLET_IDENTITY_ORIGIN.isNotEmpty()) {
                DappIdentity(
                    name = "Pocket Sense",
                    uri = "${BuildConfig.WALLET_IDENTITY_ORIGIN}/",
                    icon = "pocket-sense-logo.png",
                )
            } else {
                DappIdentity(
                    name = "Pocket Sense",
                    uri = "https://github.com/dinhhungnoracom/pocket-sense/",
                    icon = "raw/refs/heads/main/app/src/main/res/drawable-nodpi/pocket_sense_logo.png",
                )
            },
            chain = activeChain,
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val _uiState = MutableStateFlow(
        WalletUiState(chain = activeChain, pulseTokens = pulseWatchlist.load()).let {
            val mint = it.pulseTokens.firstOrNull()?.mint
            it.copy(
                pulseMint = mint,
                pulseSettings = mint?.let(pulseJournal::settings) ?: PulseAlertSettings(),
                pulseEpisodes = mint?.let(pulseJournal::load).orEmpty(),
            )
        },
    )
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var scanSeq: Long = 0L
    private var walletBalanceJob: Job? = null
    private var walletSeq: Long = 0L
    private var splitQuoteJob: Job? = null
    private var splitSeq: Long = 0L
    private var ocrJob: Job? = null
    private var ocrSeq: Long = 0L
    private var splitRecipientSeq: Long = 0L
    private var signerSeq: Long = 0L
    private var pulseSeq = 0L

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

        walletBalanceJob?.cancel()
        walletSeq++
        if (newAddr != prevAddr) ++signerSeq

        val portfolioForWallet = portfolioStore.get(activeChain, newAddr)
        _uiState.update {
            it.copy(
                address = newAddr,
                onChainSolBalance = null,
                walletStatusNote = null,
                isRefreshingWallet = false,
                paperPortfolio = portfolioForWallet,
                lastReceipt = null,
                lastSplitReceipt = null,
                pendingOrderAsset = null,
                pendingOrderFromPulse = false,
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

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
        if (index == 1 && _uiState.value.splitQuote == null) {
            fetchSplitQuote()
        }
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
    }

    // --- Tab 2: BillSnap (Split) ---
    fun onReceiptPhotoCaptured(bitmap: Bitmap?) {
        if (bitmap != null) startReceiptScan { bitmap }
    }

    fun onReceiptGalleryPhotoSelected(uri: Uri) = startReceiptScan {
        decodeGalleryPhoto(getApplication<Application>().contentResolver, uri)
    }

    private fun startReceiptScan(loadPhoto: suspend () -> Bitmap?) {
        cancelReceiptOcr()
        val requestId = ocrSeq
        cancelSplitQuote()
        _uiState.update {
            it.withSplitInputs().copy(
                splitPhoto = null,
                splitRawSnippet = "",
                isReadingSplitReceipt = true,
                splitOcrBanner = "Opening receipt photo…",
            )
        }
        ocrJob = viewModelScope.launch {
            val bitmap = readSelectedPhoto(loadPhoto)
            if (requestId != ocrSeq) return@launch
            if (bitmap == null) {
                _uiState.update {
                    it.copy(isReadingSplitReceipt = false, splitOcrBanner = "Could not open receipt photo.")
                }
                return@launch
            }
            _uiState.update {
                it.copy(splitPhoto = bitmap, splitOcrBanner = "Reading receipt text on-device with ML Kit OCR…")
            }
            val parsed = try {
                ReceiptScanner.scanReceipt(bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ScannedReceipt(null, null, "")
            }
            if (requestId != ocrSeq) return@launch

            val amount = parsed.detectedAmount
            if (amount != null) {
                val format = if (amount % 1.0 == 0.0) "%.0f" else "%.2f"
                val formattedAmount = String.format(Locale.US, format, amount)
                _uiState.update {
                    val currency = parsed.detectedCurrency ?: it.splitCurrency
                    it.withSplitInputs(amount = formattedAmount, currency = currency).copy(
                        splitRawSnippet = parsed.rawSnippet,
                        isReadingSplitReceipt = false,
                        splitOcrBanner = "OCR detected $formattedAmount $currency",
                    )
                }
                fetchSplitQuote()
            } else {
                _uiState.update {
                    it.copy(
                        splitRawSnippet = parsed.rawSnippet,
                        isReadingSplitReceipt = false,
                        splitOcrBanner = "Could not detect total. Enter the bill amount or pick a sample.",
                    )
                }
            }
        }
    }

    private fun cancelReceiptOcr() {
        ++ocrSeq
        ocrJob?.cancel()
    }

    private fun cancelSplitQuote() {
        ++splitSeq
        splitQuoteJob?.cancel()
    }

    fun applySampleReceipt(amount: String, currency: String, people: Int) {
        cancelReceiptOcr()
        cancelSplitQuote()
        _uiState.update {
            it.withSplitInputs(amount = amount, currency = currency, people = people).copy(
                splitPhoto = null,
                splitRawSnippet = "",
                splitOcrBanner = null,
                isReadingSplitReceipt = false,
            )
        }
        fetchSplitQuote()
    }

    fun updateSplitAmount(amount: String) {
        updateSplitTotal(amount = amount)
    }

    fun updateSplitCurrency(currency: String) {
        updateSplitTotal(currency = currency)
        fetchSplitQuote()
    }

    private fun updateSplitTotal(amount: String? = null, currency: String? = null) {
        cancelReceiptOcr()
        cancelSplitQuote()
        _uiState.update {
            it.withSplitInputs(
                amount = amount ?: it.splitBillAmount,
                currency = currency ?: it.splitCurrency,
            ).copy(
                splitOcrBanner = null,
                isReadingSplitReceipt = false,
            )
        }
    }

    fun updateSplitPeople(people: Int) {
        cancelSplitQuote()
        _uiState.update { it.withSplitInputs(people = people.coerceIn(2, 12)) }
        fetchSplitQuote()
    }

    fun updateSplitToken(symbol: String) {
        cancelSplitQuote()
        _uiState.update { it.withSplitInputs(token = symbol) }
        fetchSplitQuote()
    }

    fun updateSplitRole(role: SplitRole) {
        ++splitRecipientSeq
        _uiState.update { it.copy(splitRole = role, lastSplitReceipt = null) }
    }

    fun updateRecipientWalletStatus(status: RecipientWalletStatus) {
        ++splitRecipientSeq
        _uiState.update { it.copy(recipientWalletStatus = status, lastSplitReceipt = null) }
    }

    fun updateFriendWalletAddress(addr: String) {
        ++splitRecipientSeq
        _uiState.update { it.copy(friendWalletAddress = addr, lastSplitReceipt = null) }
    }

    fun updateFriendName(name: String) {
        ++splitRecipientSeq
        _uiState.update { it.copy(friendName = name, lastSplitReceipt = null) }
    }

    fun fetchSplitQuote() {
        val st = _uiState.value
        if (st.isReadingSplitReceipt) return

        cancelSplitQuote()
        val requestId = splitSeq
        _uiState.update { it.withSplitInputs() }

        val amount = parseBillAmount(st.splitBillAmount, st.splitCurrency)?.toDouble()
        if (amount == null || !amount.isFinite()) {
            _uiState.update { it.copy(splitError = "Enter a positive amount in valid ${st.splitCurrency} units.") }
            return
        }
        if (FeatureFlags.PROXY_BASE_URL.isBlank()) {
            _uiState.update { it.copy(splitError = "Release HTTPS proxy URL is not configured.") }
            return
        }

        _uiState.update { it.copy(isFetchingSplitQuote = true) }
        splitQuoteJob = viewModelScope.launch {
            try {
                val quote = ProxyClient.fetchSplitQuote(
                    amount = amount,
                    currency = st.splitCurrency,
                    people = st.splitPeople,
                    tokenSymbol = st.splitTokenSymbol,
                )
                if (requestId == splitSeq) {
                    val matches = quote.totalFiat == amount && quote.currency == st.splitCurrency &&
                        quote.people == st.splitPeople && quote.tokenSymbol == st.splitTokenSymbol
                    _uiState.update {
                        if (matches) it.copy(splitQuote = quote)
                        else it.copy(splitError = "Quote does not match the current bill. Request a new quote.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId == splitSeq) {
                    _uiState.update { it.copy(splitError = e.message ?: "Failed to fetch split quote") }
                }
            } finally {
                if (requestId == splitSeq) {
                    _uiState.update { it.copy(isFetchingSplitQuote = false) }
                }
            }
        }
    }

    fun signSplitIntent(host: ComponentActivity) = host.lifecycleScope.launch {
        if (_uiState.value.isLoading || _uiState.value.splitRole != SplitRole.FRIEND_PAID_PAYBACK) return@launch

        perform {
            val st = _uiState.value
            val quote = st.splitQuote
            val usdc = billSplitUsdcAmount(quote?.perPersonUsdc)
            if (quote == null || usdc == null) {
                throw IllegalStateException("A current USDC quote is required before signing.")
            }

            val hasWallet = st.recipientWalletStatus == RecipientWalletStatus.HAS_WALLET
            val recipient = st.friendWalletAddress.trim()
            if (hasWallet && !isSolanaWalletAddress(recipient)) {
                throw IllegalArgumentException("Please enter a valid Solana recipient address.")
            }

            val quoteRequestId = splitSeq
            val recipientRevision = splitRecipientSeq
            if (st.address == null) seekerConnect.connect(host)
            if (splitSeq != quoteRequestId || splitRecipientSeq != recipientRevision) return@perform null

            val address = _uiState.value.address
                ?: throw IllegalStateException("Solana wallet not connected")
            val signerSession = signerSeq
            val intent = if (hasWallet) {
                "Pocket Sense Payback Intent (unpaid) | Pay $usdc USDC to $recipient"
            } else {
                val friendLabel = st.friendName.trim().ifBlank { "Friend" }
                "Pocket Sense Payment IOU (unpaid) | I owe $friendLabel $usdc USDC"
            }
            val intentMsg = "$intent | Network: Solana Devnet | Signer: $address | " +
                "Bill: ${quote.totalFiat} ${quote.currency} ÷ ${quote.people} | Off-chain signature. No funds moved. | Data by CoinGecko"

            val message = intentMsg.encodeToByteArray()
            val signedPayload = seekerConnect
                .signMessages(host, listOf(address), listOf(message))
                .single()
            val sigB58 = encodeDetachedMessageSignature(message, signedPayload)

            if (splitSeq == quoteRequestId && splitRecipientSeq == recipientRevision &&
                signerSeq == signerSession && _uiState.value.address == address
            ) {
                _uiState.update {
                    it.copy(lastSplitReceipt = "Signer: $address\nSignature (Base58): $sigB58\nSigned message (UTF-8):\n$intentMsg")
                }
            }
            null
        }
    }

    // --- Tab 1: CoinLens ---
    fun openTradeSheet(asset: LensAsset, side: TradeSide) {
        val state = _uiState.value
        if (state.isScanning || state.scannedAsset != asset) return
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
                pendingOrderFromPulse = false,
                message = null,
            )
        }
    }

    fun setPendingTradeSide(side: TradeSide) {
        _uiState.update { if (it.pendingOrderFromPulse) it else it.copy(pendingOrderSide = side, message = null) }
    }

    fun dismissOrderSheet() {
        _uiState.update { it.copy(pendingOrderAsset = null, pendingOrderFromPulse = false, message = null) }
    }

    internal suspend fun lookupPulseToken(query: String): LensAsset {
        check(FeatureFlags.PROXY_BASE_URL.isNotBlank()) { "The market data proxy is not configured." }
        val asset = ProxyClient.scanAsset(query)
        require(isSolanaWalletAddress(asset.mint) &&
            (!isSolanaWalletAddress(query) || asset.mint == query)
        ) { "Could not resolve this token to a Solana mint." }
        ProxyClient.fetchPulse(asset.mint)
        return asset
    }

    internal fun followPulseToken(asset: LensAsset) = rememberPulseToken(asset, select = true)

    private fun rememberPulseToken(asset: LensAsset, select: Boolean = false) {
        if (!isSolanaWalletAddress(asset.mint)) return
        val state = _uiState.value
        val tokens = (listOf(PulseToken(asset.mint, asset.symbol)) + state.pulseTokens)
            .distinctBy { it.mint }.take(12)
        if (tokens != state.pulseTokens) pulseWatchlist.save(tokens)
        _uiState.update {
            val selected = it.pulseMint?.takeIf { mint -> tokens.any { token -> token.mint == mint } }
            if (selected == null || (select && selected != asset.mint)) {
                ++pulseSeq
                it.copy(pulseTokens = tokens).withPulseSelection(asset.mint)
            } else it.copy(pulseTokens = tokens)
        }
    }

    fun selectPulseToken(mint: String) {
        if (_uiState.value.pulseMint == mint || _uiState.value.pulseTokens.none { it.mint == mint }) return
        ++pulseSeq
        _uiState.update { it.withPulseSelection(mint) }
    }

    fun removePulseToken(mint: String) {
        val state = _uiState.value
        if (state.pulseMint != mint) return
        ++pulseSeq
        pulseMonitor.forget(mint)
        val tokens = state.pulseTokens.filterNot { it.mint == mint }
        pulseWatchlist.save(tokens)
        _uiState.update {
            it.copy(pulseTokens = tokens).withPulseSelection(tokens.firstOrNull()?.mint)
        }
    }

    private fun WalletUiState.withPulseSelection(mint: String?) = copy(
        pulseMint = mint, pulseSnapshot = null, pulseFrame = null, pulseLoading = false, pulseError = null,
        pulseSettings = mint?.let(pulseJournal::settings) ?: PulseAlertSettings(),
        pulseEpisodes = mint?.let(pulseJournal::load).orEmpty(),
    )

    fun updatePulseSettings(settings: PulseAlertSettings) {
        val mint = _uiState.value.pulseMint ?: return
        pulseJournal.saveSettings(mint, settings)
        _uiState.update { it.copy(pulseSettings = settings) }
    }

    internal fun allowPulseHaptic(mint: String, elapsedMs: Long, cooldownSeconds: Int): Boolean {
        val last = lastPulseHaptic[mint]
        if (last != null && elapsedMs - last < cooldownSeconds * 1000L) return false
        lastPulseHaptic[mint] = elapsedMs
        return true
    }

    fun recordPulseDemo(frames: List<PulseFrame>) {
        val state = _uiState.value
        val mint = state.pulseMint ?: return
        val entry = PulseEpisode(frames.last().atMs, simulated = true, frames)
        val episodes = (listOf(entry) + state.pulseEpisodes).take(12)
        pulseJournal.save(mint, episodes)
        _uiState.update { it.copy(pulseEpisodes = episodes) }
    }

    suspend fun refreshPulse(mint: String) {
        if (_uiState.value.pulseMint != mint) return
        val request = ++pulseSeq
        _uiState.update { it.copy(pulseLoading = true) }
        try {
            val snapshot = ProxyClient.fetchPulse(mint)
            if (request == pulseSeq) {
                val state = _uiState.value
                if (snapshot.isFresh() && snapshot.observedAtMs != state.pulseFrame?.atMs) {
                    val frame = pulseMonitor.observe(snapshot)
                    val episodes = pulseMonitor.journal(mint, frame, state.pulseSettings.threshold, state.pulseEpisodes)
                    if (state.pulseEpisodes != episodes) pulseJournal.save(mint, episodes)
                    _uiState.update {
                        it.copy(pulseSnapshot = snapshot, pulseFrame = frame, pulseEpisodes = episodes, pulseError = null)
                    }
                } else _uiState.update { it.copy(pulseSnapshot = snapshot, pulseError = null) }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (request == pulseSeq) {
                _uiState.update { it.copy(pulseSnapshot = null, pulseFrame = null, pulseError = error.message ?: "Pulse is unavailable.") }
            }
        } finally {
            if (request == pulseSeq) _uiState.update { it.copy(pulseLoading = false) }
        }
    }

    fun openPulseExit(demo: Boolean) {
        val state = _uiState.value
        val snapshot = state.pulseSnapshot ?: return
        val token = state.pulseTokens.firstOrNull { it.mint == state.pulseMint && it.mint == snapshot.mint } ?: return
        if (state.selectedTab != 2 || state.isLoading || state.pendingOrderAsset != null ||
            !snapshot.isFresh() || (snapshot.priceUsd ?: 0.0) <= 0 ||
            state.paperHoldingForMint(token.mint) <= 0 ||
            (!demo && state.pulseFrame?.isAlert(state.pulseSettings.threshold) != true)
        ) return
        _uiState.update {
            it.copy(
                pendingOrderAsset = LensAsset(
                    objectLabel = "Pulse watchlist", category = "Solana", name = token.symbol, symbol = token.symbol,
                    mint = token.mint, imageUrl = "", priceUsd = snapshot.priceUsd, priceChange24h = null,
                    liquidityUsd = snapshot.liquidityUsd, volume24hUsd = null, marketCapUsd = null, summary = "",
                    safety = null, source = "CoinGecko Onchain API", attribution = "Data powered by CoinGecko",
                    fetchedAtMs = snapshot.observedAtMs,
                ),
                pendingOrderSide = TradeSide.SELL,
                pendingOrderFromPulse = true,
                message = null,
            )
        }
    }

    fun onPhotoCaptured(bitmap: Bitmap?) {
        if (bitmap != null) startLensPhotoScan { bitmap }
    }

    fun onLensGalleryPhotoSelected(uri: Uri) = startLensPhotoScan {
        decodeGalleryPhoto(getApplication<Application>().contentResolver, uri)
    }

    private fun startLensPhotoScan(loadPhoto: suspend () -> Bitmap?) {
        scanJob?.cancel()
        val requestId = ++scanSeq
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.startLensScan().copy(
                    capturedPhoto = null,
                    visionBanner = null,
                    visionUnrecognized = false,
                    detectedLabels = emptyList(),
                    selectedVisionQuery = null,
                )
            }
            val bitmap = readSelectedPhoto(loadPhoto)
            if (requestId != scanSeq) return@launch
            if (bitmap == null) {
                _uiState.update { it.copy(isScanning = false, visionBanner = "Could not open the selected photo.") }
                return@launch
            }
            _uiState.update {
                it.copy(capturedPhoto = bitmap, visionBanner = "Analyzing photo on-device with AI Vision…")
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
                        selectedVisionQuery = match.query,
                    )
                }
                executeScanInternal(match.query, requestId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("CoinLens", "Photo analysis failed", e)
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

    private suspend fun readSelectedPhoto(loadPhoto: suspend () -> Bitmap?): Bitmap? =
        try {
            loadPhoto()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    fun onSelectDetectedLabel(label: DetectedLabel) {
        _uiState.update {
            it.copy(
                visionUnrecognized = false,
                visionBanner = "Detected \"${label.text}\" (${label.confidencePercent}% image confidence) → ${label.matchReason}",
                selectedVisionQuery = label.mappedQuery,
            )
        }
        startAssetScan(label.mappedQuery)
    }

    fun scanAsset(query: String) {
        _uiState.update { it.copy(selectedVisionQuery = null) }
        startAssetScan(query)
    }

    private fun startAssetScan(query: String) {
        scanJob?.cancel()
        val requestId = ++scanSeq
        scanJob = viewModelScope.launch {
            executeScanInternal(query, requestId)
        }
    }

    private suspend fun executeScanInternal(query: String, requestId: Long) {
        if (requestId != scanSeq) return
        _uiState.update { it.startLensScan() }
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

        try {
            val asset = ProxyClient.scanAsset(query)
            if (requestId != scanSeq) return
            _uiState.update { it.copy(scannedAsset = asset, scanError = null) }
            rememberPulseToken(asset)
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
            val state = _uiState.value
            if (state.pendingOrderAsset != asset || state.pendingOrderSide != side) return@perform null
            if (state.pendingOrderFromPulse) {
                if (side != TradeSide.SELL || state.pulseMint != asset.mint || state.selectedTab != 2) return@perform null
                check(PulseSnapshot.isFresh(asset.fetchedAtMs, System.currentTimeMillis())) {
                    "The Pulse price expired. Close this review and reopen it after refreshing."
                }
            } else if (state.isScanning || state.scannedAsset != asset) return@perform null

            val livePrice = asset.priceUsd
            if (!asset.hasValidTradeData || livePrice == null) {
                throw IllegalStateException("Valid live price or mint address is required")
            }
            if (!inputAmount.isFinite() || inputAmount <= 0.0) {
                throw IllegalArgumentException("Please enter an amount greater than 0")
            }

            if (_uiState.value.address == null) {
                seekerConnect.connect(host)
            }
            val address = _uiState.value.address
                ?: throw IllegalStateException("Solana wallet not connected")

            val walletSession = signerSeq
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

            check(tokenAmount.isFinite() && usdAmount.isFinite() && slippagePercent.isFinite()) {
                "Cannot sign an intent with invalid amounts or slippage."
            }
            val actionVerb = when {
                state.pendingOrderFromPulse -> "PULSE_EXIT_INTENT"
                side == TradeSide.BUY -> "BUY_INTENT"
                else -> "SELL_INTENT"
            }
            val tokenText = if (state.pendingOrderFromPulse) java.math.BigDecimal.valueOf(tokenAmount).toPlainString()
            else String.format(Locale.US, "%.4f", tokenAmount)
            val usdText = String.format(Locale.US, "%.2f", usdAmount)
            val intentText = "Pocket Sense $actionVerb (Off-chain signed, no funds moved) | " +
                "$tokenText $sym ($${usdText} Paper USDC) | Slippage: ${slippagePercent}% | " +
                "Mint: ${asset.mint} | Data by CoinGecko"

            val message = intentText.encodeToByteArray()
            val signedPayload = seekerConnect
                .signMessages(host, listOf(address), listOf(message))
                .single()
            val sigB58 = encodeDetachedMessageSignature(message, signedPayload)
            if (signerSeq != walletSession || _uiState.value.address != address) return@perform null

            val receipt = SignedOrderReceipt(
                side = side,
                mint = asset.mint,
                symbol = sym,
                usdAmount = usdAmount,
                tokenAmount = tokenAmount,
                slippagePercent = slippagePercent,
                signature = sigB58,
            )

            val updatedPortfolio = portfolioStore.recordSignedIntent(activeChain, address, receipt)
            if (_uiState.value.address == address) {
                _uiState.update {
                    it.copy(
                        paperPortfolio = updatedPortfolio,
                        pendingOrderAsset = null,
                        pendingOrderFromPulse = false,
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
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, message = null) }
        try {
            val message = action()
            _uiState.update { it.copy(message = message) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(message = "Signing cancelled or failed: ${e.code}") }
        } catch (e: Exception) {
            _uiState.update { it.copy(message = e.message ?: "Action failed") }
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }
}
