package com.example.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max

enum class MarketSessionStatus {
    PRIME_OVERLAP,
    ACTIVE_GOOD,
    LOW_VOLATILITY,
    WEEKEND_OTC_ONLY,
}

data class MarketSessionRiskReport(
    val sessionNameBn: String,
    val status: MarketSessionStatus,
    val bdtTimeLabel: String,
    val noteBn: String,
    val isNewsRiskWindow: Boolean,
    val newsWarningBn: String?,
    val recommendedWait: Boolean,
)

data class MoneyManagementGuardReport(
    val accountBalance: Double,
    val riskPct: Double,
    val recommendedTradeAmount: Double,
    val dailyLossLimitAmount: Double,
    val minPayoutPct: Int,
    val activePayoutPct: Int?,
    val payoutBlocked: Boolean,
    val cooldownActive: Boolean,
    val cooldownRemainingMin: Int,
    val summaryBn: String,
    val warningBn: String?,
)

object MarketRiskGuards {

    /**
     * Evaluates current UTC / BDT trading session quality and high-impact macro news windows.
     */
    fun evaluateSessionAndNews(
        isOtc: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): MarketSessionRiskReport {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMs }
        val bdtCal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply { timeInMillis = nowMs }

        val dayOfWeek = utcCal.get(Calendar.DAY_OF_WEEK) // 1 = Sun, 7 = Sat
        val hourUtc = utcCal.get(Calendar.HOUR_OF_DAY)
        val minUtc = utcCal.get(Calendar.MINUTE)
        val utcMinutes = hourUtc * 60 + minUtc

        val bdtHour = bdtCal.get(Calendar.HOUR_OF_DAY)
        val bdtMin = bdtCal.get(Calendar.MINUTE)
        val bdtLabel = "%02d:%02d BDT".format(bdtHour, bdtMin)

        val isWeekend = dayOfWeek == Calendar.SATURDAY ||
            (dayOfWeek == Calendar.SUNDAY && hourUtc < 21) ||
            (dayOfWeek == Calendar.FRIDAY && hourUtc >= 22)

        // Recurring high-impact Forex/Gold news spike windows (UTC) — skip 10–15 min around them
        val newsWindows = listOf(
            Triple(7 * 60 + 50, 8 * 60 + 20, "লন্ডন ওপেনিং স্পাইক (13:50–14:20 BDT)"),
            Triple(12 * 60 + 20, 12 * 60 + 50, "US ম্যাক্রো নিউজ জোন — CPI/NFP (18:20–18:50 BDT)"),
            Triple(13 * 60 + 20, 13 * 60 + 50, "US ডাটা ও NY ওপেন জোন (19:20–19:50 BDT)"),
            Triple(17 * 60 + 50, 18 * 60 + 25, "Fed/FOMC হাই-ভোলাটিলিটি জোন (23:50–00:25 BDT)"),
        )
        val activeNews = if (!isWeekend && !isOtc) {
            newsWindows.firstOrNull { (start, end, _) -> utcMinutes in start..end }?.third
        } else null

        val sessionName: String
        val status: MarketSessionStatus
        val note: String
        when {
            isWeekend && !isOtc -> {
                sessionName = "উইকএন্ড (রিয়েল ফরেক্স বন্ধ)"
                status = MarketSessionStatus.WEEKEND_OTC_ONLY
                note = "শনি–রবি রিয়েল ফরেক্স মার্কেট বন্ধ থাকে — শুধু Crypto বা OTC চার্ট স্ক্রিনশট ব্যবহার করুন।"
            }
            isWeekend && isOtc -> {
                sessionName = "উইকএন্ড OTC সেশন"
                status = MarketSessionStatus.ACTIVE_GOOD
                note = "সপ্তাহান্তে OTC অ্যালগরিদম কিছুটা বেশি স্পাইক দেয় — ছোট রিস্ক (1%–2%) মেনে চলুন।"
            }
            hourUtc in 12..16 -> {
                sessionName = "London + NY Overlap (সেরা সময়)"
                status = MarketSessionStatus.PRIME_OVERLAP
                note = "দিনে সবচেয়ে বেশি লিকুইডিটি ও পরিষ্কার ট্রেন্ড পাওয়া যায়।"
            }
            hourUtc in 7..11 -> {
                sessionName = "London সেশন (ভালো)"
                status = MarketSessionStatus.ACTIVE_GOOD
                note = "ইউরো ও পাউন্ড পেয়ারে পরিষ্কার মোমেন্টাম থাকে।"
            }
            hourUtc in 17..20 -> {
                sessionName = "New York সেশন (ভালো)"
                status = MarketSessionStatus.ACTIVE_GOOD
                note = "USD ও Gold পেয়ারে ভালো মুভমেন্ট পাওয়া যায়।"
            }
            else -> {
                sessionName = "Asian সেশন (লো-ভোলাটিলিটি)"
                status = MarketSessionStatus.LOW_VOLATILITY
                note = "এই সময়ে মার্কেট বেশি সাইডওয়েজ/চপি থাকতে পারে — পরিষ্কার ব্রেকআউট ছাড়া স্কিপ করুন।"
            }
        }

