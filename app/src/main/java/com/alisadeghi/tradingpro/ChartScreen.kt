package com.alisadeghi.tradingpro

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private fun mergeLiveCandles(
    current: List<MarketCandle>,
    latestBars: List<MarketCandle>,
    quote: BiquoteRepository.Quote?
): List<MarketCandle> {
    val out = current.toMutableList()
    if (out.isEmpty()) {
        if (latestBars.isEmpty()) return out
        out.addAll(latestBars.sortedBy { it.time })
        for (i in 0 until out.size - 1) out[i] = out[i].copy(isOpen = false)
        out[out.size - 1] = out[out.size - 1].copy(isOpen = true)
    } else {
        for (i in 0 until out.size) {
            if (out[i].isOpen) out[i] = out[i].copy(isOpen = false)
        }
        val sortedLatest = latestBars.sortedBy { it.time }
        for (b in sortedLatest) {
            val last = out.last()
            if (b.time == last.time) {
                val merged = b.copy(
                    open = last.open,
                    high = max(last.high, b.high),
                    low = min(last.low, b.low),
                    close = b.close,
                    volume = b.volume,
                    isOpen = true
                )
                out[out.size - 1] = merged
            } else if (b.time > last.time) {
                out.add(b.copy(isOpen = true))
            }
        }
        if (out.isNotEmpty()) {
            out[out.size - 1] = out[out.size - 1].copy(isOpen = true)
        }
    }

    val bid = quote?.bid ?: Double.NaN
    if (bid.isFinite() && bid > 0.0 && out.isNotEmpty()) {
        val idx = out.size - 1
        val last = out[idx]
        out[idx] = last.copy(
            close = bid,
            high = max(last.high, bid),
            low = min(last.low, bid),
            isOpen = true
        )
    }
    while (out.size > 500) out.removeAt(0)
    return out
}

