# rebinance3

Android-first pure executed-trade footprint for perpetual futures.

## Implemented
- Binance USDⓈ-M Futures live `aggTrade` feed with reconnect and aggressor-side mapping.
- Binance recent aggregate-trade backfill (latest 1,000 prints).
- Hyperliquid perpetual DEX live trades merged into the same footprint, with venue-aware trade IDs.
- Binance USD-M top-20 partial depth stream with reconnect. This is a partial depth snapshot feed, not a sequence-synchronized full local order book.
- Binance `exchangeInfo` price tick lookup; diagonal comparisons use the exact adjacent exchange tick and do not compare across missing price levels.
- Executed-trade-derived candles, 1m/5m/15m views, bid/ask quote volume, delta, POC, diagonal imbalance and stacked imbalance.
- User controls for 200%/300%/500% imbalance and 2/3/4 stacked levels.
- Potential absorption heuristic from recent aggressive prints and currently visible resting depth. This is not a confirmed absorption signal because the current top-20 feed does not prove order replenishment.
- Background footprint calculation with throttled updates.
- GitHub Actions runs unit tests, builds a debug APK, and uploads `rebinance3-debug-apk` on success.

## Pure-mode rules
- Only actual public executed trade prints create footprint levels.
- No OHLCV allocation, synthetic bid/ask split, or estimated footprint volume.
- Bybit is intentionally excluded.
- No MSS/CHOCH entry logic.
- Trade-derived candles are built from executed prints, not from estimated candle volume.

## Remaining work
- Additional validated CEX perpetual adapters (OKX, Bitget, Gate.io, MEXC) and more perpetual DEX adapters (dYdX, Paradex).
- Longer historical backfill/pagination and explicit per-candle capture completeness.
- Sequence-synchronized order-book reconstruction, heatmap/DOM aggregation and robust absorption confirmation.
- Persistent settings/watchlists, expanded chart interactions and on-device performance profiling.

## Build and install
1. Open the latest successful **Android CI** run in GitHub Actions.
2. Download the `rebinance3-debug-apk` artifact and extract the ZIP.
3. Install `app-debug.apk` on Android. You may need to allow installation from Chrome/Files.

This is a debug APK, not a Play Store release. Live feeds require an internet connection.
