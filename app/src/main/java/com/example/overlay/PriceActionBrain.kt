package com.example.overlay

import com.example.adapters.VisualCandleScanResult
import com.example.core.MarketAnalysisReport
import com.example.core.SignalDirection
import com.example.core.TrackedSignalRecord
import com.example.core.TradeStatus
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

enum class CandlePushState(val labelBn: String) {
    BUYER_PUSH_UP("Strong Buyer Push ↑"),
    SELLER_PUSH_DOWN("Strong Seller Push ↓"),
    EXHAUSTION_TRAP("Exhaustion / চাপ দুর্বল ⚠"),
    NEUTRAL_FLOW("স্বাভাবিক গতি (Neutral)"),
}

data class FormingPushResult(
    val state: CandlePushState,
    val detailBn: String,
    val deltaPriceText: String = "",
    val scoreAdj: Float = 0f,
)

enum class TimerUrgency(val badgeBn: String) {
    ENTER_NOW("এখনই এন্ট্রি!"),
    PREPARE("তৈরি হোন"),
    MID_CANDLE("অপেক্ষা করুন"),
    LATE_ENTRY("দেরি হয়েছে"),
    UNKNOWN(""),
}

data class SniperTimerResult(
    val seconds: Int?,
    val urgency: TimerUrgency,
    val labelBn: String,
)

data class ZoneTouchRecord(
    val levelPct: Int,        // 0 = bottom of chart, 100 = top of chart
    val priceAnchor: Double,  // OCR price near this rejection (0.0 if unknown)
    val buyerTouches: Int,
    val sellerTouches: Int,
    val lastTouchMs: Long,
)

data class KeyLevelAnalysis(
    val summaryBn: String,
    val buyerZoneNoteBn: String,
    val sellerZoneNoteBn: String,
    val roundNumberNoteBn: String,
    val nearStrongSellerWall: Boolean,
    val nearStrongBuyerWall: Boolean,
    val nearRoundNumber: Boolean,
    val nearestSellerTouches: Int,
    val nearestBuyerTouches: Int,
    val activeZones: List<ZoneTouchRecord> = emptyList(),
)

data class MarketStructureResult(
    val codeLabel: String,   // e.g. "HH/HL ↑ BOS", "LH/LL ↓ CHoCH"
    val detailBn: String,
    val bias: SignalDirection,
)

data class ProOneMinEval(
    val matchedStrategiesBn: List<String>,
    val matchedCount: Int,
    val totalCount: Int = 7,
    val suggestedDirection: SignalDirection,
    val netScore: Int,
    val summaryBn: String,
)

data class DevilsAdvocateResult(
    val vetoToWait: Boolean,
    val riskLevel: String, // LOW, MEDIUM, HIGH
    val questionAnswerBn: String,
    val blockersBn: List<String>,
)

data class PairCoachInsight(
    val noteBn: String,
    val winRatePct: Int?,
    val totalSettled: Int,
    val isRiskyPair: Boolean,
)

/**
 * 1) Watches sequential ticks of the forming candle (0s -> 20s -> 40s -> 55s)
 * to measure REAL buyer push vs seller push & exhaustion traps.
 */
class FormingCandlePushTracker {

    private data class TickSample(
        val tsMs: Long,
        val price: Double,
        val zonePct: Int,
        val greenPct: Int,
        val lowerRej: Int,
        val upperRej: Int,
        val dojis: Int,
    )

    private val samples = ArrayDeque<TickSample>()

