package com.alisadeghi.tradingpro

import android.content.Context

object AlertsEngine {

    suspend fun scanSymbol(context: Context, symbol: String, tf: String, settings: IndicatorSettings, digits: Int) {
        if (!Prefs.isSymbolAlertEnabled(symbol)) return
        val candles = runCatching { BiquoteRepository.ohlc(symbol, tf, 500) }.getOrNull() ?: return
        val closed = candles.filter { !it.isOpen }
        if (closed.size < 40) return
        val res = IndicatorEngine.compute(
            closed, settings, emptyList(), emptyMap(), digits,
            Prefs.accountBalance, Prefs.riskPercent
        )
        val last = closed.last()
        val side = when {
            res.isBuyOnLastBar() -> "BUY"
            res.isSellOnLastBar() -> "SELL"
            else -> return
        }
        val ownTrend = IndicatorEngine.trendOfCloses(DoubleArray(closed.size) { closed[it].close })
        recordAndNotify(context, symbol, tf, side, last, digits, res, ownTrend, isGroup = false)
    }

    fun recordAndNotify(
        context: Context,
        symbol: String,
        tf: String,
        side: String,
        candle: MarketCandle,
        digits: Int,
        res: IndicatorResult,
        ownTrend: String,
        isGroup: Boolean
    ): ConfidenceResult {
        val conf = ConfidenceEngine.evaluate(res, side, tf, emptyMap(), ownTrend)
        val id = "$symbol|$tf|${candle.time}|$side"
        val summary = buildString {
            append("RSI ").append(res.rsiStr)
            append(" · ADX ").append(Formats.num(res.adxVal))
            append(" · ").append(res.macdBiasStr.replace(Regex("[^A-Za-z ]"), "").trim())
        }
        val rec = SignalRecord(
            id = id,
            symbol = symbol,
            digits = digits,
            timeframe = tf,
            side = side,
            price = candle.close,
            time = candle.time,
            confidence = conf.percent,
            grade = conf.grade,
            position = res.position,
            summary = summary,
            factorsJson = ConfidenceEngine.factorsToJson(conf.factors)
        )
        val added = SignalStore.add(context, rec)
        if (added && Prefs.alertsEnabled && conf.percent >= Prefs.minConfidence) {
            val d = if (digits > 0) digits else IndicatorEngine.guessDigits(candle.close)
            SignalNotifications.notifySignal(context, symbol, tf, side, candle.close, d, conf.percent, conf.grade)
            val tg = buildString {
                append(if (side == "BUY") "🟢 BUY" else "🔴 SELL").append(" | ").append(symbol).append(" | ").append(tf).append("\n")
                append("Price: ").append(Formats.price(candle.close, d)).append("\n")
                append("اطمینان: ").append(conf.percent).append("% (").append(conf.grade).append(")\n")
                append("Position: ").append(if (res.position == 1) "LONG" else if (res.position == -1) "SHORT" else "FLAT")
                if (isGroup) append("\nGroup Scan")
            }
            if (Prefs.telegramToken.isNotBlank() && Prefs.telegramChat.isNotBlank())
                SignalNotifications.sendTelegram(Prefs.telegramToken, Prefs.telegramChat, tg)
        }
        return conf
    }

    suspend fun scanWatchlist(context: Context, symbols: List<SymbolInfo>, settings: IndicatorSettings) {
        val targets = symbols.filter { Prefs.isWatched(it.name) && Prefs.isSymbolAlertEnabled(it.name) }
        targets.forEach { s ->
            val tfs = Prefs.symbolTimeframes(s.name)
            tfs.forEach { tf -> runCatching { scanSymbol(context, s.name, tf, settings, s.digits) } }
        }
    }
}
