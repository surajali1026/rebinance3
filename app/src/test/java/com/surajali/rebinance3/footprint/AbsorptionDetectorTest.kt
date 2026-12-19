package com.surajali.rebinance3.footprint

import com.surajali.rebinance3.data.BookLevel
import com.surajali.rebinance3.data.PartialOrderBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AbsorptionDetectorTest {
    @Test
    fun detectsOnlyPotentialBuyAbsorptionWhenRestingAskRemains() {
        val prints = listOf(
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 2_000, 100.0, 500.0, 50_000.0, true, "agg-1")
        )
        val book = PartialOrderBook(
            symbol = "BTCUSDT",
            eventTimeMs = 2_500,
            bids = listOf(BookLevel(99.9, 500.0)),
            asks = listOf(BookLevel(100.0, 300.0))
        )
        val candidates = AbsorptionDetector.detect(
            prints,
            book,
            minimumAggressiveQuote = 25_000.0,
            minimumRestingQuote = 10_000.0,
            maxRatio = 3.0
        )
        assertEquals(1, candidates.size)
        assertEquals(AbsorptionSide.BUYERS_ABSORBED, candidates.single().side)
        assertTrue(candidates.single().restingQuoteEstimate >= 10_000.0)
    }

    @Test
    fun doesNotCallItAbsorptionWhenNoRestingLiquidityIsVisible() {
        val prints = listOf(
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 2_000, 100.0, 500.0, 50_000.0, true, "agg-2")
        )
        val book = PartialOrderBook("BTCUSDT", 2_500, emptyList(), emptyList())
        assertTrue(AbsorptionDetector.detect(prints, book).isEmpty())
    }
}