    fun recordAndEvaluate(
        price: Double,
        scan: VisualCandleScanResult,
        nowMs: Long = System.currentTimeMillis(),
    ): FormingPushResult {
        if (!scan.hasValidChart) {
            return FormingPushResult(CandlePushState.NEUTRAL_FLOW, "স্পষ্ট ক্যান্ডেল ডেটা সংগ্রহ হচ্ছে…")
        }
        samples.addLast(
            TickSample(
                tsMs = nowMs,
                price = price,
                zonePct = scan.zonePositionPct,
                greenPct = scan.greenRatioPct,
                lowerRej = scan.lowerWickRejectionCount,
                upperRej = scan.upperWickRejectionCount,
                dojis = scan.dojiCount,
            ),
        )
        while (samples.size > 5) samples.removeFirst()
        while (samples.isNotEmpty() && nowMs - samples.first().tsMs > 65_000L) {
            samples.removeFirst()
        }

        if (samples.size < 2) {
            return FormingPushResult(CandlePushState.NEUTRAL_FLOW, "পরবর্তী ফ্রেমের সাথে পুশ তুলনা চলছে…")
        }

        val oldest = samples.first()
        val newest = samples.last()
        val zoneDelta = newest.zonePct - oldest.zonePct
        val greenDelta = newest.greenPct - oldest.greenPct
        val lowerRejGain = newest.lowerRej - oldest.lowerRej
        val upperRejGain = newest.upperRej - oldest.upperRej
        val priceKnown = oldest.price > 0.0 && newest.price > 0.0
        val priceDelta = if (priceKnown) newest.price - oldest.price else 0.0
        val priceDeltaLabel = if (priceKnown && abs(priceDelta) > 0.0) {
            val sign = if (priceDelta > 0) "+" else ""
            "$sign${"%.5f".format(priceDelta).trimEnd('0').trimEnd('.')}"
        } else ""

        return when {
            (newest.dojis >= 2 && abs(zoneDelta) <= 4 && (lowerRejGain > 0 && upperRejGain > 0)) -> {
                FormingPushResult(
                    state = CandlePushState.EXHAUSTION_TRAP,
                    detailBn = "ক্যান্ডেলটি একই জায়গায় আটকে দুই পাশে উইক বানাচ্ছে — শক্তির শেষ, রিভার্সাল বা ফেকআউট ঝুঁকি!",
                    deltaPriceText = priceDeltaLabel,
                    scoreAdj = 0f,
                )
            }
            zoneDelta >= 6 || greenDelta >= 5 || lowerRejGain >= 1 || (priceKnown && priceDelta > 0 && greenDelta >= 2) -> {
                FormingPushResult(
                    state = CandlePushState.BUYER_PUSH_UP,
                    detailBn = "শেষ কয়েক সেকেন্ডে নিচে থেকে Strong Buyer প্রাইস উপরে ধাক্কা দিচ্ছে (জোন +$zoneDelta%, সবুজ চাপ ${if (greenDelta >= 0) "+" else ""}$greenDelta%)।",
                    deltaPriceText = priceDeltaLabel,
                    scoreAdj = +0.18f,
                )
            }
            zoneDelta <= -6 || greenDelta <= -5 || upperRejGain >= 1 || (priceKnown && priceDelta < 0 && greenDelta <= -2) -> {
                FormingPushResult(
                    state = CandlePushState.SELLER_PUSH_DOWN,
                    detailBn = "শেষ কয়েক সেকেন্ডে উপর থেকে Strong Seller প্রাইস নিচে নামিয়ে দিচ্ছে (জোন $zoneDelta%, লাল চাপ বাড়ছে)।",
                    deltaPriceText = priceDeltaLabel,
                    scoreAdj = -0.18f,
                )
            }
            else -> {
                FormingPushResult(
                    state = CandlePushState.NEUTRAL_FLOW,
                    detailBn = "বর্তমান ক্যান্ডেলে বড় কোনো হঠাৎ পুশ দেখা যায়নি — ক্যান্ডেল ক্লোজ পর্যবেক্ষণ চলছে।",
                    deltaPriceText = priceDeltaLabel,
                    scoreAdj = 0f,
                )
            }
        }
    }

    fun reset() {
        samples.clear()
    }
}

/**
 * 2) Per-pair session memory of exact Demand (Strong Buyer) & Supply (Strong Seller)
 * zones plus Psychological Round Number (.000 / .500 / .250 / .750) proximity.
 */
class KeyLevelZoneMemory {

    private val zonesByPair = mutableMapOf<String, MutableList<ZoneTouchRecord>>()

