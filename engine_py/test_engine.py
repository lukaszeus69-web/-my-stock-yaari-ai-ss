import unittest
import numpy as np
import pandas as pd
from indicators import rsi, macd, ema, atr, supertrend, adx, bollinger_bands, vwap
from signal_engine import analyze_symbol
from backtester import generate_synthetic_nse_ohlcv, run_walk_forward_backtest

class TestStockYaariEngine(unittest.TestCase):
    def test_insufficient_data_returns_no_trade(self):
        df = generate_synthetic_nse_ohlcv(seed=1, n_bars=30)
        sig = analyze_symbol("TEST", df)
        self.assertEqual(sig.action, "NO TRADE")
        self.assertEqual(sig.position_qty, 0)

    def test_choppy_market_returns_no_trade(self):
        # Construct flat/choppy series with ADX < 18
        n = 120
        idx = pd.date_range("2025-01-01", periods=n, freq="B")
        osc = 1000.0 + np.sin(np.arange(n) * 0.8) * 5.0
        df = pd.DataFrame({
            "open": osc,
            "high": osc + 2.0,
            "low": osc - 2.0,
            "close": osc,
            "volume": np.full(n, 100000),
        }, index=idx)
        sig = analyze_symbol("CHOPPY", df)
        self.assertEqual(sig.action, "NO TRADE")
        self.assertEqual(sig.regime, "SIDEWAYS_CHOPPY")

    def test_strong_uptrend_buy_signal_and_risk_math(self):
        n = 150
        idx = pd.date_range("2025-01-01", periods=n, freq="B")
        base = np.linspace(1000, 1450, n)
        vol = np.full(n, 500000)
        vol[-1] = 1200000
        df = pd.DataFrame({
            "open": base - 2.0,
            "high": base + 5.0,
            "low": base - 4.0,
            "close": base + 3.0,
            "volume": vol,
        }, index=idx)
        sig = analyze_symbol("BULLTEST", df, capital=100000.0, max_risk_pct=0.01)
        self.assertEqual(sig.action, "BUY")
        self.assertGreaterEqual(sig.confidence, 68)
        self.assertLess(sig.stop_loss, sig.current_price)
        self.assertGreater(sig.target_1, sig.current_price)
        self.assertGreater(sig.target_2, sig.target_1)
        self.assertGreater(sig.target_3, sig.target_2)
        self.assertGreater(sig.position_qty, 0)
        self.assertLessEqual(sig.position_qty * (sig.current_price - sig.stop_loss), 1000.0 + sig.current_price)

    def test_backtest_runs_out_of_sample(self):
        universe = {
            "RELIANCE": generate_synthetic_nse_ohlcv(101, 450, 2400.0),
            "TCS": generate_synthetic_nse_ohlcv(102, 450, 3600.0),
            "HDFCBANK": generate_synthetic_nse_ohlcv(103, 450, 1600.0),
        }
        res = run_walk_forward_backtest(universe)
        self.assertGreater(res["total_trades"], 0)
        self.assertIn("profit_factor", res)
        self.assertIn("max_drawdown_pct", res)

if __name__ == "__main__":
    unittest.main(verbosity=2)
