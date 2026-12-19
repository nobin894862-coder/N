package com.example.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Implements the trader's exact Pro 1m & 5m Entry Playbook:
 * 1) Market cleanliness (Doji / long-wick chop filter)
 * 2) 1m & 5m MTF trend alignment
 * 3) 1m MACD momentum + Price/MACD Divergence
 * 4) ZigZag 50% rule (Premium vs Discount)
 * 5) 5-Zone Confluence (min 2 must match): FVG Pullback, Order Block, S/R, Round Number, Liquidity Sweep
 * 6) Breakout Confirmation candle + 1m expiry / 1%-5% risk plan
 */
object ProPlaybookEngine {

    fun evaluate(
        market: MarketPair,
        candles1m: List<Candle>,
        candles5m: List<Candle>,
        currentPrice: Double,
        hasBridge5s: Boolean = false,
    ): ProPlaybookReport {
        val c1 = if (candles1m.size >= 12) candles1m else pad(candles1m)
        val c5 = if (candles5m.size >= 12) candles5m else c1
        val closes1 = c1.map { it.close }
        val closes5 = c5.map { it.close }
        val last = c1.last()
        val prev = c1[c1.lastIndex - 1]
        val atr = MathIndicators.atr(c1, 14).coerceAtLeast(market.pipSize * 2.0)

        // 1. Market Quality Check (Doji / Choppy long-wick filter)
        val recent8 = c1.takeLast(8)
        val dojiCount = recent8.count { c ->
            val rng = max(c.high - c.low, 1e-9)
            abs(c.close - c.open) / rng < 0.23
        }
        val spikyCount = recent8.count { c ->
            val body = max(abs(c.close - c.open), 1e-9)
            val upper = c.high - max(c.open, c.close)
            val lower = min(c.open, c.close) - c.low
            (upper + lower) > body * 2.8
        }
        val marketClean = dojiCount < 3 && spikyCount < 4
        val cleanlinessNoteBn = when {
            !marketClean -> "সতর্কতা: পরপর $dojiCount টি ডোজি বা $spikyCount টি লম্বা উইক — অস্থির সাইডওয়ে মার্কেট (বাদ দেওয়া ভালো)"
            dojiCount <= 1 && spikyCount <= 1 -> "পরিষ্কার ক্যান্ডেল স্ট্রাকচার ✓ (ডোজি: $dojiCount, উইক স্পাইক: $spikyCount)"
            else -> "মাঝারি পরিষ্কার মার্কেট (ডোজি: $dojiCount, স্পাইক: $spikyCount) — কনফার্মেশন নিয়ে নিন"
        }

        // 2. 1m & 5m Trend Alignment
        val trend1m = detectTrend(closes1)
        val trend5m = detectTrend(closes5)
        val trendsAligned = trend1m == trend5m && trend1m != SignalDirection.WAIT_HOLD

        // 3. 1m MACD Momentum + Price/MACD Divergence
        val macdNow = MathIndicators.macd(closes1)
        val macdDirection = when {
            macdNow.macd > macdNow.signal && macdNow.histogram >= macdNow.prevHistogram -> SignalDirection.CALL_BUY
            macdNow.macd < macdNow.signal && macdNow.histogram <= macdNow.prevHistogram -> SignalDirection.PUT_SELL
            macdNow.macd > macdNow.signal -> SignalDirection.CALL_BUY
            macdNow.macd < macdNow.signal -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }
        val macdStateBn = when {
            macdNow.macd > macdNow.signal -> "সবুজ (MACD) লাল (Signal) লাইনের উপরে — BUY চাপ"
            macdNow.macd < macdNow.signal -> "সবুজ (MACD) লাল (Signal) লাইনের নিচে — SELL চাপ"
            else -> "MACD ও Signal লাইন সমান্তরাল"
        }

        val half = c1.size / 2
        val macdSeries = buildMacdLineSeries(closes1)
        val earlyMinP = closes1.take(half).minOrNull() ?: currentPrice
        val lateMinP = closes1.takeLast(half).minOrNull() ?: currentPrice
        val earlyMinM = macdSeries.take(half).minOrNull() ?: 0.0
        val lateMinM = macdSeries.takeLast(half).minOrNull() ?: 0.0
        val earlyMaxP = closes1.take(half).maxOrNull() ?: currentPrice
        val lateMaxP = closes1.takeLast(half).maxOrNull() ?: currentPrice
        val earlyMaxM = macdSeries.take(half).maxOrNull() ?: 0.0
        val lateMaxM = macdSeries.takeLast(half).maxOrNull() ?: 0.0

        val macdDivergenceBn = when {
            lateMinP < earlyMinP && lateMinM > earlyMinM -> "বুলিশ MACD ডাইভারজেন্স ✓ (শক্তিশালী BUY রিভার্সাল)"
            lateMaxP > earlyMaxP && lateMaxM < earlyMaxM -> "বিয়ারিশ MACD ডাইভারজেন্স ✓ (শক্তিশালী SELL রিভার্সাল)"
            else -> "কোনো স্পষ্ট ডাইভারজেন্স নেই"
        }

        // 4. ZigZag 50% Rule (Premium vs Discount)
        val swingWindow = c1.takeLast(min(30, c1.size))
        val swingHigh = swingWindow.maxOf { it.high }
        val swingLow = swingWindow.minOf { it.low }
        val swingRange = (swingHigh - swingLow).coerceAtLeast(atr)
        val posPct = (((currentPrice - swingLow) / swingRange) * 100.0).roundToInt().coerceIn(0, 100)
        val zigzagFavorsDir = when {
            posPct <= 48 -> SignalDirection.CALL_BUY
            posPct >= 52 -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }
        val zigzagZoneBn = when {
            posPct <= 48 -> "Discount জোন ($posPct%) — ৫০%-এর নিচে, শুধু BUY খুঁজুন"
            posPct >= 52 -> "Premium জোন ($posPct%) — ৫০%-এর উপরে, শুধু SELL খুঁজুন"
            else -> "Equilibrium (৫০% মিড জোন) — পরিষ্কার ব্রেকআউট পর্যন্ত অপেক্ষা"
        }

        // 5. 5-Zone Confluence Checker (Minimum 2 must match)
        // 5a. FVG Pullback
        val fvgZones = detectFvgPullback(c1, currentPrice, atr)
        // 5b. Order Block (OB)
        val obZone = detectOrderBlock(c1, currentPrice, atr)
        // 5c. Support & Resistance (S/R)
        val srZone = detectSupportResistance(swingWindow, currentPrice, atr)
        // 5d. Important Round Number (.000, .500, .200, .800)
        val roundZone = detectRoundNumber(market, currentPrice)
        // 5e. Liquidity Sweep
        val sweepZone = detectLiquiditySweep(c1, atr)

        val zones = listOf(fvgZones, obZone, srZone, roundZone, sweepZone)
        val matchedZonesCount = zones.count { it.passed }

        // 6. Strong Confirmation Candle (breaks previous candle high/low in direction)
        val preferredDir = when {
            trendsAligned -> trend1m
            macdDirection != SignalDirection.WAIT_HOLD -> macdDirection
            else -> zigzagFavorsDir
        }
        val bullConfirm = last.close > last.open && last.close > prev.high
        val bearConfirm = last.close < last.open && last.close < prev.low
        val confirmationPassed = when (preferredDir) {
            SignalDirection.CALL_BUY -> bullConfirm
            SignalDirection.PUT_SELL -> bearConfirm
            SignalDirection.WAIT_HOLD -> bullConfirm || bearConfirm
        }
        val confirmationCandleBn = when {
            bullConfirm -> "বুলিশ কনফার্মেশন ✓ — আগের ক্যান্ডেলের হাই (${prev.high.formatPrice(market.decimals)}) ব্রেক করে ক্লোজ!"
            bearConfirm -> "বিয়ারিশ কনফার্মেশন ✓ — আগের ক্যান্ডেলের লো (${prev.low.formatPrice(market.decimals)}) ব্রেক করে ক্লোজ!"
            else -> "কনফার্মেশন বাকি — আগের ক্যান্ডেলের হাই/লো ব্রেকআউট ক্লোজের জন্য অপেক্ষা করুন"
        }

        // Compute Playbook Direction & Score
        var buyPoints = 0
        var sellPoints = 0
        if (trend1m == SignalDirection.CALL_BUY) buyPoints += 2
        if (trend1m == SignalDirection.PUT_SELL) sellPoints += 2
        if (trend5m == SignalDirection.CALL_BUY) buyPoints += 3
        if (trend5m == SignalDirection.PUT_SELL) sellPoints += 3
        if (macdDirection == SignalDirection.CALL_BUY) buyPoints += 2
        if (macdDirection == SignalDirection.PUT_SELL) sellPoints += 2
        if (zigzagFavorsDir == SignalDirection.CALL_BUY) buyPoints += 2
        if (zigzagFavorsDir == SignalDirection.PUT_SELL) sellPoints += 2
        if (bullConfirm) buyPoints += 2
        if (bearConfirm) sellPoints += 2
        if (macdDivergenceBn.contains("বুলিশ")) buyPoints += 2
        if (macdDivergenceBn.contains("বিয়ারিশ")) sellPoints += 2

        val playbookDir = when {
            !marketClean && matchedZonesCount < 2 -> SignalDirection.WAIT_HOLD
            trendsAligned && matchedZonesCount >= 2 && buyPoints > sellPoints -> SignalDirection.CALL_BUY
            trendsAligned && matchedZonesCount >= 2 && sellPoints > buyPoints -> SignalDirection.PUT_SELL
            buyPoints >= sellPoints + 4 -> SignalDirection.CALL_BUY
            sellPoints >= buyPoints + 4 -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }

        var score = 40
        if (marketClean) score += 12
        if (trendsAligned) score += 16
        if (matchedZonesCount >= 2) score += 12 + (matchedZonesCount - 2) * 3
        if (confirmationPassed) score += 10
        if (macdDivergenceBn.contains("✓")) score += 5
        val playbookScorePct = score.coerceIn(32, 95)

        val entryRiskPlanBn = when (playbookDir) {
            SignalDirection.CALL_BUY -> "কনফ্লুয়েন্স জোনে ($matchedZonesCount/৫ মিলেছে) 5s চার্টে বুলিশ ব্রেকআউট নিশ্চিত হলে ১ মিনিট (1m Expiry) BUY এন্ট্রি নিন। রিস্ক: অ্যাকাউন্টের ১%–৫%।"
            SignalDirection.PUT_SELL -> "কনফ্লুয়েন্স জোনে ($matchedZonesCount/৫ মিলেছে) 5s চার্টে বিয়ারিশ ব্রেকআউট নিশ্চিত হলে ১ মিনিট (1m Expiry) SELL এন্ট্রি নিন। রিস্ক: অ্যাকাউন্টের ১%–৫%।"
            SignalDirection.WAIT_HOLD -> "এখন সব শর্ত (1m+5m ট্রেন্ড বা ন্যূনতম ২টি জোন) একসাথে মেলেনি। নিরাপদ থাকতে ট্রেড স্কিপ করে পরবর্তী ক্যান্ডেল অপেক্ষা করুন।"
        }

        return ProPlaybookReport(
            marketClean = marketClean,
            cleanlinessNoteBn = cleanlinessNoteBn,
            trend1m = trend1m,
            trend5m = trend5m,
            trendsAligned = trendsAligned,
            macdDirection = macdDirection,
            macdStateBn = macdStateBn,
            macdDivergenceBn = macdDivergenceBn,
            zigzagPosPct = posPct,
            zigzagZoneBn = zigzagZoneBn,
            zigzagFavorsDir = zigzagFavorsDir,
            zones = zones,
            matchedZonesCount = matchedZonesCount,
            confirmationCandleBn = confirmationCandleBn,
            confirmationPassed = confirmationPassed,
            entryRiskPlanBn = entryRiskPlanBn,
            playbookScorePct = playbookScorePct,
            playbookDirection = playbookDir,
            has5sLiveFeed = hasBridge5s,
        )
    }

