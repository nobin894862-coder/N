package com.example.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Normalized chart ROI bounds (0f..1f relative to screen width/height)
 * shared by both LiveChartZoneOverlayView (AR lines) and ChartVisualPixelAnalyzer (pixel scan).
 * Persisted via DataStore in SignalPreferences so phone, tablet, and foldable layouts stay aligned.
 */
data class ChartRoiBounds(
    val left: Float = DEFAULT_LEFT,
    val top: Float = DEFAULT_TOP,
    val right: Float = DEFAULT_RIGHT,
    val bottom: Float = DEFAULT_BOTTOM,
) {
    fun clamped(): ChartRoiBounds {
        val l = left.coerceIn(0.01f, 0.72f)
        val t = top.coerceIn(0.04f, 0.72f)
        val r = right.coerceIn((l + MIN_WIDTH).coerceAtMost(0.99f), 0.99f)
        val b = bottom.coerceIn((t + MIN_HEIGHT).coerceAtMost(0.96f), 0.96f)
        return ChartRoiBounds(left = l, top = t, right = r, bottom = b)
    }

    val widthPct: Int get() = ((right - left) * 100f).toInt().coerceIn(0, 100)
    val heightPct: Int get() = ((bottom - top) * 100f).toInt().coerceIn(0, 100)

    companion object {
        const val MIN_WIDTH = 0.25f
        const val MIN_HEIGHT = 0.20f

        const val DEFAULT_LEFT = 0.05f
        const val DEFAULT_TOP = 0.19f
        const val DEFAULT_RIGHT = 0.84f
        const val DEFAULT_BOTTOM = 0.72f

        val PHONE_DEFAULT = ChartRoiBounds(0.05f, 0.19f, 0.84f, 0.72f)
        val TABLET_WIDE = ChartRoiBounds(0.04f, 0.14f, 0.86f, 0.80f)
        val TIGHT_ZOOM = ChartRoiBounds(0.03f, 0.10f, 0.90f, 0.86f)
    }
}

/**
 * In-process reactive mirror of the persisted ROI bounds so the overlay service
 * and Compose UI always share the exact same live calibration instantaneously.
 */
object ChartRoiStore {
    private val _bounds = MutableStateFlow(ChartRoiBounds.PHONE_DEFAULT)
    val bounds: StateFlow<ChartRoiBounds> = _bounds.asStateFlow()

    fun update(newBounds: ChartRoiBounds) {
        _bounds.value = newBounds.clamped()
    }

    fun current(): ChartRoiBounds = _bounds.value
}
