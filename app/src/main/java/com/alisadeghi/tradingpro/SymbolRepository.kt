package com.alisadeghi.tradingpro

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SymbolRepository {
    @Volatile
    private var cache: List<SymbolInfo>? = null

    suspend fun getAll(context: Context): List<SymbolInfo> = withContext(Dispatchers.IO) {
        cache?.let { return@withContext it }
        val list = runCatching { BiquoteRepository.symbols() }.getOrDefault(emptyList())
        if (list.isNotEmpty()) cache = list
        list
    }

    fun cached(): List<SymbolInfo> = cache ?: emptyList()
}
