package com.mystockyaari.ai.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mystockyaari.ai.data.local.*
import com.mystockyaari.ai.data.model.*
import com.mystockyaari.ai.data.provider.NseUniverse
import com.mystockyaari.ai.data.provider.PaperTradeQuoteValidator
import com.mystockyaari.ai.data.provider.ProviderFactory
import com.mystockyaari.ai.data.provider.SampleOfflineProvider
import com.mystockyaari.ai.engine.BacktestEngine
import com.mystockyaari.ai.engine.SignalEngine
import com.mystockyaari.ai.engine.TechnicalIndicators
import com.mystockyaari.ai.notifications.NotificationHelper
import com.mystockyaari.ai.service.MarketMonitorService
import com.mystockyaari.ai.worker.MarketScannerWorker
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class DashboardState(
    val niftyQuote: Quote? = null,
    val bankNiftyQuote: Quote? = null,
    val isMarketOpen: Boolean = false,
    val marketRegime: MarketRegime = MarketRegime.SIDEWAYS_CHOPPY,
    val liveSignals: List<TradeSignal> = emptyList(),
    val optionsSetups: List<OptionsSetup> = emptyList(),
    val backtestSummary: BacktestSummary? = null,
    val isScanning: Boolean = false,
    val lastScanError: String? = null,
    val paperTradeMessage: String? = null,
    val providerType: DataProviderType = DataProviderType.YAHOO_DELAYED,
    val minConfidenceFilter: Int = 68
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.getInstance(app)
    val config = ApiConfigStore(app)

    private val _state = MutableStateFlow(DashboardState(providerType = config.providerType))
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    val signalHistory: StateFlow<List<SignalEntity>> = db.signalDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val watchlist: StateFlow<List<WatchlistEntity>> = db.watchlistDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val portfolio: StateFlow<List<PortfolioPositionEntity>> = db.portfolioDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            _state.update { it.copy(isScanning = true, lastScanError = null, providerType = config.providerType) }
            val provider = ProviderFactory.create(config)
            val niftyQ = provider.fetchQuote(NseUniverse.NIFTY_SYMBOL).getOrNull()
            val bankQ = provider.fetchQuote(NseUniverse.BANKNIFTY_SYMBOL).getOrNull()

            val signals = mutableListOf<TradeSignal>()
            for ((sym, name) in NseUniverse.defaultSymbols) {
                val candles = provider.fetchHistoricalOhlcv(sym, "1d", "1y").getOrNull()
                if (candles != null && candles.isNotEmpty()) {
                    val sig = SignalEngine.analyze(
                        symbol = sym,
                        stockName = name,
                        candles = candles,
                        style = if (MarketScannerWorker.isNseMarketOpen()) TradeStyle.INTRADAY else TradeStyle.SWING,
                        capitalInr = config.capitalInr,
                        maxRiskPct = config.maxRiskPct,
                        dataSourceLabel = provider.providerType.displayName
                    )
                    signals.add(sig)
                    if (sig.action == SignalAction.BUY || sig.action == SignalAction.SELL) {
                        db.signalDao().insertIfNew(
                            SignalEntity(
                                id = sig.id, stockName = sig.stockName, symbol = sig.symbol,
                                action = sig.action.name, style = sig.style.name,
                                entryLow = sig.entryLow, entryHigh = sig.entryHigh,
                                stopLoss = sig.stopLoss, target1 = sig.target1,
                                target2 = sig.target2, target3 = sig.target3,
                                currentPrice = sig.currentPrice, riskReward = sig.riskReward,
                                confidence = sig.confidence, regime = sig.regime.name,
                                positionQty = sig.positionQty, reasoning = sig.reasoning.joinToString(" • "),
                                generatedAt = sig.generatedAt, expiresAt = sig.expiresAt,
                                status = sig.status.name, dataSourceLabel = sig.dataSourceLabel
                            )
                        )
                    }
                }
            }

            val niftyCandles = provider.fetchHistoricalOhlcv(NseUniverse.NIFTY_SYMBOL, "1d", "1y").getOrNull()
            val bankCandles = provider.fetchHistoricalOhlcv(NseUniverse.BANKNIFTY_SYMBOL, "1d", "1y").getOrNull()
            val options = buildList {
                if (niftyCandles != null && niftyCandles.size >= 60) add(buildOptionSetup("NIFTY 50", niftyCandles, 50))
                if (bankCandles != null && bankCandles.size >= 60) add(buildOptionSetup("BANK NIFTY", bankCandles, 100))
            }

            _state.update {
                it.copy(
                    niftyQuote = niftyQ,
                    bankNiftyQuote = bankQ,
                    isMarketOpen = MarketScannerWorker.isNseMarketOpen(),
                    marketRegime = signals.firstOrNull()?.regime ?: MarketRegime.SIDEWAYS_CHOPPY,
                    liveSignals = signals,
                    optionsSetups = options,
                    isScanning = false,
                    lastScanError = if (signals.isEmpty()) "Network/provider unavailable. Switch to Offline Sample Mode in Settings to test." else null
                )
            }
        }
    }

    private fun buildOptionSetup(name: String, candles: List<Candle>, strikeStep: Int): OptionsSetup {
        val sig = SignalEngine.analyze(name, name, candles, TradeStyle.OPTIONS)
        val spot = candles.last().close
        val atm = ((spot / strikeStep).toInt()) * strikeStep
        val atrVal = TechnicalIndicators.atr(candles, 14).lastOrNull() ?: (spot * 0.01)
        val (sup, res) = TechnicalIndicators.supportResistance(candles, 20)
        val (bias, strike) = when (sig.action) {
            SignalAction.BUY -> "BULLISH (CE)" to "$atm CE"
            SignalAction.SELL -> "BEARISH (PE)" to "$atm PE"
            else -> "NO TRADE / SIDEWAYS" to "$atm (Avoid directional)"
        }
        return OptionsSetup(
            indexName = name,
            spotPrice = spot,
            bias = bias,
            suggestedStrike = strike,
            atrPoints = atrVal,
            support = sup,
            resistance = res,
            reasoning = sig.reasoning.take(3).joinToString(" • ")
        )
    }

    fun runBacktest() {
        viewModelScope.launch {
            val provider = if (config.providerType == DataProviderType.SAMPLE_OFFLINE) {
                SampleOfflineProvider()
            } else {
                ProviderFactory.create(config)
            }
            val map = mutableMapOf<String, List<Candle>>()
            for ((sym, _) in NseUniverse.defaultSymbols.take(6)) {
                val c = provider.fetchHistoricalOhlcv(sym, "1d", "2y").getOrNull()
                    ?: SampleOfflineProvider().fetchHistoricalOhlcv(sym).getOrNull()
                if (c != null) map[sym] = c
            }
            val summary = BacktestEngine.runOutOfSample(map, config.capitalInr, config.maxRiskPct)
            _state.update { it.copy(backtestSummary = summary) }
        }
    }

    fun addToWatchlist(symbol: String, sup: Double?, res: Double?) {
        viewModelScope.launch {
            val clean = symbol.trim().uppercase()
            if (clean.isNotEmpty()) {
                db.watchlistDao().upsert(WatchlistEntity(clean, clean, sup, res, System.currentTimeMillis()))
            }
        }
    }

    fun removeFromWatchlist(symbol: String) {
        viewModelScope.launch { db.watchlistDao().delete(symbol) }
    }

    fun openPaperTrade(sig: TradeSignal) {
        if (sig.positionQty <= 0) return
        viewModelScope.launch {
            db.portfolioDao().upsert(
                PortfolioPositionEntity(
                    id = UUID.randomUUID().toString(),
                    symbol = sig.symbol,
                    action = sig.action.name,
                    entryPrice = sig.currentPrice,
                    quantity = sig.positionQty,
                    stopLoss = sig.stopLoss,
                    target1 = sig.target1,
                    currentPrice = sig.currentPrice,
                    openedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun closePaperTradeAtLatestPrice(pos: PortfolioPositionEntity) {
        if (!pos.isOpen) return
        viewModelScope.launch {
            _state.update { it.copy(paperTradeMessage = "Fetching a fresh ${pos.symbol} price…") }
            val quote = ProviderFactory.create(config).fetchQuote(pos.symbol).getOrNull()
            val now = System.currentTimeMillis()
            val maxAge = if (quote?.isDelayed == true) 20 * 60 * 1000L else 2 * 60 * 1000L
            if (!PaperTradeQuoteValidator.isUsable(quote, now, maxAge)) {
                _state.update { it.copy(paperTradeMessage = "Could not close ${pos.symbol}: no valid fresh LTP. Trade remains OPEN.") }
                return@launch
            }
            val validQuote = requireNotNull(quote)
            val exitPrice = validQuote.ltp
            val pnl = if (pos.action == "BUY") (exitPrice - pos.entryPrice) * pos.quantity
            else (pos.entryPrice - exitPrice) * pos.quantity
            db.portfolioDao().closePosition(pos.id, exitPrice, pnl)
            _state.update { it.copy(paperTradeMessage = "${pos.symbol} paper trade closed at ₹${"%.2f".format(exitPrice)} (${validQuote.sourceLabel}).") }
        }
    }

    fun sendTestNotification() {
        val sample = _state.value.liveSignals.firstOrNull() ?: return
        NotificationHelper.notifySignal(getApplication(), sample, "TEST ALERT")
    }

    fun startForegroundMonitor() {
        val ctx = getApplication<Application>()
        ctx.startForegroundService(Intent(ctx, MarketMonitorService::class.java))
    }

    fun updateSettings(
        provider: DataProviderType,
        apiKey: String,
        token: String,
        intervalMin: Int,
        capital: Double,
        riskPct: Double,
        notifySignals: Boolean,
        notifyTargets: Boolean,
        sound: Boolean,
        kotakBaseUrl: String,
        fallbackProviderType: DataProviderType,
        autoFailoverEnabled: Boolean
    ) {
        config.providerType = provider
        config.apiKey = apiKey
        config.accessToken = token
        config.scanIntervalMinutes = intervalMin
        config.capitalInr = capital
        config.maxRiskPct = riskPct
        config.notifyConfirmedSignals = notifySignals
        config.notifyTargetsAndSl = notifyTargets
        config.soundEnabled = sound
        config.kotakBaseUrl = kotakBaseUrl
        config.fallbackProviderType = fallbackProviderType
        config.autoFailoverEnabled = autoFailoverEnabled
        MarketScannerWorker.schedulePeriodic(getApplication(), intervalMin)
        refreshAll()
    }
}
