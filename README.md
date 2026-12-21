# ReBinance3 — Multi-Exchange Futures Order-Flow Terminal

Native Android terminal inspired by Tradoor's charting density and interaction model.

## Product decisions
- Three tabs: Last / Mark, Watchlist, Footprint.
- Candlestick source: Binance USD-M Futures; Last and Mark klines are selectable.
- Footprint scope: All supported venues or Custom CEX + DEX selection.
- DOM: separate per exchange; no synthetic merged executable book.
- Native Android / Kotlin / Jetpack Compose.
- Executed trades only for footprint. Never infer bid/ask from candle volume.
- Bybit excluded.

## Current rebuild foundation
- Replaced the old monolithic screen with a new three-tab terminal UI.
- Binance Futures REST candle loader for Last and Mark klines, refreshing every 2.5 seconds.
- Candle renderer with price grid, wicks, bodies and volume bars.
- Watchlist add/remove/open flow.
- Footprint settings surface: venue scope, venue selectors, footprint modes, volume units, price grouping, custom tick, imbalance, stacked levels, minimum volume, POC, value area, unfinished auction, zero print, CVD, delta, volume profile, history range and DOM depth/layout.
- Existing pure footprint calculation engine and Binance / Hyperliquid feeds retained for integration.

## Venue roadmap
| Venue | Type | State |
|---|---|---|
| Binance USD-M | CEX | Existing trade/depth feeds; new Last/Mark kline loader |
| Hyperliquid | Perpetual DEX | Existing public trade feed |
| OKX | CEX | Adapter to implement |
| Bitget | CEX | Adapter to implement |
| Gate.io | CEX | Adapter to implement |
| MEXC | CEX | Adapter to implement |
| Coinbase International | CEX | Adapter to implement |
| dYdX | Perpetual DEX | Adapter to implement |
| GMX | Perpetual DEX | Adapter to implement |
| Jupiter Perps | Perpetual DEX | Adapter to implement |
| Paradex | Perpetual DEX | Adapter to implement |

A venue selector is not proof of a live feed. Only adapters that are connected, symbol-mapped and validated may contribute to totals. Unsupported venues remain visibly disconnected and excluded.

See docs/architecture.md for the target pipeline, settings schema, aggregation rules and implementation phases.

## Build
Open in Android Studio with JDK 17+ and Android SDK 35. GitHub Actions runs Android CI on pushes and pull requests.

## Data integrity
- Normalize venue-native symbols and quote currencies before aggregation.
- Preserve venue, native symbol, trade ID, timestamp, price, base quantity, contract quantity, quote notional and aggressor side.
- Deduplicate by venue + native instrument + native trade ID.
- Handle inverse contracts and multipliers explicitly.
- Track per-venue gaps and historical coverage; missing trades are not zero volume.
- Keep DOM books separate per venue.
- CEX + DEX totals are indicative cross-venue analytics, not immediately fillable liquidity.
