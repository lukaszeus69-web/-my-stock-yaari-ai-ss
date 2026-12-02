package com.mystockyaari.ai.worker

import android.content.Context
import androidx.work.*
import com.mystockyaari.ai.data.local.ApiConfigStore
import com.mystockyaari.ai.data.local.AppDatabase
import com.mystockyaari.ai.data.local.SignalEntity
import com.mystockyaari.ai.data.model.SignalAction
import com.mystockyaari.ai.data.model.SignalStatus
import com.mystockyaari.ai.data.model.TradeSignal
import com.mystockyaari.ai.data.model.TradeStyle
import com.mystockyaari.ai.data.provider.NseUniverse
import com.mystockyaari.ai.data.provider.ProviderFactory
import com.mystockyaari.ai.engine.SignalEngine
import com.mystockyaari.ai.notifications.NotificationHelper
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class MarketScannerWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val cfg = ApiConfigStore(applicationContext)
        val db = AppDatabase.getInstance(applicationContext)
        val provider = ProviderFactory.create(cfg)
        val signalDao = db.signalDao()
        val watchlistDao = db.watchlistDao()

        val now = System.currentTimeMillis()
        val openSignals = signalDao.getOpenSignals()

        // 1. Monitor open signals for Entry / T1 / T2 / T3 / SL / Expiry
        for (entity in openSignals) {
            if (now > entity.expiresAt) {
                signalDao.updateStatus(entity.id, SignalStatus.EXPIRED.name, entity.currentPrice)
                continue
            }
            val quote = provider.fetchQuote(entity.symbol).getOrNull() ?: continue
            val ltp = quote.ltp
            val isBuy = entity.action == SignalAction.BUY.name
            val nextStatus = when {
                isBuy && ltp <= entity.stopLoss -> SignalStatus.SL_HIT
                !isBuy && ltp >= entity.stopLoss -> SignalStatus.SL_HIT
                isBuy && ltp >= entity.target3 -> SignalStatus.T3_HIT
                !isBuy && ltp <= entity.target3 -> SignalStatus.T3_HIT
                isBuy && ltp >= entity.target2 -> SignalStatus.T2_HIT
                !isBuy && ltp <= entity.target2 -> SignalStatus.T2_HIT
                isBuy && ltp >= entity.target1 -> SignalStatus.T1_HIT
                !isBuy && ltp <= entity.target1 -> SignalStatus.T1_HIT
                ltp in entity.entryLow..entity.entryHigh -> SignalStatus.ENTRY_REACHED
                else -> null
            }
            if (nextStatus != null && nextStatus.name != entity.status) {
                signalDao.updateStatus(entity.id, nextStatus.name, ltp)
                if (cfg.notifyTargetsAndSl) {
                    val sig = entity.toDomain(ltp)
                    NotificationHelper.notifySignal(
                        applicationContext,
                        sig,
                        nextStatus.name.replace('_', ' '),
                        NotificationHelper.CHANNEL_TARGETS_SL
                    )
                }
            }
            delay(350) // Rate-limit protection
        }

        // 2. Scan NSE universe for new setups (avoid duplicate active signals for same symbol)
        val activeSymbols = openSignals.map { it.symbol }.toSet()
        for ((symbol, name) in NseUniverse.defaultSymbols) {
            if (symbol in activeSymbols) continue
            val candles = provider.fetchHistoricalOhlcv(symbol, interval = "1d", range = "1y").getOrNull() ?: continue
            val sig = SignalEngine.analyze(
                symbol = symbol,
                stockName = name,
                candles = candles,
                style = if (isNseMarketOpen()) TradeStyle.INTRADAY else TradeStyle.SWING,
                capitalInr = cfg.capitalInr,
                maxRiskPct = cfg.maxRiskPct,
                dataSourceLabel = provider.providerType.displayName
            )
            if (sig.action == SignalAction.BUY || sig.action == SignalAction.SELL) {
                signalDao.insertIfNew(sig.toEntity())
                if (cfg.notifyConfirmedSignals) {
                    NotificationHelper.notifySignal(applicationContext, sig, "NEW CONFIRMED SIGNAL")
                }
            }
            delay(400) // Respect provider rate limits
        }

        // 3. Watchlist S/R breakout check
        if (cfg.notifyWatchlistBreakouts) {
            for (w in watchlistDao.getAllOnce()) {
                val q = provider.fetchQuote(w.symbol).getOrNull() ?: continue
                if (w.resistanceAlert != null && q.ltp >= w.resistanceAlert) {
                    NotificationHelper.notifyMarketOrWatchlist(
                        applicationContext,
                        "Watchlist Breakout: ${w.symbol}",
                        "${w.symbol} crossed resistance ₹${w.resistanceAlert} (Current: ₹${q.ltp})"
                    )
                } else if (w.supportAlert != null && q.ltp <= w.supportAlert) {
                    NotificationHelper.notifyMarketOrWatchlist(
                        applicationContext,
                        "Watchlist Breakdown: ${w.symbol}",
                        "${w.symbol} broke below support ₹${w.supportAlert} (Current: ₹${q.ltp})"
                    )
                }
                delay(250)
            }
        }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "MyStockYaariScannerWork"

        fun isNseMarketOpen(): Boolean {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))
            val day = cal.get(Calendar.DAY_OF_WEEK)
            if (day == Calendar.SATURDAY || day == Calendar.SUNDAY) return false
            val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            return mins in (9 * 60 + 15)..(15 * 60 + 30)
        }

        fun schedulePeriodic(context: Context, intervalMinutes: Int) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<MarketScannerWorker>(
                intervalMinutes.coerceAtLeast(15).toLong(),
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun runImmediateScan(context: Context) {
            val req = OneTimeWorkRequestBuilder<MarketScannerWorker>().build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}

private fun TradeSignal.toEntity() = SignalEntity(
    id = id,
    stockName = stockName,
    symbol = symbol,
    action = action.name,
    style = style.name,
    entryLow = entryLow,
    entryHigh = entryHigh,
    stopLoss = stopLoss,
    target1 = target1,
    target2 = target2,
    target3 = target3,
    currentPrice = currentPrice,
    riskReward = riskReward,
    confidence = confidence,
    regime = regime.name,
    positionQty = positionQty,
    reasoning = reasoning.joinToString(" • "),
    generatedAt = generatedAt,
    expiresAt = expiresAt,
    status = status.name,
    dataSourceLabel = dataSourceLabel
)

private fun SignalEntity.toDomain(ltp: Double) = TradeSignal(
    id = id,
    stockName = stockName,
    symbol = symbol,
    action = SignalAction.valueOf(action),
    style = TradeStyle.valueOf(style),
    currentPrice = ltp,
    entryLow = entryLow,
    entryHigh = entryHigh,
    stopLoss = stopLoss,
    target1 = target1,
    target2 = target2,
    target3 = target3,
    riskReward = riskReward,
    confidence = confidence,
    regime = com.mystockyaari.ai.data.model.MarketRegime.valueOf(regime),
    positionQty = positionQty,
    reasoning = reasoning.split(" • "),
    generatedAt = generatedAt,
    expiresAt = expiresAt,
    status = SignalStatus.valueOf(status),
    dataSourceLabel = dataSourceLabel
)
