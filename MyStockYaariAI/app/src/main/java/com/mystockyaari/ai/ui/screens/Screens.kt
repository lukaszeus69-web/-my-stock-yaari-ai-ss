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
import com.mystockyaari.ai.data.local.*
import com.mystockyaari.ai.data.model.*
import com.mystockyaari.ai.ui.DashboardState
import com.mystockyaari.ai.ui.MainViewModel
import com.mystockyaari.ai.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun DisclaimerBanner(provider: DataProviderType) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                "Experimental AI Research Tool • Not SEBI-Registered Advice",
                style = MaterialTheme.typography.labelMedium,
                color = WaitAmber,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Signals may lose money. No auto-trading. Source: ${provider.displayName}" +
                    if (provider.isDelayedOrSample) " [DELAYED/SAMPLE]" else " [LIVE]",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFCBD5E1)
            )
        }
    }
}

@Composable
fun SignalCard(sig: TradeSignal, onPaperTrade: ((TradeSignal) -> Unit)? = null) {
    val badgeColor = when (sig.action) {
        SignalAction.BUY -> BullGreen
        SignalAction.SELL -> BearRed
        SignalAction.WAIT -> WaitAmber
        SignalAction.NO_TRADE -> NeutralSlate
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${sig.symbol} (${sig.style.name})", fontWeight = FontWeight.Bold)
                Text("${sig.action.name} • ${sig.confidence}%", color = badgeColor, fontWeight = FontWeight.Bold)
            }
            Text("LTP: ₹${sig.currentPrice} | Regime: ${sig.regime.name}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            if (sig.action == SignalAction.BUY || sig.action == SignalAction.SELL) {
                Spacer(Modifier.height(4.dp))
                Text("Entry: ₹${sig.entryLow} - ₹${sig.entryHigh} | SL: ₹${sig.stopLoss}", style = MaterialTheme.typography.bodySmall)
                Text("T1: ₹${sig.target1} | T2: ₹${sig.target2} | T3: ₹${sig.target3}", style = MaterialTheme.typography.bodySmall, color = BullGreen)
                Text("R:R 1:${sig.riskReward} | Suggested Qty: ${sig.positionQty}", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(4.dp))
            Text("Reason: ${sig.reasoning.joinToString("; ")}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
            if (onPaperTrade != null && (sig.action == SignalAction.BUY || sig.action == SignalAction.SELL)) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { onPaperTrade(sig) }) { Text("Paper Trade (${sig.positionQty} qty)") }
            }
        }
    }
}

