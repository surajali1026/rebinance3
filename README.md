# rebinance3

Android-first pure executed-trade footprint for perpetual futures.

## Implemented
- Binance USDⓈ-M Futures live `aggTrade` feed with reconnect and aggressor-side mapping.
- Bounded Binance aggregate-trade backfill: up to 5,000 recent prints, fetched in pages of at most 1,000.
- Hyperliquid perpetual DEX live trades merged into the same footprint, with venue-aware trade IDs.
- Binance USD-M top-20 partial depth stream with reconnect and a compact visible-depth profile. This is a partial depth snapshot feed, not a sequence-synchronized full local order book.
- Binance `exchangeInfo` price tick lookup; diagonal comparisons use the exact adjacent exchange tick and do not compare across missing price levels.
- Executed-trade-derived candles, 1m/5m/15m views, bid/ask quote volume, delta, POC, diagonal imbalance and stacked imbalance.
- User controls for 200%/300%/500% imbalance and 2/3/4 stacked levels.
- Potential absorption heuristic from recent Binance aggressive prints and currently visible Binance resting depth. This is not a confirmed absorption signal because the current top-20 feed does not prove order replenishment.
- Background footprint calculation with throttled updates.
- Persistent selected symbol, timeframe, imbalance threshold, stacked-level setting and a recent-symbol quick watchlist (up to 8 symbols).
- GitHub Actions runs unit tests, builds a debug APK, and uploads `rebinance3-debug-apk` on success.

## Pure-mode rules
- Only actual public executed trade prints create footprint levels.
- No OHLCV allocation, synthetic bid/ask split, or estimated footprint volume.
- Bybit is intentionally excluded.
- No MSS/CHOCH entry logic.
- Trade-derived candles are built from executed prints, not from estimated candle volume.

## Remaining work
- Additional validated CEX perpetual adapters (OKX, Bitget, Gate.io, MEXC) and more perpetual DEX adapters (dYdX, Paradex).
- Explicit per-candle capture completeness and longer-term historical storage.
- Sequence-synchronized order-book reconstruction, aggregated multi-venue DOM/heatmap and robust absorption confirmation.
- Expanded chart interactions, per-venue selection controls and on-device performance profiling.

## Build and install
1. Open the latest successful **Android CI** run in GitHub Actions.
2. Download the `rebinance3-debug-apk` artifact and extract the ZIP.
3. Install `app-debug.apk` on Android. You may need to allow installation from Chrome/Files.

This is a debug APK, not a Play Store release. Live feeds require an internet connection.
