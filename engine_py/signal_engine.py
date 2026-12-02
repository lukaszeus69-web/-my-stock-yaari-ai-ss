from dataclasses import dataclass
from typing import List, Optional
import numpy as np
import pandas as pd
from indicators import (
    ema, rsi, macd, bollinger_bands, atr, vwap, supertrend, adx, support_resistance
)

@dataclass
class TradeSignal:
    symbol: str
    action: str          # BUY, SELL, WAIT, NO TRADE
    style: str           # INTRADAY, SWING
    current_price: float
    entry_low: float
    entry_high: float
    stop_loss: float
    target_1: float
    target_2: float
    target_3: float
    risk_reward: float
    confidence: int      # 0..100
    regime: str          # TRENDING_BULL, TRENDING_BEAR, SIDEWAYS_CHOPPY, HIGH_VOLATILITY
    position_qty: int
    reasoning: List[str]

def analyze_symbol(
    symbol: str,
    df: pd.DataFrame,
    style: str = "INTRADAY",
    capital: float = 100000.0,
    max_risk_pct: float = 0.01,
    market_regime_hint: Optional[str] = None,
) -> TradeSignal:
    if len(df) < 60:
        px = float(df["close"].iloc[-1]) if len(df) else 0.0
        return TradeSignal(symbol, "NO TRADE", style, px, px, px, px, px, px, px, 0.0, 0, "INSUFFICIENT_DATA", 0, ["Insufficient historical bars (< 60)"])

    close = df["close"]
    vol = df["volume"]
    px = float(close.iloc[-1])

    e9 = float(ema(close, 9).iloc[-1])
    e20 = float(ema(close, 20).iloc[-1])
    e50 = float(ema(close, 50).iloc[-1])
    e200 = float(ema(close, min(200, len(df))).iloc[-1])

    rsi_val = float(rsi(close, 14).iloc[-1])
    macd_l, sig_l, hist_l = macd(close)
    macd_curr, sig_curr, hist_curr = float(macd_l.iloc[-1]), float(sig_l.iloc[-1]), float(hist_l.iloc[-1])
    hist_prev = float(hist_l.iloc[-2])

    bb_u, bb_m, bb_l, bb_bw = bollinger_bands(close, 20, 2.0)
    vwap_val = float(vwap(df, 20).iloc[-1])
    st_val, st_dir = supertrend(df, 10, 3.0)
    st_curr_dir = int(st_dir.iloc[-1])
    adx_val, p_di, m_di = adx(df, 14)
    adx_curr, pdi_curr, mdi_curr = float(adx_val.iloc[-1]), float(p_di.iloc[-1]), float(m_di.iloc[-1])
    atr_curr = float(atr(df, 14).iloc[-1])
    if atr_curr <= 0 or np.isnan(atr_curr):
        atr_curr = px * 0.01

    avg_vol_20 = float(vol.iloc[-21:-1].mean()) if len(vol) > 21 else float(vol.mean())
    rvol = float(vol.iloc[-1]) / avg_vol_20 if avg_vol_20 > 0 else 1.0

    sup, res = support_resistance(df.iloc[:-1], lookback=20)
    candle_body = float(df["close"].iloc[-1] - df["open"].iloc[-1])
    candle_range = float(df["high"].iloc[-1] - df["low"].iloc[-1])
    upper_wick = float(df["high"].iloc[-1] - max(df["close"].iloc[-1], df["open"].iloc[-1]))
    lower_wick = float(min(df["close"].iloc[-1], df["open"].iloc[-1]) - df["low"].iloc[-1])

    # Market Regime Detection
    if market_regime_hint:
        regime = market_regime_hint
    elif adx_curr < 18.0:
        regime = "SIDEWAYS_CHOPPY"
    elif (atr_curr / px) > 0.035:
        regime = "HIGH_VOLATILITY"
    elif e20 > e50 and pdi_curr > mdi_curr:
        regime = "TRENDING_BULL"
    elif e20 < e50 and mdi_curr > pdi_curr:
        regime = "TRENDING_BEAR"
    else:
        regime = "SIDEWAYS_CHOPPY"

    bull_score = 0
    bear_score = 0
    reasons = []

    # 1. EMA Trend Alignment (max 20)
    if e9 > e20 > e50:
        bull_score += 15
        reasons.append("Bullish EMA 9>20>50 alignment")
        if px > e200:
            bull_score += 5
    elif e9 < e20 < e50:
        bear_score += 15
        reasons.append("Bearish EMA 9<20<50 alignment")
        if px < e200:
            bear_score += 5

    # 2. Supertrend (max 15)
    if st_curr_dir == 1:
        bull_score += 15
        reasons.append("Supertrend(10,3) bullish")
    else:
        bear_score += 15
        reasons.append("Supertrend(10,3) bearish")

    # 3. VWAP (max 10)
    if px > vwap_val:
        bull_score += 10
        reasons.append(f"Price above VWAP ({vwap_val:.2f})")
    else:
        bear_score += 10
        reasons.append(f"Price below VWAP ({vwap_val:.2f})")

    # 4. RSI (max 12)
    if 52.0 <= rsi_val <= 72.0:
        bull_score += 12
        reasons.append(f"RSI momentum bullish ({rsi_val:.1f})")
    elif 28.0 <= rsi_val <= 48.0:
        bear_score += 12
        reasons.append(f"RSI momentum bearish ({rsi_val:.1f})")
    elif rsi_val > 78.0:
        bear_score += 5  # overbought caution
        reasons.append(f"RSI overbought ({rsi_val:.1f})")
    elif rsi_val < 22.0:
        bull_score += 5
        reasons.append(f"RSI oversold ({rsi_val:.1f})")

    # 5. MACD (max 13)
    if macd_curr > sig_curr and hist_curr > hist_prev:
        bull_score += 13
        reasons.append("MACD bullish crossover/expansion")
    elif macd_curr < sig_curr and hist_curr < hist_prev:
        bear_score += 13
        reasons.append("MACD bearish crossover/expansion")

    # 6. ADX Trend Strength (max 10)
    if adx_curr >= 22.0:
        if pdi_curr > mdi_curr:
            bull_score += 10
            reasons.append(f"ADX strong trend ({adx_curr:.1f}, +DI>{'-'}DI)")
        else:
            bear_score += 10
            reasons.append(f"ADX strong trend ({adx_curr:.1f}, -DI>+DI)")

    # 7. Volume Breakout & False-Breakout Guard (max 10)
    false_breakout = False
    if rvol >= 1.5:
        if candle_body > 0 and px > res * 0.995:
            if upper_wick > candle_range * 0.45:
                false_breakout = True
                reasons.append("False breakout guard: long upper wick on resistance")
            else:
                bull_score += 10
                reasons.append(f"Volume breakout ({rvol:.2f}x avg)")
        elif candle_body < 0 and px < sup * 1.005:
            if lower_wick > candle_range * 0.45:
                false_breakout = True
                reasons.append("False breakdown guard: long lower wick on support")
            else:
                bear_score += 10
                reasons.append(f"Volume breakdown ({rvol:.2f}x avg)")

    # 8. Bollinger Band Momentum (max 10)
    if px > float(bb_m.iloc[-1]) and px <= float(bb_u.iloc[-1]):
        bull_score += 10
    elif px < float(bb_m.iloc[-1]) and px >= float(bb_l.iloc[-1]):
        bear_score += 10

    # Determine Signal & Risk Parameters
    net_bull = bull_score
    net_bear = bear_score

    if regime == "SIDEWAYS_CHOPPY" or false_breakout:
        return TradeSignal(symbol, "NO TRADE", style, round(px, 2), round(px, 2), round(px, 2),
                           round(px, 2), round(px, 2), round(px, 2), round(px, 2), 0.0,
                           max(net_bull, net_bear), regime, 0, reasons + [f"Filtered: {regime}"])

    if net_bull >= 68 and net_bull > net_bear + 15:
        action = "BUY"
        confidence = min(98, net_bull)
        entry_low = round(px - 0.15 * atr_curr, 2)
        entry_high = round(px + 0.15 * atr_curr, 2)
        sl = round(max(sup * 0.995, px - 1.5 * atr_curr), 2)
        if sl >= px:
            sl = round(px - 1.5 * atr_curr, 2)
        risk = px - sl
        t1 = round(px + 1.5 * risk, 2)
        t2 = round(px + 2.5 * risk, 2)
        t3 = round(px + 3.5 * risk, 2)
        rr = round((t1 - px) / risk, 2) if risk > 0 else 0.0
        qty = int((capital * max_risk_pct) // risk) if risk > 0 else 0
    elif net_bear >= 68 and net_bear > net_bull + 15:
        action = "SELL"
        confidence = min(98, net_bear)
        entry_low = round(px - 0.15 * atr_curr, 2)
        entry_high = round(px + 0.15 * atr_curr, 2)
        sl = round(min(res * 1.005, px + 1.5 * atr_curr), 2)
        if sl <= px:
            sl = round(px + 1.5 * atr_curr, 2)
        risk = sl - px
        t1 = round(px - 1.5 * risk, 2)
        t2 = round(px - 2.5 * risk, 2)
        t3 = round(px - 3.5 * risk, 2)
        rr = round((px - t1) / risk, 2) if risk > 0 else 0.0
        qty = int((capital * max_risk_pct) // risk) if risk > 0 else 0
    elif max(net_bull, net_bear) >= 50:
        return TradeSignal(symbol, "WAIT", style, round(px, 2), round(px, 2), round(px, 2),
                           round(px, 2), round(px, 2), round(px, 2), round(px, 2), 0.0,
                           max(net_bull, net_bear), regime, 0, reasons + ["Confluence below 68 threshold"])
    else:
        return TradeSignal(symbol, "NO TRADE", style, round(px, 2), round(px, 2), round(px, 2),
                           round(px, 2), round(px, 2), round(px, 2), round(px, 2), 0.0,
                           max(net_bull, net_bear), regime, 0, reasons + ["No clear directional edge"])

    return TradeSignal(
        symbol=symbol,
        action=action,
        style=style,
        current_price=round(px, 2),
        entry_low=entry_low,
        entry_high=entry_high,
        stop_loss=sl,
        target_1=t1,
        target_2=t2,
        target_3=t3,
        risk_reward=rr,
        confidence=confidence,
        regime=regime,
        position_qty=max(0, qty),
        reasoning=reasons,
    )
