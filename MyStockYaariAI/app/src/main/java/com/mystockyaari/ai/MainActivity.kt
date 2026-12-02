package com.mystockyaari.ai

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mystockyaari.ai.data.model.SignalAction
import com.mystockyaari.ai.data.model.TradeStyle
import com.mystockyaari.ai.ui.MainViewModel
import com.mystockyaari.ai.ui.screens.*
import com.mystockyaari.ai.ui.theme.MyStockYaariTheme

class MainActivity : ComponentActivity() {
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            var darkTheme by remember { mutableStateOf(true) }
            MyStockYaariTheme(darkTheme = darkTheme) {
                val vm: MainViewModel = viewModel()
                val state by vm.state.collectAsState()
                val history by vm.signalHistory.collectAsState()
                val watchlist by vm.watchlist.collectAsState()
                val portfolio by vm.portfolio.collectAsState()

                val tabs = listOf(
                    "Home", "Live Market", "All Signals", "Intraday", "Swing",
                    "NIFTY", "BANKNIFTY", "F&O", "Option Chain", "Futures",
                    "Search", "Watchlists", "Portfolio", "Active", "History",
                    "Backtest", "Analytics", "AI Assistant", "Settings"
                )
                var selectedTab by remember { mutableIntStateOf(0) }

                Scaffold(
                    topBar = {
                        Column {
                            TopAppBar(
                                title = { Text("MY STOCK YAARI AI") },
                                actions = {
                                    TextButton(onClick = { darkTheme = !darkTheme }) {
                                        Text(if (darkTheme) "Light" else "Dark")
                                    }
                                }
                            )
                            ScrollableTabRow(selectedTabIndex = selectedTab) {
                                tabs.forEachIndexed { idx, label ->
                                    Tab(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        text = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        when (selectedTab) {
                            0 -> DashboardScreen(state, vm)
                            1 -> LiveMarketScreen(state)
                            2 -> SignalsListScreen("All Stock Signals", state.liveSignals, vm)
                            3 -> SignalsListScreen("Intraday Recommendations", state.liveSignals.filter { it.style == TradeStyle.INTRADAY }, vm)
                            4 -> SignalsListScreen("Swing Recommendations", state.liveSignals.filter { it.style == TradeStyle.SWING }, vm)
                            5 -> IndexAnalysisScreen("NIFTY 50 Analysis", state.niftyQuote, state.liveSignals)
                            6 -> IndexAnalysisScreen("BANKNIFTY Analysis", state.bankNiftyQuote, state.liveSignals)
                            7 -> OptionsScreen(state.optionsSetups)
                            8 -> OptionChainScreen(state)
                            9 -> FuturesDashboardScreen(state.liveSignals)
                            10 -> StockSearchScreen(state.liveSignals, vm)
                            11 -> WatchlistScreen(watchlist, vm)
                            12 -> PortfolioScreen(portfolio, vm)
                            13 -> SignalsListScreen("Active Recommendations", state.liveSignals.filter { it.action == SignalAction.BUY || it.action == SignalAction.SELL }, vm)
                            14 -> SignalHistoryScreen(history, state.backtestSummary, vm)
                            15 -> SignalHistoryScreen(history, state.backtestSummary, vm)
                            16 -> PerformanceAnalyticsScreen(history)
                            17 -> AiAssistantScreen(state, history)
                            18 -> SettingsScreen(vm)
                        }
                    }
                }
            }
        }
    }
}
