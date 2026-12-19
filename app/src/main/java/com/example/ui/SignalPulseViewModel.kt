package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.adapters.ChartOcrEngine
import com.example.adapters.ChartVisualPixelAnalyzer
import com.example.adapters.GeminiMarketVerifier
import com.example.adapters.GeminiVisionAnalyzer
import com.example.adapters.LocalBridgeServer
import com.example.adapters.LocalBridgeSnapshot
import com.example.adapters.MultiMarketFeedClient
import com.example.core.ALL_MARKETS
import com.example.core.Broker
import com.example.core.ChartCropMode
import com.example.core.ChartScanUiState
import com.example.core.DynamicBacktester
import com.example.core.HistoryAnalytics
import com.example.core.LivePriceSourceQuote
import com.example.core.MarketAnalysisCoordinator
import com.example.core.MarketAnalysisReport
import com.example.core.MarketCategory
import com.example.core.MarketPair
import com.example.core.MarketRiskGuards
import com.example.core.MarketSessionRiskReport
import com.example.core.MoneyManagementGuardReport
import com.example.core.OcrStatus
import com.example.core.PreTradeChecklistItem
import com.example.core.ProPlaybookEngine
import com.example.core.SignalDirection
import com.example.core.Strategies30
import com.example.core.TimeframeOption
import com.example.core.TrackedSignalRecord
import com.example.core.TradeStatus
import com.example.core.UserBias
import com.example.core.VisionAnalysisReport
import com.example.core.computeHistoryAnalytics
import com.example.core.defaultPreTradeChecklist
import com.example.core.formatPrice
import com.example.cloud.CloudJournalRepository
import com.example.data.SignalHistoryRepository
import com.example.data.SignalPreferences
import com.example.overlay.ChartRoiBounds
import com.example.overlay.ChartRoiStore
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "SignalPulseVM"

enum class AnalyzeStage {
    CONFIGURE,
    RUNNING,
    RESULTS,
    ERROR,
}

data class AnalysisStepUi(
    val titleBn: String,
    val subtitleBn: String,
    val done: Boolean = false,
    val active: Boolean = false,
)

data class SignalPulseUiState(
    val showWelcome: Boolean = true,
    val selectedBroker: Broker = Broker.QUOTEX,
    val selectedTimeframe: TimeframeOption = TimeframeOption.M1,
    val selectedUserBias: UserBias = UserBias.NONE,
    val selectedCategory: MarketCategory? = null,
    val marketQuery: String = "",
    val selectedMarketIds: Set<String> = setOf("EURUSD"),
    val manualBrokerPrice: String = "",
    val bridgeUrl: String = "",
    val bridgeToken: String = "",
    val localBridgeEnabled: Boolean = false,
    val localBridge: LocalBridgeSnapshot = LocalBridgeSnapshot(),
    val bridgeTestResult: String? = null,
    val isTestingBridge: Boolean = false,
    val analyzeStage: AnalyzeStage = AnalyzeStage.CONFIGURE,
    val progressFloat: Float = 0f,
    val activeMarketLabel: String = "",
    val progressSteps: List<AnalysisStepUi> = defaultSteps(),
    val reports: List<MarketAnalysisReport> = emptyList(),
    val activeReportIndex: Int = 0,
    val trackedIdsFromReports: Set<String> = emptySet(),
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val history: List<TrackedSignalRecord> = emptyList(),
    val isCheckingLiveId: String? = null,
    val nowMs: Long = System.currentTimeMillis(),
    val chartScan: ChartScanUiState = ChartScanUiState(),
    val checklist: List<PreTradeChecklistItem> = defaultPreTradeChecklist(),
    val accountBalance: Double = 100.0,
    val riskPct: Double = 2.0,
    val minPayoutPct: Int = 80,
    val cooldownUntilMs: Long = 0L,
    val twelveDataActive: Boolean = false,
) {
    val activeReport: MarketAnalysisReport?
        get() = reports.getOrNull(activeReportIndex) ?: reports.firstOrNull()

    val historyAnalytics: HistoryAnalytics
        get() = computeHistoryAnalytics(history)

    val currentSessionGuard: MarketSessionRiskReport
        get() {
            val isOtc = chartScan.editedSymbol.contains("OTC", ignoreCase = true) ||
                selectedMarkets.any { it.isOtc }
            return MarketRiskGuards.evaluateSessionAndNews(isOtc = isOtc, nowMs = nowMs)
        }

    val currentMoneyGuard: MoneyManagementGuardReport
        get() {
            val activePayout = chartScan.editedPayoutText.toIntOrNull()?.takeIf { it in 10..99 }
                ?: chartScan.ocrData.payoutPct
            return MarketRiskGuards.evaluateMoneyGuard(
                balance = accountBalance,
                riskPct = riskPct,
                minPayoutPct = minPayoutPct,
                detectedOrManualPayoutPct = activePayout,
                lossStreak = historyAnalytics.currentLossStreak,
                cooldownUntilMs = cooldownUntilMs,
                nowMs = nowMs,
            )
        }

    val selectedMarkets: List<MarketPair>
        get() = selectedMarketIds.mapNotNull { id -> ALL_MARKETS.firstOrNull { it.id == id } }

    val manualPriceTargetMarket: MarketPair?
        get() {
            val chosen = selectedMarkets
            if (chosen.isEmpty()) return null
            if (chosen.size == 1) return chosen.first()
            val otcOnes = chosen.filter { it.isOtc }
            return if (otcOnes.size == 1) otcOnes.first() else null
        }

    val filteredMarkets: List<MarketPair>
        get() {
            val q = marketQuery.trim().lowercase()
            return ALL_MARKETS.filter { m ->
                val catOk = selectedCategory == null || m.category == selectedCategory
                val qOk = q.isEmpty() ||
                    m.symbol.lowercase().contains(q) ||
                    m.displayName.lowercase().contains(q) ||
                    m.nameBn.lowercase().contains(q)
                catOk && qOk
            }
        }
}

private fun defaultSteps(): List<AnalysisStepUi> = listOf(
    AnalysisStepUi("মাল্টি-সোর্স লাইভ প্রাইস ও 1m/5m ক্যান্ডেল", "Quotex Bridge, Coinbase, Binance ও Yahoo Finance"),
    AnalysisStepUi("1m+5m প্রো প্লেবুক ও ৫টি জোন যাচাই", "ডোজি ফিল্টার, MACD ডাইভারজেন্স, ZigZag ৫০%, FVG/OB/S&R"),
    AnalysisStepUi("৩০টি প্রো ট্রেডিং স্ট্র্যাটেজি কনফ্লুয়েন্স", "কতগুলো স্ট্র্যাটেজি একসাথে মিলছে তা গণনা করা হচ্ছে"),
    AnalysisStepUi("৪-এজেন্ট Gemini AI কাউন্সিল ভেরিফিকেশন", "MTF, SMC, MACD ও Risk Guard এজেন্ট একসাথে যাচাই"),
    AnalysisStepUi("আপনার সিগন্যাল ক্রস-চেক ও SL/TP নির্ধারণ", "ফাইনাল এক্যুরেসি ও ১-৫% রিস্ক প্ল্যান তৈরি"),
)

class SignalPulseViewModel(app: Application) : AndroidViewModel(app) {

