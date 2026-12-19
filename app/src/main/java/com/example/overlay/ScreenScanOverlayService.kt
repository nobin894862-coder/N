package com.example.overlay

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.adapters.ChartOcrEngine
import com.example.adapters.ChartVisualPixelAnalyzer
import com.example.adapters.GeminiVisionAnalyzer
import com.example.adapters.MultiMarketFeedClient
import com.example.adapters.VisualCandleScanResult
import com.example.core.ALL_MARKETS
import com.example.core.Broker
import com.example.core.ChartCropMode
import com.example.core.DynamicBacktester
import com.example.core.MarketAnalysisCoordinator
import com.example.core.MarketAnalysisReport
import com.example.core.MarketRiskGuards
import com.example.core.OcrChartData
import com.example.core.ProPlaybookEngine
import com.example.core.SignalDirection
import com.example.core.Strategies30
import com.example.core.TimeframeOption
import com.example.core.TrackedSignalRecord
import com.example.cloud.CloudJournalRepository
import com.example.core.TradeStatus
import com.example.data.SignalHistoryRepository
import com.example.data.SignalPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs

private const val TAG = "ScreenScanOverlay"
private const val CHANNEL_ID = "signal_pulse_overlay_scan"
private const val NOTIFICATION_ID = 4901
private const val AUTO_SCAN_INTERVAL_MS = 3_200L
private const val QUANT_REFRESH_INTERVAL_MS = 28_000L
private const val GEMINI_AUTO_INTERVAL_MS = 22_000L

const val EXTRA_RESULT_CODE = "extra_result_code"
const val EXTRA_RESULT_DATA = "extra_result_data"
const val EXTRA_START_AUTO_LIVE = "extra_start_auto_live"
const val ACTION_STOP_OVERLAY = "com.example.action.STOP_OVERLAY"

/**
 * Version 4.0 Human-Like Pro Full-Display Live Scanner:
 *  - Floating UP/DOWN/WAIT Logo Bubble with Win Rate % + Sniper Countdown (:08)
 *  - Tap-to-Expand Pro HUD with Multi-TF Memory (1H/5M/1M/5S)
 *  - Forming Candle Push Tracker (Strong Buyer/Seller Push & Exhaustion)
 *  - Key Level Demand/Supply Zone Memory + Round Number Detector (.000/.500/.250)
 *  - 7 Proven 1-Minute Pro Strategies + 30-Strategy Background Calibration
 *  - Mandatory Devil's Advocate Filter ("কেন লস হতে পারে?" auto-veto)
 *  - Multi-Frame Sequence Gemini AI Thinking (BEFORE -> NOW frames)
 *  - Pair Performance Coach (real Room history win-rate memory)
 *  - Tactile Haptic Vibration & Bengali/English Voice Alerts with Mute Toggle
 */
class ScreenScanOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val feedClient by lazy { MultiMarketFeedClient() }
    private val geminiVision by lazy { GeminiVisionAnalyzer() }
    private val historyRepo by lazy { SignalHistoryRepository(applicationContext) }
    private val prefs by lazy { SignalPreferences(applicationContext) }
    private val alertEngine by lazy { LiveAlertEngine(applicationContext) }
    private val pushTracker = FormingCandlePushTracker()
    private val zoneMemory = KeyLevelZoneMemory()
    private val structureDetector = MarketStructureDetector()

    private var cachedHistory: List<TrackedSignalRecord> = emptyList()
    private var zonesOverlayView: LiveChartZoneOverlayView? = null
    private var calibratorOverlayView: ChartRoiCalibratorOverlayView? = null

    private var windowManager: WindowManager? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    // Floating UP/DOWN logo bubble
    private var bubbleContainer: LinearLayout? = null
    private var bubbleArrowTv: TextView? = null
    private var bubbleSubTv: TextView? = null
    private var bubbleBg: GradientDrawable? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    // Tap-to-expand scrollable detailed info card
    private var detailCardRoot: LinearLayout? = null
    private var cardBg: GradientDrawable? = null
    private var hdrPairTv: TextView? = null
    private var hdrAiTv: TextView? = null
    private var linesBtnTv: TextView? = null
    private var soundBtnTv: TextView? = null
    private var heroVerdictTv: TextView? = null
    private var heroWinTv: TextView? = null
    private var entryTimerTv: TextView? = null
    private var tfChips = mutableMapOf<LiveTimeframeSlot, TextView>()
    private var pushTv: TextView? = null
    private var keyZoneTv: TextView? = null
    private var proStratTv: TextView? = null
    private var devilTv: TextView? = null
    private var smcTv: TextView? = null
    private var coachTv: TextView? = null
    private var conditionTv: TextView? = null
    private var intentTv: TextView? = null
    private var reasonTv: TextView? = null
    private var aiScanBtnTv: TextView? = null
    private var trackBtnTv: TextView? = null
    private var autoToggleTv: TextView? = null

    private var isCardExpanded = false
    private var captureWidth = 720
    private var captureHeight = 1280
    private var captureDensity = 320
    private var isScanning = false
    private var isGeminiRunning = false
    private var autoScanJob: Job? = null
    private var autoLiveEnabled = true

    // Live Multi-Timeframe Memory, previous frame & smoothing
    private val recentDirections = ArrayDeque<SignalDirection>()
    private val tfSlots = mutableMapOf<LiveTimeframeSlot, TimeframeScanEntry>()
    private var activeSlot: LiveTimeframeSlot = LiveTimeframeSlot.M1
    private var lastOcrData = OcrChartData()
    private var lastOcrPair = ""
    private var lastOcrPrice = ""
    private var lastOcrPriceVal = 0.0
    private var lastOcrPayout: Int? = null
    private var lastTimerSec: Int? = null
    private var lastDecimals = 5
    private var scanCounter = 0

    // Keep previous frame bitmap so Gemini sees BEFORE -> NOW candle movement!
    private var previousFrameForSeq: Bitmap? = null

    // Background 30-strategy & Gemini Vision state
    private var cachedQuantReport: MarketAnalysisReport? = null
    private var lastQuantSymbol = ""
    private var lastQuantFetchMs = 0L
    private var lastGeminiRunMs = 0L
    private var lastGeminiNoteBn = ""
    private var lastGeminiAligned = false
    private var lastGeminiDir: SignalDirection? = null
    private var lastGeminiConf: Int? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post { stopOverlayCleanly() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        serviceScope.launch {
            historyRepo.historyFlow.collect { list ->
                cachedHistory = list
            }
        }
        serviceScope.launch {
            _zonesOverlayVisible.collect { visible ->
                zonesOverlayView?.visibility = if (visible) View.VISIBLE else View.GONE
                linesBtnTv?.text = if (visible) "📈" else "📉"
            }
        }
        serviceScope.launch {
            prefs.configFlow.collect { cfg ->
                ChartRoiStore.update(cfg.chartRoi)
            }
        }
        serviceScope.launch {
            _calibratorRequested.collect { requested ->
                if (requested) {
                    _calibratorRequested.value = false
                    if (_isRunning.value) {
                        removeDetailCard()
                        showChartRoiCalibrator()
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_OVERLAY) {
            stopOverlayCleanly()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        val startAutoLive = intent?.getBooleanExtra(EXTRA_START_AUTO_LIVE, true) ?: true

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            Log.w(TAG, "Missing MediaProjection consent data; stopping overlay service.")
            stopOverlayCleanly()
            return START_NOT_STICKY
        }

        runCatching {
            alertEngine.alertsEnabled = _alertsEnabled.value
            setupProjection(resultCode, resultData)
            showFloatingLogoBubble()
            showChartZonesOverlay()
            _isRunning.value = true
            _liveSnapshot.value = LiveScanSnapshot(
                isRunning = true,
                isAutoLive = startAutoLive,
                alertsEnabled = _alertsEnabled.value,
                zonesOverlayVisible = _zonesOverlayVisible.value,
                marketConditionBn = "চার্ট স্ক্রিনে আনুন — লাইভ v6.0 স্ক্যান শুরু হচ্ছে…",
            )
            if (startAutoLive) {
                enableAutoLiveLoop()
            } else {
                triggerScanFrame(forcedSlot = null, forceGemini = false)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to start overlay projection", err)
            stopOverlayCleanly()
        }

        return START_NOT_STICKY
    }

    private fun setupProjection(resultCode: Int, resultData: Intent) {
        releaseProjection()

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(dm)
        val rawW = dm.widthPixels.coerceAtLeast(360)
        val rawH = dm.heightPixels.coerceAtLeast(640)
        val scale = if (rawW > 720) 720f / rawW.toFloat() else 1f
        captureWidth = ((rawW * scale).toInt() / 2) * 2
        captureHeight = ((rawH * scale).toInt() / 2) * 2
        captureDensity = dm.densityDpi.coerceAtLeast(160)

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = mpm.getMediaProjection(resultCode, resultData)
            ?: throw IllegalStateException("MediaProjection unavailable")
        projection.registerCallback(projectionCallback, mainHandler)
        mediaProjection = projection

        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "SignalPulseScreenScan",
            captureWidth,
            captureHeight,
            captureDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler,
        )
    }

    private fun showFloatingLogoBubble() {
        removeFloatingViews()
        val wm = windowManager ?: return

        val params = WindowManager.LayoutParams(
            dp(68),
            dp(68),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = dp(116)
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#EB0D1321"))
            setStroke(dp(3), Color.parseColor("#F5B700"))
        }
        bubbleBg = bg

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = bg
            elevation = dp(12).toFloat()
            contentDescription = "SignalPulse Live UP/DOWN Pro Scanner Logo"
        }

        val arrowTv = TextView(this).apply {
            text = "● WAIT"
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        bubbleArrowTv = arrowTv

        val subTv = TextView(this).apply {
            text = "v4 LIVE"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        bubbleSubTv = subTv

        container.addView(arrowTv)
        container.addView(subTv)

        var downX = 0f
        var downY = 0f
        var initX = 0
        var initY = 0
        var moved = false

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    initX = params.x
                    initY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (downX - event.rawX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    params.x = (initX + dx).coerceAtLeast(0)
                    params.y = (initY + dy).coerceAtLeast(dp(36))
                    runCatching { wm.updateViewLayout(v, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleDetailCard()
                    true
                }
                else -> false
            }
        }

        bubbleContainer = container
        bubbleParams = params
        wm.addView(container, params)
    }

    private fun toggleDetailCard() {
        if (isCardExpanded) {
            removeDetailCard()
        } else {
            showDetailCard()
            renderDetailCard(_liveSnapshot.value)
        }
    }

    private fun toggleAlerts() {
        val next = !_alertsEnabled.value
        _alertsEnabled.value = next
        alertEngine.alertsEnabled = next
        val cur = _liveSnapshot.value.copy(alertsEnabled = next)
        _liveSnapshot.value = cur
        soundBtnTv?.text = if (next) "🔊" else "🔇"
    }

    private fun toggleChartLines() {
        val next = !_zonesOverlayVisible.value
        _zonesOverlayVisible.value = next
        zonesOverlayView?.visibility = if (next) View.VISIBLE else View.GONE
        _liveSnapshot.value = _liveSnapshot.value.copy(zonesOverlayVisible = next)
        linesBtnTv?.text = if (next) "📈" else "📉"
    }

    private fun showChartZonesOverlay() {
        removeChartZonesOverlay()
        val wm = windowManager ?: return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        val view = LiveChartZoneOverlayView(this).apply {
            visibility = if (_zonesOverlayVisible.value) View.VISIBLE else View.GONE
        }
        zonesOverlayView = view
        runCatching { wm.addView(view, params) }
    }

    private fun removeChartZonesOverlay() {
        val v = zonesOverlayView ?: return
        runCatching { windowManager?.removeView(v) }
        zonesOverlayView = null
    }

    private fun showChartRoiCalibrator() {
        removeChartRoiCalibrator()
        val wm = windowManager ?: return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        val view = ChartRoiCalibratorOverlayView(
            context = this,
            initialBounds = ChartRoiStore.current(),
            onSave = { savedBounds ->
                serviceScope.launch {
                    prefs.saveChartRoi(savedBounds)
                    ChartRoiStore.update(savedBounds)
                }
                removeChartRoiCalibrator()
                zonesOverlayView?.invalidate()
                triggerScanFrame(forcedSlot = null, forceGemini = false)
            },
            onCancel = {
                removeChartRoiCalibrator()
            },
        )
        calibratorOverlayView = view
        runCatching { wm.addView(view, params) }
    }

    private fun removeChartRoiCalibrator() {
        val v = calibratorOverlayView ?: return
        runCatching { windowManager?.removeView(v) }
        calibratorOverlayView = null
    }

    private fun enableAutoLiveLoop() {
        autoLiveEnabled = true
        _isAutoLive.value = true
        autoScanJob?.cancel()
        autoScanJob = serviceScope.launch {
            delay(400L)
            while (isActive && autoLiveEnabled) {
                triggerScanFrame(forcedSlot = null, forceGemini = false)
                delay(AUTO_SCAN_INTERVAL_MS)
            }
        }
    }

    private fun pauseAutoLiveLoop() {
        autoLiveEnabled = false
        _isAutoLive.value = false
        autoScanJob?.cancel()
        autoScanJob = null
        _liveSnapshot.value = _liveSnapshot.value.copy(isAutoLive = false)
        renderBubble(_liveSnapshot.value)
        renderDetailCard(_liveSnapshot.value)
    }

    private fun toggleAutoLive() {
        if (autoLiveEnabled) pauseAutoLiveLoop() else enableAutoLiveLoop()
    }

    private fun triggerScanFrame(
        forcedSlot: LiveTimeframeSlot?,
        forceGemini: Boolean,
    ) {
        if (isScanning && !forceGemini) return
        if (forcedSlot != null) activeSlot = forcedSlot
        isScanning = true
        alertEngine.alertsEnabled = _alertsEnabled.value
        _liveSnapshot.value = _liveSnapshot.value.copy(isScanning = true)
        renderBubble(_liveSnapshot.value)

        serviceScope.launch {
            var frameForGemini: Bitmap? = null
            var prevForGemini: Bitmap? = null
            try {
                val frame = captureCurrentFrame()
                if (frame == null) {
                    _liveSnapshot.value = _liveSnapshot.value.copy(
                        isScanning = false,
                        marketConditionBn = "নতুন ফ্রেম অপেক্ষায় — চার্ট স্ক্রিনে রাখুন",
                    )
                    renderBubble(_liveSnapshot.value)
                    renderDetailCard(_liveSnapshot.value)
                    return@launch
                }

                scanCounter++
                // Run OCR on every scan when timer isn't locked or every 2nd tick for snappy sniper countdown
                val shouldRunOcr = forceGemini || forcedSlot != null || scanCounter <= 2 || scanCounter % 2 == 0
                if (shouldRunOcr) {
                    val ocr = withContext(Dispatchers.Default) {
                        runCatching { ChartOcrEngine.extractChartData(frame) }.getOrNull()
                    }
                    if (ocr != null) {
                        lastOcrData = ocr
                        if (ocr.detectedSymbol.isNotBlank()) lastOcrPair = ocr.detectedSymbol
                        if (ocr.detectedPrice.isNotBlank()) {
                            lastOcrPrice = ocr.detectedPrice
                            lastOcrPriceVal = ocr.detectedPrice.toDoubleOrNull() ?: lastOcrPriceVal
                            lastDecimals = ocr.detectedPrice.substringAfter('.', "").length.coerceIn(2, 5)
                        }
                        if (ocr.payoutPct != null) lastOcrPayout = ocr.payoutPct
                        if (ocr.candleTimerSec != null) lastTimerSec = ocr.candleTimerSec
                        if (forcedSlot == null) {
                            LiveTimeframeSlot.fromOcrCode(ocr.timeframeCode)?.let { detected ->
                                activeSlot = detected
                            }
                        }
                    }
                }

                val scan = ChartVisualPixelAnalyzer.analyze(
                    bitmap = frame,
                    cropMode = ChartCropMode.FULL_APP,
                    customRoi = ChartRoiStore.current(),
                )
                val now = System.currentTimeMillis()

                // 1) Store into multi-timeframe slot memory (1H / 5M / 1M / 5S)
                if (scan.hasValidChart) {
                    tfSlots[activeSlot] = TimeframeScanEntry(
                        slot = activeSlot,
                        direction = scan.direction,
                        confidencePct = scan.confidencePct,
                        trendLabelBn = scan.trendLabelBn,
                        patternBn = scan.candlePatternBn,
                        wickSummaryBn = scan.wickSummaryBn,
                        zonePositionPct = scan.zonePositionPct,
                        chopRatioPct = scan.chopRatioPct,
                        capturedAtMs = now,
                    )
                }

                // 2) Forming candle real Buyer/Seller push tracker
                val pushResult = pushTracker.recordAndEvaluate(lastOcrPriceVal, scan, now)

                // 3) Key Level Demand/Supply Zone Memory + Round Number + SMC Structure (BOS/CHoCH)
                val keyZones = zoneMemory.observeAndAnalyze(lastOcrPair, lastOcrPriceVal, lastDecimals, scan, now)
                val smcStruct = structureDetector.update(scan)

                // 4) 3-frame rolling smoothing
                recentDirections.addLast(scan.direction)
                while (recentDirections.size > 3) recentDirections.removeFirst()
                val smoothedActive = computeSmoothedDirection(recentDirections)
                val stabilityCount = recentDirections.count { it == smoothedActive }

                // 5) Background 30-strategy calibration
                maybeRefreshQuantContext(now)

                val isOtc = lastOcrPair.contains("OTC", ignoreCase = true)
                val session = MarketRiskGuards.evaluateSessionAndNews(isOtc = isOtc, nowMs = now)
                val payoutBlocked = lastOcrPayout != null && lastOcrPayout!! in 10..79

                val h1Dir = tfSlots[LiveTimeframeSlot.H1]?.takeIf { it.isFresh(now) }?.direction
                val m5Dir = tfSlots[LiveTimeframeSlot.M5]?.takeIf { it.isFresh(now) }?.direction
                val h1m5Conflict = h1Dir != null && m5Dir != null &&
                    h1Dir != SignalDirection.WAIT_HOLD &&
                    m5Dir != SignalDirection.WAIT_HOLD &&
                    h1Dir != m5Dir

                // 6) 7 Proven 1-Minute Pro Strategies
                val proEval = OneMinuteProStrategies.evaluate(
                    scan = scan,
                    push = pushResult,
                    zones = keyZones,
                    h1Dir = h1Dir,
                    m5Dir = m5Dir,
                    quant = cachedQuantReport,
                )

                val quantSummary = cachedQuantReport?.let { q ->
                    "৩০-স্ট্র্যাটেজি: ${q.direction.labelEn} (BUY ${q.buyCount}/SELL ${q.sellCount})"
                }.orEmpty()

                val fusion = LiveMultiTimeframeEngine.fuse(
                    slots = tfSlots.toMap(),
                    activeScan = scan,
                    smoothedActiveDir = smoothedActive,
                    payoutBlocked = payoutBlocked,
                    payoutPct = lastOcrPayout,
                    newsBlocked = session.isNewsRiskWindow,
                    newsWarningBn = session.newsWarningBn,
                    quantDir = cachedQuantReport?.direction,
                    quantConfPct = cachedQuantReport?.accuracyPct,
                    quantSummary = quantSummary,
                    nowMs = now,
                )

                // Combine fusion + 1m pro strategy + live forming push
                val preFilterDir = when {
                    payoutBlocked || session.isNewsRiskWindow -> SignalDirection.WAIT_HOLD
                    fusion.direction != SignalDirection.WAIT_HOLD && proEval.suggestedDirection == fusion.direction -> fusion.direction
                    fusion.direction != SignalDirection.WAIT_HOLD -> fusion.direction
                    proEval.matchedCount >= 3 && proEval.suggestedDirection != SignalDirection.WAIT_HOLD -> proEval.suggestedDirection
                    else -> SignalDirection.WAIT_HOLD
                }

                // 7) Mandatory Devil's Advocate Self-Critique ("কেন লস হতে পারে?")
                val devil = DevilsAdvocateFilter.critique(
                    proposedDir = preFilterDir,
                    scan = scan,
                    push = pushResult,
                    zones = keyZones,
                    payoutBlocked = payoutBlocked,
                    newsBlocked = session.isNewsRiskWindow,
                    h1m5Conflict = h1m5Conflict,
                )

                // 8) Sniper Candle-Close Timer, Pair Coach & Consecutive Loss Discipline Guard
                val timerEval = SniperTimerEvaluator.evaluate(lastTimerSec)
                val pairCoach = PairPerformanceCoach.evaluate(lastOcrPair, cachedHistory)
                var lossStreak = 0
                for (rec in cachedHistory.sortedByDescending { it.openedAtMs }) {
                    when (rec.status) {
                        TradeStatus.LOSS -> lossStreak++
                        TradeStatus.WIN -> break
                        else -> continue
                    }
                }
                val disciplineAlert = when {
                    lossStreak >= 3 -> "🛑 টানা $lossStreak লস হয়েছে — এখন বিরতি নিন, Martingale করবেন না!"
                    lossStreak == 2 -> "⚠ টানা ২ লস — রিস্ক ১%-এ নামিয়ে শুধু সেরা সেটআপ নিন।"
                    else -> ""
                }

                val hasFirebase = runCatching { FirebaseApp.getApps(applicationContext).isNotEmpty() }.getOrDefault(false)
                val shouldRunGemini = hasFirebase && !isGeminiRunning &&
                    (forceGemini || (now - lastGeminiRunMs) >= GEMINI_AUTO_INTERVAL_MS)

                if (shouldRunGemini) {
                    frameForGemini = frame.copy(Bitmap.Config.ARGB_8888, false)
                    prevForGemini = previousFrameForSeq?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, false)
                }

                // Keep compact copy as previous frame for next BEFORE -> NOW sequence comparison
                previousFrameForSeq?.recycle()
                previousFrameForSeq = Bitmap.createScaledBitmap(frame, (frame.width / 2).coerceAtLeast(160), (frame.height / 2).coerceAtLeast(240), true)
                frame.recycle()

                val geminiFresh = lastGeminiRunMs > 0L && (now - lastGeminiRunMs) <= 45_000L
                val finalDir = when {
                    payoutBlocked || session.isNewsRiskWindow || devil.vetoToWait -> SignalDirection.WAIT_HOLD
                    geminiFresh && lastGeminiDir != null && lastGeminiDir == preFilterDir -> preFilterDir
                    geminiFresh && lastGeminiDir == SignalDirection.WAIT_HOLD && devil.blockersBn.isNotEmpty() -> SignalDirection.WAIT_HOLD
                    else -> preFilterDir
                }

                val boostedWin = when (finalDir) {
                    SignalDirection.CALL_BUY, SignalDirection.PUT_SELL -> {
                        var w = fusion.winRatePct
                        if (proEval.suggestedDirection == finalDir) w += proEval.matchedCount.coerceAtMost(4)
                        if ((finalDir == SignalDirection.CALL_BUY && pushResult.state == CandlePushState.BUYER_PUSH_UP) ||
                            (finalDir == SignalDirection.PUT_SELL && pushResult.state == CandlePushState.SELLER_PUSH_DOWN)
                        ) w += 3
                        if (pairCoach.isRiskyPair) w -= 6
                        if (geminiFresh && lastGeminiConf != null) w = ((w * 0.52f) + (lastGeminiConf!! * 0.48f)).toInt()
                        w.coerceIn(54, 91)
                    }
                    SignalDirection.WAIT_HOLD -> minOf(50, fusion.winRatePct)
                }

                val next1mText = when (finalDir) {
                    SignalDirection.CALL_BUY -> "নেক্সট ১ মিনিট: UP (BUY) ▲"
                    SignalDirection.PUT_SELL -> "নেক্সট ১ মিনিট: DOWN (SELL) ▼"
                    SignalDirection.WAIT_HOLD -> if (devil.vetoToWait) "লস-ফিল্টার: NO TRADE 🚫" else "নেক্সট ১ মিনিট: WAIT"
                }

                val richGeminiContext = buildString {
                    appendLine(fusion.contextForGemini)
                    appendLine("Forming candle push: ${pushResult.state.labelBn} — ${pushResult.detailBn}")
                    appendLine("Key levels: ${keyZones.summaryBn} | ${keyZones.buyerZoneNoteBn} | ${keyZones.sellerZoneNoteBn}")
                    appendLine("Round Number: ${keyZones.roundNumberNoteBn}")
                    appendLine("1M Pro Strategies: ${proEval.summaryBn}")
                    appendLine("Devil's Advocate check: ${devil.questionAnswerBn}")
                    if (timerEval.seconds != null) appendLine("Broker candle timer: ${timerEval.seconds}s remaining (${timerEval.urgency.name})")
                    if (smcStruct.codeLabel.isNotBlank()) appendLine("SMC Structure: ${smcStruct.codeLabel} — ${smcStruct.detailBn}")
                    if (pairCoach.totalSettled >= 2) appendLine("User history on pair: ${pairCoach.noteBn}")
                }
                val confBreakdown = "MTF ${fusion.freshCount}/4 · Pro ${proEval.matchedCount}/7 · ${if (pushResult.state == CandlePushState.NEUTRAL_FLOW) "Neutral" else "Push✓"}" +
                    if (smcStruct.codeLabel.isNotBlank()) " · ${smcStruct.codeLabel}" else ""

                val snap = LiveScanSnapshot(
                    isRunning = true,
                    isAutoLive = autoLiveEnabled,
                    isScanning = false,
                    isGeminiRunning = isGeminiRunning || shouldRunGemini,
                    activeSlot = activeSlot,
                    pairSymbol = lastOcrPair.ifBlank { "লাইভ চার্ট" },
                    entryPriceText = lastOcrPrice.ifBlank { "স্ক্যান হচ্ছে…" },
                    entryPriceValue = lastOcrPriceVal,
                    payoutPct = lastOcrPayout,
                    direction = finalDir,
                    next1mLabelBn = next1mText,
                    winRatePct = boostedWin,
                    marketConditionBn = fusion.marketConditionBn,
                    marketIntentBn = fusion.marketIntentBn,
                    reasonBn = if (geminiFresh && lastGeminiNoteBn.isNotBlank()) {
                        "Gemini AI: $lastGeminiNoteBn"
                    } else {
                        fusion.summaryReasonBn
                    },
                    riskWarningBn = devil.blockersBn.firstOrNull() ?: session.newsWarningBn ?: scan.riskReasonsBn.firstOrNull(),
                    engineBadgeBn = when {
                        geminiFresh && lastGeminiAligned -> "Gemini v5 + AR"
                        cachedQuantReport != null -> "Brain v5 + AR"
                        hasFirebase -> "Gemini v5 Ready"
                        else -> "Price Action v5 + AR"
                    },
                    slots = tfSlots.toMap(),
                    quantSummaryBn = quantSummary,
                    updatedAtMs = now,
                    decimals = lastDecimals,
                    stabilityLabel = "$stabilityCount/${recentDirections.size}",
                    geminiAligned = geminiFresh && lastGeminiAligned,
                    pushState = pushResult.state,
                    pushLabelBn = pushResult.state.labelBn + if (pushResult.deltaPriceText.isNotBlank()) " (${pushResult.deltaPriceText})" else "",
                    pushDetailBn = pushResult.detailBn,
                    keyLevelsBn = keyZones.summaryBn,
                    buyerZoneNoteBn = keyZones.buyerZoneNoteBn,
                    sellerZoneNoteBn = keyZones.sellerZoneNoteBn,
                    roundNumberNoteBn = keyZones.roundNumberNoteBn,
                    proStrategiesBn = proEval.summaryBn,
                    matchedProCount = proEval.matchedCount,
                    devilsAdvocateBn = devil.questionAnswerBn,
                    devilsVetoed = devil.vetoToWait,
                    timerSeconds = timerEval.seconds,
                    timerUrgency = timerEval.urgency,
                    timerLabelBn = timerEval.labelBn,
                    pairCoachNoteBn = pairCoach.noteBn,
                    pairCoachRisky = pairCoach.isRiskyPair,
                    alertsEnabled = _alertsEnabled.value,
                    zonesOverlayVisible = _zonesOverlayVisible.value,
                    smcStructureCode = smcStruct.codeLabel,
                    smcStructureDetailBn = smcStruct.detailBn,
                    confidenceBreakdownBn = confBreakdown,
                    disciplineAlertBn = disciplineAlert,
                )

                _liveSnapshot.value = snap
                MultiPairHeatmapStore.record(snap)
                renderBubble(snap)
                renderDetailCard(snap)
                zonesOverlayView?.updateState(
                    zones = keyZones.activeZones,
                    decimals = lastDecimals,
                    currentZonePct = scan.zonePositionPct,
                    pushState = pushResult.state,
                    nearRoundNumber = keyZones.nearRoundNumber,
                    roundNumberLabel = keyZones.roundNumberNoteBn,
                    smcLabelBn = smcStruct.codeLabel,
                    devilsVetoed = devil.vetoToWait,
                    roi = ChartRoiStore.current(),
                )

                // 9) Fire tactile vibration / voice cue with smart deduplication
                alertEngine.onLiveSignal(
                    direction = finalDir,
                    winRatePct = boostedWin,
                    timerUrgency = timerEval.urgency,
                    vetoedToWait = devil.vetoToWait,
                )

                if (frameForGemini != null) {
                    launchGeminiDeepAnalysis(
                        nowBmp = frameForGemini,
                        prevBmp = prevForGemini,
                        scan = scan,
                        multiTfContext = richGeminiContext,
                        session = session,
                    )
                    frameForGemini = null
                    prevForGemini = null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Live scan tick failed", e)
                frameForGemini?.recycle()
                prevForGemini?.recycle()
            } finally {
                isScanning = false
                val cur = _liveSnapshot.value.copy(isScanning = false)
                _liveSnapshot.value = cur
                renderBubble(cur)
            }
        }
    }

    private fun launchGeminiDeepAnalysis(
        nowBmp: Bitmap,
        prevBmp: Bitmap?,
        scan: VisualCandleScanResult,
        multiTfContext: String,
        session: com.example.core.MarketSessionRiskReport,
    ) {
        isGeminiRunning = true
        lastGeminiRunMs = System.currentTimeMillis()
        serviceScope.launch {
            try {
                val report = geminiVision.analyzeChartImage(
                    context = applicationContext,
                    bitmap = nowBmp,
                    broker = Broker.QUOTEX,
                    timeframe = TimeframeOption.M1,
                    ocrData = lastOcrData,
                    overrideSymbol = lastOcrPair,
                    overridePrice = lastOcrPriceVal,
                    decimals = lastDecimals,
                    visualScan = scan,
                    calibratedQuantReport = cachedQuantReport,
                    sessionGuard = session,
                    payoutOverridePct = lastOcrPayout,
                    extraMultiTfContext = multiTfContext,
                    previousFrameBitmap = prevBmp,
                )
                lastGeminiDir = report.direction
                lastGeminiConf = report.confidencePct
                lastGeminiAligned = !report.usedOcrOnlyFallback
                lastGeminiNoteBn = report.whyDecisionBodyBn.ifBlank { report.summaryBn }.take(180)

                val cur = _liveSnapshot.value
                val mergedDir = when {
                    cur.devilsVetoed -> SignalDirection.WAIT_HOLD
                    report.direction == SignalDirection.WAIT_HOLD && cur.direction != SignalDirection.WAIT_HOLD -> SignalDirection.WAIT_HOLD
                    report.direction != SignalDirection.WAIT_HOLD -> report.direction
                    else -> cur.direction
                }
                val updated = cur.copy(
                    isGeminiRunning = false,
                    geminiAligned = lastGeminiAligned,
                    direction = mergedDir,
                    next1mLabelBn = when (mergedDir) {
                        SignalDirection.CALL_BUY -> "নেক্সট ১ মিনিট: UP (BUY) ▲"
                        SignalDirection.PUT_SELL -> "নেক্সট ১ মিনিট: DOWN (SELL) ▼"
                        SignalDirection.WAIT_HOLD -> if (cur.devilsVetoed) "লস-ফিল্টার: NO TRADE 🚫" else "নেক্সট ১ মিনিট: WAIT"
                    },
                    winRatePct = if (mergedDir == SignalDirection.WAIT_HOLD) {
                        minOf(50, report.confidencePct)
                    } else {
                        ((cur.winRatePct * 0.45f) + (report.confidencePct * 0.55f)).toInt().coerceIn(50, 91)
                    },
                    reasonBn = "Gemini AI: $lastGeminiNoteBn",
                    entryPriceText = if (report.exactPrice > 0.0) {
                        "%.${lastDecimals}f".format(report.exactPrice)
                    } else cur.entryPriceText,
                    entryPriceValue = if (report.exactPrice > 0.0) report.exactPrice else cur.entryPriceValue,
                    engineBadgeBn = if (lastGeminiAligned) "Gemini v4 + Multi-TF" else "Brain v4 + 30 Strat",
                )
                _liveSnapshot.value = updated
                renderBubble(updated)
                renderDetailCard(updated)
            } catch (e: Exception) {
                Log.w(TAG, "Gemini overlay analysis failed", e)
            } finally {
                nowBmp.recycle()
                prevBmp?.recycle()
                isGeminiRunning = false
                _liveSnapshot.value = _liveSnapshot.value.copy(isGeminiRunning = false)
                renderDetailCard(_liveSnapshot.value)
            }
        }
    }

    private fun maybeRefreshQuantContext(nowMs: Long) {
        if (lastOcrPair.isBlank()) return
        if (lastOcrPair == lastQuantSymbol && (nowMs - lastQuantFetchMs) < QUANT_REFRESH_INTERVAL_MS) return
        val compact = lastOcrPair.uppercase().replace(Regex("[^A-Z0-9]"), "")
        val matched = ALL_MARKETS.firstOrNull { m ->
            val mid = m.id.replace("_", "")
            mid == compact || mid.replace("OTC", "") == compact.replace("OTC", "")
        } ?: return

        lastQuantSymbol = lastOcrPair
        lastQuantFetchMs = nowMs
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = feedClient.fetchCandles(market = matched, timeframe = TimeframeOption.M1).getOrNull() ?: return@runCatching
                if (raw.candles.size < 15) return@runCatching
                val effPrice = if (lastOcrPriceVal > 0.0) lastOcrPriceVal else raw.currentPrice
                val backtest = DynamicBacktester.evaluate(raw.candles)
                val playbook = ProPlaybookEngine.evaluate(matched, raw.candles, raw.candles5m, effPrice, hasBridge5s = false)
                val eval = Strategies30.evaluateAll(raw.candles)
                val local = MarketAnalysisCoordinator.calculateLocalDecision(
                    votes = eval.votes,
                    technicals = eval.technicals,
                    playbook = playbook,
                    categoryWeights = backtest?.categoryWeights.orEmpty(),
                )
                cachedQuantReport = MarketAnalysisCoordinator.blendReport(
                    id = UUID.randomUUID().toString(),
                    broker = Broker.QUOTEX,
                    market = matched,
                    timeframe = TimeframeOption.M1,
                    userBias = com.example.core.UserBias.NONE,
                    dataSourceLabel = raw.sourceLabel,
                    usedSearchFallback = false,
                    candles = raw.candles,
                    candles5m = raw.candles5m,
                    currentPrice = effPrice,
                    medianLivePrice = effPrice,
                    liveQuotes = emptyList(),
                    changePct = raw.changePct,
                    votes = eval.votes,
                    technicals = eval.technicals,
                    playbook = playbook,
                    local = local,
                    gemini = com.example.core.GeminiVerification(ok = false),
                    backtest = backtest,
                )
            }
        }
    }

    private fun saveCurrentSnapshotToHistory() {
        val snap = _liveSnapshot.value
        val now = System.currentTimeMillis()
        val entry = snap.entryPriceValue
        val pip = if (snap.decimals <= 2) 0.1 else if (snap.decimals == 3) 0.01 else 0.0001
        val sl = if (snap.direction == SignalDirection.PUT_SELL) entry + pip * 8 else (entry - pip * 8).coerceAtLeast(pip)
        val tp = if (snap.direction == SignalDirection.PUT_SELL) (entry - pip * 14).coerceAtLeast(pip) else entry + pip * 14
        val record = TrackedSignalRecord(
            id = UUID.randomUUID().toString(),
            brokerName = Broker.QUOTEX.displayName,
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
            noteBn = "v6 (${snap.activeSlot.code}, ${snap.matchedProCount}/7): ${snap.pushLabelBn.take(40)}",
            decimals = snap.decimals,
        )
        serviceScope.launch {
            historyRepo.save(record)
            // Optional silent cloud backup when user has signed in with Google
            runCatching {
                if (FirebaseApp.getApps(applicationContext).isNotEmpty() &&
                    !FirebaseAuth.getInstance().currentUser?.uid.isNullOrBlank()
                ) {
                    CloudJournalRepository(applicationContext).saveNewOrKeepExisting(record)
                }
            }
            trackBtnTv?.text = "ট্র্যাকড ✓"
            trackBtnTv?.setTextColor(Color.parseColor("#34D399"))
            delay(2000L)
            trackBtnTv?.text = "ট্র্যাক"
            trackBtnTv?.setTextColor(Color.parseColor("#22D3EE"))
        }
    }

    private fun renderBubble(snap: LiveScanSnapshot) {
        val arrow = bubbleArrowTv ?: return
        val sub = bubbleSubTv ?: return
        val bg = bubbleBg ?: return

        val (dirText, strokeHex, fillHex, textHex) = when {
            snap.timerUrgency == TimerUrgency.ENTER_NOW && snap.direction == SignalDirection.CALL_BUY ->
                listOf("▲ GO", "#34D399", "#F5064E3B", "#6EE7B7")
            snap.timerUrgency == TimerUrgency.ENTER_NOW && snap.direction == SignalDirection.PUT_SELL ->
                listOf("▼ GO", "#FB7185", "#F57F1D1D", "#FECDD3")
            snap.direction == SignalDirection.CALL_BUY ->
                listOf("▲ UP", "#34D399", "#E6062E22", "#34D399")
            snap.direction == SignalDirection.PUT_SELL ->
                listOf("▼ DN", "#FB7185", "#E63B0A16", "#FB7185")
            else ->
                listOf("● WAIT", "#F5B700", "#E61F1804", "#F5B700")
        }

        arrow.text = if (snap.isScanning) "$dirText…" else dirText
        arrow.setTextColor(Color.parseColor(textHex))
        sub.text = buildString {
            if (snap.winRatePct > 0) append("${snap.winRatePct}%") else append("TAP")
            if (snap.timerSeconds != null) append(" :${"%02d".format(snap.timerSeconds)}")
        }
        bg.setColor(Color.parseColor(fillHex))
        bg.setStroke(dp(3), Color.parseColor(strokeHex))
    }

    private fun showDetailCard() {
        val wm = windowManager ?: return
        if (detailCardRoot != null) return
        isCardExpanded = true

        val maxH = (resources.displayMetrics.heightPixels * 0.72f).toInt().coerceAtLeast(dp(300))
        val params = WindowManager.LayoutParams(
            dp(322),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(36)
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(Color.parseColor("#F20A0F1A"))
            setStroke(dp(2), Color.parseColor("#22D3EE"))
        }
        cardBg = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = bg
            elevation = dp(14).toFloat()
        }

        // Row 1: Pair + AI Badge + Sound Toggle + Minimize
        val hdrRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pairTv = TextView(this).apply {
            text = "লাইভ চার্ট"
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        hdrPairTv = pairTv

        val aiTv = TextView(this).apply {
            text = "Brain v4"
            setTextColor(Color.parseColor("#22D3EE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = dp(6).toFloat()
                setColor(Color.parseColor("#221D4ED8"))
            }
        }
        hdrAiTv = aiTv

        val calTv = TextView(this).apply {
            text = "📐"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(5), dp(2), dp(2), dp(2))
            setOnClickListener {
                removeDetailCard()
                showChartRoiCalibrator()
            }
        }

        val linesTv = TextView(this).apply {
            text = if (_zonesOverlayVisible.value) "📈" else "📉"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(6), dp(2), dp(2), dp(2))
            setOnClickListener { toggleChartLines() }
        }
        linesBtnTv = linesTv

        val sndTv = TextView(this).apply {
            text = if (_alertsEnabled.value) "🔊" else "🔇"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(6), dp(2), dp(4), dp(2))
            setOnClickListener { toggleAlerts() }
        }
        soundBtnTv = sndTv

        val minBtn = TextView(this).apply {
            text = " — "
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, 0, 0)
            setOnClickListener { removeDetailCard() }
        }
        hdrRow.addView(pairTv)
        hdrRow.addView(aiTv)
        hdrRow.addView(calTv)
        hdrRow.addView(linesTv)
        hdrRow.addView(sndTv)
        hdrRow.addView(minBtn)

        // Scrollable Body so it never clips on short screens
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            isVerticalScrollBarEnabled = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        scroll.addView(body)

        // Hero Next 1m UP/DOWN + Big Win Rate %
        val heroRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val verdictTv = TextView(this).apply {
            text = "নেক্সট ১ মিনিট: WAIT"
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        heroVerdictTv = verdictTv

        val winTv = TextView(this).apply {
            text = "—%"
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        heroWinTv = winTv
        heroRow.addView(verdictTv)
        heroRow.addView(winTv)

        val eTimerTv = TextView(this).apply {
            text = "Entry: স্ক্যান হচ্ছে…"
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(4))
        }
        entryTimerTv = eTimerTv

        // Multi-Timeframe interactive memory bar (1H | 5M | 1M | 5S)
        val tfRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(5))
        }
        tfChips.clear()
        LiveTimeframeSlot.entries.forEach { slot ->
            val chip = TextView(this).apply {
                text = "${slot.code} ·"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), dp(5), dp(4), dp(5))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (slot != LiveTimeframeSlot.S5) dp(4) else 0
                }
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(Color.parseColor("#1E293B"))
                    setStroke(dp(1), Color.parseColor("#334155"))
                }
                setOnClickListener { triggerScanFrame(forcedSlot = slot, forceGemini = false) }
            }
            tfChips[slot] = chip
            tfRow.addView(chip)
        }

        val pTv = makeInfoLine("#38BDF8", bold = true)
        pushTv = pTv
        val zTv = makeInfoLine("#FDE68A", bold = false)
        keyZoneTv = zTv
        val prTv = makeInfoLine("#A7F3D0", bold = true)
        proStratTv = prTv
        val dvTv = makeInfoLine("#FDA4AF", bold = true)
        devilTv = dvTv
        val smcLineTv = makeInfoLine("#67E8F9", bold = true)
        smcTv = smcLineTv
        val cchTv = makeInfoLine("#C4B5FD", bold = false)
        coachTv = cchTv
        val condTv = makeInfoLine("#38BDF8", bold = true)
        conditionTv = condTv
        val intTv = makeInfoLine("#E2E8F0", bold = false)
        intentTv = intTv
        val rsnTv = makeInfoLine("#94A3B8", bold = false)
        reasonTv = rsnTv

        body.addView(heroRow)
        body.addView(eTimerTv)
        body.addView(tfRow)
        body.addView(smcLineTv)
        body.addView(pTv)
        body.addView(zTv)
        body.addView(prTv)
        body.addView(dvTv)
        body.addView(cchTv)
        body.addView(condTv)
        body.addView(intTv)
        body.addView(rsnTv)

        // Clamp scroll height naturally for smaller screens
        scroll.post {
            if (scroll.height > maxH) {
                scroll.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxH)
            }
        }

        // Bottom Actions (AI স্ক্যান | ট্র্যাক | পজ/চালু | বন্ধ)
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }

        val aiBtn = makeChipButton("AI স্ক্যান", "#22D3EE") {
            triggerScanFrame(forcedSlot = null, forceGemini = true)
        }
        aiScanBtnTv = aiBtn

        val trkBtn = makeChipButton("ট্র্যাক", "#34D399") {
            saveCurrentSnapshotToHistory()
        }
        trackBtnTv = trkBtn

        val pauseBtn = makeChipButton(if (autoLiveEnabled) "পজ" else "চালু", "#F5B700") {
            toggleAutoLive()
        }
        autoToggleTv = pauseBtn

        val stopBtn = makeChipButton("বন্ধ", "#FB7185") {
            stopOverlayCleanly()
        }

        btnRow.addView(aiBtn)
        btnRow.addView(trkBtn)
        btnRow.addView(pauseBtn)
        btnRow.addView(stopBtn)

        root.addView(hdrRow)
        root.addView(scroll)
        root.addView(btnRow)

        detailCardRoot = root
        wm.addView(root, params)
    }

    private fun makeInfoLine(colorHex: String, bold: Boolean): TextView =
        TextView(this).apply {
            setTextColor(Color.parseColor(colorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2), 0, dp(2))
            maxLines = 2
        }

    private fun makeChipButton(label: String, colorHex: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(colorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(5), dp(7), dp(5), dp(7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(4)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#111827"))
                setStroke(dp(1), Color.parseColor(colorHex))
            }
            setOnClickListener { onClick() }
        }

    private fun renderDetailCard(snap: LiveScanSnapshot) {
        if (detailCardRoot == null) return
        val accentHex = when (snap.direction) {
            SignalDirection.CALL_BUY -> "#34D399"
            SignalDirection.PUT_SELL -> "#FB7185"
            SignalDirection.WAIT_HOLD -> "#F5B700"
        }
        cardBg?.setStroke(dp(2), Color.parseColor(accentHex))

        hdrPairTv?.text = buildString {
            append(snap.pairSymbol.ifBlank { "লাইভ চার্ট" })
            if (snap.payoutPct != null) append(" · ${snap.payoutPct}%")
        }
        hdrAiTv?.text = if (snap.isGeminiRunning) "Gemini…" else snap.engineBadgeBn
        linesBtnTv?.text = if (snap.zonesOverlayVisible) "📈" else "📉"
        soundBtnTv?.text = if (snap.alertsEnabled) "🔊" else "🔇"
        smcTv?.text = buildString {
            if (snap.smcStructureCode.isNotBlank()) append("SMC: ${snap.smcStructureCode}")
            if (snap.confidenceBreakdownBn.isNotBlank()) {
                if (isNotEmpty()) append("  |  ")
                append(snap.confidenceBreakdownBn)
            }
        }
        smcTv?.visibility = if (!smcTv?.text.isNullOrBlank()) View.VISIBLE else View.GONE

        heroVerdictTv?.text = snap.next1mLabelBn
        heroVerdictTv?.setTextColor(Color.parseColor(accentHex))
        heroWinTv?.text = if (snap.winRatePct > 0) "${snap.winRatePct}%" else "—%"
        heroWinTv?.setTextColor(Color.parseColor(accentHex))

        entryTimerTv?.text = buildString {
            append(
                when (snap.direction) {
                    SignalDirection.CALL_BUY -> "BUY Entry: ${snap.entryPriceText}"
                    SignalDirection.PUT_SELL -> "SELL Entry: ${snap.entryPriceText}"
                    SignalDirection.WAIT_HOLD -> "প্রাইস: ${snap.entryPriceText}"
                },
            )
            if (snap.timerLabelBn.isNotBlank()) append("  |  ${snap.timerLabelBn}")
        }

        pushTv?.text = "পুশ: ${snap.pushLabelBn.ifBlank { "পর্যবেক্ষণ চলছে" }}"
        pushTv?.setTextColor(
            Color.parseColor(
                when (snap.pushState) {
                    CandlePushState.BUYER_PUSH_UP -> "#34D399"
                    CandlePushState.SELLER_PUSH_DOWN -> "#FB7185"
                    CandlePushState.EXHAUSTION_TRAP -> "#F59E0B"
                    CandlePushState.NEUTRAL_FLOW -> "#94A3B8"
                },
            ),
        )
        keyZoneTv?.text = "জোন: ${snap.keyLevelsBn.ifBlank { "মাপছে…" }}"
        proStratTv?.text = snap.proStrategiesBn.ifBlank { "৭টি ১M প্রো-লজিক যাচাই চলছে…" }
        devilTv?.text = snap.disciplineAlertBn.ifBlank { snap.devilsAdvocateBn.ifBlank { "সেল্ফ-চেক প্রস্তুত" } }
        coachTv?.text = snap.pairCoachNoteBn
        coachTv?.visibility = if (snap.pairCoachNoteBn.isNotBlank()) View.VISIBLE else View.GONE

        conditionTv?.text = "কন্ডিশন: ${snap.marketConditionBn}"
        intentTv?.text = snap.marketIntentBn
        reasonTv?.text = snap.reasonBn.ifBlank { snap.riskWarningBn.orEmpty() }

        val now = System.currentTimeMillis()
        LiveTimeframeSlot.entries.forEach { slot ->
            val chip = tfChips[slot] ?: return@forEach
            val entry = snap.slots[slot]?.takeIf { it.isFresh(now) }
            val arrow = when (entry?.direction) {
                SignalDirection.CALL_BUY -> "▲"
                SignalDirection.PUT_SELL -> "▼"
                SignalDirection.WAIT_HOLD -> "—"
                null -> "·"
            }
            val colorHex = when {
                entry == null -> "#94A3B8"
                entry.direction == SignalDirection.CALL_BUY -> "#34D399"
                entry.direction == SignalDirection.PUT_SELL -> "#FB7185"
                else -> "#F5B700"
            }
            val isActive = snap.activeSlot == slot
            chip.text = "${slot.code} $arrow"
            chip.setTextColor(Color.parseColor(colorHex))
            chip.background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor(if (isActive) "#1E293B" else "#0F172A"))
                setStroke(dp(if (isActive) 2 else 1), Color.parseColor(if (isActive) "#22D3EE" else colorHex))
            }
        }

        aiScanBtnTv?.text = if (snap.isGeminiRunning) "AI চলছে…" else "AI স্ক্যান"
        autoToggleTv?.text = if (snap.isAutoLive) "পজ" else "চালু"
        autoToggleTv?.setTextColor(Color.parseColor(if (snap.isAutoLive) "#F5B700" else "#34D399"))
    }

    private fun computeSmoothedDirection(buffer: ArrayDeque<SignalDirection>): SignalDirection {
        if (buffer.isEmpty()) return SignalDirection.WAIT_HOLD
        val buys = buffer.count { it == SignalDirection.CALL_BUY }
        val sells = buffer.count { it == SignalDirection.PUT_SELL }
        return when {
            buys >= 2 -> SignalDirection.CALL_BUY
            sells >= 2 -> SignalDirection.PUT_SELL
            buffer.size == 1 -> buffer.last()
            else -> SignalDirection.WAIT_HOLD
        }
    }

    private fun captureCurrentFrame(): Bitmap? {
        val reader = imageReader ?: return null
        val image = reader.acquireLatestImage() ?: return null
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * captureWidth
            val paddedWidth = captureWidth + rowPadding / pixelStride
            val padded = Bitmap.createBitmap(paddedWidth, captureHeight, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(padded, 0, 0, captureWidth, captureHeight)
            if (cropped !== padded) padded.recycle()
            cropped
        } finally {
            image.close()
        }
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun removeDetailCard() {
        isCardExpanded = false
        val v = detailCardRoot ?: return
        runCatching { windowManager?.removeView(v) }
        detailCardRoot = null
        hdrPairTv = null
        hdrAiTv = null
        linesBtnTv = null
        soundBtnTv = null
        heroVerdictTv = null
        heroWinTv = null
        entryTimerTv = null
        pushTv = null
        keyZoneTv = null
        proStratTv = null
        devilTv = null
        smcTv = null
        coachTv = null
        conditionTv = null
        intentTv = null
        reasonTv = null
        aiScanBtnTv = null
        trackBtnTv = null
        autoToggleTv = null
        cardBg = null
        tfChips.clear()
    }

    private fun removeFloatingViews() {
        removeDetailCard()
        removeChartRoiCalibrator()
        removeChartZonesOverlay()
        val b = bubbleContainer ?: return
        runCatching { windowManager?.removeView(b) }
        bubbleContainer = null
        bubbleArrowTv = null
        bubbleSubTv = null
        bubbleBg = null
        bubbleParams = null
    }

    private fun releaseProjection() {
        autoScanJob?.cancel()
        autoScanJob = null
        autoLiveEnabled = false
        _isAutoLive.value = false
        previousFrameForSeq?.recycle()
        previousFrameForSeq = null
        pushTracker.reset()
        structureDetector.reset()
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
    }

    private fun stopOverlayCleanly() {
        _isRunning.value = false
        _isAutoLive.value = false
        _liveSnapshot.value = LiveScanSnapshot(isRunning = false, alertsEnabled = _alertsEnabled.value)
        removeFloatingViews()
        releaseProjection()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "SignalPulse Live Pro Scanner",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenScanOverlayService::class.java).apply { action = ACTION_STOP_OVERLAY },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SignalPulse Live Brain v6.0 চালু")
            .setContentText("ভাসমান UP/DOWN লোগোতে ট্যাপ করে সম্পূর্ণ AI রিপোর্ট দেখুন।")
            .setContentIntent(openIntent)
            .addAction(0, "বন্ধ করুন", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        _isRunning.value = false
        _isAutoLive.value = false
        _liveSnapshot.value = LiveScanSnapshot(isRunning = false, alertsEnabled = _alertsEnabled.value)
        serviceScope.cancel()
        alertEngine.release()
        removeFloatingViews()
        releaseProjection()
        super.onDestroy()
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isAutoLive = MutableStateFlow(false)
        val isAutoLive: StateFlow<Boolean> = _isAutoLive.asStateFlow()

        private val _alertsEnabled = MutableStateFlow(true)
        val alertsEnabled: StateFlow<Boolean> = _alertsEnabled.asStateFlow()

        private val _zonesOverlayVisible = MutableStateFlow(true)
        val zonesOverlayVisible: StateFlow<Boolean> = _zonesOverlayVisible.asStateFlow()

        private val _calibratorRequested = MutableStateFlow(false)

        private val _liveSnapshot = MutableStateFlow(LiveScanSnapshot())
        val liveSnapshot: StateFlow<LiveScanSnapshot> = _liveSnapshot.asStateFlow()

        fun setAlertsEnabled(enabled: Boolean) {
            _alertsEnabled.value = enabled
            _liveSnapshot.value = _liveSnapshot.value.copy(alertsEnabled = enabled)
        }

        fun setZonesOverlayVisible(visible: Boolean) {
            _zonesOverlayVisible.value = visible
            _liveSnapshot.value = _liveSnapshot.value.copy(zonesOverlayVisible = visible)
        }

        fun requestRoiCalibration() {
            _calibratorRequested.value = true
        }

        fun start(context: Context, resultCode: Int, data: Intent, startAutoLive: Boolean = true) {
            val intent = Intent(context, ScreenScanOverlayService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_START_AUTO_LIVE, startAutoLive)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, ScreenScanOverlayService::class.java).apply {
                    action = ACTION_STOP_OVERLAY
                },
            )
        }
    }
}
