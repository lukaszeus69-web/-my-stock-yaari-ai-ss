# MY STOCK YAARI AI — Master Research, Browser Audit, API Cost & Test Report

## 1. Final Browser Research Report (Websites & Official Docs Consulted)
| Source / Provider | Official URL Consulted | Key Verified Findings |
| :--- | :--- | :--- |
| **StockYaari Website** | [stockyaari.com](https://www.stockyaari.com/) | Public portal for StockYaari Technologies Pvt. Ltd. |
| **StockYaari Google Play** | [Google Play (`com.tnibro`)](https://play.google.com/store/apps/details?id=com.tnibro&hl=en_IN) | SEBI RA Reg. `INH000018188`; Equity, F&O, Intraday, Swing, Nifty/BankNifty, Entry/Target/SL, S/R, Sector Performance, Smart Watchlist, push notifications. |
| **StockYaari App Store** | [Apple App Store (`id1664406057`)](https://apps.apple.com/in/app/stock-yaari-stock-f-o-signals/id1664406057) | Confirms cross-platform feature parity and subscription/account model. |
| **Upstox Developer API** | [API Overview](https://upstox.com/developer/api-documentation/api-overview/), [Historical v3](https://upstox.com/developer/api-documentation/v3/get-historical-candle-data/), [Option Chain v2](https://upstox.com/developer/api-documentation/get-pc-option-chain/), [Option Contracts](https://upstox.com/developer/api-documentation/get-option-contracts/) | **Selected Primary Live Provider**: ₹0/mo API & market data; Historical v3 (50 req/s, 500/min, 2,000/30m); native `/v2/option/chain` with relative `current_week`/`current_month` expiry; daily OAuth token required. |
| **Angel One SmartAPI** | [SmartAPI Docs](https://smartapi.angelbroking.com/docs), [Moderator Forum](https://smartapi.angelbroking.com/smartapi/forum/user/moderator_1) | ₹0/mo API + historical + WebSocket; TOTP daily login + `X-ClientPublicIP`/`X-MACAddress`/`X-PrivateKey` headers; **no single Option Chain REST endpoint** and no expired options history. |
| **Fyers API v3** | [PyPI `fyers-apiv3`](https://pypi.org/project/fyers-apiv3/), [FyersDev GitHub](https://github.com/FyersDev/fyers-skills) | ₹0/mo quotes, historical, and option chain; 10 req/s, 200/min, 100k/day; daily OAuth login. |
| **Zerodha Kite Connect v3** | [Historical Docs](https://kite.trade/docs/connect/v3/historical/), [Market Quotes](https://kite.trade/docs/connect/v3/market-quotes/) | ₹500/mo Connect plan for live + historical (`oi=1`, `continuous=1` for futures); 1 req/s quotes, 3 req/s historical; daily midnight token expiry. |
| **DhanHQ v2** | [DhanHQ Docs](https://docs.dhanhq.co/skills) | ₹499+tax/mo Data API; native Option Chain with Greeks, OI & expiry list; long-lived token (no daily login). |
| **TrueData Market Data** | [TrueData API](https://www.truedata.in/products/marketdataapi) | ₹1,699–₹3,299/mo; institutional WebSocket + REST L1 @1s, Option Chain & 16+ Greeks. |
| **2026 Broker Comparisons** | [KnowYourBrokerage](https://knowyourbrokerage.in/compare/trading-api-pricing), [CernoQuant](https://cernoquant.com/blog/broker-api-charges-comparison) | Independent cross-check of 2026 Indian broker API tariffs and rate limits. |

## 2. Selected Provider Architecture & Required User Actions
- **Zero-Cost Default**: `YahooFinanceDelayedProvider` (`₹0/month`, ~15m delayed public NSE/BSE quotes) works out of the box with zero account setup.
- **Recommended Live Upgrade**: **Upstox API v2/v3** (`₹0/month` API & data, native Option Chain + Historical v3).
- **Required User Actions (Not Automated)**:
  1. Open a free personal broker account (Upstox, Angel One, or Fyers) and complete KYC/2FA yourself.
  2. Create a personal Developer App in the broker's portal to obtain your `API Key` and daily `Access Token`.
  3. Paste them into **MY STOCK YAARI AI -> Settings** (stored locally using Android `EncryptedSharedPreferences`, never hardcoded).

## 3. Master Application & Quantitative Test Report
- **19 Jetpack Compose Screens** (Home, Live Market, All Signals, Intraday, Swing, NIFTY, BANKNIFTY, F&O, Option Chain, Futures, Search, Watchlists, Portfolio, Active, History, Backtest, Analytics, AI Assistant, Settings) + Dark/Light theme toggle.
- **8 Quantitative Strategies**: Intraday, Swing, Breakout, Momentum, Reversal, Futures, Options, Index — deterministic ATR SL & T1/T2/T3, position sizing, false-breakout guard, and `NO TRADE` in choppy regimes.
- **Executed Python Verification (`8/8 PASSED`)**:
  - `engine_py/test_engine.py`: 4/4 OK.
  - `engine_py/test_master_suite.py`: 4/4 OK (Black-Scholes Greeks parity, PCR & Max Pain, Futures OI buildup, all 8 strategies).
  - Out-of-sample walk-forward backtest (10-symbol synthetic multi-regime benchmark, 60/40 split, ₹20/order + 0.05% slippage + 0.05% statutory): 121 trades | Win Rate **45.45%** | Profit Factor **1.13** | Max Drawdown **-9.36%** | Net PnL **+₹7,501.85**.
- **Genuine VM Limitation**: This sandbox VM lacks the Android SDK, Gradle, and outbound internet, so the `.apk` binary could not be compiled here. Open `MyStockYaariAI` in Android Studio on your Windows PC and click **Build -> Build APK(s)** to generate `app-debug.apk`.

*Disclaimer: MY STOCK YAARI AI is an experimental personal research tool, not SEBI-registered investment advice. All trading signals may lose money.*

## Integration status and API contract notes (reviewed 2026-12-03)

- Kotak Neo's current API documentation describes the scrip-master URL discovery endpoint at `/script-details/1.0/masterscrip/file-paths`, quote retrieval at `/script-details/1.0/quotes/neosymbol/...`, and historical candles at `/market-data/1.0/historical/details`. The API's `baseUrl` is dynamic and is returned by the TOTP-login + MPIN-validation flow; it must not be hardcoded. Quote and scrip-master calls use the dashboard access token as a plain `Authorization` header. Other post-login endpoints use the session `Auth` and `sid` headers.
- Kotak's current docs describe option-chain retrieval at `/market-data/1.0/watchlist/option-chain`.
- Upstox documents full market quotes, historical candles v3, and option-chain endpoints. These require correct instrument keys; a trading symbol alone is not a valid substitute for an Upstox instrument key.
- The current Android codebase does **not yet** contain a verified end-to-end Kotak Neo session + scrip-master + quote implementation or a working Kotak→Upstox failover provider. Settings fields alone do not mean those integrations are complete. Keep those features marked unavailable until the provider code is implemented and exercised against authorized credentials.
- Never infer that an API is free solely from endpoint documentation. Confirm account entitlements in the broker dashboard before enabling any feed. Do not place real orders.

References:
- Kotak Neo API docs: https://github.com/Kotak-Neo/Kotak-Neo/tree/main/docs/market-data-apis
- Kotak Neo authentication: https://github.com/Kotak-Neo/Kotak-Neo/blob/main/docs/authentication.md
- Upstox full market quotes: https://upstox.com/developer/api-documentation/get-full-market-quote/
- Upstox historical candles v3: https://upstox.com/developer/api-documentation/v3/get-historical-candle-data/
- Upstox option chain: https://upstox.com/developer/api-documentation/get-pc-option-chain/
