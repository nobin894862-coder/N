package com.example.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

/**
 * Full-screen interactive calibration overlay allowing traders on phones, tablets,
 * and foldables to drag the 4 corners (or pan the box) to match their exact broker chart area.
 * Saves normalized bounds directly into ChartRoiStore + DataStore callback.
 */
class ChartRoiCalibratorOverlayView(
    context: Context,
    initialBounds: ChartRoiBounds,
    private val onSave: (ChartRoiBounds) -> Unit,
    private val onCancel: () -> Unit,
) : FrameLayout(context) {

    private var workingBounds: ChartRoiBounds = initialBounds.clamped()
    private val canvasView = RoiDragCanvasView(context)

    init {
        addView(
            canvasView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        addView(buildControlBar())
    }

    private fun buildControlBar(): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dpI(14), dpI(12), dpI(14), dpI(12))
            background = GradientDrawable().apply {
                setColor(Color.argb(242, 11, 18, 32))
                cornerRadius = dp(18f)
                setStroke(dpI(1), Color.parseColor("#38BDF8"))
            }
        }

        val titleTv = TextView(context).apply {
            text = "চার্ট এরিয়া ক্যালিব্রেশন — ৪ কোণা টেনে চার্টের ওপর বসান"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dpI(8))
        }
        bar.addView(titleTv)

        // Presets row
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dpI(8))
        }
        fun addPreset(label: String, target: ChartRoiBounds) {
            val btn = makePillButton(label, "#1E293B", "#38BDF8") {
                workingBounds = target.clamped()
                canvasView.invalidate()
            }
            presetRow.addView(btn, LinearLayout.LayoutParams(0, dpI(42), 1f).apply {
                marginEnd = dpI(4)
                marginStart = dpI(4)
            })
        }
        addPreset("মোবাইল", ChartRoiBounds.PHONE_DEFAULT)
        addPreset("ট্যাবলেট", ChartRoiBounds.TABLET_WIDE)
        addPreset("জুম চার্ট", ChartRoiBounds.TIGHT_ZOOM)
        bar.addView(presetRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Action buttons row
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val cancelBtn = makePillButton("বাতিল", "#1E293B", "#FB7185") {
            onCancel()
        }
        val saveBtn = makePillButton("✓ সেভ করুন", "#F5B700", "#0B1220") {
            val saved = workingBounds.clamped()
            ChartRoiStore.update(saved)
            onSave(saved)
        }
        actionRow.addView(cancelBtn, LinearLayout.LayoutParams(0, dpI(48), 1f).apply { marginEnd = dpI(6) })
        actionRow.addView(saveBtn, LinearLayout.LayoutParams(0, dpI(48), 1.4f).apply { marginStart = dpI(6) })
        bar.addView(actionRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        bar.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply {
            setMargins(dpI(14), 0, dpI(14), dpI(26))
        }
        return bar
    }

    private fun makePillButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit,
    ): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.parseColor(textHex))
        textSize = 12.5f
        setTypeface(null, Typeface.BOLD)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(12f)
            setStroke(dpI(1), Color.argb(90, 148, 163, 184))
        }
        setOnClickListener { onClick() }
    }

    private enum class DragHandle { NONE, TL, TR, BL, BR, MOVE }

    private inner class RoiDragCanvasView(context: Context) : View(context) {
        private var activeHandle = DragHandle.NONE
        private var lastTouchX = 0f
        private var lastTouchY = 0f

        private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 5, 10, 22)
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
            style = Paint.Style.STROKE
            strokeWidth = dp(2.2f)
        }
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 34, 211, 238)
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
            pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(6f)), 0f)
        }
        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5B700")
            style = Paint.Style.FILL
        }
        private val handleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B1220")
            style = Paint.Style.STROKE
            strokeWidth = dp(2f)
        }
        private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 11, 18, 32)
            style = Paint.Style.FILL
        }
        private val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5B700")
            textSize = sp(11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val l = workingBounds.left * w
            val t = workingBounds.top * h
            val r = workingBounds.right * w
            val b = workingBounds.bottom * h
            val rect = RectF(l, t, r, b)

            // Dim outside ROI box using even-odd fill
            path.reset()
            path.fillType = Path.FillType.EVEN_ODD
            path.addRect(0f, 0f, w, h, Path.Direction.CW)
            path.addRoundRect(rect, dp(8f), dp(8f), Path.Direction.CW)
            canvas.drawPath(path, dimPaint)

            // Subtle thirds guide grid inside ROI
            val thirdX = (r - l) / 3f
            val thirdY = (b - t) / 3f
            canvas.drawLine(l + thirdX, t, l + thirdX, b, gridPaint)
            canvas.drawLine(l + thirdX * 2f, t, l + thirdX * 2f, b, gridPaint)
            canvas.drawLine(l, t + thirdY, r, t + thirdY, gridPaint)
            canvas.drawLine(l, t + thirdY * 2f, r, t + thirdY * 2f, gridPaint)

            // Glowing border
            canvas.drawRoundRect(rect, dp(8f), dp(8f), borderPaint)

            // 4 draggable gold corner handles
            val hr = dp(11f)
            listOf(l to t, r to t, l to b, r to b).forEach { (cx, cy) ->
                canvas.drawCircle(cx, cy, hr, handlePaint)
                canvas.drawCircle(cx, cy, hr, handleStroke)
            }

            // Center dimension badge
            val info = "ROI ${workingBounds.widthPct}% × ${workingBounds.heightPct}%  (টেনে সরান)"
            val tw = labelText.measureText(info)
            val bg = RectF(
                rect.centerX() - tw / 2f - dp(10f),
                rect.centerY() - dp(14f),
                rect.centerX() + tw / 2f + dp(10f),
                rect.centerY() + dp(14f),
            )
            canvas.drawRoundRect(bg, dp(8f), dp(8f), labelBg)
            val baseY = bg.centerY() - (labelText.descent() + labelText.ascent()) / 2f
            canvas.drawText(info, bg.centerX(), baseY, labelText)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)
            val l = workingBounds.left * w
            val t = workingBounds.top * h
            val r = workingBounds.right * w
            val b = workingBounds.bottom * h
            val hitRadius = dp(30f)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activeHandle = when {
                        hypot(event.x - l, event.y - t) <= hitRadius -> DragHandle.TL
                        hypot(event.x - r, event.y - t) <= hitRadius -> DragHandle.TR
                        hypot(event.x - l, event.y - b) <= hitRadius -> DragHandle.BL
                        hypot(event.x - r, event.y - b) <= hitRadius -> DragHandle.BR
                        event.x in l..r && event.y in t..b -> DragHandle.MOVE
                        else -> DragHandle.NONE
                    }
                    lastTouchX = event.x
                    lastTouchY = event.y
                    return activeHandle != DragHandle.NONE
                }
                MotionEvent.ACTION_MOVE -> {
                    if (activeHandle == DragHandle.NONE) return false
                    val dx = (event.x - lastTouchX) / w
                    val dy = (event.y - lastTouchY) / h
                    lastTouchX = event.x
                    lastTouchY = event.y

                    val wb = workingBounds
                    workingBounds = when (activeHandle) {
                        DragHandle.TL -> wb.copy(
                            left = (wb.left + dx).coerceIn(0.01f, wb.right - ChartRoiBounds.MIN_WIDTH),
                            top = (wb.top + dy).coerceIn(0.04f, wb.bottom - ChartRoiBounds.MIN_HEIGHT),
                        )
                        DragHandle.TR -> wb.copy(
                            right = (wb.right + dx).coerceIn(wb.left + ChartRoiBounds.MIN_WIDTH, 0.99f),
                            top = (wb.top + dy).coerceIn(0.04f, wb.bottom - ChartRoiBounds.MIN_HEIGHT),
                        )
                        DragHandle.BL -> wb.copy(
                            left = (wb.left + dx).coerceIn(0.01f, wb.right - ChartRoiBounds.MIN_WIDTH),
                            bottom = (wb.bottom + dy).coerceIn(wb.top + ChartRoiBounds.MIN_HEIGHT, 0.96f),
                        )
                        DragHandle.BR -> wb.copy(
                            right = (wb.right + dx).coerceIn(wb.left + ChartRoiBounds.MIN_WIDTH, 0.99f),
                            bottom = (wb.bottom + dy).coerceIn(wb.top + ChartRoiBounds.MIN_HEIGHT, 0.96f),
                        )
                        DragHandle.MOVE -> {
                            val boxW = wb.right - wb.left
                            val boxH = wb.bottom - wb.top
                            val newL = (wb.left + dx).coerceIn(0.01f, 0.99f - boxW)
                            val newT = (wb.top + dy).coerceIn(0.04f, 0.96f - boxH)
                            ChartRoiBounds(newL, newT, newL + boxW, newT + boxH)
                        }
                        DragHandle.NONE -> wb
                    }.clamped()
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    activeHandle = DragHandle.NONE
                    return true
                }
            }
            return false
        }
    }

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun dpI(v: Int): Int = dp(v.toFloat()).toInt()

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
