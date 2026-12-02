package com.mystockyaari.ai.data.provider

import com.mystockyaari.ai.data.model.Quote

/** Rejects missing, malformed, future-dated, or stale prices before a paper trade is closed. */
object PaperTradeQuoteValidator {
    fun isUsable(quote: Quote?, nowMillis: Long, maxAgeMillis: Long): Boolean {
        if (quote == null || quote.ltp <= 0.0 || !quote.ltp.isFinite()) return false
        if (quote.timestamp <= 0L || quote.timestamp > nowMillis + 30_000L) return false
        val age = nowMillis - quote.timestamp
        return age >= 0L && age <= maxAgeMillis
    }
}
