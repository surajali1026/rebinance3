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
        VenueDescriptor(FuturesVenue.GATE_IO, "Gate.io Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.MEXC, "MEXC Futures", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.COINBASE_INTL, "Coinbase International", VenueMarketType.CEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.HYPERLIQUID, "Hyperliquid", VenueMarketType.DEX, AdapterReadiness.IMPLEMENTED),
        VenueDescriptor(FuturesVenue.DYDX, "dYdX", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.GMX, "GMX", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.JUPITER, "Jupiter Perps", VenueMarketType.DEX, AdapterReadiness.PLANNED),
        VenueDescriptor(FuturesVenue.PARADEX, "Paradex", VenueMarketType.DEX, AdapterReadiness.PLANNED)
    )

    fun selectable(includeCex: Boolean = true, includeDex: Boolean = true): List<VenueDescriptor> =
        all.filter { (includeCex && it.marketType == VenueMarketType.CEX) ||
            (includeDex && it.marketType == VenueMarketType.DEX) }
}
