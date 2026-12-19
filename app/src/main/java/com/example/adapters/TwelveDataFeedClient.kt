package com.example.adapters

import com.example.BuildConfig
import com.example.core.Candle
import com.example.core.MarketPair
import com.example.core.TimeframeOption
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Optional institutional real-time feed powered by Twelve Data API.
 * Configured via AI Studio Secrets / GitHub Secret `TWELVE_DATA_API_KEY` (injected into BuildConfig).
 * Gracefully returns null/disabled when no key is configured so the app runs seamlessly on free feeds.
 */
class TwelveDataFeedClient(private val httpClient: OkHttpClient) {

    private fun activeApiKey(): String {
        val raw = runCatching { BuildConfig.TWELVE_DATA_API_KEY }.getOrDefault("").trim()
        if (raw.isEmpty() || raw.contains("DEFAULT_VALUE", ignoreCase = true) || raw.contains("PLACEHOLDER", ignoreCase = true)) {
            return ""
        }
        return raw
    }

    fun isConfigured(): Boolean = activeApiKey().isNotEmpty()

    private fun mapToTwelveSymbol(market: MarketPair): String {
        val base = market.symbol
            .replace("(OTC)", "", ignoreCase = true)
            .replace("OTC", "", ignoreCase = true)
            .trim()
        return when {
            base.equals("GOLD", ignoreCase = true) || market.id.startsWith("XAU") -> "XAU/USD"
            market.id.startsWith("XAG") -> "XAG/USD"
            market.id.startsWith("USOIL") -> "WTI/USD"
            base.contains("/") -> base.replace(" ", "")
            else -> base
        }
    }

    private fun mapInterval(tf: TimeframeOption): String = when (tf) {
        TimeframeOption.M1 -> "1min"
        TimeframeOption.M2 -> "1min"
        TimeframeOption.M3 -> "5min"
        TimeframeOption.M5 -> "5min"
        TimeframeOption.M15 -> "15min"
        TimeframeOption.M30 -> "30min"
        TimeframeOption.H1 -> "1h"
    }

    fun fetchSpotPrice(market: MarketPair): Double? {
        val key = activeApiKey()
        if (key.isEmpty()) return null
        return runCatching {
            val sym = URLEncoder.encode(mapToTwelveSymbol(market), "UTF-8")
            val req = Request.Builder()
                .url("https://api.twelvedata.com/price?symbol=$sym&apikey=$key")
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                if (json.has("code") && json.optInt("code", 200) >= 400) return@use null
                json.optString("price", "").toDoubleOrNull()?.takeIf { it > 0.0 }
            }
        }.getOrNull()
    }

    fun fetchCandles(market: MarketPair, timeframe: TimeframeOption): MarketFeedResult? {
        val key = activeApiKey()
        if (key.isEmpty()) return null
        return runCatching {
            val sym = URLEncoder.encode(mapToTwelveSymbol(market), "UTF-8")
            val interval = mapInterval(timeframe)
            val req = Request.Builder()
                .url("https://api.twelvedata.com/time_series?symbol=$sym&interval=$interval&outputsize=100&apikey=$key")
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                if (root.optString("status") == "error") return@use null
                val values = root.optJSONArray("values") ?: return@use null
                if (values.length() < 15) return@use null

                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = mutableListOf<Candle>()
                for (i in values.length() - 1 downTo 0) {
                    val row = values.optJSONObject(i) ?: continue
                    val dt = row.optString("datetime", "")
                    val ts = runCatching { sdf.parse(dt)?.time }.getOrNull()
                        ?: (System.currentTimeMillis() - i * 60_000L)
                    val o = row.optString("open").toDoubleOrNull() ?: continue
                    val h = row.optString("high").toDoubleOrNull() ?: continue
                    val l = row.optString("low").toDoubleOrNull() ?: continue
                    val c = row.optString("close").toDoubleOrNull() ?: continue
                    val v = row.optString("volume", "1").toDoubleOrNull() ?: 1.0
                    parsed.add(Candle(ts, o, h, l, c, v.coerceAtLeast(1.0)))
                }
                if (parsed.size < 15) return@use null
                val firstClose = parsed.first().close.coerceAtLeast(1e-9)
                val lastClose = parsed.last().close
                val chgPct = ((lastClose - firstClose) / firstClose) * 100.0
                MarketFeedResult(
                    candles = parsed,
                    candles5m = parsed,
                    currentPrice = lastClose,
                    medianLivePrice = lastClose,
                    liveQuotes = emptyList(),
                    changePct = chgPct,
                    sourceLabel = if (market.isOtc) "Twelve Data Live (OTC প্রোক্সি)" else "Twelve Data Real-Time",
                    usedSearchFallback = market.isOtc,
                )
            }
        }.getOrNull()
    }
}
