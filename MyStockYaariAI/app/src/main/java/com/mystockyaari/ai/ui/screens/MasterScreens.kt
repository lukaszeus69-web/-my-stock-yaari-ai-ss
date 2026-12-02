package com.mystockyaari.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mystockyaari.ai.data.local.SignalEntity
import com.mystockyaari.ai.data.model.Quote
import com.mystockyaari.ai.data.model.SignalAction
import com.mystockyaari.ai.data.model.TradeSignal
import com.mystockyaari.ai.engine.*
import com.mystockyaari.ai.ui.DashboardState
import com.mystockyaari.ai.ui.MainViewModel
import com.mystockyaari.ai.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun LiveMarketScreen(state: DashboardState) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            Text("Live Market • NSE & BSE Indices", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Next Weekly Expiry: ${MarketCalendar.nextWeeklyExpiryLabel()}", style = MaterialTheme.typography.bodySmall, color = WaitAmber)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IndexCard("NIFTY 50", state.niftyQuote, Modifier.weight(1f))
                IndexCard("BANK NIFTY", state.bankNiftyQuote, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Text("Market Breadth (Universe)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val adv = state.liveSignals.count { it.action == SignalAction.BUY }
            val dec = state.liveSignals.count { it.action == SignalAction.SELL }
            val neu = state.liveSignals.size - adv - dec
            Text("Bullish: $adv | Bearish: $dec | Neutral/Wait: $neu | Regime: ${state.marketRegime.name}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun IndexAnalysisScreen(title: String, quote: Quote?, signals: List<TradeSignal>) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IndexCard(title, quote, Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Text("Key Index-Linked Setups", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        items(signals.take(6)) { SignalCard(it) }
    }
}

@Composable
fun OptionChainScreen(state: DashboardState) {
    val spot = state.niftyQuote?.ltp ?: 24150.0
    val chain = remember(spot) { OptionsFuturesEngine.buildAnalyticalChain("NIFTY 50", spot, 50) }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            Text("NIFTY Option Chain & Greeks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("PCR: ${chain.pcr} | Max Pain: ${chain.maxPain} | ${if (chain.isEstimatedFromSpot) "BS-Model Estimate (Connect Broker API for Live OI)" else "Live OI"}",
                style = MaterialTheme.typography.bodySmall, color = WaitAmber)
            Spacer(Modifier.height(6.dp))
        }
        items(chain.rows) { r ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Column(Modifier.padding(8.dp)) {
                    Text("Strike ${r.strike} • CE ₹${r.ceLtp} (Δ ${r.ceGreeks.delta}) | PE ₹${r.peLtp} (Δ ${r.peGreeks.delta})", fontWeight = FontWeight.SemiBold)
                    Text("CE OI: ${r.ceOi} | PE OI: ${r.peOi} | IV: ${r.ceIv}% | Theta: ${r.ceGreeks.theta}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun FuturesDashboardScreen(signals: List<TradeSignal>) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            Text("Futures & OI Buildup Dashboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Next Expiry: ${MarketCalendar.nextWeeklyExpiryLabel()}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
        }
        items(signals.take(8)) { s ->
            val buildup = when (s.action) {
                SignalAction.BUY -> "LONG BUILDUP (Trend Bias)"
                SignalAction.SELL -> "SHORT BUILDUP (Trend Bias)"
                else -> "NEUTRAL / CONSOLIDATION"
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Text("${s.symbol}-FUT • ₹${s.currentPrice}", fontWeight = FontWeight.Bold)
                    Text("Structure: $buildup | Confidence: ${s.confidence}%", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun StockSearchScreen(signals: List<TradeSignal>, vm: MainViewModel) {
    var query by remember { mutableStateOf("") }
    val filtered = signals.filter {
        query.isBlank() || it.symbol.contains(query, ignoreCase = true) || it.stockName.contains(query, ignoreCase = true)
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        OutlinedTextField(query, { query = it }, label = { Text("Search NSE/BSE Symbol or Name") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        LazyColumn {
            items(filtered) { SignalCard(it) { s -> vm.openPaperTrade(s) } }
        }
    }
}

@Composable
fun PerformanceAnalyticsScreen(history: List<SignalEntity>) {
    val total = history.size
    val wins = history.count { it.status in listOf("T1_HIT", "T2_HIT", "T3_HIT") }
    val losses = history.count { it.status == "SL_HIT" }
    val closed = wins + losses
    val winRate = if (closed > 0) (wins * 100.0 / closed * 100).roundToInt() / 100.0 else 0.0
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            Text("Performance Analytics & Daily/Weekly Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Total Recorded Signals: $total", fontWeight = FontWeight.Bold)
                    Text("Target Hits: $wins | Stop-Loss Hits: $losses | Active/Other: ${total - closed}")
                    Text("Closed Win Rate: $winRate%", color = BullGreen, fontWeight = FontWeight.Bold)
                    Text("All historical signals are immutable and preserved without modification.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                }
            }
        }
    }
}

@Composable
fun AiAssistantScreen(state: DashboardState, history: List<SignalEntity>) {
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("Ask me about bullish setups, strongest intraday opportunity, NIFTY, BANKNIFTY, or winning/losing signals.") }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("In-App AI Market Assistant (Grounded in App Data)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(question, { question = it }, label = { Text("Ask a market question") }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                answer = AiMarketAssistant.answerQuery(question, state.liveSignals, history, state.niftyQuote, state.bankNiftyQuote)
            }) { Text("Ask AI") }
            OutlinedButton(onClick = {
                answer = AiMarketAssistant.answerQuery("bullish", state.liveSignals, history, state.niftyQuote, state.bankNiftyQuote)
            }) { Text("Bullish Today?") }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Text(answer, modifier = Modifier.padding(12.dp))
        }
    }
}