    fun observeAndAnalyze(
        pairKey: String,
        price: Double,
        decimals: Int,
        scan: VisualCandleScanResult,
        nowMs: Long = System.currentTimeMillis(),
    ): KeyLevelAnalysis {
        val key = pairKey.ifBlank { "LIVE" }.uppercase()
        val list = zonesByPair.getOrPut(key) { mutableListOf() }

        // Prune stale levels older than 25 minutes
        list.removeAll { nowMs - it.lastTouchMs > 25 * 60_000L }

        if (scan.hasValidChart) {
            if (scan.lowerWickRejectionCount >= 1 || scan.zonePositionPct <= 22) {
                registerTouch(list, levelPct = scan.zonePositionPct.coerceIn(5, 95), price = price, isBuyer = true, nowMs = nowMs)
            }
            if (scan.upperWickRejectionCount >= 1 || scan.zonePositionPct >= 78) {
                registerTouch(list, levelPct = scan.zonePositionPct.coerceIn(5, 95), price = price, isBuyer = false, nowMs = nowMs)
            }
        }

        // Round Number check (.000 / .500 / .250 / .750 based on instrument decimals)
        val (nearRound, roundNote) = evaluateRoundNumber(price, decimals)

        val nearestSeller = list
            .filter { it.sellerTouches >= 2 && it.levelPct >= scan.zonePositionPct - 4 && it.levelPct <= scan.zonePositionPct + 14 }
            .maxByOrNull { it.sellerTouches }

        val nearestBuyer = list
            .filter { it.buyerTouches >= 2 && it.levelPct <= scan.zonePositionPct + 4 && it.levelPct >= scan.zonePositionPct - 14 }
            .maxByOrNull { it.buyerTouches }

        val bestBuyerZone = list.maxByOrNull { it.buyerTouches }?.takeIf { it.buyerTouches >= 1 }
        val bestSellerZone = list.maxByOrNull { it.sellerTouches }?.takeIf { it.sellerTouches >= 1 }

        val buyerNote = if (bestBuyerZone != null) {
            val pTxt = if (bestBuyerZone.priceAnchor > 0.0) " (${formatClean(bestBuyerZone.priceAnchor, decimals)})" else " (জোন ${bestBuyerZone.levelPct}%)"
            "Strong Buyer${pTxt}: ${bestBuyerZone.buyerTouches}বার রিজেকশন"
        } else {
            "Buyer জোন পর্যবেক্ষণ চলছে"
        }

        val sellerNote = if (bestSellerZone != null) {
            val pTxt = if (bestSellerZone.priceAnchor > 0.0) " (${formatClean(bestSellerZone.priceAnchor, decimals)})" else " (জোন ${bestSellerZone.levelPct}%)"
            "Strong Seller${pTxt}: ${bestSellerZone.sellerTouches}বার রিজেকশন"
        } else {
            "Seller জোন পর্যবেক্ষণ চলছে"
        }

        val nearSellerWall = (nearestSeller != null && nearestSeller.sellerTouches >= 2) ||
            (scan.zonePositionPct >= 86 && scan.upperWickRejectionCount >= 1)
        val nearBuyerWall = (nearestBuyer != null && nearestBuyer.buyerTouches >= 2) ||
            (scan.zonePositionPct <= 14 && scan.lowerWickRejectionCount >= 1)

        val summary = buildString {
            when {
                nearSellerWall -> append("⚠ মাথার কাছে Strong Seller জোন (${nearestSeller?.sellerTouches ?: 2}x রিজেকশন)")
                nearBuyerWall -> append("⚠ ঠিক নিচেই Strong Buyer জোন (${nearestBuyer?.buyerTouches ?: 2}x রিজেকশন)")
                else -> append("মুক্ত জোন — তাৎক্ষণিক শক্ত বাধা দূরে")
            }
            if (nearRound) append(" · $roundNote")
        }

        return KeyLevelAnalysis(
            summaryBn = summary,
            buyerZoneNoteBn = buyerNote,
            sellerZoneNoteBn = sellerNote,
            roundNumberNoteBn = roundNote,
            nearStrongSellerWall = nearSellerWall,
            nearStrongBuyerWall = nearBuyerWall,
            nearRoundNumber = nearRound,
            nearestSellerTouches = nearestSeller?.sellerTouches ?: 0,
            nearestBuyerTouches = nearestBuyer?.buyerTouches ?: 0,
            activeZones = list.toList(),
        )
    }

    private fun registerTouch(
        list: MutableList<ZoneTouchRecord>,
        levelPct: Int,
        price: Double,
        isBuyer: Boolean,
        nowMs: Long,
    ) {
        val existingIdx = list.indexOfFirst { abs(it.levelPct - levelPct) <= 7 }
        if (existingIdx >= 0) {
            val old = list[existingIdx]
            // Avoid counting identical repeated frames inside 6 seconds as multiple distinct touches
            if (nowMs - old.lastTouchMs < 6_000L) return
            list[existingIdx] = old.copy(
                priceAnchor = if (price > 0.0) price else old.priceAnchor,
                buyerTouches = old.buyerTouches + if (isBuyer) 1 else 0,
                sellerTouches = old.sellerTouches + if (!isBuyer) 1 else 0,
                lastTouchMs = nowMs,
            )
        } else {
            if (list.size >= 16) list.removeAt(0)
            list.add(
                ZoneTouchRecord(
                    levelPct = levelPct,
                    priceAnchor = price,
                    buyerTouches = if (isBuyer) 1 else 0,
                    sellerTouches = if (!isBuyer) 1 else 0,
                    lastTouchMs = nowMs,
                ),
            )
        }
    }

