package com.surajali.rebinance3.data

import com.surajali.rebinance3.footprint.FootprintTrade
import com.surajali.rebinance3.footprint.FuturesVenue
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import java.io.IOException
import java.util.concurrent.TimeUnit

class BinanceFuturesHistoryClient {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    fun loadRecent(symbol: String, limit: Int = 1000, onResult: (Result<List<FootprintTrade>>) -> Unit) {
        val normalized = symbol.uppercase().filter { it.isLetterOrDigit() }
        require(normalized.isNotBlank())
        val safeLimit = limit.coerceIn(1, 1000)
        val url = "https://fapi.binance.com/fapi/v1/aggTrades?symbol=$normalized&limit=$safeLimit"
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onResult(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!it.isSuccessful) {
                        onResult(Result.failure(IOException("Binance history HTTP ${it.code}")))
                        return
                    }
                    try {
                        val array = JSONArray(it.body?.string().orEmpty())
                        val trades = buildList {
                            for (i in 0 until array.length()) {
                                val row = array.getJSONObject(i)
                                val price = row.getString("p").toDouble()
                                val qty = row.getString("q").toDouble()
                                val maker = row.getBoolean("m")
                                add(
                                    FootprintTrade(
                                        venue = FuturesVenue.BINANCE,
                                        symbol = normalized,
                                        timestampMs = row.getLong("T"),
                                        price = price,
                                        baseQty = qty,
                                        quoteQty = price * qty,
                                        buyerIsAggressor = !maker,
                                        tradeId = row.get("a").toString()
                                    )
                                )
                            }
                        }
                        onResult(Result.success(trades))
                    } catch (e: Exception) {
                        onResult(Result.failure(e))
                    }
                }
            }
        })
    }
}
