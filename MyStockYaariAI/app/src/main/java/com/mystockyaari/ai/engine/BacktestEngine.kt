package com.mystockyaari.ai.engine

import com.mystockyaari.ai.data.model.BacktestSummary
import com.mystockyaari.ai.data.model.Candle
import com.mystockyaari.ai.data.model.SignalAction
import com.mystockyaari.ai.data.model.TradeStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object BacktestEngine {
    private fun r2(v: Double) = (v * 100.0).roundToInt() / 100.0

    fun runOutOfSample(
        universe: Map<String, List<Candle>>,
        capitalInr: Double = 100000.0,
        maxRiskPct: Double = 0.01,
        slippagePct: Double = 0.0005,
        brokeragePerOrder: Double = 20.0,
        statutoryPct: Double = 0.0005,
        inSampleRatio: Double = 0.60
    ): BacktestSummary {
        val pnls = mutableListOf<Double>()
        var costsTotal = 0.0
        var t1Hits = 0
        var t2Hits = 0
        var t3Hits = 0
        var slHits = 0

        for ((sym, candles) in universe) {
            val split = max(65, (candles.size * inSampleRatio).toInt())
            var i = split
            while (i < candles.size - 5) {
                val window = candles.subList(0, i + 1)
                val sig = SignalEngine.analyze(sym, sym, window, TradeStyle.SWING, capitalInr, maxRiskPct)
                if ((sig.action == SignalAction.BUY || sig.action == SignalAction.SELL) && sig.positionQty > 0) {
                    val entry = if (sig.action == SignalAction.BUY) sig.currentPrice * (1.0 + slippagePct) else sig.currentPrice * (1.0 - slippagePct)
                    var t1 = false
                    var t2 = false
                    var t3 = false
                    var sl = false
                    var exitBar = min(i + 10, candles.size - 1)
                    var exitPx = candles[exitBar].close

                    for (j in (i + 1)..min(i + 10, candles.size - 1)) {
                        val b = candles[j]
                        if (sig.action == SignalAction.BUY) {
                            if (b.low <= sig.stopLoss) {
                                sl = true; exitPx = sig.stopLoss * (1.0 - slippagePct); exitBar = j; break
                            }
                            if (b.high >= sig.target3) {
                                t1 = true; t2 = true; t3 = true; exitPx = sig.target3; exitBar = j; break
                            }
                            if (b.high >= sig.target2) { t1 = true; t2 = true }
                            else if (b.high >= sig.target1) { t1 = true }
                        } else {
                            if (b.high >= sig.stopLoss) {
                                sl = true; exitPx = sig.stopLoss * (1.0 + slippagePct); exitBar = j; break
                            }
                            if (b.low <= sig.target3) {
                                t1 = true; t2 = true; t3 = true; exitPx = sig.target3; exitBar = j; break
                            }
                            if (b.low <= sig.target2) { t1 = true; t2 = true }
                            else if (b.low <= sig.target1) { t1 = true }
                        }
                    }
                    if (!sl && !t3) {
                        if (t2) exitPx = sig.target2 else if (t1) exitPx = sig.target1
                    }
                    if (t1) t1Hits++
                    if (t2) t2Hits++
                    if (t3) t3Hits++
                    if (sl) slHits++

                    val gross = if (sig.action == SignalAction.BUY) (exitPx - entry) * sig.positionQty else (entry - exitPx) * sig.positionQty
                    val costs = 2 * brokeragePerOrder + (entry + exitPx) * sig.positionQty * statutoryPct
                    costsTotal += costs
                    pnls.add(gross - costs)
                    i = exitBar + 1
                } else {
                    i++
                }
            }
        }

        if (pnls.isEmpty()) {
            return BacktestSummary(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, capitalInr, "No qualifying out-of-sample trades")
        }
        val wins = pnls.filter { it > 0 }
        val losses = pnls.filter { it <= 0 }
        var equity = capitalInr
        var peak = capitalInr
        var maxDd = 0.0
        for (p in pnls) {
            equity += p
            if (equity > peak) peak = equity
            val dd = (equity - peak) / peak * 100.0
            if (dd < maxDd) maxDd = dd
        }
        val grossWin = wins.sum()
        val grossLoss = abs(losses.sum())
        val pf = if (grossLoss > 0) grossWin / grossLoss else 99.9
        val n = pnls.size.toDouble()
        return BacktestSummary(
            totalTrades = pnls.size,
            winRatePct = r2(wins.size / n * 100.0),
            profitFactor = r2(pf),
            avgProfit = if (wins.isNotEmpty()) r2(wins.average()) else 0.0,
            avgLoss = if (losses.isNotEmpty()) r2(losses.average()) else 0.0,
            maxDrawdownPct = r2(maxDd),
            t1HitRatePct = r2(t1Hits / n * 100.0),
            t2HitRatePct = r2(t2Hits / n * 100.0),
            t3HitRatePct = r2(t3Hits / n * 100.0),
            slHitRatePct = r2(slHits / n * 100.0),
            netTotalPnl = r2(pnls.sum()),
            totalCostsPaid = r2(costsTotal),
            endingEquity = r2(equity),
            note = "Walk-forward 60/40 out-of-sample • ₹20/order + 0.05% slippage + 0.05% statutory"
        )
    }
}
