package com.alisadeghi.tradingpro

import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class IndicatorSettings(
    val showTrailBuy: Boolean = false,
    val showTrailSell: Boolean = false,
    val aBuy: Double = 2.0,
    val cBuy: Int = 1,
    val aSell: Double = 2.0,
    val cSell: Int = 1,
    val linReg: Boolean = true,
    val linregLength: Int = 11,
    val signalLength: Int = 7,
    val smaSignal: Boolean = true,
    val showZones: Boolean = true,
    val longevityLength: Int = 5,
    val showSR: Boolean = true,
    val showDashboard: Boolean = true,
    val showBollinger: Boolean = true,
    val showVolumeProfile: Boolean = true,
    val showDivergence: Boolean = true,
    val showBacktest: Boolean = true,
    val macdFast: Int = 12,
    val macdSlow: Int = 26,
    val macdSignal: Int = 9,
    val stochLength: Int = 14,
    val stochK: Int = 3,
    val stochD: Int = 3,
    val rsiLength: Int = 14,
    val volMaLen: Int = 20,
    val hideMainCandles: Boolean = false
) {
    fun toJson(): String = JSONObject().apply {
        put("showTrailBuy", showTrailBuy)
        put("showTrailSell", showTrailSell)
        put("aBuy", aBuy)
        put("cBuy", cBuy)
        put("aSell", aSell)
        put("cSell", cSell)
        put("linReg", linReg)
        put("linregLength", linregLength)
        put("signalLength", signalLength)
        put("smaSignal", smaSignal)
        put("showZones", showZones)
        put("longevityLength", longevityLength)
        put("showSR", showSR)
        put("showDashboard", showDashboard)
        put("showBollinger", showBollinger)
        put("showVolumeProfile", showVolumeProfile)
        put("showDivergence", showDivergence)
        put("showBacktest", showBacktest)
        put("macdFast", macdFast)
        put("macdSlow", macdSlow)
        put("macdSignal", macdSignal)
        put("stochLength", stochLength)
        put("stochK", stochK)
        put("stochD", stochD)
        put("rsiLength", rsiLength)
        put("volMaLen", volMaLen)
        put("hideMainCandles", hideMainCandles)
    }.toString()

    companion object {
        fun fromJson(s: String): IndicatorSettings {
            if (s.isBlank()) return IndicatorSettings()
            return runCatching {
                val o = JSONObject(s)
                IndicatorSettings(
                    showTrailBuy = o.optBoolean("showTrailBuy", false),
                    showTrailSell = o.optBoolean("showTrailSell", false),
                    aBuy = o.optDouble("aBuy", 2.0),
                    cBuy = o.optInt("cBuy", 1),
                    aSell = o.optDouble("aSell", 2.0),
                    cSell = o.optInt("cSell", 1),
                    linReg = o.optBoolean("linReg", true),
                    linregLength = o.optInt("linregLength", 11),
                    signalLength = o.optInt("signalLength", 7),
                    smaSignal = o.optBoolean("smaSignal", true),
                    showZones = o.optBoolean("showZones", true),
                    longevityLength = o.optInt("longevityLength", 5),
                    showSR = o.optBoolean("showSR", true),
                    showDashboard = o.optBoolean("showDashboard", true),
                    showBollinger = o.optBoolean("showBollinger", true),
                    showVolumeProfile = o.optBoolean("showVolumeProfile", true),
                    showDivergence = o.optBoolean("showDivergence", true),
                    showBacktest = o.optBoolean("showBacktest", true),
                    macdFast = o.optInt("macdFast", 12),
                    macdSlow = o.optInt("macdSlow", 26),
                    macdSignal = o.optInt("macdSignal", 9),
                    stochLength = o.optInt("stochLength", 14),
                    stochK = o.optInt("stochK", 3),
                    stochD = o.optInt("stochD", 3),
                    rsiLength = o.optInt("rsiLength", 14),
                    volMaLen = o.optInt("volMaLen", 20),
                    hideMainCandles = o.optBoolean("hideMainCandles", false)
                )
            }.getOrDefault(IndicatorSettings())
        }
    }
}

data class IndicatorResult(
    val candles: List<MarketCandle>,
    val linregCandles: List<MarketCandle?>,
    val signalLine: DoubleArray,
    val bbUpper: DoubleArray,
    val bbLower: DoubleArray,
    val bbMid: DoubleArray,
    val bbSqueeze: Boolean,
    val buyTrail: DoubleArray,
    val sellTrail: DoubleArray,
    val buyMarkers: List<Int>,
    val sellMarkers: List<Int>,
    val zonesUpper: List<Triple<Int, Double, Double>>,
    val zonesLower: List<Triple<Int, Double, Double>>,
    val srLevels: List<Pair<String, Double>>,
    val divergences: List<DivergenceEvent>,
    val volumeProfile: VolumeProfileData,
    val backtest: BacktestResult,
    val riskPlan: RiskPlan,
    val position: Int,
    val positionState: IntArray,
    val linregSlope: Double,
    val linregR2: Double,
    val adxVal: Double,
    val plusDi: Double,
    val minusDi: Double,
    val dashboard: String,
    val buyConfirmed: BooleanArray,
    val sellConfirmed: BooleanArray,
    val trendMatrix: String,
    val pricePositionBlock: String,
    val tradeProgressBlock: String,
    val volatilityPct: Double,
    val volumeStr: String,
    val vwapVsPrice: String,
    val macdBiasStr: String,
    val stochBiasStr: String,
    val rsiStr: String,
    val atrStateStr: String,
    val atrTrailStr: String,
    val panelText: String,
    val tradePlanText: String,
    val indicatorText: String,
    val backtestText: String
) {
    fun isBuyOnLastBar(): Boolean = buyConfirmed.lastOrNull() == true
    fun isSellOnLastBar(): Boolean = sellConfirmed.lastOrNull() == true
}

object IndicatorEngine {

    private const val NA = Double.NaN

