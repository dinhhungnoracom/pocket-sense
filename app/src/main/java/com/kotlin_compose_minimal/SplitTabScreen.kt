package com.kotlin_compose_minimal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kotlin_compose_minimal.ui.theme.CardSurface
import com.kotlin_compose_minimal.ui.theme.CautionAmber
import com.kotlin_compose_minimal.ui.theme.ElevatedSurface
import com.kotlin_compose_minimal.ui.theme.SolanaMint
import com.kotlin_compose_minimal.ui.theme.SolanaPurple
import com.kotlin_compose_minimal.ui.theme.SubtleBorder
import com.kotlin_compose_minimal.ui.theme.TextPrimary
import com.kotlin_compose_minimal.ui.theme.TextSecondary
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SplitTabScreen(
    state: WalletUiState,
    onSnapReceipt: () -> Unit,
    onUploadReceiptPhoto: () -> Unit,
    onApplySampleReceipt: (String, String, Int) -> Unit,
    onAmountChange: (String) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onChangePeople: (Int) -> Unit,
    onSelectToken: (String) -> Unit,
    onSelectRole: (SplitRole) -> Unit,
    onSelectRecipientStatus: (RecipientWalletStatus) -> Unit,
    onFriendWalletChange: (String) -> Unit,
    onFriendNameChange: (String) -> Unit,
    onRefreshQuote: () -> Unit,
    onConnectWallet: () -> Unit,
    onSignSplitAction: () -> Unit,
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val currencies = listOf("USD", "VND", "EUR", "JPY", "KRW")
    val payTokens = listOf("SOL", "USDC", "BONK", "JUP", "WIF", "PAXG")
    val amount = remember(state.splitBillAmount, state.splitCurrency) {
        parseBillAmount(state.splitBillAmount, state.splitCurrency)
    }
    val fiatSplit = remember(amount, state.splitPeople) {
        amount?.let { splitFiat(it, state.splitPeople) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Receipt OCR Card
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
                        text = "BillSnap Receipt Split",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SolanaPurple.copy(alpha = 0.22f),
                    ) {
                        Text(
                            text = "ON-DEVICE OCR",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD6B8FF),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Text(
                    text = "Scan a receipt or enter the total. Split the fiat amount offline and get a live USDC quote for collection or a signed payback intent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )

                if (state.splitPhoto == null) {
                    state.splitOcrBanner?.let { banner ->
                        Text(banner, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }

                state.splitPhoto?.let { bmp ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, SolanaMint.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Receipt photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        state.splitOcrBanner?.let { banner ->
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(Color(0xD90A0D14))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "✦ $banner",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolanaMint,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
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
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.horizontalGradient(listOf(SolanaPurple, SolanaMint)))
                            .clickable { onSnapReceipt() }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "📷 Camera OCR",
                            color = Color(0xFF061310),
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    OutlinedButton(
                        onClick = onUploadReceiptPhoto,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SolanaMint.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "🖼️ Upload Bill",
                            color = SolanaMint,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        Triple("240000", "VND", 4) to "☕ Coffee • 240k VND (÷4)",
                        Triple("128.50", "USD", 3) to "🍣 Sushi • $128.50 (÷3)",
                        Triple("6800", "JPY", 2) to "🍜 Ramen • ¥6,800 (÷2)",
                    ).forEach { (sample, label) ->
                        Surface(
                            onClick = { onApplySampleReceipt(sample.first, sample.second, sample.third) },
                            shape = RoundedCornerShape(10.dp),
                            color = ElevatedSurface,
                            border = BorderStroke(1.dp, SubtleBorder),
                        ) {
                            Text(
                                text = label,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // 2. Bill Controls Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            border = BorderStroke(1.dp, SubtleBorder),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.splitBillAmount,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*[.,]?\\d*$"))) {
                                onAmountChange(input)
                            }
                        },
                        label = { Text("Total Bill (${state.splitCurrency})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = onRefreshQuote,
                        enabled = !state.isFetchingSplitQuote && !state.isReadingSplitReceipt && amount != null,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    ) {
                        Text(if (state.isFetchingSplitQuote) "…" else "Quote", fontWeight = FontWeight.Bold)
                    }
                }

                if (state.splitRawSnippet.isNotBlank()) {
                    Text(
                        text = "Receipt text: ${state.splitRawSnippet}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                if (amount == null && state.splitBillAmount.isNotBlank()) {
                    Text(
                        text = "Enter a positive amount in valid ${state.splitCurrency} units.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CautionAmber,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    currencies.forEach { cur ->
                        val active = state.splitCurrency == cur
                        Surface(
                            onClick = { onSelectCurrency(cur) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) SolanaMint.copy(alpha = 0.18f) else ElevatedSurface,
                            border = BorderStroke(1.dp, if (active) SolanaMint else SubtleBorder),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cur,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) SolanaMint else TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Split between",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { if (state.splitPeople > 2) onChangePeople(state.splitPeople - 1) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        ) {
                            Text("−", fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "${state.splitPeople} people",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                        )
                        OutlinedButton(
                            onClick = { if (state.splitPeople < 12) onChangePeople(state.splitPeople + 1) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        ) {
                            Text("+", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                fiatSplit?.let { split ->
                    Text(
                        text = "Fiat split (offline)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    if (split.extraShareCount > 0) {
                        Text(
                            text = "${split.extraShareCount} × ${formatFiatShare(split.extraShare, state.splitCurrency)}",
                            color = TextPrimary,
                        )
                    }
                    Text(
                        text = "${split.regularShareCount} × ${formatFiatShare(split.baseShare, state.splitCurrency)}",
                        color = TextPrimary,
                    )
                }

                Text(
                    text = "Reference conversion token",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    payTokens.forEach { sym ->
                        val active = state.splitTokenSymbol == sym
                        Surface(
                            onClick = { onSelectToken(sym) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) SolanaPurple.copy(alpha = 0.28f) else ElevatedSurface,
                            border = BorderStroke(1.dp, if (active) SolanaPurple else SubtleBorder),
                        ) {
                            Text(
                                text = sym,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Color.White else TextSecondary,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }

        if (state.isFetchingSplitQuote) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = SolanaMint)
            }
        }

        state.splitError?.let { err ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Quote error: $err",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        val quote = state.splitQuote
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
                Text(
                    text = "Collect in USDC (Solana Devnet). SOL, BONK, JUP, WIF and PAXG are reference conversions only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                val usdc = billSplitUsdcAmount(quote?.perPersonUsdc)
                Text(
                    text = usdc?.let { "Average per person: $it USDC" }
                        ?: "Get a valid USDC quote to unlock QR and signing.",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (usdc != null) SolanaMint else TextSecondary,
                )
                quote?.let {
                    val updatedAt = remember(it.fetchedAtMs) {
                        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(it.fetchedAtMs))
                    }
                    val reference = it.perPersonTokenAmount?.let { qty ->
                        "Reference: ${formatSplitQty(qty)} ${it.tokenSymbol}. "
                    }.orEmpty()
                    Text(
                        text = "${reference}${it.attribution} • Updated $updatedAt",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }

                // Role Selector: Who paid the bill?
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedSurface)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        SplitRole.I_PAID_COLLECT to "💰 I Paid (Collect)",
                        SplitRole.FRIEND_PAID_PAYBACK to "💸 Friend Paid (Pay)",
                    ).forEach { (role, label) ->
                        val selected = state.splitRole == role
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) SolanaMint else Color.Transparent)
                                .clickable { onSelectRole(role) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color(0xFF061310) else TextSecondary,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                if (state.splitRole == SplitRole.I_PAID_COLLECT) {
                    CollectFromFriendsSection(
                        context = context,
                        walletAddress = state.address,
                        quote = quote,
                        amount = amount,
                        currency = state.splitCurrency,
                        people = state.splitPeople,
                        onRestoreBill = onApplySampleReceipt,
                        onConnectWallet = onConnectWallet,
                    )
                } else {
                    PayFriendBackSection(
                        context = context,
                        state = state,
                        quote = quote,
                        onSelectRecipientStatus = onSelectRecipientStatus,
                        onFriendWalletChange = onFriendWalletChange,
                        onFriendNameChange = onFriendNameChange,
                        onSignSplitAction = onSignSplitAction,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CollectFromFriendsSection(
    context: Context,
    walletAddress: String?,
    quote: SplitQuote?,
    amount: BigDecimal?,
    currency: String,
    people: Int,
    onRestoreBill: (String, String, Int) -> Unit,
    onConnectWallet: () -> Unit,
) {
    var copiedAddr by remember(walletAddress) { mutableStateOf(false) }

    if (walletAddress == null) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ElevatedSurface,
            border = BorderStroke(1.dp, SubtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Connect your Solana wallet to generate your Solana Pay QR code so friends can pay you back.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Button(onClick = onConnectWallet, shape = RoundedCornerShape(12.dp)) {
                    Text("Connect Seeker Wallet", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    val store = remember(context) { BillCollectionStore(context) }
    var collection by remember(walletAddress) { mutableStateOf(store.read(walletAddress)) }
    val draft = remember(amount, currency, people, quote) {
        if (amount == null || quote == null) null else BillCollection.create(amount, currency, people, quote)
    }
    val saved = collection
    val matchesBill = saved?.matchesBill(amount, currency, people) == true
    var replaceCollection by remember(walletAddress, draft?.id) { mutableStateOf(false) }
    var selectedShare by rememberSaveable(walletAddress, saved?.id) { mutableStateOf(2) }
    val friendShares = remember(saved?.id) { saved?.shares()?.drop(1).orEmpty() }
    val share = friendShares.firstOrNull { it.number == selectedShare }
    val solanaPayUri = if (matchesBill && share != null && share.number !in saved.received) {
        QrCodeHelper.buildShareUri(walletAddress, share.usdc, message = "Bill ${saved.id}, share ${share.number}/${saved.people}")
    } else null
    val qrBitmap = remember(solanaPayUri) {
        solanaPayUri?.let { QrCodeHelper.generateQrBitmap(it, 440) }
    }
    var savedQrNote by remember(solanaPayUri) { mutableStateOf<String?>(null) }
    val createQrFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) {
            val saved = qrBitmap?.let { QrCodeHelper.writeQr(context, uri, it) } == true
            savedQrNote = if (saved) "Saved QR image" else "Could not save QR image"
        }
    }

    if (replaceCollection && draft != null) {
        AlertDialog(
            onDismissRequest = { replaceCollection = false },
            title = { Text("Replace the saved collection?") },
            text = { Text("Starting a new collection replaces the saved bill and its payment marks on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    store.save(walletAddress, draft)
                    collection = draft
                    replaceCollection = false
                }) { Text("Start new collection") }
            },
            dismissButton = { TextButton(onClick = { replaceCollection = false }) { Text("Cancel") } },
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ElevatedSurface,
        border = BorderStroke(1.dp, SolanaMint.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Collect individual shares (USDC Devnet)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SolanaMint,
            )
            TextButton(
                enabled = draft != null,
                onClick = {
                    draft?.let {
                        if (saved == null) {
                            store.save(walletAddress, it)
                            collection = it
                        } else {
                            replaceCollection = true
                        }
                    }
                },
            ) {
                Text(if (saved == null) "Start collection" else "Start new collection")
            }

            if (saved == null) {
                Text(
                    text = "Start a collection to lock the current USDC quote and create a QR for each friend. Share 1 is yours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            } else {
                CollectionSharePicker(saved, friendShares, selectedShare) { selectedShare = it }
                if (!matchesBill) {
                    Text(
                        text = "Restore this bill to use its saved QR amounts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    TextButton(onClick = { onRestoreBill(saved.amount.toPlainString(), saved.currency, saved.people) }) {
                        Text("Restore saved bill")
                    }
                } else if (share != null) {
                    val received = share.number in saved.received
                    val usdc = share.usdc.stripTrailingZeros().toPlainString()
                    Text(
                        text = "Share ${share.number}: ${formatFiatShare(share.fiat, saved.currency)} · $usdc USDC",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    if (share.usdc.signum() > 0) {
                        OutlinedButton(onClick = {
                            val updated = saved.copy(
                                received = if (received) saved.received - share.number else saved.received + share.number,
                            )
                            store.save(walletAddress, updated)
                            collection = updated
                        }) {
                            Text(if (received) "Undo received mark" else "Mark as received")
                        }
                    }
                }
            }

            if (qrBitmap != null) {
                Text(
                    text = "This QR requests the amount for the selected share.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .size(190.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "Solana Pay QR Code",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    text = "On Android, swipe down twice, tap Scan QR code in Quick Settings, then open the result in your wallet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }

            Surface(
                onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("Solana Wallet", walletAddress))
                    copiedAddr = true
                },
                shape = RoundedCornerShape(10.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleBorder),
            ) {
                Text(
                    text = if (copiedAddr) "✓ Wallet address copied"
                    else "${walletAddress.take(10)}…${walletAddress.takeLast(8)} 📋",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (copiedAddr) SolanaMint else TextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        qrBitmap?.let { bitmap ->
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                                createQrFile.launch("PocketSense_QR.png")
                            } else {
                                val saved = QrCodeHelper.saveQrToGallery(context, bitmap)
                                savedQrNote = if (saved) "Saved QR image to Pictures/PocketSense" else "Could not save QR image"
                            }
                        }
                    },
                    enabled = qrBitmap != null,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save QR", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        if (solanaPayUri != null && qrBitmap != null) {
                            QrCodeHelper.shareText(
                                context,
                                "Pocket Sense Bill Split",
                                "Pay your bill share on Solana Devnet using USDC.\n$solanaPayUri",
                            )
                        }
                    },
                    enabled = qrBitmap != null,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SolanaMint,
                        contentColor = Color(0xFF061310),
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Share Pay Link", fontWeight = FontWeight.ExtraBold)
                }
            }

            savedQrNote?.let { note ->
                Text(text = note, style = MaterialTheme.typography.labelSmall, color = SolanaMint)
            }
        }
    }
}

@Composable
private fun CollectionSharePicker(
    collection: BillCollection,
    shares: List<CollectionShare>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val payable = shares.count { it.usdc.signum() > 0 }
    Text(
        text = "${formatFiatShare(collection.amount, collection.currency)} · ${collection.people} people · Bill ${collection.id}",
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
    )
    Text(
        text = "${collection.received.size}/$payable marked received · Tracked manually on this device. Share 1 is yours.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shares.forEach { share ->
            val status = when {
                share.number in collection.received -> "Received"
                share.usdc.signum() == 0 -> "No payment"
                else -> "Unpaid"
            }
            FilterChip(
                selected = share.number == selected,
                onClick = { onSelect(share.number) },
                label = { Text("Share ${share.number} · $status") },
            )
        }
    }
}

@Composable
private fun PayFriendBackSection(
    context: Context,
    state: WalletUiState,
    quote: SplitQuote?,
    onSelectRecipientStatus: (RecipientWalletStatus) -> Unit,
    onFriendWalletChange: (String) -> Unit,
    onFriendNameChange: (String) -> Unit,
    onSignSplitAction: () -> Unit,
) {
    val canSign = !state.isLoading && billSplitUsdcAmount(quote?.perPersonUsdc) != null
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Sub-mode: Người thanh toán đã có ví Pocket Sense / Solana hay chưa?
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                RecipientWalletStatus.HAS_WALLET to "Has Pocket / Solana Wallet",
                RecipientWalletStatus.NO_WALLET_YET to "No Wallet Yet",
            ).forEach { (status, label) ->
                val active = state.recipientWalletStatus == status
                Surface(
                    onClick = { onSelectRecipientStatus(status) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) SolanaPurple.copy(alpha = 0.28f) else ElevatedSurface,
                    border = BorderStroke(1.dp, if (active) SolanaPurple else SubtleBorder),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) Color.White else TextSecondary,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        if (state.recipientWalletStatus == RecipientWalletStatus.HAS_WALLET) {
            val validAddress = remember(state.friendWalletAddress) {
                isSolanaWalletAddress(state.friendWalletAddress)
            }
            OutlinedTextField(
                value = state.friendWalletAddress,
                onValueChange = onFriendWalletChange,
                label = { Text("Friend's Pocket Sense / Solana Address") },
                placeholder = { Text("Paste recipient wallet address…") },
                singleLine = true,
                isError = state.friendWalletAddress.isNotBlank() && !validAddress,
                supportingText = {
                    if (state.friendWalletAddress.isNotBlank() && !validAddress) {
                        Text("Enter a Base58 address that decodes to 32 bytes.")
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            // Nút điền nhanh địa chỉ ví bạn bè mẫu để giám khảo test 1 chạm
            Surface(
                onClick = { onFriendWalletChange("7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU") },
                shape = RoundedCornerShape(8.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, SubtleBorder),
            ) {
                Text(
                    text = "Fill sample friend address (demo)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }

            Button(
                onClick = onSignSplitAction,
                enabled = canSign && validAddress,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SolanaMint,
                    contentColor = Color(0xFF061310),
                    disabledContainerColor = ElevatedSurface,
                    disabledContentColor = TextSecondary,
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (state.isLoading) "Waiting for Seeker Wallet…"
                    else "Sign Payback Intent (Unpaid)",
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CautionAmber.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Sign a verifiable IOU for your friend. The bill share remains unpaid until you send the funds separately.",
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                )
            }

            OutlinedTextField(
                value = state.friendName,
                onValueChange = onFriendNameChange,
                label = { Text("Friend's Name (optional)") },
                placeholder = { Text("e.g. Minh, Alex…") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = onSignSplitAction,
                enabled = canSign,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SolanaPurple,
                    contentColor = Color.White,
                    disabledContainerColor = ElevatedSurface,
                    disabledContentColor = TextSecondary,
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (state.isLoading) "Signing IOU…"
                    else "Sign Payment IOU (Unpaid)",
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        state.lastSplitReceipt?.let { receipt ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SolanaMint.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, SolanaMint.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Signed off-chain proof • Unpaid",
                        style = MaterialTheme.typography.labelLarge,
                        color = SolanaMint,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = receipt,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                    OutlinedButton(
                        onClick = {
                            QrCodeHelper.shareText(context, "Pocket Sense BillSnap Signed Proof", receipt)
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SolanaMint.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Share Signed Proof", color = SolanaMint, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun formatSplitQty(qty: Double): String = when {
    qty >= 1000 -> String.format(Locale.US, "%,.2f", qty)
    qty >= 1 -> String.format(Locale.US, "%.4f", qty)
    qty > 0 -> String.format(Locale.US, "%.6f", qty)
    else -> "0"
}
