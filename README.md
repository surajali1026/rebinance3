# rebinance3

Android-first Binance USDⓈ-M Futures footprint application.

## Implemented
- Live Binance Futures `aggTrade` WebSocket feed for selectable symbols.
- Correct aggressor-side interpretation from Binance maker flag (`m`).
- Pure executed-trade aggregation; no OHLCV allocation or synthetic bid/ask volume.
- 1m, 5m, and 15m candle windows with bid/ask quote volume, delta, POC, diagonal ratio, and stacked imbalance display.
- Deduplication and exchange-aware footprint models in the pure engine.
- Debug APK is uploaded by GitHub Actions as the `rebinance3-debug-apk` artifact after tests/build pass.

## Indicator rules
- Only actual executed public trade prints create price levels.
- Binance USDⓈ-M is the first live adapter.
- Bybit is intentionally excluded.
- Exchange adapters must preserve exchange-provided aggressor side and trade identity.
- Incomplete capture must never be presented as verified complete data.
- No MSS/CHOCH entry logic.

## Next development
- Historical trade backfill and candle completeness tracking.
- Footprint chart/volume profile visualization and configurable price grouping.
- Additional validated CEX and perpetual DEX adapters.
- Absorption detection based on actual trade flow plus a separately sourced order-book feed.
- Settings persistence, watchlist, and performance optimization.

## Build
Open the latest successful **Android CI** run in GitHub Actions and download the `rebinance3-debug-apk` artifact. This is a debug APK, not a Play Store release.
