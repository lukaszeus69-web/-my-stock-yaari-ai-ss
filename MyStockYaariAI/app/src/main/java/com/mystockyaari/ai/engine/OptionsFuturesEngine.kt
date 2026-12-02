package com.mystockyaari.ai.engine

import kotlin.math.*

data class OptionGreeks(val delta: Double, val gamma: Double, val theta: Double, val vega: Double)

data class OptionChainStrike(
    val strike: Int,
    val ceOi: Long,
    val peOi: Long,
    val ceChgOi: Long,
    val peChgOi: Long,
    val ceIv: Double,
    val peIv: Double,
    val ceLtp: Double,
    val peLtp: Double,
    val ceGreeks: OptionGreeks,
    val peGreeks: OptionGreeks
)

data class OptionChainSummary(
    val indexName: String,
    val spot: Double,
    val pcr: Double,
    val maxPain: Int,
    val rows: List<OptionChainStrike>,
    val isEstimatedFromSpot: Boolean
)

data class FuturesSnapshot(
    val symbol: String,
    val futuresPrice: Double,
    val priceChangePct: Double,
    val oiChangePct: Double,
    val buildupStatus: String,
    val expiryLabel: String
)

object OptionsFuturesEngine {
    private fun normCdf(x: Double): Double {
        val t = 1.0 / (1.0 + 0.2316419 * abs(x))
        val d = 0.3989423 * exp(-x * x / 2.0)
        val p = d * t * (0.3193815 + t * (-0.3565638 + t * (1.781478 + t * (-1.821256 + t * 1.330274))))
        return if (x > 0) 1.0 - p else p
    }

    private fun normPdf(x: Double): Double = exp(-0.5 * x * x) / sqrt(2.0 * PI)

    fun blackScholesGreeks(spot: Double, strike: Double, tYears: Double, r: Double, iv: Double, isCall: Boolean): OptionGreeks {
        if (spot <= 0 || strike <= 0 || tYears <= 0 || iv <= 0) return OptionGreeks(0.0, 0.0, 0.0, 0.0)
        val sqT = sqrt(tYears)
        val d1 = (ln(spot / strike) + (r + 0.5 * iv * iv) * tYears) / (iv * sqT)
        val d2 = d1 - iv * sqT
        val delta = if (isCall) normCdf(d1) else normCdf(d1) - 1.0
        val gamma = normPdf(d1) / (spot * iv * sqT)
        val thetaAnnual = -(spot * normPdf(d1) * iv) / (2.0 * sqT) -
            r * strike * exp(-r * tYears) * (if (isCall) normCdf(d2) else -normCdf(-d2))
        val vega = (spot * normPdf(d1) * sqT) / 100.0
        return OptionGreeks(
            delta = (delta * 1000.0).roundToInt() / 1000.0,
            gamma = (gamma * 100000.0).roundToInt() / 100000.0,
            theta = (thetaAnnual / 365.0 * 100.0).roundToInt() / 100.0,
            vega = (vega * 100.0).roundToInt() / 100.0
        )
    }

    fun buildAnalyticalChain(indexName: String, spot: Double, step: Int, ivPct: Double = 14.0): OptionChainSummary {
        val atm = ((spot / step).roundToInt()) * step
        val t = 7.0 / 365.0
        val iv = ivPct / 100.0
        val rows = (-4..4).map { offset ->
            val k = atm + offset * step
            val ceG = blackScholesGreeks(spot, k.toDouble(), t, 0.07, iv, true)
            val peG = blackScholesGreeks(spot, k.toDouble(), t, 0.07, iv, false)
            val ceIntrinsic = max(0.0, spot - k)
            val peIntrinsic = max(0.0, k - spot)
            val timeVal = spot * iv * sqrt(t) * 0.4 * exp(-abs(offset) * 0.25)
            val ceOi = (250_000L + max(0, offset) * 60_000L)
            val peOi = (250_000L + max(0, -offset) * 60_000L)
            OptionChainStrike(
                strike = k,
                ceOi = ceOi,
                peOi = peOi,
                ceChgOi = (offset * 12_000L),
                peChgOi = (-offset * 14_000L),
                ceIv = ivPct,
                peIv = ivPct + 0.4,
                ceLtp = ((ceIntrinsic + timeVal) * 100.0).roundToInt() / 100.0,
                peLtp = ((peIntrinsic + timeVal) * 100.0).roundToInt() / 100.0,
                ceGreeks = ceG,
                peGreeks = peG
            )
        }
        val totalCe = rows.sumOf { it.ceOi }.toDouble()
        val totalPe = rows.sumOf { it.peOi }.toDouble()
        val pcr = if (totalCe > 0) ((totalPe / totalCe) * 100.0).roundToInt() / 100.0 else 1.0
        return OptionChainSummary(indexName, spot, pcr, atm, rows, isEstimatedFromSpot = true)
    }

    fun classifyFuturesBuildup(priceChgPct: Double, oiChgPct: Double): String = when {
        priceChgPct > 0 && oiChgPct > 0 -> "LONG BUILDUP"
        priceChgPct < 0 && oiChgPct > 0 -> "SHORT BUILDUP"
        priceChgPct > 0 && oiChgPct < 0 -> "SHORT COVERING"
        priceChgPct < 0 && oiChgPct < 0 -> "LONG UNWINDING"
        else -> "NEUTRAL"
    }
}
