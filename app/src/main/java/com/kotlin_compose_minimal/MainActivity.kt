package com.kotlin_compose_minimal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kotlin_compose_minimal.ui.theme.CardSurface
import com.kotlin_compose_minimal.ui.theme.CautionAmber
import com.kotlin_compose_minimal.ui.theme.DangerRed
import com.kotlin_compose_minimal.ui.theme.ElevatedSurface
import com.kotlin_compose_minimal.ui.theme.KotlinComposeMinimalTheme
import com.kotlin_compose_minimal.ui.theme.ObsidianBg
import com.kotlin_compose_minimal.ui.theme.SolanaMint
import com.kotlin_compose_minimal.ui.theme.SolanaPurple
import com.kotlin_compose_minimal.ui.theme.SubtleBorder
import com.kotlin_compose_minimal.ui.theme.TextPrimary
import com.kotlin_compose_minimal.ui.theme.TextSecondary
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            KotlinComposeMinimalTheme {
                val viewModel: MainViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val strings = remember(state.language) { stringsFor(state.language) }

                val cameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    viewModel.onPhotoCaptured(bitmap)
                }

                val lensGalleryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    uri?.let(viewModel::onLensGalleryPhotoSelected)
                }

                val receiptCameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    viewModel.onReceiptPhotoCaptured(bitmap)
                }

                val receiptGalleryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    uri?.let(viewModel::onReceiptGalleryPhotoSelected)
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = ObsidianBg,
                    bottomBar = {
                        NavigationBar(
                            containerColor = CardSurface,
                            tonalElevation = 0.dp,
                        ) {
                            NavigationBarItem(
                                selected = state.selectedTab == 0,
                                onClick = { viewModel.selectTab(0) },
                                icon = { Text("◉") },
                                label = { Text(strings.tabLens) },
                            )
                            if (FeatureFlags.ENABLE_SPLIT) {
                                NavigationBarItem(
                                    selected = state.selectedTab == 1,
                                    onClick = { viewModel.selectTab(1) },
                                    icon = { Text("◫") },
                                    label = { Text(strings.tabSplit) },
                                )
                            }
                            if (FeatureFlags.ENABLE_PULSE) {
                                NavigationBarItem(
                                    selected = state.selectedTab == 2,
                                    onClick = { viewModel.selectTab(2) },
                                    icon = { Text("∿") },
                                    label = { Text(strings.tabPulse) },
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        PocketSenseHeader(
                            state = state,
                            strings = strings,
                            onSelectLanguage = { viewModel.setLanguage(it) },
                            onConnect = { viewModel.connect(this@MainActivity) },
                            onDisconnect = { viewModel.disconnect() },
                            onRefreshWallet = { viewModel.refreshWalletBalances() },
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        when (state.selectedTab) {
                            0 -> LensTabScreen(
                                state = state,
                                strings = strings,
                                onOpenCamera = { cameraLauncher.launch(null) },
                                onPickPhoto = { lensGalleryLauncher.launch("image/*") },
                                onScanQuery = { viewModel.scanAsset(it) },
                                onSelectDetectedLabel = { viewModel.onSelectDetectedLabel(it) },
                                onOpenTradeSheet = { asset, side ->
                                    viewModel.openTradeSheet(asset, side)
                                },
                            )
                            1 -> SplitTabScreen(
                                state = state,
                                onSnapReceipt = { receiptCameraLauncher.launch(null) },
                                onUploadReceiptPhoto = { receiptGalleryLauncher.launch("image/*") },
                                onApplySampleReceipt = { amt, cur, ppl ->
                                    viewModel.applySampleReceipt(amt, cur, ppl)
                                },
                                onAmountChange = { viewModel.updateSplitAmount(it) },
                                onSelectCurrency = { viewModel.updateSplitCurrency(it) },
                                onChangePeople = { viewModel.updateSplitPeople(it) },
                                onSelectToken = { viewModel.updateSplitToken(it) },
                                onSelectRole = { viewModel.updateSplitRole(it) },
                                onSelectRecipientStatus = { viewModel.updateRecipientWalletStatus(it) },
                                onFriendWalletChange = { viewModel.updateFriendWalletAddress(it) },
                                onFriendNameChange = { viewModel.updateFriendName(it) },
                                onRefreshQuote = { viewModel.fetchSplitQuote() },
                                onConnectWallet = { viewModel.connect(this@MainActivity) },
                                onSignSplitAction = { viewModel.signSplitIntent(this@MainActivity) },
                            )
                            else -> PulseScreen(state, viewModel)
                        }
                    }
                }

                // Flexible Buy / Sell Intent Bottom Sheet (minh bạch ký off-chain, không chuyển tiền)
                state.pendingOrderAsset?.let { asset ->
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { if (!state.isLoading) viewModel.dismissOrderSheet() },
                        sheetState = sheetState,
                        containerColor = CardSurface,
                        contentColor = TextPrimary,
                    ) {
                        FlexibleIntentSheetContent(
                            asset = asset,
                            side = state.pendingOrderSide,
                            pulseExit = state.pendingOrderFromPulse,
                            paperUsdcBalance = state.paperPortfolio.paperUsdc,
                            paperTokenBalance = state.paperHoldingForMint(asset.mint),
                            walletAddress = state.address,
                            isWalletBusy = state.isLoading,
                            errorMessage = state.message,
                            onSwitchSide = { viewModel.setPendingTradeSide(it) },
                            onCancel = { viewModel.dismissOrderSheet() },
                            onConfirmIntent = { amount, slippage ->
                                viewModel.confirmAndSignIntent(
                                    host = this@MainActivity,
                                    asset = asset,
                                    side = state.pendingOrderSide,
                                    inputAmount = amount,
                                    slippagePercent = slippage,
                                )
                            },
                        )
                    }
                }

                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }
}

