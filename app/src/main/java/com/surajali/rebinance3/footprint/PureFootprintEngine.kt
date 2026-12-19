package com.surajali.rebinance3.footprint

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.TreeMap

data class CandleWindow(
    val openTimeMs: Long,
    val closeTimeMs: Long
)

object PureFootprintEngine {
    private data class MutableLevel(
        var bidBase: Double = 0.0,
        var askBase: Double = 0.0,
        var bidQuote: Double = 0.0,
        var askQuote: Double = 0.0,
        val buyVenue: MutableMap<FuturesVenue, Double> = linkedMapOf(),
        val sellVenue: MutableMap<FuturesVenue, Double> = linkedMapOf()
    )

    fun calculate(
        symbol: String,
        windows: List<CandleWindow>,
        trades: List<FootprintTrade>,
        settings: FootprintSettings = FootprintSettings(),
        captureCompleteByWindow: Map<Long, Boolean> = emptyMap()
    ): FootprintResult {
        val config = settings.normalized()
        if (symbol.isBlank() || windows.isEmpty()) return FootprintResult(symbol, emptyList(), 0, trades.size, 0)

        val ordered = windows.sortedBy { it.openTimeMs }
        val levels = ordered.map { TreeMap<BigDecimal, MutableLevel>() }
        val seen = HashSet<String>()
        val duplicates = IntArray(ordered.size)
        val rejected = IntArray(ordered.size)
        var acceptedCount = 0
        var duplicateCount = 0
        var rejectedCount = 0

        for (trade in trades.sortedBy { it.timestampMs }) {
            val index = ordered.indexOfLast { trade.timestampMs in it.openTimeMs..it.closeTimeMs }
            if (index < 0) continue
            if (!trade.symbol.equals(symbol, true) ||
                !trade.price.isFinite() || trade.price <= 0.0 ||
                !trade.baseQty.isFinite() || trade.baseQty <= 0.0 ||
                !trade.quoteQty.isFinite() || trade.quoteQty <= 0.0 ||
                trade.timestampMs <= 0L || trade.tradeId.isBlank()
            ) {
                rejected[index]++
                rejectedCount++
                continue
            }
            val identity = "${trade.venue}:${trade.symbol.uppercase()}:${trade.tradeId}"
            if (!seen.add(identity)) {
                duplicates[index]++
                duplicateCount++
                continue
            }
            val rawPrice = BigDecimal.valueOf(trade.price)
            val groupedPrice = if (config.priceStep > 0.0) {
                val step = BigDecimal.valueOf(config.priceStep)
                rawPrice.divide(step, 0, RoundingMode.HALF_UP).multiply(step)
            } else rawPrice.stripTrailingZeros()
            val level = levels[index].getOrPut(groupedPrice) { MutableLevel() }
            if (trade.buyerIsAggressor) {
                level.askBase += trade.baseQty
                level.askQuote += trade.quoteQty
                level.buyVenue[trade.venue] = (level.buyVenue[trade.venue] ?: 0.0) + trade.quoteQty
            } else {
                level.bidBase += trade.baseQty
                level.bidQuote += trade.quoteQty
                level.sellVenue[trade.venue] = (level.sellVenue[trade.venue] ?: 0.0) + trade.quoteQty
            }
            acceptedCount++
        }

        val candles = ordered.mapIndexed { index, window ->
            val map = levels[index]
            val prices = map.keys.toList()
            // Diagonal comparison is only valid when the actual exchange tick size is known.
            val tick = config.priceStep.takeIf { it > 0.0 }?.let { BigDecimal.valueOf(it).stripTrailingZeros() }
            val rows = prices.map { price ->
                val current = map.getValue(price)
                val buyOpposite = tick?.let { map[price.subtract(it)]?.bidQuote }
                val sellOpposite = tick?.let { map[price.add(it)]?.askQuote }
                FootprintLevel(
                    price = price.toDouble(),
                    bidBaseQty = current.bidBase,
                    askBaseQty = current.askBase,
                    bidQuoteQty = current.bidQuote,
                    askQuoteQty = current.askQuote,
                    buyImbalancePercent = ratio(current.askQuote, buyOpposite),
                    sellImbalancePercent = ratio(current.bidQuote, sellOpposite),
                    buyByVenue = current.buyVenue.toMap(),
                    sellByVenue = current.sellVenue.toMap()
                )
            }.filter { it.totalQuoteQty >= config.minLevelQuoteVolume }

            val buyStack = if (tick == null) emptySet() else stacked(prices, map, config, tick, true)
            val sellStack = if (tick == null) emptySet() else stacked(prices, map, config, tick, false)
            val poc = map.entries.maxByOrNull { it.value.askQuote + it.value.bidQuote }?.key?.toDouble()
            FootprintCandle(
                openTimeMs = window.openTimeMs,
                closeTimeMs = window.closeTimeMs,
                levels = rows,
                pocPrice = poc,
                deltaQuoteQty = map.values.sumOf { it.askQuote - it.bidQuote },
                totalQuoteQty = map.values.sumOf { it.askQuote + it.bidQuote },
                stackedBuy = buyStack,
                stackedSell = sellStack,
                duplicateTrades = duplicates[index],
                rejectedTrades = rejected[index],
                captureComplete = captureCompleteByWindow[window.openTimeMs] == true
            )
        }
        return FootprintResult(symbol.uppercase(), candles, acceptedCount, rejectedCount, duplicateCount)
    }

    private fun ratio(primary: Double, opposite: Double?): Double? {
        if (opposite == null || opposite <= 0.0 || primary <= 0.0) return null
        return primary / opposite * 100.0
    }

    private fun stacked(
        prices: List<BigDecimal>,
        map: TreeMap<BigDecimal, MutableLevel>,
        config: FootprintSettings,
        tick: BigDecimal,
        buy: Boolean
    ): Set<Double> {
        val qualifying = prices.map { price ->
            val level = map.getValue(price)
            val oppositePrice = if (buy) price.subtract(tick) else price.add(tick)
            val opposite = map[oppositePrice]?.let { if (buy) it.bidQuote else it.askQuote }
            val primary = if (buy) level.askQuote else level.bidQuote
            val value = ratio(primary, opposite) != null && (ratio(primary, opposite) ?: 0.0) >= config.imbalancePercent
            price to value
        }
        val result = linkedSetOf<Double>()
        var run = mutableListOf<BigDecimal>()
        var previous: BigDecimal? = null
        for ((price, qualifies) in qualifying) {
            val contiguous = previous == null || price.subtract(previous) == tick
            if (!contiguous || !qualifies) {
                if (run.size >= config.stackedLevels) result.addAll(run.map { it.toDouble() })
                run = mutableListOf()
            }
            if (qualifies) run.add(price)
            previous = price
        }
        if (run.size >= config.stackedLevels) result.addAll(run.map { it.toDouble() })
        return result
    }
}
