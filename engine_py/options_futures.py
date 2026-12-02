import math
from dataclasses import dataclass
from typing import List, Dict

def norm_cdf(x: float) -> float:
    return 0.5 * (1.0 + math.erf(x / math.sqrt(2.0)))

def norm_pdf(x: float) -> float:
    return math.exp(-0.5 * x * x) / math.sqrt(2.0 * math.pi)

@dataclass
class OptionGreeks:
    delta: float
    gamma: float
    theta: float
    vega: float

def black_scholes_greeks(spot: float, strike: float, t_years: float, r: float, iv: float, is_call: bool) -> OptionGreeks:
    if spot <= 0 or strike <= 0 or t_years <= 0 or iv <= 0:
        return OptionGreeks(0.0, 0.0, 0.0, 0.0)
    sqrt_t = math.sqrt(t_years)
    d1 = (math.log(spot / strike) + (r + 0.5 * iv * iv) * t_years) / (iv * sqrt_t)
    d2 = d1 - iv * sqrt_t
    delta = norm_cdf(d1) if is_call else (norm_cdf(d1) - 1.0)
    gamma = norm_pdf(d1) / (spot * iv * sqrt_t)
    theta_annual = -(spot * norm_pdf(d1) * iv) / (2.0 * sqrt_t) - (
        r * strike * math.exp(-r * t_years) * (norm_cdf(d2) if is_call else -norm_cdf(-d2))
    )
    theta_daily = theta_annual / 365.0
    vega = (spot * norm_pdf(d1) * sqrt_t) / 100.0
    return OptionGreeks(round(delta, 4), round(gamma, 6), round(theta_daily, 2), round(vega, 2))

@dataclass
class OptionChainRow:
    strike: float
    ce_oi: int
    pe_oi: int
    ce_chg_oi: int
    pe_chg_oi: int
    ce_iv: float
    pe_iv: float
    ce_ltp: float
    pe_ltp: float

def compute_pcr_and_max_pain(chain: List[OptionChainRow]) -> Dict[str, float]:
    total_ce_oi = sum(r.ce_oi for r in chain)
    total_pe_oi = sum(r.pe_oi for r in chain)
    pcr = round(total_pe_oi / total_ce_oi, 2) if total_ce_oi > 0 else 0.0

    best_strike = chain[0].strike if chain else 0.0
    min_pain = float("inf")
    for candidate in chain:
        k = candidate.strike
        pain = 0.0
        for row in chain:
            if k > row.strike:
                pain += (k - row.strike) * row.ce_oi
            elif k < row.strike:
                pain += (row.strike - k) * row.pe_oi
        if pain < min_pain:
            min_pain = pain
            best_strike = k
    return {"pcr": pcr, "max_pain": best_strike, "total_ce_oi": total_ce_oi, "total_pe_oi": total_pe_oi}

def classify_futures_oi(price_chg_pct: float, oi_chg_pct: float) -> str:
    if price_chg_pct > 0 and oi_chg_pct > 0:
        return "LONG_BUILDUP"
    if price_chg_pct < 0 and oi_chg_pct > 0:
        return "SHORT_BUILDUP"
    if price_chg_pct > 0 and oi_chg_pct < 0:
        return "SHORT_COVERING"
    if price_chg_pct < 0 and oi_chg_pct < 0:
        return "LONG_UNWINDING"
    return "NEUTRAL"
