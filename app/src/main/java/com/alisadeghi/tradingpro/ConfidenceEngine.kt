package com.alisadeghi.tradingpro

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.min
import kotlin.math.roundToInt

data class ConfidenceFactor(
    val name: String,
    val passed: Boolean,
    val score: Int,
    val maxScore: Int,
    val detail: String
)

data class ConfidenceResult(
    val percent: Int,
    val grade: String,
    val factors: List<ConfidenceFactor>
)

object ConfidenceEngine {
    val OPTIONS = listOf(10, 20, 40, 50, 60, 70, 90, 100)
    const val DEFAULT = 60

    fun gradeOf(percent: Int): String = when {
        percent >= 85 -> "A+"
        percent >= 75 -> "A"
        percent >= 60 -> "B"
        else -> "C"
    }

    fun evaluate(
        res: IndicatorResult,
        side: String,
        tf: String,
        trendMap: Map<String, String>,
        ownTrend: String
    ): ConfidenceResult {
        val isBuy = side == "BUY"
        val factors = mutableListOf<ConfidenceFactor>()
        var total = 0
        var maxTotal = 0

        fun add(name: String, score: Int, max: Int, detail: String) {
            val s = score.coerceIn(0, max)
            factors.add(ConfidenceFactor(name, s > 0, s, max, detail))
            total += s
            maxTotal += max
        }

        val posOk = (isBuy && res.position == 1) || (!isBuy && res.position == -1)
        add(
            "وضعیت پوزیشن", if (posOk) 15 else 0, 15,
            when (res.position) {
                1 -> "LONG"
                -1 -> "SHORT"
                else -> "FLAT"
            }
        )

        val wanted = if (isBuy) "BULL" else "BEAR"
        val tfs = listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d")
        val map = trendMap.toMutableMap()
        if (!map.containsKey(tf)) map[tf] = ownTrend
        val known = tfs.mapNotNull { map[it] }
        val aligned = known.count { it == wanted }
        val denom = maxOf(known.size, 1)
        val trendScore = (20.0 * aligned / denom).roundToInt()
        add("هم‌جهتی روند تایم‌فریم‌ها", trendScore, 20, "$aligned از $denom")

        val rsi = res.rsiStr.toDoubleOrNull()
        var rsiScore = 0
        var rsiDetail = res.rsiStr
        if (rsi != null) {
            if (isBuy) {
                when {
                    rsi < 30 -> {
                        rsiScore = 10; rsiDetail = "اشباع فروش ${res.rsiStr}"
                    }
                    rsi in 40.0..65.0 -> {
                        rsiScore = 8; rsiDetail = res.rsiStr
                    }
                }
            } else {
                when {
                    rsi > 70 -> {
                        rsiScore = 10; rsiDetail = "اشباع خرید ${res.rsiStr}"
                    }
                    rsi in 35.0..60.0 -> {
                        rsiScore = 8; rsiDetail = res.rsiStr
                    }
                }
            }
        }
        add("RSI", rsiScore, 10, rsiDetail)

        val macdOk = if (isBuy) res.macdBiasStr.contains("Bullish") else res.macdBiasStr.contains("Bearish")
        add(
            "MACD Bias", if (macdOk) 10 else 0, 10,
            res.macdBiasStr.replace(Regex("[^A-Za-z ]"), "").trim()
        )

        val stochOk = if (isBuy) res.stochBiasStr.contains("Up") else res.stochBiasStr.contains("Down")
        add("Stochastic", if (stochOk) 6 else 0, 6, res.stochBiasStr)

        val adx = res.adxVal
        val adxScore = when {
            !adx.isFinite() -> 0
            adx > 25.0 -> 8
            adx >= 20.0 -> 4
            else -> 0
        }
        add("ADX(14)", adxScore, 8, if (adx.isFinite()) Formats.num(adx) else "—")

        val diOk = if (isBuy)
            res.plusDi.isFinite() && res.minusDi.isFinite() && res.plusDi > res.minusDi
        else
            res.plusDi.isFinite() && res.minusDi.isFinite() && res.minusDi > res.plusDi
        add("+DI / -DI", if (diOk) 6 else 0, 6, "+${Formats.num(res.plusDi)} / -${Formats.num(res.minusDi)}")

        val vwapOk = if (isBuy) res.vwapVsPrice.contains("Above") else res.vwapVsPrice.contains("Below")
        add(
            "VWAP vs Price", if (vwapOk) 5 else 0, 5,
            res.vwapVsPrice.replace(Regex("[^A-Za-z ]"), "").trim()
        )

        val volOk = res.volumeStr.contains("Above Avg")
        add("حجم", if (volOk) 5 else 0, 5, res.volumeStr)

        add("فشردگی بولینگر", if (res.bbSqueeze) 4 else 0, 4, if (res.bbSqueeze) "Squeeze" else "No")

        val divOk = res.divergences.any { it.bullish == isBuy }
        add(
            "واگرایی RSI", if (divOk) 6 else 0, 6,
            res.divergences.joinToString(", ") { it.label }.ifBlank { "—" }
        )

        val slopeOk = res.linregSlope.isFinite() && res.linregR2.isFinite() &&
                ((isBuy && res.linregSlope > 0) || (!isBuy && res.linregSlope < 0)) && res.linregR2 > 0.5
        add(
            "رگرسیون خطی", if (slopeOk) 5 else 0, 5,
            "Slope ${Formats.price(res.linregSlope, 4)} · R² ${Formats.num(res.linregR2)}"
        )

        val bt = res.backtest
        val btScore = if (bt.totalTrades >= 3) {
            val wr = (bt.winRatePct / 100.0).coerceIn(0.0, 1.0) * 5.0
            val pf = (min(bt.profitFactor, 3.0) / 3.0).coerceIn(0.0, 1.0) * 5.0
            (wr + pf).roundToInt()
        } else 0
        add(
            "بک‌تست UT Bot", btScore, 10,
            "Win ${Formats.pct(bt.winRatePct)} · PF ${Formats.num(bt.profitFactor)} · T ${bt.totalTrades}"
        )

        val atrMid = res.atrStateStr.contains("Mid")
        val atrHigh = res.atrStateStr.contains("High")
        val atrScore = if (atrMid) 4 else 0
        val atrPenalty = if (atrHigh) -4 else 0
        factors.add(ConfidenceFactor("نوسان ATR", atrMid, atrScore, 4, res.atrStateStr))
        total += atrScore + atrPenalty
        maxTotal += 4

        val percent = if (maxTotal > 0) ((total.toDouble() / maxTotal) * 100.0).coerceIn(0.0, 100.0).roundToInt() else 0
        return ConfidenceResult(percent, gradeOf(percent), factors)
    }

    fun factorsToJson(factors: List<ConfidenceFactor>): String {
        val arr = JSONArray()
        factors.forEach { f ->
            arr.put(JSONObject().apply {
                put("name", f.name)
                put("passed", f.passed)
                put("score", f.score)
                put("max", f.maxScore)
                put("detail", f.detail)
            })
        }
        return arr.toString()
    }

    fun factorsFromJson(s: String): List<ConfidenceFactor> {
        if (s.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(s)
            val out = mutableListOf<ConfidenceFactor>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    ConfidenceFactor(
                        name = o.optString("name"),
                        passed = o.optBoolean("passed"),
                        score = o.optInt("score"),
                        maxScore = o.optInt("max"),
                        detail = o.optString("detail")
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
