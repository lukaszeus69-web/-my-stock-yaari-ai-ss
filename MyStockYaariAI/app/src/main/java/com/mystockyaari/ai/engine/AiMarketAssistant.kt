package com.mystockyaari.ai.engine

import com.mystockyaari.ai.data.local.SignalEntity
import com.mystockyaari.ai.data.model.Quote
import com.mystockyaari.ai.data.model.SignalAction
import com.mystockyaari.ai.data.model.TradeSignal
import com.mystockyaari.ai.data.model.TradeStyle

object AiMarketAssistant {
    fun answerQuery(
        query: String,
        signals: List<TradeSignal>,
        history: List<SignalEntity>,
        nifty: Quote?,
        bankNifty: Quote?
    ): String {
        val q = query.lowercase()
        return when {
            "bullish" in q || "buy" in q -> {
                val buys = signals.filter { it.action == SignalAction.BUY }.sortedByDescending { it.confidence }
                if (buys.isEmpty()) "No confirmed BUY setups right now based on current multi-indicator scans."
                else "Top bullish setups: " + buys.take(5).joinToString("\n") {
                    "• ${it.symbol} (${it.confidence}%): Entry ₹${it.entryLow}-${it.entryHigh}, SL ₹${it.stopLoss}, T1 ₹${it.target1} (${it.reasoning.take(2).joinToString("; ")})"
                }
            }
            "intraday" in q || "strongest" in q -> {
                val intra = signals.filter { it.style == TradeStyle.INTRADAY && (it.action == SignalAction.BUY || it.action == SignalAction.SELL) }
                    .sortedByDescending { it.confidence }
                if (intra.isEmpty()) "No qualifying Intraday setups meet the >=68 confidence threshold right now."
                else "Strongest Intraday setup: ${intra.first().symbol} ${intra.first().action} (${intra.first().confidence}%) at ₹${intra.first().currentPrice}, SL ₹${intra.first().stopLoss}, T1 ₹${intra.first().target1}."
            }
            "banknifty" in q -> {
                if (bankNifty == null) "BANKNIFTY live/delayed quote is not loaded yet. Tap Scan Now on Dashboard."
                else "BANKNIFTY is at ₹${bankNifty.ltp} (${"%.2f".format(bankNifty.changePct)}%) [Source: ${bankNifty.sourceLabel}]."
            }
            "nifty" in q -> {
                if (nifty == null) "NIFTY 50 quote is not loaded yet. Tap Scan Now on Dashboard."
                else "NIFTY 50 is at ₹${nifty.ltp} (${"%.2f".format(nifty.changePct)}%) [Source: ${nifty.sourceLabel}]."
            }
            "winning" in q || "losing" in q || "history" in q -> {
                val wins = history.count { it.status in listOf("T1_HIT", "T2_HIT", "T3_HIT") }
                val losses = history.count { it.status == "SL_HIT" }
                "Recorded Signal History: ${history.size} total signals, $wins target hits, $losses stop-loss hits."
            }
            else -> {
                val active = signals.count { it.action == SignalAction.BUY || it.action == SignalAction.SELL }
                "Current scan has $active actionable BUY/SELL setups out of ${signals.size} tracked symbols. Ask about 'bullish setups', 'intraday', 'NIFTY', 'BANKNIFTY', or 'winning/losing signals'."
            }
        }
    }
}