    private fun evaluateRoundNumber(price: Double, decimals: Int): Pair<Boolean, String> {
        if (price <= 0.0) return false to "Round Number: প্রাইস পড়া হচ্ছে"
        // Standard institutional psychological grid (.000 / .500 / .250 / .750 scaled to decimals)
        val unit = when {
            decimals >= 5 -> 0.00250
            decimals == 4 -> 0.0050
            decimals == 3 -> 0.250
            decimals == 2 -> 5.0
            else -> 10.0
        }
        val nearest = ((price / unit).roundToLong()) * unit
        val dist = abs(price - nearest)
        val nearThreshold = unit * 0.14
        val fmtNearest = formatClean(nearest, decimals)
        return if (dist <= nearThreshold) {
            true to "Round Level $fmtNearest (খুব কাছে — রিজেকশন সম্ভাবনা!)"
        } else {
            false to "নিকটস্থ Round Level: $fmtNearest"
        }
    }

    private fun formatClean(v: Double, decimals: Int): String =
        "%.${decimals.coerceIn(2, 5)}f".format(v)
}

/**
 * 3) Evaluates the 7 highest-signal 1-Minute Price Action strategies transparently.
 */
object OneMinuteProStrategies {

    fun evaluate(
        scan: VisualCandleScanResult,
        push: FormingPushResult,
        zones: KeyLevelAnalysis,
        h1Dir: SignalDirection?,
        m5Dir: SignalDirection?,
        quant: MarketAnalysisReport?,
    ): ProOneMinEval {
        val hits = mutableListOf<String>()
        var buyScore = 0
        var sellScore = 0

        // 1. SNR Break & Retest / Clean Zone Structure
        if (scan.hasValidChart && scan.zonePositionPct in 24..76 && scan.chopRatioPct < 58) {
            if (scan.direction == SignalDirection.CALL_BUY && (m5Dir == SignalDirection.CALL_BUY || h1Dir == SignalDirection.CALL_BUY)) {
                buyScore += 2
                hits.add("SNR Flip / Trend Retest (BUY)")
            } else if (scan.direction == SignalDirection.PUT_SELL && (m5Dir == SignalDirection.PUT_SELL || h1Dir == SignalDirection.PUT_SELL)) {
                sellScore += 2
                hits.add("SNR Flip / Trend Retest (SELL)")
            }
        }

        // 2. Liquidity Sweep / Fakeout Reversal
        if (zones.nearStrongBuyerWall && push.state == CandlePushState.BUYER_PUSH_UP) {
            buyScore += 2
            hits.add("Liquidity Sweep → Buyer Reversal")
        } else if (zones.nearStrongSellerWall && push.state == CandlePushState.SELLER_PUSH_DOWN) {
            sellScore += 2
            hits.add("Liquidity Sweep → Seller Reversal")
        }

        // 3. Pin Bar / Hammer / Shooting Star at Key Level
        if (scan.lowerWickRejectionCount >= 1 && scan.zonePositionPct <= 35) {
            buyScore += 2
            hits.add("Hammer / Pin Bar at Support")
        } else if (scan.upperWickRejectionCount >= 1 && scan.zonePositionPct >= 65) {
            sellScore += 2
            hits.add("Shooting Star at Resistance")
        }

        // 4. Momentum Engulfing / Strong Body Push
        if (scan.recentGreenCount >= 5 && push.state == CandlePushState.BUYER_PUSH_UP) {
            buyScore += 1
            hits.add("Strong Bullish Engulfing Flow")
        } else if (scan.recentRedCount >= 5 && push.state == CandlePushState.SELLER_PUSH_DOWN) {
            sellScore += 1
            hits.add("Strong Bearish Engulfing Flow")
        }

        // 5. Round Number Bounce / Rejection
        if (zones.nearRoundNumber && scan.lowerWickRejectionCount >= 1) {
            buyScore += 1
            hits.add("Round Level Bullish Bounce")
        } else if (zones.nearRoundNumber && scan.upperWickRejectionCount >= 1) {
            sellScore += 1
            hits.add("Round Level Bearish Reject")
        }

        // 6. 3-Candle Impulse Continuity
        if (scan.greenRatioPct >= 60 && scan.chopRatioPct < 45 && push.state != CandlePushState.SELLER_PUSH_DOWN) {
            buyScore += 1
            hits.add("3-Candle Up Momentum")
        } else if (scan.redRatioPct >= 60 && scan.chopRatioPct < 45 && push.state != CandlePushState.BUYER_PUSH_UP) {
            sellScore += 1
            hits.add("3-Candle Down Momentum")
        }

        // 7. 30-Strategy Quantitative Alignment Bonus
        if (quant != null && quant.direction != SignalDirection.WAIT_HOLD && quant.accuracyPct >= 60) {
            if (quant.direction == SignalDirection.CALL_BUY) {
                buyScore += 2
                hits.add("৩০-স্ট্র্যাটেজি কনফ্লুয়েন্স (BUY ${quant.buyCount})")
            } else {
                sellScore += 2
                hits.add("৩০-স্ট্র্যাটেজি কনফ্লুয়েন্স (SELL ${quant.sellCount})")
            }
        }

        val dir = when {
            buyScore >= sellScore + 2 && buyScore >= 2 -> SignalDirection.CALL_BUY
            sellScore >= buyScore + 2 && sellScore >= 2 -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }

        val summary = if (hits.isEmpty()) {
            "৭টি ১M প্রো-স্ট্র্যাটেজির কোনোটিই এখনো স্পষ্টভাবে মেলেনি"
        } else {
            "${hits.size}/7 প্রো-লজিক মিলেছে: ${hits.take(3).joinToString(" · ")}"
        }

        return ProOneMinEval(
            matchedStrategiesBn = hits,
            matchedCount = hits.size,
            suggestedDirection = dir,
            netScore = buyScore - sellScore,
            summaryBn = summary,
        )
    }
}

