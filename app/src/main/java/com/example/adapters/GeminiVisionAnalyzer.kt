package com.example.adapters

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.core.Broker
import com.example.core.MarketAnalysisReport
import com.example.core.OcrChartData
import com.example.core.SignalDirection
import com.example.core.TimeframeOption
import com.example.core.VisionAnalysisReport
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "GeminiVisionAnalyzer"
private const val VISION_PRIMARY_TIMEOUT_MS = 28_000L
private const val VISION_FALLBACK_TIMEOUT_MS = 32_000L

private const val VISION_SYSTEM_PROMPT =
    "You are an institutional Price Action & Smart Money Concepts (SMC) chart analyst for a Bengali-speaking trader. " +
        "Examine the uploaded trading platform chart screenshot carefully (candlesticks, wicks, body size, momentum, " +
        "Support/Resistance levels, Order Blocks, Fair Value Gaps, Liquidity Sweeps, Round Numbers, and Doji chop). " +
        "Cross-check the visible chart pair name and exact current price pill against the OCR hints provided. " +
        "Return strict JSON matching the schema. " +
        "Write all Bengali fields in crisp, natural Bengali (keep BUY, SELL, WAIT, OTC, M1, M5, S/R, FVG, OB, Doji, Engulfing, Pin Bar in English). " +
        "Never promise guaranteed profits. If the chart is blurry, choppy, filled with Dojis, or direction is unclear, return WAIT_HOLD."

class GeminiVisionAnalyzer {

    private val schema = Schema.obj(
        properties = mapOf(
            "detectedSymbol" to Schema.string(description = "Exact pair visible on chart, e.g. USD/BDT (OTC)"),
            "detectedPrice" to Schema.string(description = "Exact current live price pill visible on chart axis"),
            "direction" to Schema.enumeration(values = listOf("CALL_BUY", "PUT_SELL", "WAIT_HOLD")),
            "confidencePct" to Schema.integer(description = "Realistic confidence from 35 to 90"),
            "riskLevel" to Schema.enumeration(values = listOf("LOW", "MEDIUM", "HIGH")),
            "candlePatternBn" to Schema.string(description = "Short Bengali description of latest candlestick pattern"),
            "trendBn" to Schema.string(description = "Short Bengali description of visible trend structure"),
            "keyZonesBn" to Schema.string(description = "Short Bengali note on visible S/R, OB, FVG, or round numbers"),
            "entryAdviceBn" to Schema.string(description = "1 sharp Bengali sentence on entry timing & 1%-3% risk"),
            "summaryBn" to Schema.string(description = "2 concise Bengali sentences explaining the decision"),
            "warningsBn" to Schema.string(description = "1 short Bengali warning about wicks, OTC noise, or image clarity"),
        ),
    )

    private val sysContent = content { text(VISION_SYSTEM_PROMPT) }

