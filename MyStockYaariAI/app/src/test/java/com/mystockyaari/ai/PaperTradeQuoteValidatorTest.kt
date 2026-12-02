package com.mystockyaari.ai

import com.mystockyaari.ai.data.model.Quote
import com.mystockyaari.ai.data.provider.PaperTradeQuoteValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperTradeQuoteValidatorTest {
    private val now = 1_700_000_000_000L
    private fun quote(price: Double = 100.0, timestamp: Long = now) =
        Quote("RELIANCE", price, 0.0, 0.0, 0L, timestamp, false, "LIVE test")

    @Test fun acceptsFreshPositiveQuote() {
        assertTrue(PaperTradeQuoteValidator.isUsable(quote(), now, 120_000L))
    }
    @Test fun rejectsMissingOrNonPositiveQuote() {
        assertFalse(PaperTradeQuoteValidator.isUsable(null, now, 120_000L))
        assertFalse(PaperTradeQuoteValidator.isUsable(quote(0.0), now, 120_000L))
        assertFalse(PaperTradeQuoteValidator.isUsable(quote(Double.NaN), now, 120_000L))
    }
    @Test fun rejectsStaleOrFutureQuote() {
        assertFalse(PaperTradeQuoteValidator.isUsable(quote(timestamp = now - 120_001L), now, 120_000L))
        assertFalse(PaperTradeQuoteValidator.isUsable(quote(timestamp = now + 30_001L), now, 120_000L))
    }
}
