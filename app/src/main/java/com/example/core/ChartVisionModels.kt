package com.example.core

import android.graphics.Bitmap

enum class OcrStatus {
    IDLE,
    PARSING,
    READY,
    ERROR,
}

enum class ChartCropMode(val labelBn: String) {
    FULL_APP("পূর্ণ স্ক্রিনশট"),
    TIGHT_CHART("চার্ট জুম"),
    WIDE_DESKTOP("ডেস্কটপ চার্ট"),
}

data class OcrChartData(
    val detectedSymbol: String = "",
    val matchedMarketId: String? = null,
    val detectedPrice: String = "",
    val payoutPct: Int? = null,
    val timeframeCode: String = "",
    val rawLineCount: Int = 0,
    val axisCandidates: List<Double> = emptyList(),
    val candleTimerSec: Int? = null,
    val summaryHintBn: String = "",
)

data class VisionAnalysisReport(
    val id: String,
    val broker: Broker,
    val symbol: String,
    val marketId: String?,
    val timeframe: TimeframeOption,
    val exactPrice: Double,
    val decimals: Int,
    val payoutPct: Int?,
    val direction: SignalDirection,
    val confidencePct: Int,
    val riskLevel: String,
    val candlePatternBn: String,
    val trendBn: String,
    val keyZonesBn: String,
    val entryAdviceBn: String,
    val summaryBn: String,
    val warningsBn: String,
    val whyDecisionTitleBn: String = "",
    val whyDecisionBodyBn: String = "",
    val matchedReasonsBn: List<String> = emptyList(),
    val riskReasonsBn: List<String> = emptyList(),
    val visualStatsBn: String = "",
    val wickSummaryBn: String = "",
    val mtfAlignmentTitleBn: String = "",
    val mtfAlignmentDetailBn: String = "",
    val mtfAligned: Boolean = false,
    val sessionGuard: MarketSessionRiskReport? = null,
    val moneyGuard: MoneyManagementGuardReport? = null,
    val modelUsed: String,
    val usedOcrOnlyFallback: Boolean,
    val errorNoteBn: String? = null,
    val calibratedQuantReport: MarketAnalysisReport? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ChartScanUiState(
    val previewBitmap: Bitmap? = null,
    val secondaryM5Bitmap: Bitmap? = null,
    val secondaryM5Label: String = "",
    val cropMode: ChartCropMode = ChartCropMode.FULL_APP,
    val sourceLabel: String = "",
    val ocrStatus: OcrStatus = OcrStatus.IDLE,
    val ocrErrorBn: String? = null,
    val ocrData: OcrChartData = OcrChartData(),
    val editedSymbol: String = "",
    val editedPrice: String = "",
    val editedPayoutText: String = "",
    val editedTimeframe: TimeframeOption = TimeframeOption.M1,
    val isAnalyzing: Boolean = false,
    val analyzeProgressFloat: Float = 0f,
    val analyzeProgressBn: String = "",
    val visionReport: VisionAnalysisReport? = null,
    val showFullVisionResult: Boolean = false,
    val showCameraScanner: Boolean = false,
    val trackedVisionIds: Set<String> = emptySet(),
)

data class PreTradeChecklistItem(
    val id: String,
    val titleBn: String,
    val subtitleBn: String,
    val checked: Boolean = false,
)

fun defaultPreTradeChecklist(): List<PreTradeChecklistItem> = listOf(
    PreTradeChecklistItem(
        id = "candle_close",
        titleBn = "ক্যান্ডেল ক্লোজ কনফার্মেশন দেখেছি",
        subtitleBn = "চলমান ক্যান্ডেলের মাঝপথে তাড়াহুড়ো করে এন্ট্রি নেব না।",
    ),
    PreTradeChecklistItem(
        id = "risk_cap",
        titleBn = "ট্রেড অ্যামাউন্ট ব্যালেন্সের ১%–৩%",
        subtitleBn = "একটি ট্রেডে বড় রিস্ক বা অন্ধ Martingale ব্যবহার করব না।",
    ),
    PreTradeChecklistItem(
        id = "no_revenge",
        titleBn = "আগের লস রিকভারের তাড়াহুড়ো নেই",
        subtitleBn = "মাথা ঠান্ডা রেখে শুধু সেটআপ মিললেই এন্ট্রি নেব।",
    ),
    PreTradeChecklistItem(
        id = "clean_market",
        titleBn = "চার্ট Doji বা অতিরিক্ত চপি নয়",
        subtitleBn = "ছোট ছোট লম্বা উইকযুক্ত ঝুঁকিপূর্ণ মার্কেট এড়িয়ে চলছি।",
    ),
    PreTradeChecklistItem(
        id = "daily_limit",
        titleBn = "আজকের ডেইলি লস লিমিটের ভেতরে আছি",
        subtitleBn = "ডেইলি স্টপ-লস ছুঁয়ে গেলে আজকের জন্য ট্রেড বন্ধ করব।",
    ),
)

data class PairWinRateStat(
    val symbol: String,
    val wins: Int,
    val losses: Int,
    val pending: Int,
    val total: Int,
    val winRatePct: Int,
)

data class TimeframeWinRateStat(
    val timeframeCode: String,
    val wins: Int,
    val losses: Int,
    val pending: Int,
    val total: Int,
    val winRatePct: Int,
)

data class HistoryAnalytics(
    val byPair: List<PairWinRateStat>,
    val byTimeframe: List<TimeframeWinRateStat>,
    val currentLossStreak: Int,
    val bestPairSymbol: String?,
    val riskiestPairSymbol: String?,
)

fun computeHistoryAnalytics(history: List<TrackedSignalRecord>): HistoryAnalytics {
    val byPair = history
        .groupBy { it.marketSymbol }
        .map { (symbol, list) ->
            val wins = list.count { it.status == TradeStatus.WIN }
            val losses = list.count { it.status == TradeStatus.LOSS }
            val pending = list.count { it.status == TradeStatus.PENDING }
            val settled = wins + losses
            PairWinRateStat(
                symbol = symbol,
                wins = wins,
                losses = losses,
                pending = pending,
                total = list.size,
                winRatePct = if (settled > 0) ((wins * 100f) / settled).toInt() else 0,
            )
        }
        .sortedWith(compareByDescending<PairWinRateStat> { it.winRatePct }.thenByDescending { it.total })

    val tfOrder = TimeframeOption.entries.mapIndexed { idx, tf -> tf.code to idx }.toMap()
    val byTimeframe = history
        .groupBy { it.timeframeCode }
        .map { (code, list) ->
            val wins = list.count { it.status == TradeStatus.WIN }
            val losses = list.count { it.status == TradeStatus.LOSS }
            val pending = list.count { it.status == TradeStatus.PENDING }
            val settled = wins + losses
            TimeframeWinRateStat(
                timeframeCode = code,
                wins = wins,
                losses = losses,
                pending = pending,
                total = list.size,
                winRatePct = if (settled > 0) ((wins * 100f) / settled).toInt() else 0,
            )
        }
        .sortedBy { tfOrder[it.timeframeCode] ?: 99 }

    // Count consecutive latest LOSS outcomes (ignoring PENDING/DRAW in between)
    var lossStreak = 0
    for (rec in history.sortedByDescending { it.openedAtMs }) {
        when (rec.status) {
            TradeStatus.LOSS -> lossStreak++
            TradeStatus.WIN -> break
            TradeStatus.PENDING, TradeStatus.DRAW -> continue
        }
    }

    val settledPairs = byPair.filter { (it.wins + it.losses) >= 2 }
    val bestPair = settledPairs.maxByOrNull { it.winRatePct }?.symbol
    val riskiestPair = settledPairs.minByOrNull { it.winRatePct }?.takeIf { it.winRatePct < 50 }?.symbol

    return HistoryAnalytics(
        byPair = byPair,
        byTimeframe = byTimeframe,
        currentLossStreak = lossStreak,
        bestPairSymbol = bestPair,
        riskiestPairSymbol = riskiestPair,
    )
}
