package com.example.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object Strategies30 {

    val catalog: List<StrategyCatalogItem> = listOf(
        // 1-5: Trend & Moving Averages
        StrategyCatalogItem(1, "EMA_9_21", "EMA 9/21 Crossover", "EMA 9/21 ক্রসওভার", StrategyCategory.TREND, "দ্রুত EMA 9 ধীর EMA 21 কে উপরে বা নিচে ক্রস করলে ট্রেন্ড পরিবর্তন নির্দেশ করে।", "M1–M15", "হাই ট্রেন্ডিং"),
        StrategyCatalogItem(2, "EMA_21_50", "EMA 21/50 Golden Flow", "EMA 21/50 ট্রেন্ড ফ্লো", StrategyCategory.TREND, "মাঝারি মেয়াদী প্রাইস মোমেন্টাম ও ইনস্টিটিউশনাল ডিরেকশন যাচাই করে।", "M5–H1", "খুব নির্ভরযোগ্য"),
        StrategyCatalogItem(3, "SMA_20_50", "SMA 20/50 Alignment", "SMA 20/50 অ্যালাইনমেন্ট", StrategyCategory.TREND, "সাধারণ মুভিং এভারেজের অবস্থান দেখে আসল মার্কেট ট্রেন্ড শনাক্ত করে।", "M5–H1", "স্থিতিশীল"),
        StrategyCatalogItem(4, "WMA_TREND", "Weighted MA Ribbon", "WMA ওয়েটেড রিবন", StrategyCategory.TREND, "সাম্প্রতিক ক্যান্ডেলকে বেশি গুরুত্ব দিয়ে দ্রুত রিভার্সাল ও কন্টিনিউয়েশন ধরে।", "M1–M5", "ফাস্ট এন্ট্রি"),
        StrategyCatalogItem(5, "SUPERTREND", "SuperTrend ATR Band", "সুপারট্রেন্ড ATR সিগন্যাল", StrategyCategory.TREND, "ATR ভোলাটিলিটি ব্যান্ডের উপরে বা নিচে ক্লোজ দেখে সুস্পষ্ট ডিরেকশন দেয়।", "M3–H1", "প্রো ফেভারিট"),

        // 6-10: Momentum & Oscillators
        StrategyCatalogItem(6, "RSI_14", "RSI 14 Zone Signal", "RSI 14 ওভারবট/ওভারসোল্ড", StrategyCategory.MOMENTUM, "RSI ৩০-এর নিচে হলে বাই রিভার্সাল এবং ৭০-এর উপরে হলে সেল চাপ শনাক্ত করে।", "M1–M30", "রিভার্সাল প্রো"),
        StrategyCatalogItem(7, "RSI_7_SCALP", "RSI 7 Fast Scalp", "RSI 7 ফাস্ট স্ক্যাল্পিং", StrategyCategory.MOMENTUM, "ছোট টাইমফ্রেমে অতি দ্রুত এক্সহাসশন ও বাউন্স পয়েন্ট চিহ্নিত করে।", "M1–M3", "বাইনারি স্ক্যাল্প"),
        StrategyCatalogItem(8, "MACD_CROSS", "MACD Histogram Shift", "MACD হিস্টোগ্রাম ক্রস", StrategyCategory.MOMENTUM, "MACD ও Signal লাইনের ক্রস ও হিস্টোগ্রাম ডিরেকশন দিয়ে মোমেন্টাম নিশ্চিত করে।", "M5–H1", "হাই কনফ্লুয়েন্স"),
        StrategyCatalogItem(9, "STOCH_KD", "Stochastic %K/%D Cross", "স্টকাস্টিক %K/%D ক্রস", StrategyCategory.MOMENTUM, "২০-এর নিচে গোল্ডেন ক্রস ও ৮০-এর উপরে ডেথ ক্রস ধরে সঠিক এন্ট্রি টাইমিং দেয়।", "M1–M15", "সুপার অ্যাকুরেট"),
        StrategyCatalogItem(10, "CCI_20", "CCI 20 Breakout", "CCI 20 মোমেন্টাম জোন", StrategyCategory.MOMENTUM, "কমোডিটি চ্যানেল ইনডেক্স ±100 এর বাইরে গেলে শক্তিশালী এক্সট্রিম চাপ নির্দেশ করে।", "M5–M30", "ব্রেকআউট ও রিভার্স"),

        // 11-15: Price Action & Candlesticks
        StrategyCatalogItem(11, "ENGULFING", "Engulfing Candle Pattern", "এনগালফিং ক্যান্ডেল প্যাটার্ন", StrategyCategory.PRICE_ACTION, "পূর্ববর্তী ক্যান্ডেলকে সম্পূর্ণ ঢেকে ফেলা বড় ক্যান্ডেল শক্তিশালী রিভার্সাল সিগন্যাল।", "M1–H1", "টপ প্রাইস অ্যাকশন"),
        StrategyCatalogItem(12, "PINBAR", "Pin Bar / Hammer Rejection", "পিন বার ও হ্যামার রিজেকশন", StrategyCategory.PRICE_ACTION, "লম্বা উইক (বডির ২x+) মার্কেটে বায়ার বা সেলার রিজেকশন প্রমাণ করে।", "M1–M30", "উচ্চ এক্যুরেসি"),
        StrategyCatalogItem(13, "THREE_SOLDIERS", "3-Candle Momentum Run", "৩-ক্যান্ডেল মোমেন্টাম রান", StrategyCategory.PRICE_ACTION, "টানা ৩টি শক্তিশালী একই রঙের ক্যান্ডেল ক্লোজ প্রবণতা জোরদার করে।", "M1–M15", "ফলো-থ্রু"),
        StrategyCatalogItem(14, "DOJI_CONFIRM", "Doji Reversal Confirm", "ডোজি রিভার্সাল কনফার্ম", StrategyCategory.PRICE_ACTION, "সিদ্ধান্তহীন ডোজির পর নিশ্চিত ক্লোজ ক্যান্ডেল রিভার্সাল ডিরেকশন দেয়।", "M3–H1", "সেফ এন্ট্রি"),
        StrategyCatalogItem(15, "INSIDE_BAR", "Inside Bar Breakout", "ইনসাইড বার ব্রেকআউট", StrategyCategory.PRICE_ACTION, "মাদার বারের ভেতর সংকোচনের পর ব্রেকআউট ক্লোজ বড় মুভমেন্টের ইঙ্গিত।", "M5–H1", "এক্সপ্লোসিভ মুভ"),

        // 16-20: Smart Money (ICT / SMC)
        StrategyCatalogItem(16, "FVG_SMC", "Fair Value Gap (FVG)", "ফেয়ার ভ্যালু গ্যাপ (FVG)", StrategyCategory.SMART_MONEY, "৩-ক্যান্ডেলের দ্রুত ইমব্যালেন্স জোন ইনস্টিটিউশনাল প্রাইস ম্যাগনেট হিসেবে কাজ করে।", "M5–H1", "SMC প্রো"),
        StrategyCatalogItem(17, "LIQ_SWEEP", "Liquidity Sweep Trap", "লিকুইডিটি সুইপ ট্র্যাপ", StrategyCategory.SMART_MONEY, "সাম্প্রতিক হাই/লো সুইপ করে ভেতরে ক্লোজ হলে স্মার্ট মানি রিভার্সাল বোঝায়।", "M1–M30", "হাই রিওয়ার্ড"),
        StrategyCatalogItem(18, "ORDER_BLOCK", "Order Block Reaction", "অর্ডার ব্লক রিঅ্যাকশন", StrategyCategory.SMART_MONEY, "বড় ব্রেকআউটের আগের বিপরীত ক্যান্ডেল জোনে প্রাইস রিঅ্যাক্ট করছে কি না দেখে।", "M5–H1", "ইনস্টিটিউশনাল"),
        StrategyCatalogItem(19, "BOS_STRUCT", "Break of Structure (BOS)", "ব্রেক অফ স্ট্রাকচার (BOS)", StrategyCategory.SMART_MONEY, "আগের সুইং হাই বা সুইং লো ভেঙে ক্লোজ হলে মূল ট্রেন্ড কনফার্ম করে।", "M5–H1", "স্ট্রাকচার কোর"),
        StrategyCatalogItem(20, "FIB_GOLDEN", "Fibonacci 0.618 Zone", "ফিবোনাচি ০.৬১৮ গোল্ডেন জোন", StrategyCategory.SMART_MONEY, "রিট্রেসমেন্টে ৫০%–৬১.৮% জোনে বাউন্স পেলে প্রো পুলব্যাক এন্ট্রি দেয়।", "M5–H1", "স্নাইপার এন্ট্রি"),

        // 21-25: Volatility & Volume
        StrategyCatalogItem(21, "BB_BOUNCE", "Bollinger Band Reversion", "বলিঞ্জার ব্যান্ড বাউন্স", StrategyCategory.VOLATILITY, "আপার/লোয়ার ব্যান্ডের বাইরে প্রাইস গেলে গড়ে ফিরে আসার সম্ভাবনা যাচাই করে।", "M1–M15", "রেঞ্জ মার্কেট সেরা"),
        StrategyCatalogItem(22, "BB_SQUEEZE", "Bollinger Squeeze Break", "বলিঞ্জার স্কুইজ ব্রেকআউট", StrategyCategory.VOLATILITY, "ব্যান্ড সংকুচিত হয়ে হঠাৎ ব্রেকআউট হলে নতুন ট্রেন্ডের শুরু নির্দেশ করে।", "M5–H1", "ট্রেন্ড স্টার্টার"),
        StrategyCatalogItem(23, "KELTNER_CH", "Keltner Channel Trend", "কেল্টনার চ্যানেল ট্রেন্ড", StrategyCategory.VOLATILITY, "EMA + ATR চ্যানেলের ক্লোজ পজিশন দেখে ভোলাটিলিটি ট্রেন্ড নির্ণয় করে।", "M5–M30", "স্মুথ ট্রেন্ড"),
        StrategyCatalogItem(24, "VWAP_FLOW", "VWAP Institutional Bias", "VWAP ভলিউম বায়াস", StrategyCategory.VOLATILITY, "ভলিউম ওয়েটেড গড় প্রাইসের উপরে বায়ার এবং নিচে সেলার আধিপত্য ধরে।", "M1–M30", "ডে-ট্রেডিং স্ট্যান্ডার্ড"),
        StrategyCatalogItem(25, "OBV_PRESS", "OBV Volume Pressure", "OBV ভলিউম প্রেসার", StrategyCategory.VOLATILITY, "অন-ব্যালেন্স ভলিউম বাড়লে বায়ারদের আসল টাকা ঢুকছে বলে ধরে নেয়।", "M5–H1", "ফেকি আউট ফিল্টার"),

        // 26-30: Advanced / Divergence & Levels
        StrategyCatalogItem(26, "ADX_DMI", "ADX + DMI Trend Power", "ADX + DMI ট্রেন্ড শক্তি", StrategyCategory.ADVANCED, "+DI বনাম -DI ক্রস এবং ADX শক্তি দেখে শুধু শক্তিশালী ট্রেন্ডে ভোট দেয়।", "M5–H1", "চপ ফিল্টার"),
        StrategyCatalogItem(27, "WILLIAMS_R", "Williams %R Extreme", "উইলিয়ামস %R এক্সট্রিম", StrategyCategory.ADVANCED, "-৮০ এর নিচে ওভারসোল্ড বাউন্স ও -২০ এর উপরে ওভারবট রিজেকশন ধরে।", "M1–M15", "কুইক টার্ন"),
        StrategyCatalogItem(28, "ROC_MOM", "Rate of Change (ROC)", "ROC প্রাইস ভেলোসিটি", StrategyCategory.ADVANCED, "নির্দিষ্ট সময়ে প্রাইস পরিবর্তনের গতি ও দিক পরিমাপ করে।", "M1–M15", "স্পিড চেক"),
        StrategyCatalogItem(29, "DONCHIAN", "Donchian 20 Breakout", "ডনচিয়ান ২০ চ্যানেল", StrategyCategory.ADVANCED, "গত ২০ ক্যান্ডেলের হাই/লো ব্রেকআউট ও রিজেকশন লেভেল চিহ্নিত করে।", "M5–H1", "টার্টল মেথড"),
        StrategyCatalogItem(30, "RSI_DIV", "RSI Swing Divergence", "RSI সুইং ডাইভারজেন্স", StrategyCategory.ADVANCED, "প্রাইস নতুন লো/হাই করলেও RSI বিপরীত দিকে ঘুরলে লুকানো রিভার্সাল ধরে।", "M5–H1", "হাইডেন জেম"),
    )

    data class EngineEvaluation(
        val votes: List<StrategyVoteItem>,
        val technicals: TechnicalSummary,
    )

    fun evaluateAll(candles: List<Candle>): EngineEvaluation {
        val safeCandles = if (candles.size >= 10) candles else padCandles(candles)
        val closes = safeCandles.map { it.close }
        val last = safeCandles.last()
        val prev = safeCandles[safeCandles.lastIndex - 1]
        val prev2 = safeCandles[safeCandles.lastIndex - 2]

        val ema9S = MathIndicators.ema(closes, 9)
        val ema21S = MathIndicators.ema(closes, 21)
        val ema50S = MathIndicators.ema(closes, 50)
        val sma20S = MathIndicators.sma(closes, 20)
        val sma50S = MathIndicators.sma(closes, 50)
        val wma9S = MathIndicators.wma(closes, 9)
        val wma21S = MathIndicators.wma(closes, 21)

        val n = closes.lastIndex
        val ema9 = ema9S[n]
        val ema21 = ema21S[n]
        val ema50 = ema50S[n]
        val rsi14 = MathIndicators.rsi(closes, 14)
        val rsi7 = MathIndicators.rsi(closes, 7)
        val rsiSeries = MathIndicators.rsiSeries(closes, 14)
        val macd = MathIndicators.macd(closes)
        val stoch = MathIndicators.stochastic(safeCandles)
        val bb = MathIndicators.bollinger(closes)
        val atr = MathIndicators.atr(safeCandles, 14).let { if (it <= 1e-12) last.close * 0.001 else it }
        val adx = MathIndicators.adx(safeCandles, 14)
        val cci = MathIndicators.cci(safeCandles, 20)
        val willR = MathIndicators.williamsR(safeCandles, 14)
        val roc = MathIndicators.roc(closes, 8)
        val vwap = MathIndicators.vwap(safeCandles)
        val obvDelta = MathIndicators.obvTrend(safeCandles)

        val recent20 = safeCandles.takeLast(min(20, safeCandles.size))
        val rawSupport = recent20.minOf { it.low }
        val rawResistance = recent20.maxOf { it.high }
        val minSpread = atr.coerceAtLeast(last.close * 0.0005)
        val support = if (rawResistance - rawSupport < minSpread * 0.3) last.close - minSpread else rawSupport
        val resistance = if (rawResistance - rawSupport < minSpread * 0.3) last.close + minSpread else rawResistance
        val range = max(resistance - support, minSpread)

        fun vote(
            id: Int,
            dir: SignalDirection,
            conf: Double,
            reason: String,
        ): StrategyVoteItem {
            val meta = catalog[id - 1]
            return StrategyVoteItem(
                id = meta.id,
                code = meta.code,
                name = meta.name,
                nameBn = meta.nameBn,
                category = meta.category,
                direction = dir,
                confidence = conf.coerceIn(0.30, 0.96),
                ruleSummaryBn = meta.descriptionBn,
                reasonBn = reason,
            )
        }

        val votes = mutableListOf<StrategyVoteItem>()

        // 1. EMA 9/21 Crossover
        votes += if (ema9 > ema21 && ema9S[n - 1] <= ema21S[n - 1]) {
            vote(1, SignalDirection.CALL_BUY, 0.88, "নতুন বুলিশ ক্রস: EMA 9 এখন EMA 21 এর উপরে")
        } else if (ema9 < ema21 && ema9S[n - 1] >= ema21S[n - 1]) {
            vote(1, SignalDirection.PUT_SELL, 0.88, "নতুন বিয়ারিশ ক্রস: EMA 9 এখন EMA 21 এর নিচে")
        } else if (ema9 > ema21) {
            vote(1, SignalDirection.CALL_BUY, 0.68, "EMA 9 > EMA 21 বুলিশ অ্যালাইনমেন্ট বজায় আছে")
        } else {
            vote(1, SignalDirection.PUT_SELL, 0.68, "EMA 9 < EMA 21 বিয়ারিশ চাপ বজায় আছে")
        }

        // 2. EMA 21/50 Flow
        votes += if (ema21 > ema50 && last.close > ema21) {
            vote(2, SignalDirection.CALL_BUY, 0.78, "প্রাইস EMA 21 ও 50 উভয়ের উপরে শক্তিশালী আপট্রেন্ড")
        } else if (ema21 < ema50 && last.close < ema21) {
            vote(2, SignalDirection.PUT_SELL, 0.78, "প্রাইস EMA 21 ও 50 এর নিচে স্পষ্ট ডাউনট্রেন্ড")
        } else {
            vote(2, SignalDirection.WAIT_HOLD, 0.45, "মাঝারি ট্রেন্ড মিশ্র — পুলব্যাক কনফার্মেশন বাকি")
        }

        // 3. SMA 20/50 Alignment
        votes += if (sma20S[n] > sma50S[n]) {
            vote(3, SignalDirection.CALL_BUY, 0.66, "SMA 20 > SMA 50 দীর্ঘ ট্রেন্ড পজিটিভ")
        } else if (sma20S[n] < sma50S[n]) {
            vote(3, SignalDirection.PUT_SELL, 0.66, "SMA 20 < SMA 50 দীর্ঘ ট্রেন্ড নেগেটিভ")
        } else {
            vote(3, SignalDirection.WAIT_HOLD, 0.40, "SMA লাইন সমান্তরাল — রেঞ্জ মার্কেট")
        }

        // 4. WMA Ribbon
        votes += if (wma9S[n] > wma21S[n] && last.close > wma9S[n]) {
            vote(4, SignalDirection.CALL_BUY, 0.74, "WMA রিবন দ্রুত আপওয়ার্ড মোমেন্টাম দেখাচ্ছে")
        } else if (wma9S[n] < wma21S[n] && last.close < wma9S[n]) {
            vote(4, SignalDirection.PUT_SELL, 0.74, "WMA রিবন দ্রুত ডাউনওয়ার্ড প্রেসার দেখাচ্ছে")
        } else {
            vote(4, SignalDirection.WAIT_HOLD, 0.42, "WMA রিবনে সংকোচন চলছে")
        }

        // 5. SuperTrend ATR Band
        val stMid = (last.high + last.low) / 2.0
        val stLower = stMid - atr * 1.4
        val stUpper = stMid + atr * 1.4
        votes += if (last.close > sma20S[n] + atr * 0.15 && prev.close >= stLower) {
            vote(5, SignalDirection.CALL_BUY, 0.80, "সুপারট্রেন্ড সবুজ জোন: বায়ার কন্ট্রোল")
        } else if (last.close < sma20S[n] - atr * 0.15 && prev.close <= stUpper) {
            vote(5, SignalDirection.PUT_SELL, 0.80, "সুপারট্রেন্ড লাল জোন: সেলার কন্ট্রোল")
        } else {
            vote(5, SignalDirection.WAIT_HOLD, 0.46, "ATR ব্যান্ডের মাঝে সাইডওয়েজ প্রাইস")
        }

        // 6. RSI 14
        votes += when {
            rsi14 <= 32.0 -> vote(6, SignalDirection.CALL_BUY, 0.84, "RSI %.1f ওভারসোল্ড — বাউন্স আপ সম্ভাবনা".format(rsi14))
            rsi14 >= 68.0 -> vote(6, SignalDirection.PUT_SELL, 0.84, "RSI %.1f ওভারবট — রিজেকশন ডাউন সম্ভাবনা".format(rsi14))
            rsi14 > 54.0 -> vote(6, SignalDirection.CALL_BUY, 0.60, "RSI %.1f বুলিশ মোমেন্টাম জোনে".format(rsi14))
            rsi14 < 46.0 -> vote(6, SignalDirection.PUT_SELL, 0.60, "RSI %.1f বিয়ারিশ মোমেন্টাম জোনে".format(rsi14))
            else -> vote(6, SignalDirection.WAIT_HOLD, 0.44, "RSI %.1f নিউট্রাল ৫০ জোনে".format(rsi14))
        }

        // 7. RSI 7 Fast Scalp
        votes += when {
            rsi7 <= 25.0 -> vote(7, SignalDirection.CALL_BUY, 0.82, "ফাস্ট RSI(7)=%.1f অতি-বিক্রি, কুইক আপ বাউন্স".format(rsi7))
            rsi7 >= 75.0 -> vote(7, SignalDirection.PUT_SELL, 0.82, "ফাস্ট RSI(7)=%.1f অতি-ক্রয়, কুইক ডাউন রিভার্স".format(rsi7))
            rsi7 > 55.0 -> vote(7, SignalDirection.CALL_BUY, 0.57, "RSI(7) স্বল্পমেয়াদে পজিটিভ")
            rsi7 < 45.0 -> vote(7, SignalDirection.PUT_SELL, 0.57, "RSI(7) স্বল্পমেয়াদে নেগেটিভ")
            else -> vote(7, SignalDirection.WAIT_HOLD, 0.42, "ফাস্ট RSI(7) ভারসাম্যে আছে")
        }

        // 8. MACD Histogram Shift
        votes += when {
            macd.histogram > 0 && macd.histogram >= macd.prevHistogram -> vote(8, SignalDirection.CALL_BUY, 0.78, "MACD পজিটিভ ও হিস্টোগ্রাম বাড়ছে")
            macd.histogram < 0 && macd.histogram <= macd.prevHistogram -> vote(8, SignalDirection.PUT_SELL, 0.78, "MACD নেগেটিভ ও ডাউনওয়ার্ড প্রেসার বাড়ছে")
            macd.histogram > macd.prevHistogram -> vote(8, SignalDirection.CALL_BUY, 0.62, "MACD হিস্টোগ্রাম ঘুরে উপরে উঠছে")
            else -> vote(8, SignalDirection.PUT_SELL, 0.62, "MACD হিস্টোগ্রাম দুর্বল হয়ে নিচে নামছে")
        }

        // 9. Stochastic %K/%D
        votes += when {
            stoch.k < 25.0 && stoch.k > stoch.d -> vote(9, SignalDirection.CALL_BUY, 0.85, "ওভারসোল্ড জোনে স্টকাস্টিক বুলিশ ক্রস (%%K=%.0f)".format(stoch.k))
            stoch.k > 75.0 && stoch.k < stoch.d -> vote(9, SignalDirection.PUT_SELL, 0.85, "ওভারবট জোনে স্টকাস্টিক বিয়ারিশ ক্রস (%%K=%.0f)".format(stoch.k))
            stoch.k > stoch.d -> vote(9, SignalDirection.CALL_BUY, 0.60, "স্টকাস্টিক %%K > %%D পজিটিভ ক্রস")
            stoch.k < stoch.d -> vote(9, SignalDirection.PUT_SELL, 0.60, "স্টকাস্টিক %%K < %%D নেগেটিভ ক্রস")
            else -> vote(9, SignalDirection.WAIT_HOLD, 0.40, "স্টকাস্টিক সমান্তরাল")
        }

        // 10. CCI 20
        votes += when {
            cci < -100.0 -> vote(10, SignalDirection.CALL_BUY, 0.76, "CCI %.0f ওভারসোল্ড এক্সট্রিমে — রিভার্সাল নজর".format(cci))
            cci > 100.0 -> vote(10, SignalDirection.PUT_SELL, 0.76, "CCI %.0f ওভারবট এক্সট্রিমে — পুলব্যাক নজর".format(cci))
            cci > 25.0 -> vote(10, SignalDirection.CALL_BUY, 0.58, "CCI পজিটিভ মোমেন্টামে")
            cci < -25.0 -> vote(10, SignalDirection.PUT_SELL, 0.58, "CCI নেগেটিভ মোমেন্টামে")
            else -> vote(10, SignalDirection.WAIT_HOLD, 0.42, "CCI বেসলাইন ০-এর কাছাকাছি")
        }

        // 11. Engulfing Pattern
        val bodyLast = abs(last.close - last.open)
        val bodyPrev = abs(prev.close - prev.open)
        val isBullEngulf = prev.close < prev.open && last.close > last.open && last.close >= prev.open && last.open <= prev.close && bodyLast > bodyPrev
        val isBearEngulf = prev.close > prev.open && last.close < last.open && last.close <= prev.open && last.open >= prev.close && bodyLast > bodyPrev
        votes += when {
            isBullEngulf -> vote(11, SignalDirection.CALL_BUY, 0.87, "স্পষ্ট Bullish Engulfing ক্যান্ডেল তৈরি হয়েছে")
            isBearEngulf -> vote(11, SignalDirection.PUT_SELL, 0.87, "স্পষ্ট Bearish Engulfing ক্যান্ডেল তৈরি হয়েছে")
            last.close > last.open -> vote(11, SignalDirection.CALL_BUY, 0.54, "শেষ ক্যান্ডেল বুলিশ ক্লোজ হয়েছে")
            else -> vote(11, SignalDirection.PUT_SELL, 0.54, "শেষ ক্যান্ডেল বিয়ারিশ ক্লোজ হয়েছে")
        }

        // 12. Pin Bar / Hammer
        val upperWick = last.high - max(last.open, last.close)
        val lowerWick = min(last.open, last.close) - last.low
        val safeBody = max(bodyLast, atr * 0.05)
        votes += when {
            lowerWick > safeBody * 1.9 && lowerWick > upperWick * 1.5 -> vote(12, SignalDirection.CALL_BUY, 0.84, "শক্তিশালী নিচের উইক (Hammer/Pin Bar) — বায়ার রিজেকশন")
            upperWick > safeBody * 1.9 && upperWick > lowerWick * 1.5 -> vote(12, SignalDirection.PUT_SELL, 0.84, "লম্বা উপরের উইক (Shooting Star) — সেলার রিজেকশন")
            else -> vote(12, SignalDirection.WAIT_HOLD, 0.43, "উল্লেখযোগ্য পিন বার রিজেকশন নেই")
        }

        // 13. 3-Candle Momentum
        val bull3 = last.close > last.open && prev.close > prev.open && prev2.close > prev2.open
        val bear3 = last.close < last.open && prev.close < prev.open && prev2.close < prev2.open
        votes += when {
            bull3 -> vote(13, SignalDirection.CALL_BUY, 0.77, "টানা ৩টি সবুজ ক্যান্ডেল — বুলিশ মোমেন্টাম")
            bear3 -> vote(13, SignalDirection.PUT_SELL, 0.77, "টানা ৩টি লাল ক্যান্ডেল — বিয়ারিশ মোমেন্টাম")
            else -> vote(13, SignalDirection.WAIT_HOLD, 0.45, "টানা ৩-ক্যান্ডেল মোমেন্টাম নেই")
        }

        // 14. Doji Confirmation
        val prevRange = max(prev.high - prev.low, atr * 0.05)
        val prevIsDoji = abs(prev.close - prev.open) / prevRange < 0.22
        votes += when {
            prevIsDoji && last.close > prev.high -> vote(14, SignalDirection.CALL_BUY, 0.80, "ডোজির পর বুলিশ ব্রেকআউট ক্লোজ")
            prevIsDoji && last.close < prev.low -> vote(14, SignalDirection.PUT_SELL, 0.80, "ডোজির পর বিয়ারিশ ব্রেকআউট ক্লোজ")
            else -> vote(14, SignalDirection.WAIT_HOLD, 0.42, "সাম্প্রতিক ডোজি কনফার্মেশন নেই")
        }

        // 15. Inside Bar Breakout
        val insidePrev = prev.high <= prev2.high && prev.low >= prev2.low
        votes += when {
            insidePrev && last.close > prev2.high -> vote(15, SignalDirection.CALL_BUY, 0.82, "ইনসাইড বারের পর আপসাইড ব্রেকআউট")
            insidePrev && last.close < prev2.low -> vote(15, SignalDirection.PUT_SELL, 0.82, "ইনসাইড বারের পর ডাউনসাইড ব্রেকআউট")
            else -> vote(15, SignalDirection.WAIT_HOLD, 0.40, "ইনসাইড বার সেটআপ সক্রিয় নেই")
        }

        // 16. Fair Value Gap (FVG)
        val bullFvg = last.low > prev2.high
        val bearFvg = last.high < prev2.low
        votes += when {
            bullFvg -> vote(16, SignalDirection.CALL_BUY, 0.81, "বুলিশ Fair Value Gap (FVG) ইমব্যালেন্স তৈরি")
            bearFvg -> vote(16, SignalDirection.PUT_SELL, 0.81, "বিয়ারিশ Fair Value Gap (FVG) ইমব্যালেন্স তৈরি")
            last.close > (prev.high + prev.low) / 2.0 -> vote(16, SignalDirection.CALL_BUY, 0.56, "প্রাইস ইমব্যালেন্স মিডপয়েন্টের উপরে")
            else -> vote(16, SignalDirection.PUT_SELL, 0.56, "প্রাইস ইমব্যালেন্স মিডপয়েন্টের নিচে")
        }

        // 17. Liquidity Sweep
        val prevSwingLow = safeCandles.dropLast(1).takeLast(12).minOf { it.low }
        val prevSwingHigh = safeCandles.dropLast(1).takeLast(12).maxOf { it.high }
        votes += when {
            last.low < prevSwingLow && last.close > prevSwingLow -> vote(17, SignalDirection.CALL_BUY, 0.86, "সেল-সাইড লিকুইডিটি সুইপ হয়ে উপরে ক্লোজ")
            last.high > prevSwingHigh && last.close < prevSwingHigh -> vote(17, SignalDirection.PUT_SELL, 0.86, "বাই-সাইড লিকুইডিটি সুইপ হয়ে নিচে ক্লোজ")
            else -> vote(17, SignalDirection.WAIT_HOLD, 0.44, "লিকুইডিটি সুইপ ঘটেনি")
        }

        // 18. Order Block Reaction
        val nearSupport = (last.close - support) / range < 0.25
        val nearResistance = (resistance - last.close) / range < 0.25
        votes += when {
            nearSupport && last.close > last.open -> vote(18, SignalDirection.CALL_BUY, 0.79, "ডিমান্ড অর্ডার ব্লক জোন থেকে বায়ার রিঅ্যাকশন")
            nearResistance && last.close < last.open -> vote(18, SignalDirection.PUT_SELL, 0.79, "সাপ্লাই অর্ডার ব্লক জোন থেকে সেলার রিঅ্যাকশন")
            else -> vote(18, SignalDirection.WAIT_HOLD, 0.46, "প্রাইস মূল অর্ডার ব্লক জোনের মাঝে")
        }

        // 19. Break of Structure (BOS)
        votes += when {
            last.close > prevSwingHigh -> vote(19, SignalDirection.CALL_BUY, 0.83, "বুলিশ BOS: পূর্ববর্তী সুইং হাই ভেঙে ক্লোজ")
            last.close < prevSwingLow -> vote(19, SignalDirection.PUT_SELL, 0.83, "বিয়ারিশ BOS: পূর্ববর্তী সুইং লো ভেঙে ক্লোজ")
            else -> vote(19, SignalDirection.WAIT_HOLD, 0.44, "স্ট্রাকচার এখনও ইনট্যাক্ট")
        }

        // 20. Fibonacci 0.618 Zone
        val fibPosition = (last.close - support) / range
        votes += when {
            fibPosition in 0.34..0.46 && ema9 >= ema21 -> vote(20, SignalDirection.CALL_BUY, 0.77, "গোল্ডেন রিট্রেসমেন্ট (৬১.৮%) থেকে আপ বাউন্স")
            fibPosition in 0.54..0.66 && ema9 <= ema21 -> vote(20, SignalDirection.PUT_SELL, 0.77, "গোল্ডেন রিট্রেসমেন্ট (৬১.৮%) থেকে ডাউন রিজেকশন")
            else -> vote(20, SignalDirection.WAIT_HOLD, 0.43, "প্রাইস ফিবোনাচি গোল্ডেন জোনের বাইরে")
        }

        // 21. Bollinger Band Reversion
        votes += when {
            last.close <= bb.lower -> vote(21, SignalDirection.CALL_BUY, 0.82, "লোয়ার বলিঞ্জার ব্যান্ড টাচ — রিভার্স আপ সম্ভাবনা")
            last.close >= bb.upper -> vote(21, SignalDirection.PUT_SELL, 0.82, "আপার বলিঞ্জার ব্যান্ড টাচ — রিভার্স ডাউন সম্ভাবনা")
            last.close > bb.mid -> vote(21, SignalDirection.CALL_BUY, 0.56, "প্রাইস বলিঞ্জার মিড-ব্যান্ডের উপরে")
            else -> vote(21, SignalDirection.PUT_SELL, 0.56, "প্রাইস বলিঞ্জার মিড-ব্যান্ডের নিচে")
        }

        // 22. Bollinger Squeeze Break
        votes += when {
            bb.bandwidthPct < 0.35 && last.close > bb.mid -> vote(22, SignalDirection.CALL_BUY, 0.75, "স্কুইজ শেষে আপওয়ার্ড এক্সপ্যানশন শুরু")
            bb.bandwidthPct < 0.35 && last.close < bb.mid -> vote(22, SignalDirection.PUT_SELL, 0.75, "স্কুইজ শেষে ডাউনওয়ার্ড এক্সপ্যানশন শুরু")
            else -> vote(22, SignalDirection.WAIT_HOLD, 0.44, "ব্যান্ড ভোলাটিলিটি স্বাভাবিক অবস্থায়")
        }

        // 23. Keltner Channel
        val kcUpper = ema21 + atr * 1.5
        val kcLower = ema21 - atr * 1.5
        votes += when {
            last.close > kcUpper -> vote(23, SignalDirection.CALL_BUY, 0.72, "কেল্টনার আপার ব্রেক: শক্তিশালী বুলিশ ফ্লো")
            last.close < kcLower -> vote(23, SignalDirection.PUT_SELL, 0.72, "কেল্টনার লোয়ার ব্রেক: শক্তিশালী বিয়ারিশ ফ্লো")
            last.close > ema21 -> vote(23, SignalDirection.CALL_BUY, 0.58, "কেল্টনার মিডলাইনের উপরে অবস্থান")
            else -> vote(23, SignalDirection.PUT_SELL, 0.58, "কেল্টনার মিডলাইনের নিচে অবস্থান")
        }

        // 24. VWAP Institutional Bias
        votes += if (last.close > vwap) {
            vote(24, SignalDirection.CALL_BUY, 0.70, "প্রাইস VWAP এর উপরে — ইনস্টিটিউশনাল বায়ার বায়াস")
        } else {
            vote(24, SignalDirection.PUT_SELL, 0.70, "প্রাইস VWAP এর নিচে — ইনস্টিটিউশনাল সেলার বায়াস")
        }

        // 25. OBV Volume Pressure
        votes += when {
            obvDelta > 0 -> vote(25, SignalDirection.CALL_BUY, 0.68, "OBV ভলিউম ফ্লো বাড়ছে (বায়ার অ্যাকুমুলেশন)")
            obvDelta < 0 -> vote(25, SignalDirection.PUT_SELL, 0.68, "OBV ভলিউম ফ্লো কমছে (সেলার ডিস্ট্রিবিউশন)")
            else -> vote(25, SignalDirection.WAIT_HOLD, 0.42, "ভলিউম প্রেসার নিরপেক্ষ")
        }

        // 26. ADX + DMI
        votes += when {
            adx.adx >= 20.0 && adx.plusDi > adx.minusDi -> vote(26, SignalDirection.CALL_BUY, 0.79, "শক্তিশালী ট্রেন্ড (ADX=%.0f, +DI > -DI)".format(adx.adx))
            adx.adx >= 20.0 && adx.minusDi > adx.plusDi -> vote(26, SignalDirection.PUT_SELL, 0.79, "শক্তিশালী ডাউনট্রেন্ড (ADX=%.0f, -DI > +DI)".format(adx.adx))
            else -> vote(26, SignalDirection.WAIT_HOLD, 0.45, "দুর্বল ট্রেন্ড শক্তি (ADX=%.0f)".format(adx.adx))
        }

        // 27. Williams %R
        votes += when {
            willR <= -80.0 -> vote(27, SignalDirection.CALL_BUY, 0.78, "Williams %%R=%.0f ওভারসোল্ড জোনে".format(willR))
            willR >= -20.0 -> vote(27, SignalDirection.PUT_SELL, 0.78, "Williams %%R=%.0f ওভারবট জোনে".format(willR))
            willR > -50.0 -> vote(27, SignalDirection.CALL_BUY, 0.56, "Williams %%R পজিটিভ জোনে")
            else -> vote(27, SignalDirection.PUT_SELL, 0.56, "Williams %%R নেগেটিভ জোনে")
        }

        // 28. Rate of Change (ROC)
        votes += when {
            roc > 0.08 -> vote(28, SignalDirection.CALL_BUY, 0.71, "ROC +%.2f%% দ্রুত আপওয়ার্ড গতি".format(roc))
            roc < -0.08 -> vote(28, SignalDirection.PUT_SELL, 0.71, "ROC %.2f%% দ্রুত ডাউনওয়ার্ড গতি".format(roc))
            else -> vote(28, SignalDirection.WAIT_HOLD, 0.43, "প্রাইস ভেলোসিটি ধীর")
        }

        // 29. Donchian 20 Channel
        val donPos = (last.close - support) / range
        votes += when {
            donPos >= 0.85 -> vote(29, SignalDirection.CALL_BUY, 0.73, "ডনচিয়ান হাই জোনে শক্তিশালী ব্রেক চাপ")
            donPos <= 0.15 -> vote(29, SignalDirection.PUT_SELL, 0.73, "ডনচিয়ান লো জোনে ডাউনসাইড চাপ")
            donPos > 0.52 -> vote(29, SignalDirection.CALL_BUY, 0.56, "চ্যানেলের উপরের অর্ধে অবস্থান")
            else -> vote(29, SignalDirection.PUT_SELL, 0.56, "চ্যানেলের নিচের অর্ধে অবস্থান")
        }

        // 30. RSI Swing Divergence
        val half = safeCandles.size / 2
        val earlyMinClose = closes.take(max(3, half)).minOrNull() ?: last.close
        val lateMinClose = closes.takeLast(max(3, half)).minOrNull() ?: last.close
        val earlyMinRsi = rsiSeries.take(max(3, half)).minOrNull() ?: rsi14
        val lateMinRsi = rsiSeries.takeLast(max(3, half)).minOrNull() ?: rsi14
        val earlyMaxClose = closes.take(max(3, half)).maxOrNull() ?: last.close
        val lateMaxClose = closes.takeLast(max(3, half)).maxOrNull() ?: last.close
        val earlyMaxRsi = rsiSeries.take(max(3, half)).maxOrNull() ?: rsi14
        val lateMaxRsi = rsiSeries.takeLast(max(3, half)).maxOrNull() ?: rsi14

        votes += when {
            lateMinClose < earlyMinClose && lateMinRsi > earlyMinRsi + 2.0 -> vote(30, SignalDirection.CALL_BUY, 0.88, "বুলিশ RSI ডাইভারজেন্স শনাক্ত — রিভার্স আপ!")
            lateMaxClose > earlyMaxClose && lateMaxRsi < earlyMaxRsi - 2.0 -> vote(30, SignalDirection.PUT_SELL, 0.88, "বিয়ারিশ RSI ডাইভারজেন্স শনাক্ত — রিভার্স ডাউন!")
            else -> vote(30, SignalDirection.WAIT_HOLD, 0.45, "কোনো স্পষ্ট সুইং ডাইভারজেন্স নেই")
        }

        val regimeBn = when {
            atr / max(last.close, 1e-6) > 0.006 -> "উচ্চ ভোলাটিলিটি (সতর্ক থাকুন)"
            adx.adx >= 24.0 -> "শক্তিশালী ট্রেন্ডিং মার্কেট"
            else -> "রেঞ্জিং / কনসোলিডেশন"
        }

        val trendStrength = ((adx.adx / 45.0) * 100.0).toInt().coerceIn(20, 99)

        return EngineEvaluation(
            votes = votes,
            technicals = TechnicalSummary(
                ema9 = ema9,
                ema21 = ema21,
                ema50 = ema50,
                rsi14 = rsi14,
                macdLine = macd.macd,
                macdSignal = macd.signal,
                atr14 = atr,
                bbUpper = bb.upper,
                bbMid = bb.mid,
                bbLower = bb.lower,
                adx14 = adx.adx,
                stochK = stoch.k,
                supportLevel = support,
                resistanceLevel = resistance,
                regimeBn = regimeBn,
                trendStrengthPct = trendStrength,
            ),
        )
    }

    private fun padCandles(candles: List<Candle>): List<Candle> {
        val base = candles.lastOrNull() ?: Candle(System.currentTimeMillis(), 1.0, 1.0, 1.0, 1.0)
        val out = candles.toMutableList()
        while (out.size < 12) {
            out.add(0, base)
        }
        return out
    }
}