/**
 * 4) Mandatory Devil's Advocate Self-Critique:
 * "If I enter this trade RIGHT NOW, why could I LOSE?"
 */
object DevilsAdvocateFilter {

    fun critique(
        proposedDir: SignalDirection,
        scan: VisualCandleScanResult,
        push: FormingPushResult,
        zones: KeyLevelAnalysis,
        payoutBlocked: Boolean,
        newsBlocked: Boolean,
        h1m5Conflict: Boolean,
    ): DevilsAdvocateResult {
        if (proposedDir == SignalDirection.WAIT_HOLD) {
            return DevilsAdvocateResult(
                vetoToWait = false,
                riskLevel = "HIGH",
                questionAnswerBn = "এখনো পরিষ্কার সেটআপ নেই — অপেক্ষা করাই সবচেয়ে নিরাপদ সিদ্ধান্ত।",
                blockersBn = emptyList(),
            )
        }

        val blockers = mutableListOf<String>()
        var severeCount = 0

        if (payoutBlocked) {
            blockers.add("পেআউট ৮০%-এর কম — লং-টার্ম রিস্ক/রিওয়ার্ড খারাপ")
            severeCount += 2
        }
        if (newsBlocked) {
            blockers.add("হাই-ইমপ্যাক্ট নিউজ উইন্ডো — হঠাৎ বিপরীত স্পাইকের ঝুঁকি")
            severeCount += 2
        }
        if (h1m5Conflict) {
            blockers.add("1H ও 5M বড় ট্রেন্ড বিপরীতমুখী — ভুয়া ব্রেকআউট হতে পারে")
            severeCount += 2
        }
        if (proposedDir == SignalDirection.CALL_BUY && zones.nearStrongSellerWall) {
            blockers.add("ঠিক উপরেই Strong Seller জোন (${zones.nearestSellerTouches}x রিজেকশন) — BUY আটকে যেতে পারে!")
            severeCount += 1
        }
        if (proposedDir == SignalDirection.PUT_SELL && zones.nearStrongBuyerWall) {
            blockers.add("ঠিক নিচেই Strong Buyer জোন (${zones.nearestBuyerTouches}x রিজেকশন) — SELL বাউন্স করতে পারে!")
            severeCount += 1
        }
        if (proposedDir == SignalDirection.CALL_BUY && push.state == CandlePushState.SELLER_PUSH_DOWN) {
            blockers.add("চলমান ক্যান্ডেলে সেলাররা জোরে নিচে পুশ করছে — উল্টো BUY ঝুঁকিপূর্ণ!")
            severeCount += 1
        }
        if (proposedDir == SignalDirection.PUT_SELL && push.state == CandlePushState.BUYER_PUSH_UP) {
            blockers.add("চলমান ক্যান্ডেলে বায়াররা জোরে উপরে পুশ করছে — উল্টো SELL ঝুঁকিপূর্ণ!")
            severeCount += 1
        }
        if (push.state == CandlePushState.EXHAUSTION_TRAP) {
            blockers.add("ক্যান্ডেলে Exhaustion / ডাবল উইক — শক্তির শেষ, হঠাৎ রিভার্সাল হতে পারে!")
            severeCount += 1
        }
        if (scan.chopRatioPct >= 70 || scan.dojiCount >= 3) {
            blockers.add("অতিরিক্ত Doji/চপি মার্কেট (${scan.chopRatioPct}%) — ফেকআউটে লসের ঝুঁকি বেশি!")
            severeCount += 1
        }
        if (zones.nearRoundNumber && blockers.size < 3) {
            blockers.add("প্রাইস ঠিক Round Number-এ আছে — রিটেস্ট/উইক স্পাইক থেকে সতর্ক থাকুন।")
        }

        val veto = severeCount >= 2
        val riskLevel = when {
            veto -> "HIGH"
            blockers.isNotEmpty() -> "MEDIUM"
            else -> "LOW"
        }

        val qa = when {
            veto -> "🚫 লস-ফিল্টার ব্লক করেছে: ${blockers.first()} — তাই NO TRADE নিরাপদ!"
            blockers.isNotEmpty() -> "⚠ সতর্কতা: ${blockers.first()}"
            else -> "✓ সেল্ফ-চেক পাস: সামনে বড় বিপরীত জোন বা ট্র্যাপ পাওয়া যায়নি।"
        }

        return DevilsAdvocateResult(
            vetoToWait = veto,
            riskLevel = riskLevel,
            questionAnswerBn = qa,
            blockersBn = blockers,
        )
    }
}

