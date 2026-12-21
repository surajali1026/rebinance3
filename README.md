# ReBinance3 — Native Android Order-Flow Terminal

Native Android terminal using Tradoor as the product reference for chart-first workflow and multi-exchange order flow.

## Main workflow
- **Watchlist** — add/remove futures symbols and open a selected market on the chart.
- **Chart** — Binance USD-M candles with selectable **Last**, **Mark** and **Index** price sources; timeframe controls and pinch-zoom / pan.
- **Analysis** — candle OHLC, body/wick structure, previous-close change and volume context.
- **Footprint indicator** — shown inside the Chart tab, can be switched on/off; exchange selection is in Footprint Settings rather than a separate main tab.

## Footprint exchange selection
The selector includes the CEX and DEX venues listed in Tradoor's public venue catalogue, excluding Bybit per the project requirement. It supports All Exchanges and Custom selection.

**Only Binance USD-M and Hyperliquid currently have connected trade adapters.** The remaining venues are visible/selectable in the settings catalogue but are marked Planned; they do not contribute fabricated or candle-estimated trades. The current footprint renderer shows recent populated candle columns with bid/ask quote quantities, POC, delta and volume. History currently loads Binance aggregate trades only.

## Current implementation status
- Binance USD-M Last klines: `/fapi/v1/klines`.
- Binance USD-M Mark klines: `/fapi/v1/markPriceKlines`.
- Binance USD-M Index klines: `/fapi/v1/indexPriceKlines`.
- Binance Futures and Hyperliquid live public trade streams.
- Binance recent aggregate-trade history (bounded to 5,000 records).
- Footprint aggregation uses executed trades and deduplicates by venue + native symbol + native trade ID.
- DOM / order-book depth is intentionally not included; the chart panel is focused on executed-trade footprint.
- Watchlist and selected footprint venues persist locally.
- Native Android / Kotlin / Jetpack Compose; no web/PWA wrapper.

## Venue roadmap
| Venue | Type | State |
|---|---|---|
| Binance USD-M | CEX | Live trade adapter; Last/Mark/Index candles; footprint executions |
| Hyperliquid | DEX | Live public trade adapter |
| OKX, Bitget, Gate, MEXC | CEX | Planned adapters |
| BingX, Kraken, HTX, Bitfinex, Deribit | CEX | Planned adapters |
| Coinbase International, Bitstamp, BloFin, Bitunix | CEX | Planned adapters |
| Upbit, Bithumb, KuCoin, Crypto.com, HashKey, Poloniex | CEX | Planned adapters |
| Lighter, Aster, WOOFi, Nado, dYdX, GMX, Jupiter, Paradex | DEX | Planned adapters |

A venue appearing in the selector is not proof of a live feed. Only connected, symbol-mapped and validated adapters may contribute to footprint totals. Unsupported venues remain disconnected and are excluded.

## Data integrity
- Preserve venue, native instrument, trade ID, timestamp, price, base quantity, contract quantity, quote notional and aggressor side.
- Deduplicate by venue + native instrument + native trade ID.
- Handle inverse contracts and contract multipliers explicitly before enabling a venue.
- Track per-venue gaps and historical coverage; missing trades are not zero volume.
- Keep executed-trade footprint data separate by venue before optional aggregation.
- CEX + DEX executed-trade totals are indicative cross-venue analytics, not immediately fillable liquidity.

## Build
Open in Android Studio with JDK 17+ and Android SDK 35. GitHub Actions runs unit tests and assembles a debug APK.