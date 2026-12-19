package com.example.adapters

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.ChartCropMode
import com.example.core.SignalDirection
import com.example.overlay.ChartRoiBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class VisualCandleScanResult(
    val hasValidChart: Boolean,
    val direction: SignalDirection,
    val confidencePct: Int,
    val greenRatioPct: Int,
    val redRatioPct: Int,
    val recentGreenCount: Int,
    val recentRedCount: Int,
    val trendLabelBn: String,
    val candlePatternBn: String,
    val zonePositionPct: Int, // 0 = near bottom floor (Support), 100 = near top ceiling (Resistance)
    val zoneNoteBn: String,
    val chopRatioPct: Int,
    val dojiCount: Int = 0,
    val upperWickRejectionCount: Int = 0,
    val lowerWickRejectionCount: Int = 0,
    val wickSummaryBn: String = "",
    val matchedReasonsBn: List<String>,
    val riskReasonsBn: List<String>,
)

data class DualFrameAlignmentResult(
    val aligned: Boolean,
    val statusTitleBn: String,
    val detailBn: String,
    val overrideToWait: Boolean,
    val confidenceAdjustment: Int,
)

/**
 * Enhanced on-device candlestick chart scanner (100% offline, works with or without Firebase).
 * Samples the selected ROI (FULL_APP / TIGHT_CHART / WIDE_DESKTOP) to measure:
 *  - Bullish (green) vs Bearish (red) candlestick columns
 *  - Vertical trend slope & recent candle momentum
 *  - Wick vs Body density (detecting Doji indecision, Pin Bar lower rejections, Shooting Star upper rejections)
 *  - Color-flip choppiness & Support/Resistance zone proximity
 */
object ChartVisualPixelAnalyzer {

