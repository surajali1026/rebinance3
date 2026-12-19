package com.surajali.rebinance3.data

import com.surajali.rebinance3.footprint.FootprintTrade
import com.surajali.rebinance3.footprint.FuturesVenue
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Hyperliquid perpetual DEX public trade stream.
 * Hyperliquid reports taker side directly; no CEX contract multiplier is applied.
 */
class HyperliquidTradeStream(
    private val onTrade: (FootprintTrade) -> Unit,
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
        val normalized = symbol.uppercase().filter { it.isLetterOrDigit() }
        val coin = normalized.removeSuffix("USDT").removeSuffix("USDC").removeSuffix("USD")
        if (coin.isBlank()) {
            onStatus("Unsupported DEX symbol")
            return
        }
        onStatus("Connecting Hyperliquid")
        val request = Request.Builder().url("wss://api.hyperliquid.xyz/ws").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (token != generation) {
                    webSocket.cancel()
                    return
                }
                reconnectAttempt = 0
                val subscribe = JSONObject()
                    .put("method", "subscribe")
                    .put("subscription", JSONObject().put("type", "trades").put("coin", coin))
                webSocket.send(subscribe.toString())
                onStatus("Hyperliquid DEX LIVE")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (token != generation) return
                try {
                    val root = JSONObject(text)
                    if (root.optString("channel") != "trades") return
                    val rows = root.optJSONArray("data") ?: return
                    for (i in 0 until rows.length()) parseTrade(rows.getJSONObject(i), normalized)?.let(onTrade)
                } catch (_: Exception) {
                    onStatus("Hyperliquid message parse error")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (token == generation) {
                    onStatus("Hyperliquid disconnected · reconnecting")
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
        socket?.close(1000, "DEX feed stopped")
        socket = null
        onStatus("Hyperliquid disconnected")
    }

    private fun parseTrade(row: JSONObject, symbol: String): FootprintTrade? {
        val price = row.optString("px").toDoubleOrNull() ?: return null
        val size = row.optString("sz").toDoubleOrNull() ?: return null
        val time = row.optLong("time", 0L)
        val side = row.optString("side")
        if (!price.isFinite() || price <= 0.0 || !size.isFinite() || size <= 0.0 ||
            time <= 0L || (side != "B" && side != "A")
        ) return null
        val tradeId = "${row.optString("hash")}:${row.opt("tid") ?: time}"
        return FootprintTrade(
            venue = FuturesVenue.HYPERLIQUID,
            symbol = symbol,
            timestampMs = time,
            price = price,
            baseQty = size,
            quoteQty = price * size,
            buyerIsAggressor = side == "B",
            tradeId = tradeId
        )
    }
}
