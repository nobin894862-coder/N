package com.example.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import kotlin.math.roundToInt

/**
 * Touch-passthrough AR-style overlay drawn directly over the live broker chart ROI.
 * Shows institutional TradingView-style:
 *  - Strong Seller / Supply / Resistance shaded bands + dashed line + touch count
 *  - Strong Buyer / Demand / Support shaded bands + dashed line + touch count
 *  - Psychological Round Number dotted guide line
 *  - Live Forming-Candle Pressure indicator (▲ Buyer Push / ▼ Seller Push)
 *  - Subtle top TRAP/NO TRADE pill when Devil's Advocate vetoes an entry
 *
 * Uses FLAG_NOT_TOUCHABLE so 100% of taps pass straight through to Quotex/broker buttons!
 */
class LiveChartZoneOverlayView(context: Context) : View(context) {

    private var zones: List<ZoneTouchRecord> = emptyList()
    private var decimals: Int = 5
    private var currentZonePct: Int = 50
    private var pushState: CandlePushState = CandlePushState.NEUTRAL_FLOW
    private var nearRoundNumber: Boolean = false
    private var roundNumberLabel: String = ""
    private var smcLabelBn: String = ""
    private var devilsVetoed: Boolean = false
    private var showLabels: Boolean = true
    private var roiBounds: ChartRoiBounds = ChartRoiBounds.PHONE_DEFAULT

