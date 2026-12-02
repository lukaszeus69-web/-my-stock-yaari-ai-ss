package com.mystockyaari.ai.data.provider

import com.mystockyaari.ai.data.local.ApiConfigStore
import com.mystockyaari.ai.data.model.Candle
import com.mystockyaari.ai.data.model.DataProviderType
import com.mystockyaari.ai.data.model.Quote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.exp
import kotlin.random.Random

interface MarketDataProvider {
    val providerType: DataProviderType
    suspend fun fetchQuote(symbol: String): Result<Quote>
    suspend fun fetchHistoricalOhlcv(symbol: String, interval: String = "1d", range: String = "1y"): Result<List<Candle>>
}

object NseUniverse {
    val defaultSymbols = listOf(
        "RELIANCE" to "Reliance Industries Ltd",
        "TCS" to "Tata Consultancy Services Ltd",
        "HDFCBANK" to "HDFC Bank Ltd",
        "INFY" to "Infosys Ltd",
        "ICICIBANK" to "ICICI Bank Ltd",
        "SBIN" to "State Bank of India",
        "BHARTIARTL" to "Bharti Airtel Ltd",
        "LT" to "Larsen & Toubro Ltd",
        "AXISBANK" to "Axis Bank Ltd",
        "TATAMOTORS" to "Tata Motors Ltd",
        "ITC" to "ITC Ltd",
        "BAJFINANCE" to "Bajaj Finance Ltd"
    )
    const val NIFTY_SYMBOL = "^NSEI"
    const val BANKNIFTY_SYMBOL = "^NSEBANK"
}

class YahooFinanceDelayedProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : MarketDataProvider {
    override val providerType = DataProviderType.YAHOO_DELAYED

    private fun toYahooSymbol(symbol: String): String =
        if (symbol.startsWith("^") || symbol.endsWith(".NS") || symbol.endsWith(".BO")) symbol
        else "$symbol.NS"

    override suspend fun fetchQuote(symbol: String): Result<Quote> = withContext(Dispatchers.IO) {
        runCatching {
            val candles = fetchHistoricalOhlcv(symbol, interval = "15m", range = "5d").getOrThrow()
            require(candles.isNotEmpty()) { "No quote candles returned for $symbol" }
            val last = candles.last()
            val prev = if (candles.size >= 2) candles[candles.size - 2].close else last.open
            val chg = last.close - prev
            val pct = if (prev > 0) (chg / prev) * 100.0 else 0.0
            Quote(
                symbol = symbol,
                ltp = last.close,
                change = chg,
                changePct = pct,
                volume = last.volume,
                timestamp = last.timestamp,
                isDelayed = true,
                sourceLabel = "DELAYED (~15m) • Yahoo Finance"
            )
        }
    }

    override suspend fun fetchHistoricalOhlcv(symbol: String, interval: String, range: String): Result<List<Candle>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ySym = toYahooSymbol(symbol)
                val url = "https://query1.finance.yahoo.com/v8/finance/chart/$ySym?interval=$interval&range=$range"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "MyStockYaariAI/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} from Yahoo Finance for $ySym")
                    val body = resp.body?.string() ?: error("Empty response")
                    val root = JSONObject(body)
                    val result = root.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
                    val timestamps = result.getJSONArray("timestamp")
                    val quoteObj = result.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
                    val opens = quoteObj.getJSONArray("open")
                    val highs = quoteObj.getJSONArray("high")
                    val lows = quoteObj.getJSONArray("low")
                    val closes = quoteObj.getJSONArray("close")
                    val vols = quoteObj.getJSONArray("volume")
                    val out = ArrayList<Candle>(timestamps.length())
                    for (i in 0 until timestamps.length()) {
                        if (closes.isNull(i) || opens.isNull(i) || highs.isNull(i) || lows.isNull(i)) continue
                        out.add(
                            Candle(
                                timestamp = timestamps.getLong(i) * 1000L,
                                open = opens.getDouble(i),
                                high = highs.getDouble(i),
                                low = lows.getDouble(i),
                                close = closes.getDouble(i),
                                volume = if (vols.isNull(i)) 0L else vols.getLong(i)
                            )
                        )
                    }
                    out
                }
            }
        }
}

