package com.alisadeghi.tradingpro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PriceChart(
    candles: List<MarketCandle>,
    result: IndicatorResult?,
    settings: IndicatorSettings,
    digits: Int,
    showLinReg: Boolean,
    showZones: Boolean,
    showSR: Boolean,
    showTrails: Boolean,
    showMarkers: Boolean,
    showBollinger: Boolean,
    showVolumeProfile: Boolean,
    showDivergence: Boolean,
    hideMainCandles: Boolean,
    crosshairIdx: Int?,
    modifier: Modifier = Modifier,
    visibleCount: Int = 80,
    panOffset: Int = 0,
    priceScale: Float = 1f,
    priceShift: Float = 0f,
    onTransform: (Int, Int) -> Unit = { _, _ -> },
    onPriceTransform: (Float, Float) -> Unit = { _, _ -> },
    onTap: (Int?) -> Unit = {},
    onCrosshair: (Int?) -> Unit = {}
) {
    val axisW = 70.dp
    val density = LocalDensity.current
    val textSizePx = with(density) { 9.dp.toPx() }
    val labelSizePx = with(density) { 8.5.dp.toPx() }

    val bars by rememberUpdatedState(result?.candles ?: candles)
    val curVisible by rememberUpdatedState(visibleCount)
    val curPan by rememberUpdatedState(panOffset)
    val curScale by rememberUpdatedState(priceScale)
    val curShift by rememberUpdatedState(priceShift)
    val curCross by rememberUpdatedState(crosshairIdx)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val b = bars
                    if (b.isEmpty()) return@detectTransformGestures
                    val plotW = size.width - axisW.toPx()
                    val onAxis = centroid.x > plotW - 18.dp.toPx()
                    if (onAxis) {
                        val newScale = (curScale * zoom).coerceIn(0.3f, 5f)
                        val newShift = (curShift - pan.y / max(size.height.toFloat(), 1f)).coerceIn(-3f, 3f)
                        onPriceTransform(newScale, newShift)
                    } else {
                        val newVis = if (zoom != 1f) {
                            (curVisible / zoom).roundToInt().coerceIn(20, max(b.size, 20))
                        } else curVisible
                        val barW = plotW / max(newVis, 1)
                        val deltaBars = (pan.x / barW).roundToInt()
                        val newPan = (curPan + deltaBars).coerceIn(0, max(0, b.size - newVis))
                        onTransform(newVis, newPan)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        val b = bars
                        if (b.isEmpty()) { onTap(null); return@detectTapGestures }
                        val plotW = size.width - axisW.toPx()
                        val vis = curVisible.coerceIn(1, b.size)
                        val pan = curPan.coerceIn(0, max(0, b.size - vis))
                        val startIdx = b.size - vis - pan
                        val barW = plotW / vis
                        val idx = startIdx + (offset.x / barW).toInt()
                        val valid = if (idx in b.indices) idx else null
                        onCrosshair(valid)
                        onTap(valid)
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress { change, _ ->
                    val b = bars
                    if (b.isEmpty()) return@detectDragGesturesAfterLongPress
                    val plotW = size.width - axisW.toPx()
                    val vis = curVisible.coerceIn(1, b.size)
                    val pan = curPan.coerceIn(0, max(0, b.size - vis))
                    val startIdx = b.size - vis - pan
                    val barW = plotW / vis
                    val idx = startIdx + (change.position.x / barW).toInt()
                    val valid = if (idx in b.indices) idx else null
                    onCrosshair(valid)
                    onTap(valid)
                }
            }
    ) {
        val bList = bars
        if (bList.isEmpty()) return@Canvas
        val plotW = size.width - axisW.toPx()
        val plotH = size.height * 0.86f
        val total = bList.size
        val vis = visibleCount.coerceIn(min(20, total), total)
        val pan = panOffset.coerceIn(0, max(0, total - vis))
        val startIdx = (total - vis - pan).coerceIn(0, max(0, total - 1))
        val endIdx = min(total, startIdx + vis)
        if (startIdx >= endIdx) return@Canvas
        val view = bList.subList(startIdx, endIdx)
        val offsetBars = startIdx

        val axisTextPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#7C8AA0")
            textSize = textSizePx
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.LEFT
        }
        val lastPricePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#062018")
            textSize = textSizePx
            isAntiAlias = true
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.LEFT
        }
        val whiteLabelPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = labelSizePx
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
        val tagPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = labelSizePx
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.LEFT
            isFakeBoldText = true
        }

        var lo = Double.MAX_VALUE
        var hi = -Double.MAX_VALUE
        if (view.isNotEmpty()) {
            lo = min(lo, view.minOf { it.low })
            hi = max(hi, view.maxOf { it.high })
        }
        bList.lastOrNull()?.let {
            if (it.low.isFinite()) lo = min(lo, it.low)
            if (it.high.isFinite()) hi = max(hi, it.high)
        }

        result?.let { r ->
            if (showLinReg && r.linregCandles.isNotEmpty()) {
                val lcEnd = min(endIdx, r.linregCandles.size)
                if (startIdx < lcEnd) {
                    r.linregCandles.subList(startIdx, lcEnd).forEach { lc ->
                        lc?.let { lo = min(lo, it.low); hi = max(hi, it.high) }
                    }
                }
                val slEnd = min(endIdx, r.signalLine.size)
                for (i in startIdx until slEnd) {
                    val v = r.signalLine[i]
                    if (v.isFinite()) { lo = min(lo, v); hi = max(hi, v) }
                }
            }
            if (showBollinger) {
                val bbEnd = min(endIdx, r.bbUpper.size)
                for (i in startIdx until bbEnd) {
                    if (r.bbUpper[i].isFinite()) hi = max(hi, r.bbUpper[i])
                    if (r.bbLower[i].isFinite()) lo = min(lo, r.bbLower[i])
                }
            }
            if (showTrails) {
                val bEnd = min(endIdx, r.buyTrail.size)
                val sEnd = min(endIdx, r.sellTrail.size)
                for (i in startIdx until bEnd) if (r.buyTrail[i].isFinite()) { lo = min(lo, r.buyTrail[i]); hi = max(hi, r.buyTrail[i]) }
                for (i in startIdx until sEnd) if (r.sellTrail[i].isFinite()) { lo = min(lo, r.sellTrail[i]); hi = max(hi, r.sellTrail[i]) }
            }
            if (showSR) r.srLevels.forEach { (_, p) ->
                if (p.isFinite() && p > lo * 0.6 && p < hi * 1.4) { lo = min(lo, p); hi = max(hi, p) }
            }
            if (showZones) {
                (r.zonesUpper + r.zonesLower).forEach { (_, a, b) ->
                    if (a.isFinite() && b.isFinite()) {
                        lo = min(lo, min(a, b))
                        hi = max(hi, max(a, b))
                    }
                }
            }
            if (showVolumeProfile && r.volumeProfile.poc.isFinite()) {
                lo = min(lo, r.volumeProfile.valLow)
                hi = max(hi, r.volumeProfile.vah)
            }
        }
        if (!lo.isFinite() || !hi.isFinite() || hi <= lo) {
            lo = view.minOfOrNull { it.low } ?: 0.0
            hi = view.maxOfOrNull { it.high } ?: 1.0
        }
        val pad = (hi - lo) * 0.07
        val baseLo = lo - pad
        val baseHi = hi + pad
        val baseRange = max(baseHi - baseLo, 1e-10)
        val center = (baseLo + baseHi) / 2.0 + priceShift * baseRange
        val half = (baseRange / 2.0) / priceScale.coerceIn(0.25f, 5f)
        val viewLo = center - half
        val viewHi = center + half
        val range = max(viewHi - viewLo, 1e-10)

        fun yOf(p: Double): Float = (plotH - ((p - viewLo) / range * plotH)).toFloat()
        val barW = plotW / max(view.size, 1)
        val bodyW = (barW * 0.62f).coerceAtLeast(1f)
        fun xOf(i: Int): Float = ((i - offsetBars) + 0.5f) * barW

        val axisTicks = 6
        val gridColor = Color(0xFF1E2A3C)
        for (t in 0..axisTicks) {
            val price = viewLo + range * t / axisTicks
            val y = yOf(price)
            drawLine(gridColor, Offset(0f, y), Offset(plotW, y), 1f)
            drawIntoCanvas {
                it.nativeCanvas.drawText(
                    Formats.price(price, digits),
                    plotW + 6.dp.toPx(),
                    y + 3.dp.toPx(),
                    axisTextPaint
                )
            }
        }

        result?.let { r ->
            if (showVolumeProfile && r.volumeProfile.buckets.isNotEmpty()) {
                val maxVol = r.volumeProfile.buckets.maxOfOrNull { it.second } ?: 1.0
                val vpWidth = plotW * 0.16f
                r.volumeProfile.buckets.forEach { (price, vol) ->
                    val y = yOf(price)
                    val w = ((vol / max(1e-10, maxVol)) * vpWidth).toFloat()
                    val isPoc = kotlin.math.abs(price - r.volumeProfile.poc) < (range * 0.015)
                    drawRect(
                        color = if (isPoc) Color(0x55FFC857) else Color(0x334C8DFF),
                        topLeft = Offset(plotW - w, y - 2.dp.toPx()),
                        size = Size(w, 3.dp.toPx())
                    )
                }
                listOf(
                    Triple(r.volumeProfile.vah, "VAH", Amber),
                    Triple(r.volumeProfile.poc, "POC", Cyan),
                    Triple(r.volumeProfile.valLow, "VAL", Violet)
                ).forEach { (lvl, name, col) ->
                    if (lvl.isFinite() && lvl > viewLo && lvl < viewHi) {
                        val y = yOf(lvl)
                        drawLine(col.copy(alpha = 0.7f), Offset(0f, y), Offset(plotW, y), 1.2f)
                        drawIntoCanvas {
                            it.nativeCanvas.drawText("$name ${Formats.price(lvl, digits)}", 4.dp.toPx(), y - 2.dp.toPx(), axisTextPaint)
                        }
                    }
                }
            }

            if (showBollinger && r.bbUpper.isNotEmpty()) {
                fun drawCurve(arr: DoubleArray, col: Color) {
                    val p = Path()
                    var started = false
                    val limit = min(endIdx, arr.size)
                    for (i in startIdx until limit) {
                        val v = arr[i]
                        if (!v.isFinite()) { started = false; continue }
                        val x = xOf(i)
                        val y = yOf(v)
                        if (!started) { p.moveTo(x, y); started = true } else p.lineTo(x, y)
                    }
                    drawPath(p, col, style = Stroke(1.4f))
                }
                drawCurve(r.bbUpper, Color(0x88A78BFA))
                drawCurve(r.bbMid, Color(0x667C8AA0))
                drawCurve(r.bbLower, Color(0x88A78BFA))
            }

            if (showZones) {
                fun drawZone(z: Triple<Int, Double, Double>, col: Color) {
                    if (z.first >= total) return
                    val x1 = if (z.first < offsetBars) 0f else xOf(z.first) - barW / 2
                    if (z.second.isFinite())
                        drawLine(col, Offset(x1, yOf(z.second)), Offset(plotW, yOf(z.second)), 7.dp.toPx())
                    if (z.third.isFinite())
                        drawLine(col, Offset(x1, yOf(z.third)), Offset(plotW, yOf(z.third)), 7.dp.toPx())
                }
                r.zonesUpper.forEach { drawZone(it, Color(0x44FF5C5C)) }
                r.zonesLower.forEach { drawZone(it, Color(0x442EE59D)) }
            }

            if (showSR) {
                val lastClose = bList.last().close
                r.srLevels.forEach { (label, p) ->
                    if (p.isFinite() && p > viewLo && p < viewHi) {
                        val y = yOf(p)
                        val isRes = p >= lastClose
                        val col = if (!isRes) Color(0xCC2EE59D) else Color(0xCCFF5C5C)
                        drawLine(col, Offset(0f, y), Offset(plotW, y), 1.4f)
                        drawRoundRect(
                            color = col,
                            topLeft = Offset(plotW + 2.dp.toPx(), y - 6.dp.toPx()),
                            size = Size(axisW.toPx() - 4.dp.toPx(), 12.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                        drawIntoCanvas {
                            it.nativeCanvas.drawText(
                                "$label ${Formats.price(p, digits)}",
                                plotW + 4.dp.toPx(),
                                y + 3.dp.toPx(),
                                tagPaint
                            )
                        }
                    }
                }
            }
        }

        if (!hideMainCandles) {
            view.forEachIndexed { vi, c ->
                val x = (vi + 0.5f) * barW
                val up = c.close >= c.open
                val col = if (up) Green else Red
                drawLine(col, Offset(x, yOf(c.high)), Offset(x, yOf(c.low)), 1.8f)
                val top = yOf(max(c.open, c.close))
                val bot = yOf(min(c.open, c.close))
                drawRect(col, Offset(x - bodyW / 2, top), Size(bodyW, max(bot - top, 1f)))
            }
        }

        result?.let { r ->
            if (showLinReg) {
                view.forEachIndexed { vi, _ ->
                    val i = vi + offsetBars
                    val lc = r.linregCandles.getOrNull(i)
                    if (lc != null) {
                        val x = (vi + 0.5f) * barW
                        val pos = r.positionState.getOrElse(i) { 0 }
                        val dirUp = lc.close >= lc.open
                        val col = when {
                            pos == 1 -> Green
                            pos == -1 -> Red
                            dirUp -> Green
                            else -> Red
                        }
                        val alpha = if (hideMainCandles) 1f else 0.65f
                        val cCol = col.copy(alpha = alpha)
                        drawLine(cCol, Offset(x, yOf(lc.high)), Offset(x, yOf(lc.low)), if (hideMainCandles) 2f else 1.4f)
                        val top = yOf(max(lc.open, lc.close))
                        val bot = yOf(min(lc.open, lc.close))
                        drawRect(cCol, Offset(x - bodyW / 2, top), Size(bodyW, max(bot - top, 1f)))
                    }
                }
            }

            fun pathOf(arr: DoubleArray, col: Color, width: Float) {
                val p = Path()
                var started = false
                val limit = min(offsetBars + view.size, arr.size)
                for (i in offsetBars until limit) {
                    val v = arr[i]
                    if (!v.isFinite()) { started = false; continue }
                    val x = xOf(i)
                    val y = yOf(v)
                    if (!started) { p.moveTo(x, y); started = true } else p.lineTo(x, y)
                }
                drawPath(p, col, style = Stroke(width))
            }
            if (showLinReg) pathOf(r.signalLine, Blue, 2.2f)
            if (showTrails) {
                pathOf(r.buyTrail, Color(0xCC2EE59D), 1.5f)
                pathOf(r.sellTrail, Color(0xCCFF5C5C), 1.5f)
            }

            if (showMarkers) {
                fun drawBadge(index: Int, text: String, bg: Color, above: Boolean) {
                    if (index !in offsetBars until (offsetBars + view.size) || index !in bList.indices) return
                    val x = xOf(index)
                    val baseY = if (above) yOf(bList[index].high) - 22.dp.toPx() else yOf(bList[index].low) + 12.dp.toPx()
                    val boxW = 34.dp.toPx()
                    val boxH = 12.dp.toPx()
                    drawRoundRect(
                        color = bg,
                        topLeft = Offset(x - boxW / 2, baseY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    drawIntoCanvas { it.nativeCanvas.drawText(text, x, baseY + 9.dp.toPx(), whiteLabelPaint) }
                }
                r.buyMarkers.forEach { drawBadge(it, "Buy", Color(0xDD16A34A), above = false) }
                r.sellMarkers.forEach { drawBadge(it, "Sell", Color(0xDDB91C1C), above = true) }

                if (showDivergence) {
                    r.divergences.forEach { d ->
                        drawBadge(
                            d.index, if (d.bullish) "Bull Div" else "Bear Div",
                            if (d.bullish) Color(0xCC0EA5E9) else Color(0xCCC026D3),
                            above = !d.bullish
                        )
                    }
                }
            }
        }

        val crossIdx = curCross
        if (crossIdx != null && crossIdx in bList.indices) {
            val cx = if (crossIdx in offsetBars until (offsetBars + view.size)) xOf(crossIdx)
            else plotW / 2f
            val cyPrice = bList[crossIdx].close
            val cy = yOf(cyPrice).coerceIn(0f, plotH)
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            drawLine(Color(0x99E8EEF7), Offset(cx, 0f), Offset(cx, plotH), 1f, pathEffect = dash)
            drawLine(Color(0x99E8EEF7), Offset(0f, cy), Offset(plotW, cy), 1f, pathEffect = dash)

            drawRoundRect(
                color = Color(0xFF2563EB),
                topLeft = Offset(plotW + 2.dp.toPx(), cy - 7.dp.toPx()),
                size = Size(axisW.toPx() - 4.dp.toPx(), 14.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            drawIntoCanvas {
                it.nativeCanvas.drawText(
                    Formats.price(cyPrice, digits),
                    plotW + 4.dp.toPx(),
                    cy + 3.dp.toPx(),
                    tagPaint
                )
            }
        }

        val last = bList.last()
        val lastY = yOf(last.close)
        val lastUp = last.close >= last.open
        val lastCol = if (lastUp) Green else Red
        drawLine(lastCol, Offset(0f, lastY), Offset(plotW, lastY), 1.2f)
        drawRoundRect(
            color = lastCol,
            topLeft = Offset(plotW + 2.dp.toPx(), lastY.coerceIn(8f, plotH - 8f) - 7.dp.toPx()),
            size = Size(axisW.toPx() - 4.dp.toPx(), 14.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
        drawIntoCanvas {
            it.nativeCanvas.drawText(
                Formats.price(last.close, digits),
                plotW + 4.dp.toPx(),
                lastY.coerceIn(10f, max(plotH, 12f)) + 3.dp.toPx(),
                lastPricePaint
            )
        }

        val vols = view.map { it.volume }
        val vMax = max(vols.maxOrNull() ?: 1e-10, 1e-10)
        view.forEachIndexed { vi, c ->
            val h = (c.volume / vMax * (size.height - plotH) * 0.85f).toFloat()
            drawRect(
                if (c.close >= c.open) Color(0x332EE59D) else Color(0x33FF5C5C),
                Offset((vi + 0.15f) * barW, size.height - h),
                Size(bodyW, h)
            )
        }
    }
}
