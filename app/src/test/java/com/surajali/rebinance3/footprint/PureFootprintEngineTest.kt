package com.surajali.rebinance3.footprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PureFootprintEngineTest {
    @Test
    fun onlyExecutedTradesCreateLevelsAndDuplicatesAreIgnored() {
        val trades = listOf(
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_000, 100.0, 2.0, 200.0, true, "t1"),
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_001, 100.0, 1.0, 100.0, false, "t2"),
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_002, 100.0, 2.0, 200.0, true, "t1")
        )
        val result = PureFootprintEngine.calculate(
            "BTCUSDT",
            listOf(CandleWindow(1_000, 1_999)),
            trades
        )
        val candle = result.candles.single()
        assertEquals(1, candle.levels.size)
        assertEquals(200.0, candle.levels.single().askQuoteQty, 0.0001)
        assertEquals(100.0, candle.levels.single().bidQuoteQty, 0.0001)
        assertEquals(1, result.duplicateTradeCount)
        assertEquals(2, result.acceptedTradeCount)
        assertFalse(candle.captureComplete)
    }

    @Test
    fun identicalNativeTradeIdsFromDifferentVenuesRemainDistinct() {
        val trades = listOf(
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_000, 100.0, 1.0, 100.0, true, "same-id"),
            FootprintTrade(FuturesVenue.HYPERLIQUID, "BTCUSDT", 1_000, 100.0, 2.0, 200.0, true, "same-id")
        )
        val result = PureFootprintEngine.calculate("BTCUSDT", listOf(CandleWindow(1_000, 1_999)), trades)
        assertEquals(2, result.acceptedTradeCount)
        assertEquals(0, result.duplicateTradeCount)
        assertEquals(300.0, result.candles.single().totalQuoteQty, 0.0001)
    }

    @Test
    fun noTradesMeansNoSyntheticFootprintRows() {
        val result = PureFootprintEngine.calculate(
            "ETHUSDT",
            listOf(CandleWindow(10_000, 19_999)),
            emptyList()
        )
        assertTrue(result.candles.single().levels.isEmpty())
        assertEquals(0.0, result.candles.single().totalQuoteQty, 0.0)
    }

    @Test
    fun groupsPricesOnlyWhenUserSetsPriceStep() {
        val trades = listOf(
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_000, 100.1, 1.0, 100.1, true, "a"),
            FootprintTrade(FuturesVenue.OKX, "BTCUSDT", 1_001, 100.2, 1.0, 100.2, false, "b")
        )
        val result = PureFootprintEngine.calculate(
            "BTCUSDT",
            listOf(CandleWindow(1_000, 2_000)),
            trades,
            FootprintSettings(priceStep = 1.0)
        )
        assertEquals(1, result.candles.single().levels.size)
        assertEquals(100.0, result.candles.single().levels.single().price, 0.0001)
    }

    @Test
    fun diagonalImbalanceUsesExactExchangeTickAndNotNearestTradedPrice() {
        val trades = listOf(
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_000, 100.0, 1.0, 100.0, false, "b0"),
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_001, 100.1, 4.0, 400.4, true, "a1"),
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_002, 100.2, 1.0, 100.2, false, "b2")
        )
        val result = PureFootprintEngine.calculate(
            "BTCUSDT",
            listOf(CandleWindow(1_000, 2_000)),
            trades,
            FootprintSettings(priceStep = 0.1, imbalancePercent = 300.0)
        )
        val middle = result.candles.single().levels.first { kotlin.math.abs(it.price - 100.1) < 1e-8 }
        assertEquals(400.4 / 100.0 * 100.0, middle.buyImbalancePercent!!, 0.001)
        val upper = result.candles.single().levels.first { kotlin.math.abs(it.price - 100.2) < 1e-8 }
        assertEquals(null, upper.buyImbalancePercent)
    }

    @Test
    fun diagonalDoesNotCompareAcrossMissingTickAndPocUsesAllTrades() {
        val trades = listOf(
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_000, 100.0, 10.0, 1000.0, true, "large"),
            FootprintTrade(FuturesVenue.BINANCE, "BTCUSDT", 1_001, 100.2, 1.0, 100.0, false, "small")
        )
        val candle = PureFootprintEngine.calculate(
            "BTCUSDT",
            listOf(CandleWindow(1_000, 2_000)),
            trades,
            FootprintSettings(priceStep = 0.1, minLevelQuoteVolume = 500.0)
        ).candles.single()
        assertEquals(100.0, candle.pocPrice!!, 0.0001)
        assertEquals(1, candle.levels.size)
        assertEquals(null, candle.levels.single().sellImbalancePercent)
    }
}