    private fun detectTrend(closes: List<Double>): SignalDirection {
        val e9 = MathIndicators.ema(closes, 9).last()
        val e21 = MathIndicators.ema(closes, 21).last()
        val last = closes.last()
        return when {
            e9 > e21 && last >= e21 -> SignalDirection.CALL_BUY
            e9 < e21 && last <= e21 -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }
    }

    private fun buildMacdLineSeries(closes: List<Double>): List<Double> {
        val fast = MathIndicators.ema(closes, 12)
        val slow = MathIndicators.ema(closes, 26)
        return fast.indices.map { fast[it] - slow[it] }
    }

    private fun detectFvgPullback(candles: List<Candle>, price: Double, atr: Double): ZoneCheckItem {
        var found = false
        var detail = "সাম্প্রতিক FVG গ্যাপে প্রাইস পুলব্যাক করেনি"
        val start = max(2, candles.size - 16)
        for (i in candles.lastIndex downTo start) {
            val c0 = candles[i - 2]
            val c2 = candles[i]
            if (c2.low > c0.high) {
                if (price >= c0.high - atr * 0.25 && price <= c2.low + atr * 0.25) {
                    found = true
                    detail = "বুলিশ FVG গ্যাপ জোনে প্রাইস পুলব্যাক করেছে ✓"
                    break
                }
            } else if (c2.high < c0.low) {
                if (price >= c2.high - atr * 0.25 && price <= c0.low + atr * 0.25) {
                    found = true
                    detail = "বিয়ারিশ FVG গ্যাপ জোনে প্রাইস পুলব্যাক করেছে ✓"
                    break
                }
            }
        }
        return ZoneCheckItem("FVG", "1m / Micro FVG Pullback", found, detail)
    }

