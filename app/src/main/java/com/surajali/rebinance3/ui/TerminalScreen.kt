package com.surajali.rebinance3.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.surajali.rebinance3.data.BinanceFuturesHistoryClient
import com.surajali.rebinance3.data.BinanceFuturesTradeStream
import com.surajali.rebinance3.data.BinancePartialDepthStream
import com.surajali.rebinance3.data.PartialOrderBook
import com.surajali.rebinance3.data.HyperliquidTradeStream
import com.surajali.rebinance3.footprint.CandleWindow
import com.surajali.rebinance3.footprint.FootprintSettings
import com.surajali.rebinance3.footprint.FootprintTrade
import com.surajali.rebinance3.footprint.PureFootprintEngine
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import java.util.concurrent.TimeUnit

private val Bg = Color(0xFF080B10)
private val Panel = Color(0xFF111821)
private val Panel2 = Color(0xFF18222E)
private val Green = Color(0xFF20C997)
private val Red = Color(0xFFFF596B)
private val Muted = Color(0xFF8291A4)
private val TextMain = Color(0xFFEAF0F6)
private val Gold = Color(0xFFF2C66D)

private data class Kline(val time: Long, val open: Double, val high: Double, val low: Double, val close: Double, val volume: Double)
private data class VenueOption(val id: String, val label: String, val dex: Boolean, val ready: Boolean)

