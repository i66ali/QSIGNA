package com.alisadeghi.tradingpro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot() {
    var tab by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<SymbolInfo?>(null) }
    var pendingTf by remember { mutableStateOf<String?>(null) }
    var pendingFocus by remember { mutableStateOf<Long?>(null) }
    var unread by remember { mutableStateOf(Prefs.unreadSignals) }

    LaunchedEffect(Unit) {
        while (true) {
            unread = Prefs.unreadSignals
            delay(1500)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Green, background = Bg)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column {
                Row(
                    Modifier.fillMaxWidth().background(Bg).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Ali Sadeghi Trading Pro",
                        color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold
                    )
                }
                if (selected != null && tab == 0) {
                    key(selected!!.name, pendingTf, pendingFocus) {
                        ChartScreen(
                            symbol = selected!!,
                            initialTf = pendingTf,
                            focusTime = pendingFocus,
                            onBack = {
                                selected = null
                                pendingTf = null
                                pendingFocus = null
                            }
                        )
                    }
                } else {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp)
                    ) {
                        when (tab) {
                            0 -> ChartTab(onPick = {
                                selected = it
                                pendingTf = null
                                pendingFocus = null
                            })
                            1 -> SymbolsTab(onPick = {
                                selected = it
                                pendingTf = null
                                pendingFocus = null
                            })
                            2 -> SignalsScreen(onOpen = { rec ->
                                val cached = SymbolRepository.cached().firstOrNull { it.name == rec.symbol }
                                selected = cached ?: SymbolInfo(rec.symbol, "", "", "", rec.digits, true)
                                pendingTf = rec.timeframe
                                pendingFocus = rec.time
                                tab = 0
                            })
                            3 -> AlertsTab()
                            4 -> SettingsTab()
                        }
                    }
                    BottomBar(tab, unread) { tab = it }
                }
            }
        }
    }
}

