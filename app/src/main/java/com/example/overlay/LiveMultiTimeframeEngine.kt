package com.example.overlay

import com.example.adapters.VisualCandleScanResult
import com.example.core.SignalDirection
import kotlin.math.abs

/**
 * Timeframe slots observed by the continuous live full-display scanner
 * as the trader switches between 1H, 5M, 1M, and 5S charts inside their broker app.
 */
enum class LiveTimeframeSlot(
    val code: String,
    val labelBn: String,
    val weight: Float,
    val maxAgeMs: Long,
) {
    H1("1H", "১ ঘণ্টা (ম্যাক্রো ট্রেন্ড)", 0.30f, 30 * 60_000L),
    M5("5M", "৫ মিনিট (স্ট্রাকচার/S&R)", 0.30f, 10 * 60_000L),
    M1("1M", "১ মিনিট (এন্ট্রি সেটআপ)", 0.25f, 3 * 60_000L),
    S5("5S", "৫ সেকেন্ড (মাইক্রো মোমেন্টাম)", 0.15f, 90_000L),
    ;

    companion object {
        fun fromOcrCode(raw: String): LiveTimeframeSlot? = when (raw.trim().uppercase()) {
            "H1", "1H" -> H1
            "M5", "5M", "M15", "15M", "M30", "30M" -> M5
            "M1", "1M", "M2", "2M", "M3", "3M" -> M1
            "S5", "5S", "S10", "10S", "S15", "15S", "S30", "30S" -> S5
            else -> null
        }
    }
}

data class TimeframeScanEntry(
    val slot: LiveTimeframeSlot,
    val direction: SignalDirection,
    val confidencePct: Int,
    val trendLabelBn: String,
    val patternBn: String,
    val wickSummaryBn: String,
    val zonePositionPct: Int,
    val chopRatioPct: Int,
    val capturedAtMs: Long,
) {
    fun isFresh(nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - capturedAtMs) <= slot.maxAgeMs
}

data class LiveScanSnapshot(
    val isRunning: Boolean = false,
    val isAutoLive: Boolean = false,
    val isScanning: Boolean = false,
    val isGeminiRunning: Boolean = false,
    val activeSlot: LiveTimeframeSlot = LiveTimeframeSlot.M1,
    val pairSymbol: String = "",
    val entryPriceText: String = "",
    val entryPriceValue: Double = 0.0,
    val payoutPct: Int? = null,
    val direction: SignalDirection = SignalDirection.WAIT_HOLD,
    val next1mLabelBn: String = "অপেক্ষা করুন (WAIT)",
    val winRatePct: Int = 0,
    val marketConditionBn: String = "লাইভ স্ক্যানার চালু করে যেকোনো চার্টে যান",
    val marketIntentBn: String = "1H → 5M → 5S চার্ট দেখালে উচ্চ এক্যুরেসির নেক্সট ১ মিনিট সিগন্যাল তৈরি হবে।",
    val reasonBn: String = "",
    val riskWarningBn: String? = null,
    val engineBadgeBn: String = "Multi-TF + 30 Strat",
    val slots: Map<LiveTimeframeSlot, TimeframeScanEntry> = emptyMap(),
    val quantSummaryBn: String = "",
    val updatedAtMs: Long = 0L,
    val decimals: Int = 5,
    val stabilityLabel: String = "",
    val geminiAligned: Boolean = false,
    // v4.0 Human-Like Pro Trading Brain fields
    val pushState: CandlePushState = CandlePushState.NEUTRAL_FLOW,
    val pushLabelBn: String = "",
    val pushDetailBn: String = "",
    val keyLevelsBn: String = "",
    val buyerZoneNoteBn: String = "",
    val sellerZoneNoteBn: String = "",
    val roundNumberNoteBn: String = "",
    val proStrategiesBn: String = "",
    val matchedProCount: Int = 0,
    val devilsAdvocateBn: String = "",
    val devilsVetoed: Boolean = false,
    val timerSeconds: Int? = null,
    val timerUrgency: TimerUrgency = TimerUrgency.UNKNOWN,
    val timerLabelBn: String = "",
    val pairCoachNoteBn: String = "",
    val pairCoachRisky: Boolean = false,
    val alertsEnabled: Boolean = true,
    // v5.0 Live AR Chart Zone Lines + SMC Structure + Discipline Guard
    val zonesOverlayVisible: Boolean = true,
    val smcStructureCode: String = "",
    val smcStructureDetailBn: String = "",
    val confidenceBreakdownBn: String = "",
    val disciplineAlertBn: String = "",
)