@Composable
fun TerminalScreen() {
    val appContext = LocalContext.current
    val prefs = remember(appContext) { appContext.getSharedPreferences("terminal_preferences", Context.MODE_PRIVATE) }
    val client = remember { OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build() }
    var tab by remember { mutableStateOf("CHART") }
    var symbol by remember { mutableStateOf("BTCUSDT") }
    var symbolInput by remember { mutableStateOf("BTCUSDT") }
    var interval by remember { mutableStateOf("1m") }
    var priceSource by remember { mutableStateOf("LAST") }
    var klines by remember { mutableStateOf<List<Kline>>(emptyList()) }
    var feedState by remember { mutableStateOf("Connecting Binance Futures…") }
    var showSettings by remember { mutableStateOf(false) }
    var showFootprint by remember { mutableStateOf(true) }
    var showSymbolEditor by remember { mutableStateOf(false) }
    var watchlist by remember(prefs) { mutableStateOf(prefs.getStringSet("watchlist", null)?.toList() ?: listOf("BTCUSDT", "ETHUSDT", "SOLUSDT", "BNBUSDT", "XRPUSDT")) }
    var selectedVenues by remember(prefs) { mutableStateOf(prefs.getStringSet("selected_venues", null)?.toSet() ?: venueList.map { it.id }.toSet()) }
    var venueScope by remember { mutableStateOf("ALL") }
    var footprintMode by remember { mutableStateOf("BID × ASK") }
    var volumeUnit by remember { mutableStateOf("QUOTE (USDT)") }
    var priceGrouping by remember { mutableStateOf("AUTO TICK") }
    var customTick by remember { mutableStateOf("0.1") }
    var imbalance by remember { mutableFloatStateOf(300f) }
    var stacked by remember { mutableIntStateOf(3) }
    var minVolume by remember { mutableStateOf("0") }
    var showPoc by remember { mutableStateOf(true) }
    var showValueArea by remember { mutableStateOf(false) }
    var valueAreaPercent by remember { mutableFloatStateOf(70f) }
    var showUnfinishedAuction by remember { mutableStateOf(true) }
    var showZeroPrint by remember { mutableStateOf(false) }
    var showCvd by remember { mutableStateOf(true) }
    var showDelta by remember { mutableStateOf(true) }
    var showVolumeProfile by remember { mutableStateOf(false) }
    var historyDepth by remember { mutableStateOf("24 HOURS") }
    var domDepth by remember { mutableStateOf("20") }
    var domRows by remember { mutableStateOf("PER EXCHANGE") }
    var tradeTape by remember { mutableStateOf<List<FootprintTrade>>(emptyList()) }
    val pendingTrades = remember { mutableListOf<FootprintTrade>() }
    var footprintFeedStatus by remember { mutableStateOf("Footprint feed stopped") }
    var historyStatus by remember { mutableStateOf("History not loaded") }
    var domBook by remember { mutableStateOf<PartialOrderBook?>(null) }
    var domStatus by remember { mutableStateOf("DOM stopped") }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val historyClient = remember { BinanceFuturesHistoryClient() }

    DisposableEffect(tab, showFootprint, symbol, selectedVenues, venueScope) {
        if (tab == "CHART" && showFootprint) {
            val binanceEnabled = venueScope == "ALL" || "BINANCE" in selectedVenues
            val hyperEnabled = venueScope == "ALL" || "HYPERLIQUID" in selectedVenues
            val binance = if (binanceEnabled) BinanceFuturesTradeStream(
                onTrade = { trade -> synchronized(pendingTrades) { pendingTrades.add(trade) } },
                onStatus = { status -> mainHandler.post { footprintFeedStatus = status } }
            ) else null
            val hyper = if (hyperEnabled) HyperliquidTradeStream(
                onTrade = { trade -> synchronized(pendingTrades) { pendingTrades.add(trade) } },
                onStatus = { status -> mainHandler.post { footprintFeedStatus = status } }
            ) else null
            val depth = if (binanceEnabled) BinancePartialDepthStream(
                onBook = { book -> mainHandler.post { domBook = book } },
                onStatus = { status -> mainHandler.post { domStatus = status } }
            ) else null
            binance?.connect(symbol)
            hyper?.connect(symbol)
            depth?.connect(symbol)
            onDispose { binance?.disconnect(); hyper?.disconnect(); depth?.disconnect(); domBook = null; domStatus = "DOM stopped" }
        } else onDispose { }
    }

    LaunchedEffect(tab, showFootprint) {
        if (tab == "CHART" && showFootprint) {
            while (true) {
                delay(250)
                val batch = synchronized(pendingTrades) { pendingTrades.toList().also { pendingTrades.clear() } }
                if (batch.isNotEmpty()) tradeTape = (tradeTape + batch).takeLast(20000)
            }
        }
    }

    LaunchedEffect(tab, showFootprint, symbol, venueScope, selectedVenues) {
        if (tab == "CHART" && showFootprint && (venueScope == "ALL" || "BINANCE" in selectedVenues)) {
            historyStatus = "Loading recent Binance executions…"
            historyClient.loadRecent(symbol, 5000) { result -> mainHandler.post {
                result.onSuccess { rows ->
                    tradeTape = (tradeTape + rows).distinctBy { it.venue.name + ":" + it.symbol + ":" + it.tradeId }.sortedBy { it.timestampMs }.takeLast(20000)
                    historyStatus = "Binance history loaded: " + rows.size + " trades"
                }.onFailure { error -> historyStatus = "History unavailable: " + (error.message ?: "unknown error") }
            } }
        }
    }

    val footprintResult = remember(tradeTape, symbol, interval, imbalance, stacked, minVolume, customTick, priceGrouping, venueScope, selectedVenues) {
        val tick = customTick.toDoubleOrNull() ?: 0.0
        val step = when (priceGrouping) { "1 TICK" -> tick; "2 TICKS" -> tick * 2; "5 TICKS" -> tick * 5; "CUSTOM" -> tick; else -> 0.0 }
        val duration = when (interval) { "1m" -> 60000L; "3m" -> 180000L; "5m" -> 300000L; "15m" -> 900000L; "1h" -> 3600000L; "4h" -> 14400000L; else -> 86400000L }
        val now = System.currentTimeMillis(); val currentOpen = now / duration * duration
        val windows = (29 downTo 0).map { offset -> val open = currentOpen - offset * duration; CandleWindow(open, open + duration - 1) }
        val selected = tradeTape.filter { (venueScope == "ALL" || it.venue.name in selectedVenues) && it.symbol.equals(symbol, true) }
        PureFootprintEngine.calculate(symbol, windows, selected, FootprintSettings(step, imbalance.toDouble(), stacked, minVolume.toDoubleOrNull() ?: 0.0))
    }

    LaunchedEffect(watchlist) { prefs.edit().putStringSet("watchlist", watchlist.toSet()).apply() }
    LaunchedEffect(selectedVenues) { prefs.edit().putStringSet("selected_venues", selectedVenues).apply() }

    LaunchedEffect(symbol, interval, priceSource) {
        while (true) {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val endpoint = when (priceSource) { "MARK" -> "markPriceKlines"; "INDEX" -> "indexPriceKlines"; else -> "klines" }
                    val key = if (priceSource == "INDEX") "pair" else "symbol"
                    val url = "https://fapi.binance.com/fapi/v1/$endpoint?$key=$symbol&interval=$interval&limit=100"
                    val request = Request.Builder().url(url).get().build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val array = JSONArray(response.body?.string() ?: "[]")
                        buildList {
                            for (i in 0 until array.length()) {
                                val row = array.getJSONArray(i)
                                add(Kline(row.getLong(0), row.getString(1).toDouble(), row.getString(2).toDouble(), row.getString(3).toDouble(), row.getString(4).toDouble(), row.getString(5).toDouble()))
                            }
                        }
                    }
                }
            }
            result.onSuccess { klines = it; feedState = "BINANCE USD-M · $priceSource CANDLES" }
                .onFailure { feedState = "Binance feed unavailable · ${it.message ?: "retrying"}" }
            delay(2500)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Green, onBackground = TextMain,
        onSurface = TextMain, secondary = Muted
    )) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column(Modifier.fillMaxSize()) {
                TopHeader(feedState)
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WATCHLIST", "CHART", "ANALYSIS").forEach { item ->
                        val active = tab == item
                        Box(Modifier.weight(1f).background(if (active) Panel2 else Bg, RoundedCornerShape(9.dp))
                            .border(1.dp, if (active) Green.copy(alpha = .55f) else Panel2, RoundedCornerShape(9.dp))
                            .clickable { tab = item }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text(item, color = if (active) Green else Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                when (tab) {
                    "WATCHLIST" -> WatchlistTab(watchlist, { watchlist = it }, { symbol = it; symbolInput = it; tab = "CHART" })
                    "CHART" -> {
                        ChartTab(
                            symbol, symbolInput, { symbolInput = it.uppercase(Locale.US).filter(Char::isLetterOrDigit).take(20) },
                            { showSymbolEditor = true }, interval, { interval = it }, priceSource, { priceSource = it },
                            klines, feedState, showFootprint, { showFootprint = it }, { showSettings = true },
                            Modifier.weight(if (showFootprint) 0.52f else 1f)
                        )
                        if (showFootprint) FootprintTab(
                            symbol, venueScope, { venueScope = it }, selectedVenues, { selectedVenues = it },
                            footprintMode, { footprintMode = it }, volumeUnit, { volumeUnit = it },
                            imbalance, { imbalance = it }, stacked, { stacked = it },
                            showPoc, { showPoc = it }, showValueArea, { showValueArea = it },
                            showCvd, { showCvd = it }, showDelta, { showDelta = it },
                            { showSettings = true }, footprintResult, footprintFeedStatus, historyStatus, interval, domBook, domStatus,
                            Modifier.weight(0.48f)
                        )
                    }
                    else -> CandleAnalysisTab(symbol, interval, priceSource, klines)
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }

    if (showSymbolEditor) {
        AlertDialog(onDismissRequest = { showSymbolEditor = false }, title = { Text("Open Binance Futures symbol") },
            text = { OutlinedTextField(symbolInput, { symbolInput = it.uppercase(Locale.US) }, singleLine = true, label = { Text("e.g. BTCUSDT") }) },
            confirmButton = { TextButton(onClick = { if (symbolInput.isNotBlank()) { symbol = symbolInput; if (symbol !in watchlist) watchlist = listOf(symbol) + watchlist; showSymbolEditor = false } }) { Text("OPEN") } },
            dismissButton = { TextButton(onClick = { showSymbolEditor = false }) { Text("CANCEL") } })
    }
    if (showSettings) {
        FootprintSettingsDialog(
            onClose = { showSettings = false }, venueScope = venueScope, onScope = { venueScope = it },
            selectedVenues = selectedVenues, onVenues = { selectedVenues = it },
            mode = footprintMode, onMode = { footprintMode = it }, unit = volumeUnit, onUnit = { volumeUnit = it },
            grouping = priceGrouping, onGrouping = { priceGrouping = it }, customTick = customTick, onTick = { customTick = it },
            imbalance = imbalance, onImbalance = { imbalance = it }, stacked = stacked, onStacked = { stacked = it },
            minVolume = minVolume, onMinVolume = { minVolume = it }, showPoc = showPoc, onPoc = { showPoc = it },
            showValueArea = showValueArea, onValueArea = { showValueArea = it }, valueArea = valueAreaPercent, onValueAreaPercent = { valueAreaPercent = it },
            unfinished = showUnfinishedAuction, onUnfinished = { showUnfinishedAuction = it }, zeroPrint = showZeroPrint, onZeroPrint = { showZeroPrint = it },
            cvd = showCvd, onCvd = { showCvd = it }, delta = showDelta, onDelta = { showDelta = it },
            profile = showVolumeProfile, onProfile = { showVolumeProfile = it }, historyDepth = historyDepth, onHistory = { historyDepth = it },
            domDepth = domDepth, onDomDepth = { domDepth = it }, domRows = domRows, onDomRows = { domRows = it }
        )
    }
}

@Composable
private fun TopHeader(status: String) {
    Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("REBINANCE ORDER FLOW", color = TextMain, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.sp)
            Text("CEX + DEX ORDER FLOW", color = Green, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("●", color = if (status.contains("CANDLES")) Green else Gold, fontSize = 10.sp)
            Text(if (status.contains("CANDLES")) "BINANCE FUTURES" else "CONNECTING", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun ChartTab(
    symbol: String, symbolInput: String, onSymbolInput: (String) -> Unit, onEditSymbol: () -> Unit,
    interval: String, onInterval: (String) -> Unit, source: String, onSource: (String) -> Unit,
    bars: List<Kline>, status: String, footprintEnabled: Boolean, onFootprint: (Boolean) -> Unit,
    onFootprintSettings: () -> Unit, modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(symbol, color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("BINANCE USD-M PERPETUAL", color = Muted, fontSize = 9.sp)
            }
            TextButton(onClick = onEditSymbol) { Text("CHANGE", color = Green, fontSize = 10.sp) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("LAST", "MARK", "INDEX").forEach { choice -> Choice(choice, source == choice) { onSource(choice) } }
            Spacer(Modifier.width(8.dp))
            listOf("1m", "3m", "5m", "15m", "1h", "4h", "1d").forEach { choice -> Choice(choice, interval == choice) { onInterval(choice) } }
        }
        if (bars.isNotEmpty()) {
            val latest = bars.last()
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("$source PRICE · LATEST BAR CLOSE", color = Muted, fontSize = 8.sp)
                    Text(String.format(Locale.US, "%,.2f", latest.close), color = if (latest.close >= latest.open) Green else Red, fontSize = 21.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("BAR VOLUME", color = Muted, fontSize = 8.sp)
                    Text(String.format(Locale.US, "%,.2f", latest.volume), color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SettingToggle("FOOTPRINT INDICATOR", footprintEnabled, onFootprint)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onFootprintSettings) { Text("EXCHANGE / SETTINGS", color = Green, fontSize = 9.sp) }
        }
        Text("CANDLE CHART · PINCH TO ZOOM · DRAG TO PAN", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        BinanceCandleChart(bars, Modifier.fillMaxWidth().weight(1f))
        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(status, color = if (status.contains("CANDLES")) Green else Gold, fontSize = 9.sp)
            Text("SOURCE: BINANCE ${source} PRICE", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun BinanceCandleChart(bars: List<Kline>, modifier: Modifier = Modifier) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    Canvas(
        modifier.background(Bg).pointerInput(bars.size) {
            detectTransformGestures { _, pan, zoomChange, _ ->
                zoom = (zoom * zoomChange).coerceIn(0.5f, 5f)
                panX = (panX + pan.x).coerceIn(-size.width * 0.8f, size.width * 0.8f)
            }
        }
    ) {
        if (bars.isEmpty()) return@Canvas
        val count = (80f / zoom).toInt().coerceIn(12, 100)
        val end = (bars.size + (panX / (size.width / count)).toInt()).coerceIn(1, bars.size)
        val start = (end - count).coerceAtLeast(0)
        val visible = bars.subList(start, end)
        if (visible.isEmpty()) return@Canvas
        val minP = visible.minOf { it.low }
        val maxP = visible.maxOf { it.high }
        val pad = ((maxP - minP) * .08).coerceAtLeast(maxP * .0005)
        val low = minP - pad
        val high = maxP + pad
        val range = (high - low).coerceAtLeast(1e-9)
        val chartWidth = size.width * .91f
        val chartHeight = size.height * .88f
        val topPad = size.height * .04f
        val slot = chartWidth / visible.size
        val bodyW = (slot * .64f).coerceAtLeast(2.dp.toPx())
        for (i in 0..4) {
            val y = topPad + chartHeight * i / 4f
            drawLine(Panel2, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        visible.forEachIndexed { index, k ->
            val x = slot * (index + .5f)
            fun y(price: Double) = topPad + ((high - price) / range * chartHeight).toFloat()
            val up = k.close >= k.open
            val color = if (up) Green else Red
            drawLine(color, Offset(x, y(k.high)), Offset(x, y(k.low)), 1.2.dp.toPx(), cap = StrokeCap.Round)
            val top = minOf(y(k.open), y(k.close))
            val bottom = maxOf(y(k.open), y(k.close))
            drawRect(color, Offset(x - bodyW / 2f, top), Size(bodyW, (bottom - top).coerceAtLeast(1.5.dp.toPx())))
            val volumeH = (k.volume / (visible.maxOf { it.volume }.coerceAtLeast(1e-9)) * size.height * .12).toFloat()
            drawRect(color.copy(alpha = .22f), Offset(x - bodyW / 2f, size.height - volumeH), Size(bodyW, volumeH))
        }
        val last = visible.last()
        val lastY = topPad + ((high - last.close) / range * chartHeight).toFloat()
        drawLine(Gold.copy(alpha = .8f), Offset(0f, lastY), Offset(size.width, lastY), 1.dp.toPx())
    }
}

@Composable
private fun WatchlistTab(items: List<String>, onItems: (List<String>) -> Unit, onOpen: (String) -> Unit) {
    var newSymbol by remember { mutableStateOf("") }
    var tickers by remember { mutableStateOf<Map<String, Pair<Double, Double>>>(emptyMap()) }
    val tickerClient = remember { OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build() }
    LaunchedEffect(items) {
        while (true) {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val request = Request.Builder().url("https://fapi.binance.com/fapi/v1/ticker/24hr").get().build()
                    tickerClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("Ticker HTTP ${response.code}")
                        val array = JSONArray(response.body?.string() ?: "[]")
                        buildMap {
                            for (i in 0 until array.length()) {
                                val row = array.getJSONObject(i)
                                val name = row.optString("symbol")
                                if (name in items) put(name, row.optString("lastPrice").toDouble() to row.optString("priceChangePercent").toDouble())
                            }
                        }
                    }
                }
            }
            result.onSuccess { tickers = it }
            delay(5000)
        }
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("FUTURES WATCHLIST", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(newSymbol, { newSymbol = it.uppercase(Locale.US).filter(Char::isLetterOrDigit) }, Modifier.weight(1f), singleLine = true, label = { Text("Add symbol") })
            Button(onClick = { if (newSymbol.isNotBlank()) { onItems((items + newSymbol).distinct()); newSymbol = "" } }) { Text("ADD") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(items) { item ->
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(9.dp)).clickable { onOpen(item) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item, color = TextMain, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        val quote = tickers[item]
                        Text(if (quote == null) "Binance USD-M perpetual · loading price" else
                            String.format(Locale.US, "$%,.2f  %+.2f%%", quote.first, quote.second),
                            color = if ((quote?.second ?: 0.0) >= 0) Green else Red, fontSize = 9.sp)
                    }
                    Text("OPEN CHART  ›", color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { onItems(items - item) }) { Text("×", color = Red) }
                }
            }
        }
    }
}

@Composable
private fun CandleAnalysisTab(symbol: String, interval: String, source: String, bars: List<Kline>) {
    val last = bars.lastOrNull()
    val previous = bars.getOrNull(bars.lastIndex - 1)
    val averageVolume = bars.takeLast(20).map { it.volume }.average().takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val range = last?.let { it.high - it.low } ?: 0.0
    val body = last?.let { kotlin.math.abs(it.close - it.open) } ?: 0.0
    val upperWick = last?.let { it.high - maxOf(it.open, it.close) } ?: 0.0
    val lowerWick = last?.let { minOf(it.open, it.close) - it.low } ?: 0.0
    val change = if (last != null && previous != null && previous.close != 0.0) (last.close - previous.close) / previous.close * 100.0 else 0.0
    val bodyShare = if (range > 0.0) body / range * 100.0 else 0.0
    val upperShare = if (range > 0.0) upperWick / range * 100.0 else 0.0
    val lowerShare = if (range > 0.0) lowerWick / range * 100.0 else 0.0
    val candleName = when {
        last == null -> "Waiting for candle data"
        range <= 0.0 -> "Flat / no range"
        bodyShare < 10.0 -> "Small-body / indecision candle"
        upperShare > 55.0 && upperWick > body -> "Long upper rejection wick"
        lowerShare > 55.0 && lowerWick > body -> "Long lower rejection wick"
        last.close > last.open && bodyShare >= 65.0 -> "Strong bullish body"
        last.close < last.open && bodyShare >= 65.0 -> "Strong bearish body"
        last.close > last.open -> "Bullish candle"
        else -> "Bearish candle"
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("CANDLE ANALYSIS", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("$symbol · $interval · BINANCE $source PRICE", color = Muted, fontSize = 9.sp)
        }
        if (last == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Waiting for $source candle data…", color = Muted, fontSize = 11.sp)
            }
        } else {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(candleName, color = if (last.close >= last.open) Green else Red, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Last close  " + String.format(Locale.US, "%,.4f", last.close), color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("Change vs previous close  " + String.format(Locale.US, "%+.3f%%", change), color = if (change >= 0) Green else Red, fontSize = 10.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalysisMetric("OPEN", last.open, Modifier.weight(1f))
                AnalysisMetric("HIGH", last.high, Modifier.weight(1f))
                AnalysisMetric("LOW", last.low, Modifier.weight(1f))
                AnalysisMetric("CLOSE", last.close, Modifier.weight(1f))
            }
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CANDLE STRUCTURE", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                AnalysisBar("Body", bodyShare, Green)
                AnalysisBar("Upper wick", upperShare, Red)
                AnalysisBar("Lower wick", lowerShare, Green)
                Text("Range: " + String.format(Locale.US, "%,.4f", range), color = TextMain, fontSize = 10.sp)
            }
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("VOLUME CONTEXT", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Current bar: " + String.format(Locale.US, "%,.2f", last.volume), color = TextMain, fontSize = 12.sp)
                Text("20-bar average: " + String.format(Locale.US, "%,.2f", averageVolume), color = Muted, fontSize = 10.sp)
                val relative = if (averageVolume > 0) last.volume / averageVolume else 0.0
                Text(if (averageVolume > 0) String.format(Locale.US, "%.2fx average volume", relative) else "Average volume unavailable",
                    color = if (relative >= 1.5) Gold else Muted, fontSize = 10.sp)
            }
            Text("Descriptive candle statistics only — not an entry signal.", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun AnalysisMetric(label: String, value: Double, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(8.dp)).padding(8.dp)) {
        Text(label, color = Muted, fontSize = 8.sp)
        Text(String.format(Locale.US, "%.2f", value), color = TextMain, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun AnalysisBar(label: String, percent: Double, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMain, fontSize = 9.sp)
            Text(String.format(Locale.US, "%.1f%%", percent), color = Muted, fontSize = 9.sp)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(Panel2, RoundedCornerShape(4.dp))) {
            Box(Modifier.fillMaxWidth((percent / 100.0).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(color, RoundedCornerShape(4.dp)))
        }
    }
}

@Composable
private fun FootprintTab(
    symbol: String, scope: String, onScope: (String) -> Unit, venues: Set<String>, onVenues: (Set<String>) -> Unit,
    mode: String, onMode: (String) -> Unit, unit: String, onUnit: (String) -> Unit,
    imbalance: Float, onImbalance: (Float) -> Unit, stacked: Int, onStacked: (Int) -> Unit,
    poc: Boolean, onPoc: (Boolean) -> Unit, va: Boolean, onVa: (Boolean) -> Unit,
    cvd: Boolean, onCvd: (Boolean) -> Unit, delta: Boolean, onDelta: (Boolean) -> Unit, onSettings: () -> Unit,
    result: com.surajali.rebinance3.footprint.FootprintResult, feedStatus: String, historyStatus: String, interval: String,
    domBook: PartialOrderBook?, domStatus: String, modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("FOOTPRINT · $symbol", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("MULTI-EXCHANGE EXECUTED TRADES", color = Muted, fontSize = 8.sp)
            }
            TextButton(onClick = onSettings) { Text("⚙ SETTINGS", color = Green, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("MODE", color = Muted, fontSize = 8.sp); Text(mode, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            Column { Text("VOLUME", color = Muted, fontSize = 8.sp); Text(unit, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            Column { Text("IMBALANCE", color = Muted, fontSize = 8.sp); Text("${imbalance.toInt()}%", color = Green, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
        }
        Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(10.dp)) {
            Text("FOOTPRINT DISPLAY OPTIONS", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SettingToggle("POC", poc, onPoc); SettingToggle("VALUE AREA", va, onVa); SettingToggle("CVD", cvd, onCvd); SettingToggle("DELTA", delta, onDelta)
            }
            Text("STACKED IMBALANCE: $stacked LEVELS", color = TextMain, fontSize = 10.sp)
            Slider(stacked.toFloat(), { onStacked(it.toInt().coerceIn(2, 8)) }, valueRange = 2f..8f, steps = 5)
        }
        Column(Modifier.fillMaxWidth().weight(1f).background(Panel, RoundedCornerShape(8.dp)).padding(9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("LIVE EXECUTIONS · " + interval, color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(result.acceptedTradeCount.toString() + " prints", color = Green, fontSize = 9.sp)
            }
            Text(feedStatus, color = if (feedStatus.contains("LIVE")) Green else Gold, fontSize = 9.sp)
            Text(historyStatus, color = Muted, fontSize = 8.sp)
            Column(Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(7.dp)).padding(7.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("BINANCE DOM · PARTIAL TOP-20", color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(domStatus, color = if (domStatus.contains("LIVE")) Green else Muted, fontSize = 8.sp)
                }
                val currentBook = domBook
                if (currentBook == null || currentBook.bids.isEmpty() || currentBook.asks.isEmpty()) {
                    Text("Waiting for depth snapshot…", color = Muted, fontSize = 8.sp)
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("BID  " + String.format(Locale.US, "%.4f", currentBook.bestBid?.price ?: 0.0), color = Green, fontSize = 9.sp)
                        Text("ASK  " + String.format(Locale.US, "%.4f", currentBook.bestAsk?.price ?: 0.0), color = Red, fontSize = 9.sp)
                        Text(currentBook.bids.size.toString() + "/" + currentBook.asks.size + " levels", color = Muted, fontSize = 8.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("BIDS · PRICE / QTY", color = Green, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                            currentBook.bids.sortedByDescending { it.price }.take(5).forEach { level ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(String.format(Locale.US, "%.2f", level.price), color = Green, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                                    Text(String.format(Locale.US, "%.4f", level.quantity), color = TextMain, fontSize = 8.sp)
                                }
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("ASKS · PRICE / QTY", color = Red, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                            currentBook.asks.sortedBy { it.price }.take(5).forEach { level ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(String.format(Locale.US, "%.2f", level.price), color = Red, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                                    Text(String.format(Locale.US, "%.4f", level.quantity), color = TextMain, fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }
                Text("Snapshot only — not a sequence-synchronized full order book.", color = Gold, fontSize = 7.sp)
            }
            val populated = result.candles.filter { it.levels.isNotEmpty() }.takeLast(8)
            if (populated.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Waiting for actual exchange executions…", color = Muted, fontSize = 10.sp)
                }
            } else {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(populated) { candle ->
                        Column(Modifier.width(126.dp).fillMaxHeight().background(Panel2, RoundedCornerShape(6.dp)).padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(SimpleDateFormat("HH:mm", Locale.US).format(Date(candle.openTimeMs)), color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("PRICE", color = Muted, fontSize = 7.sp)
                                Text("BID", color = Red, fontSize = 7.sp)
                                Text("ASK", color = Green, fontSize = 7.sp)
                            }
                            candle.levels.sortedByDescending { it.price }.take(12).forEach { level ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(String.format(Locale.US, "%.2f", level.price), color = if (candle.pocPrice == level.price) Gold else TextMain, fontSize = 7.sp, fontFamily = FontFamily.Monospace)
                                    Text(String.format(Locale.US, "%.0f", level.bidQuoteQty), color = Red, fontSize = 7.sp)
                                    Text(String.format(Locale.US, "%.0f", level.askQuoteQty), color = Green, fontSize = 7.sp)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Text("POC " + (candle.pocPrice?.let { String.format(Locale.US, "%.2f", it) } ?: "—"), color = Gold, fontSize = 8.sp)
                            Text("Δ " + String.format(Locale.US, "%.0f", candle.deltaQuoteQty), color = if (candle.deltaQuoteQty >= 0) Green else Red, fontSize = 8.sp)
                            Text("VOL " + String.format(Locale.US, "%.0f", candle.totalQuoteQty), color = TextMain, fontSize = 8.sp)
                        }
                    }
                }
                Text("Recent populated bars · " + result.acceptedTradeCount + " accepted · " + result.duplicateTradeCount + " duplicates · " + result.rejectedTradeCount + " rejected · data capture PARTIAL",
                    color = Muted, fontSize = 8.sp)
            }
        }
    }
}

@Composable
private fun FootprintSettingsDialog(
    onClose: () -> Unit, venueScope: String, onScope: (String) -> Unit, selectedVenues: Set<String>, onVenues: (Set<String>) -> Unit,
    mode: String, onMode: (String) -> Unit, unit: String, onUnit: (String) -> Unit,
    grouping: String, onGrouping: (String) -> Unit, customTick: String, onTick: (String) -> Unit,
    imbalance: Float, onImbalance: (Float) -> Unit, stacked: Int, onStacked: (Int) -> Unit,
    minVolume: String, onMinVolume: (String) -> Unit, showPoc: Boolean, onPoc: (Boolean) -> Unit,
    showValueArea: Boolean, onValueArea: (Boolean) -> Unit, valueArea: Float, onValueAreaPercent: (Float) -> Unit,
    unfinished: Boolean, onUnfinished: (Boolean) -> Unit, zeroPrint: Boolean, onZeroPrint: (Boolean) -> Unit,
    cvd: Boolean, onCvd: (Boolean) -> Unit, delta: Boolean, onDelta: (Boolean) -> Unit,
    profile: Boolean, onProfile: (Boolean) -> Unit, historyDepth: String, onHistory: (String) -> Unit,
    domDepth: String, onDomDepth: (String) -> Unit, domRows: String, onDomRows: (String) -> Unit
) {
    AlertDialog(onDismissRequest = onClose, title = { Text("FOOTPRINT SETTINGS · A TO Z") },
        text = {
            LazyColumn(Modifier.heightIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                item { SettingGroup("FOOTPRINT EXCHANGES · CEX + DEX") {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { Choice("ALL EXCHANGES", venueScope == "ALL") { onScope("ALL") }; Choice("CUSTOM", venueScope == "CUSTOM") { onScope("CUSTOM") } }
                    Text("Live adapters: Binance and Hyperliquid. Other exchanges are selectable placeholders until their real trade streams are implemented.", color = Gold, fontSize = 8.sp)
                    venueList.forEach { v -> SettingToggle(v.label + if (v.ready) " · LIVE ADAPTER" else " · PLANNED", v.id in selectedVenues, { onVenues(if (v.id in selectedVenues) selectedVenues - v.id else selectedVenues + v.id) }) }
                } }
                item { SettingGroup("FOOTPRINT TYPE") { listOf("BID × ASK", "DELTA", "VOLUME", "LADDER", "CLUSTER").forEach { Choice(it, mode == it) { onMode(it) } } } }
                item { SettingGroup("VOLUME DISPLAY") { listOf("QUOTE (USDT)", "BASE QTY", "USD NOTIONAL").forEach { Choice(it, unit == it) { onUnit(it) } } } }
                item { SettingGroup("PRICE LEVEL GROUPING") {
                    listOf("AUTO TICK", "1 TICK", "2 TICKS", "5 TICKS", "CUSTOM").forEach { Choice(it, grouping == it) { onGrouping(it) } }
                    if (grouping == "CUSTOM") OutlinedTextField(customTick, onTick, label = { Text("Custom price step") }, singleLine = true)
                } }
                item { SettingGroup("IMBALANCE & STACKING") {
                    Text("Diagonal imbalance: ${imbalance.toInt()}%", color = TextMain, fontSize = 11.sp)
                    Slider(imbalance, onImbalance, valueRange = 100f..1000f, steps = 17)
                    Text("Stacked levels: $stacked", color = TextMain, fontSize = 11.sp)
                    Slider(stacked.toFloat(), { onStacked(it.toInt().coerceIn(2, 10)) }, valueRange = 2f..10f, steps = 7)
                    OutlinedTextField(minVolume, onMinVolume, label = { Text("Minimum level volume (quote)") }, singleLine = true)
                } }
                item { SettingGroup("AUCTION & PROFILE") {
                    SettingToggle("POC", showPoc, onPoc); SettingToggle("VALUE AREA", showValueArea, onValueArea)
                    Text("Value area: ${valueArea.toInt()}%", color = TextMain, fontSize = 11.sp)
                    Slider(valueArea, onValueAreaPercent, valueRange = 50f..90f, steps = 7)
                    SettingToggle("UNFINISHED AUCTION", unfinished, onUnfinished); SettingToggle("ZERO PRINT", zeroPrint, onZeroPrint)
                    SettingToggle("VOLUME PROFILE", profile, onProfile)
                } }
                item { SettingGroup("ORDER FLOW") { SettingToggle("CVD", cvd, onCvd); SettingToggle("DELTA", delta, onDelta) } }
                item { SettingGroup("HISTORY & DOM") {
                    listOf("1 HOUR", "6 HOURS", "24 HOURS", "7 DAYS").forEach { Choice(it, historyDepth == it) { onHistory(it) } }
                    Text("DOM depth", color = Muted, fontSize = 10.sp)
                    listOf("10", "20").forEach { Choice(it, domDepth == it) { onDomDepth(it) } }
                    Text("Binance partial-depth stream supports at most 20 levels per side.", color = Gold, fontSize = 8.sp)
                    Text("DOM layout", color = Muted, fontSize = 10.sp)
                    listOf("PER EXCHANGE", "COMBINED VIEW").forEach { Choice(it, domRows == it) { onDomRows(it) } }
                    Text("DOM stays exchange-separated by default. Combined view is a visual comparison only.", color = Gold, fontSize = 9.sp)
                } }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("DONE") } }
    )
}

@Composable
private fun SettingGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(9.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = Green, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        content()
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = TextMain, fontSize = 10.sp)
        Checkbox(checked, onChecked, colors = CheckboxDefaults.colors(checkedColor = Green))
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.background(if (selected) Green.copy(alpha = .14f) else Panel, RoundedCornerShape(7.dp))
        .border(1.dp, if (selected) Green.copy(alpha = .6f) else Panel2, RoundedCornerShape(7.dp))
        .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 7.dp)) {
        Text(label, color = if (selected) Green else Muted, fontSize = 9.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

private val venueList = listOf(
    VenueOption("BINANCE", "Binance USD-M", false, true),
    VenueOption("OKX", "OKX Perpetual", false, false), VenueOption("BITGET", "Bitget Futures", false, false),
    VenueOption("HYPERLIQUID", "Hyperliquid", true, true), VenueOption("GATE_IO", "Gate Futures", false, false),
    VenueOption("LIGHTER", "Lighter", true, false), VenueOption("BINGX", "BingX Perpetual", false, false),
    VenueOption("KRAKEN", "Kraken Futures", false, false), VenueOption("HTX", "HTX Futures", false, false),
    VenueOption("BITFINEX", "Bitfinex", false, false), VenueOption("ASTER", "Aster", true, false),
    VenueOption("DERIBIT", "Deribit", false, false), VenueOption("COINBASE_INTL", "Coinbase International", false, false),
    VenueOption("BITSTAMP", "Bitstamp", false, false), VenueOption("BLOFIN", "BloFin", false, false),
    VenueOption("BITUNIX", "Bitunix", false, false), VenueOption("UPBIT", "Upbit", false, false),
    VenueOption("BITHUMB", "Bithumb", false, false), VenueOption("KUCOIN", "KuCoin Futures", false, false),
    VenueOption("CRYPTOCOM", "Crypto.com", false, false), VenueOption("HASHKEY", "HashKey", false, false),
    VenueOption("MEXC", "MEXC Futures", false, false), VenueOption("WOOFI", "WOOFi Pro", true, false),
    VenueOption("NADO", "Nado", true, false), VenueOption("POLONIEX", "Poloniex", false, false),
    VenueOption("DYDX", "dYdX", true, false), VenueOption("GMX", "GMX", true, false),
    VenueOption("JUPITER", "Jupiter Perps", true, false), VenueOption("PARADEX", "Paradex", true, false)
)