    private fun detectOrderBlock(candles: List<Candle>, price: Double, atr: Double): ZoneCheckItem {
        var found = false
        var detail = "বর্তমান প্রাইস স্পষ্ট Order Block জোনের বাইরে"
        val start = max(1, candles.size - 18)
        for (i in (candles.lastIndex - 1) downTo start) {
            val c = candles[i]
            val next = candles[i + 1]
            val impulse = abs(next.close - next.open) > atr * 1.15
            if (impulse && (c.close - c.open) * (next.close - next.open) < 0) {
                val low = min(c.low, c.open)
                val high = max(c.high, c.open)
                if (price >= low - atr * 0.3 && price <= high + atr * 0.3) {
                    found = true
                    detail = "ইম্পালসের আগের বিপরীত ক্যান্ডেল Order Block জোনে রিঅ্যাকশন ✓"
                    break
                }
            }
        }
        return ZoneCheckItem("OB", "Order Block (OB) Zone", found, detail)
    }

    private fun detectSupportResistance(window: List<Candle>, price: Double, atr: Double): ZoneCheckItem {
        val sup = window.minOf { it.low }
        val res = window.maxOf { it.high }
        val nearSup = abs(price - sup) <= atr * 0.9
        val nearRes = abs(price - res) <= atr * 0.9
        return when {
            nearSup -> ZoneCheckItem("SR", "Support & Resistance (S/R)", true, "শক্তিশালী সাপোর্ট জোনের কাছাকাছি বাউন্স পয়েন্ট ✓")
            nearRes -> ZoneCheckItem("SR", "Support & Resistance (S/R)", true, "শক্তিশালী রেজিস্ট্যান্স জোনের কাছাকাছি রিজেকশন পয়েন্ট ✓")
            else -> ZoneCheckItem("SR", "Support & Resistance (S/R)", false, "প্রাইস মূল S/R লেভেলের মাঝখানে অবস্থান করছে")
        }
    }

