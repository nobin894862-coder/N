package com.example.core

import kotlin.math.abs

data class CategoryBacktestStat(
    val category: StrategyCategory,
    val wins: Int,
    val total: Int,
    val hitRatePct: Int,
    val weight: Double,
)

data class DynamicBacktestReport(
    val sampleBars: Int,
    val overallHistoricalWinRatePct: Int,
    val bestCategoryBn: String,
    val bestHitRatePct: Int,
    val worstCategoryBn: String,
    val worstHitRatePct: Int,
    val categoryStats: List<CategoryBacktestStat>,
    val categoryWeights: Map<StrategyCategory, Double>,
    val summaryBn: String,
)

/**
 * Rolling walk-forward backtester that measures which strategy families actually
 * predicted the next candle / short horizon accurately on THIS exact pair & timeframe.
 * Dynamically boosts winning categories (up to 1.45x) and trims noisy ones (down to 0.55x).
 */
object DynamicBacktester {

    fun evaluate(candles: List<Candle>, lookaheadBars: Int = 2): DynamicBacktestReport? {
        if (candles.size < 45) return null

        val maxTests = minOf(38, candles.size - 32 - lookaheadBars)
        if (maxTests < 8) return null

        val startIdx = candles.size - lookaheadBars - maxTests
        val winMap = mutableMapOf<StrategyCategory, Int>()
        val totMap = mutableMapOf<StrategyCategory, Int>()
        var totalWins = 0
        var totalSignals = 0

        for (i in startIdx until (candles.size - lookaheadBars)) {
            val window = candles.subList(maxOf(0, i - 55), i + 1)
            if (window.size < 25) continue
            val entryClose = candles[i].close
            val futureClose = candles[i + lookaheadBars].close
            val pctMove = abs(futureClose - entryClose) / entryClose.coerceAtLeast(1e-9)
            if (pctMove < 0.00001) continue // ignore flat dead ticks

            val actualUp = futureClose > entryClose
            val eval = Strategies30.evaluateAll(window)

            // Aggregate each category's directional consensus on that historical bar
            val byCat = eval.votes.groupBy { it.category }
            for ((cat, catVotes) in byCat) {
                val buy = catVotes.count { it.direction == SignalDirection.CALL_BUY }
                val sell = catVotes.count { it.direction == SignalDirection.PUT_SELL }
                if (buy == sell) continue
                val predUp = buy > sell
                totMap[cat] = (totMap[cat] ?: 0) + 1
                totalSignals++
                if (predUp == actualUp) {
                    winMap[cat] = (winMap[cat] ?: 0) + 1
                    totalWins++
                }
            }
        }

        if (totalSignals < 10) return null

        val stats = StrategyCategory.entries.map { cat ->
            val tot = totMap[cat] ?: 0
            val w = winMap[cat] ?: 0
            val rate = if (tot > 0) ((w * 100f) / tot).toInt() else 50
            val weight = when {
                tot < 4 -> 1.0
                rate >= 68 -> 1.45
                rate >= 58 -> 1.25
                rate >= 50 -> 1.0
                rate >= 42 -> 0.78
                else -> 0.55
            }
            CategoryBacktestStat(
                category = cat,
                wins = w,
                total = tot,
                hitRatePct = rate,
                weight = weight,
            )
        }.sortedByDescending { it.hitRatePct }

        val validStats = stats.filter { it.total >= 4 }
        val best = validStats.firstOrNull() ?: stats.first()
        val worst = validStats.lastOrNull() ?: stats.last()
        val overallRate = ((totalWins * 100f) / totalSignals).toInt()
        val weights = stats.associate { it.category to it.weight }

        val summary = "শেষ ${maxTests}টি ক্যান্ডেল ব্যাকটেস্টে '${best.category.labelBn}' সবচেয়ে শক্তিশালী " +
            "(${best.hitRatePct}% হিট, ${best.weight}x ওজন) এবং গড় হিট-রেট $overallRate%।"

        return DynamicBacktestReport(
            sampleBars = maxTests,
            overallHistoricalWinRatePct = overallRate,
            bestCategoryBn = best.category.labelBn,
            bestHitRatePct = best.hitRatePct,
            worstCategoryBn = worst.category.labelBn,
            worstHitRatePct = worst.hitRatePct,
            categoryStats = stats,
            categoryWeights = weights,
            summaryBn = summary,
        )
    }
}
