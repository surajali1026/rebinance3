package com.surajali.rebinance3

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.surajali.rebinance3.footprint.AbsorptionCandidate
import com.surajali.rebinance3.footprint.AbsorptionSide
import com.surajali.rebinance3.data.BinanceFuturesHistoryClient
import com.surajali.rebinance3.data.BinanceFuturesTradeStream
import com.surajali.rebinance3.data.BinancePartialDepthStream
import com.surajali.rebinance3.data.BinanceSymbolRulesClient
import com.surajali.rebinance3.data.HyperliquidTradeStream
import com.surajali.rebinance3.data.PartialOrderBook
import com.surajali.rebinance3.footprint.CandleWindow
import com.surajali.rebinance3.footprint.FootprintCandle
import com.surajali.rebinance3.footprint.FootprintSettings
import com.surajali.rebinance3.footprint.FootprintTrade
import com.surajali.rebinance3.footprint.FuturesVenue
import com.surajali.rebinance3.footprint.PureFootprintEngine
import com.surajali.rebinance3.footprint.AbsorptionDetector
import java.util.Locale

private val Bg = Color(0xFF0B0E11)
private val Panel = Color(0xFF151A21)
private val Green = Color(0xFF00C087)
private val Red = Color(0xFFF6465D)
private val Muted = Color(0xFF8993A4)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ReBinance3Screen() }
    }
}

