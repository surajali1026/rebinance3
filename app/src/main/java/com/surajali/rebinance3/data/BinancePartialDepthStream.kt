package com.surajali.rebinance3.data

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BookLevel(val price: Double, val quantity: Double)
data class PartialOrderBook(
    val symbol: String,
    val eventTimeMs: Long,
    val bids: List<BookLevel>,
    val asks: List<BookLevel>
) {
    val bestBid: BookLevel? get() = bids.maxByOrNull { it.price }
    val bestAsk: BookLevel? get() = asks.minByOrNull { it.price }
}

/**
 * Binance partial depth stream: top 20 price levels, not a sequence-synchronized
 * full local order book. Do not use it as a complete depth reconstruction.
 */
class BinancePartialDepthStream(
    private val onBook: (PartialOrderBook) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val client = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    @Volatile private var socket: WebSocket? = null
    @Volatile private var generation = 0
    @Volatile private var reconnectAttempt = 0

    @Synchronized fun connect(symbol: String) {
        generation++
        val token = generation
        socket?.cancel()
        val normalized = symbol.lowercase().filter { it.isLetterOrDigit() }
        if (normalized.isBlank()) return
        onStatus("Connecting depth")
        val request = Request.Builder()
            .url("wss://fstream.binance.com/ws/${normalized}@depth20@100ms")
            .build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (token == generation) {
                    reconnectAttempt = 0
                    onStatus("Depth LIVE · top 20")
                } else webSocket.cancel()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (token != generation) return
                try {
                    val json = JSONObject(text)
                    onBook(
                        PartialOrderBook(
                            symbol = normalized.uppercase(),
                            eventTimeMs = json.optLong("E", System.currentTimeMillis()),
                            bids = parseLevels(json.getJSONArray("b")),
                            asks = parseLevels(json.getJSONArray("a"))
                        )
                    )
                } catch (_: Exception) {
                    onStatus("Depth parse error")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (token == generation) {
                    onStatus("Depth disconnected · reconnecting")
                    reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(6)
                    val waitMs = (1000L shl (reconnectAttempt - 1)).coerceAtMost(30000L)
                    Thread {
                        try { Thread.sleep(waitMs) } catch (_: InterruptedException) { }
                        if (token == generation) connect(normalized)
                    }.start()
                }
            }
        })
    }

    @Synchronized fun disconnect() {
        generation++
        socket?.close(1000, "Depth stopped")
        socket = null
        onStatus("Depth disconnected")
    }

    private fun parseLevels(array: JSONArray): List<BookLevel> = buildList {
        for (i in 0 until array.length()) {
            val row = array.getJSONArray(i)
            val price = row.getString(0).toDouble()
            val qty = row.getString(1).toDouble()
            if (price > 0.0 && qty >= 0.0 && price.isFinite() && qty.isFinite()) {
                add(BookLevel(price, qty))
            }
        }
    }
}