@Composable
fun BottomBar(current: Int, unread: Int, onChange: (Int) -> Unit) {
    val items = listOf("چارت", "نمادها", "سیگنال‌ها", "هشدارها", "تنظیمات")
    Row(
        Modifier.fillMaxWidth().background(Panel).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        items.forEachIndexed { i, t ->
            Box {
                Box(
                    Modifier
                        .background(
                            if (i == current) Green.copy(alpha = 0.18f) else Color.Transparent,
                            MaterialTheme.shapes.small
                        )
                        .clickable { onChange(i) }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        t,
                        color = if (i == current) Green else Muted,
                        fontSize = 11.sp,
                        fontWeight = if (i == current) FontWeight.Bold else FontWeight.Normal
                    )
                }
                if (i == 2 && unread > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-4).dp)
                            .background(Red, CircleShape)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            if (unread > 99) "99+" else unread.toString(),
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChartTab(onPick: (SymbolInfo) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var symbols by remember { mutableStateOf<List<SymbolInfo>>(emptyList()) }
    var quotes by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }

    LaunchedEffect(Unit) {
        symbols = SymbolRepository.getAll(context)
        scope.launch {
            while (true) {
                val watch = Prefs.watchlist.toList()
                val map = coroutineScope {
                    watch.map { w ->
                        async {
                            val q = runCatching { BiquoteRepository.quote(w) }.getOrNull()
                            val bid = q?.bid ?: Double.NaN
                            if (bid.isFinite() && bid > 0.0) w to bid else null
                        }
                    }.awaitAll().filterNotNull().toMap()
                }
                if (map.isNotEmpty()) quotes = quotes + map
                delay(4000)
            }
        }
    }

    SectionCard("واچ‌لیست من") {
        if (symbols.isEmpty()) Text("در حال بارگذاری…", color = Muted, fontSize = 12.sp)
        symbols.filter { Prefs.isWatched(it.name) }.forEach { s ->
            val price = quotes[s.name]
            Row(
                Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(s.description, color = Muted, fontSize = 10.sp)
                }
                if (price != null) Text(
                    Formats.price(price, s.digits),
                    color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Green.copy(alpha = 0.12f), MaterialTheme.shapes.small)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }

    SectionCard("دسترسی سریع") {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val quick = listOf("XAUUSD", "EURUSD", "GBPUSD", "BTCUSD", "ETHUSD", "US30", "NAS100")
            quick.forEach { qName ->
                val sym = symbols.firstOrNull { it.name.equals(qName, true) }
                if (sym != null) {
                    Box(
                        Modifier
                            .background(Panel2, MaterialTheme.shapes.small)
                            .clickable { onPick(sym) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) { Text(sym.name, color = Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
fun SymbolsTab(onPick: (SymbolInfo) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(AssetGroup.ALL) }
    var symbols by remember { mutableStateOf<List<SymbolInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    var scanTf by remember { mutableStateOf(Prefs.scanTimeframe) }
    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf(0) }
    var scanTotal by remember { mutableStateOf(0) }
    var scanErrors by remember { mutableStateOf(0) }
    var scanSignals by remember { mutableStateOf<List<ScanSignal>>(emptyList()) }
    var scanStatus by remember { mutableStateOf("") }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        symbols = SymbolRepository.getAll(context)
        loading = false
    }

    if (group == AssetGroup.FOREX || group == AssetGroup.CRYPTO) {
        val target = if (group == AssetGroup.FOREX) 30 else 100
        val gName = if (group == AssetGroup.FOREX) "فارکس" else "کریپتو"
        Card(
            colors = CardDefaults.cardColors(containerColor = Panel2),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
            Column(Modifier.padding(10.dp)) {
                Text(
                    "🔍 اسکن خودکار گروه $gName (تا $target نماد)",
                    color = Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
                Row(
                    Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d").forEach { tfx ->
                        Box(
                            Modifier
                                .background(
                                    if (scanTf == tfx) Green.copy(alpha = 0.25f) else Panel,
                                    MaterialTheme.shapes.small
                                )
                                .clickable {
                                    if (!scanning) {
                                        scanTf = tfx
                                        Prefs.scanTimeframe = tfx
                                    }
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                tfx,
                                color = if (scanTf == tfx) Green else Muted,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (scanning) {
                                scanJob?.cancel()
                                scanning = false
                                scanStatus = "متوقف شد"
                            } else {
                                scanning = true
                                scanned = 0; scanTotal = 0; scanErrors = 0
                                scanSignals = emptyList()
                                scanStatus = "آماده‌سازی..."
                                scanJob = scope.launch {
                                    val all = SymbolRepository.getAll(context)
                                    val universe = GroupUniverse.resolve(all, group)
                                    scanTotal = universe.size
                                    scanStatus = "شروع اسکن ${universe.size} نماد..."
                                    val resList = GroupScanner.scanGroup(
                                        context = context,
                                        universe = universe,
                                        timeframe = scanTf,
                                        settings = Prefs.indicator,
                                        bars = 260,
                                        concurrency = 4
                                    ) { sc, total, sigs, errs, status ->
                                        scope.launch {
                                            scanned = sc
                                            scanTotal = total
                                            scanErrors = errs
                                            scanSignals = sigs
                                            scanStatus = status
                                        }
                                    }
                                    scanning = false
                                    scanStatus = "پایان اسکن: ${resList.size} سیگنال"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (scanning) Red else Green
                        )
                    ) {
                        Text(
                            if (scanning) "توقف اسکن" else "شروع اسکن",
                            color = GreenDark, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (scanning || scanTotal > 0) {
                        Text("$scanned / $scanTotal", color = Muted, fontSize = 11.sp)
                    }
                    if (scanErrors > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text("خطا: $scanErrors", color = Red, fontSize = 10.sp)
                    }
                }
                if (scanStatus.isNotEmpty()) {
                    Text(
                        scanStatus, color = Muted, fontSize = 10.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (scanTotal > 0 && scanning) {
                    LinearProgressIndicator(
                        progress = { scanned.toFloat() / scanTotal.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        color = Green
                    )
                }
                if (scanSignals.isNotEmpty()) {
                    Text(
                        "سیگنال‌های یافت‌شده (${scanSignals.size}):",
                        color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    scanSignals.sortedByDescending { it.time }.forEach { sig ->
                        val sym = symbols.firstOrNull { it.name == sig.symbol }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { if (sym != null) onPick(sym) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (sig.side == "BUY") "🟢 BUY" else "🔴 SELL",
                                fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                color = if (sig.side == "BUY") GreenDark else Color.White,
                                modifier = Modifier
                                    .background(
                                        if (sig.side == "BUY") Green else Red,
                                        MaterialTheme.shapes.small
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${sig.symbol} | ${sig.timeframe}",
                                    color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Price ${Formats.price(sig.price, sig.digits)} | RSI ${Formats.num(sig.rsi)} | ADX ${Formats.num(sig.adx)} | اطمینان ${sig.confidence}% (${sig.grade})",
                                    color = Muted, fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    OutlinedTextField(
        value = query, onValueChange = { query = it },
        label = { Text("جستجوی نماد (مثلاً XAUUSD یا BTC)") },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Green,
            unfocusedBorderColor = Color(0xFF2A2F3A)
        )
    )
    Row(
        Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            AssetGroup.ALL, AssetGroup.FOREX, AssetGroup.CRYPTO,
            AssetGroup.METALS, AssetGroup.INDEX, AssetGroup.COMMODITY
        ).forEach { g ->
            Box(
                Modifier.clickable { group = g }
                    .background(
                        if (g == group) Green.copy(alpha = 0.2f) else Panel2,
                        MaterialTheme.shapes.small
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    g.fa,
                    color = if (g == group) Green else Muted,
                    fontSize = 11.sp,
                    fontWeight = if (g == group) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
    if (loading) Text("در حال دریافت کاتالوگ از biquote.io…", color = Muted, fontSize = 11.sp)
    val filtered = symbols.filter {
        (group == AssetGroup.ALL || BiquoteRepository.groupOf(it) == group) &&
            (query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true))
    }.take(200)
    Text("${filtered.size} نماد (از ${symbols.size})", color = Muted, fontSize = 10.sp)
    filtered.forEach { s ->
        val watched = Prefs.isWatched(s.name)
        var w by remember(s.name) { mutableStateOf(watched) }
        var bell by remember(s.name) { mutableStateOf(Prefs.isSymbolAlertEnabled(s.name)) }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).clickable { onPick(s) }) {
                Text(s.name, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    s.type + (if (s.exchange.isNotBlank()) " · " + s.exchange else ""),
                    color = Muted, fontSize = 9.sp
                )
            }
            Text(
                if (bell) "🔔" else "🔕",
                color = if (bell) Green else Muted, fontSize = 16.sp,
                modifier = Modifier.clickable {
                    bell = !bell
                    Prefs.setSymbolAlertEnabled(s.name, bell)
                }.padding(6.dp)
            )
            Text(
                if (w) "★" else "☆", color = Amber, fontSize = 18.sp,
                modifier = Modifier.clickable {
                    w = !w
                    if (w) Prefs.addWatch(s.name) else Prefs.removeWatch(s.name)
                }.padding(6.dp)
            )
        }
    }
}

@Composable
fun AlertsTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var globalTfs by remember { mutableStateOf(Prefs.alertTimeframes) }
    var symbols by remember { mutableStateOf<List<SymbolInfo>>(emptyList()) }
    var editingSymbol by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        symbols = SymbolRepository.getAll(context)
    }

    SectionCard("پایش پس‌زمینه") {
        var svc by remember { mutableStateOf(Prefs.serviceEnabled) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "پایش در پس‌زمینه (سرویس)",
                color = White, fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = svc, onCheckedChange = {
                svc = it
                Prefs.serviceEnabled = it
                if (it) AlertService.start(context) else AlertService.stop(context)
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "لرزش هنگام سیگنال",
                color = White, fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            var vib by remember { mutableStateOf(Prefs.vibrateOnSignal) }
            Switch(checked = vib, onCheckedChange = {
                vib = it
                Prefs.vibrateOnSignal = it
            })
        }
        var poll by remember { mutableStateOf(Prefs.pollSeconds.toString()) }
        OutlinedTextField(
            value = poll, onValueChange = { poll = it.filter { c -> c.isDigit() } },
            label = { Text("فاصله اسکن (ثانیه)") }, modifier = Modifier.fillMaxWidth()
        )
        TextButton(onClick = {
            Prefs.pollSeconds = (poll.toIntOrNull() ?: 60).coerceIn(20, 600)
            poll = Prefs.pollSeconds.toString()
        }) { Text("ذخیره فاصله اسکن", color = Green) }
        Button(
            onClick = {
                scope.launch {
                    val all = SymbolRepository.getAll(context)
                    AlertsEngine.scanWatchlist(context, all, Prefs.indicator)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Green)
        ) { Text("اسکن دستی الان", color = GreenDark) }
    }

    SectionCard("اسکن خودکار گروهی در پس‌زمینه") {
        var auto by remember { mutableStateOf(Prefs.autoGroupScan) }
        var type by remember { mutableStateOf(Prefs.autoGroupScanType) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("فعال", color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = auto, onCheckedChange = {
                auto = it
                Prefs.autoGroupScan = it
            })
        }
        Row(
            Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "NONE" to "خاموش",
                "FOREX" to "فارکس (30)",
                "CRYPTO" to "کریپتو (100)"
            ).forEach { (k, label) ->
                Box(
                    Modifier
                        .background(
                            if (type == k) Green.copy(alpha = 0.25f) else Panel2,
                            MaterialTheme.shapes.small
                        )
                        .clickable {
                            type = k
                            Prefs.autoGroupScanType = k
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        label,
                        color = if (type == k) Green else Muted,
                        fontSize = 10.sp
                    )
                }
            }
        }
        Text(
            "در صورت فعال بودن، سرویس پس‌زمینه هر چند دقیقه یک‌بار گروه انتخاب‌شده را با تایم‌فریم اسکن (پیش‌فرض 15m) بررسی می‌کند.",
            color = Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp)
        )
    }

    SectionCard("تایم‌فریم‌های پیش‌فرض هشدار") {
        Row(
            Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d").forEach { tfx ->
                val on = globalTfs.contains(tfx)
                Box(
                    Modifier.clickable {
                        globalTfs = if (on) globalTfs - tfx else globalTfs + tfx
                        Prefs.alertTimeframes = globalTfs
                    }
                        .background(
                            if (on) Green.copy(alpha = 0.25f) else Panel2,
                            MaterialTheme.shapes.small
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(tfx, color = if (on) Green else Muted, fontSize = 10.sp)
                }
            }
        }
    }

    SectionCard("تنظیم هشدار برای هر نماد") {
        val watched = symbols.filter { Prefs.isWatched(it.name) }
        if (watched.isEmpty()) Text(
            "اول از تب نمادها چند نماد را ستاره دار کن.",
            color = Muted, fontSize = 11.sp
        )
        watched.forEach { s ->
            key(s.name, tick) {
                val enabled = Prefs.isSymbolAlertEnabled(s.name)
                val tfs = Prefs.symbolTimeframes(s.name)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            s.name, color = White, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "تایم‌فریم: " + (if (tfs == Prefs.alertTimeframes)
                                "پیش‌فرض (" + tfs.joinToString(",") + ")"
                            else tfs.joinToString(",")),
                            color = Muted, fontSize = 10.sp,
                            modifier = Modifier.clickable { editingSymbol = s.name }
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = {
                        Prefs.setSymbolAlertEnabled(s.name, it)
                        tick++
                    })
                }
            }
        }
    }

    val editName = editingSymbol
    if (editName != null) {
        var chosen by remember(editName) { mutableStateOf(Prefs.symbolTimeframes(editName)) }
        AlertDialog(
            onDismissRequest = { editingSymbol = null },
            title = {
                Text(
                    "تایم‌فریم هشدار $editName",
                    color = White, fontSize = 14.sp
                )
            },
            text = {
                Column {
                    listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d").forEach { tfx ->
                        val on = chosen.contains(tfx)
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                chosen = if (on) chosen - tfx else chosen + tfx
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (on) "☑" else "☐", color = Green, fontSize = 14.sp)
                            Text("  $tfx", color = White, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.setSymbolTimeframes(editName, chosen)
                    editingSymbol = null
                    tick++
                }) { Text("ذخیره", color = Green) }
            },
            dismissButton = {
                TextButton(onClick = { editingSymbol = null }) {
                    Text("انصراف", color = Muted)
                }
            }
        )
    }

    SectionCard("تلگرام (اختیاری)") {
        var token by remember { mutableStateOf(Prefs.telegramToken) }
        var chat by remember { mutableStateOf(Prefs.telegramChat) }
        var status by remember { mutableStateOf("") }
        OutlinedTextField(
            value = token, onValueChange = { token = it },
            label = { Text("Bot Token") }, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = chat, onValueChange = { chat = it },
            label = { Text("Chat ID") }, modifier = Modifier.fillMaxWidth()
        )
        Row {
            TextButton(onClick = {
                Prefs.telegramToken = token
                Prefs.telegramChat = chat
                status = if (SignalNotifications.sendTelegram(token, chat, "✅ اتصال Trading Pro v4.3 تست شد"))
                    "ارسال موفق" else "ارسال ناموفق"
            }) { Text("فعالسازی + تست", color = Green) }
            Text(
                status, color = Muted, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }
    }
}

@Composable
fun SettingsTab(onSave: (IndicatorSettings) -> Unit = {}) {
    var s by remember { mutableStateOf(Prefs.indicator) }
    var bal by remember { mutableStateOf(Prefs.accountBalance.toString()) }
    var risk by remember { mutableStateOf(Prefs.riskPercent.toString()) }

    SectionCard("مدیریت ریسک و سرمایه") {
        NumberRow("موجودی حساب", Prefs.accountBalance) {
            Prefs.accountBalance = it
            bal = it.toString()
        }
        NumberRow("درصد ریسک هر معامله (%)", Prefs.riskPercent) {
            Prefs.riskPercent = it.coerceIn(0.1, 20.0)
            risk = Prefs.riskPercent.toString()
        }
    }

    SectionCard("نمایش چارت") {
        SwitchRow("مخفی کردن چارت اصلی (کندل‌های بازار)", s.hideMainCandles) {
            s = s.copy(hideMainCandles = it)
            Prefs.indicator = s
            onSave(s)
        }
        SwitchRow("کندل‌های LinReg", s.linReg) { s = s.copy(linReg = it) }
        SwitchRow("بولینگر باند روی چارت", s.showBollinger) { s = s.copy(showBollinger = it) }
        SwitchRow("پروفایل حجم (POC/VAH/VAL)", s.showVolumeProfile) { s = s.copy(showVolumeProfile = it) }
        SwitchRow("نمایش واگرایی RSI", s.showDivergence) { s = s.copy(showDivergence = it) }
    }

    SectionCard("اندیکاتور روی چارت (مطابق Pine)") {
        SwitchRow("تریلینگ خرید UT Bot", s.showTrailBuy) { s = s.copy(showTrailBuy = it) }
        SwitchRow("تریلینگ فروش UT Bot", s.showTrailSell) { s = s.copy(showTrailSell = it) }
        NumberRow("حساسیت خرید (a_buy)", s.aBuy) { s = s.copy(aBuy = it) }
        NumberRow("دوره ATR خرید (c_buy)", s.cBuy.toDouble()) { s = s.copy(cBuy = it.toInt()) }
        NumberRow("حساسیت فروش (a_sell)", s.aSell) { s = s.copy(aSell = it) }
        NumberRow("دوره ATR فروش (c_sell)", s.cSell.toDouble()) { s = s.copy(cSell = it.toInt()) }
        NumberRow("طول رگرسیون (linreg_length)", s.linregLength.toDouble()) { s = s.copy(linregLength = it.toInt()) }
        NumberRow("هموارسازی سیگنال (signal_length)", s.signalLength.toDouble()) { s = s.copy(signalLength = it.toInt()) }
        SwitchRow("سیگنال SMA (در غیر این صورت EMA)", s.smaSignal) { s = s.copy(smaSignal = it) }
        SwitchRow("زون‌های Longevity", s.showZones) { s = s.copy(showZones = it) }
        NumberRow("طول Longevity (len_z)", s.longevityLength.toDouble()) { s = s.copy(longevityLength = it.toInt()) }
        SwitchRow("خطوط حمایت و مقاومت (S/R)", s.showSR) { s = s.copy(showSR = it) }
        SwitchRow("پنل داشبورد", s.showDashboard) { s = s.copy(showDashboard = it) }
    }

    SectionCard("اندیکاتورهای پنل") {
        NumberRow("MACD Fast", s.macdFast.toDouble()) { s = s.copy(macdFast = it.toInt()) }
        NumberRow("MACD Slow", s.macdSlow.toDouble()) { s = s.copy(macdSlow = it.toInt()) }
        NumberRow("MACD Signal", s.macdSignal.toDouble()) { s = s.copy(macdSignal = it.toInt()) }
        NumberRow("Stoch Length", s.stochLength.toDouble()) { s = s.copy(stochLength = it.toInt()) }
        NumberRow("Stoch K", s.stochK.toDouble()) { s = s.copy(stochK = it.toInt()) }
        NumberRow("Stoch D", s.stochD.toDouble()) { s = s.copy(stochD = it.toInt()) }
        NumberRow("RSI Length", s.rsiLength.toDouble()) { s = s.copy(rsiLength = it.toInt()) }
        NumberRow("Volume MA Length", s.volMaLen.toDouble()) { s = s.copy(volMaLen = it.toInt()) }
    }

    Button(
        onClick = {
            Prefs.indicator = s
            Prefs.accountBalance = bal.toDoubleOrNull() ?: Prefs.accountBalance
            Prefs.riskPercent = (risk.toDoubleOrNull() ?: Prefs.riskPercent).coerceIn(0.1, 20.0)
            onSave(s)
        },
        colors = ButtonDefaults.buttonColors(containerColor = Green),
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
    ) { Text("ذخیره تنظیمات", color = GreenDark, fontWeight = FontWeight.Bold) }
}

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun NumberRow(title: String, value: Double, onChange: (Double) -> Unit) {
    var txt by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = txt, onValueChange = { v -> txt = v; v.toDoubleOrNull()?.let(onChange) },
        label = { Text(title) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, color = White)
    )
}