data class LiveFusionResult(
    val direction: SignalDirection,
    val winRatePct: Int,
    val next1mLabelBn: String,
    val marketConditionBn: String,
    val marketIntentBn: String,
    val summaryReasonBn: String,
    val contextForGemini: String,
    val freshCount: Int,
)

/**
 * Fuses observed H1, M5, M1, and S5 chart structures into a single
 * high-discipline Next 1-Minute forecast with transparent Bengali reasoning.
 */
object LiveMultiTimeframeEngine {

    fun fuse(
        slots: Map<LiveTimeframeSlot, TimeframeScanEntry>,
        activeScan: VisualCandleScanResult,
        smoothedActiveDir: SignalDirection,
        payoutBlocked: Boolean,
        payoutPct: Int?,
        newsBlocked: Boolean,
        newsWarningBn: String?,
        quantDir: SignalDirection? = null,
        quantConfPct: Int? = null,
        quantSummary: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): LiveFusionResult {
        val freshEntries = LiveTimeframeSlot.entries.mapNotNull { slot ->
            slots[slot]?.takeIf { it.isFresh(nowMs) }
        }

        var weightedScore = 0f
        var totalWeight = 0f

        for (entry in freshEntries) {
            val dirNum = when (entry.direction) {
                SignalDirection.CALL_BUY -> 1f
                SignalDirection.PUT_SELL -> -1f
                SignalDirection.WAIT_HOLD -> 0f
            }
            val strength = (entry.confidencePct / 100f).coerceIn(0.45f, 0.95f)
            weightedScore += dirNum * entry.slot.weight * strength
            totalWeight += entry.slot.weight
        }

        // Fold in active smoothed frame slightly if no slot captured yet
        if (freshEntries.isEmpty()) {
            val dirNum = when (smoothedActiveDir) {
                SignalDirection.CALL_BUY -> 1f
                SignalDirection.PUT_SELL -> -1f
                SignalDirection.WAIT_HOLD -> 0f
            }
            weightedScore = dirNum * 0.6f
            totalWeight = 1f
        }

        // Fold in 30-strategy quant engine if the live pair matched a real market feed
        if (quantDir != null && quantDir != SignalDirection.WAIT_HOLD) {
            val qNum = if (quantDir == SignalDirection.CALL_BUY) 1f else -1f
            val qWeight = 0.28f
            weightedScore += qNum * qWeight * ((quantConfPct ?: 65) / 100f)
            totalWeight += qWeight
        }

        val normalized = if (totalWeight > 0f) weightedScore / totalWeight else 0f

        val h1 = slots[LiveTimeframeSlot.H1]?.takeIf { it.isFresh(nowMs) }
        val m5 = slots[LiveTimeframeSlot.M5]?.takeIf { it.isFresh(nowMs) }
        val m1 = slots[LiveTimeframeSlot.M1]?.takeIf { it.isFresh(nowMs) }
        val s5 = slots[LiveTimeframeSlot.S5]?.takeIf { it.isFresh(nowMs) }

        val macroDir = when {
            h1 != null && m5 != null && h1.direction == m5.direction && h1.direction != SignalDirection.WAIT_HOLD -> h1.direction
            h1 != null && h1.direction != SignalDirection.WAIT_HOLD -> h1.direction
            m5 != null && m5.direction != SignalDirection.WAIT_HOLD -> m5.direction
            else -> null
        }

        val microConflict = macroDir != null && s5 != null &&
            s5.direction != SignalDirection.WAIT_HOLD && s5.direction != macroDir

        val h1m5Conflict = h1 != null && m5 != null &&
            h1.direction != SignalDirection.WAIT_HOLD &&
            m5.direction != SignalDirection.WAIT_HOLD &&
            h1.direction != m5.direction

        val rawDir = when {
            h1m5Conflict -> SignalDirection.WAIT_HOLD
            normalized >= 0.24f -> SignalDirection.CALL_BUY
            normalized <= -0.24f -> SignalDirection.PUT_SELL
            abs(normalized) < 0.18f -> SignalDirection.WAIT_HOLD
            else -> smoothedActiveDir
        }

        val finalDir = when {
            payoutBlocked || newsBlocked -> SignalDirection.WAIT_HOLD
            else -> rawDir
        }

        val alignedSlots = freshEntries.count { it.direction == finalDir && finalDir != SignalDirection.WAIT_HOLD }
        val baseWinRate = when (finalDir) {
            SignalDirection.CALL_BUY, SignalDirection.PUT_SELL -> {
                var score = 56 + (abs(normalized) * 26f).toInt()
                score += (alignedSlots - 1).coerceAtLeast(0) * 4
                if (quantDir == finalDir) score += 5
                if (microConflict) score -= 5
                if (activeScan.chopRatioPct < 45) score += 3
                if (activeScan.dojiCount >= 2) score -= 4
                score.coerceIn(55, 89)
            }
            SignalDirection.WAIT_HOLD -> (38 + (100 - activeScan.chopRatioPct) / 10).coerceIn(36, 52)
        }

        val next1mLabel = when (finalDir) {
            SignalDirection.CALL_BUY -> "নেক্সট ১ মিনিট: UP (BUY) ▲"
            SignalDirection.PUT_SELL -> "নেক্সট ১ মিনিট: DOWN (SELL) ▼"
            SignalDirection.WAIT_HOLD -> "নেক্সট ১ মিনিট: WAIT / NO TRADE"
        }

        val marketCondition = when {
            payoutBlocked -> "পেআউট কম ($payoutPct%) — এন্ট্রি নিরাপদ নয়"
            newsBlocked -> newsWarningBn ?: "নিউজ ঝুঁকিপূর্ণ সময়"
            h1m5Conflict -> "1H ও 5M বিপরীতমুখী (কনফিউশন জোন)"
            activeScan.chopRatioPct >= 68 -> "মার্কেট চপি / সাইডওয়েজ (বারবার রঙ বদলাচ্ছে)"
            activeScan.dojiCount >= 3 -> "অতিরিক্ত Doji ক্যান্ডেল — সিদ্ধান্তহীন মার্কেট"
            finalDir == SignalDirection.CALL_BUY && alignedSlots >= 2 -> "শক্তিশালী Uptrend (${alignedSlots}টি TF বুলিশ)"
            finalDir == SignalDirection.PUT_SELL && alignedSlots >= 2 -> "শক্তিশালী Downtrend (${alignedSlots}টি TF বিয়ারিশ)"
            else -> activeScan.trendLabelBn
        }

        val marketIntent = when {
            payoutBlocked -> "ব্রোকার ৮০%-এর কম পেআউট দিচ্ছে — পেয়ার পরিবর্তন করে অন্য মার্কেটে যান।"
            newsBlocked -> "হঠাৎ স্পাইকের সম্ভাবনা বেশি — নিউজ শেষ হওয়া পর্যন্ত অপেক্ষা করুন।"
            h1m5Conflict -> "বড় ট্রেন্ড (1H) ও ৫ মিনিট স্ট্রাকচার একমত নয় — ব্রেকআউট নিশ্চিত না হওয়া পর্যন্ত এন্ট্রি নেবেন না।"
            microConflict -> "মার্কেট ৫ সেকেন্ডে ছোট পুলব্যাক নিচ্ছে, কিন্তু বড় স্ট্রাকচার এখনো ${macroDir!!.labelEn} দিকেই। পুলব্যাক শেষে ক্যান্ডেল ক্লোজ দেখুন।"
            finalDir == SignalDirection.CALL_BUY -> {
                if (activeScan.zonePositionPct >= 82) {
                    "মার্কেট উপরের রেজিস্ট্যান্স টেস্ট করছে — ব্রেকআউট ক্লোজ নিশ্চিত করে BUY নিন।"
                } else {
                    "বায়ারদের চাপ বাড়ছে; মার্কেট উপরের জোনের দিকে যেতে চাইছে — বর্তমান প্রাইস থেকে ১ মিনিট BUY সেটআপ।"
                }
            }
            finalDir == SignalDirection.PUT_SELL -> {
                if (activeScan.zonePositionPct <= 18) {
                    "মার্কেট নিচের সাপোর্ট টেস্ট করছে — ব্রেকডাউন ক্লোজ নিশ্চিত করে SELL নিন।"
                } else {
                    "সেলারদের চাপ বাড়ছে; মার্কেট নিচের জোনের দিকে নামতে চাইছে — বর্তমান প্রাইস থেকে ১ মিনিট SELL সেটআপ।"
                }
            }
            else -> "মার্কেট এখনো পরিষ্কার দিক ঠিক করেনি — 1H, 5M ও 5S চার্ট একে একে দেখিয়ে পুনরায় যাচাই করুন।"
        }

        val reasonText = buildString {
            if (freshEntries.isNotEmpty()) {
                append(
                    freshEntries.joinToString(" · ") { e ->
                        val arrow = when (e.direction) {
                            SignalDirection.CALL_BUY -> "▲"
                            SignalDirection.PUT_SELL -> "▼"
                            SignalDirection.WAIT_HOLD -> "—"
                        }
                        "${e.slot.code}:$arrow"
                    },
                )
            }
            if (quantSummary.isNotBlank()) {
                if (isNotEmpty()) append(" | ")
                append(quantSummary)
            }
            val topHint = activeScan.matchedReasonsBn.firstOrNull() ?: activeScan.riskReasonsBn.firstOrNull()
            if (!topHint.isNullOrBlank()) {
                if (isNotEmpty()) append("\n")
                append(topHint)
            }
        }.ifBlank { activeScan.wickSummaryBn }

        val contextForGemini = buildString {
            appendLine("Observed multi-timeframe chart structure:")
            LiveTimeframeSlot.entries.forEach { slot ->
                val e = slots[slot]?.takeIf { it.isFresh(nowMs) }
                if (e != null) {
                    appendLine("- ${slot.code}: ${e.direction.name} (${e.confidencePct}%), trend='${e.trendLabelBn}', pattern='${e.patternBn}', zone=${e.zonePositionPct}%, chop=${e.chopRatioPct}%, wicks='${e.wickSummaryBn}'")
                } else {
                    appendLine("- ${slot.code}: not scanned yet")
                }
            }
            if (quantSummary.isNotBlank()) appendLine("30-strategy local feed: $quantSummary")
            appendLine("Local fused market condition: $marketCondition")
            appendLine("Local fused next 1m verdict: $next1mLabel ($baseWinRate%)")
            appendLine("Explain clearly in Bengali: exact entry price, market condition, what the market wants next, and next 1-minute UP/DOWN accuracy.")
        }

        return LiveFusionResult(
            direction = finalDir,
            winRatePct = baseWinRate,
            next1mLabelBn = next1mLabel,
            marketConditionBn = marketCondition,
            marketIntentBn = marketIntent,
            summaryReasonBn = reasonText,
            contextForGemini = contextForGemini,
            freshCount = freshEntries.size,
        )
    }
}
