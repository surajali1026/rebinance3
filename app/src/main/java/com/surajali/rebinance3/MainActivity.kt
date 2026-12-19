package com.surajali.rebinance3

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.surajali.rebinance3.data.BinanceFuturesTradeStream
import com.surajali.rebinance3.footprint.CandleWindow
import com.surajali.rebinance3.footprint.FootprintCandle
import com.surajali.rebinance3.footprint.FootprintSettings
import com.surajali.rebinance3.footprint.FootprintTrade
import com.surajali.rebinance3.footprint.PureFootprintEngine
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
        val trades = remember { mutableStateListOf<FootprintTrade>() }
        var symbol by remember { mutableStateOf("BTCUSDT") }
        var inputSymbol by remember { mutableStateOf("BTCUSDT") }
        var status by remember { mutableStateOf("Connecting") }
        var timeframe by remember { mutableStateOf(60_000L) }
        var candle by remember { mutableStateOf<FootprintCandle?>(null) }
        var totalTrades by remember { mutableStateOf(0) }
        val mainHandler = remember { Handler(Looper.getMainLooper()) }
        val stream = remember {
            BinanceFuturesTradeStream(
                onTrade = { trade ->
                    mainHandler.post {
                        if (trade.symbol.equals(symbol, true)) {
                            trades.add(trade)
                            if (trades.size > 12000) trades.removeRange(0, trades.size - 10000)
                            totalTrades = trades.size
                            val duration = timeframe
                            val end = (trade.timestampMs / duration) * duration
                            val windows = (19 downTo 0).map { offset ->
                                val start = end - offset * duration
                                CandleWindow(start, start + duration - 1)
                            }
                            candle = PureFootprintEngine.calculate(
                                symbol = symbol,
                                windows = windows,
                                trades = trades.toList(),
                                settings = FootprintSettings(imbalancePercent = 300.0, stackedLevels = 3)
                            ).candles.lastOrNull()
                        }
                    }
                },
                onStatus = { message -> mainHandler.post { status = message } }
            )
        }
        DisposableEffect(Unit) {
            stream.connect(symbol)
            onDispose { stream.disconnect() }
        }
        Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("REBINANCE3", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                        Text("PURE FUTURES FOOTPRINT", color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(status, color = if (status.startsWith("LIVE")) Green else Color(0xFFFFB020), fontSize = 10.sp)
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
                    Button(onClick = {
                        val next = inputSymbol.trim()
                        if (next.isNotBlank()) {
                            stream.disconnect()
                            symbol = next
                            trades.clear()
                            candle = null
                            totalTrades = 0
                            stream.connect(next)
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                        Text("CONNECT", color = Bg, fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1m" to 60_000L, "5m" to 300_000L, "15m" to 900_000L).forEach { (label, value) ->
                        Button(
                            onClick = { timeframe = value; candle = null },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (timeframe == value) Green else Panel,
                                contentColor = if (timeframe == value) Bg else Color.White
                            )
                        ) { Text(label) }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("BINANCE USDⓈ-M", color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterVertically))
                }
                Row(
                    Modifier.fillMaxWidth().background(Panel).padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Metric("TRADES", totalTrades.toString(), Color.White)
                    Metric("DELTA", format(candle?.deltaQuoteQty ?: 0.0), if ((candle?.deltaQuoteQty ?: 0.0) >= 0) Green else Red)
                    Metric("TOTAL VOL", format(candle?.totalQuoteQty ?: 0.0), Color.White)
                    Metric("POC", candle?.pocPrice?.let { String.format(Locale.US, "%.2f", it) } ?: "—", Color(0xFFFFD166))
                }
                Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text("PRICE", Modifier.weight(1.2f), color = Muted, fontSize = 10.sp)
                    Text("BID · SELL", Modifier.weight(1f), color = Red, fontSize = 10.sp)
                    Text("ASK · BUY", Modifier.weight(1f), color = Green, fontSize = 10.sp)
                    Text("IMBALANCE", Modifier.weight(1f), color = Muted, fontSize = 10.sp)
                }
                val rows = candle?.levels?.asReversed().orEmpty()
                if (rows.isEmpty()) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().background(Panel).padding(18.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Waiting for executed futures trades", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("Only Binance aggTrade prints are used. No OHLCV estimation.", color = Muted, fontSize = 12.sp)
                        Text("Bybit excluded · No synthetic volume", color = Red, fontSize = 11.sp)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(rows) { level ->
                            val isPoc = level.price == candle?.pocPrice
                            val isStackedBuy = candle?.stackedBuy?.contains(level.price) == true
                            val isStackedSell = candle?.stackedSell?.contains(level.price) == true
                            Row(
                                Modifier.fillMaxWidth().background(if (isPoc) Color(0xFF34301D) else Panel).padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(String.format(Locale.US, "%.2f", level.price), Modifier.weight(1.2f), color = if (isPoc) Color(0xFFFFD166) else Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                Text(format(level.bidQuoteQty), Modifier.weight(1f), color = Red, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                                Text(format(level.askQuoteQty), Modifier.weight(1f), color = Green, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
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
                                    fontSize = 10.sp,
                                    fontWeight = if (isStackedBuy || isStackedSell) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                Text("POC = highest traded quote volume · diagonal 300% · stacked 3 levels", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, color: Color) {
    Column {
        Text(label, color = Muted, fontSize = 9.sp)
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

private fun format(value: Double): String = when {
    value >= 1_000_000_000 -> String.format(Locale.US, "%.2fB", value / 1_000_000_000)
    value >= 1_000_000 -> String.format(Locale.US, "%.2fM", value / 1_000_000)
    value >= 1_000 -> String.format(Locale.US, "%.2fK", value / 1_000)
    else -> String.format(Locale.US, "%.2f", value)
}
