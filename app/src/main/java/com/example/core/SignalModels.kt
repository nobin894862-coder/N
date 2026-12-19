package com.example.core

import androidx.annotation.DrawableRes
import com.example.R

enum class Broker(
    val displayName: String,
    val bengaliTag: String,
    val styleNote: String,
    val supportsDirectApi: Boolean,
) {
    QUOTEX(
        displayName = "Quotex",
        bengaliTag = "বাইনারি · OTC",
        styleNote = "ডিরেক্ট ব্রোকার API নেই — স্পট ফিড ও সার্চ ডেটা ব্যবহার করে",
        supportsDirectApi = false,
    ),
    IQ_OPTION(
        displayName = "IQ Option",
        bengaliTag = "বাইনারি · ডিজিটাল",
        styleNote = "লাইভ ফরেক্স ও ক্রিপ্টো স্পট ডেটা বিশ্লেষণ",
        supportsDirectApi = false,
    ),
    POCKET_OPTION(
        displayName = "Pocket Option",
        bengaliTag = "OTC · কুইক এক্সপায়ারি",
        styleNote = "স্পট ফিড ও OTC কনটেক্সট অ্যানালাইসিস",
        supportsDirectApi = false,
    ),
    EXNESS(
        displayName = "Exness",
        bengaliTag = "ফরেক্স · গোল্ড CFD",
        styleNote = "SL/TP ও Risk:Reward ভিত্তিক প্রো সেটআপ",
        supportsDirectApi = false,
    ),
}

enum class TimeframeOption(
    val code: String,
    val labelBn: String,
    val minutes: Int,
    val coinbaseGranularitySec: Int,
    val yahooInterval: String,
    val yahooRange: String,
) {
    M1("M1", "১ মিনিট", 1, 60, "1m", "1d"),
    M2("M2", "২ মিনিট", 2, 60, "2m", "1d"),
    M3("M3", "৩ মিনিট", 3, 300, "5m", "1d"),
    M5("M5", "৫ মিনিট", 5, 300, "5m", "5d"),
    M15("M15", "১৫ মিনিট", 15, 900, "15m", "5d"),
    M30("M30", "৩০ মিনিট", 30, 900, "30m", "1mo"),
    H1("H1", "১ ঘন্টা", 60, 3600, "60m", "1mo"),
    ;

    val expirySec: Int get() = minutes * 60
}

enum class MarketCategory(val labelBn: String) {
    GOLD("গোল্ড ও কমোডিটি"),
    FOREX("মেজর ফরেক্স"),
    CRYPTO("ক্রিপ্টোকারেন্সি"),
    OTC("OTC মার্কেট"),
}

data class MarketPair(
    val id: String,
    val symbol: String,
    val displayName: String,
    val nameBn: String,
    val category: MarketCategory,
    val coinbaseProduct: String? = null,
    val binanceSymbol: String? = null,
    val yahooSymbol: String? = null,
    val decimals: Int = 5,
    val isOtc: Boolean = false,
    val pipSize: Double = 0.0001,
) {
    @get:DrawableRes
    val bannerDrawable: Int
        get() = when (category) {
            MarketCategory.GOLD -> R.drawable.img_market_gold
            MarketCategory.CRYPTO -> R.drawable.img_market_crypto
            MarketCategory.FOREX, MarketCategory.OTC -> R.drawable.img_market_forex
        }
}

