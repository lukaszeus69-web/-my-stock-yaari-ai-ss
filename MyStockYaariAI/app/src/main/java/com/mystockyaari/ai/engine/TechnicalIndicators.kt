package com.mystockyaari.ai.engine

import com.mystockyaari.ai.data.model.Candle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object TechnicalIndicators {

    fun ema(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1)
        val out = MutableList(values.size) { values[0] }
        for (i in 1 until values.size) {
            out[i] = values[i] * k + out[i - 1] * (1.0 - k)
        }
        return out
    }

    fun rsi(closes: List<Double>, period: Int = 14): List<Double> {
        if (closes.size < 2) return List(closes.size) { 50.0 }
        val out = MutableList(closes.size) { 50.0 }
        var avgGain = 0.0
        var avgLoss = 0.0
        val alpha = 1.0 / period
        for (i in 1 until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = max(0.0, diff)
            val loss = max(0.0, -diff)
            if (i == 1) {
                avgGain = gain
                avgLoss = loss
            } else {
                avgGain = alpha * gain + (1.0 - alpha) * avgGain
                avgLoss = alpha * loss + (1.0 - alpha) * avgLoss
            }
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }

    data class MacdResult(val macd: List<Double>, val signal: List<Double>, val histogram: List<Double>)

    fun macd(closes: List<Double>, fast: Int = 12, slow: Int = 26, signalPeriod: Int = 9): MacdResult {
        val fastEma = ema(closes, fast)
        val slowEma = ema(closes, slow)
        val macdLine = closes.indices.map { fastEma[it] - slowEma[it] }
        val signalLine = ema(macdLine, signalPeriod)
        val hist = closes.indices.map { macdLine[it] - signalLine[it] }
        return MacdResult(macdLine, signalLine, hist)
    }

    data class BollingerResult(val upper: List<Double>, val middle: List<Double>, val lower: List<Double>)

    fun bollingerBands(closes: List<Double>, period: Int = 20, mult: Double = 2.0): BollingerResult {
        val u = MutableList(closes.size) { 0.0 }
        val m = MutableList(closes.size) { 0.0 }
        val l = MutableList(closes.size) { 0.0 }
        for (i in closes.indices) {
            val start = max(0, i - period + 1)
            val slice = closes.subList(start, i + 1)
            val mean = slice.average()
            val variance = slice.map { (it - mean).pow(2) }.average()
            val std = sqrt(variance)
            m[i] = mean
            u[i] = mean + mult * std
            l[i] = mean - mult * std
        }
        return BollingerResult(u, m, l)
    }

    fun atr(candles: List<Candle>, period: Int = 14): List<Double> {
        if (candles.isEmpty()) return emptyList()
        val tr = MutableList(candles.size) { candles[0].high - candles[0].low }
        for (i in 1 until candles.size) {
            val h = candles[i].high
            val l = candles[i].low
            val pc = candles[i - 1].close
            tr[i] = max(h - l, max(abs(h - pc), abs(l - pc)))
        }
        val out = MutableList(candles.size) { tr[0] }
        val alpha = 1.0 / period
        for (i in 1 until candles.size) {
            out[i] = alpha * tr[i] + (1.0 - alpha) * out[i - 1]
        }
        return out
    }

    fun vwap(candles: List<Candle>, window: Int = 20): List<Double> {
        val out = MutableList(candles.size) { 0.0 }
        for (i in candles.indices) {
            val start = max(0, i - window + 1)
            var tpv = 0.0
            var volSum = 0.0
            for (j in start..i) {
                val tp = (candles[j].high + candles[j].low + candles[j].close) / 3.0
                tpv += tp * candles[j].volume
                volSum += candles[j].volume
            }
            out[i] = if (volSum > 0.0) tpv / volSum else candles[i].close
        }
        return out
    }

    data class SupertrendResult(val values: List<Double>, val directions: List<Int>)

    fun supertrend(candles: List<Candle>, period: Int = 10, mult: Double = 3.0): SupertrendResult {
        if (candles.isEmpty()) return SupertrendResult(emptyList(), emptyList())
        val atrVals = atr(candles, period)
        val n = candles.size
        val finalUpper = DoubleArray(n)
        val finalLower = DoubleArray(n)
        val st = MutableList(n) { 0.0 }
        val dir = MutableList(n) { 1 }

        for (i in 0 until n) {
            val hl2 = (candles[i].high + candles[i].low) / 2.0
            val ub = hl2 + mult * atrVals[i]
            val lb = hl2 - mult * atrVals[i]
            if (i == 0) {
                finalUpper[i] = ub
                finalLower[i] = lb
                st[i] = lb
                dir[i] = 1
                continue
            }
            val prevClose = candles[i - 1].close
            finalUpper[i] = if (ub < finalUpper[i - 1] || prevClose > finalUpper[i - 1]) ub else finalUpper[i - 1]
            finalLower[i] = if (lb > finalLower[i - 1] || prevClose < finalLower[i - 1]) lb else finalLower[i - 1]
            if (dir[i - 1] == 1) {
                if (candles[i].close < finalLower[i]) {
                    dir[i] = -1
                    st[i] = finalUpper[i]
                } else {
                    dir[i] = 1
                    st[i] = finalLower[i]
                }
            } else {
                if (candles[i].close > finalUpper[i]) {
                    dir[i] = 1
                    st[i] = finalLower[i]
                } else {
                    dir[i] = -1
                    st[i] = finalUpper[i]
                }
            }
        }
        return SupertrendResult(st, dir)
    }

    data class AdxResult(val adx: List<Double>, val plusDi: List<Double>, val minusDi: List<Double>)

    fun adx(candles: List<Candle>, period: Int = 14): AdxResult {
        val n = candles.size
        if (n < 2) return AdxResult(List(n) { 0.0 }, List(n) { 0.0 }, List(n) { 0.0 })
        val atrVals = atr(candles, period)
        val plusDm = MutableList(n) { 0.0 }
        val minusDm = MutableList(n) { 0.0 }
        for (i in 1 until n) {
            val up = candles[i].high - candles[i - 1].high
            val down = candles[i - 1].low - candles[i].low
            plusDm[i] = if (up > down && up > 0) up else 0.0
            minusDm[i] = if (down > up && down > 0) down else 0.0
        }
        val alpha = 1.0 / period
        val smPlus = MutableList(n) { 0.0 }
        val smMinus = MutableList(n) { 0.0 }
        val dx = MutableList(n) { 0.0 }
        val adxOut = MutableList(n) { 0.0 }
        val pDi = MutableList(n) { 0.0 }
        val mDi = MutableList(n) { 0.0 }

        for (i in 1 until n) {
            smPlus[i] = alpha * plusDm[i] + (1.0 - alpha) * smPlus[i - 1]
            smMinus[i] = alpha * minusDm[i] + (1.0 - alpha) * smMinus[i - 1]
            val a = max(1e-9, atrVals[i])
            pDi[i] = 100.0 * smPlus[i] / a
            mDi[i] = 100.0 * smMinus[i] / a
            val sumDi = pDi[i] + mDi[i]
            dx[i] = if (sumDi > 0) 100.0 * abs(pDi[i] - mDi[i]) / sumDi else 0.0
            adxOut[i] = alpha * dx[i] + (1.0 - alpha) * adxOut[i - 1]
        }
        return AdxResult(adxOut, pDi, mDi)
    }

    fun supportResistance(candles: List<Candle>, lookback: Int = 20): Pair<Double, Double> {
        val slice = if (candles.size > lookback) candles.takeLast(lookback) else candles
        val sup = slice.minOfOrNull { it.low } ?: 0.0
        val res = slice.maxOfOrNull { it.high } ?: 0.0
        return sup to res
    }
}
