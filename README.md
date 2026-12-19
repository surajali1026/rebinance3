# rebinance3

Android-first Futures Volume Footprint project.

## Indicator rules
- Pure mode: only actual executed public trade prints create price levels.
- No OHLCV-to-price allocation, synthetic bid/ask split, or estimated footprint.
- Bybit is intentionally excluded from exchange models, adapters, and UI.
- Exchange adapters must preserve exchange-provided aggressor side and trade identity.
- If trade capture is incomplete, mark the candle incomplete; do not present it as verified.

## Initial scope
- Binance USDⓈ-M Futures first.
- Extensible adapter boundary for validated CEX perpetual and perpetual DEX feeds.
- Exact-price aggregation, optional user-configured price grouping, diagonal imbalance, stacked imbalance, POC, and exchange breakdown.
- No MSS/CHOCH entry logic.

## Project status
This repository was empty when work began. This commit initializes the Android project and indicator core. Existing Binance3 UI/chart source was not present in this repository, so chart integration must be brought in separately rather than claimed as already migrated.
