package com.surajali.rebinance3.footprint

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.TreeMap
import kotlin.math.max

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
            val rows = prices.mapIndexed { rowIndex, price ->
                val current = map.getValue(price)
                val buyOpposite = prices.getOrNull(rowIndex - 1)?.let { map.getValue(it).bidQuote }
                val sellOpposite = prices.getOrNull(rowIndex + 1)?.let { map.getValue(it).askQuote }
                val buyRatio = ratio(current.askQuote, buyOpposite)
                val sellRatio = ratio(current.bidQuote, sellOpposite)
                FootprintLevel(
                    price = price.toDouble(),
                    bidBaseQty = current.bidBase,
                    askBaseQty = current.askBase,
                    bidQuoteQty = current.bidQuote,
                    askQuoteQty = current.askQuote,
                    buyImbalancePercent = buyRatio,
                    sellImbalancePercent = sellRatio,
                    buyByVenue = current.buyVenue.toMap(),
                    sellByVenue = current.sellVenue.toMap()
                )
            }.filter { it.totalQuoteQty >= config.minLevelQuoteVolume }

            val buyStack = stacked(prices, map, config, true)
            val sellStack = stacked(prices, map, config, false)
            val poc = rows.maxByOrNull { it.totalQuoteQty }?.price
            FootprintCandle(
                openTimeMs = window.openTimeMs,
                closeTimeMs = window.closeTimeMs,
                levels = rows,
                pocPrice = poc,
                deltaQuoteQty = rows.sumOf { it.deltaQuoteQty },
                totalQuoteQty = rows.sumOf { it.totalQuoteQty },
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
        buy: Boolean
    ): Set<Double> {
        val qualifying = prices.mapIndexed { i, p ->
            val level = map.getValue(p)
            val opposite = if (buy) prices.getOrNull(i - 1)?.let { map.getValue(it).bidQuote }
                           else prices.getOrNull(i + 1)?.let { map.getValue(it).askQuote }
            val primary = if (buy) level.askQuote else level.bidQuote
            val ratio = ratio(primary, opposite)
            p to (ratio != null && ratio >= config.imbalancePercent && primary > 0.0)
        }
        val result = linkedSetOf<Double>()
        var run = mutableListOf<BigDecimal>()
        for ((price, qualifies) in qualifying) {
            if (qualifies) run.add(price) else {
                if (run.size >= config.stackedLevels) result.addAll(run.map { it.toDouble() })
                run = mutableListOf()
            }
        }
        if (run.size >= config.stackedLevels) result.addAll(run.map { it.toDouble() })
        return result
    }
}
