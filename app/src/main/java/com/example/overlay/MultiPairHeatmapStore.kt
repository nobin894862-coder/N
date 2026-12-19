package com.example.overlay

import com.example.core.SignalDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MultiPairHeatmapEntry(
    val pairSymbol: String,
    val direction: SignalDirection,
    val winRatePct: Int,
    val payoutPct: Int?,
    val entryPriceText: String,
    val smcStructureCode: String,
    val pushState: CandlePushState,
    val matchedProCount: Int,
    val freshSlotCount: Int,
    val devilsVetoed: Boolean,
    val heatScore: Int,
    val lastScannedAtMs: Long,
) {
    val gradeLabelBn: String
        get() = when {
            devilsVetoed -> "TRAP / অপেক্ষা"
            direction == SignalDirection.CALL_BUY && heatScore >= 72 -> "🔥 HOT BUY"
            direction == SignalDirection.PUT_SELL && heatScore >= 72 -> "🔥 HOT SELL"
            direction == SignalDirection.CALL_BUY -> "▲ BUY (মাঝারি)"
            direction == SignalDirection.PUT_SELL -> "▼ SELL (মাঝারি)"
            else -> "● WAIT"
        }

    fun ageLabelBn(nowMs: Long = System.currentTimeMillis()): String {
        val sec = ((nowMs - lastScannedAtMs) / 1000L).coerceAtLeast(0L)
        return when {
            sec < 60L -> "${sec}সে আগে"
            sec < 3600L -> "${sec / 60L}মি আগে"
            else -> "${sec / 3600L}ঘ আগে"
        }
    }
}

/**
 * Tracks every live broker pair observed by ScreenScanOverlayService and ranks them
 * as a real-time Multi-Pair Heatmap so traders can quickly pick the cleanest A+ chart.
 */
object MultiPairHeatmapStore {
    private const val MAX_PAIRS = 16
    private val _entries = MutableStateFlow<List<MultiPairHeatmapEntry>>(emptyList())
    val entries: StateFlow<List<MultiPairHeatmapEntry>> = _entries.asStateFlow()

    fun record(snapshot: LiveScanSnapshot) {
        val sym = snapshot.pairSymbol.trim().uppercase()
        if (sym.isBlank() || sym == "লাইভ চার্ট" || sym == "UNKNOWN") return

        val now = System.currentTimeMillis()
        val freshCount = snapshot.slots.values.count { it.isFresh(now) }
        val payoutScore = when {
            snapshot.payoutPct == null -> 4
            snapshot.payoutPct >= 88 -> 12
            snapshot.payoutPct >= 80 -> 8
            else -> -18
        }
        val pushBonus = when (snapshot.pushState) {
            CandlePushState.BUYER_PUSH_UP -> if (snapshot.direction == SignalDirection.CALL_BUY) 10 else -8
            CandlePushState.SELLER_PUSH_DOWN -> if (snapshot.direction == SignalDirection.PUT_SELL) 10 else -8
            CandlePushState.EXHAUSTION_TRAP -> -12
            CandlePushState.NEUTRAL_FLOW -> 0
        }
        val vetoPenalty = if (snapshot.devilsVetoed) -30 else 0
        val base = snapshot.winRatePct
        val mtfBonus = freshCount * 4
        val proBonus = (snapshot.matchedProCount.coerceAtMost(5)) * 3
        val heatScore = (base * 0.65f + payoutScore + pushBonus + mtfBonus + proBonus + vetoPenalty)
            .toInt()
            .coerceIn(0, 100)

        val updated = MultiPairHeatmapEntry(
            pairSymbol = sym,
            direction = snapshot.direction,
            winRatePct = snapshot.winRatePct,
            payoutPct = snapshot.payoutPct,
            entryPriceText = snapshot.entryPriceText,
            smcStructureCode = snapshot.smcStructureCode,
            pushState = snapshot.pushState,
            matchedProCount = snapshot.matchedProCount,
            freshSlotCount = freshCount,
            devilsVetoed = snapshot.devilsVetoed,
            heatScore = heatScore,
            lastScannedAtMs = now,
        )

        val current = _entries.value.toMutableList()
        current.removeAll { it.pairSymbol == sym }
        current.add(0, updated)
        _entries.value = current
            .sortedWith(
                compareByDescending<MultiPairHeatmapEntry> {
                    it.direction != SignalDirection.WAIT_HOLD && !it.devilsVetoed
                }.thenByDescending { it.heatScore }
                    .thenByDescending { it.lastScannedAtMs },
            )
            .take(MAX_PAIRS)
    }

    fun clear() {
        _entries.value = emptyList()
    }
}