@Composable
private fun TokenLogo(
    imageUrl: String,
    symbol: String,
    size: Dp = 36.dp,
) {
    var bitmap by remember(imageUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNotBlank()) {
            bitmap = ProxyClient.loadBitmap(imageUrl)
        }
    }

    val fallbackBg = when (symbol.uppercase()) {
        "SOL" -> Brush.linearGradient(listOf(SolanaPurple, SolanaMint))
        "PAXG" -> Brush.linearGradient(listOf(Color(0xFFF5C542), Color(0xFFB8860B)))
        "BONK" -> Brush.linearGradient(listOf(Color(0xFFFF8C00), Color(0xFFFF4500)))
        "JUP" -> Brush.linearGradient(listOf(Color(0xFF00D18C), Color(0xFF19A7CE)))
        "WIF" -> Brush.linearGradient(listOf(Color(0xFFD97757), Color(0xFF9C523B)))
        else -> Brush.linearGradient(listOf(SolanaPurple, Color(0xFF3B82F6)))
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(fallbackBg)
            .border(1.dp, SubtleBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = symbol,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = symbol.take(3).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun PocketSenseHeader(
    state: WalletUiState,
    strings: AppStrings,
    onSelectLanguage: (AppLanguage) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefreshWallet: () -> Unit,
) {
    var langMenuExpanded by remember { mutableStateOf(false) }
    var faucetError by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(SolanaPurple, SolanaMint))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "PS",
                        color = Color(0xFF061310),
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Column {
                    Text(
                        text = "Pocket Sense",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${strings.subtitle} • v1.1",
                        style = MaterialTheme.typography.labelSmall,
                        color = SolanaMint,
                    )
                }
            }

            Box {
                Surface(
                    onClick = { langMenuExpanded = true },
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, SubtleBorder),
                ) {
                    Text(
                        text = "🌐 ${state.language.code} ▾",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                DropdownMenu(
                    expanded = langMenuExpanded,
                    onDismissRequest = { langMenuExpanded = false },
                ) {
                    AppLanguage.entries.forEach { lang ->
                        DropdownMenuItem(
                            text = { Text("${lang.code} — ${lang.displayName}") },
                            onClick = {
                                onSelectLanguage(lang)
                                langMenuExpanded = false
                            },
                        )
                    }
                }
            }
        }

        if (state.address == null) {
            SeekerConnectButton(onClick = onConnect, enabled = !state.isLoading)
        } else {
            val solBalance = state.onChainSolBalance
            val solUsd = if (solBalance != null && state.solPriceUsd != null) solBalance * state.solPriceUsd else null

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(SolanaMint)
                            )
                            Text(
                                text = "${state.address.take(6)}…${state.address.takeLast(4)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SolanaPurple.copy(alpha = 0.2f),
                            ) {
                                Text(
                                    text = "DEVNET",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFD6B8FF),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = onRefreshWallet,
                                enabled = !state.isRefreshingWallet,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text(
                                    if (state.isRefreshingWallet) "…" else "↻",
                                    color = SolanaMint,
                                )
                            }
                            TextButton(
                                onClick = onDisconnect,
                                enabled = !state.isLoading,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text(strings.exitWallet, color = TextSecondary)
                            }
                        }
                    }

                    // Tách rõ: Số dư thật On-chain Devnet vs Số dư mô phỏng (Paper Trading)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ElevatedSurface,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = "On-Chain SOL (Devnet)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                                Text(
                                    text = solBalance?.let { String.format(Locale.US, "%.4f SOL", it) } ?: "No data",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = solUsd?.let { String.format(Locale.US, "≈ $%,.2f", it) } ?: "Devnet RPC",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolanaMint,
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ElevatedSurface,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = "Paper USDC (Sim)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CautionAmber,
                                )
                                Text(
                                    text = String.format(Locale.US, "$%,.2f", state.paperPortfolio.paperUsdc),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Simulated balance",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Devnet wallet", state.address))
                                faucetError = runCatching { uriHandler.openUri("https://faucet.solana.com/") }.isFailure
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = SolanaPurple.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, SolanaPurple.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = "Devnet Faucet",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE3CCFF),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    // Các vị thế mô phỏng (định danh theo mint, tách riêng theo ví)
                    val activeHoldings = state.paperPortfolio.holdingsByMint.values.filter { it.quantity > 1e-6 }
                    if (activeHoldings.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            activeHoldings.forEach { pos ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CautionAmber.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        text = "Sim: ${formatTokenQty(pos.quantity)} ${pos.symbol}",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CautionAmber,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    if (faucetError) {
                        Text(
                            "Could not open the Devnet faucet. Your wallet address was copied.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CautionAmber,
                        )
                    }

                    state.walletStatusNote?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LensTabScreen(
    state: WalletUiState,
    strings: AppStrings,
    onOpenCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onScanQuery: (String) -> Unit,
    onSelectDetectedLabel: (DetectedLabel) -> Unit,
    onOpenTradeSheet: (LensAsset, TradeSide) -> Unit,
) {
    var queryInput by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()

    val displayPresets = remember(state.presets) {
        if (state.presets.isNotEmpty()) state.presets
        else listOf(
            PresetToken("solana", "Seeker / Phone", "Layer 1", "SOL", "Solana", "", null, null),
            PresetToken("gold", "Gold / Jewelry", "RWA Gold", "PAXG", "PAX Gold", "", null, null),
            PresetToken("bonk", "Dog / Meme", "Solana Meme", "BONK", "Bonk", "", null, null),
            PresetToken("jup", "Coffee / DeFi", "Solana DeFi", "JUP", "Jupiter", "", null, null),
            PresetToken("wif", "Hat / Culture", "Solana Meme", "WIF", "dogwifhat", "", null, null),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            border = BorderStroke(1.dp, SubtleBorder),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.scannerTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SolanaMint.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "AI VISION",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = SolanaMint,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Text(
                    text = strings.scannerSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )

                if (state.capturedPhoto == null) {
                    state.visionBanner?.let { banner ->
                        Text(banner, style = MaterialTheme.typography.bodySmall, color = CautionAmber)
                    }
                }

                state.capturedPhoto?.let { bmp ->
                    val frameColor = if (state.visionUnrecognized) CautionAmber else SolanaMint
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, frameColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Captured preview",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        state.visionBanner?.let { banner ->
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(Color(0xD90A0D14))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = "✦ $banner",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = frameColor,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val suggestions = remember(state.detectedLabels) { ObjectDetector.suggestions(state.detectedLabels) }
                    if (suggestions.isNotEmpty()) {
                        Text(
                            text = "Token suggestions by theme",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            suggestions.forEach { label ->
                                val selected = label.mappedQuery == state.selectedVisionQuery
                                val symbol = when (label.mappedQuery) {
                                    "gold" -> "PAXG"
                                    "solana" -> "SOL"
                                    else -> label.mappedQuery.uppercase(Locale.ROOT)
                                }
                                Surface(
                                    onClick = { onSelectDetectedLabel(label) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) SolanaMint.copy(alpha = 0.16f) else ElevatedSurface,
                                    border = BorderStroke(1.dp, if (selected) SolanaMint else SubtleBorder),
                                ) {
                                    Text(
                                        text = "$symbol · ${label.text}",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.horizontalGradient(listOf(SolanaPurple, SolanaMint)))
                            .clickable { onOpenCamera() }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.openCameraBtn,
                            color = Color(0xFF061310),
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onPickPhoto,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SolanaMint.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 10.dp),
                        modifier = Modifier.weight(0.7f),
                    ) {
                        Text(
                            text = "🖼️ Photo",
                            color = SolanaMint,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = queryInput,
                        onValueChange = { queryInput = it },
                        placeholder = { Text(strings.searchPlaceholder, color = TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { if (queryInput.isNotBlank()) onScanQuery(queryInput) },
                        enabled = !state.isScanning && queryInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Text(strings.scanBtn, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Text(
            text = strings.presetsTitle,
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary,
            fontWeight = FontWeight.SemiBold,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            displayPresets.forEach { preset ->
                val isSelected =
                    state.scannedAsset?.symbol?.equals(preset.symbol, ignoreCase = true) == true
                PresetTokenCard(
                    preset = preset,
                    selected = isSelected,
                    onClick = { onScanQuery(preset.id) },
                )
            }
        }

        if (state.isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = SolanaMint)
            }
        }

        state.scanError?.let { err ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "${strings.proxyErrorPrefix} $err\n${strings.proxyErrorHint}",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        state.scannedAsset?.let { asset ->
            AssetResultCard(
                asset = asset,
                paperHolding = state.paperHoldingForMint(asset.mint),
                strings = strings,
                isWalletBusy = state.isLoading,
                receipt = state.lastReceipt,
                walletError = state.message,
                onBuyClick = { onOpenTradeSheet(asset, TradeSide.BUY) },
                onSellClick = { onOpenTradeSheet(asset, TradeSide.SELL) },
            )
        }

        // Lịch sử các ý định đã ký (tách riêng theo địa chỉ ví đang kết nối)
        if (state.paperPortfolio.recentIntents.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, SubtleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Signed Intents (Off-chain • No funds moved)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    state.paperPortfolio.recentIntents.take(4).forEach { tx ->
                        val badgeColor = if (tx.side == TradeSide.BUY) SolanaMint else DangerRed
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = badgeColor.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = tx.side.name,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = "${formatTokenQty(tx.tokenAmount)} ${tx.symbol}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "$%,.2f Sim", tx.usdAmount),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun PresetTokenCard(
    preset: PresetToken,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) SolanaMint else SubtleBorder
    val bgColor = if (selected) ElevatedSurface else CardSurface
    val change = preset.priceChange24h
    val changeColor = if ((change ?: 0.0) >= 0) SolanaMint else DangerRed

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.width(136.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TokenLogo(imageUrl = preset.imageUrl, symbol = preset.symbol, size = 34.dp)
                Column {
                    Text(
                        text = preset.symbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                    )
                    Text(
                        text = preset.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = preset.objectLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            preset.priceUsd?.let { p ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatUsdPrice(p),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    change?.let { ch ->
                        Text(
                            text = String.format(Locale.US, "%+.1f%%", ch),
                            style = MaterialTheme.typography.labelSmall,
                            color = changeColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetResultCard(
    asset: LensAsset,
    paperHolding: Double,
    strings: AppStrings,
    isWalletBusy: Boolean,
    receipt: SignedOrderReceipt?,
    walletError: String?,
    onBuyClick: () -> Unit,
    onSellClick: () -> Unit,
) {
    val context = LocalContext.current
    var copiedMint by remember(asset.mint) { mutableStateOf(false) }

    val safety = asset.safety
    val safetyColor = when (safety?.level) {
        "SAFE" -> SolanaMint
        "CAUTION" -> CautionAmber
        "HIGH_RISK" -> DangerRed
        else -> TextSecondary
    }
    val change = asset.priceChange24h
    val changeColor = if ((change ?: 0.0) >= 0) SolanaMint else DangerRed
    val holdingUsd = asset.priceUsd?.let { paperHolding * it }
    val updatedTimeStr = remember(asset.fetchedAtMs) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(asset.fetchedAtMs))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, SubtleBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TokenLogo(imageUrl = asset.imageUrl, symbol = asset.symbol, size = 44.dp)
                    Column {
                        Text(
                            text = "${asset.objectLabel} • ${asset.category}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SolanaMint,
                        )
                        Text(
                            text = "${asset.name} (${asset.symbol})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = safetyColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, safetyColor.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = if (safety != null) "${safety.level} ${safety.score}" else "NOT RATED",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = safetyColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Copyable Mint Address + Timestamp cập nhật giá
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (asset.mint.isNotBlank()) {
                    val shortMint = if (asset.mint.length > 14) {
                        "${asset.mint.take(6)}…${asset.mint.takeLast(4)}"
                    } else asset.mint
                    Surface(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Solana Mint", asset.mint))
                            copiedMint = true
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, SubtleBorder),
                    ) {
                        Text(
                            text = if (copiedMint) "✓ Mint copied" else "Mint: $shortMint 📋",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copiedMint) SolanaMint else TextSecondary,
                        )
                    }
                }
                Text(
                    text = "Updated $updatedTimeStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = asset.priceUsd?.let { formatUsdPrice(it) } ?: "No price data",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = if (asset.priceUsd != null) TextPrimary else TextSecondary,
                )
                change?.let { ch ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = changeColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = String.format(Locale.US, "%+.2f%% (24h)", ch),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = changeColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Simulated Position for this exact Mint
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, SubtleBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Paper ${asset.symbol} (Sim)",
                        style = MaterialTheme.typography.labelMedium,
                        color = CautionAmber,
                    )
                    Text(
                        text = buildString {
                            append("${formatTokenQty(paperHolding)} ${asset.symbol}")
                            if (holdingUsd != null) {
                                append(String.format(Locale.US, " (≈ $%,.2f)", holdingUsd))
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricBox(
                    label = strings.poolLiquidity,
                    value = asset.liquidityUsd?.let { formatCompactUsd(it) } ?: "No data",
                    modifier = Modifier.weight(1f),
                )
                MetricBox(
                    label = strings.volume24h,
                    value = asset.volume24hUsd?.let { formatCompactUsd(it) } ?: "No data",
                    modifier = Modifier.weight(1f),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (safety != null && safety.reasons.isNotEmpty()) {
                    safety.reasons.forEach { reason ->
                        Text(
                            text = "✓ $reason",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                } else {
                    Text(
                        text = "• Not enough onchain liquidity/volume data to compute a safety score.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            // Minh bạch: Ký ý định mua/bán (Off-chain Signed Intent) — khóa nếu thiếu dữ liệu giá/mint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onBuyClick,
                    enabled = !isWalletBusy && asset.hasValidTradeData,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SolanaMint,
                        contentColor = Color(0xFF061310),
                        disabledContainerColor = ElevatedSurface,
                        disabledContentColor = TextSecondary,
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Sign Buy Intent", fontWeight = FontWeight.ExtraBold)
                }

                Button(
                    onClick = onSellClick,
                    enabled = !isWalletBusy && asset.hasValidTradeData && paperHolding > 0.0,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerRed,
                        contentColor = Color.White,
                        disabledContainerColor = ElevatedSurface,
                        disabledContentColor = TextSecondary,
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Sign Sell Intent", fontWeight = FontWeight.ExtraBold)
                }
            }

            receipt?.let { r ->
                val accent = if (r.side == TradeSide.BUY) SolanaMint else DangerRed
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "✓ ${r.side.name} Intent Signed — No funds transferred",
                            style = MaterialTheme.typography.labelLarge,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${r.side.name} ${formatTokenQty(r.tokenAmount)} ${r.symbol} (${String.format(Locale.US, "$%,.2f", r.usdAmount)} Paper USDC)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Sig: ${r.signature.take(18)}…${r.signature.takeLast(8)} • Slippage ${r.slippagePercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            walletError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElevatedSurface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "🦎 ${asset.attribution} • ${asset.source}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun FlexibleIntentSheetContent(
    asset: LensAsset,
    side: TradeSide,
    pulseExit: Boolean,
    paperUsdcBalance: Double,
    paperTokenBalance: Double,
    walletAddress: String?,
    isWalletBusy: Boolean,
    errorMessage: String?,
    onSwitchSide: (TradeSide) -> Unit,
    onCancel: () -> Unit,
    onConfirmIntent: (Double, Double) -> Unit,
) {
    val livePrice = asset.priceUsd ?: 0.0
    var amountText by remember(side, asset.mint, pulseExit) {
        mutableStateOf(
            if (pulseExit) java.math.BigDecimal.valueOf(paperTokenBalance).toPlainString()
            else if (side == TradeSide.BUY) "25"
            else if (paperTokenBalance > 0) String.format(Locale.US, "%.4f", paperTokenBalance * 0.5)
            else "0"
        )
    }
    var slippage by remember { mutableStateOf(0.5) }
    var mintConfirmed by remember(asset.mint, side, walletAddress) { mutableStateOf(false) }

    val parsedAmount = amountText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val isBuy = side == TradeSide.BUY
    val estimatedOutput = if (isBuy) {
        if (livePrice > 0) parsedAmount / livePrice else 0.0
    } else {
        parsedAmount * livePrice
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TokenLogo(imageUrl = asset.imageUrl, symbol = asset.symbol, size = 44.dp)
            Column {
                Text(
                    text = if (pulseExit) "Review Pulse exit (${asset.symbol})"
                    else "Sign ${if (isBuy) "Buy" else "Sell"} Intent (${asset.symbol})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                )
                Text(
                    text = "Off-chain Seeker signature • Simulated paper balance",
                    style = MaterialTheme.typography.labelSmall,
                    color = CautionAmber,
                )
            }
        }

        if (pulseExit) {
            Text("Exit to Paper USDC at the live pool price.", color = TextSecondary)
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElevatedSurface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(TradeSide.BUY to "Buy Intent", TradeSide.SELL to "Sell Intent").forEach { (tabSide, label) ->
                    val selected = side == tabSide
                    val bg = when {
                        selected && tabSide == TradeSide.BUY -> SolanaMint
                        selected && tabSide == TradeSide.SELL -> DangerRed
                        else -> Color.Transparent
                    }
                    val fg = if (selected && tabSide == TradeSide.BUY) Color(0xFF061310)
                    else if (selected) Color.White
                    else TextSecondary

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .clickable { onSwitchSide(tabSide) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = fg, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isBuy) "Amount (Paper USDC)" else "Quantity (${asset.symbol})",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
            Text(
                text = if (isBuy) {
                    String.format(Locale.US, "Sim Avail: $%,.2f", paperUsdcBalance)
                } else {
                    "Sim Avail: ${formatTokenQty(paperTokenBalance)} ${asset.symbol}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = CautionAmber,
                fontWeight = FontWeight.SemiBold,
            )
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { input ->
                if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                    amountText = input
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            suffix = { Text(if (isBuy) "USDC" else asset.symbol, fontWeight = FontWeight.Bold) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isBuy) {
                listOf(10.0 to "$10", 25.0 to "$25", 50.0 to "$50", 100.0 to "$100", paperUsdcBalance to "MAX").forEach { (valUsd, label) ->
                    Surface(
                        onClick = { amountText = String.format(Locale.US, "%.2f", valUsd) },
                        shape = RoundedCornerShape(10.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, SubtleBorder),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                listOf(0.25 to "25%", 0.50 to "50%", 0.75 to "75%", 1.0 to "MAX").forEach { (pct, label) ->
                    Surface(
                        onClick = { amountText = String.format(Locale.US, "%.4f", paperTokenBalance * pct) },
                        shape = RoundedCornerShape(10.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, SubtleBorder),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ElevatedSurface,
            border = BorderStroke(1.dp, SubtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConfirmRow(
                    "Estimated Output",
                    if (isBuy) "${formatTokenQty(estimatedOutput)} ${asset.symbol}"
                    else String.format(Locale.US, "$%,.2f Paper USDC", estimatedOutput)
                )
                ConfirmRow("Execution Type", "Signed Intent (No funds moved)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Max Slippage", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.5, 1.0, 2.0).forEach { s ->
                            val active = slippage == s
                            Surface(
                                onClick = { slippage = s },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) SolanaPurple.copy(alpha = 0.3f) else CardSurface,
                                border = BorderStroke(1.dp, if (active) SolanaPurple else SubtleBorder),
                            ) {
                                Text(
                                    text = "$s%",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) Color.White else TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                ConfirmRow(
                    "Wallet",
                    walletAddress?.let { "${it.take(6)}…${it.takeLast(4)} (Devnet)" } ?: "Connect on sign"
                )
            }
        }

        errorMessage?.let { err ->
            Text(text = err, style = MaterialTheme.typography.bodySmall, color = DangerRed)
        }

        Text("Solana token mint", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Text(asset.mint, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = mintConfirmed,
                onCheckedChange = { mintConfirmed = it },
                enabled = !isWalletBusy,
            )
            Text("I checked this mint for ${asset.symbol}", style = MaterialTheme.typography.bodySmall)
        }

        HorizontalDivider(color = SubtleBorder)

        val canSign = mintConfirmed && !isWalletBusy && parsedAmount.isFinite() && parsedAmount > 0.0 && livePrice > 0.0
        Button(
            onClick = { onConfirmIntent(parsedAmount, slippage) },
            enabled = canSign,
            modifier = Modifier
                .fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isBuy) SolanaMint else DangerRed,
                contentColor = if (isBuy) Color(0xFF061310) else Color.White,
            ),
        ) {
            Text(
                text = if (isWalletBusy) "Waiting for Wallet Signature…"
                else if (pulseExit) "Sign Pulse Exit Intent with Seeker"
                else "Sign ${if (isBuy) "Buy" else "Sell"} Intent with Seeker",
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleSmall,
            )
        }

        OutlinedButton(
            onClick = onCancel,
            enabled = !isWalletBusy,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SubtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Cancel", color = TextSecondary)
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ConfirmRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ElevatedSurface,
        border = BorderStroke(1.dp, SubtleBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
            )
        }
    }
}

private fun formatUsdPrice(price: Double): String = when {
    price >= 100 -> String.format(Locale.US, "$%,.2f", price)
    price >= 1 -> String.format(Locale.US, "$%.4f", price)
    price > 0 -> String.format(Locale.US, "$%.6f", price)
    else -> "No data"
}

private fun formatTokenQty(qty: Double): String = when {
    qty >= 1000 -> String.format(Locale.US, "%,.2f", qty)
    qty >= 1 -> String.format(Locale.US, "%.4f", qty)
    qty > 0 -> String.format(Locale.US, "%.6f", qty)
    else -> "0"
}

private fun formatCompactUsd(amount: Double): String = when {
    amount >= 1_000_000_000 -> String.format(Locale.US, "$%.2fB", amount / 1_000_000_000)
    amount >= 1_000_000 -> String.format(Locale.US, "$%.2fM", amount / 1_000_000)
    amount >= 1_000 -> String.format(Locale.US, "$%.1fK", amount / 1_000)
    amount > 0 -> String.format(Locale.US, "$%.0f", amount)
    else -> "No data"
}
