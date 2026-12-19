package com.alisadeghi.tradingpro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SignalRecord(
    val id: String,
    val symbol: String,
    val digits: Int,
    val timeframe: String,
    val side: String,
    val price: Double,
    val time: Long,
    val confidence: Int,
    val grade: String,
    val position: Int,
    val summary: String,
    val factorsJson: String
)

object SignalStore {
    private const val MAX = 200

    fun all(context: Context): List<SignalRecord> {
        val raw = Prefs.rawSignals
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<SignalRecord>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    SignalRecord(
                        id = o.optString("id"),
                        symbol = o.optString("symbol"),
                        digits = o.optInt("digits", 2),
                        timeframe = o.optString("tf"),
                        side = o.optString("side"),
                        price = o.optDouble("price", Double.NaN),
                        time = o.optLong("time"),
                        confidence = o.optInt("conf"),
                        grade = o.optString("grade"),
                        position = o.optInt("pos"),
                        summary = o.optString("summary"),
                        factorsJson = o.optString("factors", "[]")
                    )
                )
            }
            out.sortedByDescending { it.time }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, rec: SignalRecord): Boolean {
        val list = all(context).toMutableList()
        if (list.any { it.id == rec.id }) return false
        list.add(0, rec)
        while (list.size > MAX) list.removeAt(list.size - 1)
        save(list)
        Prefs.unreadSignals = Prefs.unreadSignals + 1
        return true
    }

    private fun save(list: List<SignalRecord>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("symbol", r.symbol)
                put("digits", r.digits)
                put("tf", r.timeframe)
                put("side", r.side)
                put("price", r.price)
                put("time", r.time)
                put("conf", r.confidence)
                put("grade", r.grade)
                put("pos", r.position)
                put("summary", r.summary)
                put("factors", r.factorsJson)
            })
        }
        Prefs.rawSignals = arr.toString()
    }

    fun clear(context: Context) {
        Prefs.rawSignals = ""
        Prefs.unreadSignals = 0
    }
}