@Composable
fun ChartScreen(
    symbol: SymbolInfo,
    initialTf: String? = null,
    focusTime: Long? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var tf by remember { mutableStateOf(initialTf ?: Prefs.lastTf) }
    var candles by remember { mutableStateOf<List<MarketCandle>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<IndicatorResult?>(null) }
    var crossIdx by remember { mutableStateOf<Int?>(null) }
    var focusApplied by remember { mutableStateOf(false) }
    var alertsOn by remember { mutableStateOf(Prefs.alertsEnabled) }
    var live by remember { mutableStateOf<BiquoteRepository.Quote?>(null) }
    var visibleBars by remember { mutableStateOf(80) }
    var panBars by remember { mutableStateOf(0) }
    var priceScale by remember { mutableStateOf(1f) }
    var priceShift by remember { mutableStateOf(0f) }
    var fullChart by remember { mutableStateOf(false) }
    var panelTab by remember { mutableStateOf(0) }
    var s by remember { mutableStateOf(Prefs.indicator) }
    var hideMainCandles by remember { mutableStateOf(s.hideMainCandles) }
    var dailyCandles by remember { mutableStateOf<List<MarketCandle>>(emptyList()) }
    var trendMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isResumed by remember { mutableStateOf(true) }
    var balance by remember { mutableStateOf(Prefs.accountBalance) }
    var riskPct by remember { mutableStateOf(Prefs.riskPercent) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        alertsOn = granted
        Prefs.alertsEnabled = granted
        if (granted) {
            SignalNotifications.ensureChannels(context)
            AlertService.start(context)
        }
    }

    suspend fun loadTrends(name: String): Map<String, String> = coroutineScope {
        val tfs = listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d")
        val jobs = tfs.map { tfx ->
            async(Dispatchers.IO) {
                val bars = runCatching { BiquoteRepository.ohlc(name, tfx, 120) }.getOrNull()
                val tr = if (!bars.isNullOrEmpty()) {
                    IndicatorEngine.trendOfCloses(DoubleArray(bars.size) { bars[it].close })
                } else "FLAT"
                tfx to tr
            }
        }
        val map = jobs.awaitAll().toMap().toMutableMap()
        if (!map.containsKey("2h")) map["2h"] = map["1h"] ?: "FLAT"
        map["1w"] = if (map["1d"] == "BULL") "BULL" else if (map["1d"] == "BEAR") "BEAR" else "FLAT"
        map["1M"] = map["1w"] ?: "FLAT"
        map
    }

    suspend fun recomputeAsync() {
        val c = candles
        if (c.isEmpty()) return
        val computed = withContext(Dispatchers.Default) {
            runCatching {
                IndicatorEngine.compute(c, s, dailyCandles, trendMap, symbol.digits, balance, riskPct)
            }.getOrNull()
        }
        if (computed != null) result = computed
    }

    fun reloadNow() {
        scope.launch {
            val raw = runCatching { BiquoteRepository.ohlc(symbol.name, tf, 500) }.getOrNull()
            if (raw != null) {
                candles = raw
                dailyCandles = runCatching { BiquoteRepository.ohlc(symbol.name, "1d", 10) }.getOrDefault(emptyList())
                trendMap = runCatching { loadTrends(symbol.name) }.getOrDefault(emptyMap())
                recomputeAsync()
            }
        }
    }

    LaunchedEffect(symbol.name, tf) {
        Prefs.lastTf = tf
        Prefs.lastSymbol = symbol.name
        candles = emptyList()
        result = null
        crossIdx = null
        error = ""
        panBars = 0
        priceScale = 1f
        priceShift = 0f

        val raw = runCatching { BiquoteRepository.ohlc(symbol.name, tf, 500) }.getOrNull()
        if (raw == null) {
            error = "خطا در دریافت داده"
            return@LaunchedEffect
        }
        candles = raw
        dailyCandles = runCatching { BiquoteRepository.ohlc(symbol.name, "1d", 10) }.getOrDefault(emptyList())
        trendMap = runCatching { loadTrends(symbol.name) }.getOrDefault(emptyMap())
        recomputeAsync()

        if (focusTime != null && !focusApplied && candles.isNotEmpty()) {
            val idxExact = candles.indexOfFirst { it.time == focusTime }
            val target = if (idxExact >= 0) idxExact else candles.indices.minByOrNull { abs(candles[it].time - focusTime) }
            if (target != null) {
                crossIdx = target
                val total = candles.size
                val vis = visibleBars.coerceIn(20, max(total, 20))
                val wantStart = (target - vis / 2).coerceIn(0, max(0, total - vis))
                panBars = (total - vis - wantStart).coerceIn(0, max(0, total - vis))
                focusApplied = true
            }
        }

        var tick = 0
        while (isActive) {
            delay(2000)
            if (!isResumed) continue
            tick++
            val bundle = BiquoteRepository.liveBundle(symbol.name, tf, 5)
            if (bundle.quote != null) live = bundle.quote
            if (bundle.bars.isNotEmpty() || bundle.quote != null) {
                candles = withContext(Dispatchers.Default) {
                    mergeLiveCandles(candles, bundle.bars, bundle.quote)
                }
            }
            if (tick % 15 == 0) {
                trendMap = runCatching { loadTrends(symbol.name) }.getOrDefault(trendMap)
            }
            recomputeAsync()
        }
    }

    LaunchedEffect(s, balance, riskPct) {
        recomputeAsync()
    }

    val totalBars = result?.candles?.size ?: candles.size
    val lastCandle = candles.lastOrNull()
    val displayPrice = lastCandle?.close ?: Double.NaN
    val headerBid = if (displayPrice.isFinite()) displayPrice else (live?.bid ?: Double.NaN)
    val defaultSpread = if (displayPrice > 100.0) 0.14 else if (displayPrice > 1.0) 0.0002 else 0.00002
    val headerAsk = run {
        val q = live
        if (q != null && q.ask.isFinite() && displayPrice.isFinite() && displayPrice > 0.0 &&
            abs(q.ask - displayPrice) / displayPrice < 0.01) q.ask else headerBid + defaultSpread
    }

    fun zoomBy(factor: Float) {
        val newVis = (visibleBars * factor).toInt().coerceIn(20, max(totalBars, 20))
        visibleBars = newVis
        panBars = panBars.coerceIn(0, max(0, totalBars - newVis))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(8.dp)
    ) {
        if (!fullChart) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "‹ بازگشت", color = Blue, fontSize = 14.sp,
                    modifier = Modifier.clickable { onBack() }.padding(4.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(symbol.name, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                val posNow = result?.position ?: 0
                if (posNow != 0) {
                    Text(
                        if (posNow == 1) "LONG" else "SHORT",
                        color = if (posNow == 1) GreenDark else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(
                                if (posNow == 1) Green else Red,
                                MaterialTheme.shapes.small
                            )
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Box(
                    Modifier
                        .background(Panel2, MaterialTheme.shapes.small)
                        .clickable { fullChart = true }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) { Text("⛶", color = Cyan, fontSize = 12.sp) }
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Bid ${Formats.price(headerBid, symbol.digits)}",
                    color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Panel2, MaterialTheme.shapes.small)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Text(
                    "Ask ${Formats.price(headerAsk, symbol.digits)}",
                    color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Panel2, MaterialTheme.shapes.small)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Row(
                Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d").forEach { tfx ->
                    Box(
                        Modifier
                            .clickable { tf = tfx }
                            .background(if (tfx == tf) Green.copy(alpha = 0.22f) else Panel2, MaterialTheme.shapes.small)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) { Text(tfx, color = if (tfx == tf) Green else Muted, fontSize = 11.sp) }
                }
                Spacer(Modifier.width(4.dp))
                listOf("＋" to { zoomBy(0.75f) }, "−" to { zoomBy(1.3f) }, "⟲" to {
                    visibleBars = 80; panBars = 0; priceScale = 1f; priceShift = 0f
                }).forEach { (label, action) ->
                    Box(
                        Modifier
                            .background(Panel2, MaterialTheme.shapes.small)
                            .clickable { action() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) { Text(label, color = if (label == "⟲") Amber else Green, fontSize = 12.sp) }
                }
                Box(
                    Modifier
                        .background(Panel2, MaterialTheme.shapes.small)
                        .clickable { reloadNow() }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) { Text("⟳", color = Muted, fontSize = 12.sp) }
            }
            Row(
                Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    Modifier
                        .background(if (hideMainCandles) Green.copy(alpha = 0.25f) else Panel2, MaterialTheme.shapes.small)
                        .clickable {
                            hideMainCandles = !hideMainCandles
                            s = s.copy(hideMainCandles = hideMainCandles)
                            Prefs.indicator = s
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) { Text(if (hideMainCandles) "چارت اصلی: مخفی ✓" else "مخفی چارت اصلی", color = if (hideMainCandles) Green else Muted, fontSize = 9.sp) }

                Box(
                    Modifier
                        .background(if (s.linReg) Blue.copy(alpha = 0.25f) else Panel2, MaterialTheme.shapes.small)
                        .clickable { s = s.copy(linReg = !s.linReg); Prefs.indicator = s }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) { Text(if (s.linReg) "LinReg: روشن" else "LinReg: خاموش", color = if (s.linReg) Blue else Muted, fontSize = 9.sp) }

                Box(
                    Modifier
                        .background(if (s.showBollinger) Violet.copy(alpha = 0.25f) else Panel2, MaterialTheme.shapes.small)
                        .clickable { s = s.copy(showBollinger = !s.showBollinger); Prefs.indicator = s }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) { Text("BB", color = if (s.showBollinger) Violet else Muted, fontSize = 9.sp) }

                Box(
                    Modifier
                        .background(if (s.showVolumeProfile) Cyan.copy(alpha = 0.25f) else Panel2, MaterialTheme.shapes.small)
                        .clickable { s = s.copy(showVolumeProfile = !s.showVolumeProfile); Prefs.indicator = s }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) { Text("VP", color = if (s.showVolumeProfile) Cyan else Muted, fontSize = 9.sp) }

                Box(
                    Modifier
                        .background(if (s.showDivergence) Amber.copy(alpha = 0.25f) else Panel2, MaterialTheme.shapes.small)
                        .clickable { s = s.copy(showDivergence = !s.showDivergence); Prefs.indicator = s }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) { Text("Div", color = if (s.showDivergence) Amber else Muted, fontSize = 9.sp) }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 5.dp)
                .background(Panel, MaterialTheme.shapes.small)
        ) {
            if (candles.isEmpty()) {
                Text(
                    if (error.isNotEmpty()) "خطا: $error" else "در حال دریافت…",
                    color = Muted, modifier = Modifier.align(Alignment.Center)
                )
            } else {
                PriceChart(
                    candles = candles,
                    result = result,
                    settings = s,
                    digits = symbol.digits,
                    showLinReg = s.linReg,
                    showZones = s.showZones,
                    showSR = s.showSR,
                    showTrails = s.showTrailBuy || s.showTrailSell,
                    showMarkers = true,
                    showBollinger = s.showBollinger,
                    showVolumeProfile = s.showVolumeProfile,
                    showDivergence = s.showDivergence,
                    hideMainCandles = hideMainCandles,
                    crosshairIdx = crossIdx,
                    visibleCount = visibleBars,
                    panOffset = panBars,
                    priceScale = priceScale,
                    priceShift = priceShift,
                    onTransform = { v, p -> visibleBars = v; panBars = p },
                    onPriceTransform = { sc, sh -> priceScale = sc; priceShift = sh },
                    onTap = { crossIdx = it },
                    onCrosshair = { crossIdx = it }
                )
            }

            if (fullChart) {
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(Panel.copy(alpha = 0.82f), MaterialTheme.shapes.small)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        Modifier
                            .clickable { fullChart = false }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) { Text("بستن ⛶", color = Amber, fontSize = 11.sp) }
                    Box(
                        Modifier
                            .clickable { reloadNow() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) { Text("⟳", color = White, fontSize = 12.sp) }
                }
                Text(
                    "${symbol.name} | $tf | ${Formats.price(headerBid, symbol.digits)}",
                    color = White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Panel.copy(alpha = 0.82f), MaterialTheme.shapes.small)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        val shownCandle = crossIdx?.let { result?.candles?.getOrNull(it) ?: candles.getOrNull(it) } ?: (result?.candles?.lastOrNull() ?: candles.lastOrNull())
        if (!fullChart && shownCandle != null) {
            val d = symbol.digits
            val cVal = if (crossIdx == null && displayPrice.isFinite()) displayPrice else shownCandle.close
            Text(
                "O ${Formats.price(shownCandle.open, d)}  H ${Formats.price(shownCandle.high, d)}  L ${Formats.price(shownCandle.low, d)}  C ${Formats.price(cVal, d)}",
                color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (!fullChart && result != null) {
            val res = result!!
            Column(Modifier.padding(top = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Text(
                            when (res.position) {
                                1 -> "وضعیت: LONG"
                                -1 -> "وضعیت: SHORT"
                                else -> "وضعیت: FLAT"
                            },
                            color = when (res.position) {
                                1 -> GreenDark
                                -1 -> Color.White
                                else -> Muted
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(
                                    when (res.position) {
                                        1 -> Green
                                        -1 -> Red
                                        else -> Panel2
                                    },
                                    MaterialTheme.shapes.small
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text("هشدار ", color = Muted, fontSize = 10.sp)
                    Switch(
                        checked = alertsOn,
                        onCheckedChange = { enabled ->
                            if (enabled && android.os.Build.VERSION.SDK_INT >= 33 &&
                                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                alertsOn = enabled
                                Prefs.alertsEnabled = enabled
                                if (enabled) {
                                    SignalNotifications.ensureChannels(context)
                                    AlertService.start(context)
                                } else AlertService.stop(context)
                            }
                        }
                    )
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    listOf("داشبورد", "ترید و ریسک", "اندیکاتورها", "بک‌تست").forEachIndexed { idx, title ->
                        Box(
                            Modifier
                                .background(if (panelTab == idx) Green.copy(alpha = 0.22f) else Panel2, MaterialTheme.shapes.small)
                                .clickable { panelTab = idx }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(title, color = if (panelTab == idx) Green else Muted, fontSize = 10.sp)
                        }
                    }
                }

                val panelContent = when (panelTab) {
                    0 -> res.dashboard + "\n\n" + res.trendMatrix
                    1 -> res.tradePlanText
                    2 -> res.indicatorText
                    else -> res.backtestText
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 230.dp)
                ) {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        panelContent.split("\n").forEach { line ->
                            Text(
                                line,
                                color = if (line.contains("🟢") || line.contains("LONG")) Green
                                else if (line.contains("🔴") || line.contains("SHORT")) Red
                                else if (line.startsWith("━") || line.startsWith("📊") || line.startsWith("💰") || line.startsWith("📈") || line.startsWith("🎯") || line.startsWith("🧠") || line.startsWith("🧪")) White
                                else Muted,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