        val recommendWait = (isWeekend && !isOtc) || activeNews != null

        return MarketSessionRiskReport(
            sessionNameBn = sessionName,
            status = status,
            bdtTimeLabel = bdtLabel,
            noteBn = note,
            isNewsRiskWindow = activeNews != null,
            newsWarningBn = activeNews?.let { "হাই-ইমপ্যাক্ট নিউজ ঝুঁকি: $it — এই সময় NO TRADE নিরাপদ।" },
            recommendedWait = recommendWait,
        )
    }

    /**
     * Enforces minimum payout (>=80% default), safe position sizing (1%-3%),
     * daily stop-loss guidance, and consecutive-loss cooldown timer.
     */
    fun evaluateMoneyGuard(
        balance: Double,
        riskPct: Double,
        minPayoutPct: Int,
        detectedOrManualPayoutPct: Int?,
        lossStreak: Int,
        cooldownUntilMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): MoneyManagementGuardReport {
        val safeBalance = balance.coerceAtLeast(1.0)
        val safeRisk = riskPct.coerceIn(0.5, 5.0)
        val tradeAmount = ((safeBalance * safeRisk) / 100.0).coerceAtLeast(1.0)
        val dailyLossLimit = max(tradeAmount * 3.0, safeBalance * 0.06)

        val payoutBlocked = detectedOrManualPayoutPct != null &&
            detectedOrManualPayoutPct in 10..99 &&
            detectedOrManualPayoutPct < minPayoutPct

        val cooldownRemainingMin = if (cooldownUntilMs > nowMs) {
            (((cooldownUntilMs - nowMs) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        } else 0
        val cooldownActive = cooldownRemainingMin > 0

        val warning = when {
            cooldownActive -> "টানা লস কুল-ডাউন চলছে: আরও $cooldownRemainingMin মিনিট বিরতি নিন (ইমোশনাল ট্রেড বন্ধ)।"
            payoutBlocked -> "পেআউট মাত্র ${detectedOrManualPayoutPct}% (ন্যূনতম সীমা ${minPayoutPct}%) — কম পেআউটে ট্রেড নিলে লং-টার্মে লস হয়, তাই NO TRADE!"
            lossStreak >= 3 -> "টানা $lossStreak টি লস হয়েছে! আজকের জন্য বিরতি নিন বা ১৫ মিনিট কুল-ডাউন চালু করুন।"
            else -> null
        }

        val summary = "ব্যালেন্স \$${"%.0f".format(safeBalance)} · রিস্ক ${"%.1f".format(safeRisk)}% " +
            "-> প্রস্তাবিত এন্ট্রি: \$${"%.2f".format(tradeAmount)} (ডেইলি স্টপ-লস: \$${"%.2f".format(dailyLossLimit)})"

        return MoneyManagementGuardReport(
            accountBalance = safeBalance,
            riskPct = safeRisk,
            recommendedTradeAmount = tradeAmount,
            dailyLossLimitAmount = dailyLossLimit,
            minPayoutPct = minPayoutPct,
            activePayoutPct = detectedOrManualPayoutPct,
            payoutBlocked = payoutBlocked,
            cooldownActive = cooldownActive,
            cooldownRemainingMin = cooldownRemainingMin,
            summaryBn = summary,
            warningBn = warning,
        )
    }
}
