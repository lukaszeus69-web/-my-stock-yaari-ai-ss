import numpy as np
import pandas as pd
from signal_engine import analyze_symbol

def generate_synthetic_nse_ohlcv(seed: int, n_bars: int = 450, start_price: float = 1500.0) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    # Multi-regime price series (trending up, choppy, trending down) to test all conditions without survivorship bias
    returns = np.zeros(n_bars)
    for i in range(n_bars):
        phase = (i // 75) % 4
        if phase == 0:
            returns[i] = rng.normal(0.0022, 0.011)   # bull trend
        elif phase == 1:
            returns[i] = rng.normal(0.0, 0.008)      # sideways
        elif phase == 2:
            returns[i] = rng.normal(-0.0020, 0.012)  # bear trend
        else:
            returns[i] = rng.normal(0.0015, 0.013)   # recovery

    close = start_price * np.exp(np.cumsum(returns))
    open_px = np.roll(close, 1)
    open_px[0] = start_price
    spread = np.abs(rng.normal(0.007, 0.003, n_bars)) * close
    high = np.maximum(open_px, close) + spread * rng.uniform(0.3, 1.0, n_bars)
    low = np.minimum(open_px, close) - spread * rng.uniform(0.3, 1.0, n_bars)
    base_vol = 500000
    vol_mult = np.where(np.abs(returns) > 0.015, rng.uniform(1.6, 2.8, n_bars), rng.uniform(0.7, 1.3, n_bars))
    volume = (base_vol * vol_mult).astype(int)

    idx = pd.date_range("2025-01-01", periods=n_bars, freq="B")
    return pd.DataFrame({"open": open_px, "high": high, "low": low, "close": close, "volume": volume}, index=idx)

def run_walk_forward_backtest(
    universe_dfs: dict,
    capital: float = 100000.0,
    max_risk_pct: float = 0.01,
    slippage_pct: float = 0.0005,
    brokerage_per_order: float = 20.0,
    statutory_pct: float = 0.0005,
    in_sample_ratio: float = 0.60,
):
    trades = []
    for symbol, df in universe_dfs.items():
        split_idx = int(len(df) * in_sample_ratio)
        # Strict out-of-sample evaluation only on [split_idx:]
        i = max(65, split_idx)
        while i < len(df) - 5:
            # Strict causal slice: only bars up to i (no look-ahead)
            window = df.iloc[: i + 1]
            sig = analyze_symbol(symbol, window, style="SWING", capital=capital, max_risk_pct=max_risk_pct)
            if sig.action in ("BUY", "SELL") and sig.position_qty > 0:
                entry = sig.current_price * (1.0 + slippage_pct if sig.action == "BUY" else 1.0 - slippage_pct)
                qty = sig.position_qty
                sl = sig.stop_loss
                t1, t2, t3 = sig.target_1, sig.target_2, sig.target_3

                outcome = "EXPIRY"
                exit_px = float(df["close"].iloc[min(i + 10, len(df) - 1)])
                exit_bar = min(i + 10, len(df) - 1)
                t1_hit = t2_hit = t3_hit = sl_hit = False

                for j in range(i + 1, min(i + 11, len(df))):
                    bar_h = float(df["high"].iloc[j])
                    bar_l = float(df["low"].iloc[j])
                    if sig.action == "BUY":
                        if bar_l <= sl:
                            sl_hit = True
                            exit_px = sl * (1.0 - slippage_pct)
                            outcome = "SL"
                            exit_bar = j
                            break
                        if bar_h >= t3:
                            t1_hit = t2_hit = t3_hit = True
                            exit_px = t3
                            outcome = "T3"
                            exit_bar = j
                            break
                        if bar_h >= t2:
                            t1_hit = t2_hit = True
                        elif bar_h >= t1:
                            t1_hit = True
                    else:
                        if bar_h >= sl:
                            sl_hit = True
                            exit_px = sl * (1.0 + slippage_pct)
                            outcome = "SL"
                            exit_bar = j
                            break
                        if bar_l <= t3:
                            t1_hit = t2_hit = t3_hit = True
                            exit_px = t3
                            outcome = "T3"
                            exit_bar = j
                            break
                        if bar_l <= t2:
                            t1_hit = t2_hit = True
                        elif bar_l <= t1:
                            t1_hit = True

                if outcome == "EXPIRY":
                    if t2_hit:
                        exit_px = t2
                        outcome = "T2"
                    elif t1_hit:
                        exit_px = t1
                        outcome = "T1"

                gross_pnl = (exit_px - entry) * qty if sig.action == "BUY" else (entry - exit_px) * qty
                turnover = (entry + exit_px) * qty
                costs = 2 * brokerage_per_order + turnover * statutory_pct
                net_pnl = gross_pnl - costs
                trades.append({
                    "symbol": symbol,
                    "action": sig.action,
                    "entry": round(entry, 2),
                    "exit": round(exit_px, 2),
                    "qty": qty,
                    "outcome": outcome,
                    "t1_hit": t1_hit,
                    "t2_hit": t2_hit,
                    "t3_hit": t3_hit,
                    "sl_hit": sl_hit,
                    "net_pnl": round(net_pnl, 2),
                    "costs": round(costs, 2),
                })
                i = exit_bar + 1
            else:
                i += 1

    if not trades:
        return {"total_trades": 0}

    tdf = pd.DataFrame(trades)
    wins = tdf[tdf["net_pnl"] > 0]
    losses = tdf[tdf["net_pnl"] <= 0]
    equity = capital + tdf["net_pnl"].cumsum()
    peak = equity.cummax()
    drawdown = (equity - peak) / peak
    max_dd_pct = float(drawdown.min() * 100.0)

    gross_win = float(wins["net_pnl"].sum()) if len(wins) else 0.0
    gross_loss = float(abs(losses["net_pnl"].sum())) if len(losses) else 0.0
    profit_factor = round(gross_win / gross_loss, 2) if gross_loss > 0 else float("inf")

    return {
        "total_trades": int(len(tdf)),
        "win_rate_pct": round(len(wins) / len(tdf) * 100.0, 2),
        "profit_factor": profit_factor,
        "avg_profit": round(float(wins["net_pnl"].mean()), 2) if len(wins) else 0.0,
        "avg_loss": round(float(losses["net_pnl"].mean()), 2) if len(losses) else 0.0,
        "max_drawdown_pct": round(max_dd_pct, 2),
        "t1_hit_rate_pct": round(float(tdf["t1_hit"].mean() * 100.0), 2),
        "t2_hit_rate_pct": round(float(tdf["t2_hit"].mean() * 100.0), 2),
        "t3_hit_rate_pct": round(float(tdf["t3_hit"].mean() * 100.0), 2),
        "sl_hit_rate_pct": round(float(tdf["sl_hit"].mean() * 100.0), 2),
        "net_total_pnl": round(float(tdf["net_pnl"].sum()), 2),
        "total_costs_paid": round(float(tdf["costs"].sum()), 2),
        "ending_equity": round(float(equity.iloc[-1]), 2),
    }

if __name__ == "__main__":
    symbols = ["RELIANCE", "TCS", "HDFCBANK", "INFY", "ICICIBANK", "SBIN", "BHARTIARTL", "LT", "AXISBANK", "TATAMOTORS"]
    universe = {sym: generate_synthetic_nse_ohlcv(seed=100 + idx, n_bars=450, start_price=800 + idx * 220) for idx, sym in enumerate(symbols)}
    summary = run_walk_forward_backtest(universe)
    print("OUT-OF-SAMPLE BACKTEST SUMMARY (SYNTHETIC MULTI-REGIME BENCHMARK):")
    for k, v in summary.items():
        print(f"  {k}: {v}")