/**
 * 5) Sniper Candle-Close Timer Evaluator (00:02-00:00 = ENTER NOW, 00:04-00:12 = PREPARE)
 */
object SniperTimerEvaluator {

    fun evaluate(timerSec: Int?): SniperTimerResult {
        if (timerSec == null || timerSec !in 0..60) {
            return SniperTimerResult(
                seconds = null,
                urgency = TimerUrgency.UNKNOWN,
                labelBn = "টাইমার পড়া হচ্ছে…",
            )
        }
        return when {
            timerSec in 0..3 -> SniperTimerResult(
                seconds = timerSec,
                urgency = TimerUrgency.ENTER_NOW,
                labelBn = "এখনই এন্ট্রি! (:${"%02d".format(timerSec)})",
            )
            timerSec in 4..12 -> SniperTimerResult(
                seconds = timerSec,
                urgency = TimerUrgency.PREPARE,
                labelBn = "তৈরি হোন (:${"%02d".format(timerSec)})",
            )
            timerSec in 46..60 -> SniperTimerResult(
                seconds = timerSec,
                urgency = TimerUrgency.LATE_ENTRY,
                labelBn = "নতুন ক্যান্ডেল শুরু (:${"%02d".format(timerSec)}) — ক্লোজ দেখুন",
            )
            else -> SniperTimerResult(
                seconds = timerSec,
                urgency = TimerUrgency.MID_CANDLE,
                labelBn = "মাঝ-ক্যান্ডেল (:${"%02d".format(timerSec)}) — অপেক্ষা",
            )
        }
    }
}

/**
 * 6) Real Room History Learning Coach: tells you which pairs have worked best vs worst!
 */
object PairPerformanceCoach {