val ALL_MARKETS: List<MarketPair> = listOf(
    MarketPair("XAUUSD", "XAU/USD", "Gold Spot", "গোল্ড (সোনা)", MarketCategory.GOLD, coinbaseProduct = "PAXG-USD", binanceSymbol = "PAXGUSDT", yahooSymbol = "GC=F", decimals = 2, pipSize = 0.1),
    MarketPair("XAGUSD", "XAG/USD", "Silver Spot", "সিলভার (রুপা)", MarketCategory.GOLD, yahooSymbol = "SI=F", decimals = 3, pipSize = 0.01),
    MarketPair("USOIL", "USOIL", "WTI Crude Oil", "ক্রুড অয়েল", MarketCategory.GOLD, yahooSymbol = "CL=F", decimals = 2, pipSize = 0.05),

    MarketPair("EURUSD", "EUR/USD", "Euro / US Dollar", "ইউরো / ডলার", MarketCategory.FOREX, binanceSymbol = "EURUSDT", yahooSymbol = "EURUSD=X", decimals = 5, pipSize = 0.0001),
    MarketPair("GBPUSD", "GBP/USD", "British Pound / USD", "পাউন্ড / ডলার", MarketCategory.FOREX, yahooSymbol = "GBPUSD=X", decimals = 5, pipSize = 0.0001),
    MarketPair("USDJPY", "USD/JPY", "US Dollar / Yen", "ডলার / ইয়েন", MarketCategory.FOREX, yahooSymbol = "JPY=X", decimals = 3, pipSize = 0.01),
    MarketPair("AUDUSD", "AUD/USD", "Australian Dollar / USD", "অস্ট্রেলিয়ান ডলার", MarketCategory.FOREX, yahooSymbol = "AUDUSD=X", decimals = 5, pipSize = 0.0001),
    MarketPair("USDCHF", "USD/CHF", "US Dollar / Swiss Franc", "ডলার / সুইস ফ্রাঙ্ক", MarketCategory.FOREX, yahooSymbol = "CHF=X", decimals = 5, pipSize = 0.0001),
    MarketPair("EURJPY", "EUR/JPY", "Euro / Japanese Yen", "ইউরো / ইয়েন", MarketCategory.FOREX, yahooSymbol = "EURJPY=X", decimals = 3, pipSize = 0.01),
    MarketPair("GBPJPY", "GBP/JPY", "Pound / Japanese Yen", "পাউন্ড / ইয়েন", MarketCategory.FOREX, yahooSymbol = "GBPJPY=X", decimals = 3, pipSize = 0.01),

    MarketPair("BTCUSD", "BTC/USD", "Bitcoin", "বিটকয়েন", MarketCategory.CRYPTO, coinbaseProduct = "BTC-USD", binanceSymbol = "BTCUSDT", yahooSymbol = "BTC-USD", decimals = 2, pipSize = 10.0),
    MarketPair("ETHUSD", "ETH/USD", "Ethereum", "ইথেরিয়াম", MarketCategory.CRYPTO, coinbaseProduct = "ETH-USD", binanceSymbol = "ETHUSDT", yahooSymbol = "ETH-USD", decimals = 2, pipSize = 1.0),
    MarketPair("SOLUSD", "SOL/USD", "Solana", "সোলানা", MarketCategory.CRYPTO, coinbaseProduct = "SOL-USD", binanceSymbol = "SOLUSDT", yahooSymbol = "SOL-USD", decimals = 2, pipSize = 0.1),

    // ALL Quotex OTC Pairs (matching user's Quotex pair selector)
    MarketPair("EURUSD_OTC", "EUR/USD (OTC)", "EUR/USD OTC", "ইউরো / ডলার (OTC)", MarketCategory.OTC, binanceSymbol = "EURUSDT", yahooSymbol = "EURUSD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("GBPUSD_OTC", "GBP/USD (OTC)", "GBP/USD OTC", "পাউন্ড / ডলার (OTC)", MarketCategory.OTC, yahooSymbol = "GBPUSD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("USDJPY_OTC", "USD/JPY (OTC)", "USD/JPY OTC", "ডলার / ইয়েন (OTC)", MarketCategory.OTC, yahooSymbol = "JPY=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("USDBDT_OTC", "USD/BDT (OTC)", "USD/BDT OTC", "ডলার / টাকা (OTC)", MarketCategory.OTC, yahooSymbol = "BDT=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("USDINR_OTC", "USD/INR (OTC)", "USD/INR OTC", "ডলার / রুপি (OTC)", MarketCategory.OTC, yahooSymbol = "INR=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("USDPKR_OTC", "USD/PKR (OTC)", "USD/PKR OTC", "ডলার / পিকেআর (OTC)", MarketCategory.OTC, yahooSymbol = "PKR=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("USDPHP_OTC", "USD/PHP (OTC)", "USD/PHP OTC", "ডলার / পেসো (OTC)", MarketCategory.OTC, yahooSymbol = "PHP=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("USDEGP_OTC", "USD/EGP (OTC)", "USD/EGP OTC", "ডলার / ইজিপি (OTC)", MarketCategory.OTC, yahooSymbol = "EGP=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("USDARS_OTC", "USD/ARS (OTC)", "USD/ARS OTC", "ডলার / এআরএস (OTC)", MarketCategory.OTC, yahooSymbol = "ARS=X", decimals = 3, isOtc = true, pipSize = 0.1),
    MarketPair("USDBRL_OTC", "USD/BRL (OTC)", "USD/BRL OTC", "ডলার / রিয়াল (OTC)", MarketCategory.OTC, yahooSymbol = "BRL=X", decimals = 4, isOtc = true, pipSize = 0.001),
    MarketPair("USDCOP_OTC", "USD/COP (OTC)", "USD/COP OTC", "ডলার / সিওপি (OTC)", MarketCategory.OTC, yahooSymbol = "COP=X", decimals = 2, isOtc = true, pipSize = 0.5),
    MarketPair("USDDZD_OTC", "USD/DZD (OTC)", "USD/DZD OTC", "ডলার / ডিজেডডি (OTC)", MarketCategory.OTC, yahooSymbol = "DZD=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("USDIDR_OTC", "USD/IDR (OTC)", "USD/IDR OTC", "ডলার / রুপায়াহ (OTC)", MarketCategory.OTC, yahooSymbol = "IDR=X", decimals = 2, isOtc = true, pipSize = 1.0),
    MarketPair("USDMXN_OTC", "USD/MXN (OTC)", "USD/MXN OTC", "ডলার / এমএক্সএন (OTC)", MarketCategory.OTC, yahooSymbol = "MXN=X", decimals = 4, isOtc = true, pipSize = 0.001),
    MarketPair("USDNGN_OTC", "USD/NGN (OTC)", "USD/NGN OTC", "ডলার / নাইরা (OTC)", MarketCategory.OTC, yahooSymbol = "NGN=X", decimals = 2, isOtc = true, pipSize = 0.5),
    MarketPair("USDZAR_OTC", "USD/ZAR (OTC)", "USD/ZAR OTC", "ডলার / র‍্যান্ড (OTC)", MarketCategory.OTC, yahooSymbol = "ZAR=X", decimals = 4, isOtc = true, pipSize = 0.001),
    MarketPair("AUDUSD_OTC", "AUD/USD (OTC)", "AUD/USD OTC", "অস্ট্রেলিয়ান / ডলার (OTC)", MarketCategory.OTC, yahooSymbol = "AUDUSD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("USDCAD_OTC", "USD/CAD (OTC)", "USD/CAD OTC", "ডলার / কানাডিয়ান (OTC)", MarketCategory.OTC, yahooSymbol = "CAD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("USDCHF_OTC", "USD/CHF (OTC)", "USD/CHF OTC", "ডলার / সুইস ফ্রাঙ্ক (OTC)", MarketCategory.OTC, yahooSymbol = "CHF=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("AUDCAD_OTC", "AUD/CAD (OTC)", "AUD/CAD OTC", "অস্ট্রেলিয়ান / কানাডিয়ান (OTC)", MarketCategory.OTC, yahooSymbol = "AUDCAD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("AUDCHF_OTC", "AUD/CHF (OTC)", "AUD/CHF OTC", "অস্ট্রেলিয়ান / সুইস (OTC)", MarketCategory.OTC, yahooSymbol = "AUDCHF=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("AUDJPY_OTC", "AUD/JPY (OTC)", "AUD/JPY OTC", "অস্ট্রেলিয়ান / ইয়েন (OTC)", MarketCategory.OTC, yahooSymbol = "AUDJPY=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("CADCHF_OTC", "CAD/CHF (OTC)", "CAD/CHF OTC", "কানাডিয়ান / সুইস (OTC)", MarketCategory.OTC, yahooSymbol = "CADCHF=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("CADJPY_OTC", "CAD/JPY (OTC)", "CAD/JPY OTC", "কানাডিয়ান / ইয়েন (OTC)", MarketCategory.OTC, yahooSymbol = "CADJPY=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("CHFJPY_OTC", "CHF/JPY (OTC)", "CHF/JPY OTC", "সুইস / ইয়েন (OTC)", MarketCategory.OTC, yahooSymbol = "CHFJPY=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("EURAUD_OTC", "EUR/AUD (OTC)", "EUR/AUD OTC", "ইউরো / অস্ট্রেলিয়ান (OTC)", MarketCategory.OTC, yahooSymbol = "EURAUD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("EURCHF_OTC", "EUR/CHF (OTC)", "EUR/CHF OTC", "ইউরো / সুইস (OTC)", MarketCategory.OTC, yahooSymbol = "EURCHF=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("EURGBP_OTC", "EUR/GBP (OTC)", "EUR/GBP OTC", "ইউরো / পাউন্ড (OTC)", MarketCategory.OTC, yahooSymbol = "EURGBP=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("EURJPY_OTC", "EUR/JPY (OTC)", "EUR/JPY OTC", "ইউরো / ইয়েন (OTC)", MarketCategory.OTC, yahooSymbol = "EURJPY=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("GBPAUD_OTC", "GBP/AUD (OTC)", "GBP/AUD OTC", "পাউন্ড / অস্ট্রেলিয়ান (OTC)", MarketCategory.OTC, yahooSymbol = "GBPAUD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("GBPCAD_OTC", "GBP/CAD (OTC)", "GBP/CAD OTC", "পাউন্ড / কানাডিয়ান (OTC)", MarketCategory.OTC, yahooSymbol = "GBPCAD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("GBPCHF_OTC", "GBP/CHF (OTC)", "GBP/CHF OTC", "পাউন্ড / সুইস (OTC)", MarketCategory.OTC, yahooSymbol = "GBPCHF=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("GBPJPY_OTC", "GBP/JPY (OTC)", "GBP/JPY OTC", "পাউন্ড / ইয়েন (OTC)", MarketCategory.OTC, yahooSymbol = "GBPJPY=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("NZDCAD_OTC", "NZD/CAD (OTC)", "NZD/CAD OTC", "নিউজিল্যান্ড / কানাডিয়ান (OTC)", MarketCategory.OTC, yahooSymbol = "NZDCAD=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("NZDCHF_OTC", "NZD/CHF (OTC)", "NZD/CHF OTC", "নিউজিল্যান্ড / সুইস (OTC)", MarketCategory.OTC, yahooSymbol = "NZDCHF=X", decimals = 5, isOtc = true, pipSize = 0.0001),
    MarketPair("NZDJPY_OTC", "NZD/JPY (OTC)", "NZD/JPY OTC", "নিউজিল্যান্ড / ইয়েন (OTC)", MarketCategory.OTC, yahooSymbol = "NZDJPY=X", decimals = 3, isOtc = true, pipSize = 0.01),
    MarketPair("XAUUSD_OTC", "GOLD (OTC)", "Gold OTC", "গোল্ড (OTC)", MarketCategory.OTC, coinbaseProduct = "PAXG-USD", binanceSymbol = "PAXGUSDT", yahooSymbol = "GC=F", decimals = 2, isOtc = true, pipSize = 0.1),
)

data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 1.0,
)

enum class StrategyCategory(val labelBn: String) {
    TREND("ট্রেন্ড ও মুভিং এভারেজ"),
    MOMENTUM("মোমেন্টাম ও অসিলেটর"),
    PRICE_ACTION("প্রাইস অ্যাকশন ও ক্যান্ডেল"),
    SMART_MONEY("স্মার্ট মানি (ICT/SMC)"),
    VOLATILITY("ভোলাটিলিটি ও ভলিউম"),
    ADVANCED("ডাইভারজেন্স ও স্ট্রাকচার"),
}

enum class SignalDirection(val labelEn: String, val labelBn: String) {
    CALL_BUY("CALL / BUY", "উপরে এন্ট্রি (BUY)"),
    PUT_SELL("PUT / SELL", "নিচে এন্ট্রি (SELL)"),
    WAIT_HOLD("WAIT / NO TRADE", "অপেক্ষা করুন (HOLD)"),
}

data class StrategyVoteItem(
    val id: Int,
    val code: String,
    val name: String,
    val nameBn: String,
    val category: StrategyCategory,
    val direction: SignalDirection,
    val confidence: Double,
    val ruleSummaryBn: String,
    val reasonBn: String,
)

data class StrategyCatalogItem(
    val id: Int,
    val code: String,
    val name: String,
    val nameBn: String,
    val category: StrategyCategory,
    val descriptionBn: String,
    val bestTimeframes: String,
    val winProfile: String,
)

enum class UserBias(val labelShort: String, val labelBn: String) {
    NONE("AUTO", "শুধু অ্যাপ বিশ্লেষণ"),
    UP_BUY("MY: UP ↗", "আমার সিগন্যাল: UP (BUY)"),
    DOWN_SELL("MY: DOWN ↘", "আমার সিগন্যাল: DOWN (SELL)"),
}

data class LivePriceSourceQuote(
    val sourceName: String,
    val price: Double,
    val latencyMs: Long,
    val isBridge: Boolean = false,
    val isOtcProxy: Boolean = false,
    val deltaFromMedianPct: Double = 0.0,
)

data class ZoneCheckItem(
    val code: String,
    val titleBn: String,
    val passed: Boolean,
    val detailBn: String,
)

data class ProPlaybookReport(
    val marketClean: Boolean,
    val cleanlinessNoteBn: String,
    val trend1m: SignalDirection,
    val trend5m: SignalDirection,
    val trendsAligned: Boolean,
    val macdDirection: SignalDirection,
    val macdStateBn: String,
    val macdDivergenceBn: String,
    val zigzagPosPct: Int,
    val zigzagZoneBn: String,
    val zigzagFavorsDir: SignalDirection,
    val zones: List<ZoneCheckItem>,
    val matchedZonesCount: Int,
    val confirmationCandleBn: String,
    val confirmationPassed: Boolean,
    val entryRiskPlanBn: String,
    val playbookScorePct: Int,
    val playbookDirection: SignalDirection,
    val has5sLiveFeed: Boolean,
)

data class AgentVerdict(
    val agentNumber: Int,
    val nameBn: String,
    val roleBn: String,
    val stance: SignalDirection,
    val confidencePct: Int,
    val reasonBn: String,
)

data class GeminiVerification(
    val ok: Boolean,
    val stance: SignalDirection = SignalDirection.WAIT_HOLD,
    val confidencePct: Int = 0,
    val riskLevel: String = "MEDIUM",
    val summaryBn: String = "",
    val entryAdviceBn: String = "",
    val supportResistanceBn: String = "",
    val webContextNoteBn: String = "",
    val modelUsed: String = "",
    val agents: List<AgentVerdict> = emptyList(),
    val councilAgreementBn: String = "",
    val errorMessage: String? = null,
)

data class TechnicalSummary(
    val ema9: Double,
    val ema21: Double,
    val ema50: Double,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val atr14: Double,
    val bbUpper: Double,
    val bbMid: Double,
    val bbLower: Double,
    val adx14: Double,
    val stochK: Double,
    val supportLevel: Double,
    val resistanceLevel: Double,
    val regimeBn: String,
    val trendStrengthPct: Int,
)

data class MarketAnalysisReport(
    val id: String,
    val broker: Broker,
    val market: MarketPair,
    val timeframe: TimeframeOption,
    val dataSourceLabel: String,
    val usedSearchFallback: Boolean,
    val candles: List<Candle>,
    val candles5m: List<Candle>,
    val currentPrice: Double,
    val medianLivePrice: Double,
    val liveQuotes: List<LivePriceSourceQuote>,
    val priceChangePct: Double,
    val direction: SignalDirection,
    val accuracyPct: Int,
    val userBias: UserBias,
    val userBiasMatched: Boolean,
    val biasMatchTitleBn: String,
    val biasMatchDetailBn: String,
    val biasCombinedAccuracyPct: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val riskRewardRatio: String,
    val expirySec: Int,
    val entryPlanBn: String,
    val strategyVotes: List<StrategyVoteItem>,
    val buyCount: Int,
    val sellCount: Int,
    val neutralCount: Int,
    val matchedStrategiesCount: Int,
    val matchedStrategiesPct: Int,
    val technicals: TechnicalSummary,
    val playbook: ProPlaybookReport,
    val gemini: GeminiVerification,
    val backtest: DynamicBacktestReport? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

enum class TradeStatus(val labelBn: String) {
    PENDING("চলমান / অপেক্ষমাণ"),
    WIN("লাভ (WIN)"),
    LOSS("লস (LOSS)"),
    DRAW("ড্র / সমান"),
}

data class TrackedSignalRecord(
    val id: String,
    val brokerName: String,
    val marketId: String,
    val marketSymbol: String,
    val timeframeCode: String,
    val direction: SignalDirection,
    val accuracyPct: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val exitPrice: Double?,
    val openedAtMs: Long,
    val expiresAtMs: Long,
    val status: TradeStatus,
    val geminiAligned: Boolean,
    val noteBn: String,
    val decimals: Int,
)

data class GuideChapter(
    val number: Int,
    val titleBn: String,
    val subtitleBn: String,
    val pointsBn: List<String>,
    val proTipBn: String,
)

fun Double.formatPrice(decimals: Int): String = "%.${decimals}f".format(this)
