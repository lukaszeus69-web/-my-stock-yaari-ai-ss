from typing import Dict
import pandas as pd
from signal_engine import analyze_symbol, TradeSignal
from indicators import ema, rsi, adx, bollinger_bands, atr

def run_all_8_strategies(symbol: str, df: pd.DataFrame, capital: float = 100000.0, risk_pct: float = 0.01) -> Dict[str, TradeSignal]:
    out = {}
    out["INTRADAY"] = analyze_symbol(symbol, df, style="INTRADAY", capital=capital, max_risk_pct=risk_pct)
    out["SWING"] = analyze_symbol(symbol, df, style="SWING", capital=capital, max_risk_pct=risk_pct)
    # Strategy-tagged variants using deterministic indicator filters
    close = df["close"]
    px = float(close.iloc[-1])
    bb_u, _, bb_l, bw = bollinger_bands(close, 20, 2.0)
    rsi_v = float(rsi(close, 14).iloc[-1])
    adx_v, _, _ = adx(df, 14)

    # Breakout: BB squeeze/expansion + volume
    brk = analyze_symbol(symbol, df, style="BREAKOUT", capital=capital, max_risk_pct=risk_pct)
    if px <= float(bb_u.iloc[-1]) * 0.995 and brk.action == "BUY":
        brk.action = "WAIT"
        brk.reasoning.append("Awaiting upper Bollinger breakout confirmation")
    out["BREAKOUT"] = brk

    # Momentum: ADX >= 25
    mom = analyze_symbol(symbol, df, style="MOMENTUM", capital=capital, max_risk_pct=risk_pct)
    if float(adx_v.iloc[-1]) < 25.0 and mom.action in ("BUY", "SELL"):
        mom.action = "WAIT"
        mom.reasoning.append("Momentum filter: ADX < 25")
    out["MOMENTUM"] = mom

    # Reversal: RSI extreme mean-reversion
    rev = analyze_symbol(symbol, df, style="REVERSAL", capital=capital, max_risk_pct=risk_pct)
    if rsi_v < 30.0 and px > float(bb_l.iloc[-1]):
        rev.action = "BUY"
        rev.reasoning.append(f"Oversold RSI ({rsi_v:.1f}) mean-reversion")
    elif rsi_v > 70.0 and px < float(bb_u.iloc[-1]):
        rev.action = "SELL"
        rev.reasoning.append(f"Overbought RSI ({rsi_v:.1f}) mean-reversion")
    else:
        rev.action = "NO TRADE"
    out["REVERSAL"] = rev

    out["FUTURES"] = analyze_symbol(symbol + "-FUT", df, style="FUTURES", capital=capital, max_risk_pct=risk_pct)
    out["OPTIONS"] = analyze_symbol(symbol + "-OPT", df, style="OPTIONS", capital=capital, max_risk_pct=risk_pct)
    out["INDEX"] = analyze_symbol(symbol, df, style="INDEX", capital=capital, max_risk_pct=risk_pct)
    return out
