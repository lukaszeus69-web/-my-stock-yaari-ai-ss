package com.mystockyaari.ai.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.mystockyaari.ai.data.local.ApiConfigStore
import com.mystockyaari.ai.notifications.NotificationHelper
import com.mystockyaari.ai.worker.MarketScannerWorker
import kotlinx.coroutines.*

class MarketMonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationHelper.createChannels(this)
        val notification = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_SERVICE)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("MY STOCK YAARI AI Scanner")
            .setContentText("Monitoring NSE setups & open signals (no subscription)")
            .setOngoing(true)
            .build()
        startForeground(1001, notification)

        scope.launch {
            while (isActive) {
                if (MarketScannerWorker.isNseMarketOpen()) {
                    MarketScannerWorker.runImmediateScan(applicationContext)
                }
                val intervalMin = ApiConfigStore(applicationContext).scanIntervalMinutes
                delay(intervalMin * 60_000L)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val cfg = ApiConfigStore(context)
            MarketScannerWorker.schedulePeriodic(context, cfg.scanIntervalMinutes)
        }
    }
}
