package com.mystockyaari.ai

import android.app.Application
import com.mystockyaari.ai.data.local.ApiConfigStore
import com.mystockyaari.ai.notifications.NotificationHelper
import com.mystockyaari.ai.worker.MarketScannerWorker

class StockYaariApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        val cfg = ApiConfigStore(this)
        MarketScannerWorker.schedulePeriodic(this, cfg.scanIntervalMinutes)
    }
}