    private val feedClient = MultiMarketFeedClient()
    private val geminiVerifier = GeminiMarketVerifier()
    private val visionAnalyzer = GeminiVisionAnalyzer()
    private val historyRepo = SignalHistoryRepository(app)
    private val prefs = SignalPreferences(app)
    private val localBridgeServer = LocalBridgeServer()

    private val _uiState = MutableStateFlow(SignalPulseUiState())
    val uiState: StateFlow<SignalPulseUiState> = _uiState.asStateFlow()

    private val autoCheckAttempts = mutableMapOf<String, Int>()
    private val lastAutoCheckMs = mutableMapOf<String, Long>()
    private val inFlightChecks = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val ensuredToken = prefs.ensureLocalToken()
            _uiState.update {
                it.copy(
                    bridgeToken = ensuredToken,
                    twelveDataActive = feedClient.isTwelveDataActive(),
                )
            }
            localBridgeServer.updateToken(ensuredToken)

            prefs.configFlow.collect { cfg ->
                val token = cfg.bridgeToken.ifBlank { ensuredToken }
                _uiState.update {
                    it.copy(
                        selectedBroker = cfg.broker,
                        selectedTimeframe = cfg.timeframe,
                        bridgeUrl = cfg.bridgeUrl,
                        bridgeToken = token,
                        localBridgeEnabled = cfg.localBridgeEnabled,
                        accountBalance = cfg.accountBalance,
                        riskPct = cfg.riskPct,
                        minPayoutPct = cfg.minPayoutPct,
                        cooldownUntilMs = cfg.cooldownUntilMs,
                    )
                }
                ChartRoiStore.update(cfg.chartRoi)
                localBridgeServer.stop()
            }
        }
        viewModelScope.launch {
            localBridgeServer.snapshot.collect { snap ->
                _uiState.update { it.copy(localBridge = snap) }
            }
        }
        viewModelScope.launch {
            historyRepo.historyFlow.collect { records ->
                _uiState.update { it.copy(history = records) }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val now = System.currentTimeMillis()
                _uiState.update { it.copy(nowMs = now) }
                // Automatically settle expired PENDING trades (up to 3 attempts spaced 15s apart)
                val pendingExpired = _uiState.value.history.filter { rec ->
                    rec.status == TradeStatus.PENDING &&
                        now >= rec.expiresAtMs &&
                        rec.id !in inFlightChecks &&
                        (autoCheckAttempts[rec.id] ?: 0) < 3 &&
                        (now - (lastAutoCheckMs[rec.id] ?: 0L)) >= 15_000L
                }
                pendingExpired.take(2).forEach { rec ->
                    autoCheckAttempts[rec.id] = (autoCheckAttempts[rec.id] ?: 0) + 1
                    lastAutoCheckMs[rec.id] = now
                    checkLiveOutcome(rec, isAuto = true)
                }
            }
        }
    }

    fun toggleLocalBridge(enabled: Boolean) {
        viewModelScope.launch {
            val token = _uiState.value.bridgeToken.ifBlank { prefs.ensureLocalToken() }
            prefs.saveLocalBridgeEnabled(enabled)
            if (enabled) {
                localBridgeServer.start(token)
                _uiState.update {
                    it.copy(
                        localBridgeEnabled = true,
                        toastMessage = "ইন-ফোন ব্রিজ চালু হয়েছে (127.0.0.1:8787) ✓",
                    )
                }
            } else {
                localBridgeServer.stop()
                _uiState.update {
                    it.copy(
                        localBridgeEnabled = false,
                        toastMessage = "ইন-ফোন ব্রিজ বন্ধ করা হয়েছে।",
                    )
                }
            }
        }
    }

    fun autoSelectFromBridge() {
        val raw = _uiState.value.localBridge.activeSymbol
        if (raw.isBlank()) return
        val norm = raw.uppercase().replace("GOLD", "XAUUSD").replace(Regex("[^A-Z0-9]"), "")
        val wantsOtc = norm.contains("OTC")
        val baseNorm = norm.replace("OTC", "")
        val match = ALL_MARKETS.firstOrNull { it.id.replace("_", "") == norm }
            ?: ALL_MARKETS.firstOrNull { m ->
                m.isOtc == wantsOtc && m.id.replace("_", "").replace("OTC", "") == baseNorm
            }
            ?: ALL_MARKETS.firstOrNull { m ->
                val mn = m.id.replace("_", "")
                mn.startsWith(baseNorm) || baseNorm.startsWith(mn.replace("OTC", ""))
            }
        if (match != null) {
            _uiState.update {
                val changedTarget = it.manualPriceTargetMarket?.id != match.id
                it.copy(
                    selectedMarketIds = linkedSetOf(match.id),
                    manualBrokerPrice = if (changedTarget) "" else it.manualBrokerPrice,
                    toastMessage = "অটো-সিলেক্ট হয়েছে: ${match.symbol}",
                )
            }
        } else {
            _uiState.update { it.copy(toastMessage = "ব্রিজ পেয়ার '${raw}' লাইভ সিঙ্কে রয়েছে!") }
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    // --- Chart Screenshot & Live Camera OCR + Gemini Vision Pipeline ---

    fun openCameraScanner() {
        _uiState.update { it.copy(chartScan = it.chartScan.copy(showCameraScanner = true)) }
    }

    fun closeCameraScanner() {
        _uiState.update { it.copy(chartScan = it.chartScan.copy(showCameraScanner = false)) }
    }

    fun clearScanImage() {
        _uiState.update {
            it.copy(
                chartScan = ChartScanUiState(
                    editedTimeframe = it.selectedTimeframe,
                    trackedVisionIds = it.chartScan.trackedVisionIds,
                ),
            )
        }
    }

    fun clearVisionReport() {
        _uiState.update {
            it.copy(
                chartScan = it.chartScan.copy(
                    visionReport = null,
                    showFullVisionResult = false,
                ),
            )
        }
    }

    fun openFullVisionResult() {
        _uiState.update {
            if (it.chartScan.visionReport != null) {
                it.copy(chartScan = it.chartScan.copy(showFullVisionResult = true))
            } else {
                it
            }
        }
    }

    fun closeFullVisionResult() {
        _uiState.update { it.copy(chartScan = it.chartScan.copy(showFullVisionResult = false)) }
    }

    fun updateScanSymbol(value: String) {
        _uiState.update { it.copy(chartScan = it.chartScan.copy(editedSymbol = value)) }
    }

    fun updateScanPrice(value: String) {
        val cleaned = value.filter { it.isDigit() || it == '.' }
        _uiState.update { it.copy(chartScan = it.chartScan.copy(editedPrice = cleaned)) }
    }

    fun updateScanTimeframe(tf: TimeframeOption) {
        _uiState.update { it.copy(chartScan = it.chartScan.copy(editedTimeframe = tf)) }
    }

    fun updateScanCropMode(mode: ChartCropMode) {
        _uiState.update { it.copy(chartScan = it.chartScan.copy(cropMode = mode)) }
    }

    fun updateScanPayout(value: String) {
        val cleaned = value.filter { it.isDigit() }.take(2)
        _uiState.update { it.copy(chartScan = it.chartScan.copy(editedPayoutText = cleaned)) }
    }

    fun saveRiskProfile(balance: Double, riskPct: Double, minPayoutPct: Int) {
        _uiState.update {
            it.copy(
                accountBalance = balance.coerceAtLeast(1.0),
                riskPct = riskPct.coerceIn(0.5, 5.0),
                minPayoutPct = minPayoutPct.coerceIn(60, 95),
            )
        }
        viewModelScope.launch { prefs.saveRiskProfile(balance, riskPct, minPayoutPct) }
    }

    fun startCooldown(minutes: Int = 15) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        _uiState.update {
            it.copy(
                cooldownUntilMs = until,
                toastMessage = "$minutes মিনিট কুল-ডাউন চালু হয়েছে। মাথা ঠান্ডা রেখে বিরতি নিন।",
            )
        }
        viewModelScope.launch { prefs.saveCooldownUntil(until) }
    }

    fun clearCooldown() {
        _uiState.update { it.copy(cooldownUntilMs = 0L) }
        viewModelScope.launch { prefs.saveCooldownUntil(0L) }
    }

    fun onSecondaryM5ScreenshotSelected(uri: Uri) {
        viewModelScope.launch {
            try {
                val bmp = ChartOcrEngine.decodeScaledBitmap(getApplication(), uri, maxDim = 1280)
                val higherLabel = if (_uiState.value.chartScan.editedTimeframe.minutes >= 5) "M15 ছবি প্রস্তুত" else "M5 ছবি প্রস্তুত"
                _uiState.update {
                    it.copy(
                        chartScan = it.chartScan.copy(
                            secondaryM5Bitmap = bmp,
                            secondaryM5Label = higherLabel,
                        ),
                        toastMessage = "$higherLabel — এখন ডুয়াল টাইমফ্রেম বিশ্লেষণ হবে ✓",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Secondary M5 decode failed", e)
                showToast("M5 ছবি লোড করা যায়নি।")
            }
        }
    }

    fun clearSecondaryM5Image() {
        _uiState.update {
            it.copy(
                chartScan = it.chartScan.copy(
                    secondaryM5Bitmap = null,
                    secondaryM5Label = "",
                ),
            )
        }
    }

    fun onScreenshotSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    chartScan = it.chartScan.copy(
                        ocrStatus = OcrStatus.PARSING,
                        ocrErrorBn = null,
                        visionReport = null,
                        sourceLabel = "গ্যালারি স্ক্রিনশট",
                    ),
                )
            }
            try {
                val bmp = ChartOcrEngine.decodeScaledBitmap(getApplication(), uri, maxDim = 1440)
                processCapturedChartBitmap(bmp, "গ্যালারি স্ক্রিনশট")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screenshot decode failed", e)
                _uiState.update {
                    it.copy(
                        chartScan = it.chartScan.copy(
                            ocrStatus = OcrStatus.ERROR,
                            ocrErrorBn = e.localizedMessage ?: "ছবি লোড করা যায়নি।",
                        ),
                    )
                }
            }
        }
    }

    fun onCameraBitmapCaptured(bitmap: Bitmap) {
        _uiState.update {
            it.copy(
                chartScan = it.chartScan.copy(
                    showCameraScanner = false,
                    ocrStatus = OcrStatus.PARSING,
                    ocrErrorBn = null,
                    visionReport = null,
                    sourceLabel = "ক্যামেরা স্ক্যান",
                ),
            )
        }
        viewModelScope.launch {
            processCapturedChartBitmap(bitmap, "ক্যামেরা স্ক্যান")
        }
    }

    private suspend fun processCapturedChartBitmap(bitmap: Bitmap, label: String) {
        _uiState.update {
            it.copy(
                chartScan = it.chartScan.copy(
                    previewBitmap = bitmap,
                    sourceLabel = label,
                    ocrStatus = OcrStatus.PARSING,
                    ocrErrorBn = null,
                    visionReport = null,
                ),
            )
        }
        try {
            val ocr = ChartOcrEngine.extractChartData(bitmap)
            val parsedTf = TimeframeOption.entries.firstOrNull { it.code.equals(ocr.timeframeCode, ignoreCase = true) }
                ?: _uiState.value.selectedTimeframe
            _uiState.update {
                val matchedId = ocr.matchedMarketId
                it.copy(
                    selectedMarketIds = if (matchedId != null) linkedSetOf(matchedId) else it.selectedMarketIds,
                    chartScan = it.chartScan.copy(
                        ocrStatus = OcrStatus.READY,
                        ocrData = ocr,
                        editedSymbol = ocr.detectedSymbol.ifBlank { it.selectedMarkets.firstOrNull()?.symbol.orEmpty() },
                        editedPrice = ocr.detectedPrice,
                        editedPayoutText = ocr.payoutPct?.toString() ?: it.chartScan.editedPayoutText,
                        editedTimeframe = parsedTf,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "OCR failed", e)
            _uiState.update {
                it.copy(
                    chartScan = it.chartScan.copy(
                        ocrStatus = OcrStatus.ERROR,
                        ocrErrorBn = "অন-ডিভাইস OCR ব্যর্থ হয়েছে — নিচে ম্যানুয়ালি পেয়ার/প্রাইস লিখে AI চালান।",
                    ),
                )
            }
        }
    }

    fun runChartVisionAnalysis() {
        val snapshot = _uiState.value
        val scan = snapshot.chartScan
        val bmp = scan.previewBitmap
        if (bmp == null) {
            showToast("প্রথমে একটি চার্ট স্ক্রিনশট আপলোড বা ক্যামেরা দিয়ে স্ক্যান করুন।")
            return
        }
        if (scan.isAnalyzing) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    chartScan = it.chartScan.copy(
                        isAnalyzing = true,
                        analyzeProgressFloat = 0.22f,
                        analyzeProgressBn = "ক্যান্ডেলস্টিক পিক্সেল স্ক্যান চলছে…",
                        visionReport = null,
                        showFullVisionResult = false,
                    ),
                )
            }
            try {
                val visualScan = ChartVisualPixelAnalyzer.analyze(bmp, scan.cropMode)
                val secondaryM5Scan = scan.secondaryM5Bitmap?.let { m5Bmp ->
                    ChartVisualPixelAnalyzer.analyze(m5Bmp, scan.cropMode)
                }

                _uiState.update {
                    it.copy(
                        chartScan = it.chartScan.copy(
                            analyzeProgressFloat = 0.44f,
                            analyzeProgressBn = "ডাইনামিক ব্যাকটেস্ট ও ৩০ স্ট্র্যাটেজি সমন্বয় চলছে…",
                        ),
                    )
                }

                val overridePrice = scan.editedPrice.toDoubleOrNull()?.takeIf { it > 0.0 && !it.isNaN() } ?: 0.0
                val overrideSym = scan.editedSymbol.trim()
                val strippedSym = overrideSym.uppercase().replace(Regex("[^A-Z0-9]"), "")
                val matchedMarket = scan.ocrData.matchedMarketId?.let { id -> ALL_MARKETS.firstOrNull { it.id == id } }
                    ?: ALL_MARKETS.firstOrNull { it.symbol.equals(overrideSym, ignoreCase = true) }
                    ?: strippedSym.takeIf { it.length >= 6 }?.let { compact ->
                        ALL_MARKETS.firstOrNull { m ->
                            val mid = m.id.replace("_", "")
                            mid == compact || mid.replace("OTC", "") == compact.replace("OTC", "")
                        }
                    }
                val decimals = matchedMarket?.decimals ?: scan.editedPrice.substringAfter('.', "").length.coerceIn(2, 5)

                // Calibrated 30-strategy local context whenever pair matches one of our 50 markets (even if OCR missed price)
                val calibratedReport = if (matchedMarket != null) {
                    val raw = feedClient.fetchCandles(
                        market = matchedMarket,
                        timeframe = scan.editedTimeframe,
                    ).getOrNull()
                    if (raw != null && raw.candles.isNotEmpty()) {
                        val ref = raw.candles.lastOrNull()?.close ?: overridePrice
                        val effectivePrice = if (overridePrice > 0.0) overridePrice else ref
                        val delta = if (overridePrice > 0.0) overridePrice - ref else 0.0
                        val shifted1m = if (delta != 0.0) {
                            raw.candles.map { c ->
                                c.copy(
                                    open = (c.open + delta).coerceAtLeast(matchedMarket.pipSize),
                                    high = (c.high + delta).coerceAtLeast(matchedMarket.pipSize),
                                    low = (c.low + delta).coerceAtLeast(matchedMarket.pipSize),
                                    close = (c.close + delta).coerceAtLeast(matchedMarket.pipSize),
                                )
                            }
                        } else {
                            raw.candles
                        }
                        val shifted5m = if (delta != 0.0) {
                            raw.candles5m.map { c ->
                                c.copy(
                                    open = (c.open + delta).coerceAtLeast(matchedMarket.pipSize),
                                    high = (c.high + delta).coerceAtLeast(matchedMarket.pipSize),
                                    low = (c.low + delta).coerceAtLeast(matchedMarket.pipSize),
                                    close = (c.close + delta).coerceAtLeast(matchedMarket.pipSize),
                                )
                            }
                        } else {
                            raw.candles5m
                        }
                        val backtest = DynamicBacktester.evaluate(shifted1m)
                        val playbook = ProPlaybookEngine.evaluate(matchedMarket, shifted1m, shifted5m, effectivePrice, hasBridge5s = false)
                        val eval = Strategies30.evaluateAll(shifted1m)
                        val local = MarketAnalysisCoordinator.calculateLocalDecision(
                            votes = eval.votes,
                            technicals = eval.technicals,
                            playbook = playbook,
                            categoryWeights = backtest?.categoryWeights.orEmpty(),
                        )
                        MarketAnalysisCoordinator.blendReport(
                            id = UUID.randomUUID().toString(),
                            broker = snapshot.selectedBroker,
                            market = matchedMarket,
                            timeframe = scan.editedTimeframe,
                            userBias = snapshot.selectedUserBias,
                            dataSourceLabel = if (overridePrice > 0.0) {
                                "স্ক্রিনশট OCR (${overridePrice.formatPrice(decimals)})"
                            } else {
                                raw.sourceLabel
                            },
                            usedSearchFallback = false,
                            candles = shifted1m,
                            candles5m = shifted5m,
                            currentPrice = effectivePrice,
                            medianLivePrice = effectivePrice,
                            liveQuotes = listOf(
                                LivePriceSourceQuote(
                                    sourceName = if (overridePrice > 0.0) "স্ক্রিনশট OCR প্রাইস" else raw.sourceLabel,
                                    price = effectivePrice,
                                    latencyMs = 1L,
                                    isBridge = overridePrice > 0.0,
                                ),
                            ),
                            changePct = raw.changePct,
                            votes = eval.votes,
                            technicals = eval.technicals,
                            playbook = playbook,
                            local = local,
                            gemini = com.example.core.GeminiVerification(ok = false),
                            backtest = backtest,
                        )
                    } else null
                } else null

                _uiState.update {
                    it.copy(
                        chartScan = it.chartScan.copy(
                            analyzeProgressFloat = 0.78f,
                            analyzeProgressBn = "রিস্ক গার্ড ও চূড়ান্ত রিপোর্ট তৈরি হচ্ছে…",
                        ),
                    )
                }

                val isOtc = (matchedMarket?.isOtc == true) || overrideSym.contains("OTC", ignoreCase = true)
                val sessionGuard = MarketRiskGuards.evaluateSessionAndNews(isOtc = isOtc)
                val activePayout = scan.editedPayoutText.toIntOrNull()?.takeIf { it in 10..99 }
                    ?: scan.ocrData.payoutPct
                val moneyGuard = MarketRiskGuards.evaluateMoneyGuard(
                    balance = snapshot.accountBalance,
                    riskPct = snapshot.riskPct,
                    minPayoutPct = snapshot.minPayoutPct,
                    detectedOrManualPayoutPct = activePayout,
                    lossStreak = snapshot.historyAnalytics.currentLossStreak,
                    cooldownUntilMs = snapshot.cooldownUntilMs,
                )

                val resolvedPrice = if (overridePrice > 0.0) {
                    overridePrice
                } else {
                    calibratedReport?.currentPrice ?: 0.0
                }
                val visionReport = visionAnalyzer.analyzeChartImage(
                    context = getApplication(),
                    bitmap = bmp,
                    broker = snapshot.selectedBroker,
                    timeframe = scan.editedTimeframe,
                    ocrData = scan.ocrData.copy(matchedMarketId = matchedMarket?.id ?: scan.ocrData.matchedMarketId),
                    overrideSymbol = overrideSym.ifBlank { matchedMarket?.symbol.orEmpty() },
                    overridePrice = resolvedPrice,
                    decimals = decimals,
                    visualScan = visualScan,
                    calibratedQuantReport = calibratedReport,
                    secondaryM5VisualScan = secondaryM5Scan,
                    sessionGuard = sessionGuard,
                    moneyGuard = moneyGuard,
                    payoutOverridePct = activePayout,
                )

                _uiState.update {
                    it.copy(
                        chartScan = it.chartScan.copy(
                            isAnalyzing = false,
                            analyzeProgressFloat = 1f,
                            analyzeProgressBn = "",
                            visionReport = visionReport,
                            showFullVisionResult = true,
                        ),
                        toastMessage = "${visionReport.symbol} চার্ট বিশ্লেষণ সম্পন্ন ✓",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chart vision analysis failed", e)
                _uiState.update {
                    it.copy(
                        chartScan = it.chartScan.copy(
                            isAnalyzing = false,
                            analyzeProgressFloat = 0f,
                            analyzeProgressBn = "",
                        ),
                        toastMessage = "চার্ট বিশ্লেষণে সমস্যা হয়েছে: ${e.localizedMessage?.take(90) ?: "আবার চেষ্টা করুন"}",
                    )
                }
            }
        }
    }

    fun trackVisionSignal(report: VisionAnalysisReport) {
        if (report.id in _uiState.value.chartScan.trackedVisionIds) return
        val now = System.currentTimeMillis()
        val price = report.exactPrice
        val pip = if (report.decimals <= 2) 0.1 else if (report.decimals == 3) 0.01 else 0.0001
        val slOffset = pip * 8
        val tpOffset = pip * 14
        val sl = if (report.direction == SignalDirection.PUT_SELL) price + slOffset else (price - slOffset).coerceAtLeast(pip)
        val tp = if (report.direction == SignalDirection.PUT_SELL) (price - tpOffset).coerceAtLeast(pip) else price + tpOffset
        val record = TrackedSignalRecord(
            id = report.id,
            brokerName = report.broker.displayName,
            marketId = report.marketId ?: report.symbol.replace(Regex("[^A-Z0-9]"), ""),
            marketSymbol = report.symbol,
            timeframeCode = report.timeframe.code,
            direction = report.direction,
            accuracyPct = report.confidencePct,
            entryPrice = price,
            stopLoss = sl,
            takeProfit = tp,
            exitPrice = null,
            openedAtMs = now,
            expiresAtMs = now + report.timeframe.expirySec * 1000L,
            status = TradeStatus.PENDING,
            geminiAligned = !report.usedOcrOnlyFallback,
            noteBn = "স্ক্রিনশট ভিশন: ${report.candlePatternBn.take(60)}",
            decimals = report.decimals,
        )
        viewModelScope.launch {
            historyRepo.save(record)
            _uiState.update {
                it.copy(
                    chartScan = it.chartScan.copy(
                        trackedVisionIds = it.chartScan.trackedVisionIds + report.id,
                    ),
                    toastMessage = "${report.symbol} স্ক্রিনশট সিগন্যাল ট্র্যাকিংয়ে যুক্ত হয়েছে ✓",
                )
            }
        }
    }

    fun trackLiveSnapshot(snap: com.example.overlay.LiveScanSnapshot) {
        if (!snap.isRunning || snap.winRatePct <= 0) {
            showToast("প্রথমে লাইভ স্ক্যানার চালু করে একটি চার্ট স্ক্যান করুন।")
            return
        }
        val now = System.currentTimeMillis()
        val entry = snap.entryPriceValue
        val pip = if (snap.decimals <= 2) 0.1 else if (snap.decimals == 3) 0.01 else 0.0001
        val sl = if (snap.direction == SignalDirection.PUT_SELL) entry + pip * 8 else (entry - pip * 8).coerceAtLeast(pip)
        val tp = if (snap.direction == SignalDirection.PUT_SELL) (entry - pip * 14).coerceAtLeast(pip) else entry + pip * 14
        val record = TrackedSignalRecord(
            id = UUID.randomUUID().toString(),
            brokerName = _uiState.value.selectedBroker.displayName,
            marketId = snap.pairSymbol.replace(Regex("[^A-Z0-9]"), "").ifBlank { "LIVE_SCAN" },
            marketSymbol = snap.pairSymbol.ifBlank { "লাইভ চার্ট" },
            timeframeCode = "M1",
            direction = snap.direction,
            accuracyPct = snap.winRatePct.coerceIn(35, 92),
            entryPrice = entry,
            stopLoss = sl,
            takeProfit = tp,
            exitPrice = null,
            openedAtMs = now,
            expiresAtMs = now + 60_000L,
            status = TradeStatus.PENDING,
            geminiAligned = snap.geminiAligned,
            noteBn = "লাইভ স্ক্যান (${snap.activeSlot.code}): ${snap.marketConditionBn.take(50)}",
            decimals = snap.decimals,
        )
        viewModelScope.launch {
            historyRepo.save(record)
            syncSaveToCloudIfSignedIn(record)
            _uiState.update {
                it.copy(toastMessage = "${record.marketSymbol} (${snap.direction.labelEn}) হিস্ট্রিতে ট্র্যাক হয়েছে ✓")
            }
        }
    }

    fun resetChartRoi() {
        viewModelScope.launch {
            val def = ChartRoiBounds.PHONE_DEFAULT
            prefs.saveChartRoi(def)
            ChartRoiStore.update(def)
            showToast("চার্ট এরিয়া ডিফল্ট মোবাইল সাইজে রিসেট হয়েছে।")
        }
    }

    fun restoreFromCloud(cloudRecords: List<TrackedSignalRecord>) {
        if (cloudRecords.isEmpty()) return
        viewModelScope.launch {
            val existingIds = _uiState.value.history.map { it.id }.toSet()
            var restored = 0
            for (rec in cloudRecords) {
                if (rec.id !in existingIds) {
                    historyRepo.save(rec)
                    restored++
                }
            }
            showToast(
                if (restored > 0) "ক্লাউড থেকে $restored টি রেকর্ড রিস্টোর হয়েছে ✓"
                else "সব ক্লাউড রেকর্ড আগে থেকেই ফোনে আছে।",
            )
        }
    }

    private suspend fun syncSaveToCloudIfSignedIn(record: TrackedSignalRecord) {
        val ctx = getApplication<Application>()
        if (runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false) &&
            !FirebaseAuth.getInstance().currentUser?.uid.isNullOrBlank()
        ) {
            CloudJournalRepository(ctx).saveNewOrKeepExisting(record)
        }
    }

    private suspend fun syncUpdateToCloudIfSignedIn(
        id: String,
        status: TradeStatus,
        exitPrice: Double?,
        noteBn: String,
    ) {
        val ctx = getApplication<Application>()
        if (runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false) &&
            !FirebaseAuth.getInstance().currentUser?.uid.isNullOrBlank()
        ) {
            CloudJournalRepository(ctx).updateOutcome(id, status, exitPrice, noteBn)
        }
    }

    private suspend fun syncDeleteFromCloudIfSignedIn(id: String) {
        val ctx = getApplication<Application>()
        if (runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false) &&
            !FirebaseAuth.getInstance().currentUser?.uid.isNullOrBlank()
        ) {
            CloudJournalRepository(ctx).deleteRecord(id)
        }
    }

    // --- Pre-Trade Discipline Checklist ---

    fun toggleChecklistItem(id: String) {
        _uiState.update { state ->
            state.copy(
                checklist = state.checklist.map { item ->
                    if (item.id == id) item.copy(checked = !item.checked) else item
                },
            )
        }
    }

    fun resetChecklist() {
        _uiState.update { it.copy(checklist = defaultPreTradeChecklist()) }
    }

    fun enterAppFromWelcome() {
        _uiState.update { it.copy(showWelcome = false) }
    }

    fun returnToWelcome() {
        _uiState.update { it.copy(showWelcome = true) }
    }

    fun selectBroker(broker: Broker) {
        _uiState.update { it.copy(selectedBroker = broker) }
        viewModelScope.launch { prefs.saveBroker(broker) }
    }

    fun selectTimeframe(timeframe: TimeframeOption) {
        _uiState.update { it.copy(selectedTimeframe = timeframe) }
        viewModelScope.launch { prefs.saveTimeframe(timeframe) }
    }

    fun selectUserBias(bias: UserBias) {
        _uiState.update { it.copy(selectedUserBias = bias) }
    }

    fun selectCategory(category: MarketCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun updateMarketQuery(query: String) {
        _uiState.update { it.copy(marketQuery = query) }
    }

    fun updateManualBrokerPrice(priceText: String) {
        val cleaned = priceText.filter { it.isDigit() || it == '.' }
        _uiState.update { it.copy(manualBrokerPrice = cleaned) }
    }

    fun toggleMarketSelection(marketId: String) {
        val clicked = ALL_MARKETS.firstOrNull { it.id == marketId } ?: return
        _uiState.update { state ->
            val current = state.selectedMarketIds.toMutableList()
            val prevTargetId = state.manualPriceTargetMarket?.id
            val toast: String?
            if (current.contains(marketId)) {
                if (current.size <= 1) {
                    return@update state.copy(
                        toastMessage = "${clicked.symbol} আগে থেকেই সিলেক্টেড। অন্য পেয়ারে ট্যাপ করে বদলাতে পারেন।",
                    )
                }
                current.remove(marketId)
                toast = "${clicked.symbol} বাদ দেওয়া হয়েছে।"
            } else {
                toast = if (current.size >= 3) {
                    val removedId = current.removeAt(0)
                    val removedSym = ALL_MARKETS.firstOrNull { it.id == removedId }?.symbol ?: removedId
                    current.add(marketId)
                    "$removedSym সরিয়ে ${clicked.symbol} সিলেক্ট হয়েছে ✓"
                } else {
                    current.add(marketId)
                    "${clicked.symbol} সিলেক্ট হয়েছে (${current.size}/3) ✓"
                }
            }
            val nextSet = LinkedHashSet(current)
            val updatedState = state.copy(selectedMarketIds = nextSet, toastMessage = toast)
            val newTargetId = updatedState.manualPriceTargetMarket?.id
            if (prevTargetId != newTargetId) {
                updatedState.copy(manualBrokerPrice = "")
            } else {
                updatedState
            }
        }
    }

    fun removeMarketSelection(marketId: String) {
        _uiState.update { state ->
            if (!state.selectedMarketIds.contains(marketId)) return@update state
            if (state.selectedMarketIds.size <= 1) {
                return@update state.copy(toastMessage = "কমপক্ষে ১টি মার্কেট সিলেক্ট থাকতে হবে।")
            }
            val prevTargetId = state.manualPriceTargetMarket?.id
            val next = LinkedHashSet(state.selectedMarketIds.filter { it != marketId })
            val removedSym = ALL_MARKETS.firstOrNull { it.id == marketId }?.symbol ?: marketId
            val updated = state.copy(
                selectedMarketIds = next,
                toastMessage = "$removedSym বাদ দেওয়া হয়েছে।",
            )
            if (prevTargetId != updated.manualPriceTargetMarket?.id) {
                updated.copy(manualBrokerPrice = "")
            } else {
                updated
            }
        }
    }

    fun keepSingleMarket(marketId: String) {
        val target = ALL_MARKETS.firstOrNull { it.id == marketId } ?: return
        _uiState.update { state ->
            val changedTarget = state.manualPriceTargetMarket?.id != target.id
            state.copy(
                selectedMarketIds = linkedSetOf(target.id),
                manualBrokerPrice = if (changedTarget) "" else state.manualBrokerPrice,
                toastMessage = "শুধু ${target.symbol} রাখা হয়েছে ✓",
            )
        }
    }

    fun testBridgeConnection(url: String, token: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingBridge = true, bridgeTestResult = null) }
            val res = feedClient.testBridge(url, token)
            _uiState.update {
                if (res.isSuccess) {
                    val (price, latency) = res.getOrThrow()
                    it.copy(
                        isTestingBridge = false,
                        bridgeTestResult = "সফল ✓ লাইভ প্রাইস: %.5f (%dms)".format(price, latency),
                    )
                } else {
                    it.copy(
                        isTestingBridge = false,
                        bridgeTestResult = "ব্যর্থ ⚠ ${res.exceptionOrNull()?.localizedMessage ?: "সংযোগ পাওয়া যায়নি"}",
                    )
                }
            }
        }
    }

    fun clearBridgeTestResult() {
        _uiState.update { it.copy(bridgeTestResult = null) }
    }

    fun saveBridgeSettings(url: String, token: String) {
        viewModelScope.launch {
            prefs.saveBridge(url, token)
            _uiState.update {
                it.copy(
                    bridgeTestResult = null,
                    toastMessage = if (url.isBlank()) "ব্রিজ URL মুছে ফেলা হয়েছে।" else "Quotex ব্রিজ সেটিংস সংরক্ষিত হয়েছে ✓",
                )
            }
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun resetToConfigure() {
        _uiState.update {
            it.copy(
                analyzeStage = AnalyzeStage.CONFIGURE,
                errorMessage = null,
            )
        }
    }

    fun selectReportTab(index: Int) {
        _uiState.update {
            it.copy(activeReportIndex = index.coerceIn(0, (it.reports.size - 1).coerceAtLeast(0)))
        }
    }

    fun startAnalysis() {
        val snapshot = _uiState.value
        val markets = snapshot.selectedMarkets
        if (markets.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "কমপক্ষে ১টি মার্কেট সিলেক্ট করুন।") }
            return
        }

        viewModelScope.launch {
            val builtReports = mutableListOf<MarketAnalysisReport>()
            val totalMarkets = markets.size

            _uiState.update {
                it.copy(
                    analyzeStage = AnalyzeStage.RUNNING,
                    progressFloat = 0.05f,
                    activeMarketLabel = markets.first().symbol,
                    progressSteps = markStep(0),
                    errorMessage = null,
                    reports = emptyList(),
                    activeReportIndex = 0,
                )
            }

            try {
                for ((mIndex, market) in markets.withIndex()) {
                    val baseProgress = mIndex.toFloat() / totalMarkets
                    val chunk = 1f / totalMarkets

                    // Step 1: Multi-source live price + 1m/5m candles
                    _uiState.update {
                        it.copy(
                            activeMarketLabel = "${market.symbol} (${mIndex + 1}/$totalMarkets)",
                            progressSteps = markStep(0),
                            progressFloat = baseProgress + chunk * 0.12f,
                        )
                    }
                    val feedResult = feedClient.fetchCandles(
                        market = market,
                        timeframe = snapshot.selectedTimeframe,
                        bridgeUrl = snapshot.bridgeUrl,
                        bridgeToken = snapshot.bridgeToken,
                    )
                    if (feedResult.isFailure) {
                        val msg = feedResult.exceptionOrNull()?.localizedMessage ?: "মার্কেট ডেটা পাওয়া যায়নি।"
                        if (markets.size == 1) {
                            _uiState.update {
                                it.copy(
                                    analyzeStage = AnalyzeStage.ERROR,
                                    errorMessage = "${market.symbol}: $msg",
                                )
                            }
                            return@launch
                        }
                        continue
                    }
                    val rawFeed = feedResult.getOrThrow()
                    // Merge embedded phone-local Bridge live price & built OHLC candles if fresh (< 90s)
                    val bridgeData = localBridgeServer.getDataForMarket(market.symbol)
                    val bridgeFresh = bridgeData != null && (System.currentTimeMillis() - bridgeData.lastTickMs) < 90_000L
                    val manualTargetId = snapshot.manualPriceTargetMarket?.id
                    val manualPrice = if (market.id == manualTargetId) {
                        snapshot.manualBrokerPrice.toDoubleOrNull()?.takeIf { it > 0.0 && !it.isInfinite() && !it.isNaN() }
                    } else {
                        null
                    }
                    // Calibrate candle levels to exact broker OTC price when manual price or bridge price is provided
                    fun shiftCandlesToPrice(list: List<com.example.core.Candle>, targetPrice: Double): List<com.example.core.Candle> {
                        val ref = list.lastOrNull()?.close ?: return list
                        val delta = targetPrice - ref
                        return list.map { c ->
                            c.copy(
                                open = (c.open + delta).coerceAtLeast(market.pipSize),
                                high = (c.high + delta).coerceAtLeast(market.pipSize),
                                low = (c.low + delta).coerceAtLeast(market.pipSize),
                                close = (c.close + delta).coerceAtLeast(market.pipSize),
                            )
                        }
                    }

                    val feed = when {
                        manualPrice != null -> {
                            val manualQuote = LivePriceSourceQuote(
                                sourceName = "${snapshot.selectedBroker.displayName} (আপনার দেওয়া প্রাইস)",
                                price = manualPrice,
                                latencyMs = 1L,
                                isBridge = true,
                                isOtcProxy = false,
                            )
                            rawFeed.copy(
                                candles = shiftCandlesToPrice(rawFeed.candles, manualPrice),
                                candles5m = shiftCandlesToPrice(rawFeed.candles5m, manualPrice),
                                currentPrice = manualPrice,
                                liveQuotes = listOf(manualQuote) + rawFeed.liveQuotes.filterNot { it.isBridge },
                                sourceLabel = "${snapshot.selectedBroker.displayName} OTC সমন্বিত (${manualPrice.formatPrice(market.decimals)})",
                                usedSearchFallback = false,
                            )
                        }
                        bridgeFresh && bridgeData != null -> {
                            val bridgeQuote = LivePriceSourceQuote(
                                sourceName = "Firefox Bridge (${bridgeData.rawSymbol})",
                                price = bridgeData.price,
                                latencyMs = ((System.currentTimeMillis() - bridgeData.lastTickMs).coerceAtLeast(1L)),
                                isBridge = true,
                                isOtcProxy = false,
                            )
                            val mergedQuotes = listOf(bridgeQuote) + rawFeed.liveQuotes.filterNot { it.isBridge }
                            val useLocal1m = snapshot.selectedTimeframe == TimeframeOption.M1 && bridgeData.candles1m.size >= 15
                            val useLocal5m = bridgeData.candles5m.size >= 15
                            rawFeed.copy(
                                candles = if (useLocal1m) bridgeData.candles1m else shiftCandlesToPrice(rawFeed.candles, bridgeData.price),
                                candles5m = if (useLocal5m) bridgeData.candles5m else shiftCandlesToPrice(rawFeed.candles5m, bridgeData.price),
                                currentPrice = bridgeData.price,
                                liveQuotes = mergedQuotes,
                                sourceLabel = "ইন-ফোন ব্রিজ (${bridgeData.rawSymbol}) + ${mergedQuotes.size}টি সোর্স",
                                usedSearchFallback = false,
                            )
                        }
                        else -> rawFeed
                    }

                    // Step 2: 1m & 5m Pro Playbook + ZigZag 50% + 5-zone confluence
                    _uiState.update {
                        it.copy(
                            progressSteps = markStep(1),
                            progressFloat = baseProgress + chunk * 0.32f,
                        )
                    }
                    delay(400L)
                    val playbook = ProPlaybookEngine.evaluate(
                        market = market,
                        candles1m = feed.candles,
                        candles5m = feed.candles5m,
                        currentPrice = feed.currentPrice,
                        hasBridge5s = bridgeFresh || (snapshot.bridgeUrl.isNotBlank() && feed.liveQuotes.any { it.isBridge }),
                    )

                    // Step 3: Run ALL 30 real quantitative strategies
                    _uiState.update {
                        it.copy(
                            progressSteps = markStep(2),
                            progressFloat = baseProgress + chunk * 0.50f,
                        )
                    }
                    delay(400L)
                    val backtest = DynamicBacktester.evaluate(feed.candles)
                    val evaluation = Strategies30.evaluateAll(feed.candles)
                    val localDecision = MarketAnalysisCoordinator.calculateLocalDecision(
                        votes = evaluation.votes,
                        technicals = evaluation.technicals,
                        playbook = playbook,
                        categoryWeights = backtest?.categoryWeights.orEmpty(),
                    )

                    // Step 4: 4-Agent Gemini AI Council verification
                    _uiState.update {
                        it.copy(
                            progressSteps = markStep(3),
                            progressFloat = baseProgress + chunk * 0.72f,
                        )
                    }
                    val geminiResult = geminiVerifier.verifyMarket(
                        context = getApplication(),
                        broker = snapshot.selectedBroker,
                        market = market,
                        timeframe = snapshot.selectedTimeframe,
                        userBias = snapshot.selectedUserBias,
                        currentPrice = feed.currentPrice,
                        changePct = feed.changePct,
                        dataSourceLabel = feed.sourceLabel,
                        usedSearchFallback = feed.usedSearchFallback,
                        technicals = evaluation.technicals,
                        playbook = playbook,
                        votes = evaluation.votes,
                        localDirection = localDecision.direction,
                        localBuyCount = localDecision.buyCount,
                        localSellCount = localDecision.sellCount,
                        localNeutralCount = localDecision.neutralCount,
                        localAccuracyPct = localDecision.accuracyPct,
                    )

                    // Step 5: Merge 30 strategies + playbook + 4-Agent council + User Bias Cross-Check
                    _uiState.update {
                        it.copy(
                            progressSteps = markStep(4),
                            progressFloat = baseProgress + chunk * 0.94f,
                        )
                    }
                    delay(300L)
                    val report = MarketAnalysisCoordinator.blendReport(
                        id = UUID.randomUUID().toString(),
                        broker = snapshot.selectedBroker,
                        market = market,
                        timeframe = snapshot.selectedTimeframe,
                        userBias = snapshot.selectedUserBias,
                        dataSourceLabel = feed.sourceLabel,
                        usedSearchFallback = feed.usedSearchFallback,
                        candles = feed.candles,
                        candles5m = feed.candles5m,
                        currentPrice = feed.currentPrice,
                        medianLivePrice = feed.medianLivePrice,
                        liveQuotes = feed.liveQuotes,
                        changePct = feed.changePct,
                        votes = evaluation.votes,
                        technicals = evaluation.technicals,
                        playbook = playbook,
                        local = localDecision,
                        gemini = geminiResult,
                        backtest = backtest,
                    )
                    builtReports.add(report)
                }

                if (builtReports.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            analyzeStage = AnalyzeStage.ERROR,
                            errorMessage = "কোনো মার্কেটের ডেটা সংগ্রহ করা যায়নি। ইন্টারনেট সংযোগ চেক করুন।",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            analyzeStage = AnalyzeStage.RESULTS,
                            progressFloat = 1f,
                            progressSteps = defaultSteps().map { s -> s.copy(done = true, active = false) },
                            reports = builtReports,
                            activeReportIndex = 0,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Analysis failed unexpectedly", e)
                _uiState.update {
                    it.copy(
                        analyzeStage = AnalyzeStage.ERROR,
                        errorMessage = e.localizedMessage ?: "অ্যানালাইসিস সম্পন্ন করতে সমস্যা হয়েছে।",
                    )
                }
            }
        }
    }

    fun trackSignal(report: MarketAnalysisReport) {
        if (report.id in _uiState.value.trackedIdsFromReports) return
        val now = System.currentTimeMillis()
        val aligned = report.gemini.ok && report.gemini.stance == report.direction
        val record = TrackedSignalRecord(
            id = report.id,
            brokerName = report.broker.displayName,
            marketId = report.market.id,
            marketSymbol = report.market.symbol,
            timeframeCode = report.timeframe.code,
            direction = report.direction,
            accuracyPct = if (report.userBias != UserBias.NONE) report.biasCombinedAccuracyPct else report.accuracyPct,
            entryPrice = report.entryPrice,
            stopLoss = report.stopLoss,
            takeProfit = report.takeProfit,
            exitPrice = null,
            openedAtMs = now,
            expiresAtMs = now + report.expirySec * 1000L,
            status = TradeStatus.PENDING,
            geminiAligned = aligned,
            noteBn = "${report.matchedStrategiesCount}/৩০ স্ট্র্যাটেজি ও ${report.playbook.matchedZonesCount}/৫ জোন মিলেছে",
            decimals = report.market.decimals,
        )
        viewModelScope.launch {
            historyRepo.save(record)
            _uiState.update {
                it.copy(
                    trackedIdsFromReports = it.trackedIdsFromReports + report.id,
                    toastMessage = if (report.direction == SignalDirection.WAIT_HOLD) {
                        "${report.market.symbol} WAIT হিসেবে সেভ হয়েছে (সময় শেষে অটো লাভ/লস হবে না)।"
                    } else {
                        "${report.market.symbol} ট্র্যাকিংয়ে যুক্ত — সময় শেষ হলে অটো লাভ/লস হবে ✓"
                    },
                )
            }
        }
    }

    fun markManualOutcome(record: TrackedSignalRecord, status: TradeStatus) {
        viewModelScope.launch {
            val note = when (status) {
                TradeStatus.WIN -> "লাভ (WIN) হিসেবে রেকর্ড করা হয়েছে ✓"
                TradeStatus.LOSS -> "লস (LOSS) হিসেবে রেকর্ড করা হয়েছে"
                TradeStatus.DRAW -> "ড্র / সমান হিসেবে রেকর্ড করা হয়েছে"
                TradeStatus.PENDING -> "পেন্ডিং অবস্থায় ফিরিয়ে আনা হয়েছে"
            }
            historyRepo.updateOutcome(record.id, status, record.exitPrice, note)
            syncUpdateToCloudIfSignedIn(record.id, status, record.exitPrice, note)
            _uiState.update {
                it.copy(toastMessage = "${record.marketSymbol}: ${status.labelBn}")
            }
        }
    }

    fun checkLiveOutcome(record: TrackedSignalRecord, isAuto: Boolean = false) {
        if (record.id in inFlightChecks) return
        val market = ALL_MARKETS.firstOrNull { it.id == record.marketId }
            ?: ALL_MARKETS.firstOrNull { it.symbol.equals(record.marketSymbol, ignoreCase = true) }

        // WAIT/NO TRADE signals have no entry direction — explain cleanly instead of pretending it's a win/loss
        if (record.direction == SignalDirection.WAIT_HOLD) {
            viewModelScope.launch {
                val note = "WAIT সিগন্যাল (ট্রেড নেওয়ার নির্দেশ ছিল না) — চাইলে নিজে লাভ/লস দিন"
                historyRepo.updateOutcome(record.id, TradeStatus.DRAW, record.exitPrice, note)
                if (!isAuto) {
                    _uiState.update {
                        it.copy(toastMessage = "${record.marketSymbol}: WAIT সিগন্যাল অটো লাভ/লস হিসেবে গণনা হয় না।")
                    }
                }
            }
            return
        }

        val pip = market?.pipSize ?: when {
            record.decimals <= 2 -> 0.1
            record.decimals == 3 -> 0.01
            else -> 0.0001
        }
        inFlightChecks.add(record.id)

        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingLiveId = record.id) }
            try {
                // Prefer fresh in-phone broker bridge price (< 60s) for exact OTC settlement
                val bridgeData = localBridgeServer.getDataForMarket(record.marketSymbol)
                val bridgeFresh = bridgeData != null && (System.currentTimeMillis() - bridgeData.lastTickMs) < 60_000L
                val livePrice: Double
                val sourceTag: String
                if (bridgeFresh && bridgeData != null) {
                    livePrice = bridgeData.price
                    sourceTag = "ব্রিজ"
                } else if (market != null) {
                    val res = feedClient.fetchLatestSpotPrice(market)
                    if (res.isFailure) {
                        if (!isAuto) {
                            _uiState.update {
                                it.copy(
                                    isCheckingLiveId = null,
                                    toastMessage = "লাইভ প্রাইস পাওয়া যায়নি — ম্যানুয়ালি লাভ/লস সিলেক্ট করুন।",
                                )
                            }
                        }
                        return@launch
                    }
                    livePrice = res.getOrThrow()
                    sourceTag = if (market.isOtc) "স্পট প্রোক্সি" else "লাইভ"
                } else {
                    if (!isAuto) {
                        _uiState.update {
                            it.copy(
                                isCheckingLiveId = null,
                                toastMessage = "এই পেয়ারের লাইভ ফিড নেই — ম্যানুয়ালি লাভ/লস সিলেক্ট করুন।",
                            )
                        }
                    }
                    return@launch
                }

                val diff = livePrice - record.entryPrice
                val status = when (record.direction) {
                    SignalDirection.CALL_BUY -> when {
                        diff > pip * 0.05 -> TradeStatus.WIN
                        diff < -pip * 0.05 -> TradeStatus.LOSS
                        else -> TradeStatus.DRAW
                    }
                    SignalDirection.PUT_SELL -> when {
                        diff < -pip * 0.05 -> TradeStatus.WIN
                        diff > pip * 0.05 -> TradeStatus.LOSS
                        else -> TradeStatus.DRAW
                    }
                    SignalDirection.WAIT_HOLD -> TradeStatus.DRAW
                }
                val prefix = if (isAuto) "অটো চেক ($sourceTag)" else "চেক ($sourceTag)"
                val note = "$prefix: ${record.entryPrice.formatPrice(record.decimals)} -> ${livePrice.formatPrice(record.decimals)}"
                historyRepo.updateOutcome(record.id, status, livePrice, note)
                syncUpdateToCloudIfSignedIn(record.id, status, livePrice, note)
                _uiState.update {
                    it.copy(
                        isCheckingLiveId = null,
                        toastMessage = "${record.marketSymbol}: ${status.labelBn} (${livePrice.formatPrice(record.decimals)})",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                inFlightChecks.remove(record.id)
                _uiState.update { state ->
                    if (state.isCheckingLiveId == record.id) state.copy(isCheckingLiveId = null) else state
                }
            }
        }
    }

    fun deleteHistoryRecord(id: String) {
        viewModelScope.launch {
            historyRepo.delete(id)
            syncDeleteFromCloudIfSignedIn(id)
        }
    }

    override fun onCleared() {
        localBridgeServer.stop()
        super.onCleared()
    }

    private fun markStep(activeIdx: Int): List<AnalysisStepUi> =
        defaultSteps().mapIndexed { idx, step ->
            step.copy(
                done = idx < activeIdx,
                active = idx == activeIdx,
            )
        }
}
