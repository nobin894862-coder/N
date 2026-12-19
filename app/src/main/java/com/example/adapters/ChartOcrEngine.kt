package com.example.adapters

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import com.example.core.ALL_MARKETS
import com.example.core.MarketPair
import com.example.core.OcrChartData
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "ChartOcrEngine"

object ChartOcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val DECIMAL_PRICE_REGEX = Regex("\\b\\d{1,7}\\.\\d{2,6}\\b")
    private val PAYOUT_REGEX = Regex("\\b([5-9]\\d|100)\\s*%")
    private val TIMER_REGEX = Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b")
    private val PAIR_REGEX = Regex("\\b([A-Z]{3})\\s*/\\s*([A-Z]{2,3})(?:\\s*\\(?(OTC)\\)?)?", RegexOption.IGNORE_CASE)
    private val TIMEFRAME_REGEX = Regex("\\b(S5|S10|S15|S30|M1|M2|M3|M5|M15|M30|H1|5s|10s|15s|30s|1m|2m|3m|5m|15m|30m|1h)\\b", RegexOption.IGNORE_CASE)

    /**
     * Safely decodes an image URI with memory-safe downsampling (<= 1440px longest edge)
     * so images remain crisp for OCR digits and well under Gemini's 20MB inline limit.
     */
    suspend fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1440): Bitmap =
        withContext(Dispatchers.IO) {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) {
                throw IllegalArgumentException("ছবিটি পড়া যায়নি। অন্য একটি স্ক্রিনশট নির্বাচন করুন।")
            }
            var sample = 1
            while (max(rawW / sample, rawH / sample) > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalArgumentException("ছবি লোড করা যায়নি।")

            // Exact scale down if still larger than maxDim
            val scale = maxDim.toFloat() / max(decoded.width, decoded.height).toFloat()
            val scaled = if (scale < 1f) {
                val nw = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val nh = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                val out = Bitmap.createScaledBitmap(decoded, nw, nh, true)
                if (out !== decoded) decoded.recycle()
                out
            } else {
                decoded
            }
            scaled
        }

    fun rotateBitmapIfNeeded(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    suspend fun extractChartData(bitmap: Bitmap): OcrChartData = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result -> cont.resume(result) }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }

        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)
        val allLines = mutableListOf<String>()

        data class PriceCandidate(
            val value: Double,
            val raw: String,
            val centerXRatio: Float,
            val centerYRatio: Float,
            val decimals: Int,
            val lineText: String,
        )

        val candidates = mutableListOf<PriceCandidate>()
        var payoutPct: Int? = null
        var detectedTimeframe = ""
        var candleTimerSec: Int? = null
        val pairHits = mutableListOf<String>()

        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val text = line.text.trim()
                if (text.isEmpty()) continue
                allLines.add(text)
                val box = line.boundingBox
                val cx = if (box != null) box.exactCenterX() / w else 0.5f
                val cy = if (box != null) box.exactCenterY() / h else 0.5f

                // Payout % detection (e.g. 77%, 90%, 92% — ignore 50% bonus banner if possible)
                if (payoutPct == null && !text.contains("bonus", ignoreCase = true)) {
                    PAYOUT_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { pct ->
                        if (pct in 60..99) payoutPct = pct
                    }
                }

                // Timeframe detection
                if (detectedTimeframe.isEmpty()) {
                    TIMEFRAME_REGEX.find(text)?.value?.uppercase()?.let { tf ->
                        detectedTimeframe = when (tf) {
                            "5S", "10S", "15S", "30S", "S5", "S10", "S15", "S30" -> "S5"
                            "1M" -> "M1"
                            "2M" -> "M2"
                            "3M" -> "M3"
                            "5M" -> "M5"
                            "15M" -> "M15"
                            "30M" -> "M30"
                            "1H" -> "H1"
                            else -> tf
                        }
                    }
                }

                // Pair detection
                val normalizedText = text.uppercase()
                if (normalizedText.contains("GOLD") && !normalizedText.contains("TRADER")) {
                    pairHits.add(if (normalizedText.contains("OTC")) "GOLD (OTC)" else "XAU/USD")
                }
                PAIR_REGEX.findAll(normalizedText).forEach { m ->
                    val base = m.groupValues[1]
                    val quote = m.groupValues[2]
                    val otc = m.groupValues[3].isNotEmpty() || normalizedText.contains("OTC")
                    pairHits.add(if (otc) "$base/$quote (OTC)" else "$base/$quote")
                }

                // Candle-close countdown timer detection (e.g. 00:08, 00:42, 01:00)
                if (candleTimerSec == null) {
                    TIMER_REGEX.find(text)?.value?.let { rawTimer ->
                        val parts = rawTimer.split(":")
                        if (parts.size == 2) {
                            val mm = parts[0].toIntOrNull()
                            val ss = parts[1].toIntOrNull()
                            if (mm == 0 && ss != null && ss in 0..59) candleTimerSec = ss
                            else if (mm == 1 && ss == 0) candleTimerSec = 60
                        } else if (parts.size == 3) {
                            val hh = parts[0].toIntOrNull()
                            val mm = parts[1].toIntOrNull()
                            val ss = parts[2].toIntOrNull()
                            if (hh == 0 && mm == 0 && ss != null && ss in 0..59) candleTimerSec = ss
                        }
                    }
                }

                // Skip lines containing % / $ / bonus / deposit / pure timers when extracting prices
                val isNoise = text.contains('%') ||
                    text.contains('$') ||
                    text.contains("bonus", ignoreCase = true) ||
                    text.contains("deposit", ignoreCase = true) ||
                    TIMER_REGEX.containsMatchIn(text) && !DECIMAL_PRICE_REGEX.containsMatchIn(text.replace(TIMER_REGEX, ""))

                if (!isNoise) {
                    val stripped = text.replace(TIMER_REGEX, " ")
                    DECIMAL_PRICE_REGEX.findAll(stripped).forEach { match ->
                        val raw = match.value
                        val value = raw.toDoubleOrNull() ?: return@forEach
                        if (value <= 0.0 || value > 500_000.0) return@forEach
                        val decimals = raw.substringAfter('.', "").length
                        if (decimals in 2..6) {
                            candidates.add(
                                PriceCandidate(
                                    value = value,
                                    raw = raw,
                                    centerXRatio = cx,
                                    centerYRatio = cy,
                                    decimals = decimals,
                                    lineText = text,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Also try matching ALL_MARKETS directly against combined text (handles truncated e.g. "USD/BD")
        val fullUpper = allLines.joinToString(" ").uppercase()
        val matchedMarket = findBestMarketMatch(pairHits, fullUpper)
        val detectedSymbol = matchedMarket?.symbol
            ?: pairHits.firstOrNull()
            ?: ""

        // Score price candidates: strongly prefer right-side price axis values (0.58 <= x <= 1.0)
        // and prices clustering tightly near the axis median (so random timestamps/footer numbers lose).
        val axisCandidates = candidates.filter { it.centerXRatio >= 0.56f && it.centerYRatio in 0.08f..0.82f }
        val pool = if (axisCandidates.isNotEmpty()) axisCandidates else candidates

        val bestCandidate = if (pool.isNotEmpty()) {
            val sortedVals = pool.map { it.value }.sorted()
            val median = sortedVals[sortedVals.size / 2]
            pool.maxByOrNull { c ->
                var score = 0.0
                if (c.centerXRatio >= 0.72f) score += 4.0
                else if (c.centerXRatio >= 0.56f) score += 2.0
                if (c.centerYRatio in 0.16f..0.72f) score += 1.5
                if (c.decimals in 2..5) score += 1.5
                val devPct = if (median > 0.0) abs(c.value - median) / median * 100.0 else 0.0
                if (devPct <= 3.0) score += 3.5
                else if (devPct <= 10.0) score += 1.0
                else score -= 4.0
                // Slight bonus if exact single-token price pill (like Quotex blue price tag "128.610")
                if (c.lineText.trim() == c.raw) score += 2.0
                // Match decimal count to recognized market pair if known
                if (matchedMarket != null && c.decimals == matchedMarket.decimals) score += 1.5
                score
            }
        } else null

        val priceStr = bestCandidate?.raw ?: ""
        val hintBn = buildString {
            if (detectedSymbol.isNotEmpty()) append("পেয়ার: $detectedSymbol")
            if (priceStr.isNotEmpty()) {
                if (isNotEmpty()) append(" · ")
                append("প্রাইস: $priceStr")
            }
            if (payoutPct != null) {
                if (isNotEmpty()) append(" · ")
                append("পেআউট: $payoutPct%")
            }
            if (isEmpty()) {
                append("স্ক্রিনশট থেকে স্পষ্ট প্রাইস/পেয়ার পাওয়া যায়নি — নিচে ম্যানুয়ালি লিখে নিন বা Gemini Vision চালান।")
            }
        }

        Log.d(TAG, "OCR done: lines=${allLines.size}, symbol=$detectedSymbol, price=$priceStr, payout=$payoutPct")
        OcrChartData(
            detectedSymbol = detectedSymbol,
            matchedMarketId = matchedMarket?.id,
            detectedPrice = priceStr,
            payoutPct = payoutPct,
            timeframeCode = detectedTimeframe,
            rawLineCount = allLines.size,
            axisCandidates = pool.map { it.value }.distinct().sorted().take(8),
            candleTimerSec = candleTimerSec,
            summaryHintBn = hintBn,
        )
    }

    private fun findBestMarketMatch(pairHits: List<String>, fullUpper: String): MarketPair? {
        val prefersOtc = fullUpper.contains("OTC")
        for (hit in pairHits) {
            val clean = hit.uppercase().replace("GOLD", "XAUUSD").replace(Regex("[^A-Z0-9]"), "")
            val wantsOtc = clean.contains("OTC") || prefersOtc
            val base = clean.replace("OTC", "")
            // Exact ID match
            ALL_MARKETS.firstOrNull { it.id.replace("_", "") == clean }?.let { return it }
            // Base match matching OTC preference
            ALL_MARKETS.firstOrNull { m ->
                m.isOtc == wantsOtc && m.id.replace("_", "").replace("OTC", "") == base
            }?.let { return it }
            // Prefix match for truncated Quotex mobile labels like "USD/BD..."
            if (base.length >= 5) {
                ALL_MARKETS.firstOrNull { m ->
                    val mb = m.id.replace("_", "").replace("OTC", "")
                    m.isOtc == wantsOtc && mb.startsWith(base)
                }?.let { return it }
            }
        }
        // Fallback scan for truncated "XXX/YY" directly inside full OCR text
        val truncMatch = Regex("\\b([A-Z]{3})/([A-Z]{2})\\b").find(fullUpper)
        if (truncMatch != null) {
            val prefix = truncMatch.groupValues[1] + truncMatch.groupValues[2]
            ALL_MARKETS.firstOrNull { m ->
                val mb = m.id.replace("_", "").replace("OTC", "")
                m.isOtc == prefersOtc && mb.startsWith(prefix)
            }?.let { return it }
        }
        // Final fallback: compact alphanumeric scan (handles "USDBDT", "EUR USD", etc.)
        val compact = fullUpper.replace(Regex("[^A-Z0-9]"), "")
        ALL_MARKETS
            .filter { it.isOtc == prefersOtc }
            .firstOrNull { m ->
                val base = m.id.replace("_", "").replace("OTC", "")
                base.length >= 6 && compact.contains(base)
            }?.let { return it }
        return null
    }
}