@Composable
fun DashboardScreen(state: DashboardState, vm: MainViewModel) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item { DisclaimerBanner(state.providerType) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IndexCard("NIFTY 50", state.niftyQuote, Modifier.weight(1f))
                IndexCard("BANK NIFTY", state.bankNiftyQuote, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (state.isMarketOpen) "NSE Market: OPEN" else "NSE Market: CLOSED",
                    color = if (state.isMarketOpen) BullGreen else WaitAmber,
                    fontWeight = FontWeight.Bold
                )
                Button(onClick = { vm.refreshAll() }, enabled = !state.isScanning) {
                    Text(if (state.isScanning) "Scanning..." else "Scan Now")
                }
            }
            state.lastScanError?.let { Text(it, color = BearRed, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
            Text("Active Qualifying Setups", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        val qualified = state.liveSignals.filter { it.action == SignalAction.BUY || it.action == SignalAction.SELL }
        if (qualified.isEmpty()) {
            item { Text("No high-confidence setups right now (NO TRADE).", color = NeutralSlate, modifier = Modifier.padding(8.dp)) }
        } else {
            items(qualified) { SignalCard(it) { s -> vm.openPaperTrade(s) } }
        }
    }
}

@Composable
fun IndexCard(title: String, q: Quote?, modifier: Modifier = Modifier) {
    Card(colors = CardDefaults.cardColors(containerColor = CardSurface), modifier = modifier) {
        Column(Modifier.padding(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
            Text(if (q != null) "₹${(q.ltp * 100).roundToInt() / 100.0}" else "Loading...", fontWeight = FontWeight.Bold)
            if (q != null) {
                val c = if (q.change >= 0) BullGreen else BearRed
                Text("${(q.changePct * 100).roundToInt() / 100.0}%", color = c, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun SignalsListScreen(title: String, signals: List<TradeSignal>, vm: MainViewModel) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(signals) { SignalCard(it) { s -> vm.openPaperTrade(s) } }
    }
}

@Composable
fun OptionsScreen(setups: List<OptionsSetup>) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item { Text("NIFTY & BANKNIFTY Index Bias (Experimental)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(setups) { opt ->
            Card(colors = CardDefaults.cardColors(containerColor = CardSurface), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${opt.indexName} • Spot ₹${(opt.spotPrice * 100).roundToInt() / 100.0}", fontWeight = FontWeight.Bold)
                    Text("Bias: ${opt.bias} | Strike: ${opt.suggestedStrike}", color = WaitAmber)
                    Text("ATR: ${(opt.atrPoints * 100).roundToInt() / 100.0} | S: ₹${(opt.support * 100).roundToInt() / 100.0} | R: ₹${(opt.resistance * 100).roundToInt() / 100.0}", style = MaterialTheme.typography.bodySmall)
                    Text(opt.reasoning, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
                }
            }
        }
    }
}

@Composable
fun WatchlistScreen(itemsList: List<WatchlistEntity>, vm: MainViewModel) {
    var sym by remember { mutableStateOf("") }
    var sup by remember { mutableStateOf("") }
    var res by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("Personal Watchlist & S/R Alerts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(sym, { sym = it }, label = { Text("NSE Symbol") }, modifier = Modifier.weight(1f))
            OutlinedTextField(sup, { sup = it }, label = { Text("Support") }, modifier = Modifier.weight(1f))
            OutlinedTextField(res, { res = it }, label = { Text("Resist") }, modifier = Modifier.weight(1f))
        }
        Button(onClick = { vm.addToWatchlist(sym, sup.toDoubleOrNull(), res.toDoubleOrNull()); sym = "" }, modifier = Modifier.padding(vertical = 6.dp)) {
            Text("Add Alert")
        }
        LazyColumn {
            items(itemsList) { w ->
                Card(colors = CardDefaults.cardColors(containerColor = CardSurface), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(w.symbol, fontWeight = FontWeight.Bold)
                            Text("Support: ${w.supportAlert ?: "-"} | Resistance: ${w.resistanceAlert ?: "-"}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { vm.removeFromWatchlist(w.symbol) }) { Text("Remove", color = BearRed) }
                    }
                }
            }
        }
    }
}

@Composable
fun PortfolioScreen(positions: List<PortfolioPositionEntity>, vm: MainViewModel) {
    val dashboard by vm.state.collectAsState()
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item { Text("Paper Trading Portfolio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        dashboard.paperTradeMessage?.let { message ->
            item { Text(message, color = if (message.startsWith("Could not")) BearRed else WaitAmber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp)) }
        }
        if (positions.isEmpty()) {
            item { Text("No paper trades yet. Tap 'Paper Trade' on any BUY/SELL signal.", color = NeutralSlate) }
        } else {
            items(positions) { p ->
                Card(colors = CardDefaults.cardColors(containerColor = CardSurface), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${p.symbol} • ${p.action} x ${p.quantity} @ ₹${p.entryPrice}", fontWeight = FontWeight.Bold)
                        Text("SL ₹${p.stopLoss} | T1 ₹${p.target1} | Status: ${if (p.isOpen) "OPEN" else "CLOSED P&L ₹${p.closedPnl}"}", style = MaterialTheme.typography.bodySmall)
                        if (p.isOpen) {
                            TextButton(onClick = { vm.closePaperTradeAtLatestPrice(p) }) { Text("Close at latest valid LTP (Paper)") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SignalHistoryScreen(history: List<SignalEntity>, backtest: BacktestSummary?, vm: MainViewModel) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Backtest & Permanent History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Button(onClick = { vm.runBacktest() }) { Text("Run Backtest") }
            }
            backtest?.let { b ->
                Card(colors = CardDefaults.cardColors(containerColor = CardSurface), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Out-of-Sample Backtest (${b.totalTrades} trades)", fontWeight = FontWeight.Bold)
                        Text("Win Rate: ${b.winRatePct}% | Profit Factor: ${b.profitFactor} | Max DD: ${b.maxDrawdownPct}%", style = MaterialTheme.typography.bodySmall)
                        Text("T1: ${b.t1HitRatePct}% | T2: ${b.t2HitRatePct}% | T3: ${b.t3HitRatePct}% | SL: ${b.slHitRatePct}%", style = MaterialTheme.typography.bodySmall)
                        Text("Net PnL: ₹${b.netTotalPnl} (Costs: ₹${b.totalCostsPaid})", style = MaterialTheme.typography.bodySmall, color = if (b.netTotalPnl >= 0) BullGreen else BearRed)
                        Text(b.note, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                    }
                }
            }
        }
        items(history) { e ->
            Card(colors = CardDefaults.cardColors(containerColor = CardSurface), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Text("${e.symbol} • ${e.action} [${e.status}] (${e.confidence}%)", fontWeight = FontWeight.Bold)
                    Text("Entry ₹${e.entryLow}-${e.entryHigh} | SL ₹${e.stopLoss} | T1 ₹${e.target1}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val cfg = vm.config
    var selected by remember { mutableStateOf(cfg.providerType) }
    var apiKey by remember { mutableStateOf(cfg.apiKey) }
    var token by remember { mutableStateOf(cfg.accessToken) }
    var kotakBaseUrl by remember { mutableStateOf(cfg.kotakBaseUrl) }
    var fallbackProvider by remember { mutableStateOf(cfg.fallbackProviderType) }
    var autoFailover by remember { mutableStateOf(cfg.autoFailoverEnabled) }
    var interval by remember { mutableStateOf(cfg.scanIntervalMinutes.toString()) }
    var capital by remember { mutableStateOf(cfg.capitalInr.toInt().toString()) }
    var riskPct by remember { mutableStateOf((cfg.maxRiskPct * 100).toString()) }
    var notifySignals by remember { mutableStateOf(cfg.notifyConfirmedSignals) }
    var notifyTargets by remember { mutableStateOf(cfg.notifyTargetsAndSl) }
    var sound by remember { mutableStateOf(cfg.soundEnabled) }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            Text("API Provider & Risk Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            DataProviderType.entries.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    RadioButton(selected = selected == p, onClick = { selected = p })
                    Column(Modifier.padding(start = 6.dp)) {
                        Text(p.displayName, fontWeight = FontWeight.SemiBold)
                        Text(p.costNote, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                    }
                }
            }
            OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API Key (Broker)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(token, { token = it }, label = { Text("Access Token (Broker)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(kotakBaseUrl, { kotakBaseUrl = it }, label = { Text("Kotak Neo Base URL (from tradeApiValidate)") }, modifier = Modifier.fillMaxWidth())
            Text("Fallback Provider", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            DataProviderType.entries.filter { it != DataProviderType.KOTAK_NEO && it != DataProviderType.SAMPLE_OFFLINE }.forEach { p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    RadioButton(selected = fallbackProvider == p, onClick = { fallbackProvider = p })
                    Text(p.displayName, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(autoFailover, { autoFailover = it })
                Text("Automatically use fallback provider when primary fails")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(interval, { interval = it }, label = { Text("Scan Min (>=15)") }, modifier = Modifier.weight(1f))
                OutlinedTextField(capital, { capital = it }, label = { Text("Capital ₹") }, modifier = Modifier.weight(1f))
                OutlinedTextField(riskPct, { riskPct = it }, label = { Text("Risk %") }, modifier = Modifier.weight(1f))
            }
            Row { Checkbox(notifySignals, { notifySignals = it }); Text("Notify New Buy/Sell Signals", Modifier.padding(top = 12.dp)) }
            Row { Checkbox(notifyTargets, { notifyTargets = it }); Text("Notify Entry/Target/SL Hits", Modifier.padding(top = 12.dp)) }
            Row { Checkbox(sound, { sound = it }); Text("Notification Sound", Modifier.padding(top = 12.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    vm.updateSettings(
                        selected, apiKey, token,
                        interval.toIntOrNull() ?: 15,
                        capital.toDoubleOrNull() ?: 100000.0,
                        (riskPct.toDoubleOrNull() ?: 1.0) / 100.0,
                        notifySignals, notifyTargets, sound,
                        kotakBaseUrl, fallbackProvider, autoFailover
                    )
                }) { Text("Save & Scan") }
                OutlinedButton(onClick = { vm.sendTestNotification() }) { Text("Test Alert") }
                OutlinedButton(onClick = { vm.startForegroundMonitor() }) { Text("Start Live Monitor") }
            }
        }
    }
}