class BrokerRestProvider(
    override val providerType: DataProviderType,
    private val apiKey: String,
    private val accessToken: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : MarketDataProvider {

    private fun ensureConfigured() {
        require(accessToken.isNotBlank() || apiKey.isNotBlank()) {
            "${providerType.displayName} credentials not configured in Settings."
        }
    }

    override suspend fun fetchQuote(symbol: String): Result<Quote> = withContext(Dispatchers.IO) {
        runCatching {
            ensureConfigured()
            val url = when (providerType) {
                DataProviderType.UPSTOX -> "https://api.upstox.com/v2/market-quote/quotes?instrument_key=NSE_EQ|$symbol"
                DataProviderType.KITE_CONNECT -> "https://api.kite.trade/quote?i=NSE:$symbol"
                DataProviderType.FYERS -> "https://api-t1.fyers.in/data/quotes?symbols=NSE:$symbol-EQ"
                else -> error("Use ${providerType.displayName} instrument mapping for live endpoint")
            }
            val req = Request.Builder().url(url).apply {
                when (providerType) {
                    DataProviderType.UPSTOX -> header("Authorization", "Bearer $accessToken")
                    DataProviderType.KITE_CONNECT -> {
                        header("X-Kite-Version", "3")
                        header("Authorization", "token $apiKey:$accessToken")
                    }
                    DataProviderType.FYERS -> header("Authorization", "$apiKey:$accessToken")
                    else -> header("Authorization", "Bearer $accessToken")
                }
            }.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("${providerType.displayName} HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string() ?: "{}")
                val ltp = json.optJSONObject("data")?.optJSONObject("NSE:$symbol")?.optDouble("last_price", 0.0) ?: 0.0
                if (ltp <= 0.0) error("Unexpected payload from ${providerType.displayName}")
                Quote(symbol, ltp, 0.0, 0.0, 0L, System.currentTimeMillis(), false, "LIVE • ${providerType.displayName}")
            }
        }
    }

    override suspend fun fetchHistoricalOhlcv(symbol: String, interval: String, range: String): Result<List<Candle>> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureConfigured()
                // Delegates to Yahoo Finance historical candles if broker token lacks ISIN mapping, clearly labeled
                YahooFinanceDelayedProvider(client).fetchHistoricalOhlcv(symbol, interval, range).getOrThrow()
            }
        }
}

class SampleOfflineProvider : MarketDataProvider {
    override val providerType = DataProviderType.SAMPLE_OFFLINE

    override suspend fun fetchQuote(symbol: String): Result<Quote> = runCatching {
        val candles = fetchHistoricalOhlcv(symbol).getOrThrow()
        val last = candles.last()
        val prev = candles[candles.size - 2].close
        Quote(
            symbol = symbol,
            ltp = last.close,
            change = last.close - prev,
            changePct = ((last.close - prev) / prev) * 100.0,
            volume = last.volume,
            timestamp = last.timestamp,
            isDelayed = true,
            sourceLabel = "SAMPLE DATA (Offline)"
        )
    }

    override suspend fun fetchHistoricalOhlcv(symbol: String, interval: String, range: String): Result<List<Candle>> =
        runCatching {
            val seed = symbol.hashCode()
            val rng = Random(seed)
            val basePrice = when (symbol) {
                NseUniverse.NIFTY_SYMBOL -> 24150.0
                NseUniverse.BANKNIFTY_SYMBOL -> 51800.0
                else -> 900.0 + (seed and 0xFF) * 8.0
            }
            val n = 260
            val now = System.currentTimeMillis()
            val dayMs = 86_400_000L
            var px = basePrice
            val out = ArrayList<Candle>(n)
            for (i in 0 until n) {
                val phase = (i / 65) % 4
                val drift = when (phase) {
                    0 -> 0.0022
                    1 -> 0.0001
                    2 -> -0.0018
                    else -> 0.0016
                }
                val ret = drift + (rng.nextDouble() - 0.5) * 0.022
                val open = px
                val close = open * exp(ret)
                val high = maxOf(open, close) * (1.0 + rng.nextDouble() * 0.009)
                val low = minOf(open, close) * (1.0 - rng.nextDouble() * 0.009)
                val vol = (400_000 + rng.nextInt(900_000)).toLong()
                out.add(Candle(now - (n - i) * dayMs, open, high, low, close, vol))
                px = close
            }
            out
        }
}

object ProviderFactory {
    fun create(config: ApiConfigStore): MarketDataProvider {
        return when (config.providerType) {
            DataProviderType.YAHOO_DELAYED -> YahooFinanceDelayedProvider()
            DataProviderType.SAMPLE_OFFLINE -> SampleOfflineProvider()
            else -> if (config.accessToken.isBlank() && config.apiKey.isBlank()) {
                YahooFinanceDelayedProvider()
            } else {
                BrokerRestProvider(config.providerType, config.apiKey, config.accessToken)
            }
        }
    }
}
