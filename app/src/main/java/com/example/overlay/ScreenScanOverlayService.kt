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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val TAG = "ScreenScanOverlay"
private const val CHANNEL_ID = "signal_pulse_overlay_scan"
private const val NOTIFICATION_ID = 4901

const val EXTRA_RESULT_CODE = "extra_result_code"
const val EXTRA_RESULT_DATA = "extra_result_data"
const val ACTION_STOP_OVERLAY = "com.example.action.STOP_OVERLAY"

/**
 * User-initiated MediaProjection foreground service displaying a sleek, clearly branded
 * draggable floating mini-bubble over broker charts (e.g. Quotex OTC) for one-tap live
 * on-device OCR + candlestick/wick pixel analysis.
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
    private var resultParams: WindowManager.LayoutParams? = null

    private var captureWidth = 720
    private var captureHeight = 1280
    private var captureDensity = 320
    private var isScanning = false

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

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            Log.w(TAG, "Missing MediaProjection consent data; stopping overlay service.")
            stopOverlayCleanly()
            return START_NOT_STICKY
        }

        runCatching {
            setupProjection(resultCode, resultData)
            showFloatingBubble()
            _isRunning.value = true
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
        // Downscale cleanly to keep capture fast & memory-light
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

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val sizePx = dp(56)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(14)
            y = dp(180)
        }

        val bubble = TextView(this).apply {
            text = "SP"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#1A1300"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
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
                    if (!moved) triggerOneTapScan()
                    true
                }
                else -> false
            }
        }

        bubbleView = bubble
        bubbleParams = params
        wm.addView(bubble, params)
    }

    private fun triggerOneTapScan() {
        if (isScanning) return
        isScanning = true
        (bubbleView as? TextView)?.text = "…"

        serviceScope.launch {
            try {
                // Temporarily hide overlay widgets so we capture the clean underlying broker chart
                bubbleView?.visibility = View.INVISIBLE
                resultCardView?.visibility = View.INVISIBLE
                delay(140L)

                val frame = captureCurrentFrame()
                bubbleView?.visibility = View.VISIBLE

                if (frame == null) {
                    showFloatingVerdict(
                        title = "WAIT / ক্যাপচার হয়নি",
                        subtitle = "চার্ট স্ক্রিনে রেখে আবার ট্যাপ করুন।",
                        reason = "স্ক্রিন ফ্রেম পাওয়া যায়নি — আবার চেষ্টা করুন।",
                        accentHex = "#F59E0B",
                    )
                    return@launch
                }

                val ocr = withContext(Dispatchers.Default) {
                    runCatching { ChartOcrEngine.extractChartData(frame) }.getOrNull()
                }
                val scan = ChartVisualPixelAnalyzer.analyze(frame, ChartCropMode.FULL_APP)
                val isOtc = ocr?.detectedSymbol?.contains("OTC", ignoreCase = true) == true
                val session = MarketRiskGuards.evaluateSessionAndNews(isOtc = isOtc)

                val payoutBlocked = ocr?.payoutPct != null && ocr.payoutPct in 10..79
                val finalDir = when {
                    payoutBlocked || session.isNewsRiskWindow -> SignalDirection.WAIT_HOLD
                    else -> scan.direction
                }

                val accent = when (finalDir) {
                    SignalDirection.CALL_BUY -> "#34D399"
                    SignalDirection.PUT_SELL -> "#FB7185"
                    SignalDirection.WAIT_HOLD -> "#F59E0B"
                }

                val header = buildString {
                    append(finalDir.labelEn)
                    append(" · ")
                    append(if (payoutBlocked || session.isNewsRiskWindow) "45%" else "${scan.confidencePct}%")
                }
                val sub = buildString {
                    append(ocr?.detectedSymbol?.ifBlank { "লাইভ চার্ট" } ?: "লাইভ চার্ট")
                    if (!ocr?.detectedPrice.isNullOrBlank()) append(" · ${ocr?.detectedPrice}")
                    if (ocr?.payoutPct != null) append(" · ${ocr.payoutPct}%")
                }
                val reason = when {
                    payoutBlocked -> "পেআউট মাত্র ${ocr?.payoutPct}% (৮০%-এর নিচে) — NO TRADE নিরাপদ!"
                    session.isNewsRiskWindow -> session.newsWarningBn ?: "নিউজ ঝুঁকি — অপেক্ষা করুন।"
                    finalDir == SignalDirection.WAIT_HOLD -> scan.riskReasonsBn.firstOrNull() ?: "মার্কেট চপি/মিশ্র — অপেক্ষা করুন।"
                    else -> scan.matchedReasonsBn.firstOrNull() ?: scan.candlePatternBn
                }

                showFloatingVerdict(
                    title = header,
                    subtitle = sub,
                    reason = "$reason\n${scan.wickSummaryBn}",
                    accentHex = accent,
                )
            } catch (e: Exception) {
                Log.e(TAG, "One-tap screen scan failed", e)
                showFloatingVerdict(
                    title = "স্ক্যান ব্যর্থ",
                    subtitle = "SignalPulse লাইভ স্ক্যান",
                    reason = e.localizedMessage?.take(80) ?: "আবার ট্যাপ করুন।",
                    accentHex = "#F59E0B",
                )
            } finally {
                bubbleView?.visibility = View.VISIBLE
                (bubbleView as? TextView)?.text = "SP"
                isScanning = false
            }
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

    private fun showFloatingVerdict(
        title: String,
        subtitle: String,
        reason: String,
        accentHex: String,
    ) {
        val wm = windowManager ?: return
        removeResultCard()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            dp(278),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(76)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#EE0B101B"))
                setStroke(dp(2), Color.parseColor(accentHex))
            }
            elevation = dp(10).toFloat()
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(accentHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeTv = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(10), dp(4), dp(4), dp(4))
            setOnClickListener { removeResultCard() }
        }

        topRow.addView(titleTv)
        topRow.addView(closeTv)

        val subTv = TextView(this).apply {
            text = subtitle
            setTextColor(Color.parseColor("#F5B700"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(3), 0, dp(4))
        }

        val reasonTv = TextView(this).apply {
            text = reason
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(8), 0, 0)
        }

        val stopBtn = TextView(this).apply {
            text = "স্ক্যানার বন্ধ"
            setTextColor(Color.parseColor("#FB7185"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { stopOverlayCleanly() }
        }

        val rescanBtn = TextView(this).apply {
            text = "আবার স্ক্যান"
            setTextColor(Color.parseColor("#22D3EE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(6), dp(6), dp(6))
            setOnClickListener { triggerOneTapScan() }
        }

        btnRow.addView(stopBtn)
        btnRow.addView(rescanBtn)

        card.addView(topRow)
        card.addView(subTv)
        card.addView(reasonTv)
        card.addView(btnRow)

        resultCardView = card
        resultParams = params
        wm.addView(card, params)
    }

    private fun removeResultCard() {
        val v = resultCardView ?: return
        runCatching { windowManager?.removeView(v) }
        resultCardView = null
        resultParams = null
    }

    private fun removeFloatingViews() {
        removeResultCard()
        val b = bubbleView ?: return
        runCatching { windowManager?.removeView(b) }
        bubbleView = null
        bubbleParams = null
    }

    private fun releaseProjection() {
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
            .setContentText("Quotex বা ব্রোকার চার্টের ওপর ভাসমান SP বাটনে ট্যাপ করুন।")
            .setContentIntent(openIntent)
            .addAction(0, "বন্ধ করুন", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        _isRunning.value = false
        serviceScope.cancel()
        removeFloatingViews()
        releaseProjection()
        super.onDestroy()
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenScanOverlayService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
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