@Composable
private fun ReBinance3Screen() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        val context = LocalContext.current
        val preferences = remember(context) {
            context.getSharedPreferences("rebinance3_settings", android.content.Context.MODE_PRIVATE)
        }
        val trades = remember { mutableStateListOf<FootprintTrade>() }
        var selectedTab by remember { mutableStateOf("CHART") }
        var symbol by remember { mutableStateOf(preferences.getString("symbol", "BTCUSDT") ?: "BTCUSDT") }
        var inputSymbol by remember { mutableStateOf(symbol) }
        var watchlist by remember {
            mutableStateOf(
                (preferences.getString("watchlist", "BTCUSDT,ETHUSDT,SOLUSDT") ?: "BTCUSDT,ETHUSDT,SOLUSDT")
                    .split(",").filter { it.isNotBlank() }.distinct().take(8)
            )
        }
        var status by remember { mutableStateOf("Connecting") }
        var depthStatus by remember { mutableStateOf("Depth connecting") }
        var dexStatus by remember { mutableStateOf("Hyperliquid connecting") }
        var timeframe by remember { mutableStateOf(preferences.getLong("timeframe", 60_000L)) }
        var imbalance by remember { mutableStateOf(preferences.getFloat("imbalance", 300f).toDouble()) }
        var stackedLevels by remember { mutableStateOf(preferences.getInt("stackedLevels", 3)) }
        var priceTick by remember { mutableStateOf(0.0) }
        var candle by remember { mutableStateOf<FootprintCandle?>(null) }
        var totalTrades by remember { mutableStateOf(0) }
        var calculationScheduled by remember { mutableStateOf(false) }
        var book by remember { mutableStateOf<PartialOrderBook?>(null) }
        var absorption by remember { mutableStateOf<List<AbsorptionCandidate>>(emptyList()) }
        val mainHandler = remember { Handler(Looper.getMainLooper()) }
        val history = remember { BinanceFuturesHistoryClient() }
        val symbolRules = remember { BinanceSymbolRulesClient() }

        LaunchedEffect(symbol, timeframe, imbalance, stackedLevels, watchlist) {
            preferences.edit()
                .putString("symbol", symbol)
                .putLong("timeframe", timeframe)
                .putFloat("imbalance", imbalance.toFloat())
                .putInt("stackedLevels", stackedLevels)
                .putString("watchlist", watchlist.joinToString(","))
                .apply()
        }

        fun refreshFootprint() {
            if (trades.isEmpty()) {
                candle = null
                totalTrades = 0
                return
            }
            if (calculationScheduled) return
            calculationScheduled = true
            mainHandler.postDelayed({
                val snapshot = trades.toList()
                val symbolSnapshot = symbol
                val timeframeSnapshot = timeframe
                val tickSnapshot = priceTick
                val imbalanceSnapshot = imbalance
                val stackSnapshot = stackedLevels
                Thread {
                    val latestTime = snapshot.maxOf { it.timestampMs }
                    val end = (latestTime / timeframeSnapshot) * timeframeSnapshot
                    val windows = (19 downTo 0).map { offset ->
                        val start = end - offset * timeframeSnapshot
                        CandleWindow(start, start + timeframeSnapshot - 1)
                    }
                    val computed = PureFootprintEngine.calculate(
                        symbol = symbolSnapshot,
                        windows = windows,
                        trades = snapshot,
                        settings = FootprintSettings(
                            priceStep = tickSnapshot,
                            imbalancePercent = imbalanceSnapshot,
                            stackedLevels = stackSnapshot
                        )
                    ).candles.lastOrNull()
                    mainHandler.post {
                        if (symbol == symbolSnapshot && timeframe == timeframeSnapshot) {
                            candle = computed
                            totalTrades = trades.size
                        }
                        calculationScheduled = false
                        if (symbol != symbolSnapshot || timeframe != timeframeSnapshot ||
                            trades.size != snapshot.size || priceTick != tickSnapshot ||
                            imbalance != imbalanceSnapshot || stackedLevels != stackSnapshot
                        ) refreshFootprint()
                    }
                }.start()
            }, 120L)
        }

        val stream = remember {
            BinanceFuturesTradeStream(
                onTrade = { trade ->
                    mainHandler.post {
                        if (trade.symbol.equals(symbol, true)) {
                            trades.add(trade)
                            if (trades.size > 12000) trades.removeRange(0, trades.size - 10000)
                            refreshFootprint()
                            book?.let { absorption = AbsorptionDetector.detect(trades.toList(), it) }
                        }
                    }
                },
                onStatus = { message -> mainHandler.post { status = message } }
            )
        }
        val depthStream = remember {
            BinancePartialDepthStream(
                onBook = { nextBook ->
                    mainHandler.post {
                        if (nextBook.symbol.equals(symbol, true)) {
                            book = nextBook
                            absorption = AbsorptionDetector.detect(trades.toList(), nextBook)
                        }
                    }
                },
                onStatus = { message -> mainHandler.post { depthStatus = message } }
            )
        }

        val dexStream = remember {
            HyperliquidTradeStream(
                onTrade = { trade ->
                    mainHandler.post {
                        if (trade.symbol.equals(symbol, true)) {
                            trades.add(trade)
                            if (trades.size > 12000) trades.removeRange(0, trades.size - 10000)
                            refreshFootprint()
                            book?.let { absorption = AbsorptionDetector.detect(trades.toList(), it) }
                        }
                    }
                },
                onStatus = { message -> mainHandler.post { dexStatus = message } }
            )
        }

        fun connectSymbol(next: String) {
            val clean = next.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(20)
            if (clean.isBlank()) return
            symbol = clean
            inputSymbol = clean
            watchlist = (listOf(clean) + watchlist.filterNot { it == clean }).take(8)
            trades.clear()
            candle = null
            book = null
            absorption = emptyList()
            totalTrades = 0
            priceTick = 0.0
            status = "Loading recent trades"
            depthStatus = "Depth connecting"
            dexStream.disconnect()
            dexStream.connect(clean)
            symbolRules.loadPriceTick(clean) { result ->
                mainHandler.post {
                    if (symbol == clean) result.onSuccess { priceTick = it; refreshFootprint() }
                }
            }
            stream.disconnect()
            depthStream.disconnect()
            history.loadRecent(clean, 5000) { result ->
                mainHandler.post {
                    result.onSuccess { historical ->
                        if (symbol == clean) {
                            trades.addAll(historical)
                            if (trades.size > 12000) trades.removeRange(0, trades.size - 10000)
                            refreshFootprint()
                        }
                    }.onFailure {
                        if (symbol == clean) status = "History unavailable · live only"
                    }
                    if (symbol == clean) {
                        stream.connect(clean)
                        depthStream.connect(clean)
                    }
                }
            }
        }

        DisposableEffect(Unit) {
            connectSymbol(symbol)
            onDispose {
                stream.disconnect()
                depthStream.disconnect()
                dexStream.disconnect()
            }
        }

        Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth().background(Panel).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("WATCHLIST", "CHART", "ANALYSIS").forEach { tab ->
                        TextButton(onClick = { selectedTab = tab }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColors(contentColor = if (selectedTab == tab) Green else Muted)) {
                            Text(tab, fontSize = 11.sp, fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                if (selectedTab == "CHART") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("REBINANCE3", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                        Text("PURE FUTURES FOOTPRINT", color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(status, color = if (status.startsWith("LIVE")) Green else Color(0xFFFFB020), fontSize = 10.sp)
                        Text(depthStatus, color = if (depthStatus.contains("LIVE")) Green else Muted, fontSize = 9.sp)
                        Text(dexStatus, color = if (dexStatus.contains("LIVE")) Green else Muted, fontSize = 9.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = inputSymbol,
                        onValueChange = { inputSymbol = it.uppercase(Locale.US).filter { c -> c.isLetterOrDigit() }.take(20) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("USD-M symbol") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
                    )
                    Button(onClick = { connectSymbol(inputSymbol) }, colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                        Text("CONNECT", color = Bg, fontWeight = FontWeight.Bold)
                    }
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(watchlist) { savedSymbol ->
                        SmallChoice(savedSymbol, symbol == savedSymbol) { connectSymbol(savedSymbol) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("1m" to 60_000L, "5m" to 300_000L, "15m" to 900_000L).forEach { (label, value) ->
                        SmallChoice(label, timeframe == value) { timeframe = value; refreshFootprint() }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(if (priceTick > 0.0) "TICK ${priceTick}" else "TICK —", color = Muted, fontSize = 9.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("IMB", color = Muted, fontSize = 10.sp)
                    listOf(200.0, 300.0, 500.0).forEach { value ->
                        SmallChoice("${value.toInt()}%", imbalance == value) { imbalance = value; refreshFootprint() }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("STACK", color = Muted, fontSize = 10.sp)
                    listOf(2, 3, 4).forEach { value ->
                        SmallChoice(value.toString(), stackedLevels == value) { stackedLevels = value; refreshFootprint() }
                    }
                }
                Text("EXECUTED-TRADE CANDLES", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                TradePrintChart(trades.toList(), timeframe)
                DepthSnapshotChart(book)
                Row(
                    Modifier.fillMaxWidth().background(Panel).padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Metric("TRADES", totalTrades.toString(), Color.White)
                    Metric("DELTA", format(candle?.deltaQuoteQty ?: 0.0), if ((candle?.deltaQuoteQty ?: 0.0) >= 0) Green else Red)
                    Metric("TOTAL VOL", format(candle?.totalQuoteQty ?: 0.0), Color.White)
                    Metric("POC", candle?.pocPrice?.let { String.format(Locale.US, "%.2f", it) } ?: "—", Color(0xFFFFD166))
                }
                val binanceVolume = candle?.levels?.sumOf {
                    (it.buyByVenue[FuturesVenue.BINANCE] ?: 0.0) + (it.sellByVenue[FuturesVenue.BINANCE] ?: 0.0)
                } ?: 0.0
                val hyperliquidVolume = candle?.levels?.sumOf {
                    (it.buyByVenue[FuturesVenue.HYPERLIQUID] ?: 0.0) + (it.sellByVenue[FuturesVenue.HYPERLIQUID] ?: 0.0)
                } ?: 0.0
                Text(
                    "BINANCE ${format(binanceVolume)}   ·   HYPERLIQUID DEX ${format(hyperliquidVolume)}",
                    color = Muted,
                    fontSize = 9.sp
                )
                book?.let { current ->
                    Row(Modifier.fillMaxWidth().background(Panel).padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("BID ${current.bestBid?.let { String.format(Locale.US, "%.2f", it.price) } ?: "—"}", color = Green, fontSize = 11.sp)
                        Text("ASK ${current.bestAsk?.let { String.format(Locale.US, "%.2f", it.price) } ?: "—"}", color = Red, fontSize = 11.sp)
                        Text("TOP 20 BOOK", color = Muted, fontSize = 9.sp)
                    }
                }
                if (absorption.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().background(Panel).padding(8.dp)) {
                        Text("POTENTIAL ABSORPTION · HEURISTIC", color = Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        absorption.take(2).forEach { item ->
                            Text(
                                "${if (item.side == AbsorptionSide.BUYERS_ABSORBED) "BUYERS" else "SELLERS"} absorbed near ${String.format(Locale.US, "%.2f", item.price)} · flow ${format(item.aggressiveQuoteVolume)} / resting ${format(item.restingQuoteEstimate)}",
                                color = Color.White,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Text("PRICE", Modifier.weight(1.2f), color = Muted, fontSize = 9.sp)
                    Text("BID · SELL", Modifier.weight(1f), color = Red, fontSize = 9.sp)
                    Text("ASK · BUY", Modifier.weight(1f), color = Green, fontSize = 9.sp)
                    Text("IMBALANCE", Modifier.weight(1f), color = Muted, fontSize = 9.sp)
                }
                val rows = candle?.levels?.asReversed().orEmpty()
                if (rows.isEmpty()) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().background(Panel).padding(18.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Waiting for executed futures trades", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("Historical backfill + live aggTrade. Depth uses Binance top 20.", color = Muted, fontSize = 11.sp)
                        Text("No OHLCV estimation · Bybit excluded", color = Red, fontSize = 10.sp)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(rows) { level ->
                            val isPoc = level.price == candle?.pocPrice
                            val isStackedBuy = candle?.stackedBuy?.contains(level.price) == true
                            val isStackedSell = candle?.stackedSell?.contains(level.price) == true
                            Row(
                                Modifier.fillMaxWidth().background(if (isPoc) Color(0xFF34301D) else Panel).padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(String.format(Locale.US, "%.2f", level.price), Modifier.weight(1.2f), color = if (isPoc) Color(0xFFFFD166) else Color.White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                                Text(format(level.bidQuoteQty), Modifier.weight(1f), color = Red, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(format(level.askQuoteQty), Modifier.weight(1f), color = Green, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                val ratio = level.buyImbalancePercent ?: level.sellImbalancePercent
                                Text(
                                    when {
                                        isStackedBuy -> "BUY ${ratio?.toInt() ?: 0}%"
                                        isStackedSell -> "SELL ${ratio?.toInt() ?: 0}%"
                                        ratio != null -> "${ratio.toInt()}%"
                                        else -> "—"
                                    },
                                    Modifier.weight(1f),
                                    color = when { isStackedBuy -> Green; isStackedSell -> Red; else -> Muted },
                                    fontSize = 9.sp,
                                    fontWeight = if (isStackedBuy || isStackedSell) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                Text("POC = max traded volume · diagonal ${imbalance.toInt()}% · stacked $stackedLevels · tick ${if (priceTick > 0) priceTick else "loading"}", color = Muted, fontSize = 9.sp)
                } else if (selectedTab == "WATCHLIST") {
                    Text("FUTURES WATCHLIST", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Binance USD-M perpetual · Bybit excluded", color = Muted, fontSize = 11.sp)
                    Text("Recent symbols", color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(watchlist) { savedSymbol ->
                            Row(Modifier.fillMaxWidth().background(Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(savedSymbol, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("Tap to open live chart", color = Muted, fontSize = 10.sp)
                                }
                                TextButton(onClick = { connectSymbol(savedSymbol); selectedTab = "CHART" }) { Text("OPEN", color = Green) }
                            }
                        }
                    }
                    Text("TOP 200 / ALL / NEW / GAINERS / LOSERS, market cap, rank and 24h volume feed are not connected yet.", color = Color(0xFFFFD166), fontSize = 11.sp)
                } else {
                    Text("ORDER-FLOW ANALYSIS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("$symbol · ${timeframe / 60000}m · executed trades only", color = Muted, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth().background(Panel).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Metric("TRADES", totalTrades.toString(), Color.White)
                        Metric("DELTA", format(candle?.deltaQuoteQty ?: 0.0), if ((candle?.deltaQuoteQty ?: 0.0) >= 0) Green else Red)
                        Metric("QUOTE VOL", format(candle?.totalQuoteQty ?: 0.0), Color.White)
                    }
                    Row(Modifier.fillMaxWidth().background(Panel).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Metric("POC", candle?.pocPrice?.let { String.format(Locale.US, "%.2f", it) } ?: "—", Color(0xFFFFD166))
                        Metric("IMBALANCE", "${imbalance.toInt()}%", Green)
                        Metric("STACKED", stackedLevels.toString(), Color.White)
                    }
                    Text("POTENTIAL ABSORPTION · HEURISTIC", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    if (absorption.isEmpty()) Text("No current candidate", color = Muted, fontSize = 11.sp)
                    absorption.forEach { item ->
                        Text("${item.side} near ${String.format(Locale.US, "%.2f", item.price)} · flow ${format(item.aggressiveQuoteVolume)} / visible depth ${format(item.restingQuoteEstimate)}", color = Color.White, fontSize = 11.sp)
                    }
                    Text("Venue data: Binance + Hyperliquid. Absorption is estimated from partial visible depth, not confirmed replenishment.", color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun SmallChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = if (selected) Green else Muted)
    ) { Text(label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
}

@Composable
private fun Metric(label: String, value: String, color: Color) {
    Column {
        Text(label, color = Muted, fontSize = 8.sp)
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}

private fun format(value: Double): String = when {
    value >= 1_000_000_000 -> String.format(Locale.US, "%.2fB", value / 1_000_000_000)
    value >= 1_000_000 -> String.format(Locale.US, "%.2fM", value / 1_000_000)
    value >= 1_000 -> String.format(Locale.US, "%.2fK", value / 1_000)
    else -> String.format(Locale.US, "%.2f", value)
}


private data class TradePrintCandle(
    val openTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double
)

@Composable
private fun TradePrintChart(trades: List<FootprintTrade>, timeframe: Long) {
    val bars = remember(trades, timeframe) {
        trades.groupBy { (it.timestampMs / timeframe) * timeframe }
            .toSortedMap()
            .values
            .mapNotNull { bucket ->
                val ordered = bucket.sortedBy { it.timestampMs }
                if (ordered.isEmpty()) null else TradePrintCandle(
                    openTimeMs = ordered.first().timestampMs,
                    open = ordered.first().price,
                    high = ordered.maxOf { it.price },
                    low = ordered.minOf { it.price },
                    close = ordered.last().price
                )
            }.takeLast(36)
    }
    Canvas(Modifier.fillMaxWidth().height(142.dp).background(Panel)) {
        if (bars.isEmpty()) return@Canvas
        val minPrice = bars.minOf { it.low }
        val maxPrice = bars.maxOf { it.high }
        val range = (maxPrice - minPrice).takeIf { it > 0.0 } ?: (minPrice * 0.001).coerceAtLeast(0.01)
        val slot = size.width / bars.size
        val bodyWidth = (slot * 0.58f).coerceAtLeast(2.dp.toPx())
        bars.forEachIndexed { index, bar ->
            val x = slot * (index + 0.5f)
            fun y(price: Double): Float = (size.height - ((price - minPrice) / range * size.height).toFloat()).coerceIn(0f, size.height)
            val up = bar.close >= bar.open
            val color = if (up) Green else Red
            drawLine(color, Offset(x, y(bar.high)), Offset(x, y(bar.low)), strokeWidth = 1.4.dp.toPx())
            val top = minOf(y(bar.open), y(bar.close))
            val bottom = maxOf(y(bar.open), y(bar.close))
            drawRect(
                color = color,
                topLeft = Offset(x - bodyWidth / 2f, top),
                size = Size(bodyWidth, (bottom - top).coerceAtLeast(2.dp.toPx()))
            )
        }
    }
}


@Composable
private fun DepthSnapshotChart(book: PartialOrderBook?) {
    Text("VISIBLE TOP-20 DEPTH SNAPSHOT · BID / ASK", color = Muted, fontSize = 9.sp)
    Canvas(Modifier.fillMaxWidth().height(76.dp).background(Panel)) {
        val current = book ?: return@Canvas
        val bidLevels = current.bids.sortedByDescending { it.price }.take(5)
        val askLevels = current.asks.sortedBy { it.price }.take(5)
        val maxQty = (bidLevels + askLevels).maxOfOrNull { it.quantity }
            ?.takeIf { it > 0.0 } ?: return@Canvas
        val center = size.width / 2f
        val rowHeight = size.height / 5f
        val halfWidth = size.width * 0.44f
        for (index in 0 until 5) {
            val top = index * rowHeight + rowHeight * 0.12f
            val barHeight = rowHeight * 0.68f
            val bidQty = bidLevels.getOrNull(index)?.quantity ?: 0.0
            val askQty = askLevels.getOrNull(index)?.quantity ?: 0.0
            val bidWidth = (bidQty / maxQty * halfWidth).toFloat()
            val askWidth = (askQty / maxQty * halfWidth).toFloat()
            if (bidWidth > 0f) {
                drawRect(
                    color = Green.copy(alpha = 0.78f),
                    topLeft = Offset(center - bidWidth, top),
                    size = Size(bidWidth, barHeight)
                )
            }
            if (askWidth > 0f) {
                drawRect(
                    color = Red.copy(alpha = 0.78f),
                    topLeft = Offset(center, top),
                    size = Size(askWidth, barHeight)
                )
            }
        }
        drawLine(Muted.copy(alpha = 0.6f), Offset(center, 0f), Offset(center, size.height), 1.dp.toPx())
    }
}
