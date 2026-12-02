package com.mystockyaari.ai.data.provider

/**
 * Verified official Upstox Developer API endpoints (https://upstox.com/developer/api-documentation/api-overview/):
 * - Historical Candle v3: GET https://api.upstox.com/v3/historical-candle/{instrument_key}/{unit}/{interval}/{to_date}/{from_date}
 * - Put/Call Option Chain v2: GET https://api.upstox.com/v2/option/chain?instrument_key={key}&expiry_date=current_week
 * - Option Contracts v2: GET https://api.upstox.com/v2/option/contract?instrument_key={key}
 * - Market Holidays / Timings: GET https://api.upstox.com/v2/market/holidays
 */
object UpstoxEndpoints {
    const val BASE_V2 = "https://api.upstox.com/v2"
    const val BASE_V3 = "https://api.upstox.com/v3"

    fun optionChainUrl(instrumentKey: String = "NSE_INDEX|Nifty 50", expiry: String = "current_week"): String =
        "$BASE_V2/option/chain?instrument_key=$instrumentKey&expiry_date=$expiry"

    fun historicalCandleV3Url(
        instrumentKey: String,
        unit: String = "days",
        interval: Int = 1,
        toDate: String,
        fromDate: String
    ): String = "$BASE_V3/historical-candle/$instrumentKey/$unit/$interval/$toDate/$fromDate"
}
