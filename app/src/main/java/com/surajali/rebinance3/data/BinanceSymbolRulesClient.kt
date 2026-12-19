package com.surajali.rebinance3.data

import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException

class BinanceSymbolRulesClient {
    private val client = OkHttpClient()

    fun loadPriceTick(symbol: String, onResult: (Result<Double>) -> Unit) {
        val normalized = symbol.uppercase().filter { it.isLetterOrDigit() }
        val request = Request.Builder()
            .url("https://fapi.binance.com/fapi/v1/exchangeInfo")
            .get().build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = onResult(Result.failure(e))
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!it.isSuccessful) {
                        onResult(Result.failure(IOException("exchangeInfo HTTP ${it.code}")))
                        return
                    }
                    try {
                        val root = JSONObject(it.body?.string().orEmpty())
                        val symbols = root.getJSONArray("symbols")
                        var target: JSONObject? = null
                        for (i in 0 until symbols.length()) {
                            val candidate = symbols.getJSONObject(i)
                            if (candidate.optString("symbol") == normalized &&
                                candidate.optString("contractType") == "PERPETUAL" &&
                                candidate.optString("status") == "TRADING"
                            ) {
                                target = candidate
                                break
                            }
                        }
                        val contract = requireNotNull(target) { "No active USD-M perpetual symbol: $normalized" }
                        val filters = contract.getJSONArray("filters")
                        var tick = 0.0
                        for (i in 0 until filters.length()) {
                            val filter = filters.getJSONObject(i)
                            if (filter.optString("filterType") == "PRICE_FILTER") {
                                tick = filter.getString("tickSize").toDouble()
                                break
                            }
                        }
                        require(tick.isFinite() && tick > 0.0) { "PRICE_FILTER tickSize unavailable" }
                        onResult(Result.success(tick))
                    } catch (e: Exception) {
                        onResult(Result.failure(e))
                    }
                }
            }
        })
    }
}
