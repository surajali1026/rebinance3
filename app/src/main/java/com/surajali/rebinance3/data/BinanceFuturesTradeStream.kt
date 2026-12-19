package com.surajali.rebinance3.data

import com.surajali.rebinance3.footprint.FootprintTrade
import com.surajali.rebinance3.footprint.FuturesVenue
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class BinanceFuturesTradeStream(
    private val onTrade: (FootprintTrade) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val client = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    @Volatile private var socket: WebSocket? = null
    @Volatile private var stopped = false
    @Volatile private var generation = 0
    @Volatile private var reconnectAttempt = 0

    @Synchronized fun connect(symbol: String) {
        generation += 1
        val connectionGeneration = generation
        stopped = false
        socket?.cancel()
        val normalized = symbol.lowercase().filter { it.isLetterOrDigit() }
        if (normalized.isBlank()) {
            onStatus("Invalid symbol")
            return
        }
        onStatus("Connecting")
        val request = Request.Builder().url("wss://fstream.binance.com/ws/${normalized}@aggTrade").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (connectionGeneration != generation || stopped) {
                    webSocket.cancel()
                    return
                }
                reconnectAttempt = 0
                onStatus("LIVE · Binance USDⓈ-M")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (connectionGeneration != generation || stopped) return
                try {
                    val json = JSONObject(text)
                    val price = json.getString("p").toDouble()
                    val quantity = json.getString("q").toDouble()
                    val timestamp = json.getLong("T")
                    val buyerIsMaker = json.getBoolean("m")
                    val id = json.get("a").toString()
                    val tradeSymbol = json.optString("s", normalized.uppercase())
                    onTrade(
                        FootprintTrade(
                            venue = FuturesVenue.BINANCE,
                            symbol = tradeSymbol,
                            timestampMs = timestamp,
                            price = price,
                            baseQty = quantity,
                            quoteQty = price * quantity,
                            buyerIsAggressor = !buyerIsMaker,
                            tradeId = id
                        )
                    )
                } catch (_: Exception) {
                    onStatus("Bad trade message · waiting")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                onStatus("Feed closing")
                webSocket.close(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!stopped && connectionGeneration == generation) {
                    onStatus("Disconnected · reconnecting")
                    reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(6)
                    val delayMs = (1000L shl (reconnectAttempt - 1)).coerceAtMost(30000L)
                    Thread {
                        try { Thread.sleep(delayMs) } catch (_: InterruptedException) { }
                        if (!stopped && connectionGeneration == generation) connect(normalized)
                    }.start()
                }
            }
        })
    }

    @Synchronized fun disconnect() {
        generation += 1
        stopped = true
        socket?.close(1000, "User left chart")
        socket = null
        onStatus("Disconnected")
    }
}
