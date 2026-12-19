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

/**
 * Fetches the newest page, then walks backward with endTime.
 * Binance caps each aggTrades response at 1,000 rows; paging is bounded to
 * avoid unbounded mobile data use and memory growth.
 */
class BinanceFuturesHistoryClient {
    private val client = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun loadRecent(
        symbol: String,
        limit: Int = 5000,
        onResult: (Result<List<FootprintTrade>>) -> Unit
    ) {
        val normalized = symbol.uppercase().filter { it.isLetterOrDigit() }
        require(normalized.isNotBlank())
        val targetCount = limit.coerceIn(1, 5000)
        val collected = LinkedHashMap<String, FootprintTrade>()
        fetchPage(normalized, 1000, null, targetCount, collected, onResult)
    }

    private fun fetchPage(
        symbol: String,
        pageSize: Int,
        endTime: Long?,
        targetCount: Int,
        collected: LinkedHashMap<String, FootprintTrade>,
        onResult: (Result<List<FootprintTrade>>) -> Unit
    ) {
        val query = buildString {
            append("https://fapi.binance.com/fapi/v1/aggTrades?symbol=$symbol&limit=$pageSize")
            if (endTime != null) append("&endTime=$endTime")
        }
        val request = Request.Builder().url(query).get().build()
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
                        val page = ArrayList<FootprintTrade>(array.length())
                        for (i in 0 until array.length()) {
                            val row = array.getJSONObject(i)
                            val price = row.getString("p").toDouble()
                            val qty = row.getString("q").toDouble()
                            val maker = row.getBoolean("m")
                            val id = row.get("a").toString()
                            page += FootprintTrade(
                                venue = FuturesVenue.BINANCE,
                                symbol = symbol,
                                timestampMs = row.getLong("T"),
                                price = price,
                                baseQty = qty,
                                quoteQty = price * qty,
                                buyerIsAggressor = !maker,
                                tradeId = id
                            )
                        }

                        page.forEach { trade -> collected[trade.tradeId] = trade }
                        val oldestTime = page.minOfOrNull { trade -> trade.timestampMs }
                        val canContinue = collected.size < targetCount &&
                            page.size == pageSize && oldestTime != null &&
                            (endTime == null || oldestTime < endTime)
                        if (canContinue) {
                            fetchPage(
                                symbol = symbol,
                                pageSize = minOf(1000, targetCount - collected.size),
                                endTime = oldestTime!! - 1L,
                                targetCount = targetCount,
                                collected = collected,
                                onResult = onResult
                            )
                        } else {
                            onResult(Result.success(
                                collected.values.sortedWith(
                                    compareBy<FootprintTrade> { trade -> trade.timestampMs }
                                        .thenBy { trade -> trade.tradeId.toLongOrNull() ?: 0L }
                                ).takeLast(targetCount)
                            ))
                        }
                    } catch (e: Exception) {
                        onResult(Result.failure(e))
                    }
                }
            }
        })
    }
}
