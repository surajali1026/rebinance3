package com.surajali.rebinance3.data.venue

import com.surajali.rebinance3.footprint.FootprintTrade
import com.surajali.rebinance3.footprint.FuturesVenue

enum class VenueMarketType { CEX, DEX }
enum class AdapterReadiness { IMPLEMENTED, PLANNED }

data class VenueDescriptor(
    val venue: FuturesVenue,
    val displayName: String,
    val marketType: VenueMarketType,
    val readiness: AdapterReadiness
)

/**
 * Contract for venue-specific public perpetual-market adapters.
 * Implementations must emit actual executions only and preserve native trade identity.
 */
interface VenueAdapter {
    val venue: FuturesVenue

    fun connect(
        canonicalSymbol: String,
        onTrade: (FootprintTrade) -> Unit,
        onStatus: (String) -> Unit
    )

    fun disconnect()
}

object VenueCatalog {
    val all: List<VenueDescriptor> = listOf(
        VenueDescriptor(FuturesVenue.BINANCE, "Binance USD-M", VenueMarketType.CEX, AdapterReadiness.IMPLEMENTED),
        VenueDescriptor(FuturesVenue.OKX, "OKX Perpetual", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.BITGET, "Bitget Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.HYPERLIQUID, "Hyperliquid", VenueMarketType.DEX, AdapterReadiness.IMPLEMENTED),
        VenueDescriptor(FuturesVenue.GATE_IO, "Gate Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.LIGHTER, "Lighter", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.BINGX, "BingX Perpetual", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.KRAKEN, "Kraken Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.HTX, "HTX Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.BITFINEX, "Bitfinex", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.ASTER, "Aster Perpetual", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.DERIBIT, "Deribit", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.COINBASE_INTL, "Coinbase International", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.BITSTAMP, "Bitstamp", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.BLOFIN, "BloFin", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.BITUNIX, "Bitunix", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.UPBIT, "Upbit", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.BITHUMB, "Bithumb", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.KUCOIN, "KuCoin Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.CRYPTOCOM, "Crypto.com", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.HASHKEY, "HashKey", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.MEXC, "MEXC Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.WOOFI, "WOOFi Pro", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.NADO, "Nado", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.POLONIEX, "Poloniex", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.DYDX, "dYdX", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.GMX, "GMX", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.JUPITER, "Jupiter Perps", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.PARADEX, "Paradex", VenueMarketType.DEX, AdapterReadiness.PLANNED)
    )

    fun selectable(includeCex: Boolean = true, includeDex: Boolean = true): List<VenueDescriptor> =
        all.filter { (includeCex && it.marketType == VenueMarketType.CEX) ||
            (includeDex && it.marketType == VenueMarketType.DEX) }
}
