package com.example.adapters

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.core.Broker
import com.example.core.MarketAnalysisReport
import com.example.core.MarketSessionRiskReport
import com.example.core.MoneyManagementGuardReport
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "GeminiVisionAnalyzer"
private const val VISION_PRIMARY_TIMEOUT_MS = 28_000L
private const val VISION_FALLBACK_TIMEOUT_MS = 32_000L

private const val VISION_SYSTEM_PROMPT =
    "You are an elite institutional Price Action & Smart Money Concepts (SMC) human scalper thinking step-by-step for a Bengali-speaking trader. " +
        "Examine the chart image(s) carefully — if two frames are provided, compare Frame 1 (BEFORE) vs Frame 2 (NOW) to read exact forming-candle Buyer/Seller push, wick rejection speed, and momentum exhaustion. " +
        "Check EVERY trading logic before deciding: Key Levels (S/R, Order Blocks, FVG, Demand/Supply zones), Psychological Round Numbers (.000/.500/.250), " +
        "Liquidity Sweeps/Fakeouts, Pin Bar/Hammer/Shooting Star, Engulfing, SNR Break & Retest, 3-Candle impulse, and Doji chop. " +
        "MANDATORY DEVIL'S ADVOCATE CHECK: Before giving BUY/SELL, ask 'If I enter right now, WHY could I LOSE?' — if a Strong Seller zone sits overhead, a Strong Buyer zone sits below, or wick exhaustion threatens a reversal, downgrade to WAIT_HOLD. " +
        "Write all Bengali fields in crisp, natural Bengali (keep BUY, SELL, WAIT, NO TRADE, OTC, M1, M5, H1, S5, S/R, FVG, OB, Doji, Engulfing, Pin Bar, Round Number in English). " +
        "Never promise guaranteed profits. Return strict JSON matching the schema."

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
            "summaryBn" to Schema.string(description = "2 concise Bengali sentences summarizing the decision"),
            "whyDecisionBodyBn" to Schema.string(description = "2-3 crisp Bengali sentences explaining WHY to take this entry or WHY NOT to enter (NO TRADE)"),
            "matchedReasonsBn" to Schema.array(
                items = Schema.string(description = "One matched confirmation or strategy in Bengali"),
                description = "3 to 5 clear matched reasons supporting the verdict",
            ),
            "riskReasonsBn" to Schema.array(
                items = Schema.string(description = "One conflict, wick warning, or risk factor in Bengali"),
                description = "1 to 4 clear warnings or reasons against entry",
            ),
            "warningsBn" to Schema.string(description = "1 short Bengali warning about wicks, OTC noise, or image clarity"),
            "devilsAdvocateBn" to Schema.string(description = "1 sharp Bengali sentence answering: Why could this trade LOSE right now?"),
            "buyerSellerPressureBn" to Schema.string(description = "1 crisp Bengali sentence identifying where strong buyers or strong sellers are pushing"),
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
        visualScan: VisualCandleScanResult,
        calibratedQuantReport: MarketAnalysisReport?,
        secondaryM5VisualScan: VisualCandleScanResult? = null,
        sessionGuard: MarketSessionRiskReport? = null,
        moneyGuard: MoneyManagementGuardReport? = null,
        payoutOverridePct: Int? = ocrData.payoutPct,
        extraMultiTfContext: String = "",
        previousFrameBitmap: Bitmap? = null,
    ): VisionAnalysisReport {
        val displaySym = overrideSymbol.ifBlank { ocrData.detectedSymbol.ifBlank { "অজানা পেয়ার" } }
        val dualAlign = ChartVisualPixelAnalyzer.analyzeDualTimeframe(
            primary = visualScan,
            higherTf = secondaryM5VisualScan,
            primaryCode = timeframe.code,
            higherCode = if (timeframe.minutes >= 5) "M15" else "M5",
        )

        // Hybrid real on-device pixel candle scan + 30-strategy + dual-TF + risk guards when Firebase isn't bundled
        if (FirebaseApp.getApps(context).isEmpty()) {
            return buildHybridLocalReport(
                broker = broker,
                symbol = displaySym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = overridePrice,
                decimals = decimals,
                payoutPct = payoutOverridePct,
                visualScan = visualScan,
                dualAlign = dualAlign,
                sessionGuard = sessionGuard,
                moneyGuard = moneyGuard,
                calibrated = calibratedQuantReport,
                cloudNoteBn = "ক্লাউড Gemini AI এই APK-তে সংযুক্ত নেই (ঐচ্ছিক)। অন-ডিভাইস উইক/ক্যান্ডেল ভিশন + ডাইনামিক ব্যাকটেস্ট + ৩০ স্ট্র্যাটেজি দিয়ে সম্পূর্ণ বিশ্লেষণ করা হয়েছে।",
            )
        }

        val promptText = buildString {
            appendLine("Broker: ${broker.displayName}")
            appendLine("Expected Timeframe: ${timeframe.code} (${timeframe.labelBn})")
            if (displaySym.isNotBlank()) appendLine("OCR/User Pair Hint: $displaySym")
            if (overridePrice > 0.0) appendLine("OCR/User Exact Price Hint: $overridePrice")
            if (ocrData.payoutPct != null) appendLine("Detected Payout: ${ocrData.payoutPct}%")
            if (visualScan.hasValidChart) {
                appendLine(
                    "On-device pixel candle scan: trend=${visualScan.trendLabelBn}, " +
                        "green=${visualScan.greenRatioPct}%, red=${visualScan.redRatioPct}%, " +
                        "recentGreen=${visualScan.recentGreenCount}, recentRed=${visualScan.recentRedCount}, " +
                        "zonePos=${visualScan.zonePositionPct}%, chop=${visualScan.chopRatioPct}%.",
                )
            }
            if (calibratedQuantReport != null) {
                appendLine(
                    "Calibrated 30-strategy local context: ${calibratedQuantReport.direction.name} " +
                        "(BUY=${calibratedQuantReport.buyCount}, SELL=${calibratedQuantReport.sellCount}, " +
                        "HOLD=${calibratedQuantReport.neutralCount}, " +
                        "S=${calibratedQuantReport.technicals.supportLevel}, R=${calibratedQuantReport.technicals.resistanceLevel}).",
                )
            }
            if (extraMultiTfContext.isNotBlank()) {
                appendLine(extraMultiTfContext)
            }
            appendLine("Inspect the candlestick chart visually right now and give a fully transparent Bengali verdict focusing on exact Entry Price, Market Condition, What the market wants next, and Next 1-Minute UP/DOWN accuracy.")
        }

        val input = content {
            if (previousFrameBitmap != null && !previousFrameBitmap.isRecycled) {
                text("Frame 1 (BEFORE — previous live chart state):")
                image(previousFrameBitmap)
                text("Frame 2 (NOW — current live chart state; compare forming candle push, wicks & zone rejections against Frame 1):")
            }
            image(bitmap)
            text(promptText)
        }

        return try {
            val (rawJson, modelUsed) = runWithFallback(input)
            if (rawJson.isBlank()) {
                return buildHybridLocalReport(
                    broker = broker,
                    symbol = displaySym,
                    marketId = ocrData.matchedMarketId,
                    timeframe = timeframe,
                    exactPrice = overridePrice,
                    decimals = decimals,
                    payoutPct = payoutOverridePct,
                    visualScan = visualScan,
                    dualAlign = dualAlign,
                    sessionGuard = sessionGuard,
                    moneyGuard = moneyGuard,
                    calibrated = calibratedQuantReport,
                    cloudNoteBn = "Gemini Vision খালি উত্তর দিয়েছে — তাই অন-ডিভাইস ভিশন ক্যান্ডেল স্ক্যান + ৩০ স্ট্র্যাটেজি রেজাল্ট দেখানো হচ্ছে।",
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
            val matchedList = parseStringList(obj.optJSONArray("matchedReasonsBn")).toMutableList()
            val riskList = parseStringList(obj.optJSONArray("riskReasonsBn")).toMutableList()
            if (matchedList.isEmpty() && visualScan.matchedReasonsBn.isNotEmpty()) {
                matchedList.addAll(visualScan.matchedReasonsBn.take(3))
            }
            if (riskList.isEmpty() && visualScan.riskReasonsBn.isNotEmpty()) {
                riskList.addAll(visualScan.riskReasonsBn.take(3))
            }
            val whyTitle = when (parsedDir) {
                SignalDirection.CALL_BUY -> "কেন UP / BUY এন্ট্রি নেব?"
                SignalDirection.PUT_SELL -> "কেন DOWN / SELL এন্ট্রি নেব?"
                SignalDirection.WAIT_HOLD -> "কেন এখন এন্ট্রি নেব না (NO TRADE)?"
            }
            val devilsAdvocate = obj.optString("devilsAdvocateBn", "").trim()
            val pressureNote = obj.optString("buyerSellerPressureBn", "").trim()
            if (pressureNote.isNotEmpty()) {
                matchedList.add(0, "বায়ার/সেলার চাপ: $pressureNote")
            }
            if (devilsAdvocate.isNotEmpty()) {
                riskList.add(0, "কেন লস হতে পারে: $devilsAdvocate")
            }
            val whyBody = obj.optString("whyDecisionBodyBn", "").ifBlank {
                obj.optString("summaryBn", "স্ক্রিনশট ভিশন বিশ্লেষণ সম্পন্ন হয়েছে।")
            }
            val combinedWhyBody = buildString {
                append(whyBody)
                if (devilsAdvocate.isNotEmpty()) append(" [সেল্ফ-চেক: $devilsAdvocate]")
            }

            val blockedByGuard = moneyGuard?.payoutBlocked == true || moneyGuard?.cooldownActive == true || sessionGuard?.isNewsRiskWindow == true
            val finalCloudDir = when {
                blockedByGuard || dualAlign?.overrideToWait == true -> SignalDirection.WAIT_HOLD
                else -> parsedDir
            }
            if (dualAlign != null) {
                if (dualAlign.aligned) matchedList.add(dualAlign.statusTitleBn)
                else riskList.add(dualAlign.detailBn)
            }
            if (sessionGuard?.newsWarningBn != null) riskList.add(sessionGuard.newsWarningBn)
            if (moneyGuard?.warningBn != null) riskList.add(moneyGuard.warningBn)

            VisionAnalysisReport(
                id = UUID.randomUUID().toString(),
                broker = broker,
                symbol = resolvedSym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = parsedPrice,
                decimals = decimals,
                payoutPct = payoutOverridePct,
                direction = finalCloudDir,
                confidencePct = if (finalCloudDir == SignalDirection.WAIT_HOLD) minOf(52, safeConf) else (safeConf + (dualAlign?.confidenceAdjustment ?: 0)).coerceIn(50, 92),
                riskLevel = if (blockedByGuard) "HIGH" else obj.optString("riskLevel", "MEDIUM").uppercase(),
                candlePatternBn = obj.optString("candlePatternBn", visualScan.candlePatternBn),
                trendBn = obj.optString("trendBn", visualScan.trendLabelBn),
                keyZonesBn = obj.optString("keyZonesBn", visualScan.zoneNoteBn),
                entryAdviceBn = obj.optString("entryAdviceBn", "ক্যান্ডেল ক্লোজ দেখে ১%–৩% রিস্কে এন্ট্রি নিন।"),
                summaryBn = obj.optString("summaryBn", "স্ক্রিনশট ভিশন অ্যানালাইসিস সম্পন্ন হয়েছে।"),
                warningsBn = obj.optString("warningsBn", "OTC মার্কেটে হঠাৎ স্পাইকের ঝুঁকি থাকতে পারে।"),
                whyDecisionTitleBn = when (finalCloudDir) {
                    SignalDirection.CALL_BUY -> "কেন UP / BUY এন্ট্রি নেব?"
                    SignalDirection.PUT_SELL -> "কেন DOWN / SELL এন্ট্রি নেব?"
                    SignalDirection.WAIT_HOLD -> "কেন এখন এন্ট্রি নেব না (NO TRADE)?"
                },
                whyDecisionBodyBn = if (blockedByGuard) {
                    listOfNotNull(moneyGuard?.warningBn, sessionGuard?.newsWarningBn, combinedWhyBody).joinToString(" ")
                } else combinedWhyBody,
                matchedReasonsBn = matchedList.distinct(),
                riskReasonsBn = riskList.distinct(),
                visualStatsBn = if (visualScan.hasValidChart) {
                    "সবুজ ${visualScan.greenRatioPct}% · লাল ${visualScan.redRatioPct}% · জোন ${visualScan.zonePositionPct}% · চপ ${visualScan.chopRatioPct}%"
                } else "",
                wickSummaryBn = visualScan.wickSummaryBn,
                mtfAlignmentTitleBn = dualAlign?.statusTitleBn.orEmpty(),
                mtfAlignmentDetailBn = dualAlign?.detailBn.orEmpty(),
                mtfAligned = dualAlign?.aligned == true,
                sessionGuard = sessionGuard,
                moneyGuard = moneyGuard,
                modelUsed = modelUsed,
                usedOcrOnlyFallback = false,
                calibratedQuantReport = calibratedQuantReport,
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini vision timed out", e)
            buildHybridLocalReport(
                broker = broker,
                symbol = displaySym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = overridePrice,
                decimals = decimals,
                payoutPct = payoutOverridePct,
                visualScan = visualScan,
                dualAlign = dualAlign,
                sessionGuard = sessionGuard,
                moneyGuard = moneyGuard,
                calibrated = calibratedQuantReport,
                cloudNoteBn = "Gemini Vision টাইমআউট হয়েছে — অন-ডিভাইস ভিশন ক্যান্ডেল স্ক্যান + ৩০ স্ট্র্যাটেজি রেজাল্ট দেখানো হচ্ছে।",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini vision failed", e)
            buildHybridLocalReport(
                broker = broker,
                symbol = displaySym,
                marketId = ocrData.matchedMarketId,
                timeframe = timeframe,
                exactPrice = overridePrice,
                decimals = decimals,
                payoutPct = payoutOverridePct,
                visualScan = visualScan,
                dualAlign = dualAlign,
                sessionGuard = sessionGuard,
                moneyGuard = moneyGuard,
                calibrated = calibratedQuantReport,
                cloudNoteBn = "ক্লাউড AI সংযোগে সমস্যা হয়েছে — অন-ডিভাইস ভিশন ক্যান্ডেল স্ক্যান + ৩০ স্ট্র্যাটেজি দিয়ে ফলাফল দেওয়া হয়েছে।",
            )
        }
    }

    /**
     * Produces a real, transparent, evidence-backed analysis combining our on-device
     * candlestick pixel scanner + calibrated 30-strategy engine so APK builds without
     * Firebase never show a blank/lazy WAIT card.
     */
    private fun buildHybridLocalReport(
        broker: Broker,
        symbol: String,
        marketId: String?,
        timeframe: TimeframeOption,
        exactPrice: Double,
        decimals: Int,
        payoutPct: Int?,
        visualScan: VisualCandleScanResult,
        dualAlign: DualFrameAlignmentResult?,
        sessionGuard: MarketSessionRiskReport?,
        moneyGuard: MoneyManagementGuardReport?,
        calibrated: MarketAnalysisReport?,
        cloudNoteBn: String,
    ): VisionAnalysisReport {
        val matched = mutableListOf<String>()
        val risks = mutableListOf<String>()

        matched.addAll(visualScan.matchedReasonsBn)
        risks.addAll(visualScan.riskReasonsBn)

        var rawDir: SignalDirection
        var rawConf: Int
        var trendText = visualScan.trendLabelBn
        var patternText = visualScan.candlePatternBn
        var zonesText = visualScan.zoneNoteBn

        if (calibrated != null) {
            val topAlignedVotes = calibrated.strategyVotes
                .filter { it.direction == calibrated.direction && calibrated.direction != SignalDirection.WAIT_HOLD }
                .sortedByDescending { it.confidence }
                .take(4)

            topAlignedVotes.forEach { v ->
                matched.add("${v.nameBn}: ${v.reasonBn}")
            }
            if (calibrated.backtest != null) {
                matched.add(calibrated.backtest.summaryBn)
            }
            if (calibrated.playbook.trendsAligned) {
                matched.add("1m ও 5m ট্রেন্ড একই দিকে aligned (${calibrated.playbook.trend1m.labelBn})")
            } else {
                risks.add("1m ও 5m ট্রেন্ড এখনো পুরোপুরি একমত নয়")
            }
            if (!calibrated.playbook.marketClean) {
                risks.add(calibrated.playbook.cleanlinessNoteBn)
            }
            zonesText = "দৃশ্যমান জোন ${visualScan.zonePositionPct}% | S: ${"%.${decimals}f".format(calibrated.technicals.supportLevel)} · R: ${"%.${decimals}f".format(calibrated.technicals.resistanceLevel)}"

            rawDir = when {
                visualScan.hasValidChart && visualScan.direction == calibrated.direction -> calibrated.direction
                visualScan.hasValidChart && visualScan.direction != SignalDirection.WAIT_HOLD && calibrated.direction == SignalDirection.WAIT_HOLD -> {
                    risks.add("৩০ স্ট্র্যাটেজি নিরপেক্ষ থাকলেও স্ক্রিনশট ক্যান্ডেলে ${visualScan.direction.labelEn} মোমেন্টাম পাওয়া গেছে")
                    visualScan.direction
                }
                calibrated.direction != SignalDirection.WAIT_HOLD && visualScan.direction == SignalDirection.WAIT_HOLD -> {
                    risks.add("৩০ স্ট্র্যাটেজিতে দিক স্পষ্ট হলেও স্ক্রিনশটের ক্যান্ডেলগুলো মিশ্র/চপি")
                    calibrated.direction
                }
                visualScan.hasValidChart && visualScan.direction != SignalDirection.WAIT_HOLD && calibrated.direction != SignalDirection.WAIT_HOLD && visualScan.direction != calibrated.direction -> {
                    risks.add("স্ক্রিনশট ভিশন (${visualScan.direction.labelEn}) ও ৩০ স্ট্র্যাটেজি (${calibrated.direction.labelEn}) পরস্পরবিরোধী — তাই NO TRADE সবচেয়ে নিরাপদ")
                    SignalDirection.WAIT_HOLD
                }
                else -> SignalDirection.WAIT_HOLD
            }

            rawConf = when {
                rawDir == SignalDirection.WAIT_HOLD -> minOf(52, maxOf(38, (visualScan.confidencePct + calibrated.accuracyPct) / 2)).coerceIn(36, 54)
                visualScan.direction == calibrated.direction -> ((visualScan.confidencePct * 0.45f) + (calibrated.accuracyPct * 0.55f)).toInt().coerceIn(58, 86)
                else -> ((visualScan.confidencePct + calibrated.accuracyPct) / 2 - 4).coerceIn(52, 72)
            }
            if (!visualScan.hasValidChart) {
                trendText = calibrated.technicals.regimeBn
                patternText = "ভিজ্যুয়াল ক্যান্ডেল অস্পষ্ট — ৩০ স্ট্র্যাটেজি ভিত্তিক"
            }
        } else {
            rawDir = visualScan.direction
            rawConf = visualScan.confidencePct
            if (visualScan.hasValidChart) {
                risks.add("এই পেয়ারটি অনলাইন প্রোক্সিতে ম্যাচ হয়নি — বিশ্লেষণটি সরাসরি আপনার স্ক্রিনশটের ক্যান্ডেল থেকে নেওয়া হয়েছে")
            }
        }

        // Apply M1+M5 dual-frame alignment guard
        if (dualAlign != null) {
            if (dualAlign.aligned) matched.add(dualAlign.statusTitleBn)
            else risks.add(dualAlign.detailBn)
            if (dualAlign.overrideToWait) {
                rawDir = SignalDirection.WAIT_HOLD
                rawConf = minOf(48, rawConf)
            } else if (rawDir != SignalDirection.WAIT_HOLD) {
                rawConf = (rawConf + dualAlign.confidenceAdjustment).coerceIn(52, 90)
            }
        }

        // Apply Session, News & Money-Management / Payout / Cooldown Guards
        if (sessionGuard?.newsWarningBn != null) risks.add(0, sessionGuard.newsWarningBn)
        if (moneyGuard?.warningBn != null) risks.add(0, moneyGuard.warningBn)

        val blockedByGuard = moneyGuard?.payoutBlocked == true ||
            moneyGuard?.cooldownActive == true ||
            sessionGuard?.isNewsRiskWindow == true

        val finalDir = if (blockedByGuard) SignalDirection.WAIT_HOLD else rawDir
        val finalConf = if (blockedByGuard) minOf(46, rawConf) else rawConf

        val whyTitle = when (finalDir) {
            SignalDirection.CALL_BUY -> "কেন UP / BUY এন্ট্রি নেব?"
            SignalDirection.PUT_SELL -> "কেন DOWN / SELL এন্ট্রি নেব?"
            SignalDirection.WAIT_HOLD -> "কেন এখন এন্ট্রি নেব না (NO TRADE)?"
        }

        val whyBody = when (finalDir) {
            SignalDirection.CALL_BUY -> buildString {
                append("দৃশ্যমান ক্যান্ডেল ও স্ট্র্যাটেজি বিশ্লেষণে ঊর্ধ্বমুখী (UP/BUY) শক্তি বেশি মিলেছে")
                if (calibrated != null) append(" (BUY ${calibrated.buyCount} / SELL ${calibrated.sellCount})")
                if (dualAlign?.aligned == true) append(" এবং বড় টাইমফ্রেমও একমত")
                append("। ক্যান্ডেল ক্লোজ ধরে থাকলে প্রস্তাবিত রিস্ক মেনে ${timeframe.code} সময়ের BUY সেটআপ বিবেচনা করতে পারেন।")
            }
            SignalDirection.PUT_SELL -> buildString {
                append("দৃশ্যমান ক্যান্ডেল ও স্ট্র্যাটেজি বিশ্লেষণে নিম্নমুখী (DOWN/SELL) চাপ বেশি মিলেছে")
                if (calibrated != null) append(" (SELL ${calibrated.sellCount} / BUY ${calibrated.buyCount})")
                if (dualAlign?.aligned == true) append(" এবং বড় টাইমফ্রেমও একমত")
                append("। রেজিস্ট্যান্সের নিচে ক্যান্ডেল ক্লোজ নিশ্চিত হলে প্রস্তাবিত রিস্ক মেনে ${timeframe.code} সময়ের SELL সেটআপ বিবেচনা করতে পারেন।")
            }
            SignalDirection.WAIT_HOLD -> buildString {
                append("এই মুহূর্তে নিরাপদ ও শর্তপূরণকারী এন্ট্রি পাওয়া যায়নি")
                if (risks.isNotEmpty()) append(" — মূল কারণ: ${risks.first()}")
                append("। জোর করে এন্ট্রি নিলে লসের ঝুঁকি বেশি, তাই পরিস্থিতি পরিষ্কার না হওয়া পর্যন্ত অপেক্ষা করাই প্রফেশনাল সিদ্ধান্ত।")
            }
        }

        val summaryText = when (finalDir) {
            SignalDirection.CALL_BUY -> "বিশ্লেষণে ${symbol}-এ বুলিশ (UP) কনফার্মেশন পাওয়া গেছে (${matched.size}টি পয়েন্ট মিলেছে)।"
            SignalDirection.PUT_SELL -> "বিশ্লেষণে ${symbol}-এ বিয়ারিশ (DOWN) কনফার্মেশন পাওয়া গেছে (${matched.size}টি পয়েন্ট মিলেছে)।"
            SignalDirection.WAIT_HOLD -> "${symbol}-এর জন্য বর্তমান নিরাপদ সিদ্ধান্ত হলো WAIT / NO TRADE।"
        }

        val riskLevel = when {
            finalDir == SignalDirection.WAIT_HOLD -> "HIGH"
            risks.size >= 3 || finalConf < 60 -> "MEDIUM"
            else -> "LOW"
        }

        return VisionAnalysisReport(
            id = UUID.randomUUID().toString(),
            broker = broker,
            symbol = symbol,
            marketId = marketId,
            timeframe = timeframe,
            exactPrice = exactPrice,
            decimals = decimals,
            payoutPct = payoutPct,
            direction = finalDir,
            confidencePct = finalConf,
            riskLevel = riskLevel,
            candlePatternBn = patternText,
            trendBn = trendText,
            keyZonesBn = zonesText,
            entryAdviceBn = if (finalDir == SignalDirection.WAIT_HOLD) {
                "নিরাপদ শর্ত (কমপক্ষে ৮০% পেআউট, নিউজমুক্ত সেশন ও স্পষ্ট ক্যান্ডেল) পূরণ না হওয়া পর্যন্ত এন্ট্রি নেবেন না।"
            } else {
                moneyGuard?.summaryBn ?: calibrated?.entryPlanBn ?: "বর্তমান ক্যান্ডেল ক্লোজ দেখে ${timeframe.code} এক্সপায়ারিতে ১%–৩% রিস্ক মেনে এন্ট্রি নিন।"
            },
            summaryBn = summaryText,
            warningsBn = risks.firstOrNull() ?: "OTC মার্কেটে হঠাৎ স্পাইকের ঝুঁকি থাকতে পারে।",
            whyDecisionTitleBn = whyTitle,
            whyDecisionBodyBn = whyBody,
            matchedReasonsBn = matched.distinct(),
            riskReasonsBn = risks.distinct(),
            visualStatsBn = if (visualScan.hasValidChart) {
                "সবুজ ${visualScan.greenRatioPct}% · লাল ${visualScan.redRatioPct}% · জোন ${visualScan.zonePositionPct}% · চপ ${visualScan.chopRatioPct}%"
            } else "",
            wickSummaryBn = visualScan.wickSummaryBn,
            mtfAlignmentTitleBn = dualAlign?.statusTitleBn.orEmpty(),
            mtfAlignmentDetailBn = dualAlign?.detailBn.orEmpty(),
            mtfAligned = dualAlign?.aligned == true,
            sessionGuard = sessionGuard,
            moneyGuard = moneyGuard,
            modelUsed = buildString {
                append(if (calibrated != null) "অন-ডিভাইস ভিশন + ৩০ স্ট্র্যাটেজি" else "অন-ডিভাইস উইক ও ক্যান্ডেল ভিশন")
                if (dualAlign != null) append(" (M1+M5)")
            },
            usedOcrOnlyFallback = true,
            errorNoteBn = cloudNoteBn,
            calibratedQuantReport = calibrated,
        )
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotEmpty()) out.add(s)
        }
        return out
    }

    private fun parseDir(raw: String): SignalDirection = when (raw.trim().uppercase()) {
        "CALL_BUY", "BUY", "UP" -> SignalDirection.CALL_BUY
        "PUT_SELL", "SELL", "DOWN" -> SignalDirection.PUT_SELL
        else -> SignalDirection.WAIT_HOLD
    }
}
