package com.alisadeghi.tradingpro

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections

data class ScanSignal(
    val symbol: String,
    val description: String,
    val timeframe: String,
    val side: String,
    val price: Double,
    val digits: Int,
    val time: Long,
    val rsi: Double,
    val adx: Double,
    val position: Int,
    val message: String,
    val confidence: Int = 0,
    val grade: String = ""
)

object GroupUniverse {
    val forex30: List<String> = listOf(
        "EURUSD", "GBPUSD", "USDJPY", "AUDUSD", "USDCAD", "USDCHF", "NZDUSD",
        "EURGBP", "EURJPY", "GBPJPY", "EURCHF", "EURAUD", "EURCAD", "EURNZD",
        "GBPAUD", "GBPCAD", "GBPCHF", "GBPNZD", "AUDJPY", "AUDCAD", "AUDCHF",
        "AUDNZD", "CADJPY", "CADCHF", "NZDJPY", "NZDCHF", "NZDCAD", "CHFJPY",
        "USDTRY", "USDMXN"
    )

    val crypto100: List<String> = listOf(
        "BTCUSDT", "ETHUSDT", "BNBUSDT", "SOLUSDT", "XRPUSDT", "ADAUSDT", "DOGEUSDT",
        "AVAXUSDT", "DOTUSDT", "MATICUSDT", "LINKUSDT", "LTCUSDT", "BCHUSDT", "TRXUSDT",
        "ATOMUSDT", "UNIUSDT", "XLMUSDT", "ETCUSDT", "ALGOUSDT", "FILUSDT", "ICPUSDT",
        "NEARUSDT", "VETUSDT", "SANDUSDT", "MANAUSDT", "AXSUSDT", "EOSUSDT", "AAVEUSDT",
        "THETAUSDT", "XTZUSDT", "EGLDUSDT", "FTMUSDT", "HBARUSDT", "GRTUSDT", "SUSHIUSDT",
        "COMPUSDT", "SNXUSDT", "MKRUSDT", "YFIUSDT", "CRVUSDT", "ZECUSDT", "DASHUSDT",
        "ENJUSDT", "CHZUSDT", "BATUSDT", "1INCHUSDT", "WAVESUSDT", "KSMUSDT", "DGBUSDT",
        "QTUMUSDT", "IOTAUSDT", "ZILUSDT", "OMGUSDT", "ANKRUSDT", "RVNUSDT", "ICXUSDT",
        "NEOUSDT", "ZRXUSDT", "IOSTUSDT", "ONTUSDT", "LRCUSDT", "KAVAUSDT", "BANDUSDT",
        "RSRUSDT", "OCEANUSDT", "WANUSDT", "KNCUSDT", "ZENUSDT", "RLCUSDT", "CTKUSDT",
        "SNTUSDT", "STORJUSDT", "CELRUSDT", "ARUSDT", "LINAUSDT", "MTLUSDT", "DENTUSDT",
        "CVCUSDT", "OGNUSDT", "REEFUSDT", "BALUSDT", "BLZUSDT", "FLMUSDT", "UNFIUSDT",
        "BELUSDT", "WINGUSDT", "LITUSDT", "SXPUSDT", "AKROUSDT", "DODOUSDT", "CAKEUSDT",
        "AUDIOUSDT", "CTSIUSDT", "TWTUSDT", "AGLDUSDT", "ATAUSDT", "GALAUSDT", "APTUSDT"
    ).distinct().take(100)

    fun targetCount(group: AssetGroup): Int = when (group) {
        AssetGroup.FOREX -> 30
        AssetGroup.CRYPTO -> 100
        else -> 0
    }

