package com.example.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object MathIndicators {

    fun sma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val result = MutableList(values.size) { values[0] }
        var sum = 0.0
        for (i in values.indices) {
            sum += values[i]
            if (i >= period) sum -= values[i - period]
            val count = min(i + 1, period)
            result[i] = sum / count
        }
        return result
    }

    fun ema(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val k = 2.0 / (period + 1.0)
        val result = MutableList(values.size) { values[0] }
        var prev = values[0]
        result[0] = prev
        for (i in 1 until values.size) {
            prev = values[i] * k + prev * (1.0 - k)
            result[i] = prev
        }
        return result
    }

    fun wma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val result = MutableList(values.size) { values[0] }
        for (i in values.indices) {
            val start = max(0, i - period + 1)
            var weightSum = 0.0
            var total = 0.0
            var w = 1.0
            for (j in start..i) {
                total += values[j] * w
                weightSum += w
                w += 1.0
            }
            result[i] = if (weightSum > 0) total / weightSum else values[i]
        }
        return result
    }

    fun rsi(closes: List<Double>, period: Int = 14): Double {
        if (closes.size <= period) return 50.0
        var gain = 0.0
        var loss = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gain += diff else loss -= diff
        }
        var avgGain = gain / period
        var avgLoss = loss / period
        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val g = if (diff > 0) diff else 0.0
            val l = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + g) / period
            avgLoss = (avgLoss * (period - 1) + l) / period
        }
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    fun rsiSeries(closes: List<Double>, period: Int = 14): List<Double> {
        if (closes.size < 2) return List(closes.size) { 50.0 }
        val out = MutableList(closes.size) { 50.0 }
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1 until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val g = max(diff, 0.0)
            val l = max(-diff, 0.0)
            if (i <= period) {
                avgGain += g / period
                avgLoss += l / period
            } else {
                avgGain = (avgGain * (period - 1) + g) / period
                avgLoss = (avgLoss * (period - 1) + l) / period
            }
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }

    data class MacdValue(val macd: Double, val signal: Double, val histogram: Double, val prevHistogram: Double)

    fun macd(closes: List<Double>, fast: Int = 12, slow: Int = 26, signalPeriod: Int = 9): MacdValue {
        if (closes.size < 3) return MacdValue(0.0, 0.0, 0.0, 0.0)
        val emaFast = ema(closes, fast)
        val emaSlow = ema(closes, slow)
        val line = emaFast.indices.map { emaFast[it] - emaSlow[it] }
        val sig = ema(line, signalPeriod)
        val n = closes.lastIndex
        val hist = line[n] - sig[n]
        val prevHist = if (n > 0) line[n - 1] - sig[n - 1] else hist
        return MacdValue(line[n], sig[n], hist, prevHist)
    }

    data class StochasticValue(val k: Double, val d: Double, val prevK: Double, val prevD: Double)

    fun stochastic(candles: List<Candle>, kPeriod: Int = 14, dPeriod: Int = 3): StochasticValue {
        if (candles.size < 5) return StochasticValue(50.0, 50.0, 50.0, 50.0)
        val kSeries = MutableList(candles.size) { 50.0 }
        for (i in candles.indices) {
            val start = max(0, i - kPeriod + 1)
            val slice = candles.subList(start, i + 1)
            val hh = slice.maxOf { it.high }
            val ll = slice.minOf { it.low }
            kSeries[i] = if (hh - ll > 1e-12) ((candles[i].close - ll) / (hh - ll)) * 100.0 else 50.0
        }
        val dSeries = sma(kSeries, dPeriod)
        val n = candles.lastIndex
        return StochasticValue(kSeries[n], dSeries[n], kSeries[max(0, n - 1)], dSeries[max(0, n - 1)])
    }

    data class BollingerValue(val upper: Double, val mid: Double, val lower: Double, val bandwidthPct: Double)

    fun bollinger(closes: List<Double>, period: Int = 20, mult: Double = 2.0): BollingerValue {
        if (closes.isEmpty()) return BollingerValue(0.0, 0.0, 0.0, 0.0)
        val slice = closes.takeLast(min(closes.size, period))
        val mean = slice.average()
        val variance = slice.map { (it - mean).pow(2) }.average()
        val std = sqrt(variance)
        val upper = mean + mult * std
        val lower = mean - mult * std
        val bw = if (mean != 0.0) ((upper - lower) / mean) * 100.0 else 0.0
        return BollingerValue(upper, mean, lower, bw)
    }

    fun atr(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size < 2) return 0.0
        val trs = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val c = candles[i]
            val prevClose = candles[i - 1].close
            val tr = max(c.high - c.low, max(abs(c.high - prevClose), abs(c.low - prevClose)))
            trs.add(tr)
        }
        return trs.takeLast(min(trs.size, period)).average()
    }

    data class AdxValue(val adx: Double, val plusDi: Double, val minusDi: Double)

    fun adx(candles: List<Candle>, period: Int = 14): AdxValue {
        if (candles.size < period + 2) return AdxValue(20.0, 20.0, 20.0)
        var plusDmSum = 0.0
        var minusDmSum = 0.0
        var trSum = 0.0
        val start = max(1, candles.size - period)
        for (i in start until candles.size) {
            val up = candles[i].high - candles[i - 1].high
            val down = candles[i - 1].low - candles[i].low
            plusDmSum += if (up > down && up > 0) up else 0.0
            minusDmSum += if (down > up && down > 0) down else 0.0
            trSum += max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - candles[i - 1].close), abs(candles[i].low - candles[i - 1].close)),
            )
        }
        if (trSum <= 1e-12) return AdxValue(18.0, 18.0, 18.0)
        val plusDi = (plusDmSum / trSum) * 100.0
        val minusDi = (minusDmSum / trSum) * 100.0
        val sumDi = plusDi + minusDi
        val dx = if (sumDi > 0) (abs(plusDi - minusDi) / sumDi) * 100.0 else 0.0
        return AdxValue(dx.coerceIn(0.0, 100.0), plusDi, minusDi)
    }

    fun cci(candles: List<Candle>, period: Int = 20): Double {
        if (candles.size < 3) return 0.0
        val slice = candles.takeLast(min(candles.size, period))
        val tps = slice.map { (it.high + it.low + it.close) / 3.0 }
        val mean = tps.average()
        val md = tps.map { abs(it - mean) }.average()
        if (md <= 1e-12) return 0.0
        return (tps.last() - mean) / (0.015 * md)
    }

    fun williamsR(candles: List<Candle>, period: Int = 14): Double {
        if (candles.isEmpty()) return -50.0
        val slice = candles.takeLast(min(candles.size, period))
        val hh = slice.maxOf { it.high }
        val ll = slice.minOf { it.low }
        if (hh - ll <= 1e-12) return -50.0
        return ((hh - candles.last().close) / (hh - ll)) * -100.0
    }

    fun roc(closes: List<Double>, period: Int = 10): Double {
        if (closes.size <= period) return 0.0
        val old = closes[closes.size - 1 - period]
        if (old == 0.0) return 0.0
        return ((closes.last() - old) / old) * 100.0
    }

    fun vwap(candles: List<Candle>): Double {
        if (candles.isEmpty()) return 0.0
        val slice = candles.takeLast(min(candles.size, 30))
        var pv = 0.0
        var v = 0.0
        slice.forEach { c ->
            val tp = (c.high + c.low + c.close) / 3.0
            val vol = max(c.volume, 1.0)
            pv += tp * vol
            v += vol
        }
        return if (v > 0.0) pv / v else candles.last().close
    }

    fun obvTrend(candles: List<Candle>): Double {
        if (candles.size < 6) return 0.0
        val obv = mutableListOf(0.0)
        for (i in 1 until candles.size) {
            val vol = max(candles[i].volume, 1.0)
            val prev = obv.last()
            obv.add(
                when {
                    candles[i].close > candles[i - 1].close -> prev + vol
                    candles[i].close < candles[i - 1].close -> prev - vol
                    else -> prev
                },
            )
        }
        val recent = obv.takeLast(5).average()
        val older = obv.dropLast(5).takeLast(5).ifEmpty { listOf(recent) }.average()
        return recent - older
    }
}
