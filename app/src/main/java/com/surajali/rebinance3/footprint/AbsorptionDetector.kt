package com.surajali.rebinance3.footprint

import com.surajali.rebinance3.data.PartialOrderBook

enum class AbsorptionSide { BUYERS_ABSORBED, SELLERS_ABSORBED }

data class AbsorptionCandidate(
    val side: AbsorptionSide,
    val price: Double,
    val aggressiveQuoteVolume: Double,
    val restingQuoteEstimate: Double,
    val aggressionToRestingRatio: Double,
    val observedAtMs: Long
)

/**
 * Heuristic candidate only: top-20 depth is a snapshot, not proof of replenishment.
 * A confirmed absorption label requires synchronized order-book event history.
 */
object AbsorptionDetector {
    fun detect(
        trades: List<FootprintTrade>,
        book: PartialOrderBook,
        lookbackMs: Long = 3_000,
        minimumAggressiveQuote: Double = 25_000.0,
        minimumRestingQuote: Double = 10_000.0,
        maxRatio: Double = 3.0
    ): List<AbsorptionCandidate> {
        val from = book.eventTimeMs - lookbackMs
        val recent = trades.filter {
            it.venue == FuturesVenue.BINANCE &&
                it.symbol.equals(book.symbol, true) &&
                it.timestampMs in from..book.eventTimeMs &&
                it.price.isFinite() && it.quoteQty.isFinite() && it.quoteQty > 0.0
        }
        val result = mutableListOf<AbsorptionCandidate>()
        val buyFlow = recent.filter { it.buyerIsAggressor }.groupBy { it.price }
        for ((price, prints) in buyFlow) {
            val aggressive = prints.sumOf { it.quoteQty }
            val restingQty = book.asks.firstOrNull { kotlin.math.abs(it.price - price) < 1e-8 }?.quantity ?: 0.0
            val restingQuote = restingQty * price
            if (aggressive >= minimumAggressiveQuote && restingQuote >= minimumRestingQuote &&
                aggressive / restingQuote <= maxRatio
            ) result.add(AbsorptionCandidate(AbsorptionSide.BUYERS_ABSORBED, price, aggressive, restingQuote, aggressive / restingQuote, book.eventTimeMs))
        }
        val sellFlow = recent.filter { !it.buyerIsAggressor }.groupBy { it.price }
        for ((price, prints) in sellFlow) {
            val aggressive = prints.sumOf { it.quoteQty }
            val restingQty = book.bids.firstOrNull { kotlin.math.abs(it.price - price) < 1e-8 }?.quantity ?: 0.0
            val restingQuote = restingQty * price
            if (aggressive >= minimumAggressiveQuote && restingQuote >= minimumRestingQuote &&
                aggressive / restingQuote <= maxRatio
            ) result.add(AbsorptionCandidate(AbsorptionSide.SELLERS_ABSORBED, price, aggressive, restingQuote, aggressive / restingQuote, book.eventTimeMs))
        }
        return result.sortedByDescending { it.aggressiveQuoteVolume }
    }
}
