import unittest
from options_futures import black_scholes_greeks, OptionChainRow, compute_pcr_and_max_pain, classify_futures_oi
from backtester import generate_synthetic_nse_ohlcv
from strategies_8 import run_all_8_strategies

class TestMasterSuite(unittest.TestCase):
    def test_black_scholes_call_put_parity_bounds(self):
        ce = black_scholes_greeks(spot=24000, strike=24000, t_years=7/365.0, r=0.07, iv=0.14, is_call=True)
        pe = black_scholes_greeks(spot=24000, strike=24000, t_years=7/365.0, r=0.07, iv=0.14, is_call=False)
        self.assertGreater(ce.delta, 0.45)
        self.assertLess(pe.delta, -0.40)
        self.assertAlmostEqual(ce.delta - pe.delta, 1.0, places=3)
        self.assertLess(ce.theta, 0.0)
        self.assertGreater(ce.vega, 0.0)

    def test_pcr_and_max_pain(self):
        chain = [
            OptionChainRow(23900, 100000, 250000, 10000, 30000, 14.0, 14.5, 180.0, 70.0),
            OptionChainRow(24000, 220000, 260000, 25000, 40000, 13.5, 13.8, 120.0, 110.0),
            OptionChainRow(24100, 300000, 120000, 50000, 10000, 13.8, 14.2, 65.0, 175.0),
        ]
        res = compute_pcr_and_max_pain(chain)
        self.assertAlmostEqual(res["pcr"], 630000 / 620000, places=2)
        self.assertEqual(res["max_pain"], 24000)

    def test_futures_oi_classification(self):
        self.assertEqual(classify_futures_oi(1.2, 5.4), "LONG_BUILDUP")
        self.assertEqual(classify_futures_oi(-1.1, 4.0), "SHORT_BUILDUP")
        self.assertEqual(classify_futures_oi(0.8, -3.2), "SHORT_COVERING")
        self.assertEqual(classify_futures_oi(-0.9, -2.5), "LONG_UNWINDING")

    def test_all_8_strategies_execute(self):
        df = generate_synthetic_nse_ohlcv(seed=77, n_bars=200, start_price=24000.0)
        res = run_all_8_strategies("NIFTY", df)
        self.assertEqual(set(res.keys()), {"INTRADAY", "SWING", "BREAKOUT", "MOMENTUM", "REVERSAL", "FUTURES", "OPTIONS", "INDEX"})

if __name__ == "__main__":
    unittest.main(verbosity=2)
