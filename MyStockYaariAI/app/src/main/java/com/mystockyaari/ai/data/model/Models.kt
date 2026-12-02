package com.mystockyaari.ai.data.model

enum class SignalAction { BUY, SELL, WAIT, NO_TRADE }
enum class TradeStyle { INTRADAY, SWING, OPTIONS }
enum class MarketRegime { TRENDING_BULL, TRENDING_BEAR, SIDEWAYS_CHOPPY, HIGH_VOLATILITY, INSUFFICIENT_DATA }
enum class SignalStatus { ACTIVE, ENTRY_REACHED, T1_HIT, T2_HIT, T3_HIT, SL_HIT, INVALIDATED, EXPIRED }

enum class DataProviderType(val displayName: String, val isDelayedOrSample: Boolean, val costNote: String) {
    YAHOO_DELAYED("Yahoo Finance (NSE Delayed ~15m)", true, "₹0/mo (Delayed public quotes)"),
    KOTAK_NEO("Kotak Neo (Primary)", false, "₹0 API access where enabled; broker account/API access required"),
    UPSTOX("Upstox Developer API v2", false, "₹0/mo API + data (Daily OAuth)"),
    ANGEL_SMART_API("Angel One SmartAPI", false, "₹0/mo API + data (TOTP login)"),
    FYERS("Fyers API v3", false, "₹0/mo API + data (Daily OAuth)"),
    KITE_CONNECT("Zerodha Kite Connect", false, "₹500/mo for live+historical data"),
    DHAN_HQ("DhanHQ Data API", false, "₹499+tax/mo Data API"),
    SAMPLE_OFFLINE("Offline Sample / Backtest Mode", true, "₹0/mo (Synthetic sample data)")
}

data class Candle(
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

data class Quote(
    val symbol: String,
    val ltp: Double,
    val change: Double,
    val changePct: Double,
    val volume: Long,
    val timestamp: Long,
    val isDelayed: Boolean,
    val sourceLabel: String
)

data class TradeSignal(
    val id: String,
    val stockName: String,
    val symbol: String,
    val action: SignalAction,
    val style: TradeStyle,
    val currentPrice: Double,
    val entryLow: Double,
    val entryHigh: Double,
    val stopLoss: Double,
    val target1: Double,
    val target2: Double,
    val target3: Double,
    val riskReward: Double,
    val confidence: Int,
    val regime: MarketRegime,
    val positionQty: Int,
    val reasoning: List<String>,
    val generatedAt: Long,
    val expiresAt: Long,
    val status: SignalStatus = SignalStatus.ACTIVE,
    val dataSourceLabel: String = "Delayed"
)

data class BacktestSummary(
    val totalTrades: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val avgProfit: Double,
    val avgLoss: Double,
    val maxDrawdownPct: Double,
    val t1HitRatePct: Double,
    val t2HitRatePct: Double,
    val t3HitRatePct: Double,
    val slHitRatePct: Double,
    val netTotalPnl: Double,
    val totalCostsPaid: Double,
    val endingEquity: Double,
    val note: String
)

data class OptionsSetup(
    val indexName: String,
    val spotPrice: Double,
    val bias: String,
    val suggestedStrike: String,
    val atrPoints: Double,
    val support: Double,
    val resistance: Double,
    val reasoning: String
)
