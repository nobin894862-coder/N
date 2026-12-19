package com.example.adapters

import android.util.Log
import com.example.core.Candle
import com.example.core.LivePriceSourceQuote
import com.example.core.MarketPair
import com.example.core.TimeframeOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val TAG = "MultiMarketFeed"

data class MarketFeedResult(
    val candles: List<Candle>,
    val candles5m: List<Candle>,
    val currentPrice: Double,
    val medianLivePrice: Double,
    val liveQuotes: List<LivePriceSourceQuote>,
    val changePct: Double,
    val sourceLabel: String,
    val usedSearchFallback: Boolean,
)

class MultiMarketFeedClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(9, TimeUnit.SECONDS)
        .readTimeout(11, TimeUnit.SECONDS)
        .build(),
) {
    private val twelveData = TwelveDataFeedClient(httpClient)

    fun isTwelveDataActive(): Boolean = twelveData.isConfigured()
    suspend fun testBridge(url: String, token: String): Result<Pair<Double, Long>> = withContext(Dispatchers.IO) {
        if (url.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Bridge URL খালি আছে।"))
        }
        val start = System.currentTimeMillis()
        fetchBridgeTick(url, token).map { price ->
            price to (System.currentTimeMillis() - start)
        }
    }

    suspend fun fetchCandles(
        market: MarketPair,
        timeframe: TimeframeOption,
        bridgeUrl: String = "",
        bridgeToken: String = "",
    ): Result<MarketFeedResult> = withContext(Dispatchers.IO) {
        coroutineScope {
            // Fetch primary OHLC, 5m MTF OHLC, and multi-source live spot quotes in parallel
            val primaryDeferred = async { fetchYahooOrCoinbase(market, timeframe) }
            val mtf5mDeferred = async {
                if (timeframe == TimeframeOption.M5) null
                else fetchYahooOrCoinbase(market, TimeframeOption.M5).getOrNull()?.candles
            }
            val bridgeDeferred = async {
                if (bridgeUrl.isNotBlank()) {
                    val t0 = System.currentTimeMillis()
                    fetchBridgeTick(bridgeUrl, bridgeToken).getOrNull()?.let { p ->
                        LivePriceSourceQuote(
                            sourceName = "Quotex Bridge (Live)",
                            price = p,
                            latencyMs = System.currentTimeMillis() - t0,
                            isBridge = true,
                        )
                    }
                } else null
            }
            val coinbaseSpotDeferred = async {
                market.coinbaseProduct?.let { prod ->
                    val t0 = System.currentTimeMillis()
                    fetchCoinbaseSpot(prod).getOrNull()?.let { p ->
                        LivePriceSourceQuote(
                            sourceName = "Coinbase Spot",
                            price = p,
                            latencyMs = System.currentTimeMillis() - t0,
                            isOtcProxy = market.isOtc,
                        )
                    }
                }
            }
            val binanceSpotDeferred = async {
                market.binanceSymbol?.let { sym ->
                    val t0 = System.currentTimeMillis()
                    fetchBinanceSpot(sym).getOrNull()?.let { p ->
                        LivePriceSourceQuote(
                            sourceName = "Binance Spot",
                            price = p,
                            latencyMs = System.currentTimeMillis() - t0,
                            isOtcProxy = market.isOtc,
                        )
                    }
                }
            }
            val goldSpotDeferred = async {
                if (market.id.startsWith("XAU")) {
                    val t0 = System.currentTimeMillis()
                    fetchGoldApiSpot().getOrNull()?.let { p ->
                        LivePriceSourceQuote(
                            sourceName = "Gold-API XAU",
                            price = p,
                            latencyMs = System.currentTimeMillis() - t0,
                            isOtcProxy = market.isOtc,
                        )
                    }
                } else null
            }
            val fxSpotDeferred = async {
                if (market.coinbaseProduct == null && market.yahooSymbol?.endsWith("=X") == true) {
                    val t0 = System.currentTimeMillis()
                    fetchFrankfurterRate(market.symbol).getOrNull()?.let { p ->
                        LivePriceSourceQuote(
                            sourceName = "Frankfurter FX",
                            price = p,
                            latencyMs = System.currentTimeMillis() - t0,
                            isOtcProxy = market.isOtc,
                        )
                    }
                } else null
            }

            val twelveSpotDeferred = async {
                if (twelveData.isConfigured()) {
                    val t0 = System.currentTimeMillis()
                    twelveData.fetchSpotPrice(market)?.let { p ->
                        LivePriceSourceQuote(
                            sourceName = "Twelve Data Real-Time",
                            price = p,
                            latencyMs = System.currentTimeMillis() - t0,
                            isOtcProxy = market.isOtc,
                        )
                    }
                } else null
            }

            val primaryRes = primaryDeferred.await()
            val bridgeQuote = bridgeDeferred.await()
            val rawQuotes = listOfNotNull(
                bridgeQuote,
                twelveSpotDeferred.await(),
                coinbaseSpotDeferred.await(),
                binanceSpotDeferred.await(),
                goldSpotDeferred.await(),
                fxSpotDeferred.await(),
            ).toMutableList()

            val primaryData = primaryRes.getOrNull()
            if (primaryData != null) {
                rawQuotes.add(
                    LivePriceSourceQuote(
                        sourceName = primaryData.sourceLabel,
                        price = primaryData.currentPrice,
                        latencyMs = 180L,
                        isOtcProxy = market.isOtc,
                    ),
                )
            }

            // Compute consensus median price (preferring Quotex Bridge as active price when present!)
            val sortedPrices = rawQuotes.map { it.price }.filter { it > 0.0 }.sorted()
            val medianPrice = if (sortedPrices.isNotEmpty()) {
                val mid = sortedPrices.size / 2
                if (sortedPrices.size % 2 == 0) (sortedPrices[mid - 1] + sortedPrices[mid]) / 2.0
                else sortedPrices[mid]
            } else 0.0

            val normalizedQuotes = rawQuotes
                .distinctBy { it.sourceName }
                .map { q ->
                    val deltaPct = if (medianPrice > 0.0) ((q.price - medianPrice) / medianPrice) * 100.0 else 0.0
                    q.copy(deltaFromMedianPct = deltaPct)
                }

            val activePrice = bridgeQuote?.price ?: medianPrice

            if (primaryData != null) {
                val raw5m = mtf5mDeferred.await()
                val mtf5m = if (raw5m != null && !isFlatCandleSeries(raw5m)) raw5m else primaryData.candles
                val label = when {
                    bridgeQuote != null -> "Quotex Bridge + ${normalizedQuotes.size}টি লাইভ সোর্স"
                    market.isOtc -> "${primaryData.sourceLabel} · ${normalizedQuotes.size}টি সোর্স (OTC প্রোক্সি)"
                    else -> "${primaryData.sourceLabel} + ${normalizedQuotes.size}টি লাইভ সোর্স"
                }
                return@coroutineScope Result.success(
                    primaryData.copy(
                        candles5m = mtf5m,
                        currentPrice = if (activePrice > 0.0) activePrice else primaryData.currentPrice,
                        medianLivePrice = if (medianPrice > 0.0) medianPrice else primaryData.currentPrice,
                        liveQuotes = normalizedQuotes,
                        sourceLabel = label,
                        usedSearchFallback = market.isOtc && bridgeQuote == null,
                    ),
                )
            }

            // Fallback when OHLC endpoint temporarily fails but a spot price succeeded
            if (activePrice > 0.0) {
                val synth = synthesizeSingleRangeCandles(activePrice, 0.0008)
                return@coroutineScope Result.success(
                    MarketFeedResult(
                        candles = synth,
                        candles5m = synth,
                        currentPrice = activePrice,
                        medianLivePrice = medianPrice,
                        liveQuotes = normalizedQuotes,
                        changePct = 0.0,
                        sourceLabel = "${normalizedQuotes.firstOrNull()?.sourceName ?: "Spot Feed"} (${normalizedQuotes.size}টি সোর্স)",
                        usedSearchFallback = true,
                    ),
                )
            }

            Result.failure(
                primaryRes.exceptionOrNull()
                    ?: IllegalStateException("লাইভ মার্কেট ডেটা পাওয়া যায়নি। ইন্টারনেট সংযোগ যাচাই করুন।"),
            )
        }
    }

    suspend fun fetchLatestSpotPrice(market: MarketPair): Result<Double> = withContext(Dispatchers.IO) {
        if (twelveData.isConfigured()) {
            twelveData.fetchSpotPrice(market)?.let { return@withContext Result.success(it) }
        }
        if (market.coinbaseProduct != null) {
            fetchCoinbaseSpot(market.coinbaseProduct).onSuccess { return@withContext Result.success(it) }
        }
        if (market.binanceSymbol != null) {
            fetchBinanceSpot(market.binanceSymbol).onSuccess { return@withContext Result.success(it) }
        }
        if (market.yahooSymbol != null) {
            fetchYahooCandles(market.yahooSymbol, TimeframeOption.M1).onSuccess {
                return@withContext Result.success(it.currentPrice)
            }
        }
        if (market.id.startsWith("XAU")) {
            return@withContext fetchGoldApiSpot()
        }
        Result.failure(IllegalStateException("লাইভ প্রাইস আপডেট পাওয়া যায়নি"))
    }

    private fun isFlatCandleSeries(candles: List<Candle>): Boolean {
        if (candles.size < 6) return true
        val tail = candles.takeLast(minOf(14, candles.size))
        val flatCount = tail.count { abs(it.high - it.low) <= it.close * 0.000005 }
        val maxH = tail.maxOf { it.high }
        val minL = tail.minOf { it.low }
        val ref = tail.last().close.coerceAtLeast(1e-6)
        return flatCount >= (tail.size * 0.65) || ((maxH - minL) / ref) < 0.00001
    }

    private fun fetchYahooOrCoinbase(market: MarketPair, timeframe: TimeframeOption): Result<MarketFeedResult> {
        if (twelveData.isConfigured() && !market.isOtc) {
            val td = twelveData.fetchCandles(market, timeframe)
            if (td != null && !isFlatCandleSeries(td.candles)) return Result.success(td)
        }
        if (market.coinbaseProduct != null) {
            val cb = fetchCoinbaseCandles(market.coinbaseProduct, timeframe)
            if (cb.isSuccess && !isFlatCandleSeries(cb.getOrThrow().candles)) return cb
        }
        if (market.yahooSymbol != null) {
            val yh = fetchYahooCandles(market.yahooSymbol, timeframe)
            if (yh.isSuccess) {
                val data = yh.getOrThrow()
                if (!isFlatCandleSeries(data.candles) && data.candles.size >= 20) return yh
                // Weekend / sparse exotic FX session returns flat or very short 1m bars — fall back to last active intraday candles
                for (fallbackTf in listOf(TimeframeOption.M15, TimeframeOption.H1)) {
                    val retry = fetchYahooCandles(market.yahooSymbol, fallbackTf).getOrNull()
                    if (retry != null && !isFlatCandleSeries(retry.candles) && retry.candles.size >= 20) {
                        return Result.success(
                            retry.copy(
                                sourceLabel = "Yahoo (${fallbackTf.code} সক্রিয় সেশন)",
                            ),
                        )
                    }
                }
                return yh
            }
        }
        return Result.failure(IllegalStateException("${market.symbol} এর ক্যান্ডেল ডেটা পাওয়া যায়নি।"))
    }

    private fun fetchCoinbaseCandles(productId: String, timeframe: TimeframeOption): Result<MarketFeedResult> {
        return try {
            val req = Request.Builder()
                .url("https://api.exchange.coinbase.com/products/$productId/candles?granularity=${timeframe.coinbaseGranularitySec}")
                .header("Accept", "application/json")
                .header("User-Agent", "SignalPulseAI/2.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return Result.failure(IllegalStateException("Coinbase HTTP ${resp.code}"))
                val arr = JSONArray(resp.body?.string().orEmpty())
                if (arr.length() < 8) return Result.failure(IllegalStateException("অপর্যাপ্ত ক্যান্ডেল ডেটা"))
                val list = mutableListOf<Candle>()
                val limit = minOf(arr.length(), 80)
                for (i in 0 until limit) {
                    val row = arr.getJSONArray(i)
                    val close = row.getDouble(4)
                    if (close > 0.0) {
                        list.add(
                            Candle(
                                timestampMs = row.getLong(0) * 1000L,
                                low = row.getDouble(1),
                                high = row.getDouble(2),
                                open = row.getDouble(3),
                                close = close,
                                volume = row.optDouble(5, 1.0),
                            ),
                        )
                    }
                }
                list.sortBy { it.timestampMs }
                if (list.isEmpty()) return Result.failure(IllegalStateException("No valid candles"))
                val first = list.first().open
                val last = list.last().close
                val chg = if (first > 0) ((last - first) / first) * 100.0 else 0.0
                Result.success(
                    MarketFeedResult(
                        candles = list,
                        candles5m = list,
                        currentPrice = last,
                        medianLivePrice = last,
                        liveQuotes = emptyList(),
                        changePct = chg,
                        sourceLabel = "Coinbase OHLCV",
                        usedSearchFallback = false,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Coinbase candles failed for $productId: ${e.message}")
            Result.failure(e)
        }
    }

    private fun fetchYahooCandles(symbol: String, timeframe: TimeframeOption): Result<MarketFeedResult> {
        return try {
            val encoded = URLEncoder.encode(symbol, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 SignalPulseAI/2.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return Result.failure(IllegalStateException("Yahoo HTTP ${resp.code}"))
                val root = JSONObject(resp.body?.string().orEmpty())
                val resObj = root.getJSONObject("chart").optJSONArray("result")?.getJSONObject(0)
                    ?: return Result.failure(IllegalStateException("Empty chart result"))
                val tsArr = resObj.optJSONArray("timestamp")
                    ?: return Result.failure(IllegalStateException("Missing timestamps"))
                val quote = resObj.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
                val opens = quote.getJSONArray("open")
                val highs = quote.getJSONArray("high")
                val lows = quote.getJSONArray("low")
                val closes = quote.getJSONArray("close")
                val vols = quote.optJSONArray("volume")

                val list = mutableListOf<Candle>()
                for (i in 0 until tsArr.length()) {
                    if (closes.isNull(i) || opens.isNull(i) || highs.isNull(i) || lows.isNull(i)) continue
                    val close = closes.getDouble(i)
                    if (close > 0.0) {
                        list.add(
                            Candle(
                                timestampMs = tsArr.getLong(i) * 1000L,
                                open = opens.getDouble(i),
                                high = highs.getDouble(i),
                                low = lows.getDouble(i),
                                close = close,
                                volume = if (vols != null && !vols.isNull(i)) vols.optDouble(i, 1.0) else 1.0,
                            ),
                        )
                    }
                }
                val trimmed = list.takeLast(80)
                if (trimmed.size < 8) return Result.failure(IllegalStateException("Too few Yahoo candles"))
                val first = trimmed.first().open
                val last = trimmed.last().close
                val chg = if (first > 0) ((last - first) / first) * 100.0 else 0.0
                Result.success(
                    MarketFeedResult(
                        candles = trimmed,
                        candles5m = trimmed,
                        currentPrice = last,
                        medianLivePrice = last,
                        liveQuotes = emptyList(),
                        changePct = chg,
                        sourceLabel = "Yahoo Finance Live",
                        usedSearchFallback = false,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo candles failed for $symbol: ${e.message}")
            Result.failure(e)
        }
    }

    private fun fetchCoinbaseSpot(productId: String): Result<Double> = try {
        val req = Request.Builder()
            .url("https://api.coinbase.com/v2/prices/$productId/spot")
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return Result.failure(IllegalStateException("Coinbase HTTP ${resp.code}"))
            val price = JSONObject(resp.body?.string().orEmpty()).getJSONObject("data").getString("amount").toDouble()
            Result.success(price)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun fetchBinanceSpot(symbol: String): Result<Double> = try {
        val req = Request.Builder()
            .url("https://api.binance.com/api/v3/ticker/price?symbol=$symbol")
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return Result.failure(IllegalStateException("Binance HTTP ${resp.code}"))
            val price = JSONObject(resp.body?.string().orEmpty()).getString("price").toDouble()
            Result.success(price)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun fetchGoldApiSpot(): Result<Double> = try {
        val req = Request.Builder()
            .url("https://api.gold-api.com/price/XAU")
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return Result.failure(IllegalStateException("Gold-API HTTP ${resp.code}"))
            val price = JSONObject(resp.body?.string().orEmpty()).getDouble("price")
            Result.success(price)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun fetchFrankfurterRate(symbol: String): Result<Double> = try {
        val clean = symbol.replace(" (OTC)", "")
        val parts = clean.split("/")
        if (parts.size != 2) return Result.failure(IllegalStateException("Invalid FX pair"))
        val req = Request.Builder()
            .url("https://api.frankfurter.app/latest?from=${parts[0]}&to=${parts[1]}")
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return Result.failure(IllegalStateException("FX HTTP ${resp.code}"))
            val rate = JSONObject(resp.body?.string().orEmpty()).getJSONObject("rates").getDouble(parts[1])
            Result.success(rate)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun fetchBridgeTick(url: String, token: String): Result<Double> = try {
        val builder = Request.Builder().url(url.trim()).get()
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer $token")
            builder.header("X-Bridge-Token", token)
        }
        httpClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return Result.failure(IllegalStateException("Bridge HTTP ${resp.code}"))
            val body = resp.body?.string().orEmpty()
            val obj = JSONObject(body)
            val price = obj.optDouble("price", Double.NaN).let {
                if (it.isNaN()) obj.optDouble("last", Double.NaN) else it
            }
            if (price.isNaN() || price <= 0.0) return Result.failure(IllegalStateException("JSON এ 'price' ফিল্ড নেই"))
            Result.success(price)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun synthesizeSingleRangeCandles(spotPrice: Double, spreadPct: Double): List<Candle> {
        val now = System.currentTimeMillis()
        val delta = spotPrice * spreadPct
        return (0 until 24).map { idx ->
            val offset = ((idx % 4) - 1.5) * delta * 0.2
            val c = spotPrice + (if (idx == 23) 0.0 else offset * 0.5)
            Candle(
                timestampMs = now - (24 - idx) * 60_000L,
                open = spotPrice + offset,
                high = maxOf(spotPrice + offset, c) + abs(delta) * 0.25,
                low = minOf(spotPrice + offset, c) - abs(delta) * 0.25,
                close = c,
                volume = 1.0,
            )
        }
    }
}