    private fun detectRoundNumber(market: MarketPair, price: Double): ZoneCheckItem {
        // Check proximity to .000, .200, .500, .800 psychological levels scaled to asset pip size
        val majorStep = market.pipSize * 100.0 // e.g., 0.0100 for EURUSD, 10.0 for Gold, 1000 for BTC
        val subStep = when {
            market.category == MarketCategory.CRYPTO -> market.pipSize * 50.0
            else -> majorStep * 0.2
        }
        val targets = listOf(0.0, 0.2, 0.5, 0.8, 1.0)
        val base = kotlin.math.floor(price / majorStep) * majorStep
        var closestDist = Double.MAX_VALUE
        var closestLvl = price
        for (t in targets) {
            val lvl = base + t * majorStep
            val d = abs(price - lvl)
            if (d < closestDist) {
                closestDist = d
                closestLvl = lvl
            }
        }
        val threshold = max(market.pipSize * 3.5, subStep * 0.14)
        val hit = closestDist <= threshold
        return ZoneCheckItem(
            code = "RN",
            titleBn = "Round Number (.000/.200/.500/.800)",
            passed = hit,
            detailBn = if (hit) {
                "গুরুত্বপূর্ণ রাউন্ড নাম্বার ${closestLvl.formatPrice(market.decimals)} এর একদম কাছে ✓"
            } else {
                "নিকটতম রাউন্ড লেভেল ${closestLvl.formatPrice(market.decimals)}"
            },
        )
    }