    fun resolve(all: List<SymbolInfo>, group: AssetGroup): List<SymbolInfo> {
        val target = targetCount(group)
        val pool = all.filter { BiquoteRepository.groupOf(it) == group }
        if (target == 0) return pool
        val curated = when (group) {
            AssetGroup.FOREX -> forex30
            AssetGroup.CRYPTO -> crypto100
            else -> emptyList()
        }
        val used = mutableSetOf<String>()
        val picked = mutableListOf<SymbolInfo>()

        fun match(name: String): SymbolInfo? {
            val up = name.uppercase()
            pool.firstOrNull { it.name.uppercase() == up }?.let { return it }
            if (up.endsWith("USDT")) {
                val base = up.removeSuffix("USDT")
                pool.firstOrNull { it.name.uppercase() == base + "USD" }?.let { return it }
            }
            if (up.endsWith("USD")) {
                val base = up.removeSuffix("USD")
                pool.firstOrNull { it.name.uppercase() == base + "USDT" }?.let { return it }
            }
            return null
        }

        for (name in curated) {
            if (picked.size >= target) break
            val s = match(name) ?: continue
            if (used.add(s.name.uppercase())) picked.add(s)
        }
        if (picked.size < target) {
            for (s in pool) {
                if (picked.size >= target) break
                if (used.add(s.name.uppercase())) picked.add(s)
            }
        }
        return picked
    }
}

object GroupScanner {

    suspend fun scanGroup(
        context: Context,
        universe: List<SymbolInfo>,
        timeframe: String,
        settings: IndicatorSettings,
        bars: Int = 260,
        concurrency: Int = 4,
        onProgress: (Int, Int, List<ScanSignal>, Int, String) -> Unit
    ): List<ScanSignal> = coroutineScope {
        val total = universe.size
        val sem = Semaphore(concurrency)
        val signals = Collections.synchronizedList(mutableListOf<ScanSignal>())
        var scanned = 0
        var errors = 0

        val jobs = universe.map { sym ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val sig = scanOne(context, sym, timeframe, settings, bars)
                    var snapshot: List<ScanSignal>
                    var sc: Int
                    var er: Int
                    synchronized(signals) {
                        if (sig == null) errors++ else signals.add(sig)
                        scanned++
                        sc = scanned
                        er = errors
                        snapshot = signals.toList()
                    }
                    onProgress(sc, total, snapshot, er, "اسکن ${sym.name} (${sc}/${total})")
                    sig
                }
            }
        }
        val list = jobs.awaitAll().filterNotNull()
        onProgress(total, total, list, errors, "اسکن کامل شد")
        list
    }

    private suspend fun scanOne(
        context: Context,
        sym: SymbolInfo,
        tf: String,
        settings: IndicatorSettings,
        bars: Int
    ): ScanSignal? {
        val candles = runCatching { BiquoteRepository.ohlc(sym.name, tf, bars) }.getOrNull() ?: return null
        val closed = candles.filter { !it.isOpen }
        if (closed.size < 60) return null
        val res = runCatching {
            IndicatorEngine.compute(
                closed, settings, emptyList(), emptyMap(), sym.digits,
                Prefs.accountBalance, Prefs.riskPercent
            )
        }.getOrNull() ?: return null
        val last = closed.last()
        val side = when {
            res.isBuyOnLastBar() -> "BUY"
            res.isSellOnLastBar() -> "SELL"
            else -> return null
        }
        val ownTrend = IndicatorEngine.trendOfCloses(DoubleArray(closed.size) { closed[it].close })
        val conf = AlertsEngine.recordAndNotify(
            context, sym.name, tf, side, last, sym.digits, res, ownTrend, isGroup = true
        )
        val rsiVal = res.rsiStr.toDoubleOrNull() ?: Double.NaN
        val msg = buildString {
            append(if (side == "BUY") "🟢 BUY" else "🔴 SELL")
            append(" | ").append(sym.name).append(" | ").append(tf).append("\n")
            append("قیمت: ").append(Formats.price(last.close, sym.digits)).append("\n")
            append("اطمینان: ").append(conf.percent).append("% (").append(conf.grade).append(")\n")
            append("RSI: ").append(res.rsiStr).append(" | ADX: ").append(Formats.num(res.adxVal))
        }
        return ScanSignal(
            symbol = sym.name,
            description = sym.description,
            timeframe = tf,
            side = side,
            price = last.close,
            digits = sym.digits,
            time = last.time,
            rsi = rsiVal,
            adx = res.adxVal,
            position = res.position,
            message = msg,
            confidence = conf.percent,
            grade = conf.grade
        )
    }
}
