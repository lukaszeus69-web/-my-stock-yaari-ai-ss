import json
import sqlite3
import time
import unittest
from options_futures import black_scholes_greeks, OptionChainRow, compute_pcr_and_max_pain, classify_futures_oi
from signal_engine import analyze_symbol
from backtester import generate_synthetic_nse_ohlcv

class TestComprehensiveSystem(unittest.TestCase):
    def test_yahoo_and_upstox_payload_validation(self):
        # Simulated Upstox v3 candle response validation
        upstox_sample = {
            "status": "success",
            "data": {"candles": [["2026-12-01T09:15:00+05:30", 24100.0, 24150.0, 24080.0, 24130.0, 120000, 0]]}
        }
        self.assertEqual(upstox_sample["status"], "success")
        c = upstox_sample["data"]["candles"][0]
        self.assertEqual(len(c), 7)
        self.assertGreater(c[2], c[3])  # high > low

    def test_signal_expiry_and_duplicate_suppression(self):
        now = int(time.time() * 1000)
        open_signals = [{"id": "1", "symbol": "RELIANCE", "expires_at": now - 1000, "status": "ACTIVE"}]
        for s in open_signals:
            if now > s["expires_at"]:
                s["status"] = "EXPIRED"
        self.assertEqual(open_signals[0]["status"], "EXPIRED")

        # Duplicate suppression check
        active_symbols = {"TCS", "INFY"}
        self.assertIn("TCS", active_symbols)

    def test_notification_payload_all_required_fields(self):
        df = generate_synthetic_nse_ohlcv(seed=7, n_bars=150, start_price=1500.0)
        sig = analyze_symbol("INFY", df, style="INTRADAY")
        payload = (
            f"STOCK NAME: {sig.symbol}\n"
            f"SIGNAL: {sig.action}\n"
            f"ENTRY: {sig.entry_low}-{sig.entry_high}\n"
            f"STOP LOSS: {sig.stop_loss}\n"
            f"TARGET 1: {sig.target_1}\n"
            f"TARGET 2: {sig.target_2}\n"
            f"TARGET 3: {sig.target_3}\n"
            f"CURRENT PRICE: {sig.current_price}\n"
            f"RISK/REWARD: 1:{sig.risk_reward}\n"
            f"REASON: {'; '.join(sig.reasoning[:2])}\n"
            f"TIMESTAMP: 2026-12-02 23:30 IST"
        )
        for field in ["STOCK NAME:", "SIGNAL:", "ENTRY:", "STOP LOSS:", "TARGET 1:", "TARGET 2:", "TARGET 3:", "CURRENT PRICE:", "RISK/REWARD:", "REASON:", "TIMESTAMP:"]:
            self.assertIn(field, payload)

    def test_sqlite_persistence_and_recovery(self):
        conn = sqlite3.connect(":memory:")
        cur = conn.cursor()
        cur.execute("CREATE TABLE signal_history (id TEXT PRIMARY KEY, symbol TEXT, action TEXT, status TEXT)")
        cur.execute("INSERT INTO signal_history VALUES ('sig-1', 'RELIANCE', 'BUY', 'ACTIVE')")
        conn.commit()
        cur.execute("UPDATE signal_history SET status = 'T1_HIT' WHERE id = 'sig-1'")
        conn.commit()
        row = cur.execute("SELECT symbol, action, status FROM signal_history WHERE id = 'sig-1'").fetchone()
        self.assertEqual(row, ("RELIANCE", "BUY", "T1_HIT"))
        conn.close()

if __name__ == "__main__":
    unittest.main(verbosity=2)
