# Architecture — Tradoor-inspired Android Futures Terminal

## Product shell
Exactly three primary destinations:
1. Last / Mark — Binance USD-M Futures regular klines or mark-price klines.
2. Watchlist — futures instruments and quick navigation to the chart.
3. Footprint — executed-trade ladder, venue scope selector and A-to-Z configuration.

The current UI foundation is in app/src/main/java/com/surajali/rebinance3/ui/TerminalScreen.kt. Binance REST klines refresh every 2.5 seconds. A production WebSocket kline stream should replace polling after reconnect and lifecycle handling are added.

## Target module boundaries
ui/: TerminalScreen, chart/CandleChart, chart/DrawingOverlay, footprint/FootprintScreen, footprint/FootprintSettings, watchlist/WatchlistScreen
domain/: InstrumentNormalizer, TradeNormalizer, MultiVenueAggregator, FootprintCalculator, CaptureQuality
data/venue/: common VenueAdapter contract plus binance, okx, bitget, gate, mexc, hyperliquid, dydx, gmx, jupiter and paradex adapters
data/history/: venue-specific paginated backfill
data/local/: Room / SQLite candle, trade and settings store

## Canonical trade contract
Every adapter emits venue ID, CEX/DEX market type, canonical instrument and venue-native symbol, native trade ID, exchange timestamp, execution price, base quantity, contract quantity, quote notional, aggressor side, contract multiplier / inverse metadata and source sequence or transaction hash when available.

Do not classify aggressor side from candle direction. Use the venue's documented taker-side or maker-side flag. Unknown aggressor prints must not be silently assigned to bid or ask.

## Multi-exchange footprint rules
- ALL includes every selected adapter that is healthy and has a valid canonical instrument mapping.
- CUSTOM includes only user-selected venues.
- Each venue has independent status: connecting, live, stale, unsupported, backfilling or error.
- Aggregate only comparable quote notional and base quantity; keep both underlying values.
- Normalize timestamps to UTC and bucket by the same candle interval.
- Deduplicate with venue + native instrument + native trade ID.
- Use venue-specific tick size and precision; never apply Binance tick size to another venue.
- Track per-venue missing ranges and capture completeness. Partial candles must be labelled partial.
- Never synthesize footprint volume from OHLCV.

## Footprint settings schema
### Data scope
- All supported CEX + DEX venues; custom venue set; per-venue enable/disable and connection status; future CEX-only / DEX-only quick filters.
### Calculation
- Bid x Ask, Delta, Volume, Ladder, Cluster.
- Quote notional, base quantity, USD notional.
- Auto tick, 1/2/5 ticks, custom price step.
- Diagonal imbalance threshold 100–1000%; stacked levels 2–10.
- Minimum quote volume per price level; unknown aggressor handling; deduplication and late-trade correction policy.
### Auction and profile
- POC, Value Area (50–90%), unfinished auction, zero-print levels, volume profile and session/candle profile.
### Order flow
- CVD, delta bars, buy/sell ratio, absorption candidates, finishing/exhaustion metrics.
- Absorption must be labelled heuristic unless replenishment is observed from sequence-correct book updates.
### History and performance
- Historical range 1h / 6h / 24h / 7d / custom; per-venue backfill status and rate-limit handling; local retention; batch and render refresh rates; max visible candles and levels.
### DOM
- Independent book per venue; depth levels 10 / 20 / 50 / 100; per-exchange ladder and heatmap; feed age and sequence health.
- Never merge books into one synthetic order book.
### Display
- Candle / ladder / cluster layout; text size and row height; bid/ask colors and opacity; POC/imbalance/stacked highlighting; heatmap intensity; show/hide CVD, delta, profile and labels.

## DOM isolation
DOM is separate per exchange. Each book has its own sequence state, snapshot, incremental updates, checksum/sequence validation, best bid/ask, spread and feed age. A future combined visual comparison must not imply fungible or immediately executable liquidity.

## Chart behavior target
- Stable candle geometry and subpixel rendering.
- Pinch zoom, horizontal pan, crosshair and price ruler.
- Right-side price scale and bottom time scale.
- Last / Mark source selector.
- Drawing overlay anchored to time + price.
- Drawing toolbar auto-hide.
- Symbol and timeframe synchronized with Footprint.
- Render throttling independent of network event frequency.

## Implementation phases
1. Foundation (current branch): new three-tab shell, Binance Last/Mark candles, watchlist and footprint configuration.
2. Chart engine: WebSocket candle updates, pan/zoom/crosshair, drawing persistence and performance tests.
3. Venue adapters: independently test each CEX/DEX adapter for symbol maps, aggressor side, multipliers, reconnect and backfill.
4. Unified footprint: multi-venue aggregation, venue contribution breakdown, historical backfill and quality flags.
5. Separate DOM: sequence-correct book state per venue, per-exchange ladder and heatmap.
6. Settings persistence and QA: Room migrations, presets, unit tests, device profiling and APK CI.

## Current vs planned
The UI currently provides venue selectors for the target venues, but only Binance and Hyperliquid trade streams exist in the previous data layer. Other venue entries are planned and must not be counted in live totals until adapters are implemented and verified. The existing Binance depth stream is a top-20 partial snapshot, not a sequence-synchronized full local order book.