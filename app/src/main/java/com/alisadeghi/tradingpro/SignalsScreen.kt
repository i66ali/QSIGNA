package com.alisadeghi.tradingpro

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun fmtSignalTime(t: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(t))

@Composable
fun SignalsScreen(onOpen: (SignalRecord) -> Unit) {
    val context = LocalContext.current
    var signals by remember { mutableStateOf<List<SignalRecord>>(emptyList()) }
    var sideFilter by remember { mutableStateOf("ALL") }
    var showWeak by remember { mutableStateOf(false) }
    var onlyToday by remember { mutableStateOf(false) }
    var minConf by remember { mutableStateOf(Prefs.minConfidence) }
    var detail by remember { mutableStateOf<SignalRecord?>(null) }

    LaunchedEffect(Unit) {
        signals = SignalStore.all(context)
        Prefs.unreadSignals = 0
    }

    val startOfDay = remember {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.timeInMillis
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "سیگنال‌ها",
                color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                "پاک کردن همه", color = Red, fontSize = 11.sp,
                modifier = Modifier
                    .clickable {
                        SignalStore.clear(context)
                        signals = emptyList()
                    }
                    .padding(6.dp)
            )
        }

        Text(
            "حداقل اطمینان برای هشدار: $minConf%",
            color = Muted, fontSize = 11.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
        Row(
            Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ConfidenceEngine.OPTIONS.forEach { opt ->
                Box(
                    Modifier
                        .background(
                            if (minConf == opt) Green.copy(alpha = 0.25f) else Panel2,
                            MaterialTheme.shapes.small
                        )
                        .clickable {
                            minConf = opt
                            Prefs.minConfidence = opt
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        "$opt%",
                        color = if (minConf == opt) Green else Muted,
                        fontSize = 10.sp,
                        fontWeight = if (minConf == opt) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ALL" to "همه", "BUY" to "خرید", "SELL" to "فروش").forEach { (k, label) ->
                val bg = when {
                    sideFilter != k -> Panel2
                    k == "BUY" -> Green.copy(alpha = 0.25f)
                    k == "SELL" -> Red.copy(alpha = 0.25f)
                    else -> Blue.copy(alpha = 0.25f)
                }
                Box(
                    Modifier
                        .background(bg, MaterialTheme.shapes.small)
                        .clickable { sideFilter = k }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        label,
                        color = if (sideFilter == k) White else Muted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "نمایش سیگنال‌های ضعیف (زیر آستانه)",
                color = Muted, fontSize = 11.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = showWeak, onCheckedChange = { showWeak = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "فقط امروز",
                color = Muted, fontSize = 11.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = onlyToday, onCheckedChange = { onlyToday = it })
        }

        val filtered = signals.filter { r ->
            (sideFilter == "ALL" || r.side == sideFilter) &&
                (showWeak || r.confidence >= minConf) &&
                (!onlyToday || r.time >= startOfDay)
        }

        if (filtered.isEmpty()) {
            Text(
                "سیگنالی مطابق فیلترها یافت نشد",
                color = Muted, fontSize = 12.sp,
                modifier = Modifier.padding(top = 24.dp)
            )
        }

        filtered.forEach { rec ->
            val gradeColor = when (rec.grade) {
                "A+" -> Amber
                "A" -> Green
                "B" -> Blue
                else -> Muted
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { onOpen(rec) }
            ) {
                Row(
                    Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (rec.side == "BUY") "BUY" else "SELL",
                        color = if (rec.side == "BUY") GreenDark else Color.White,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(
                                if (rec.side == "BUY") Green else Red,
                                MaterialTheme.shapes.small
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                rec.symbol,
                                color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(rec.timeframe, color = Muted, fontSize = 10.sp)
                        }
                        Text(
                            "${Formats.price(rec.price, rec.digits)} · ${fmtSignalTime(rec.time)}",
                            color = Muted, fontSize = 10.sp
                        )
                        if (rec.summary.isNotBlank()) {
                            Text(
                                rec.summary,
                                color = Muted.copy(alpha = 0.8f),
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .background(gradeColor.copy(alpha = 0.2f), MaterialTheme.shapes.small)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "${rec.confidence}%",
                                color = gradeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(rec.grade, color = gradeColor, fontSize = 9.sp)
                    }
                    Text(
                        "ℹ",
                        color = Cyan,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .clickable { detail = rec }
                            .padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                    )
                }
            }
        }
    }

    detail?.let { rec ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = {
                Text(
                    "${rec.symbol} · ${rec.timeframe} · ${rec.side}",
                    color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "اطمینان: ${rec.confidence}%",
                            color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "گرید ${rec.grade}",
                            color = Amber, fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    ConfidenceEngine.factorsFromJson(rec.factorsJson).forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (f.passed) "✓" else "✗",
                                color = if (f.passed) Green else Red,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                f.name,
                                color = White, fontSize = 10.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${f.score}/${f.maxScore}",
                                color = Muted, fontSize = 10.sp
                            )
                        }
                        if (f.detail.isNotBlank()) {
                            Text(
                                f.detail,
                                color = Muted, fontSize = 9.sp,
                                modifier = Modifier.padding(start = 14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    detail = null
                    onOpen(rec)
                }) { Text("باز کردن چارت", color = Green) }
            },
            dismissButton = {
                TextButton(onClick = { detail = null }) {
                    Text("بستن", color = Muted)
                }
            }
        )
    }
}