    private fun detectLiquiditySweep(candles: List<Candle>, atr: Double): ZoneCheckItem {
        val last = candles.last()
        val prevSwing = candles.dropLast(1).takeLast(14)
        val prevHigh = prevSwing.maxOf { it.high }
        val prevLow = prevSwing.minOf { it.low }
        val bullSweep = last.low < prevLow && last.close > prevLow
        val bearSweep = last.high > prevHigh && last.close < prevHigh
        val nearSweep = (last.low < prevLow + atr * 0.1 && last.close > last.open && (min(last.open, last.close) - last.low) > atr * 0.45) ||
            (last.high > prevHigh - atr * 0.1 && last.close < last.open && (last.high - max(last.open, last.close)) > atr * 0.45)
        return when {
            bullSweep -> ZoneCheckItem("LS", "Liquidity Sweep Trap", true, "সুইং লো সুইপ করে দ্রুত উপরে ক্লোজ (বায়ার ট্র্যাপ রিভার্সাল ✓)")
            bearSweep -> ZoneCheckItem("LS", "Liquidity Sweep Trap", true, "সুইং হাই সুইপ করে দ্রুত নিচে ক্লোজ (সেলার ট্র্যাপ রিভার্সাল ✓)")
            nearSweep -> ZoneCheckItem("LS", "Liquidity Sweep Trap", true, "উইক রিজেকশনসহ লিকুইডিটি সুইপ লক্ষণ পাওয়া গেছে ✓")
            else -> ZoneCheckItem("LS", "Liquidity Sweep Trap", false, "শেষ ক্যান্ডেলে কোনো সুইং লিকুইডিটি সুইপ হয়নি")
        }
    }

    private fun pad(candles: List<Candle>): List<Candle> {
        val base = candles.lastOrNull() ?: Candle(System.currentTimeMillis(), 1.0, 1.0, 1.0, 1.0)
        val out = candles.toMutableList()
        while (out.size < 12) out.add(0, base)
        return out
    }
}
