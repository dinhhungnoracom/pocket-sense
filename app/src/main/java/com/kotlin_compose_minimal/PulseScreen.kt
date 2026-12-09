package com.kotlin_compose_minimal

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.kotlin_compose_minimal.ui.theme.CardSurface
import com.kotlin_compose_minimal.ui.theme.CautionAmber
import com.kotlin_compose_minimal.ui.theme.DangerRed
import com.kotlin_compose_minimal.ui.theme.SolanaMint
import com.kotlin_compose_minimal.ui.theme.SubtleBorder
import com.kotlin_compose_minimal.ui.theme.TextPrimary
import com.kotlin_compose_minimal.ui.theme.TextSecondary
import java.util.Locale
import java.text.DateFormat
import java.util.Date
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun PulseScreen(state: WalletUiState, viewModel: MainViewModel) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState == Lifecycle.State.RESUMED
    val mint = state.pulseMint
    val live = state.pulseSnapshot?.takeIf { it.mint == mint && it.isFresh() }
    var demo by remember(mint) { mutableStateOf(false) }
    var simulatedDump by remember(mint, demo) { mutableStateOf(false) }
    val settings = state.pulseSettings
    var replayId by remember(mint) { mutableStateOf<Pair<Long, Boolean>?>(null) }
    val replay = replayId?.let { (startedAt, simulated) ->
        state.pulseEpisodes.firstOrNull { it.startedAtMs == startedAt && it.simulated == simulated }
    }
    var replayIndex by remember(replayId) { mutableIntStateOf(0) }
    var playing by remember(replayId) { mutableStateOf(false) }
    var demoFrames by remember(mint) { mutableStateOf<List<PulseFrame>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var showTokenPicker by remember { mutableStateOf(false) }
    var eject by remember(mint, demo) { mutableFloatStateOf(0f) }
    val displayed = when {
        simulatedDump -> PulseSnapshot.dumpDemo
        demo -> PulseSnapshot.stableDemo
        else -> live
    }
    val frame = when {
        replay != null -> replay.frames.getOrNull(replayIndex)
        demo -> demoFrames.getOrNull(if (simulatedDump) 1 else 0)
        live != null -> state.pulseFrame?.takeIf { it.atMs == live.observedAtMs }
        else -> null
    }
    val bpm = if (replay != null) frame?.bpm else displayed?.bpm
    val alert = frame?.isAlert(settings.threshold) == true
    val holding = mint?.let { state.paperHoldingForMint(it) } ?: 0.0
    val canReview = replay == null && resumed && alert && holding > 0 && (live?.priceUsd ?: 0.0) > 0 &&
        !state.isLoading && state.pendingOrderAsset == null
    val tint = when {
        alert -> DangerRed
        bpm == null -> TextSecondary
        bpm >= 90 -> CautionAmber
        else -> SolanaMint
    }

    if (showTokenPicker) {
        PulseTokenPicker(viewModel, onDismiss = { showTokenPicker = false })
    }

    LaunchedEffect(resumed, mint, refresh) {
        if (!resumed || mint == null) return@LaunchedEffect
        while (true) {
            viewModel.refreshPulse(mint)
            delay(35_000)
        }
    }
    LaunchedEffect(demo) {
        if (demo) {
            demoFrames = simulatedPulseFrames(System.currentTimeMillis() + 1400)
            delay(1_400)
            simulatedDump = true
            viewModel.recordPulseDemo(demoFrames)
        }
    }
    LaunchedEffect(replayId, playing, resumed) {
        if (!playing || !resumed || replay == null) return@LaunchedEffect
        while (replayIndex < replay.frames.lastIndex) {
            delay(750)
            replayIndex++
        }
        playing = false
    }

    PulseHardware(
        vibrateBpm = (bpm ?: settings.threshold).takeIf {
            resumed && alert && replay == null && settings.enabled && state.pendingOrderAsset == null && mint != null
        },
        strength = settings.strength,
        cooldownSeconds = settings.cooldownSeconds,
        allowHaptic = { mint?.let { viewModel.allowPulseHaptic(it, SystemClock.elapsedRealtime(), settings.cooldownSeconds) } == true },
        listenForShake = canReview,
        onShake = { viewModel.openPulseExit(demo) },
    )

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("RugPulse", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text("Solana mainnet pool signals for your watchlist.", color = TextSecondary)
        TextButton(onClick = { showTokenPicker = true }) { Text("Add token") }
        if (state.pulseTokens.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.pulseTokens.forEach { token ->
                    FilterChip(
                        selected = token.mint == mint,
                        onClick = { viewModel.selectPulseToken(token.mint) },
                        label = { Text("${token.symbol} · ${token.mint.takeLast(4)}") },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { refresh++ }, enabled = !state.pulseLoading) { Text("Refresh") }
                TextButton(onClick = { mint?.let(viewModel::removePulseToken) }) { Text("Remove selected") }
            }
        }
        TextButton(onClick = { replayId = null; demo = !demo }) { Text(if (demo) "Return to live" else "Simulate Dump") }
        if (mint != null) {
            PulseReplayControls(state.pulseEpisodes, replay, replayIndex, playing,
                onSelect = {
                    demo = false
                    replayId = it.startedAtMs to it.simulated
                },
                onSeek = {
                    playing = false
                    replayIndex = it
                },
                onPlay = {
                    if (!playing && replayIndex == replay?.frames?.lastIndex) replayIndex = 0
                    playing = !playing
                },
                onClose = { replayId = null },
            )
        }
        Card(colors = CardDefaults.cardColors(containerColor = CardSurface), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        replay?.simulated == true -> "REPLAY · SIMULATED"
                        replay != null -> "REPLAY · RECORDED"
                        simulatedDump -> "SIMULATED DUMP"
                        demo -> "SIMULATED BASELINE"
                        else -> "LIVE POOL SIGNALS"
                    },
                    color = tint,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    bpm?.let { "$it BPM" } ?: "— BPM",
                    style = MaterialTheme.typography.headlineMedium,
                    color = tint,
                    fontWeight = FontWeight.Bold,
                )
                PulseTrace(bpm?.takeIf { resumed }, tint)
                Text(
                    when {
                        alert -> "High risk signal"
                        bpm == null && state.pulseLoading -> "Refreshing pool signals…"
                        bpm == null && state.pulseSnapshot != null && live == null -> "Pool data expired. Refresh to resume."
                        bpm == null -> "Waiting for price, liquidity and trade activity"
                        bpm >= 90 -> "Elevated activity"
                        else -> "Lower activity"
                    },
                    color = tint,
                )
                if (!demo && replay == null && state.pulseError != null) Text(state.pulseError, color = CautionAmber)
                if (frame != null) {
                    PulseMetric("Price · 5m", pulsePercent(frame.change5m))
                    if (replay == null) PulseMetric("Price · 1h", pulsePercent(displayed?.change1h))
                    PulseMetric("Sell share · recent 5m trades", frame.sellShare5m?.let {
                        String.format(Locale.US, "%.0f%%", it * 100)
                    } ?: "—")
                    if (!demo && replay == null && live != null) Text(
                        "Pool ${live.pool.take(6)}…${live.pool.takeLast(4)} · Data by CoinGecko",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
                Text("Pulse BPM is a heuristic for pool activity and risk.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        if (frame != null) PoolLiquidityPanel(frame.pools)
        Text("Emergency Eject", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(
            when {
                replay != null -> "Return to live monitoring to review an exit."
                !alert -> "Available during a high-risk alert."
                holding <= 0 -> "A paper position in this token is required to review an exit."
                live?.priceUsd == null -> "Wait for a fresh live price to review an exit."
                else -> "Shake twice or slide to review an off-chain exit to Paper USDC."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        Slider(
            value = eject,
            onValueChange = { eject = it },
            onValueChangeFinished = {
                val completed = eject >= 0.98f
                eject = 0f
                if (canReview && completed) viewModel.openPulseExit(demo)
            },
            enabled = canReview,
            modifier = Modifier.semantics { contentDescription = "Emergency Eject" },
        )
        if (mint != null) PulseHapticSettings(settings, viewModel::updatePulseSettings)
    }
}

@Composable
private fun PulseTokenPicker(viewModel: MainViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var mintInput by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<LensAsset?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun lookup(query: String) {
        result = null
        error = null
        loading = true
        scope.launch {
            try {
                result = viewModel.lookupPulseToken(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Could not load token data. Try again."
            } finally {
                loading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add token") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a token or paste its Solana mainnet mint address.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { lookup("jup") }, enabled = !loading) { Text("JUP") }
                    TextButton(onClick = { lookup("wif") }, enabled = !loading) { Text("WIF") }
                }
                OutlinedTextField(
                    value = mintInput,
                    onValueChange = {
                        mintInput = it
                        result = null
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Solana mint address") },
                    enabled = !loading,
                    singleLine = true,
                )
                TextButton(
                    onClick = {
                        val mint = mintInput.trim()
                        if (isSolanaWalletAddress(mint)) lookup(mint)
                        else error = "Enter a valid 32-byte Solana mint address."
                    },
                    enabled = !loading && mintInput.isNotBlank(),
                ) { Text("Look up mint") }
                if (loading) Text("Checking token and pools…")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                result?.let { token ->
                    Text("${token.name} (${token.symbol})", fontWeight = FontWeight.Bold)
                    Text(token.mint, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    result?.let {
                        viewModel.followPulseToken(it)
                        onDismiss()
                    }
                },
                enabled = result != null && !loading,
            ) { Text("Follow token") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PoolLiquidityPanel(pools: List<PulsePoolChange>) {
    Text("Liquidity by pool", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    if (pools.isEmpty()) {
        Text("Pool breakdown unavailable.", color = TextSecondary)
        return
    }
    Text("Top ${pools.size} pools · last 5 min. USD reserves can also change with price.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    pools.sortedByDescending { it.notable }.forEach { change ->
        val pool = change.pool
        Card(
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(pool.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                if (isSolanaWalletAddress(pool.address)) Text(pool.address, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                Text("Current liquidity: ${pool.liquidityUsd?.let(::pulseUsd) ?: "—"}", color = TextSecondary)
                val drop = change.declineUsd
                val from = change.baselineAtMs
                if (drop != null && drop > 0 && from != null) {
                    Text(
                        "Reserve down ${pulseUsd(drop)} (${String.format(Locale.US, "%.1f%%", change.declinePercent ?: 0.0)}) over ${pulseDuration(change.atMs - from)}",
                        color = if (change.notable) CautionAmber else TextSecondary,
                    )
                } else if (from == null && pool.liquidityUsd != null) {
                    Text("Collecting a reserve baseline", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                val removed = pool.removals
                Text(
                    when {
                        removed != null -> {
                            val span = if (removed.count == 1) "1 event · ${pulseDuration(change.atMs - removed.lastAtMs)} before sample"
                            else "${removed.count} events over ${pulseDuration(removed.lastAtMs - removed.firstAtMs)}"
                            "Confirmed withdrawals: ${if (removed.partial) "at least " else ""}${pulseUsd(removed.usd)} · $span"
                        }
                        pool.eventsAvailable -> "No withdrawal events observed in 5 min."
                        else -> "Withdrawal events unavailable. Reserve changes are estimates."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (removed != null) CautionAmber else TextSecondary,
                )
            }
        }
    }
}

private fun pulseUsd(usd: Double): String =
    if (usd >= 100) String.format(Locale.US, "$%,.0f", usd) else String.format(Locale.US, "$%,.2f", usd)

private fun pulseDuration(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0) / 1000).toInt()
    return if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
}

@Composable
private fun PulseReplayControls(
    episodes: List<PulseEpisode>,
    replay: PulseEpisode?,
    index: Int,
    playing: Boolean,
    onSelect: (PulseEpisode) -> Unit,
    onSeek: (Int) -> Unit,
    onPlay: () -> Unit,
    onClose: () -> Unit,
) {
    Text("Alert history", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    if (episodes.isEmpty()) Text("No recorded alerts for this token.", color = TextSecondary)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val date = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
        episodes.forEach { event ->
            FilterChip(
                selected = replay != null && event.startedAtMs == replay.startedAtMs && event.simulated == replay.simulated,
                onClick = { onSelect(event) },
                label = { Text("${if (event.simulated) "Demo" else "Alert"} · ${date.format(Date(event.startedAtMs))}") },
            )
        }
    }
    if (replay != null) {
        Text("Sample ${index + 1} of ${replay.frames.size} · +${pulseDuration(replay.frames[index].atMs - replay.frames.first().atMs)}", color = TextSecondary)
        if (replay.frames.size > 1) {
            Slider(
                value = index.toFloat(),
                onValueChange = { onSeek(it.roundToInt()) },
                valueRange = 0f..replay.frames.lastIndex.toFloat(),
                steps = replay.frames.size - 2,
                modifier = Modifier.semantics { contentDescription = "Alert replay timeline" },
            )
        }
        Row {
            TextButton(onClick = onPlay, enabled = replay.frames.size > 1) { Text(if (playing) "Pause replay" else "Play replay") }
            TextButton(onClick = onClose) { Text("Close replay") }
        }
    }
}

@Composable
private fun PulseHapticSettings(settings: PulseAlertSettings, onChange: (PulseAlertSettings) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Haptic alerts", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Switch(checked = settings.enabled, onCheckedChange = { onChange(settings.copy(enabled = it)) },
            modifier = Modifier.semantics { contentDescription = "Haptic alerts" })
    }
    Text("BPM alert threshold: ${settings.threshold}", color = TextSecondary)
    var threshold by remember(settings.threshold) { mutableFloatStateOf(settings.threshold.toFloat()) }
    Slider(
        value = threshold,
        onValueChange = { threshold = it },
        onValueChangeFinished = { onChange(settings.copy(threshold = threshold.roundToInt())) },
        valueRange = 90f..170f,
        steps = 15,
        modifier = Modifier.semantics { contentDescription = "BPM alert threshold" },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Soft", "Medium", "Strong").forEachIndexed { index, label ->
            FilterChip(
                selected = settings.strength == index + 1,
                onClick = { onChange(settings.copy(strength = index + 1)) },
                label = { Text(label) },
            )
        }
    }
    Text("Time between vibration bursts", color = TextSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(15, 30, 60, 120).forEach { seconds ->
            FilterChip(
                selected = settings.cooldownSeconds == seconds,
                onClick = { onChange(settings.copy(cooldownSeconds = seconds)) },
                label = { Text("${seconds}s") },
            )
        }
    }
}

private fun pulsePercent(value: Double?): String =
    value?.let { String.format(Locale.US, "%+.2f%%", it) } ?: "—"

@Composable
private fun PulseMetric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
}

@Composable
private fun PulseTrace(bpm: Int?, tint: Color) {
    // Read animation state inside Canvas to redraw without recomposing the dashboard.
    val phase = bpm?.let {
        rememberInfiniteTransition(label = "pulse trace").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(60_000 / it, easing = LinearEasing)),
            label = "heartbeat phase",
        )
    }
    Canvas(Modifier.fillMaxWidth().height(105.dp).semantics { contentDescription = "Heartbeat visualization" }) {
        for (index in 0..10) {
            val x = size.width * index / 10
            drawLine(SubtleBorder, Offset(x, 0f), Offset(x, size.height))
        }
        for (index in 0..4) {
            val y = size.height * index / 4
            drawLine(SubtleBorder, Offset(0f, y), Offset(size.width, y))
        }
        val progress = phase?.value ?: 0f
        val amplitude = if ((bpm ?: 0) >= PulseSnapshot.ALERT_BPM) 0.47f else 0.29f
        val trace = Path()
        for (index in 0..280) {
            val ratio = index / 280f
            val beat = (ratio * 3f - progress + 1f) % 1f
            val wave = if (bpm == null) 0f else pulseWave(beat)
            val y = size.height * (0.55f - amplitude * wave)
            if (index == 0) trace.moveTo(0f, y) else trace.lineTo(size.width * ratio, y)
        }
        drawPath(trace, tint, style = Stroke(2.dp.toPx()))
    }
}

private fun pulseWave(phase: Float): Float {
    fun peak(center: Float, width: Float): Float {
        val distance = (phase - center) / width
        return exp(-distance * distance)
    }
    return 0.12f * peak(0.17f, 0.05f) - 0.18f * peak(0.30f, 0.02f) +
        peak(0.36f, 0.035f) - 0.35f * peak(0.43f, 0.025f) + 0.21f * peak(0.64f, 0.09f)
}

@Composable
private fun PulseHardware(
    vibrateBpm: Int?,
    strength: Int,
    cooldownSeconds: Int,
    allowHaptic: () -> Boolean,
    listenForShake: Boolean,
    onShake: () -> Unit,
) {
    val context = LocalContext.current
    val currentOnShake by rememberUpdatedState(onShake)
    val currentBpm by rememberUpdatedState(vibrateBpm)
    val canVibrate by rememberUpdatedState(allowHaptic)
    val shouldVibrate = vibrateBpm != null
    LaunchedEffect(context, shouldVibrate, strength, cooldownSeconds) {
        if (!shouldVibrate) return@LaunchedEffect
        val vibrator = findPulseVibrator(context)?.takeIf { it.hasVibrator() } ?: return@LaunchedEffect
        try {
            while (true) {
                val bpm = currentBpm ?: break
                if (canVibrate()) {
                    val pulse = pulseVibration(bpm, strength)
                    vibrator.vibrate(VibrationEffect.createWaveform(pulse.first, pulse.second, -1))
                }
                delay(1000)
            }
        } finally {
            vibrator.cancel()
        }
    }
    DisposableEffect(context, listenForShake) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = if (listenForShake) manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
        val detector = PulseShakeDetector()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                if (detector.sample(sqrt(x * x + y * y + z * z), event.timestamp / 1_000_000)) currentOnShake()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { if (sensor != null) manager?.unregisterListener(listener) }
    }
}

@Suppress("DEPRECATION")
private fun findPulseVibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else context.getSystemService(Vibrator::class.java)
