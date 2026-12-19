package com.example.adapters

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.SignalDirection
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
    val matchedReasonsBn: List<String>,
    val riskReasonsBn: List<String>,
)

/**
 * Pure on-device candlestick chart scanner (100% offline, works with or without Firebase).
 * Samples the active chart area (ignoring top header, bottom buttons, and right price axis)
 * to measure real bullish (green) vs bearish (red) candlestick columns, vertical trend slope,
 * color-flip choppiness, and proximity to visible Support/Resistance extremes.
 */
object ChartVisualPixelAnalyzer {

    suspend fun analyze(bitmap: Bitmap): VisualCandleScanResult = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 80 || h < 80) return@withContext emptyResult("ছবিটির রেজোলিউশন খুব কম।")

        // Chart ROI: skip top chrome/bonus banner, bottom trade controls, left icons, right price axis
        val leftX = (w * 0.08f).toInt()
        val rightX = (w * 0.80f).toInt()
        val topY = (h * 0.19f).toInt()
        val bottomY = (h * 0.72f).toInt()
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
                    if (y < bucketMinY[idx]) bucketMinY[idx] = y
                    if (y > bucketMaxY[idx]) bucketMaxY[idx] = y
                    if (y < globalMinY) globalMinY = y
                    if (y > globalMaxY) globalMaxY = y
                }
            }
        }

        val totalCandlePx = totalGreen + totalRed
        if (totalCandlePx < 28 || globalMaxY <= globalMinY) {
            return@withContext emptyResult("চার্টে স্পষ্ট লাল/সবুজ ক্যান্ডেল পাওয়া যায়নি। পুরো চার্টটি পরিষ্কারভাবে ক্রপ বা স্ক্যান করুন।")
        }

        data class ActiveBar(val idx: Int, val green: Int, val red: Int, val avgY: Double, val span: Int)
        val activeBars = mutableListOf<ActiveBar>()
        for (i in 0 until buckets) {
            val tot = greenCounts[i] + redCounts[i]
            if (tot >= 2 && yCnt[i] > 0) {
                activeBars.add(
                    ActiveBar(
                        idx = i,
                        green = greenCounts[i],
                        red = redCounts[i],
                        avgY = ySum[i] / yCnt[i],
                        span = (bucketMaxY[i] - bucketMinY[i]).coerceAtLeast(1),
                    ),
                )
            }
        }

        if (activeBars.size < 4) {
            return@withContext emptyResult("চার্টে যথেষ্ট ক্যান্ডেল ধরা যায়নি। পরিষ্কার স্ক্রিনশট আপলোড করুন।")
        }

        val greenRatioPct = ((totalGreen * 100f) / totalCandlePx).toInt()
        val redRatioPct = 100 - greenRatioPct

        // Trend slope: compare earliest third vs latest third (smaller Y = higher price!)
        val third = (activeBars.size / 3).coerceAtLeast(1)
        val earlyY = activeBars.take(third).map { it.avgY }.average()
        val lateY = activeBars.takeLast(third).map { it.avgY }.average()
        val rangeY = (globalMaxY - globalMinY).toDouble().coerceAtLeast(1.0)
        val slopeNorm = (earlyY - lateY) / rangeY // positive => uptrend, negative => downtrend

        // Recent candles momentum (rightmost ~35% active bars, up to 8)
        val recent = activeBars.takeLast(minOf(8, maxOf(3, (activeBars.size * 0.35).toInt())))
        val recentGreenBars = recent.count { it.green > it.red }
        val recentRedBars = recent.count { it.red > it.green }
        val lastBar = activeBars.last()
        val lastBarBullish = lastBar.green > lastBar.red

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
            matched.add("সাম্প্রতিক ক্যান্ডেলগুলোর মধ্যে ${recentGreenBars}/${recent.size} টি বুলিশ (সবুজ) মোমেন্টামে আছে")
        } else if (recentRedBars >= recentGreenBars + 2) {
            sellScore += 2
            matched.add("সাম্প্রতিক ক্যান্ডেলগুলোর মধ্যে ${recentRedBars}/${recent.size} টি বিয়ারিশ (লাল) মোমেন্টামে আছে")
        } else {
            risks.add("সাম্প্রতিক ক্যান্ডেলে ক্রেতা ও বিক্রেতার শক্তি প্রায় সমান (সবুজ $recentGreenBars / লাল $recentRedBars)")
        }

        // 3) Overall color pressure + trailing candle
        if (greenRatioPct >= 57) {
            buyScore += 1
            matched.add("পুরো চার্টে সবুজ ক্যান্ডেলের চাপ বেশি ($greenRatioPct%)")
        } else if (redRatioPct >= 57) {
            sellScore += 1
            matched.add("পুরো চার্টে লাল ক্যান্ডেলের চাপ বেশি ($redRatioPct%)")
        }

        val candlePatternBn = when {
            lastBarBullish && slopeNorm >= 0.10 -> {
                buyScore += 1
                "শেষ ক্যান্ডেল বুলিশ মোমেন্টাম (সবুজ চাপ)"
            }
            !lastBarBullish && slopeNorm <= -0.10 -> {
                sellScore += 1
                "শেষ ক্যান্ডেল বিয়ারিশ মোমেন্টাম (লাল চাপ)"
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

        // 4) Zone safety check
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

        // 5) Chop check
        if (chopRatioPct >= 68) {
            risks.add("ক্যান্ডেল বারবার রঙ বদলাচ্ছে ($chopRatioPct% চপি মার্কেট) — ভুয়া ব্রেকআউটের ঝুঁকি বেশি")
        }

        // Final visual decision
        val diff = abs(buyScore - sellScore)
        val direction = when {
            chopRatioPct >= 75 && diff < 3 -> SignalDirection.WAIT_HOLD
            buyScore >= sellScore + 2 && buyScore >= 3 -> SignalDirection.CALL_BUY
            sellScore >= buyScore + 2 && sellScore >= 3 -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }

        val confidencePct = when (direction) {
            SignalDirection.CALL_BUY, SignalDirection.PUT_SELL -> (56 + diff * 6 + if (chopRatioPct < 45) 6 else 0).coerceIn(54, 78)
            SignalDirection.WAIT_HOLD -> (38 + (100 - chopRatioPct) / 8).coerceIn(36, 52)
        }

        if (direction == SignalDirection.CALL_BUY && zonePosPct >= 85) {
            risks.add("উপরে BUY নেওয়ার আগে রেজিস্ট্যান্স ব্রেকআউট ক্লোজ হওয়া নিশ্চিত করুন")
        }
        if (direction == SignalDirection.PUT_SELL && zonePosPct <= 15) {
            risks.add("নিচে SELL নেওয়ার আগে সাপোর্ট ব্রেকডাউন ক্লোজ হওয়া নিশ্চিত করুন")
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
            matchedReasonsBn = matched,
            riskReasonsBn = risks,
        )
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
        matchedReasonsBn = emptyList(),
        riskReasonsBn = listOf(reasonBn),
    )
}