    private val sellerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(46, 251, 113, 133) // Soft Crimson Rose
    }
    private val sellerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
        color = Color.argb(215, 251, 113, 133)
        pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(4f)), 0f)
    }

    private val buyerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(46, 52, 211, 153) // Soft Emerald Green
    }
    private val buyerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
        color = Color.argb(215, 52, 211, 153)
        pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(4f)), 0f)
    }

    private val roundLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
        color = Color.argb(190, 245, 183, 0) // Bullion Gold
        pathEffect = DashPathEffect(floatArrayOf(dp(3f), dp(4f)), 0f)
    }

    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9.5f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        color = Color.WHITE
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10.5f)
        typeface = Typeface.DEFAULT_BOLD
        color = Color.WHITE
    }
    private val roiFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.argb(45, 34, 211, 238) // Very faint cyan scan frame hint
    }

    fun updateState(
        zones: List<ZoneTouchRecord>,
        decimals: Int,
        currentZonePct: Int,
        pushState: CandlePushState,
        nearRoundNumber: Boolean,
        roundNumberLabel: String,
        smcLabelBn: String,
        devilsVetoed: Boolean,
        roi: ChartRoiBounds = ChartRoiStore.current(),
    ) {
        this.zones = zones
        this.decimals = decimals.coerceIn(2, 5)
        this.currentZonePct = currentZonePct.coerceIn(0, 100)
        this.pushState = pushState
        this.nearRoundNumber = nearRoundNumber
        this.roundNumberLabel = roundNumberLabel
        this.smcLabelBn = smcLabelBn
        this.devilsVetoed = devilsVetoed
        this.roiBounds = roi.clamped()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w < 100f || h < 160f) return

        // Align precisely with calibrated ChartRoiBounds shared with ChartVisualPixelAnalyzer
        val leftX = w * roiBounds.left
        val rightX = w * roiBounds.right
        val topY = h * roiBounds.top
        val bottomY = h * roiBounds.bottom
        val roiH = (bottomY - topY).coerceAtLeast(1f)

        // Subtle cyan corner ticks marking active AI vision scan area
        drawScanCorners(canvas, leftX, topY, rightX, bottomY)

        fun levelPctToY(levelPct: Int): Float =
            bottomY - (levelPct.coerceIn(0, 100) / 100f) * roiH

        // Draw top Strong Seller / Supply / Resistance Zones (up to 2 strongest)
        val sellerZones = zones
            .filter { it.sellerTouches >= 1 }
            .sortedByDescending { it.sellerTouches }
            .take(2)

        for (z in sellerZones) {
            val y = levelPctToY(z.levelPct)
            val bandHalf = dp(if (z.sellerTouches >= 3) 9f else 6f)
            canvas.drawRect(leftX, y - bandHalf, rightX, y + bandHalf, sellerFillPaint)
            canvas.drawLine(leftX, y, rightX, y, sellerLinePaint)
            if (showLabels) {
                val priceTag = if (z.priceAnchor > 0.0) " ${"%.${decimals}f".format(z.priceAnchor)}" else ""
                drawRightPill(
                    canvas = canvas,
                    label = "R·${z.sellerTouches}x$priceTag",
                    rightX = rightX - dp(2f),
                    centerY = y,
                    bgColor = Color.argb(215, 190, 18, 60),
                    textColor = Color.WHITE,
                )
            }
        }

        // Draw Strong Buyer / Demand / Support Zones (up to 2 strongest)
        val buyerZones = zones
            .filter { it.buyerTouches >= 1 }
            .sortedByDescending { it.buyerTouches }
            .take(2)

        for (z in buyerZones) {
            val y = levelPctToY(z.levelPct)
            val bandHalf = dp(if (z.buyerTouches >= 3) 9f else 6f)
            canvas.drawRect(leftX, y - bandHalf, rightX, y + bandHalf, buyerFillPaint)
            canvas.drawLine(leftX, y, rightX, y, buyerLinePaint)
            if (showLabels) {
                val priceTag = if (z.priceAnchor > 0.0) " ${"%.${decimals}f".format(z.priceAnchor)}" else ""
                drawRightPill(
                    canvas = canvas,
                    label = "S·${z.buyerTouches}x$priceTag",
                    rightX = rightX - dp(2f),
                    centerY = y,
                    bgColor = Color.argb(215, 5, 150, 105),
                    textColor = Color.WHITE,
                )
            }
        }

        // Draw Psychological Round Number line right near current price when active
        val curY = levelPctToY(currentZonePct)
        if (nearRoundNumber) {
            canvas.drawLine(leftX, curY, rightX, curY, roundLinePaint)
            drawRightPill(
                canvas = canvas,
                label = "◎ ROUND",
                rightX = leftX + dp(68f),
                centerY = curY,
                bgColor = Color.argb(215, 161, 98, 7),
                textColor = Color.WHITE,
            )
        }

        // Draw live Forming-Candle Push marker arrow near current price height
        when (pushState) {
            CandlePushState.BUYER_PUSH_UP -> {
                drawRightPill(
                    canvas = canvas,
                    label = "▲ BUY PUSH",
                    rightX = rightX - dp(2f),
                    centerY = (curY + dp(16f)).coerceAtMost(bottomY - dp(12f)),
                    bgColor = Color.argb(220, 6, 95, 70),
                    textColor = Color.parseColor("#6EE7B7"),
                )
            }
            CandlePushState.SELLER_PUSH_DOWN -> {
                drawRightPill(
                    canvas = canvas,
                    label = "▼ SELL PUSH",
                    rightX = rightX - dp(2f),
                    centerY = (curY - dp(16f)).coerceAtLeast(topY + dp(12f)),
                    bgColor = Color.argb(220, 136, 19, 55),
                    textColor = Color.parseColor("#FECDD3"),
                )
            }
            CandlePushState.EXHAUSTION_TRAP -> {
                drawRightPill(
                    canvas = canvas,
                    label = "⚠ EXHAUST",
                    rightX = rightX - dp(2f),
                    centerY = curY,
                    bgColor = Color.argb(220, 146, 64, 14),
                    textColor = Color.parseColor("#FDE68A"),
                )
            }
            CandlePushState.NEUTRAL_FLOW -> Unit
        }

        // Compact SMC structure badge or Trap Warning strip at top-left of ROI
        val topBadge = when {
            devilsVetoed -> "⚠ NO TRADE — TRAP ZONE" to Color.argb(220, 159, 18, 57)
            smcLabelBn.isNotBlank() -> smcLabelBn to Color.argb(195, 15, 23, 42)
            else -> null
        }
        if (topBadge != null) {
            val (txt, bgCol) = topBadge
            val tw = badgeTextPaint.measureText(txt)
            val padH = dp(8f)
            val bh = dp(20f)
            val rect = RectF(leftX + dp(4f), topY + dp(4f), leftX + dp(4f) + tw + padH * 2, topY + dp(4f) + bh)
            pillBgPaint.color = bgCol
            canvas.drawRoundRect(rect, dp(6f), dp(6f), pillBgPaint)
            val baseY = rect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
            canvas.drawText(txt, rect.left + padH, baseY, badgeTextPaint)
        }
    }

    private fun drawScanCorners(canvas: Canvas, l: Float, t: Float, r: Float, b: Float) {
        val len = dp(14f)
        // Top-left
        canvas.drawLine(l, t, l + len, t, roiFramePaint)
        canvas.drawLine(l, t, l, t + len, roiFramePaint)
        // Top-right
        canvas.drawLine(r - len, t, r, t, roiFramePaint)
        canvas.drawLine(r, t, r, t + len, roiFramePaint)
        // Bottom-left
        canvas.drawLine(l, b, l + len, b, roiFramePaint)
        canvas.drawLine(l, b - len, l, b, roiFramePaint)
        // Bottom-right
        canvas.drawLine(r - len, b, r, b, roiFramePaint)
        canvas.drawLine(r, b - len, r, b, roiFramePaint)
    }

    private fun drawRightPill(
        canvas: Canvas,
        label: String,
        rightX: Float,
        centerY: Float,
        bgColor: Int,
        textColor: Int,
    ) {
        val tw = pillTextPaint.measureText(label)
        val padH = dp(5f)
        val ph = dp(15f)
        val rect = RectF(rightX - tw - padH * 2, centerY - ph / 2f, rightX, centerY + ph / 2f)
        pillBgPaint.color = bgColor
        pillTextPaint.color = textColor
        canvas.drawRoundRect(rect, dp(4f), dp(4f), pillBgPaint)
        val baseY = rect.centerY() - (pillTextPaint.descent() + pillTextPaint.ascent()) / 2f
        canvas.drawText(label, rect.left + padH, baseY, pillTextPaint)
    }

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