    suspend fun analyze(
        bitmap: Bitmap,
        cropMode: ChartCropMode = ChartCropMode.FULL_APP,
        customRoi: ChartRoiBounds? = null,
    ): VisualCandleScanResult = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 80 || h < 80) return@withContext emptyResult("ছবিটির রেজোলিউশন খুব কম।")

        val (lxF, rxF, tyF, byF) = if (customRoi != null) {
            val safe = customRoi.clamped()
            floatArrayOf(safe.left, safe.right, safe.top, safe.bottom)
        } else {
            when (cropMode) {
                ChartCropMode.FULL_APP -> floatArrayOf(0.08f, 0.80f, 0.19f, 0.72f)
                ChartCropMode.TIGHT_CHART -> floatArrayOf(0.04f, 0.92f, 0.08f, 0.88f)
                ChartCropMode.WIDE_DESKTOP -> floatArrayOf(0.06f, 0.86f, 0.15f, 0.80f)
            }
        }

        val leftX = (w * lxF).toInt().coerceIn(0, w - 1)
        val rightX = (w * rxF).toInt().coerceIn(leftX + 1, w)
        val topY = (h * tyF).toInt().coerceIn(0, h - 1)
        val bottomY = (h * byF).toInt().coerceIn(topY + 1, h)
        val roiW = (rightX - leftX).coerceAtLeast(1)
        val roiH = (bottomY - topY).coerceAtLeast(1)

        val buckets = 36
        val bucketW = (roiW.toFloat() / buckets).coerceAtLeast(1f)
        val stepX = (roiW / 216).coerceAtLeast(1)
        val stepY = (roiH / 160).coerceAtLeast(1)

        val greenCounts = IntArray(buckets)
        val redCounts = IntArray(buckets)
        val ySum = DoubleArray(buckets)
        val yCnt = IntArray(buckets)
        val bucketMinY = IntArray(buckets) { Int.MAX_VALUE }
        val bucketMaxY = IntArray(buckets) { Int.MIN_VALUE }
        val bucketXCols = Array(buckets) { mutableSetOf<Int>() }

        // Per-bucket row hits to distinguish thick candle bodies vs thin wicks
        val bucketRowCounts = Array(buckets) { mutableMapOf<Int, Int>() }

        var totalGreen = 0
        var totalRed = 0
        var globalMinY = Int.MAX_VALUE
        var globalMaxY = Int.MIN_VALUE

        for (y in topY until bottomY step stepY) {
            for (x in leftX until rightX step stepX) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)

                val isGreen = g > 90 && g - r >= 26 && g - b >= 18
                val isRed = r > 105 && r - g >= 28 && r - b >= 22

                if (isGreen || isRed) {
                    val idx = (((x - leftX) / bucketW).toInt()).coerceIn(0, buckets - 1)
                    if (isGreen) {
                        greenCounts[idx]++
                        totalGreen++
                    } else {
                        redCounts[idx]++
                        totalRed++
                    }
                    ySum[idx] += y.toDouble()
                    yCnt[idx]++
                    bucketXCols[idx].add(x)
                    val prevRow = bucketRowCounts[idx][y] ?: 0
                    bucketRowCounts[idx][y] = prevRow + 1
                    if (y < bucketMinY[idx]) bucketMinY[idx] = y
                    if (y > bucketMaxY[idx]) bucketMaxY[idx] = y
                    if (y < globalMinY) globalMinY = y
                    if (y > globalMaxY) globalMaxY = y
                }
            }
        }

        val totalCandlePx = totalGreen + totalRed
        if (totalCandlePx < 28 || globalMaxY <= globalMinY) {
            return@withContext emptyResult("চার্টে স্পষ্ট লাল/সবুজ ক্যান্ডেল পাওয়া যায়নি। ক্রপ মোড ('চার্ট জুম') বা পরিষ্কার স্ক্রিনশট ব্যবহার করুন।")
        }

        data class ActiveBar(
            val idx: Int,
            val green: Int,
            val red: Int,
            val avgY: Double,
            val span: Int,
            val isDojiLike: Boolean,
            val lowerRejection: Boolean,
            val upperRejection: Boolean,
        )

        val activeBars = mutableListOf<ActiveBar>()
        for (i in 0 until buckets) {
            val tot = greenCounts[i] + redCounts[i]
            if (tot >= 2 && yCnt[i] > 0) {
                val minY = bucketMinY[i]
                val maxY = bucketMaxY[i]
                val span = (maxY - minY).coerceAtLeast(1)
                val rowMap = bucketRowCounts[i]
                val maxRowWidth = rowMap.values.maxOrNull() ?: 1
                val bodyThreshold = maxOf(2, (maxRowWidth * 0.65f).toInt())
                val bodyRows = rowMap.filterValues { it >= bodyThreshold }.keys

                var isDoji = false
                var lowerRej = false
                var upperRej = false

                if (bodyRows.isNotEmpty() && rowMap.size >= 4) {
                    val bodyTop = bodyRows.minOrNull() ?: minY
                    val bodyBottom = bodyRows.maxOrNull() ?: maxY
                    val bodySpan = (bodyBottom - bodyTop).coerceAtLeast(1)
                    val upperWick = (bodyTop - minY).coerceAtLeast(0)
                    val lowerWick = (maxY - bodyBottom).coerceAtLeast(0)
                    val bodyRatio = bodySpan.toDouble() / span.toDouble()
                    val upperRatio = upperWick.toDouble() / span.toDouble()
                    val lowerRatio = lowerWick.toDouble() / span.toDouble()

                    isDoji = bodyRatio <= 0.24 && (upperRatio >= 0.25 && lowerRatio >= 0.25)
                    lowerRej = lowerRatio >= 0.45 && lowerRatio > upperRatio * 1.8 && bodyRatio <= 0.42
                    upperRej = upperRatio >= 0.45 && upperRatio > lowerRatio * 1.8 && bodyRatio <= 0.42
                }

                activeBars.add(
                    ActiveBar(
                        idx = i,
                        green = greenCounts[i],
                        red = redCounts[i],
                        avgY = ySum[i] / yCnt[i],
                        span = span,
                        isDojiLike = isDoji,
                        lowerRejection = lowerRej,
                        upperRejection = upperRej,
                    ),
                )
            }
        }

        if (activeBars.size < 4) {
            return@withContext emptyResult("চার্টে যথেষ্ট ক্যান্ডেল ধরা যায়নি। ক্রপ মোড বদলে বা পরিষ্কার স্ক্রিনশট আপলোড করুন।")
        }

        val greenRatioPct = ((totalGreen * 100f) / totalCandlePx).toInt()
        val redRatioPct = 100 - greenRatioPct

        // Trend slope: compare earliest third vs latest third (smaller Y = higher price!)
        val third = (activeBars.size / 3).coerceAtLeast(1)
        val earlyY = activeBars.take(third).map { it.avgY }.average()
        val lateY = activeBars.takeLast(third).map { it.avgY }.average()
        val rangeY = (globalMaxY - globalMinY).toDouble().coerceAtLeast(1.0)
        val slopeNorm = (earlyY - lateY) / rangeY

        // Recent candles momentum (rightmost ~35% active bars, up to 8)
        val recent = activeBars.takeLast(minOf(8, maxOf(3, (activeBars.size * 0.35).toInt())))
        val recentGreenBars = recent.count { it.green > it.red }
        val recentRedBars = recent.count { it.red > it.green }
        val lastBar = activeBars.last()
        val lastBarBullish = lastBar.green > lastBar.red

        // Wick / Doji / Pin Bar metrics across recent bars
        val recentDojis = recent.count { it.isDojiLike }
        val recentLowerRej = recent.count { it.lowerRejection }
        val recentUpperRej = recent.count { it.upperRejection }

        // Choppiness / alternation ratio among recent bars
        var flips = 0
        for (i in 1 until recent.size) {
            val prevBull = recent[i - 1].green >= recent[i - 1].red
            val curBull = recent[i].green >= recent[i].red
            if (prevBull != curBull) flips++
        }
        val chopRatioPct = if (recent.size > 1) ((flips * 100f) / (recent.size - 1)).toInt() else 0

        // Zone position of latest active bar relative to visible high-low (0 = bottom Support, 100 = top Resistance)
        val zonePosPct = (((globalMaxY - lastBar.avgY) / rangeY) * 100.0).toInt().coerceIn(0, 100)

        val matched = mutableListOf<String>()
        val risks = mutableListOf<String>()
        var buyScore = 0
        var sellScore = 0

        // 1) Overall trend slope
        val trendLabelBn = when {
            slopeNorm >= 0.14 -> {
                buyScore += 2
                matched.add("দৃশ্যমান চার্টে পরিষ্কার ঊর্ধ্বমুখী (UP) ট্রেন্ড পাওয়া গেছে")
                "ঊর্ধ্বমুখী ট্রেন্ড (Uptrend)"
            }
            slopeNorm <= -0.14 -> {
                sellScore += 2
                matched.add("দৃশ্যমান চার্টে পরিষ্কার নিম্নমুখী (DOWN) ট্রেন্ড পাওয়া গেছে")
                "নিম্নমুখী ট্রেন্ড (Downtrend)"
            }
            else -> {
                risks.add("দৃশ্যমান চার্টের মূল ট্রেন্ড অনেকটা সাইডওয়েজ/ফ্ল্যাট")
                "সাইডওয়েজ / রেঞ্জ মার্কেট"
            }
        }

        // 2) Recent candle momentum
        if (recentGreenBars >= recentRedBars + 2) {
            buyScore += 2
            matched.add("সাম্প্রতিক ক্যান্ডেলে ${recentGreenBars}/${recent.size} টি বুলিশ (সবুজ) মোমেন্টামে আছে")
        } else if (recentRedBars >= recentGreenBars + 2) {
            sellScore += 2
            matched.add("সাম্প্রতিক ক্যান্ডেলে ${recentRedBars}/${recent.size} টি বিয়ারিশ (লাল) মোমেন্টামে আছে")
        } else {
            risks.add("সাম্প্রতিক ক্যান্ডেলে ক্রেতা ও বিক্রেতার শক্তি প্রায় সমান (সবুজ $recentGreenBars / লাল $recentRedBars)")
        }

        // 3) Overall color pressure
        if (greenRatioPct >= 57) {
            buyScore += 1
            matched.add("পুরো চার্টে সবুজ ক্যান্ডেলের চাপ বেশি ($greenRatioPct%)")
        } else if (redRatioPct >= 57) {
            sellScore += 1
            matched.add("পুরো চার্টে লাল ক্যান্ডেলের চাপ বেশি ($redRatioPct%)")
        }

        // 4) Wick / Doji / Pin Bar analysis
        if (recentDojis >= 2) {
            risks.add("সাম্প্রতিক ক্যান্ডেলে ${recentDojis}টি Doji/অনিশ্চয়তা ক্যান্ডেল — ফেকআউট বা রিভার্সালের ঝুঁকি বেশি")
        }
        if (recentLowerRej >= 2 || lastBar.lowerRejection) {
            buyScore += 1
            matched.add("নিচের উইক রিজেকশন / Hammer চাপ (${recentLowerRej}টি) — বায়াররা প্রাইস উপরে ঠেলছে")
        }
        if (recentUpperRej >= 2 || lastBar.upperRejection) {
            sellScore += 1
            matched.add("উপরের উইক রিজেকশন / Shooting Star চাপ (${recentUpperRej}টি) — সেলাররা প্রাইস নিচে ঠেলছে")
        }

        val wickSummary = buildString {
            append("Doji: $recentDojis")
            append(" · নিচে রিজেকশন: $recentLowerRej")
            append(" · উপরে রিজেকশন: $recentUpperRej")
        }

        val candlePatternBn = when {
            lastBar.isDojiLike -> "শেষ ক্যান্ডেল Doji (সিদ্ধান্তহীন — ক্লোজ অপেক্ষা করুন)"
            lastBar.lowerRejection -> "বুলিশ Pin Bar / Hammer (নিচের লম্বা উইক)"
            lastBar.upperRejection -> "বিয়ারিশ Shooting Star (উপরের লম্বা উইক)"
            lastBarBullish && slopeNorm >= 0.10 -> {
                buyScore += 1
                "শেষ ক্যান্ডেল বুলিশ মোমেন্টাম (সবুজ বডি)"
            }
            !lastBarBullish && slopeNorm <= -0.10 -> {
                sellScore += 1
                "শেষ ক্যান্ডেল বিয়ারিশ মোমেন্টাম (লাল বডি)"
            }
            lastBarBullish && zonePosPct <= 25 -> {
                buyScore += 1
                matched.add("সাপোর্ট জোনের কাছ থেকে সবুজ রিবাউন্ড দেখা যাচ্ছে")
                "সাপোর্ট থেকে বুলিশ রিভার্সাল ইঙ্গিত"
            }
            !lastBarBullish && zonePosPct >= 75 -> {
                sellScore += 1
                matched.add("রেজিস্ট্যান্স জোনের কাছ থেকে লাল রিজেকশন দেখা যাচ্ছে")
                "রেজিস্ট্যান্স থেকে বিয়ারিশ রিজেকশন ইঙ্গিত"
            }
            else -> "মিশ্র ক্যান্ডেল গঠন (স্পষ্ট প্যাটার্ন নয়)"
        }

        // 5) Zone safety check
        val zoneNoteBn = when {
            zonePosPct >= 82 -> {
                risks.add("প্রাইস এখন রেজিস্ট্যান্সের একদম উপরে ($zonePosPct%) — হঠাৎ নিচে রিজেকশনের ঝুঁকি আছে")
                "রেজিস্ট্যান্স জোনের কাছাকাছি ($zonePosPct%)"
            }
            zonePosPct <= 18 -> {
                risks.add("প্রাইস এখন সাপোর্টের একদম নিচে ($zonePosPct%) — হঠাৎ উপরে বাউন্সের ঝুঁকি আছে")
                "সাপোর্ট জোনের কাছাকাছি ($zonePosPct%)"
            }
            else -> {
                matched.add("প্রাইস মিডল জোনে ($zonePosPct%) — S/R বাধার বাইরে জায়গা আছে")
                "নিরাপদ মিডল জোন ($zonePosPct%)"
            }
        }

        // 6) Chop check
        if (chopRatioPct >= 68) {
            risks.add("ক্যান্ডেল বারবার রঙ বদলাচ্ছে ($chopRatioPct% চপি মার্কেট) — ভুয়া ব্রেকআউটের ঝুঁকি বেশি")
        }

        val diff = abs(buyScore - sellScore)
        val direction = when {
            (chopRatioPct >= 75 || recentDojis >= 3) && diff < 3 -> SignalDirection.WAIT_HOLD
            buyScore >= sellScore + 2 && buyScore >= 3 -> SignalDirection.CALL_BUY
            sellScore >= buyScore + 2 && sellScore >= 3 -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }

        val confidencePct = when (direction) {
            SignalDirection.CALL_BUY, SignalDirection.PUT_SELL ->
                (55 + diff * 5 + (if (chopRatioPct < 45) 5 else 0) - (recentDojis * 2)).coerceIn(53, 80)
            SignalDirection.WAIT_HOLD ->
                (36 + (100 - chopRatioPct) / 8).coerceIn(35, 52)
        }

        VisualCandleScanResult(
            hasValidChart = true,
            direction = direction,
            confidencePct = confidencePct,
            greenRatioPct = greenRatioPct,
            redRatioPct = redRatioPct,
            recentGreenCount = recentGreenBars,
            recentRedCount = recentRedBars,
            trendLabelBn = trendLabelBn,
            candlePatternBn = candlePatternBn,
            zonePositionPct = zonePosPct,
            zoneNoteBn = zoneNoteBn,
            chopRatioPct = chopRatioPct,
            dojiCount = recentDojis,
            upperWickRejectionCount = recentUpperRej,
            lowerWickRejectionCount = recentLowerRej,
            wickSummaryBn = wickSummary,
            matchedReasonsBn = matched,
            riskReasonsBn = risks,
        )
    }

    /**
     * Cross-validates M1 primary screenshot against optional M5/M15 higher-timeframe screenshot.
     */
    fun analyzeDualTimeframe(
        primary: VisualCandleScanResult,
        higherTf: VisualCandleScanResult?,
        primaryCode: String,
        higherCode: String,
    ): DualFrameAlignmentResult? {
        if (higherTf == null || !higherTf.hasValidChart) return null
        return when {
            primary.direction != SignalDirection.WAIT_HOLD && primary.direction == higherTf.direction ->
                DualFrameAlignmentResult(
                    aligned = true,
                    statusTitleBn = "$primaryCode + $higherCode একই দিকে aligned ✓",
                    detailBn = "উভয় টাইমফ্রেমেই ${primary.direction.labelEn} চাপ মিলেছে (${higherCode}: ${higherTf.trendLabelBn})। ফেকআউট ঝুঁকি অনেক কম!",
                    overrideToWait = false,
                    confidenceAdjustment = +9,
                )
            primary.direction != SignalDirection.WAIT_HOLD &&
                higherTf.direction != SignalDirection.WAIT_HOLD &&
                primary.direction != higherTf.direction ->
                DualFrameAlignmentResult(
                    aligned = false,
                    statusTitleBn = "সতর্কতা: $primaryCode ও $higherCode বিপরীতমুখী!",
                    detailBn = "$primaryCode বলছে ${primary.direction.labelEn}, কিন্তু বড় চার্ট ($higherCode) বলছে ${higherTf.direction.labelEn}। ট্র্যাপ এড়াতে NO TRADE সবচেয়ে নিরাপদ।",
                    overrideToWait = true,
                    confidenceAdjustment = -14,
                )
            else ->
                DualFrameAlignmentResult(
                    aligned = false,
                    statusTitleBn = "$higherCode চার্ট নিরপেক্ষ / রেঞ্জিং",
                    detailBn = "$higherCode-এ স্পষ্ট দিক নেই (${higherTf.trendLabelBn}) — ছোট রিস্কে (1%–2%) শুধু ক্যান্ডেল ক্লোজ দেখে সিদ্ধান্ত নিন।",
                    overrideToWait = false,
                    confidenceAdjustment = -3,
                )
        }
    }

    private fun emptyResult(reasonBn: String) = VisualCandleScanResult(
        hasValidChart = false,
        direction = SignalDirection.WAIT_HOLD,
        confidencePct = 35,
        greenRatioPct = 0,
        redRatioPct = 0,
        recentGreenCount = 0,
        recentRedCount = 0,
        trendLabelBn = "অস্পষ্ট চার্ট",
        candlePatternBn = "শনাক্ত হয়নি",
        zonePositionPct = 50,
        zoneNoteBn = "জোন পরিমাপ করা যায়নি",
        chopRatioPct = 100,
        wickSummaryBn = "পরিমাপ হয়নি",
        matchedReasonsBn = emptyList(),
        riskReasonsBn = listOf(reasonBn),
    )
}
