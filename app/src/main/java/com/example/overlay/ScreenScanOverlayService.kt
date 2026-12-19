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
import com.example.core.TradeStatus
import com.example.data.SignalHistoryRepository
import com.google.firebase.FirebaseApp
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
private const val AUTO_SCAN_INTERVAL_MS = 3_500L
private const val QUANT_REFRESH_INTERVAL_MS = 28_000L
private const val GEMINI_AUTO_INTERVAL_MS = 22_000L

const val EXTRA_RESULT_CODE = "extra_result_code"
const val EXTRA_RESULT_DATA = "extra_result_data"
const val EXTRA_START_AUTO_LIVE = "extra_start_auto_live"
const val ACTION_STOP_OVERLAY = "com.example.action.STOP_OVERLAY"

/**
 * Full-display live screen scanner powered by:
 *  - Multi-Timeframe Memory (1H, 5M, 1M, 5S) fusing structure & micro momentum
 *  - Floating UP/DOWN/WAIT Logo Bubble showing direction + accuracy right on the logo
 *  - Tap-to-Expand Pro HUD Card showing exact Entry Price, Win Rate %, Market Condition,
 *    Market Intent, Gemini AI Vision + 30-Strategy Engine reasoning, and History tracking.
 */
class ScreenScanOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val feedClient by lazy { MultiMarketFeedClient() }
    private val geminiVision by lazy { GeminiVisionAnalyzer() }
    private val historyRepo by lazy { SignalHistoryRepository(applicationContext) }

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

    // Tap-to-expand detailed info card
    private var detailCardView: LinearLayout? = null
    private var cardBg: GradientDrawable? = null
    private var hdrPairTv: TextView? = null
    private var hdrAiTv: TextView? = null
    private var heroVerdictTv: TextView? = null
    private var heroWinTv: TextView? = null
    private var entryPriceTv: TextView? = null
    private var conditionTv: TextView? = null
    private var intentTv: TextView? = null
    private var reasonTv: TextView? = null
    private var tfChips = mutableMapOf<LiveTimeframeSlot, TextView>()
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

    // Live Multi-Timeframe Memory & smoothing
    private val recentDirections = ArrayDeque<SignalDirection>()
    private val tfSlots = mutableMapOf<LiveTimeframeSlot, TimeframeScanEntry>()
    private var activeSlot: LiveTimeframeSlot = LiveTimeframeSlot.M1
    private var lastOcrData = OcrChartData()
    private var lastOcrPair = ""
    private var lastOcrPrice = ""
    private var lastOcrPriceVal = 0.0
    private var lastOcrPayout: Int? = null
    private var lastDecimals = 5
    private var scanCounter = 0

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
            setupProjection(resultCode, resultData)
            showFloatingLogoBubble()
            _isRunning.value = true
            _liveSnapshot.value = LiveScanSnapshot(
                isRunning = true,
                isAutoLive = startAutoLive,
                marketConditionBn = "চার্ট স্ক্রিনে আনুন — লাইভ স্ক্যান শুরু হচ্ছে…",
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

    /**
     * Compact draggable logo bubble displaying live UP ▲ / DOWN ▼ / WAIT + Win Rate %.
     * Tap toggles the detailed Multi-Timeframe + Entry Price + Gemini AI HUD card!
     */
    private fun showFloatingLogoBubble() {
        removeFloatingViews()
        val wm = windowManager ?: return

        val params = WindowManager.LayoutParams(
            dp(64),
            dp(64),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = dp(120)
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E60D1321"))
            setStroke(dp(3), Color.parseColor("#F5B700"))
        }
        bubbleBg = bg

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = bg
            elevation = dp(10).toFloat()
            contentDescription = "SignalPulse Live UP/DOWN Scanner Logo"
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
            text = "LIVE"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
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
            // Sync immediately with latest snapshot
            renderDetailCard(_liveSnapshot.value)
        }
    }

    private fun enableAutoLiveLoop() {
        autoLiveEnabled = true
        _isAutoLive.value = true
        autoScanJob?.cancel()
        autoScanJob = serviceScope.launch {
            delay(450L)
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
        _liveSnapshot.value = _liveSnapshot.value.copy(isScanning = true)
        renderBubble(_liveSnapshot.value)

        serviceScope.launch {
            var frameForGemini: Bitmap? = null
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
                val shouldRunOcr = forceGemini || forcedSlot != null || scanCounter == 1 || scanCounter % 2 == 0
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
                        if (forcedSlot == null) {
                            LiveTimeframeSlot.fromOcrCode(ocr.timeframeCode)?.let { detected ->
                                activeSlot = detected
                            }
                        }
                    }
                }

                val scan = ChartVisualPixelAnalyzer.analyze(frame, ChartCropMode.FULL_APP)

                // Store into active timeframe slot memory (1H / 5M / 1M / 5S)
                val now = System.currentTimeMillis()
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

                // 3-frame rolling smoothing on active frame
                recentDirections.addLast(scan.direction)
                while (recentDirections.size > 3) recentDirections.removeFirst()
                val smoothedActive = computeSmoothedDirection(recentDirections)
                val stabilityCount = recentDirections.count { it == smoothedActive }

                // Refresh 30-strategy local quantitative cross-check in background when pair matches
                maybeRefreshQuantContext(now)

                val isOtc = lastOcrPair.contains("OTC", ignoreCase = true)
                val session = MarketRiskGuards.evaluateSessionAndNews(isOtc = isOtc, nowMs = now)
                val payoutBlocked = lastOcrPayout != null && lastOcrPayout!! in 10..79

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

                val hasFirebase = runCatching { FirebaseApp.getApps(applicationContext).isNotEmpty() }.getOrDefault(false)
                val shouldRunGemini = hasFirebase && !isGeminiRunning &&
                    (forceGemini || (now - lastGeminiRunMs) >= GEMINI_AUTO_INTERVAL_MS)

                if (shouldRunGemini) {
                    // Copy frame before recycling so Gemini Vision can analyze asynchronously without blocking live ticks
                    frameForGemini = frame.copy(Bitmap.Config.ARGB_8888, false)
                }
                frame.recycle()

                // Fuse Gemini's most recent verdict if fresh (< 45s)
                val geminiFresh = lastGeminiRunMs > 0L && (now - lastGeminiRunMs) <= 45_000L
                val finalDir = when {
                    payoutBlocked || session.isNewsRiskWindow -> SignalDirection.WAIT_HOLD
                    geminiFresh && lastGeminiDir != null && lastGeminiDir == fusion.direction -> fusion.direction
                    geminiFresh && lastGeminiDir != null && lastGeminiDir != SignalDirection.WAIT_HOLD && fusion.direction == SignalDirection.WAIT_HOLD -> lastGeminiDir!!
                    else -> fusion.direction
                }
                val finalWin = when {
                    payoutBlocked || session.isNewsRiskWindow -> minOf(45, fusion.winRatePct)
                    geminiFresh && lastGeminiConf != null -> ((fusion.winRatePct * 0.5f) + (lastGeminiConf!! * 0.5f)).toInt().coerceIn(40, 91)
                    else -> fusion.winRatePct
                }
                val next1mText = when (finalDir) {
                    SignalDirection.CALL_BUY -> "নেক্সট ১ মিনিট: UP (BUY) ▲"
                    SignalDirection.PUT_SELL -> "নেক্সট ১ মিনিট: DOWN (SELL) ▼"
                    SignalDirection.WAIT_HOLD -> "নেক্সট ১ মিনিট: WAIT / NO TRADE"
                }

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
                    winRatePct = finalWin,
                    marketConditionBn = fusion.marketConditionBn,
                    marketIntentBn = fusion.marketIntentBn,
                    reasonBn = if (geminiFresh && lastGeminiNoteBn.isNotBlank()) {
                        "Gemini AI: $lastGeminiNoteBn"
                    } else {
                        fusion.summaryReasonBn
                    },
                    riskWarningBn = session.newsWarningBn
                        ?: if (payoutBlocked) "পেআউট $lastOcrPayout% — নিরাপদ নয় (৮০%+ চাই)" else scan.riskReasonsBn.firstOrNull(),
                    engineBadgeBn = when {
                        geminiFresh && lastGeminiAligned -> "Gemini AI + Multi-TF"
                        cachedQuantReport != null -> "Multi-TF + 30 Strat"
                        hasFirebase -> "Gemini Ready + Multi-TF"
                        else -> "Multi-TF Vision Engine"
                    },
                    slots = tfSlots.toMap(),
                    quantSummaryBn = quantSummary,
                    updatedAtMs = now,
                    decimals = lastDecimals,
                    stabilityLabel = "$stabilityCount/${recentDirections.size}",
                    geminiAligned = geminiFresh && lastGeminiAligned,
                )

                _liveSnapshot.value = snap
                renderBubble(snap)
                renderDetailCard(snap)

                if (frameForGemini != null) {
                    launchGeminiDeepAnalysis(
                        bmp = frameForGemini,
                        scan = scan,
                        multiTfContext = fusion.contextForGemini,
                        session = session,
                    )
                    frameForGemini = null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Live scan tick failed", e)
                frameForGemini?.recycle()
            } finally {
                isScanning = false
                val cur = _liveSnapshot.value.copy(isScanning = false)
                _liveSnapshot.value = cur
                renderBubble(cur)
            }
        }
    }

    private fun launchGeminiDeepAnalysis(
        bmp: Bitmap,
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
                    bitmap = bmp,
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
                )
                lastGeminiDir = report.direction
                lastGeminiConf = report.confidencePct
                lastGeminiAligned = !report.usedOcrOnlyFallback
                lastGeminiNoteBn = report.whyDecisionBodyBn.ifBlank { report.summaryBn }.take(150)

                val cur = _liveSnapshot.value
                val updated = cur.copy(
                    isGeminiRunning = false,
                    geminiAligned = lastGeminiAligned,
                    direction = if (report.direction != SignalDirection.WAIT_HOLD || cur.direction == SignalDirection.WAIT_HOLD) report.direction else cur.direction,
                    winRatePct = ((cur.winRatePct * 0.45f) + (report.confidencePct * 0.55f)).toInt().coerceIn(38, 91),
                    reasonBn = "Gemini AI: $lastGeminiNoteBn",
                    entryPriceText = if (report.exactPrice > 0.0) {
                        "%.${lastDecimals}f".format(report.exactPrice)
                    } else cur.entryPriceText,
                    entryPriceValue = if (report.exactPrice > 0.0) report.exactPrice else cur.entryPriceValue,
                    engineBadgeBn = if (lastGeminiAligned) "Gemini AI + Multi-TF" else "Multi-TF + 30 Strat",
                )
                _liveSnapshot.value = updated
                renderBubble(updated)
                renderDetailCard(updated)
            } catch (e: Exception) {
                Log.w(TAG, "Gemini overlay analysis failed", e)
            } finally {
                bmp.recycle()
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
            noteBn = "লাইভ স্ক্যান (${snap.activeSlot.code}): ${snap.marketConditionBn.take(50)}",
            decimals = snap.decimals,
        )
        serviceScope.launch {
            historyRepo.save(record)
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
            snap.direction == SignalDirection.CALL_BUY ->
                listOf("▲ UP", "#34D399", "#E6062E22", "#34D399")
            snap.direction == SignalDirection.PUT_SELL ->
                listOf("▼ DN", "#FB7185", "#E63B0A16", "#FB7185")
            else ->
                listOf("● WAIT", "#F5B700", "#E61F1804", "#F5B700")
        }

        arrow.text = if (snap.isScanning) "$dirText…" else dirText
        arrow.setTextColor(Color.parseColor(textHex))
        sub.text = if (snap.winRatePct > 0) "${snap.winRatePct}%" else "TAP"
        bg.setColor(Color.parseColor(fillHex))
        bg.setStroke(dp(3), Color.parseColor(strokeHex))
    }

    private fun showDetailCard() {
        val wm = windowManager ?: return
        if (detailCardView != null) return
        isCardExpanded = true

        val params = WindowManager.LayoutParams(
            dp(316),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(40)
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(Color.parseColor("#F00A0F1A"))
            setStroke(dp(2), Color.parseColor("#22D3EE"))
        }
        cardBg = bg

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = bg
            elevation = dp(12).toFloat()
        }

        // Row 1: Pair + AI Badge + Minimize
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
            text = "Multi-TF"
            setTextColor(Color.parseColor("#22D3EE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = dp(6).toFloat()
                setColor(Color.parseColor("#221D4ED8"))
            }
        }
        hdrAiTv = aiTv

        val minBtn = TextView(this).apply {
            text = "  —  "
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), 0, 0, 0)
            setOnClickListener { removeDetailCard() }
        }
        hdrRow.addView(pairTv)
        hdrRow.addView(aiTv)
        hdrRow.addView(minBtn)

        // Row 2: Next 1m UP/DOWN + Big Win Rate %
        val heroRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(2))
        }
        val verdictTv = TextView(this).apply {
            text = "নেক্সট ১ মিনিট: WAIT"
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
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

        // Row 3: Entry Price
        val entryTv = TextView(this).apply {
            text = "Entry প্রাইস: স্ক্যান হচ্ছে…"
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(4))
        }
        entryPriceTv = entryTv

        // Row 4: Multi-Timeframe interactive memory bar (1H | 5M | 1M | 5S)
        val tfRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        tfChips.clear()
        LiveTimeframeSlot.entries.forEach { slot ->
            val chip = TextView(this).apply {
                text = "${slot.code} ·"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), dp(6), dp(4), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (slot != LiveTimeframeSlot.S5) dp(5) else 0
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

        // Row 5: Market Condition + Intent + Reason
        val condTv = TextView(this).apply {
            text = "কন্ডিশন: পর্যবেক্ষণ চলছে…"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
        }
        conditionTv = condTv

        val intTv = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 3
            setPadding(0, dp(2), 0, dp(3))
        }
        intentTv = intTv

        val rsnTv = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            maxLines = 3
        }
        reasonTv = rsnTv

        // Row 6: Actions (AI স্ক্যান | ট্র্যাক | পজ/চালু | বন্ধ)
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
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

        card.addView(hdrRow)
        card.addView(heroRow)
        card.addView(entryTv)
        card.addView(tfRow)
        card.addView(condTv)
        card.addView(intTv)
        card.addView(rsnTv)
        card.addView(btnRow)

        detailCardView = card
        wm.addView(card, params)
    }

    private fun makeChipButton(label: String, colorHex: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(colorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), dp(7), dp(6), dp(7))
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
        if (detailCardView == null) return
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
        heroVerdictTv?.text = snap.next1mLabelBn
        heroVerdictTv?.setTextColor(Color.parseColor(accentHex))
        heroWinTv?.text = if (snap.winRatePct > 0) "${snap.winRatePct}%" else "—%"
        heroWinTv?.setTextColor(Color.parseColor(accentHex))
        entryPriceTv?.text = when (snap.direction) {
            SignalDirection.CALL_BUY -> "BUY Entry প্রাইস: ${snap.entryPriceText}"
            SignalDirection.PUT_SELL -> "SELL Entry প্রাইস: ${snap.entryPriceText}"
            SignalDirection.WAIT_HOLD -> "বর্তমান প্রাইস: ${snap.entryPriceText}"
        }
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
        val v = detailCardView ?: return
        runCatching { windowManager?.removeView(v) }
        detailCardView = null
        hdrPairTv = null
        hdrAiTv = null
        heroVerdictTv = null
        heroWinTv = null
        entryPriceTv = null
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
        _liveSnapshot.value = LiveScanSnapshot(isRunning = false)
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
                "SignalPulse Live Chart Scanner",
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
            .setContentTitle("SignalPulse Live AI স্ক্যানার চালু")
            .setContentText("ভাসমান UP/DOWN লোগোতে ট্যাপ করে সম্পূর্ণ বিশ্লেষণ দেখুন।")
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
        _liveSnapshot.value = LiveScanSnapshot(isRunning = false)
        serviceScope.cancel()
        removeFloatingViews()
        releaseProjection()
        super.onDestroy()
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isAutoLive = MutableStateFlow(false)
        val isAutoLive: StateFlow<Boolean> = _isAutoLive.asStateFlow()

        private val _liveSnapshot = MutableStateFlow(LiveScanSnapshot())
        val liveSnapshot: StateFlow<LiveScanSnapshot> = _liveSnapshot.asStateFlow()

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