    private fun buildModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            systemInstruction = sysContent,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL throws HTTP 400)
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || Regex("\\b(?:400|401|403)\\b").containsMatchIn(msg)) return false
            return Regex("\\b(?:429|503|504)\\b").containsMatchIn(msg) ||
                listOf("unavailable", "overloaded", "quota", "rate limit", "resource_exhausted").any { it in msg }
        }
        return false
    }

    private suspend fun streamVision(model: GenerativeModel, input: Content): String {
        val sb = StringBuilder()
        model.generateContentStream(input).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) sb.append(delta)
        }
        return sb.toString()
    }

    private suspend fun runWithFallback(input: Content): Pair<String, String> {
        try {
            val text = withTimeout(VISION_PRIMARY_TIMEOUT_MS) { streamVision(primaryModel, input) }
            return text to "gemini-4-hydrogen"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary vision model timed out; trying fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
            Log.w(TAG, "Primary vision hit transient error; trying fallback", e)
        }
        val text = withTimeout(VISION_FALLBACK_TIMEOUT_MS) { streamVision(fallbackModel, input) }
        return text to "gemini-3.5-flash-lite"
    }

    suspend fun analyzeChartImage(
        context: Context,
        bitmap: Bitmap,
        broker: Broker,
        timeframe: TimeframeOption,
        ocrData: OcrChartData,
        overrideSymbol: String,
        overridePrice: Double,
        decimals: Int,
        calibratedQuantReport: MarketAnalysisReport?,
    ): VisionAnalysisReport {
        val displaySym = overrideSymbol.ifBlank { ocrData.detectedSymbol.ifBlank { "অজানা পেয়ার" } }

        // Honest offline fallback when GitHub APK was built without GOOGLE_SERVICES_JSON_BASE64
        if (FirebaseApp.getApps(context).isEmpty()) {
            return buildOcrFallbackReport(
                broker = broker,
                symbol = displaySym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = overridePrice,
                decimals = decimals,
                payoutPct = ocrData.payoutPct,
                calibrated = calibratedQuantReport,
                reasonBn = "এই APK-তে Firebase AI কনফিগ (GOOGLE_SERVICES_JSON_BASE64) এখনো যুক্ত নেই। তাই অন-ডিভাইস OCR প্রাইস + ৩০ স্ট্র্যাটেজি ইঞ্জিন দিয়ে রেজাল্ট দেওয়া হয়েছে।",
            )
        }

        val promptText = buildString {
            appendLine("Broker: ${broker.displayName}")
            appendLine("Expected Timeframe: ${timeframe.code} (${timeframe.labelBn})")
            if (displaySym.isNotBlank()) appendLine("OCR/User Pair Hint: $displaySym")
            if (overridePrice > 0.0) appendLine("OCR/User Exact Price Hint: $overridePrice")
            if (ocrData.payoutPct != null) appendLine("Detected Payout: ${ocrData.payoutPct}%")
            if (calibratedQuantReport != null) {
                appendLine(
                    "Calibrated 30-strategy local context: ${calibratedQuantReport.direction.name} " +
                        "(BUY=${calibratedQuantReport.buyCount}, SELL=${calibratedQuantReport.sellCount}, " +
                        "S=${calibratedQuantReport.technicals.supportLevel}, R=${calibratedQuantReport.technicals.resistanceLevel}).",
                )
            }
            appendLine("Inspect the candlestick chart visually right now and give a structured Bengali signal.")
        }

        val input = content {
            image(bitmap)
            text(promptText)
        }

        return try {
            val (rawJson, modelUsed) = runWithFallback(input)
            if (rawJson.isBlank()) {
                return buildOcrFallbackReport(
                    broker = broker,
                    symbol = displaySym,
                    marketId = ocrData.matchedMarketId,
                    timeframe = timeframe,
                    exactPrice = overridePrice,
                    decimals = decimals,
                    payoutPct = ocrData.payoutPct,
                    calibrated = calibratedQuantReport,
                    reasonBn = "Gemini Vision খালি উত্তর দিয়েছে — OCR + ৩০ স্ট্র্যাটেজি রেজাল্ট দেখানো হচ্ছে।",
                )
            }
            val obj = JSONObject(rawJson)
            val parsedDir = parseDir(obj.optString("direction", "WAIT_HOLD"))
            val parsedPrice = obj.optString("detectedPrice", "")
                .filter { it.isDigit() || it == '.' }
                .toDoubleOrNull()
                ?.takeIf { it > 0.0 }
                ?: overridePrice
            val resolvedSym = overrideSymbol.ifBlank {
                obj.optString("detectedSymbol", "").ifBlank { displaySym }
            }
            val rawConf = obj.optInt("confidencePct", 55)
            val safeConf = if (parsedDir == SignalDirection.WAIT_HOLD) {
                rawConf.coerceIn(35, 54)
            } else {
                rawConf.coerceIn(50, 90)
            }

            VisionAnalysisReport(
                id = UUID.randomUUID().toString(),
                broker = broker,
                symbol = resolvedSym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = parsedPrice,
                decimals = decimals,
                payoutPct = ocrData.payoutPct,
                direction = parsedDir,
                confidencePct = safeConf,
                riskLevel = obj.optString("riskLevel", "MEDIUM").uppercase(),
                candlePatternBn = obj.optString("candlePatternBn", "ক্যান্ডেল প্যাটার্ন শনাক্ত হয়নি"),
                trendBn = obj.optString("trendBn", "নিউট্রাল / সাইডওয়েজ"),
                keyZonesBn = obj.optString("keyZonesBn", "চার্টে স্পষ্ট S/R জোন যাচাই করুন"),
                entryAdviceBn = obj.optString("entryAdviceBn", "ক্যান্ডেল ক্লোজ দেখে ১%–৩% রিস্কে এন্ট্রি নিন।"),
                summaryBn = obj.optString("summaryBn", "স্ক্রিনশট ভিশন অ্যানালাইসিস সম্পন্ন হয়েছে।"),
                warningsBn = obj.optString("warningsBn", "OTC মার্কেটে হঠাৎ স্পাইকের ঝুঁকি থাকতে পারে।"),
                modelUsed = modelUsed,
                usedOcrOnlyFallback = false,
                calibratedQuantReport = calibratedQuantReport,
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini vision timed out", e)
            buildOcrFallbackReport(
                broker = broker,
                symbol = displaySym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = overridePrice,
                decimals = decimals,
                payoutPct = ocrData.payoutPct,
                calibrated = calibratedQuantReport,
                reasonBn = "Gemini Vision টাইমআউট হয়েছে — OCR ও লোকাল ৩০ স্ট্র্যাটেজি ফলাফল দেখানো হচ্ছে।",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini vision failed", e)
            buildOcrFallbackReport(
                broker = broker,
                symbol = displaySym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = overridePrice,
                decimals = decimals,
                payoutPct = ocrData.payoutPct,
                calibrated = calibratedQuantReport,
                reasonBn = "Gemini Vision সংযোগে সমস্যা: ${e.localizedMessage?.take(100) ?: "অজানা ত্রুটি"}",
            )
        }
    }

    private fun buildOcrFallbackReport(
        broker: Broker,
        symbol: String,
        marketId: String?,
        timeframe: TimeframeOption,
        exactPrice: Double,
        decimals: Int,
        payoutPct: Int?,
        calibrated: MarketAnalysisReport?,
        reasonBn: String,
    ): VisionAnalysisReport {
        val dir = calibrated?.direction ?: SignalDirection.WAIT_HOLD
        val acc = calibrated?.accuracyPct ?: 45
        return VisionAnalysisReport(
            id = UUID.randomUUID().toString(),
            broker = broker,
            symbol = symbol,
            marketId = marketId,
            timeframe = timeframe,
            exactPrice = exactPrice,
            decimals = decimals,
            payoutPct = payoutPct,
            direction = dir,
            confidencePct = if (dir == SignalDirection.WAIT_HOLD) acc.coerceIn(35, 54) else acc.coerceIn(50, 88),
            riskLevel = if (calibrated == null || dir == SignalDirection.WAIT_HOLD) "HIGH" else "MEDIUM",
            candlePatternBn = "ভিশন এআই ছাড়া ক্যান্ডেল প্যাটার্ন অটো-স্ক্যান সম্ভব নয়",
            trendBn = calibrated?.technicals?.regimeBn ?: "স্ক্রিনশট দেখে নিজে ট্রেন্ড যাচাই করুন",
            keyZonesBn = calibrated?.let {
                "S: ${"%.${decimals}f".format(it.technicals.supportLevel)} · R: ${"%.${decimals}f".format(it.technicals.resistanceLevel)}"
            } ?: "অপশনাল পেয়ার ম্যাচ হলে S/R জোন দেখাবে",
            entryAdviceBn = calibrated?.entryPlanBn ?: "ক্যান্ডেল ক্লোজ ও S/R লেভেল দেখে ১%–৩% রিস্কে এন্ট্রি নিন।",
            summaryBn = if (calibrated != null) {
                "স্ক্রিনশটের আসল প্রাইস দিয়ে ৩০টি স্ট্র্যাটেজি সমন্বয় করা হয়েছে (BUY ${calibrated.buyCount} / SELL ${calibrated.sellCount})।"
            } else {
                "স্ক্রিনশট থেকে OCR প্রাইস শনাক্ত হয়েছে। সম্পূর্ণ ভিশন বিশ্লেষণের জন্য GitHub Secret এ GOOGLE_SERVICES_JSON_BASE64 যুক্ত করুন।"
            },
            warningsBn = reasonBn,
            modelUsed = "OCR + Local Quant",
            usedOcrOnlyFallback = true,
            errorNoteBn = reasonBn,
            calibratedQuantReport = calibrated,
        )
    }

    private fun parseDir(raw: String): SignalDirection = when (raw.trim().uppercase()) {
        "CALL_BUY", "BUY", "UP" -> SignalDirection.CALL_BUY
        "PUT_SELL", "SELL", "DOWN" -> SignalDirection.PUT_SELL
        else -> SignalDirection.WAIT_HOLD
    }
}
