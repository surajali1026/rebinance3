package com.surajali.rebinance3.footprint

enum class FuturesVenue {
    BINANCE,
    OKX,
    BITGET,
    GATE_IO,
    MEXC,
    COINBASE_INTL,
    HYPERLIQUID,
    DYDX,
    GMX,
    JUPITER,
    PARADEX,
    LIGHTER,
    BINGX,
    KRAKEN,
    HTX,
    BITFINEX,
    ASTER,
    DERIBIT,
    BITSTAMP,
    BLOFIN,
    BITUNIX,
    UPBIT,
    BITHUMB,
    KUCOIN,
    CRYPTOCOM,
    HASHKEY,
    WOOFI,
    NADO,
    POLONIEX
}

data class FootprintTrade(
    val venue: FuturesVenue,
    val symbol: String,
    val timestampMs: Long,
    val price: Double,
    val baseQty: Double,
    val quoteQty: Double,
    val buyerIsAggressor: Boolean,
    val tradeId: String
)

data class FootprintSettings(
    val priceStep: Double = 0.0,
    val imbalancePercent: Double = 300.0,
    val stackedLevels: Int = 3,
    val minLevelQuoteVolume: Double = 0.0
) {
    fun normalized() = copy(
        priceStep = priceStep.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
        imbalancePercent = imbalancePercent.takeIf { it.isFinite() }?.coerceAtLeast(100.0) ?: 300.0,
        stackedLevels = stackedLevels.coerceAtLeast(2),
        minLevelQuoteVolume = minLevelQuoteVolume.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    )
}

data class FootprintLevel(
    val price: Double,
    val bidBaseQty: Double,
    val askBaseQty: Double,
    val bidQuoteQty: Double,
    val askQuoteQty: Double,
    val buyImbalancePercent: Double?,
    val sellImbalancePercent: Double?,
    val buyByVenue: Map<FuturesVenue, Double>,
    val sellByVenue: Map<FuturesVenue, Double>
) {
    val deltaQuoteQty: Double get() = askQuoteQty - bidQuoteQty
    val totalQuoteQty: Double get() = askQuoteQty + bidQuoteQty
}

data class FootprintCandle(
    val openTimeMs: Long,
    val closeTimeMs: Long,
    val levels: List<FootprintLevel>,
    val pocPrice: Double?,
    val deltaQuoteQty: Double,
    val totalQuoteQty: Double,
    val stackedBuy: Set<Double>,
    val stackedSell: Set<Double>,
    val duplicateTrades: Int,
    val rejectedTrades: Int,
    val captureComplete: Boolean
)

data class FootprintResult(
    val symbol: String,
    val candles: List<FootprintCandle>,
    val acceptedTradeCount: Int,
    val rejectedTradeCount: Int,
    val duplicateTradeCount: Int
)
