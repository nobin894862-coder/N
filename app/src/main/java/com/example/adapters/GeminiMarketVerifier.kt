package com.example.adapters

import android.content.Context
import android.util.Log
import com.example.core.AgentVerdict
import com.example.core.Broker
import com.example.core.GeminiVerification
import com.example.core.MarketPair
import com.example.core.ProPlaybookReport
import com.example.core.SignalDirection
import com.example.core.StrategyVoteItem
import com.example.core.TechnicalSummary
import com.example.core.TimeframeOption
import com.example.core.UserBias
import com.example.core.formatPrice
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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

private const val TAG = "GeminiMarketVerifier"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val COUNCIL_SYSTEM_PROMPT =
    "You coordinate a 4-Agent Institutional Trading Council for a Bengali-speaking trader. " +
        "Evaluate the 30-strategy votes, 1m & 5m MTF trend alignment, market cleanliness (Doji/wick chop), MACD + divergence, " +
        "ZigZag 50% Premium/Discount zone, 5-zone confluence (FVG, OB, S/R, Round Number, Liquidity Sweep), and the trader's own bias if provided. " +
        "Return strict JSON matching the schema with EXACTLY 4 specialized agents:\n" +
        "1) MTF ট্রেন্ড ও কোয়ালিটি এজেন্ট\n" +
        "2) SMC ও জোন কনফ্লুয়েন্স এজেন্ট\n" +
        "3) MACD ও ডাইভারজেন্স এজেন্ট\n" +
        "4) রিস্ক গার্ড চিফ এজেন্ট\n" +
        "Never promise guaranteed profits. If signals conflict, candles are choppy, or zones fail, vote WAIT_HOLD. " +
        "Write all Bengali fields in crisp, natural Bengali (keep BUY, SELL, MACD, FVG, OB, SL, TP, OTC, M1, M5 in English)."

class GeminiMarketVerifier {

    private val agentSchema = Schema.obj(
        properties = mapOf(
            "agentNumber" to Schema.integer(description = "1 to 4"),
            "nameBn" to Schema.string(description = "Short Bengali agent title"),
            "roleBn" to Schema.string(description = "Short Bengali specialty role"),
            "stance" to Schema.enumeration(values = listOf("CALL_BUY", "PUT_SELL", "WAIT_HOLD")),
            "confidencePct" to Schema.integer(description = "35 to 95"),
            "reasonBn" to Schema.string(description = "One sharp Bengali sentence explaining the agent's vote"),
        ),
    )

    private val schema = Schema.obj(
        properties = mapOf(
            "stance" to Schema.enumeration(
                values = listOf("CALL_BUY", "PUT_SELL", "WAIT_HOLD"),
                description = "Final 4-Agent council consensus direction",
            ),
            "confidencePct" to Schema.integer(
                description = "Council confidence score from 35 to 95",
            ),
            "riskLevel" to Schema.enumeration(
                values = listOf("LOW", "MEDIUM", "HIGH"),
                description = "Trade risk rating",
            ),
            "councilAgreementBn" to Schema.string(
                description = "Short label like '৪/৪ এজেন্ট একমত (BUY)' or 'সতর্কতা: মতভেদ'",
            ),
            "summaryBn" to Schema.string(
                description = "2 crisp Bengali sentences summarizing the council verdict",
            ),
            "entryAdviceBn" to Schema.string(
                description = "1 crisp Bengali sentence about 1m/5s entry timing and 1%-5% risk",
            ),
            "supportResistanceBn" to Schema.string(
                description = "Short Bengali note about key S/R, FVG, OB, and Round Number zones",
            ),
            "webContextNoteBn" to Schema.string(
                description = "Short Bengali note about multi-source feed/OTC proxy caution",
            ),
            "agents" to Schema.array(
                items = agentSchema,
                description = "Exactly 4 specialized agent opinions",
            ),
        ),
    )

    private val sysContent = content { text(COUNCIL_SYSTEM_PROMPT) }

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
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runWithFallback(prompt: String): Pair<String, String> {
        try {
            val text = withTimeout(PRIMARY_TIMEOUT_MS) { streamText(primaryModel, prompt) }
            return text to "gemini-4-hydrogen"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; trying fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
            Log.w(TAG, "Primary Gemini hit transient error; trying fallback", e)
        }
        val text = withTimeout(FALLBACK_TIMEOUT_MS) { streamText(fallbackModel, prompt) }
        return text to "gemini-3.5-flash-lite"
    }