    fun guessDigits(price: Double): Int = when {
        price >= 1000 -> 2
        price >= 100 -> 3
        price >= 10 -> 4
        price >= 1 -> 5
        else -> 6
    }

    private fun fin(v: Double): Boolean = v.isFinite()

    private fun trueRange(high: DoubleArray, low: DoubleArray, close: DoubleArray): DoubleArray {
        val n = high.size
        val tr = DoubleArray(n) { NA }
        for (i in 0 until n) {
            tr[i] = if (i == 0) high[i] - low[i] else max(
                high[i] - low[i],
                max(abs(high[i] - close[i - 1]), abs(low[i] - close[i - 1]))
            )
        }
        return tr
    }

    private fun pineRma(src: DoubleArray, len: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { NA }
        if (len <= 0 || n == 0) return out
        if (len == 1) return src.copyOf()
        var sum = 0.0
        var valid = 0
        for (i in 0 until min(len, n)) {
            if (fin(src[i])) { sum += src[i]; valid++ }
        }
        if (n >= len && valid == len) out[len - 1] = sum / len
        val alpha = 1.0 / len
        for (i in len until n) {
            if (fin(src[i]) && fin(out[i - 1])) {
                out[i] = alpha * src[i] + (1.0 - alpha) * out[i - 1]
            }
        }
        return out
    }

    private fun pineAtr(high: DoubleArray, low: DoubleArray, close: DoubleArray, len: Int): DoubleArray {
        if (len <= 0) return DoubleArray(high.size) { NA }
        return pineRma(trueRange(high, low, close), len)
    }

    private fun pineSma(src: DoubleArray, len: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { NA }
        if (len <= 0 || n == 0) return out
        var sum = 0.0
        var bad = 0
        for (i in 0 until n) {
            if (fin(src[i])) sum += src[i] else bad++
            if (i >= len) {
                if (fin(src[i - len])) sum -= src[i - len] else bad--
            }
            if (i >= len - 1 && bad == 0) out[i] = sum / len
        }
        return out
    }

    private fun pineEma(src: DoubleArray, len: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { NA }
        if (len <= 0 || n == 0) return out
        if (len == 1) return src.copyOf()
        val first = src.indexOfFirst { fin(it) }
        if (first < 0) return out
        val seedEnd = first + len - 1
        if (seedEnd >= n) return out
        var sum = 0.0
        for (i in first..seedEnd) {
            if (!fin(src[i])) return out
            sum += src[i]
        }
        var prev = sum / len
        out[seedEnd] = prev
        val alpha = 2.0 / (len + 1.0)
        for (i in (seedEnd + 1) until n) {
            if (!fin(src[i])) continue
            prev = alpha * src[i] + (1.0 - alpha) * prev
            out[i] = prev
        }
        return out
    }

    private fun pineHighest(src: DoubleArray, len: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { NA }
        if (len <= 0) return out
        for (i in 0 until n) {
            var m = -Double.MAX_VALUE
            var any = false
            val from = max(0, i - len + 1)
            for (j in from..i) {
                if (fin(src[j])) { if (src[j] > m) m = src[j]; any = true }
            }
            if (any) out[i] = m
        }
        return out
    }

    private fun pineLowest(src: DoubleArray, len: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { NA }
        if (len <= 0) return out
        for (i in 0 until n) {
            var m = Double.MAX_VALUE
            var any = false
            val from = max(0, i - len + 1)
            for (j in from..i) {
                if (fin(src[j])) { if (src[j] < m) m = src[j]; any = true }
            }
            if (any) out[i] = m
        }
        return out
    }

    private fun pineStdev(src: DoubleArray, len: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { NA }
        if (len <= 0) return out
        for (i in (len - 1) until n) {
            var sum = 0.0
            var ok = true
            for (j in (i - len + 1)..i) {
                if (!fin(src[j])) { ok = false; break }
                sum += src[j]
            }
            if (!ok) continue
            val mean = sum / len
            var sq = 0.0
            for (j in (i - len + 1)..i) {
                val d = src[j] - mean
                sq += d * d
            }
            out[i] = sqrt(sq / len)
        }
        return out
    }

    private fun pineLinregAndFit(src: DoubleArray, len: Int): Pair<DoubleArray, Pair<Double, Double>> {
        val n = src.size
        val out = DoubleArray(n) { NA }
        if (len <= 1 || n < len) return out to (NA to NA)
        val meanX = (len - 1) / 2.0
        var sumXX = 0.0
        for (x in 0 until len) {
            val dx = x - meanX
            sumXX += dx * dx
        }
        var lastSlope = NA
        var lastR2 = NA
        for (i in (len - 1) until n) {
            var sumY = 0.0
            var ok = true
            for (x in 0 until len) {
                val y = src[i - len + 1 + x]
                if (!fin(y)) { ok = false; break }
                sumY += y
            }
            if (!ok) continue
            val meanY = sumY / len
            var sumXY = 0.0
            var sumYY = 0.0
            for (x in 0 until len) {
                val y = src[i - len + 1 + x]
                sumXY += (x - meanX) * (y - meanY)
                sumYY += (y - meanY) * (y - meanY)
            }
            val slope = if (sumXX == 0.0) 0.0 else sumXY / sumXX
            val intercept = meanY - slope * meanX
            out[i] = intercept + slope * (len - 1)
            lastSlope = slope
            lastR2 = if (sumYY == 0.0) 1.0 else ((sumXY * sumXY) / (sumXX * sumYY)).coerceIn(0.0, 1.0)
        }
        return out to (lastSlope to lastR2)
    }

