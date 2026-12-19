package com.alisadeghi.tradingpro

import java.util.Locale

data class MarketCandle(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val isOpen: Boolean
)

data class SymbolInfo(
    val name: String,
    val description: String,
    val type: String,
    val exchange: String,
    val digits: Int,
    val active: Boolean
)

enum class AssetGroup(val fa: String) {
    ALL("همه"),
    FOREX("فارکس"),
    CRYPTO("کریپتو"),
    METALS("طلا و فلز"),
    INDEX("شاخص"),
    COMMODITY("کالا"),
    STOCK("سهام"),
    OTHER("سایر")
}

data class DivergenceEvent(val index: Int, val bullish: Boolean, val label: String)

data class VolumeProfileData(
    val poc: Double,
    val vah: Double,
    val valLow: Double,
    val buckets: List<Pair<Double, Double>>
)

data class BacktestResult(
    val totalTrades: Int,
    val wins: Int,
    val losses: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val netR: Double
)

data class RiskPlan(
    val side: String,
    val entry: Double,
    val stopLoss: Double,
    val tp1: Double,
    val tp2: Double,
    val tp3: Double,
    val riskReward: Double,
    val positionUnits: Double,
    val positionNotional: Double
)

object Formats {
    fun price(v: Double, digits: Int): String =
        if (!v.isFinite()) "—" else String.format(Locale.US, "%." + digits + "f", v)

    fun num(v: Double, decimals: Int = 2): String =
        if (!v.isFinite()) "—" else String.format(Locale.US, "%.2f", v)

    fun pct(v: Double): String =
        if (!v.isFinite()) "—" else String.format(Locale.US, "%.2f%%", v)
}