    private suspend fun streamText(model: GenerativeModel, prompt: String): String {
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) sb.append(delta)
        }
        return sb.toString()
    }

    suspend fun verifyMarket(
        context: Context,
        broker: Broker,
        market: MarketPair,
        timeframe: TimeframeOption,
        userBias: UserBias,
        currentPrice: Double,
        changePct: Double,
        dataSourceLabel: String,
        usedSearchFallback: Boolean,
        technicals: TechnicalSummary,
        playbook: ProPlaybookReport,
        votes: List<StrategyVoteItem>,
        localDirection: SignalDirection,
        localBuyCount: Int,
        localSellCount: Int,
        localNeutralCount: Int,
        localAccuracyPct: Int,
    ): GeminiVerification {
        if (FirebaseApp.getApps(context).isEmpty()) {
            return GeminiVerification(
                ok = false,
                errorMessage = "লোকাল প্রো ইঞ্জিন সক্রিয়: ৩০টি স্ট্র্যাটেজি ও 1m/5m প্লেবুক দিয়ে বিশ্লেষণ দেখানো হচ্ছে। (এই APK বিল্ডে Firebase AI কনফিগ যুক্ত নেই)",
            )
        }
        val topVotes = JSONArray()
        votes.sortedByDescending { it.confidence }.take(12).forEach { v ->
            topVotes.put(
                JSONObject().apply {
                    put("strategy", v.name)
                    put("dir", v.direction.name)
                    put("conf", (v.confidence * 100).toInt())
                },
            )
        }
        val zonesArr = JSONArray()
        playbook.zones.forEach { z ->
            zonesArr.put(
                JSONObject().apply {
                    put("zone", z.code)
                    put("passed", z.passed)
                    put("detail", z.detailBn)
                },
            )
        }

        val payload = JSONObject().apply {
            put("broker", broker.displayName)
            put("market", market.symbol)
            put("is_otc", market.isOtc)
            put("timeframe", "${timeframe.code} (${timeframe.minutes}m)")
            put("trader_own_bias", userBias.name)
            put("price", currentPrice.formatPrice(market.decimals))
            put("change_pct", "%.3f".format(changePct))
            put("data_source", dataSourceLabel)
            put("broker_direct_api_unavailable", usedSearchFallback)
            put(
                "strategies_30_summary",
                JSONObject().apply {
                    put("buy", localBuyCount)
                    put("sell", localSellCount)
                    put("neutral", localNeutralCount)
                    put("direction", localDirection.name)
                    put("local_accuracy_pct", localAccuracyPct)
                },
            )
            put(
                "pro_playbook_1m_5m",
                JSONObject().apply {
                    put("market_clean", playbook.marketClean)
                    put("cleanliness_note", playbook.cleanlinessNoteBn)
                    put("trend_1m", playbook.trend1m.name)
                    put("trend_5m", playbook.trend5m.name)
                    put("trends_aligned", playbook.trendsAligned)
                    put("macd_state", playbook.macdStateBn)
                    put("macd_divergence", playbook.macdDivergenceBn)
                    put("zigzag_pos_pct", playbook.zigzagPosPct)
                    put("zigzag_zone", playbook.zigzagZoneBn)
                    put("matched_zones_of_5", playbook.matchedZonesCount)
                    put("confirmation_passed", playbook.confirmationPassed)
                    put("zones", zonesArr)
                },
            )
            put(
                "indicators",
                JSONObject().apply {
                    put("rsi14", "%.1f".format(technicals.rsi14))
                    put("adx14", "%.1f".format(technicals.adx14))
                    put("stoch_k", "%.1f".format(technicals.stochK))
                    put("support", technicals.supportLevel.formatPrice(market.decimals))
                    put("resistance", technicals.resistanceLevel.formatPrice(market.decimals))
                    put("regime", technicals.regimeBn)
                },
            )
            put("top_votes", topVotes)
        }.toString()

        val prompt = "Run the 4-Agent Trading Council on this multi-timeframe snapshot and cross-check trader_own_bias if provided:\n$payload"

        return try {
            val (rawJson, modelUsed) = runWithFallback(prompt)
            if (rawJson.isBlank()) {
                return GeminiVerification(
                    ok = false,
                    errorMessage = "Gemini 4-এজেন্ট কাউন্সিল খালি রেসপন্স দিয়েছে।",
                    modelUsed = modelUsed,
                )
            }
            val obj = JSONObject(rawJson)
            val stance = parseDir(obj.optString("stance", "WAIT_HOLD"))
            val agentsArr = obj.optJSONArray("agents")
            val agents = mutableListOf<AgentVerdict>()
            if (agentsArr != null) {
                for (i in 0 until agentsArr.length()) {
                    val a = agentsArr.getJSONObject(i)
                    agents.add(
                        AgentVerdict(
                            agentNumber = a.optInt("agentNumber", i + 1),
                            nameBn = a.optString("nameBn", "এজেন্ট ${i + 1}"),
                            roleBn = a.optString("roleBn", "বিশ্লেষক"),
                            stance = parseDir(a.optString("stance", "WAIT_HOLD")),
                            confidencePct = a.optInt("confidencePct", localAccuracyPct).coerceIn(30, 96),
                            reasonBn = a.optString("reasonBn", ""),
                        ),
                    )
                }
            }

            GeminiVerification(
                ok = true,
                stance = stance,
                confidencePct = obj.optInt("confidencePct", localAccuracyPct).coerceIn(30, 96),
                riskLevel = obj.optString("riskLevel", "MEDIUM").uppercase(),
                summaryBn = obj.optString("summaryBn", "৪-এজেন্ট বিশ্লেষণ সম্পন্ন হয়েছে।"),
                entryAdviceBn = obj.optString("entryAdviceBn", "5s কনফার্মেশন পেলে 1m এন্ট্রি নিন।"),
                supportResistanceBn = obj.optString("supportResistanceBn", ""),
                webContextNoteBn = obj.optString("webContextNoteBn", ""),
                modelUsed = modelUsed,
                agents = agents,
                councilAgreementBn = obj.optString("councilAgreementBn", ""),
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini 4-agent council timed out", e)
            GeminiVerification(
                ok = false,
                errorMessage = "Gemini 4-এজেন্ট সংযোগ টাইমআউট হয়েছে — শুধু ৩০ স্ট্র্যাটেজি ও 1m/5m প্লেবুক দেখানো হচ্ছে।",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini 4-agent council failed", e)
            GeminiVerification(
                ok = false,
                errorMessage = e.localizedMessage?.take(140)
                    ?: "Gemini AI যাচাই ব্যর্থ হয়েছে — লোকাল ইঞ্জিন সক্রিয় রয়েছে।",
            )
        }
    }

    private fun parseDir(raw: String): SignalDirection = when (raw.trim().uppercase()) {
        "CALL_BUY", "BUY", "UP" -> SignalDirection.CALL_BUY
        "PUT_SELL", "SELL", "DOWN" -> SignalDirection.PUT_SELL
        else -> SignalDirection.WAIT_HOLD
    }
}
