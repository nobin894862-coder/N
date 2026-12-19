package com.example

import com.example.core.AnalysisEngine
import com.example.core.Indicators
import com.example.core.Outcome
import com.example.core.PendingTrade
import com.example.core.Regime
import com.example.core.RiskGuard
import com.example.core.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TradingEngineTest {

    @Test
    fun indicators_computeEmaAndRsiCorrectly() {
        val uptrend = List(30) { 2600.0 + it * 1.5 }
        val e9 = Indicators.ema(uptrend, 9)
        val e21 = Indicators.ema(uptrend, 21)
        assertTrue("EMA9 should lead EMA21 in uptrend", e9 > e21)
        assertEquals(100.0, Indicators.rsi(uptrend, 14), 0.001)
    }

    @Test
    fun regimeDetection_flagsHighVolAndLowLiquidity() {
        assertEquals(Regime.LOW_LIQUIDITY, AnalysisEngine.detectRegime(listOf(2600.0, 2601.0)))
        val spike = List(15) { i -> if (i % 2 == 0) 2600.0 else 2700.0 }
        assertEquals(Regime.HIGH_VOL_SPIKE, AnalysisEngine.detectRegime(spike))
        val stale = List(25) { 2600.0 + it * 0.1 }
        assertEquals(Regime.LOW_LIQUIDITY, AnalysisEngine.detectRegime(stale, isOtcStale = true))
    }

    @Test
    fun riskGuard_enforcesCooldownAndDailyCap() {
        val guard = RiskGuard(cooldownSec = 180, maxDailySignals = 2)
        val t0 = 1_000_000L
        assertTrue(guard.allow("XAUUSD", t0).first)
        guard.record("XAUUSD", t0)
        assertFalse(guard.allow("XAUUSD", t0 + 60_000L).first)
        assertEquals("COOLDOWN_ACTIVE", guard.allow("XAUUSD", t0 + 60_000L).second)
        assertTrue(guard.allow("XAUUSD", t0 + 185_000L).first)
        guard.record("XAUUSD", t0 + 185_000L)
        assertEquals("DAILY_CAP_REACHED", guard.allow("XAUUSD", t0 + 400_000L).second)
    }

    @Test
    fun evaluatePendingTrades_resolvesWinLossAndExpiry() {
        val now = 10_000_000L
        val buyWin = PendingTrade("T1", "XAUUSD", Side.BUY, 2600.0, tp = 2610.0, sl = 2590.0, openedAtMs = now - 10_000, expiresAtMs = now + 60_000)
        val sellLoss = PendingTrade("T2", "XAUUSD", Side.SELL, 2600.0, tp = 2590.0, sl = 2610.0, openedAtMs = now - 10_000, expiresAtMs = now + 60_000)
        val expired = PendingTrade("T3", "XAUUSD", Side.BUY, 2600.0, tp = 2650.0, sl = 2550.0, openedAtMs = now - 100_000, expiresAtMs = now - 1_000)

        val result = AnalysisEngine.evaluatePendingTrades(
            listOf(buyWin, sellLoss, expired),
            mapOf("XAUUSD" to 2612.0),
            nowMs = now,
        )
        assertEquals(Outcome.WIN, result[0].outcome)
        assertEquals(Outcome.LOSS, result[1].outcome)
        assertEquals(Outcome.EXPIRED, result[2].outcome)
    }
}