    private fun pineRsi(closes: DoubleArray, len: Int): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { NA }
        if (len <= 0 || n <= len) return out
        var gain = 0.0
        var loss = 0.0
        for (i in 1..len) {
            val d = closes[i] - closes[i - 1]
            if (d >= 0) gain += d else loss -= d
        }
        var avgGain = gain / len
        var avgLoss = loss / len
        out[len] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in (len + 1) until n) {
            val d = closes[i] - closes[i - 1]
            val g = if (d > 0) d else 0.0
            val l = if (d < 0) -d else 0.0
            avgGain = (avgGain * (len - 1) + g) / len
            avgLoss = (avgLoss * (len - 1) + l) / len
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }

    private fun pineStochRaw(high: DoubleArray, low: DoubleArray, close: DoubleArray, len: Int): DoubleArray {
        val n = close.size
        val out = DoubleArray(n) { NA }
        for (i in (len - 1) until n) {
            var hh = -Double.MAX_VALUE
            var ll = Double.MAX_VALUE
            var ok = true
            for (j in (i - len + 1)..i) {
                if (!fin(high[j]) || !fin(low[j])) { ok = false; break }
                if (high[j] > hh) hh = high[j]
                if (low[j] < ll) ll = low[j]
            }
            if (!ok) continue
            val denom = hh - ll
            out[i] = if (abs(denom) < 1e-12) 0.0 else 100.0 * (close[i] - ll) / denom
        }
        return out
    }

    private fun pineVwap(closes: DoubleArray, volumes: DoubleArray, times: LongArray): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { NA }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        var curDay = -1
        var sumPV = 0.0
        var sumV = 0.0
        for (i in 0 until n) {
            cal.timeInMillis = times[i]
            val day = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            if (day != curDay) {
                curDay = day
                sumPV = 0.0
                sumV = 0.0
            }
            val v = if (fin(volumes[i]) && volumes[i] > 0.0) volumes[i] else 1.0
            sumPV += closes[i] * v
            sumV += v
            out[i] = if (sumV > 0.0) sumPV / sumV else closes[i]
        }
        return out
    }

    private fun computeAdx(
        high: DoubleArray,
        low: DoubleArray,
        close: DoubleArray,
        len: Int
    ): Triple<Double, Double, Double> {
        val n = close.size
        if (n <= len + 2) return Triple(NA, NA, NA)
        val tr = trueRange(high, low, close)
        val plusDm = DoubleArray(n)
        val minusDm = DoubleArray(n)
        for (i in 1 until n) {
            val upMove = high[i] - high[i - 1]
            val downMove = low[i - 1] - low[i]
            plusDm[i] = if (upMove > downMove && upMove > 0.0) upMove else 0.0
            minusDm[i] = if (downMove > upMove && downMove > 0.0) downMove else 0.0
        }
        val atrS = pineRma(tr, len)
        val plusS = pineRma(plusDm, len)
        val minusS = pineRma(minusDm, len)
        val plusDi = DoubleArray(n) { NA }
        val minusDi = DoubleArray(n) { NA }
        val dx = DoubleArray(n) { NA }
        for (i in 0 until n) {
            if (fin(atrS[i]) && atrS[i] > 1e-12 && fin(plusS[i]) && fin(minusS[i])) {
                plusDi[i] = 100.0 * plusS[i] / atrS[i]
                minusDi[i] = 100.0 * minusS[i] / atrS[i]
                val sum = plusDi[i] + minusDi[i]
                dx[i] = if (sum > 1e-12) 100.0 * abs(plusDi[i] - minusDi[i]) / sum else 0.0
            }
        }
        val adx = pineRma(dx, len)
        return Triple(
            adx.lastOrNull() ?: NA,
            plusDi.lastOrNull() ?: NA,
            minusDi.lastOrNull() ?: NA
        )
    }

    private fun detectDivergences(
        highs: DoubleArray,
        lows: DoubleArray,
        rsi: DoubleArray
    ): List<DivergenceEvent> {
        val n = highs.size
        if (n < 30) return emptyList()
        val res = mutableListOf<DivergenceEvent>()
        val swingL = 3
        val start = max(swingL, n - 80)
        val lowIdx = mutableListOf<Int>()
        val highIdx = mutableListOf<Int>()
        for (i in start until n - swingL) {
            var isLow = true
            var isHigh = true
            for (k in (i - swingL)..(i + swingL)) {
                if (k == i) continue
                if (lows[k] <= lows[i]) isLow = false
                if (highs[k] >= highs[i]) isHigh = false
            }
            if (isLow && fin(rsi[i])) lowIdx.add(i)
            if (isHigh && fin(rsi[i])) highIdx.add(i)
        }
        if (lowIdx.size >= 2) {
            val a = lowIdx[lowIdx.size - 2]
            val b = lowIdx[lowIdx.size - 1]
            if (lows[b] < lows[a] && rsi[b] > rsi[a] + 1.0) {
                res.add(DivergenceEvent(b, true, "Bull Div"))
            }
        }
        if (highIdx.size >= 2) {
            val a = highIdx[highIdx.size - 2]
            val b = highIdx[highIdx.size - 1]
            if (highs[b] > highs[a] && rsi[b] < rsi[a] - 1.0) {
                res.add(DivergenceEvent(b, false, "Bear Div"))
            }
        }
        return res
    }

    private fun computeVolumeProfile(
        highs: DoubleArray,
        lows: DoubleArray,
        closes: DoubleArray,
        vols: DoubleArray,
        lookback: Int = 100
    ): VolumeProfileData {
        val n = closes.size
        if (n == 0) return VolumeProfileData(NA, NA, NA, emptyList())
        val from = max(0, n - lookback)
        var hh = -Double.MAX_VALUE
        var ll = Double.MAX_VALUE
        for (i in from until n) {
            if (highs[i] > hh) hh = highs[i]
            if (lows[i] < ll) ll = lows[i]
        }
        if (hh <= ll || !fin(hh) || !fin(ll)) return VolumeProfileData(NA, NA, NA, emptyList())
        val bucketsCount = 24
        val step = (hh - ll) / bucketsCount
        val bucketVol = DoubleArray(bucketsCount)
        for (i in from until n) {
            val tp = (highs[i] + lows[i] + closes[i]) / 3.0
            val idx = ((tp - ll) / step).toInt().coerceIn(0, bucketsCount - 1)
            val v = if (fin(vols[i]) && vols[i] > 0.0) vols[i] else 1.0
            bucketVol[idx] += v
        }
        var pocIdx = 0
        for (i in 1 until bucketsCount) if (bucketVol[i] > bucketVol[pocIdx]) pocIdx = i
        val totalVol = bucketVol.sum()
        var accVol = bucketVol[pocIdx]
        var loIdx = pocIdx
        var hiIdx = pocIdx
        while (accVol < totalVol * 0.70 && (loIdx > 0 || hiIdx < bucketsCount - 1)) {
            val nextUp = if (hiIdx < bucketsCount - 1) bucketVol[hiIdx + 1] else -1.0
            val nextDown = if (loIdx > 0) bucketVol[loIdx - 1] else -1.0
            if (nextUp >= nextDown && nextUp >= 0.0) {
                hiIdx++
                accVol += nextUp
            } else if (nextDown >= 0.0) {
                loIdx--
                accVol += nextDown
            } else break
        }
        val poc = ll + (pocIdx + 0.5) * step
        val vah = ll + (hiIdx + 1) * step
        val valLow = ll + loIdx * step
        val buckets = (0 until bucketsCount).map { idx ->
            val price = ll + (idx + 0.5) * step
            price to bucketVol[idx]
        }
        return VolumeProfileData(poc, vah, valLow, buckets)
    }

    private fun runBacktest(
        closes: DoubleArray,
        buyConfirmed: BooleanArray,
        sellConfirmed: BooleanArray
    ): BacktestResult {
        val n = closes.size
        var trades = 0
        var wins = 0
        var losses = 0
        var grossWin = 0.0
        var grossLoss = 0.0
        var netR = 0.0
        var i = 0
        while (i < n - 1) {
            val isBuy = buyConfirmed[i]
            val isSell = sellConfirmed[i]
            if (isBuy || isSell) {
                val entry = closes[i]
                val dir = if (isBuy) 1.0 else -1.0
                var exitIdx = min(n - 1, i + 20)
                for (j in (i + 1) until min(n, i + 40)) {
                    if ((isBuy && sellConfirmed[j]) || (isSell && buyConfirmed[j])) {
                        exitIdx = j
                        break
                    }
                }
                val pnl = (closes[exitIdx] - entry) * dir
                trades++
                if (pnl > 0.0) {
                    wins++
                    grossWin += pnl
                } else if (pnl < 0.0) {
                    losses++
                    grossLoss += abs(pnl)
                }
                netR += if (pnl >= 0) 1.0 else -1.0
                i = exitIdx + 1
            } else {
                i++
            }
        }
        val winRate = if (trades > 0) 100.0 * wins / trades else 0.0
        val pf = if (grossLoss > 1e-10) grossWin / grossLoss else if (grossWin > 0) 99.0 else 0.0
        return BacktestResult(trades, wins, losses, winRate, pf, netR)
    }

    private fun buildRiskPlan(
        position: Int,
        lastClose: Double,
        atrNow: Double,
        buyTrailLast: Double,
        sellTrailLast: Double,
        balance: Double,
        riskPct: Double
    ): RiskPlan {
        val atrSafe = if (fin(atrNow) && atrNow > 1e-10) atrNow else abs(lastClose) * 0.005
        val dir = when {
            position == 1 -> 1
            position == -1 -> -1
            else -> if (fin(buyTrailLast) && lastClose > buyTrailLast) 1 else -1
        }
        val entry = lastClose
        val stopLoss = if (dir == 1) {
            val base = if (fin(buyTrailLast) && buyTrailLast < entry) buyTrailLast else entry - atrSafe * 1.8
            min(base, entry - atrSafe * 0.8)
        } else {
            val base = if (fin(sellTrailLast) && sellTrailLast > entry) sellTrailLast else entry + atrSafe * 1.8
            max(base, entry + atrSafe * 0.8)
        }
        val riskDist = max(abs(entry - stopLoss), 1e-10)
        val tp1 = if (dir == 1) entry + riskDist * 1.5 else entry - riskDist * 1.5
        val tp2 = if (dir == 1) entry + riskDist * 2.5 else entry - riskDist * 2.5
        val tp3 = if (dir == 1) entry + riskDist * 4.0 else entry - riskDist * 4.0
        val rr = 2.5
        val riskAmount = balance * (riskPct / 100.0)
        val units = if (riskDist > 1e-10) riskAmount / riskDist else 0.0
        val notional = units * entry
        return RiskPlan(
            side = if (dir == 1) "LONG" else "SHORT",
            entry = entry,
            stopLoss = stopLoss,
            tp1 = tp1,
            tp2 = tp2,
            tp3 = tp3,
            riskReward = rr,
            positionUnits = units,
            positionNotional = notional
        )
    }

    fun trendOfCloses(closes: DoubleArray): String {
        if (closes.size < 30) return "FLAT"
        val e20 = pineEma(closes, 20).lastOrNull() ?: NA
        val e50 = pineEma(closes, 50).lastOrNull() ?: NA
        val c = closes.last()
        return if (fin(e20) && fin(e50)) {
            if (c > e20 && e20 > e50) "BULL"
            else if (c < e20 && e20 < e50) "BEAR"
            else "FLAT"
        } else "FLAT"
    }

    fun compute(
        candles: List<MarketCandle>,
        settings: IndicatorSettings,
        dailyCandles: List<MarketCandle> = emptyList(),
        trendMap: Map<String, String> = emptyMap(),
        digits: Int = 2,
        accountBalance: Double = 1000.0,
        riskPercent: Double = 1.0
    ): IndicatorResult {
        val n = candles.size
        val opens = DoubleArray(n) { candles[it].open }
        val highs = DoubleArray(n) { candles[it].high }
        val lows = DoubleArray(n) { candles[it].low }
        val closes = DoubleArray(n) { candles[it].close }
        val vols = DoubleArray(n) { candles[it].volume }
        val times = LongArray(n) { candles[it].time }

        val buyEnabled = settings.cBuy > 0 && settings.aBuy > 0.0
        val sellEnabled = settings.cSell > 0 && settings.aSell > 0.0

        val atrBuy = if (buyEnabled) pineAtr(highs, lows, closes, settings.cBuy) else DoubleArray(n) { NA }
        val atrSell = if (sellEnabled) pineAtr(highs, lows, closes, settings.cSell) else DoubleArray(n) { NA }

        val trailBuy = DoubleArray(n) { NA }
        val trailSell = DoubleArray(n) { NA }

        var prevBuy = NA
        var prevSell = NA
        for (i in 0 until n) {
            val src = closes[i]
            val srcPrev = if (i > 0) closes[i - 1] else NA

            if (buyEnabled && fin(atrBuy[i])) {
                val nLoss = settings.aBuy * atrBuy[i]
                val tr = if (!fin(prevBuy)) {
                    src - nLoss
                } else {
                    when {
                        src > prevBuy && fin(srcPrev) && srcPrev > prevBuy -> max(prevBuy, src - nLoss)
                        src < prevBuy && fin(srcPrev) && srcPrev < prevBuy -> min(prevBuy, src + nLoss)
                        else -> if (src > prevBuy) src - nLoss else src + nLoss
                    }
                }
                trailBuy[i] = tr
                prevBuy = tr
            }

            if (sellEnabled && fin(atrSell[i])) {
                val nLoss = settings.aSell * atrSell[i]
                val tr = if (!fin(prevSell)) {
                    src + nLoss
                } else {
                    when {
                        src > prevSell && fin(srcPrev) && srcPrev > prevSell -> max(prevSell, src - nLoss)
                        src < prevSell && fin(srcPrev) && srcPrev < prevSell -> min(prevSell, src + nLoss)
                        else -> if (src > prevSell) src - nLoss else src + nLoss
                    }
                }
                trailSell[i] = tr
                prevSell = tr
            }
        }

        val buyMarkers = mutableListOf<Int>()
        val sellMarkers = mutableListOf<Int>()
        val buyConfirmed = BooleanArray(n) { false }
        val sellConfirmed = BooleanArray(n) { false }
        val posStateArr = IntArray(n) { 0 }
        var posState = 0

        for (i in 0 until n) {
            if (i > 0) {
                val tb = trailBuy[i]
                val tbPrev = trailBuy[i - 1]
                val ts = trailSell[i]
                val tsPrev = trailSell[i - 1]

                val aboveBuyCross = fin(tb) && fin(tbPrev) && closes[i] > tb && closes[i - 1] <= tbPrev
                val belowSellCross = fin(ts) && fin(tsPrev) && closes[i] < ts && closes[i - 1] >= tsPrev

                val buySignalRaw = buyEnabled && fin(trailBuy[i]) && (closes[i] > trailBuy[i]) && aboveBuyCross
                val sellSignalRaw = sellEnabled && fin(trailSell[i]) && (closes[i] < trailSell[i]) && belowSellCross

                val buySignalConfirmed = buyEnabled && buySignalRaw && posState <= 0
                val sellSignalConfirmed = sellEnabled && sellSignalRaw && posState >= 0

                if (buySignalRaw) buyMarkers.add(i)
                if (sellSignalRaw) sellMarkers.add(i)
                if (buySignalConfirmed) buyConfirmed[i] = true
                if (sellSignalConfirmed) sellConfirmed[i] = true

                if (buySignalConfirmed) posState = 1
                else if (sellSignalConfirmed) posState = -1
            }
            posStateArr[i] = posState
        }

        val (regClose, fit) = pineLinregAndFit(closes, settings.linregLength)
        val regSlope = fit.first
        val regR2 = fit.second
        val linregCandles = MutableList<MarketCandle?>(n) { null }
        val wickAtr = pineAtr(highs, lows, closes, max(5, settings.linregLength / 2))
        if (settings.linReg) {
            for (i in 0 until n) {
                if (fin(regClose[i])) {
                    val o = if (i > 0 && fin(regClose[i - 1])) regClose[i - 1] else regClose[i]
                    val c = regClose[i]
                    val bodyTop = max(o, c)
                    val bodyBot = min(o, c)
                    val baseWick = if (fin(wickAtr[i])) wickAtr[i] * 0.35 else abs(c - o) * 0.4
                    val wick = max(baseWick, abs(c - o) * 0.25)
                    val h = bodyTop + wick
                    val l = bodyBot - wick
                    linregCandles[i] = MarketCandle(
                        time = candles[i].time,
                        open = o,
                        high = h,
                        low = l,
                        close = c,
                        volume = candles[i].volume,
                        isOpen = candles[i].isOpen
                    )
                }
            }
        }

        val sigLen = max(1, settings.signalLength)
        val signalLine = if (settings.smaSignal) pineSma(regClose, sigLen) else pineEma(regClose, sigLen)

        val bbMid = pineSma(closes, 20)
        val bbSd = pineStdev(closes, 20)
        val bbUpper = DoubleArray(n) { i -> if (fin(bbMid[i]) && fin(bbSd[i])) bbMid[i] + 2.0 * bbSd[i] else NA }
        val bbLower = DoubleArray(n) { i -> if (fin(bbMid[i]) && fin(bbSd[i])) bbMid[i] - 2.0 * bbSd[i] else NA }
        val widths = DoubleArray(n) { i ->
            if (fin(bbUpper[i]) && fin(bbLower[i]) && fin(bbMid[i]) && abs(bbMid[i]) > 1e-10)
                (bbUpper[i] - bbLower[i]) / abs(bbMid[i]) else NA
        }
        val avgW = pineSma(widths, 20).lastOrNull() ?: NA
        val lastW = widths.lastOrNull() ?: NA
        val bbSqueeze = fin(avgW) && fin(lastW) && lastW < avgW * 0.72

        val zonesUpper = mutableListOf<Triple<Int, Double, Double>>()
        val zonesLower = mutableListOf<Triple<Int, Double, Double>>()
        val lenZ = max(1, settings.longevityLength)
        val hArr = pineHighest(highs, lenZ)
        val lArr = pineLowest(lows, lenZ)
        val atr20 = pineAtr(highs, lows, closes, 20)

        data class ZoneLevel(val top: Double, val bot: Double, val start: Int)
        val upper = mutableListOf<ZoneLevel>()
        val lower = mutableListOf<ZoneLevel>()
        for (i in 1 until n) {
            val halfATR = if (fin(atr20[i])) atr20[i] * 0.5 else NA
            val highPivot = fin(hArr[i - 1]) && fin(hArr[i]) && highs[i - 1] == hArr[i - 1] && highs[i] < hArr[i]
            val lowPivot = fin(lArr[i - 1]) && fin(lArr[i]) && lows[i - 1] == lArr[i - 1] && lows[i] > lArr[i]
            if (fin(halfATR)) {
                if (highPivot) {
                    upper.add(ZoneLevel(highs[i], highs[i] - halfATR, i - 1))
                    if (upper.size > 8) upper.removeAt(0)
                }
                if (lowPivot) {
                    lower.add(ZoneLevel(lows[i] + halfATR, lows[i], i - 1))
                    if (lower.size > 8) lower.removeAt(0)
                }
            }
            val itUp = upper.iterator()
            while (itUp.hasNext()) {
                val z = itUp.next()
                if (highs[i] > z.top && i > z.start) itUp.remove()
            }
            val itLo = lower.iterator()
            while (itLo.hasNext()) {
                val z = itLo.next()
                if (lows[i] < z.bot && i > z.start) itLo.remove()
            }
        }
        upper.forEach { zonesUpper.add(Triple(it.start, it.top, it.bot)) }
        lower.forEach { zonesLower.add(Triple(it.start, it.top, it.bot)) }

        val rawSr = mutableListOf<Pair<String, Double>>()
        val srLens = listOf(1000, 750, 500, 250, 100, 50, 10)
        for ((idx, L) in srLens.withIndex()) {
            val from = max(0, n - L)
            if (n > 0) {
                var hh = -Double.MAX_VALUE
                var ll = Double.MAX_VALUE
                for (j in from until n) {
                    if (highs[j] > hh) hh = highs[j]
                    if (lows[j] < ll) ll = lows[j]
                }
                if (fin(hh)) rawSr.add("R${idx + 1}" to hh)
                if (fin(ll)) rawSr.add("S${idx + 1}" to ll)
            }
        }
        val srLevels = mutableListOf<Pair<String, Double>>()
        val lastPriceRef = closes.lastOrNull() ?: 0.0
        val minGap = abs(lastPriceRef) * 0.0015 + 1e-9
        for (pair in rawSr.sortedBy { abs(it.second - lastPriceRef) }) {
            if (srLevels.none { abs(it.second - pair.second) < minGap }) {
                srLevels.add(pair)
            }
            if (srLevels.size >= 10) break
        }

        val lastPos = posState
        val rsiArr = pineRsi(closes, settings.rsiLength)
        val rsiVal = rsiArr.lastOrNull() ?: NA
        val stochRaw = pineStochRaw(highs, lows, closes, settings.stochLength)
        val kArr = pineSma(stochRaw, settings.stochK)
        val dArr = pineSma(kArr, settings.stochD)
        val kVal = kArr.lastOrNull() ?: NA
        val dVal = dArr.lastOrNull() ?: NA
        val stochPos = if (fin(kVal) && fin(dVal)) (if (kVal > dVal) "🟢 Up" else "🔴 Down") else "—"
        val stochState = "$stochPos but " + (when {
            !fin(kVal) -> "—"
            kVal > 80.0 -> "Overbought"
            kVal < 20.0 -> "Oversold"
            else -> "Neutral"
        })

        val macdFastLine = pineEma(closes, settings.macdFast)
        val macdSlowLine = pineEma(closes, settings.macdSlow)
        val macdLine = DoubleArray(n) { i ->
            if (fin(macdFastLine[i]) && fin(macdSlowLine[i])) macdFastLine[i] - macdSlowLine[i] else NA
        }
        val macdSigLine = pineEma(macdLine, settings.macdSignal)
        val macdLast = macdLine.lastOrNull() ?: NA
        val macdSigLast = macdSigLine.lastOrNull() ?: NA
        val macdBias = if (fin(macdLast) && fin(macdSigLast)) {
            if (macdLast > macdSigLast) "🟢 Bullish" else "🔴 Bearish"
        } else "—"

        val atr14 = pineAtr(highs, lows, closes, 14)
        val atrSma20 = pineSma(atr14, 20)
        val atrStd20 = pineStdev(atr14, 20)
        val atrNow = atr14.lastOrNull() ?: NA
        val atrSmaVal = atrSma20.lastOrNull() ?: NA
        val atrStdVal = atrStd20.lastOrNull() ?: NA
        val volCalc = if (fin(atrNow) && fin(atrSmaVal) && fin(atrStdVal)) {
            val top = atrSmaVal + 2.0 * atrStdVal
            val bot = atrSmaVal - 2.0 * atrStdVal
            val pct = 30.0 + 40.0 * ((atrNow - bot) / max(1e-10, top - bot))
            pct.coerceIn(0.0, 100.0)
        } else 50.0

        val volMA = pineSma(vols, settings.volMaLen).lastOrNull() ?: NA
        val volNow = vols.lastOrNull() ?: 0.0
        val volBias = if (fin(volMA) && volMA > 0.0) {
            if (volNow > volMA) "🟢 Above Avg" else if (volNow < volMA) "🔴 Below Avg" else "— Avg"
        } else "— Avg"

        val vwapArr = pineVwap(closes, vols, times)
        val vwapVal = vwapArr.lastOrNull() ?: NA
        val lastClose = closes.lastOrNull() ?: NA
        val vwapPos = if (fin(vwapVal)) {
            if (lastClose > vwapVal) "🟢 Price Above" else "🔴 Price Below"
        } else "—"

        val atrHiLo = if (fin(atrNow) && fin(atrSmaVal)) {
            if (atrNow > atrSmaVal * 1.20) "🟢 High"
            else if (atrNow < atrSmaVal * 0.80) "🔴 Low"
            else "— Mid"
        } else "—"

        val (adxV, pdi, mdi) = computeAdx(highs, lows, closes, 14)
        val divergences = detectDivergences(highs, lows, rsiArr)
        val volumeProfile = computeVolumeProfile(highs, lows, closes, vols)
        val backtest = runBacktest(closes, buyConfirmed, sellConfirmed)
        val riskPlan = buildRiskPlan(
            position = lastPos,
            lastClose = lastClose,
            atrNow = atrNow,
            buyTrailLast = trailBuy.lastOrNull() ?: NA,
            sellTrailLast = trailSell.lastOrNull() ?: NA,
            balance = accountBalance,
            riskPct = riskPercent
        )

        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        fun dayId(t: Long): Int {
            cal.timeInMillis = t
            return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        }
        val lastDay = if (n > 0) dayId(times[n - 1]) else 0
        var todayO = NA
        var todayH = NA
        var todayL = NA
        var todayC = NA
        for (i in 0 until n) {
            if (dayId(times[i]) == lastDay) {
                if (!fin(todayO)) todayO = opens[i]
                todayH = if (!fin(todayH)) highs[i] else max(todayH, highs[i])
                todayL = if (!fin(todayL)) lows[i] else min(todayL, lows[i])
                todayC = closes[i]
            }
        }
        val todayDir = if (fin(todayC) && fin(todayO)) {
            if (todayC > todayO) "🟢↑" else if (todayC < todayO) "🔴↓" else "➖"
        } else "➖"
        val todayRangePerc = if (fin(todayH) && fin(todayL) && abs(todayL) > 1e-10) {
            (todayH - todayL) / abs(todayL) * 100.0
        } else 0.0

        var yestH = NA
        var yestL = NA
        if (dailyCandles.size >= 2) {
            val prev = dailyCandles[dailyCandles.size - 2]
            if (fin(prev.high) && fin(prev.low)) {
                yestH = prev.high
                yestL = prev.low
            }
            val lastD = dailyCandles.last()
            if (fin(lastD.high) && fin(lastD.low)) {
                todayH = lastD.high
                todayL = lastD.low
            }
        } else if (n > 0) {
            val yesterdayDay = run {
                cal.timeInMillis = times[n - 1]
                cal.add(Calendar.DAY_OF_YEAR, -1)
                cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            }
            for (i in 0 until n) {
                if (dayId(times[i]) == yesterdayDay) {
                    yestH = if (!fin(yestH)) highs[i] else max(yestH, highs[i])
                    yestL = if (!fin(yestL)) lows[i] else min(yestL, lows[i])
                }
            }
        }

        val yesterdayRangeStr = if (fin(yestH) && fin(yestL) && fin(todayH) && fin(todayL)) {
            val lastRange = todayH - todayL
            val yRange = yestH - yestL
            if (lastRange > 1e-10) String.format(Locale.US, "%.2f", (yRange / lastRange) * 100.0) else "0.00"
        } else "—"

        val openBarsCount = candles.count { it.isOpen }.coerceAtLeast(1)
        val openDisplay = "0 D ($openBarsCount bars)"

        fun dot(t: String): String = when (t) {
            "BULL" -> "🟢 BULL"
            "BEAR" -> "🔴 BEAR"
            else -> "➖ FLAT"
        }

        val currentTrend = trendOfCloses(closes)
        val trendMatrix = buildString {
            append("📈 TREND Overall timeframes\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("1m  | ${dot(trendMap["1m"] ?: currentTrend)}   2h  | ${dot(trendMap["2h"] ?: trendMap["1h"] ?: currentTrend)}\n")
            append("5m  | ${dot(trendMap["5m"] ?: currentTrend)}   4h  | ${dot(trendMap["4h"] ?: currentTrend)}\n")
            append("15m | ${dot(trendMap["15m"] ?: currentTrend)}   1D  | ${dot(trendMap["1d"] ?: currentTrend)}\n")
            append("30m | ${dot(trendMap["30m"] ?: currentTrend)}   1W  | ${dot(trendMap["1w"] ?: "FLAT")}\n")
            append("1h  | ${dot(trendMap["1h"] ?: currentTrend)}   1M  | ${dot(trendMap["1M"] ?: "FLAT")}\n")
        }

        val pricePositionBlock = buildString {
            append("💰 PRICE POSITION\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("Today's Range %  | ").append(todayDir).append(" ").append(String.format(Locale.US, "%.2f", todayRangePerc)).append("\n")
            append("Yesterday's Range % | 🔴 ").append(yesterdayRangeStr).append("\n")
            append("Yesterday's High | ").append(if (fin(yestH)) Formats.price(yestH, digits) else "—").append("\n")
            append("Yesterday's Low  | ").append(if (fin(yestL)) Formats.price(yestL, digits) else "—").append("\n")
            append("0 D (4 bars)        | ").append(openDisplay).append("\n")
        }

        val atrTpStr = when {
            lastPos == 1 && buyEnabled && fin(trailBuy.lastOrNull() ?: NA) -> Formats.price(trailBuy.last(), digits)
            lastPos == -1 && sellEnabled && fin(trailSell.lastOrNull() ?: NA) -> Formats.price(trailSell.last(), digits)
            else -> "—"
        }
        val atrTpSide = when (lastPos) {
            1 -> " (BUY)"
            -1 -> " (SELL)"
            else -> ""
        }

        val tradeProgressBlock = buildString {
            append("📊 ACTUAL IN TRADE PROGRESSION\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("ATR state        | ").append(atrHiLo).append(" (").append(Formats.price(atrNow, 4)).append(")\n")
            append("ATR Trailing stop").append(atrTpSide).append(" | ").append(atrTpStr)
        }

        val dashboard = buildString {
            append("📊 MARKET STATUS\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("Volatility       | ").append(String.format(Locale.US, "%.2f", volCalc)).append("%\n")
            append("Volume           | ").append(String.format(Locale.US, "%.2f", volNow)).append(" (").append(volBias).append(")\n")
            append("VWAP vs Price    | ").append(vwapPos).append("\n")
            append("MACD Bias        | ").append(macdBias).append("\n")
            append("Stoch Bias       | ").append(stochState).append("\n")
            append("RSI              | ").append(String.format(Locale.US, "%.2f", rsiVal)).append("\n")
            append(pricePositionBlock)
            append(tradeProgressBlock)
        }

        val tradePlanText = buildString {
            append("🎯 TRADE PLAN & RISK\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("Side             | ").append(riskPlan.side).append("\n")
            append("Entry            | ").append(Formats.price(riskPlan.entry, digits)).append("\n")
            append("Stop Loss        | ").append(Formats.price(riskPlan.stopLoss, digits)).append("\n")
            append("TP1 (1.5R)       | ").append(Formats.price(riskPlan.tp1, digits)).append("\n")
            append("TP2 (2.5R)       | ").append(Formats.price(riskPlan.tp2, digits)).append("\n")
            append("TP3 (4.0R)       | ").append(Formats.price(riskPlan.tp3, digits)).append("\n")
            append("Risk / Reward    | ").append(String.format(Locale.US, "1 : %.2f", riskPlan.riskReward)).append("\n")
            append("Account Balance  | ").append(Formats.price(accountBalance, 2)).append("\n")
            append("Risk %           | ").append(String.format(Locale.US, "%.2f%%", riskPercent)).append("\n")
            append("Position Size    | ").append(String.format(Locale.US, "%.4f units", riskPlan.positionUnits)).append("\n")
            append("Notional Value   | ").append(Formats.price(riskPlan.positionNotional, 2)).append("\n")
        }

        val indicatorText = buildString {
            append("🧠 ADVANCED INDICATORS\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("ADX (14)         | ").append(if (fin(adxV)) String.format(Locale.US, "%.2f", adxV) else "—")
            append("  +DI: ").append(if (fin(pdi)) String.format(Locale.US, "%.1f", pdi) else "—")
            append("  -DI: ").append(if (fin(mdi)) String.format(Locale.US, "%.1f", mdi) else "—").append("\n")
            append("BB Upper/Mid/Low | ").append(Formats.price(bbUpper.lastOrNull() ?: NA, digits))
            append(" / ").append(Formats.price(bbMid.lastOrNull() ?: NA, digits))
            append(" / ").append(Formats.price(bbLower.lastOrNull() ?: NA, digits)).append("\n")
            append("BB Squeeze       | ").append(if (bbSqueeze) "🟡 YES (Squeeze)" else "— NO").append("\n")
            append("LinReg Slope     | ").append(Formats.price(regSlope, 4)).append("\n")
            append("LinReg R²        | ").append(if (fin(regR2)) String.format(Locale.US, "%.3f", regR2) else "—").append("\n")
            append("Volume Profile   | POC: ").append(Formats.price(volumeProfile.poc, digits))
            append(" | VAH: ").append(Formats.price(volumeProfile.vah, digits))
            append(" | VAL: ").append(Formats.price(volumeProfile.valLow, digits)).append("\n")
            val divText = if (divergences.isEmpty()) "—" else divergences.joinToString(", ") { it.label }
            append("Divergence       | ").append(divText).append("\n")
            append("Signal Line      | ").append(Formats.price(signalLine.lastOrNull() ?: NA, digits)).append("\n")
        }

        val backtestText = buildString {
            append("🧪 BACKTEST (UT Bot)\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("Total Trades     | ").append(backtest.totalTrades).append("\n")
            append("Wins / Losses    | ").append(backtest.wins).append(" / ").append(backtest.losses).append("\n")
            append("Win Rate         | ").append(String.format(Locale.US, "%.2f%%", backtest.winRatePct)).append("\n")
            append("Profit Factor    | ").append(String.format(Locale.US, "%.2f", backtest.profitFactor)).append("\n")
            append("Net R (1R/trade) | ").append(String.format(Locale.US, "%.2f", backtest.netR)).append("\n")
            append("\n")
            append(trendMatrix)
        }

        val panelText = buildString {
            append(dashboard).append("\n\n")
            append(trendMatrix).append("\n\n")
            append(indicatorText)
        }

        return IndicatorResult(
            candles = candles,
            linregCandles = linregCandles,
            signalLine = signalLine,
            bbUpper = bbUpper,
            bbLower = bbLower,
            bbMid = bbMid,
            bbSqueeze = bbSqueeze,
            buyTrail = trailBuy,
            sellTrail = trailSell,
            buyMarkers = buyMarkers,
            sellMarkers = sellMarkers,
            zonesUpper = zonesUpper,
            zonesLower = zonesLower,
            srLevels = srLevels,
            divergences = divergences,
            volumeProfile = volumeProfile,
            backtest = backtest,
            riskPlan = riskPlan,
            position = lastPos,
            positionState = posStateArr,
            linregSlope = regSlope,
            linregR2 = regR2,
            adxVal = adxV,
            plusDi = pdi,
            minusDi = mdi,
            dashboard = dashboard,
            buyConfirmed = buyConfirmed,
            sellConfirmed = sellConfirmed,
            trendMatrix = trendMatrix,
            pricePositionBlock = pricePositionBlock,
            tradeProgressBlock = tradeProgressBlock,
            volatilityPct = volCalc,
            volumeStr = String.format(Locale.US, "%.2f", volNow) + " (" + volBias + ")",
            vwapVsPrice = vwapPos,
            macdBiasStr = macdBias,
            stochBiasStr = stochState,
            rsiStr = String.format(Locale.US, "%.2f", rsiVal),
            atrStateStr = atrHiLo + " (" + Formats.price(atrNow, 4) + ")",
            atrTrailStr = atrTpStr,
            panelText = panelText,
            tradePlanText = tradePlanText,
            indicatorText = indicatorText,
            backtestText = backtestText
        )
    }
}
