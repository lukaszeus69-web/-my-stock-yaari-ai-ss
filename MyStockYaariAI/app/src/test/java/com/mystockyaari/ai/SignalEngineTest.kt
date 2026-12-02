package com.mystockyaari.ai

import com.mystockyaari.ai.data.model.Candle
import com.mystockyaari.ai.data.model.MarketRegime
import com.mystockyaari.ai.data.model.SignalAction
import com.mystockyaari.ai.data.model.TradeStyle
import com.mystockyaari.ai.engine.BacktestEngine
import com.mystockyaari.ai.engine.SignalEngine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sin

class SignalEngineTest {
    @Test
    fun insufficientBarsReturnsNoTrade() {
        val candles = List(25) { i -> Candle(i * 1000L, 100.0, 101.0, 99.0, 100.0, 10000L) }
        val sig = SignalEngine.analyze("TEST", "Test", candles, TradeStyle.SWING)
        assertEquals(SignalAction.NO_TRADE, sig.action)
        assertEquals(MarketRegime.INSUFFICIENT_DATA, sig.regime)
    }

    @Test
    fun choppySeriesReturnsNoTrade() {
        val candles = List(120) { i ->
            val p = 1000.0 + sin(i * 0.8) * 5.0
            Candle(i * 1000L, p, p + 2.0, p - 2.0, p, 100000L)
        }
        val sig = SignalEngine.analyze("CHOP", "Chop", candles, TradeStyle.INTRADAY)
        assertEquals(SignalAction.NO_TRADE, sig.action)
    }

    @Test
    fun strongUptrendGeneratesBuyWithTargetsAndRiskSizing() {
        val candles = List(150) { i ->
            val base = 1000.0 + i * 3.0
            val vol = if (i == 149) 1200000L else 500000L
            Candle(i * 1000L, base - 2.0, base + 5.0, base - 4.0, base + 3.0, vol)
        }
        val sig = SignalEngine.analyze("BULL", "Bull Ltd", candles, TradeStyle.SWING, 100000.0, 0.01)
        assertEquals(SignalAction.BUY, sig.action)
        assertTrue(sig.stopLoss < sig.currentPrice)
        assertTrue(sig.target1 > sig.currentPrice)
        assertTrue(sig.target2 > sig.target1)
        assertTrue(sig.target3 > sig.target2)
        assertTrue(sig.positionQty > 0)
    }

    @Test
    fun backtesterRunsOutOfSample() {
        val candles = List(220) { i ->
            val base = 1000.0 + i * 2.0
            Candle(i * 1000L, base - 1.0, base + 4.0, base - 3.0, base + 2.0, 500000L)
        }
        val summary = BacktestEngine.runOutOfSample(mapOf("TEST" to candles))
        assertTrue(summary.totalTrades >= 0)
    }
}