    fun evaluate(pairSymbol: String, history: List<TrackedSignalRecord>): PairCoachInsight {
        if (history.isEmpty() || pairSymbol.isBlank()) {
            return PairCoachInsight("হিস্ট্রি জমার সাথে পেয়ার-ভিত্তিক Win Rate কোচ চালু হবে।", null, 0, false)
        }
        val norm = pairSymbol.uppercase().replace(Regex("[^A-Z0-9]"), "")
        val matching = history.filter { rec ->
            val rn = rec.marketSymbol.uppercase().replace(Regex("[^A-Z0-9]"), "")
            rn == norm || (rn.length >= 6 && norm.length >= 6 && rn.replace("OTC", "") == norm.replace("OTC", ""))
        }
        val wins = matching.count { it.status == TradeStatus.WIN }
        val losses = matching.count { it.status == TradeStatus.LOSS }
        val settled = wins + losses
        if (settled < 2) {
            return PairCoachInsight("এই পেয়ারে পর্যাপ্ত হিস্ট্রি নেই ($settled টি ট্রেড)।", null, settled, false)
        }
        val wr = ((wins * 100f) / settled).toInt()
        val risky = wr < 50 && settled >= 3
        val note = when {
            wr >= 68 -> "পেয়ার কোচ: $pairSymbol-এ আপনার Win Rate $wr% ($wins/$settled) — চমৎকার রেকর্ড ✓"
            risky -> "⚠ পেয়ার কোচ সতর্কতা: $pairSymbol-এ Win Rate মাত্র $wr% ($wins/$settled) — রিস্ক কমান!"
            else -> "পেয়ার কোচ: $pairSymbol-এ Win Rate $wr% ($wins/$settled)।"
        }
        return PairCoachInsight(note, wr, settled, risky)
    }
}

/**
 * 7) Real SMC Market Structure Detector (HH/HL Uptrend, LH/LL Downtrend, BOS & CHoCH).
 */
class MarketStructureDetector {

    private val recentZones = ArrayDeque<Int>()
    private var prevBias: SignalDirection = SignalDirection.WAIT_HOLD

    fun update(scan: VisualCandleScanResult): MarketStructureResult {
        if (!scan.hasValidChart) {
            return MarketStructureResult("", "স্ট্রাকচার ডেটা অপেক্ষায়", SignalDirection.WAIT_HOLD)
        }
        recentZones.addLast(scan.zonePositionPct)
        while (recentZones.size > 6) recentZones.removeFirst()
        if (recentZones.size < 3) {
            return MarketStructureResult("SMC স্ক্যান…", "মার্কেট স্ট্রাকচার পড়া হচ্ছে", SignalDirection.WAIT_HOLD)
        }

        val half = recentZones.size / 2
        val firstHalf = recentZones.take(half)
        val secondHalf = recentZones.drop(half)
        val earlyHigh = firstHalf.maxOrNull() ?: 50
        val earlyLow = firstHalf.minOrNull() ?: 50
        val lateHigh = secondHalf.maxOrNull() ?: 50
        val lateLow = secondHalf.minOrNull() ?: 50

        return when {
            lateHigh >= earlyHigh + 5 && lateLow >= earlyLow + 3 -> {
                val isChoch = prevBias == SignalDirection.PUT_SELL
                prevBias = SignalDirection.CALL_BUY
                if (isChoch) {
                    MarketStructureResult("CHoCH ↑ Bullish", "আগের ডাউনট্রেন্ড ভেঙে উপরে স্ট্রাকচার শিফট (CHoCH ↑)!", SignalDirection.CALL_BUY)
                } else {
                    MarketStructureResult("HH/HL ↑ BOS", "Higher High + Higher Low তৈরি হচ্ছে (Bullish BOS ↑)", SignalDirection.CALL_BUY)
                }
            }
            lateLow <= earlyLow - 5 && lateHigh <= earlyHigh - 3 -> {
                val isChoch = prevBias == SignalDirection.CALL_BUY
                prevBias = SignalDirection.PUT_SELL
                if (isChoch) {
                    MarketStructureResult("CHoCH ↓ Bearish", "আগের আপট্রেন্ড ভেঙে নিচে স্ট্রাকচার শিফট (CHoCH ↓)!", SignalDirection.PUT_SELL)
                } else {
                    MarketStructureResult("LH/LL ↓ BOS", "Lower High + Lower Low তৈরি হচ্ছে (Bearish BOS ↓)", SignalDirection.PUT_SELL)
                }
            }
            else -> MarketStructureResult("RANGE / CONSOL", "মার্কেট সাইডওয়েজ কনসোলিডেশন বক্সে আছে", SignalDirection.WAIT_HOLD)
        }
    }

    fun reset() {
        recentZones.clear()
        prevBias = SignalDirection.WAIT_HOLD
    }
}
