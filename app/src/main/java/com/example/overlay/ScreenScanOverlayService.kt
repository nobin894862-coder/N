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
import com.example.core.ChartCropMode
import com.example.core.MarketRiskGuards
import com.example.core.SignalDirection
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
import kotlin.math.abs

private const val TAG = "ScreenScanOverlay"
private const val CHANNEL_ID = "signal_pulse_overlay_scan"
private const val NOTIFICATION_ID = 4901
private const val AUTO_SCAN_INTERVAL_MS = 4_000L

const val EXTRA_RESULT_CODE = "extra_result_code"
const val EXTRA_RESULT_DATA = "extra_result_data"
const val EXTRA_START_AUTO_LIVE = "extra_start_auto_live"
const val ACTION_STOP_OVERLAY = "com.example.action.STOP_OVERLAY"

/**
 * User-initiated MediaProjection foreground service offering BOTH:
 *  1) One-tap manual scan via the draggable golden SP bubble, AND
 *  2) Continuous screen-recorder-like Auto-Live Scan Mode (every 4s) with
 *     3-frame temporal smoothing and a compact non-flickering top HUD bar
 *     positioned safely above the chart candle ROI.
 */
class ScreenScanOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var resultCardView: View? = null
    private var titleTvRef: TextView? = null
    private var subTvRef: TextView? = null
    private var reasonTvRef: TextView? = null
    private var autoToggleTvRef: TextView? = null
    private var cardBgRef: GradientDrawable? = null

    private var captureWidth = 720
    private var captureHeight = 1280
    private var captureDensity = 320
    private var isScanning = false
    private var autoScanJob: Job? = null
    private var autoLiveEnabled = false

    // 3-frame rolling buffer so 1-second wick noise doesn't flip signals wildly
    private val recentDirections = ArrayDeque<SignalDirection>()
    private val recentConfidences = ArrayDeque<Int>()
    private var lastOcrPair = ""
    private var lastOcrPrice = ""
    private var lastOcrPayout: Int? = null
    private var scanCounter = 0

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
            showFloatingBubble()
            _isRunning.value = true
            if (startAutoLive) {
                enableAutoLiveLoop()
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

    private fun showFloatingBubble() {
        removeFloatingViews()
        val wm = windowManager ?: return

        val type = overlayWindowType()
        val sizePx = dp(52)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(110)
        }

        val bubble = TextView(this).apply {
            text = "SP"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#1A1300"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            contentDescription = "SignalPulse Live Chart Scanner"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#F5B700"))
                setStroke(dp(2), Color.parseColor("#22D3EE"))
            }
            elevation = dp(8).toFloat()
        }

        var downX = 0f
        var downY = 0f
        var initX = 0
        var initY = 0
        var moved = false

        bubble.setOnTouchListener { v, event ->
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
                    if (!moved) triggerScanFrame(hideCardTemporarily = false)
                    true
                }
                else -> false
            }
        }

        bubbleView = bubble
        bubbleParams = params
        wm.addView(bubble, params)
    }

    private fun enableAutoLiveLoop() {
        autoLiveEnabled = true
        _isAutoLive.value = true
        updateBubbleVisual(live = true, scanning = false)
        ensureLiveHudCard(
            title = "● LIVE স্ক্যানার চালু…",
            subtitle = "Quotex / OTC চার্ট স্ক্রিনে রাখুন",
            reason = "প্রতি ৪ সেকেন্ডে স্বয়ংক্রিয়ভাবে ক্যান্ডেল, উইক ও প্রাইস বিশ্লেষণ হচ্ছে।",
            accentHex = "#22D3EE",
        )
        autoScanJob?.cancel()
        autoScanJob = serviceScope.launch {
            delay(500L)
            while (isActive && autoLiveEnabled) {
                triggerScanFrame(hideCardTemporarily = false)
                delay(AUTO_SCAN_INTERVAL_MS)
            }
        }
    }

    private fun pauseAutoLiveLoop() {
        autoLiveEnabled = false
        _isAutoLive.value = false
        autoScanJob?.cancel()
        autoScanJob = null
        updateBubbleVisual(live = false, scanning = false)
        autoToggleTvRef?.text = "▶ লাইভ চালু"
        autoToggleTvRef?.setTextColor(Color.parseColor("#34D399"))
    }

    private fun toggleAutoLive() {
        if (autoLiveEnabled) pauseAutoLiveLoop() else enableAutoLiveLoop()
    }

    private fun updateBubbleVisual(live: Boolean, scanning: Boolean) {
        val b = bubbleView as? TextView ?: return
        b.text = when {
            scanning -> "…"
            live -> "●"
            else -> "SP"
        }
        b.setTextColor(if (live) Color.WHITE else Color.parseColor("#1A1300"))
        b.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (live) Color.parseColor("#DC2626") else Color.parseColor("#F5B700"))
            setStroke(dp(2), Color.parseColor(if (live) "#34D399" else "#22D3EE"))
        }
    }

    private fun triggerScanFrame(hideCardTemporarily: Boolean) {
        if (isScanning) return
        isScanning = true
        updateBubbleVisual(live = autoLiveEnabled, scanning = true)

        serviceScope.launch {
            try {
                if (hideCardTemporarily) {
                    resultCardView?.visibility = View.INVISIBLE
                    delay(90L)
                }

                val frame = captureCurrentFrame()
                if (hideCardTemporarily) resultCardView?.visibility = View.VISIBLE

                if (frame == null) {
                    ensureLiveHudCard(
                        title = if (autoLiveEnabled) "● LIVE · অপেক্ষা করছে…" else "WAIT / ক্যাপচার হয়নি",
                        subtitle = "চার্ট স্ক্রিনে আনুন",
                        reason = "নতুন ফ্রেম প্রস্তুত নয় — চার্ট খোলা রেখে অপেক্ষা করুন।",
                        accentHex = "#F59E0B",
                    )
                    return@launch
                }

                scanCounter++
                // Run heavy ML Kit OCR on every 1st scan or every 2nd auto tick to stay super smooth & cool
                val runOcrNow = !autoLiveEnabled || scanCounter == 1 || scanCounter % 2 == 0
                if (runOcrNow) {
                    val ocr = withContext(Dispatchers.Default) {
                        runCatching { ChartOcrEngine.extractChartData(frame) }.getOrNull()
                    }
                    if (ocr != null) {
                        if (ocr.detectedSymbol.isNotBlank()) lastOcrPair = ocr.detectedSymbol
                        if (ocr.detectedPrice.isNotBlank()) lastOcrPrice = ocr.detectedPrice
                        if (ocr.payoutPct != null) lastOcrPayout = ocr.payoutPct
                    }
                }

                val scan = ChartVisualPixelAnalyzer.analyze(frame, ChartCropMode.FULL_APP)
                frame.recycle()

                // Temporal 3-frame smoothing so 1-second candle flickers don't cause false flip-flops
                recentDirections.addLast(scan.direction)
                recentConfidences.addLast(scan.confidencePct)
                while (recentDirections.size > 3) recentDirections.removeFirst()
                while (recentConfidences.size > 3) recentConfidences.removeFirst()

                val smoothedDir = computeSmoothedDirection(recentDirections)
                val avgConf = recentConfidences.average().toInt().coerceIn(35, 90)
                val stabilityCount = recentDirections.count { it == smoothedDir }

                val isOtc = lastOcrPair.contains("OTC", ignoreCase = true)
                val session = MarketRiskGuards.evaluateSessionAndNews(isOtc = isOtc)
                val payoutBlocked = lastOcrPayout != null && lastOcrPayout!! in 10..79

                val finalDir = when {
                    payoutBlocked || session.isNewsRiskWindow -> SignalDirection.WAIT_HOLD
                    else -> smoothedDir
                }

                val accent = when (finalDir) {
                    SignalDirection.CALL_BUY -> "#34D399"
                    SignalDirection.PUT_SELL -> "#FB7185"
                    SignalDirection.WAIT_HOLD -> "#F59E0B"
                }

                val livePrefix = if (autoLiveEnabled) "● LIVE · " else ""
                val title = buildString {
                    append(livePrefix)
                    append(finalDir.labelEn)
                    append(" · ")
                    append(if (payoutBlocked || session.isNewsRiskWindow) "45%" else "$avgConf%")
                }

                val sub = buildString {
                    append(lastOcrPair.ifBlank { "লাইভ চার্ট" })
                    if (lastOcrPrice.isNotBlank()) append(" · $lastOcrPrice")
                    if (lastOcrPayout != null) append(" · $lastOcrPayout%")
                    if (autoLiveEnabled) append(" · স্থিতি $stabilityCount/${recentDirections.size}")
                }

                val reason = when {
                    payoutBlocked -> "পেআউট মাত্র $lastOcrPayout% (৮০%-এর নিচে) — NO TRADE নিরাপদ!"
                    session.isNewsRiskWindow -> session.newsWarningBn ?: "নিউজ ঝুঁকি — অপেক্ষা করুন।"
                    finalDir == SignalDirection.WAIT_HOLD -> scan.riskReasonsBn.firstOrNull() ?: "মার্কেট চপি/মিশ্র — অপেক্ষা করুন।"
                    else -> "${scan.matchedReasonsBn.firstOrNull() ?: scan.candlePatternBn} | ${scan.wickSummaryBn}"
                }

                ensureLiveHudCard(
                    title = title,
                    subtitle = sub,
                    reason = reason,
                    accentHex = accent,
                )
            } catch (e: Exception) {
                Log.e(TAG, "Screen scan frame failed", e)
            } finally {
                updateBubbleVisual(live = autoLiveEnabled, scanning = false)
                isScanning = false
            }
        }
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

    /**
     * Updates the floating HUD card in-place (ZERO blinking or window add/remove flicker!)
     * Anchored near the very top edge, safely above the candle ROI.
     */
    private fun ensureLiveHudCard(
        title: String,
        subtitle: String,
        reason: String,
        accentHex: String,
    ) {
        val wm = windowManager ?: return
        if (resultCardView != null) {
            titleTvRef?.text = title
            titleTvRef?.setTextColor(Color.parseColor(accentHex))
            subTvRef?.text = subtitle
            reasonTvRef?.text = reason
            cardBgRef?.setStroke(dp(2), Color.parseColor(accentHex))
            autoToggleTvRef?.text = if (autoLiveEnabled) "⏸ পজ" else "▶ লাইভ চালু"
            autoToggleTvRef?.setTextColor(Color.parseColor(if (autoLiveEnabled) "#F59E0B" else "#34D399"))
            return
        }

        val params = WindowManager.LayoutParams(
            dp(294),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(34)
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(Color.parseColor("#E60B101B"))
            setStroke(dp(2), Color.parseColor(accentHex))
        }
        cardBgRef = bg

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = bg
            elevation = dp(10).toFloat()
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(accentHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleTvRef = titleTv

        val closeTv = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(10), dp(2), dp(2), dp(2))
            setOnClickListener { removeResultCard() }
        }

        topRow.addView(titleTv)
        topRow.addView(closeTv)

        val subTv = TextView(this).apply {
            text = subtitle
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2), 0, dp(2))
        }
        subTvRef = subTv

        val reasonTv = TextView(this).apply {
            text = reason
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 2
        }
        reasonTvRef = reasonTv

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(4), 0, 0)
        }

        val stopBtn = TextView(this).apply {
            text = "বন্ধ করুন"
            setTextColor(Color.parseColor("#FB7185"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { stopOverlayCleanly() }
        }

        val autoToggleTv = TextView(this).apply {
            text = if (autoLiveEnabled) "⏸ পজ" else "▶ লাইভ চালু"
            setTextColor(Color.parseColor(if (autoLiveEnabled) "#F59E0B" else "#34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(4), dp(4), dp(4))
            setOnClickListener { toggleAutoLive() }
        }
        autoToggleTvRef = autoToggleTv

        btnRow.addView(stopBtn)
        btnRow.addView(autoToggleTv)

        card.addView(topRow)
        card.addView(subTv)
        card.addView(reasonTv)
        card.addView(btnRow)

        resultCardView = card
        wm.addView(card, params)
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun removeResultCard() {
        val v = resultCardView ?: return
        runCatching { windowManager?.removeView(v) }
        resultCardView = null
        titleTvRef = null
        subTvRef = null
        reasonTvRef = null
        autoToggleTvRef = null
        cardBgRef = null
    }

    private fun removeFloatingViews() {
        removeResultCard()
        val b = bubbleView ?: return
        runCatching { windowManager?.removeView(b) }
        bubbleView = null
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
            .setContentTitle("SignalPulse লাইভ চার্ট স্ক্যানার চালু")
            .setContentText("প্রতি ৪ সেকেন্ডে অটো-স্ক্যান চলছে — থামাতে ট্যাপ করুন।")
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
