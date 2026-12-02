package com.mystockyaari.ai.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mystockyaari.ai.MainActivity
import com.mystockyaari.ai.data.local.ApiConfigStore
import com.mystockyaari.ai.data.model.TradeSignal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NotificationHelper {
    const val CHANNEL_SIGNALS = "confirmed_signals"
    const val CHANNEL_TARGETS_SL = "targets_sl_alerts"
    const val CHANNEL_MARKET = "market_alerts"
    const val CHANNEL_SERVICE = "scanner_service"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val signals = NotificationChannel(
            CHANNEL_SIGNALS,
            "Confirmed Buy/Sell Signals",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when a new BUY or SELL setup is confirmed"
            enableVibration(true)
        }
        val targets = NotificationChannel(
            CHANNEL_TARGETS_SL,
            "Entry, Target & Stop-Loss Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when Entry, Target 1/2/3, Stop-Loss, or Invalidation triggers"
            enableVibration(true)
        }
        val market = NotificationChannel(
            CHANNEL_MARKET,
            "Market & Watchlist Breakouts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Major NIFTY/BANKNIFTY moves and watchlist S/R breakouts"
        }
        val service = NotificationChannel(
            CHANNEL_SERVICE,
            "Background Market Scanner",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps NSE market monitoring active during trading hours"
        }
        nm.createNotificationChannels(listOf(signals, targets, market, service))
    }

    private fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun formatTs(ts: Long): String =
        SimpleDateFormat("dd MMM yyyy HH:mm:ss 'IST'", Locale.ENGLISH).format(Date(ts))

    fun notifySignal(context: Context, sig: TradeSignal, eventTitle: String, channelId: String = CHANNEL_SIGNALS) {
        if (!hasPermission(context)) return
        val cfg = ApiConfigStore(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(context, sig.symbol.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE)

        val body = buildString {
            appendLine("STOCK NAME: ${sig.stockName} (${sig.symbol})")
            appendLine("SIGNAL: ${sig.action.name} (${sig.style.name}) [$eventTitle]")
            appendLine("ENTRY: ₹${sig.entryLow} - ₹${sig.entryHigh}")
            appendLine("STOP LOSS: ₹${sig.stopLoss}")
            appendLine("TARGET 1: ₹${sig.target1}")
            appendLine("TARGET 2: ₹${sig.target2}")
            appendLine("TARGET 3: ₹${sig.target3}")
            appendLine("CURRENT PRICE: ₹${sig.currentPrice}")
            appendLine("RISK/REWARD: 1:${sig.riskReward}")
            appendLine("REASON: ${sig.reasoning.take(3).joinToString("; ")}")
            append("TIMESTAMP: ${formatTs(sig.generatedAt)}")
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("${sig.action.name} ${sig.symbol} • $eventTitle")
            .setContentText("Entry ₹${sig.entryLow}-${sig.entryHigh} | SL ₹${sig.stopLoss} | T1 ₹${sig.target1}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)

        if (!cfg.soundEnabled) builder.setSilent(true)

        NotificationManagerCompat.from(context).notify((sig.symbol + eventTitle).hashCode(), builder.build())
    }

    fun notifyMarketOrWatchlist(context: Context, title: String, message: String) {
        if (!hasPermission(context)) return
        val intent = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(context, title.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL_MARKET)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(title.hashCode(), n)
    }
}
