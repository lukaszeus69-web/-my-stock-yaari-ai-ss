package com.mystockyaari.ai.engine

import com.mystockyaari.ai.data.model.*
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object SignalEngine {

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    fun analyze(
        symbol: String,
        stockName: String,
        candles: List<Candle>,
        style: TradeStyle,
        capitalInr: Double = 100000.0,
        maxRiskPct: Double = 0.01,
        dataSourceLabel: String = "Delayed"
    ): TradeSignal {
        val now = System.currentTimeMillis()
        val expiryMs = if (style == TradeStyle.INTRADAY) now + 6 * 3600_000L else now + 5 * 86_400_000L
        if (candles.size < 60) {
            val px = candles.lastOrNull()?.close ?: 0.0
            return TradeSignal(
                id = UUID.randomUUID().toString(),
                stockName = stockName,
                symbol = symbol,
                action = SignalAction.NO_TRADE,
                style = style,
                currentPrice = round2(px),
                entryLow = round2(px),
                entryHigh = round2(px),
                stopLoss = round2(px),
                target1 = round2(px),
                target2 = round2(px),
                target3 = round2(px),
                riskReward = 0.0,
                confidence = 0,
                regime = MarketRegime.INSUFFICIENT_DATA,
                positionQty = 0,
                reasoning = listOf("Insufficient historical bars (< 60)"),
                generatedAt = now,
                expiresAt = expiryMs,
                dataSourceLabel = dataSourceLabel
            )
        }

        val closes = candles.map { it.close }
        val px = closes.last()
        val e9 = TechnicalIndicators.ema(closes, 9).last()
        val e20 = TechnicalIndicators.ema(closes, 20).last()
        val e50 = TechnicalIndicators.ema(closes, 50).last()
        val e200 = TechnicalIndicators.ema(closes, min(200, closes.size)).last()
        val rsiVal = TechnicalIndicators.rsi(closes, 14).last()
        val macdRes = TechnicalIndicators.macd(closes)
        val macdCurr = macdRes.macd.last()
        val sigCurr = macdRes.signal.last()
        val histCurr = macdRes.histogram.last()
        val histPrev = macdRes.histogram[macdRes.histogram.size - 2]
        val bb = TechnicalIndicators.bollingerBands(closes, 20, 2.0)
        val vwapVal = TechnicalIndicators.vwap(candles, 20).last()
        val st = TechnicalIndicators.supertrend(candles, 10, 3.0)
        val stDir = st.directions.last()
        val adxRes = TechnicalIndicators.adx(candles, 14)
        val adxCurr = adxRes.adx.last()
        val pdiCurr = adxRes.plusDi.last()
        val mdiCurr = adxRes.minusDi.last()
        val atrCurr = max(px * 0.005, TechnicalIndicators.atr(candles, 14).last())

        val avgVol20 = candles.dropLast(1).takeLast(20).map { it.volume.toDouble() }.average().coerceAtLeast(1.0)
        val rvol = candles.last().volume / avgVol20
        val (sup, res) = TechnicalIndicators.supportResistance(candles.dropLast(1), 20)

        val lastCandle = candles.last()
        val body = lastCandle.close - lastCandle.open
        val range = max(1e-6, lastCandle.high - lastCandle.low)
        val upperWick = lastCandle.high - max(lastCandle.close, lastCandle.open)
        val lowerWick = min(lastCandle.close, lastCandle.open) - lastCandle.low

        val regime = when {
            adxCurr < 18.0 -> MarketRegime.SIDEWAYS_CHOPPY
            (atrCurr / px) > 0.035 -> MarketRegime.HIGH_VOLATILITY
            e20 > e50 && pdiCurr > mdiCurr -> MarketRegime.TRENDING_BULL
            e20 < e50 && mdiCurr > pdiCurr -> MarketRegime.TRENDING_BEAR
            else -> MarketRegime.SIDEWAYS_CHOPPY
        }

        var bull = 0
        var bear = 0
        val reasons = mutableListOf<String>()

        if (e9 > e20 && e20 > e50) {
            bull += 15 + if (px > e200) 5 else 0
            reasons.add("Bullish EMA 9>20>50 alignment")
        } else if (e9 < e20 && e20 < e50) {
            bear += 15 + if (px < e200) 5 else 0
            reasons.add("Bearish EMA 9<20<50 alignment")
        }

        if (stDir == 1) {
            bull += 15
            reasons.add("Supertrend(10,3) bullish")
        } else {
            bear += 15
            reasons.add("Supertrend(10,3) bearish")
        }

        if (px > vwapVal) {
            bull += 10
            reasons.add("Above VWAP (₹${round2(vwapVal)})")
        } else {
            bear += 10
            reasons.add("Below VWAP (₹${round2(vwapVal)})")
        }

        if (rsiVal in 52.0..72.0) {
            bull += 12
            reasons.add("RSI bullish momentum (${round2(rsiVal)})")
        } else if (rsiVal in 28.0..48.0) {
            bear += 12
            reasons.add("RSI bearish momentum (${round2(rsiVal)})")
        }

        if (macdCurr > sigCurr && histCurr > histPrev) {
            bull += 13
            reasons.add("MACD bullish expansion")
        } else if (macdCurr < sigCurr && histCurr < histPrev) {
            bear += 13
            reasons.add("MACD bearish expansion")
        }

        if (adxCurr >= 22.0) {
            if (pdiCurr > mdiCurr) {
                bull += 10
                reasons.add("ADX trend ${round2(adxCurr)} (+DI>-DI)")
            } else {
                bear += 10
                reasons.add("ADX trend ${round2(adxCurr)} (-DI>+DI)")
            }
        }

        var falseBreakout = false
        if (rvol >= 1.5) {
            if (body > 0 && px > res * 0.995) {
                if (upperWick > range * 0.45) {
                    falseBreakout = true
                    reasons.add("False breakout guard: upper wick rejection")
                } else {
                    bull += 10
                    reasons.add("Volume breakout (${round2(rvol)}x avg)")
                }
            } else if (body < 0 && px < sup * 1.005) {
                if (lowerWick > range * 0.45) {
                    falseBreakout = true
                    reasons.add("False breakdown guard: lower wick rejection")
                } else {
                    bear += 10
                    reasons.add("Volume breakdown (${round2(rvol)}x avg)")
                }
            }
        }

        if (px > bb.middle.last() && px <= bb.upper.last()) bull += 10
        else if (px < bb.middle.last() && px >= bb.lower.last()) bear += 10

        if (regime == MarketRegime.SIDEWAYS_CHOPPY || falseBreakout) {
            return TradeSignal(
                id = UUID.randomUUID().toString(),
                stockName = stockName,
                symbol = symbol,
                action = SignalAction.NO_TRADE,
                style = style,
                currentPrice = round2(px),
                entryLow = round2(px),
                entryHigh = round2(px),
                stopLoss = round2(px),
                target1 = round2(px),
                target2 = round2(px),
                target3 = round2(px),
                riskReward = 0.0,
                confidence = max(bull, bear),
                regime = regime,
                positionQty = 0,
                reasoning = reasons + "Filtered: ${regime.name}",
                generatedAt = now,
                expiresAt = expiryMs,
                dataSourceLabel = dataSourceLabel
            )
        }

        return when {
            bull >= 68 && bull > bear + 15 -> {
                val sl = round2(min(px - 0.5 * atrCurr, max(sup * 0.995, px - 1.5 * atrCurr)))
                val risk = max(0.05, px - sl)
                val qty = floor((capitalInr * maxRiskPct) / risk).toInt().coerceAtLeast(0)
                TradeSignal(
                    id = UUID.randomUUID().toString(),
                    stockName = stockName,
                    symbol = symbol,
                    action = SignalAction.BUY,
                    style = style,
                    currentPrice = round2(px),
                    entryLow = round2(px - 0.15 * atrCurr),
                    entryHigh = round2(px + 0.15 * atrCurr),
                    stopLoss = sl,
                    target1 = round2(px + 1.5 * risk),
                    target2 = round2(px + 2.5 * risk),
                    target3 = round2(px + 3.5 * risk),
                    riskReward = 1.5,
                    confidence = min(98, bull),
                    regime = regime,
                    positionQty = qty,
                    reasoning = reasons,
                    generatedAt = now,
                    expiresAt = expiryMs,
                    dataSourceLabel = dataSourceLabel
                )
            }
            bear >= 68 && bear > bull + 15 -> {
                val sl = round2(max(px + 0.5 * atrCurr, min(res * 1.005, px + 1.5 * atrCurr)))
                val risk = max(0.05, sl - px)
                val qty = floor((capitalInr * maxRiskPct) / risk).toInt().coerceAtLeast(0)
                TradeSignal(
                    id = UUID.randomUUID().toString(),
                    stockName = stockName,
                    symbol = symbol,
                    action = SignalAction.SELL,
                    style = style,
                    currentPrice = round2(px),
                    entryLow = round2(px - 0.15 * atrCurr),
                    entryHigh = round2(px + 0.15 * atrCurr),
                    stopLoss = sl,
                    target1 = round2(px - 1.5 * risk),
                    target2 = round2(px - 2.5 * risk),
                    target3 = round2(px - 3.5 * risk),
                    riskReward = 1.5,
                    confidence = min(98, bear),
                    regime = regime,
                    positionQty = qty,
                    reasoning = reasons,
                    generatedAt = now,
                    expiresAt = expiryMs,
                    dataSourceLabel = dataSourceLabel
                )
            }
            max(bull, bear) >= 50 -> TradeSignal(
                id = UUID.randomUUID().toString(),
                stockName = stockName,
                symbol = symbol,
                action = SignalAction.WAIT,
                style = style,
                currentPrice = round2(px),
                entryLow = round2(px),
                entryHigh = round2(px),
                stopLoss = round2(px),
                target1 = round2(px),
                target2 = round2(px),
                target3 = round2(px),
                riskReward = 0.0,
                confidence = max(bull, bear),
                regime = regime,
                positionQty = 0,
                reasoning = reasons + "Below 68 confluence threshold",
                generatedAt = now,
                expiresAt = expiryMs,
                dataSourceLabel = dataSourceLabel
            )
            else -> TradeSignal(
                id = UUID.randomUUID().toString(),
                stockName = stockName,
                symbol = symbol,
                action = SignalAction.NO_TRADE,
                style = style,
                currentPrice = round2(px),
                entryLow = round2(px),
                entryHigh = round2(px),
                stopLoss = round2(px),
                target1 = round2(px),
                target2 = round2(px),
                target3 = round2(px),
                riskReward = 0.0,
                confidence = max(bull, bear),
                regime = regime,
                positionQty = 0,
                reasoning = reasons + "No clear directional edge",
                generatedAt = now,
                expiresAt = expiryMs,
                dataSourceLabel = dataSourceLabel
            )
        }
    }
}
