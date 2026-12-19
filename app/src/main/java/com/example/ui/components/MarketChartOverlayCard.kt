package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Candle
import com.example.core.MarketAnalysisReport
import com.example.core.SignalDirection
import com.example.core.formatPrice
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonSignal
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MarketChartOverlayCard(
    report: MarketAnalysisReport,
    modifier: Modifier = Modifier,
) {
    var showCandles by remember(report.id) { mutableStateOf(true) }
    val positive = report.priceChangePct >= 0.0
    val changeColor = if (positive) EmeraldBright else CrimsonBright

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
        tonalElevation = 2.dp,
    ) {
        Column {
            // Market Photo Banner with optional Live Candlestick Chart overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
            ) {
                Image(
                    painter = painterResource(id = report.market.bannerDrawable),
                    contentDescription = stringResource(R.string.cd_market_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                // Dark cinematic scrim for high readability
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.78f),
                                    ObsidianBg.copy(alpha = if (showCandles) 0.76f else 0.35f),
                                    ObsidianBg.copy(alpha = 0.94f),
                                ),
                            ),
                        ),
                )

                // Overlaid Live Candlestick Canvas
                AnimatedContent(
                    targetState = showCandles,
                    label = "chart_photo_toggle",
                    modifier = Modifier.fillMaxSize(),
                ) { candlesVisible ->
                    if (candlesVisible) {
                        CandlestickOverlayCanvas(
                            candles = report.candles.takeLast(36),
                            entryPrice = report.entryPrice,
                            stopLoss = report.stopLoss,
                            takeProfit = report.takeProfit,
                            direction = report.direction,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 66.dp, bottom = 52.dp, start = 12.dp, end = 12.dp),
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }

                // Top Row: Market Name + Broker & Timeframe Badges
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = report.market.symbol,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = TextPrimary,
                            )
                            if (report.market.isOtc) {
                                Spacer(Modifier.width(6.dp))
                                SmallPill(text = "OTC", color = BullionGold)
                            }
                        }
                        Text(
                            text = "${report.market.nameBn} · ${report.broker.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallPill(text = report.timeframe.code, color = CyanAiBright)
                    }
                }

                // Bottom Row: Live Spot Price + % Change + Legend
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = report.currentPrice.formatPrice(report.market.decimals),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = TextPrimary,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = report.dataSourceLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = changeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, changeColor.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = "%s%.2f%%".format(if (positive) "+" else "", report.priceChangePct),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = changeColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            // Bottom Strip: Toggle between Photo+Chart vs Pure Photo + Level Legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurfaceHigh)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showCandles,
                        onClick = { showCandles = true },
                        label = { Text("লাইভ চার্ট", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.AutoGraph, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BullionGold.copy(alpha = 0.2f),
                            selectedLabelColor = BullionGold,
                            selectedLeadingIconColor = BullionGold,
                        ),
                    )
                    FilterChip(
                        selected = !showCandles,
                        onClick = { showCandles = false },
                        label = { Text("মার্কেট ফটো", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanAiBright.copy(alpha = 0.2f),
                            selectedLabelColor = CyanAiBright,
                            selectedLeadingIconColor = CyanAiBright,
                        ),
                    )
                }

                if (showCandles && report.direction != SignalDirection.WAIT_HOLD) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LegendDot(label = "TP", color = EmeraldBright)
                        LegendDot(label = "SL", color = CrimsonBright)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(3.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun CandlestickOverlayCanvas(
    candles: List<Candle>,
    entryPrice: Double,
    stopLoss: Double,
    takeProfit: Double,
    direction: SignalDirection,
    modifier: Modifier = Modifier,
) {
    if (candles.isEmpty()) return
    Canvas(modifier = modifier) {
        val includeLevels = direction != SignalDirection.WAIT_HOLD
        val dataMin = candles.minOf { it.low }
        val dataMax = candles.maxOf { it.high }
        val minVal = if (includeLevels) minOf(dataMin, stopLoss, takeProfit, entryPrice) else dataMin
        val maxVal = if (includeLevels) maxOf(dataMax, stopLoss, takeProfit, entryPrice) else dataMax
        val span = (maxVal - minVal).coerceAtLeast(1e-9)

        fun yFor(price: Double): Float {
            val norm = ((price - minVal) / span).toFloat()
            return size.height * (1f - norm)
        }

        // Subtle grid lines
        val gridColor = Color.White.copy(alpha = 0.08f)
        for (i in 1..3) {
            val y = size.height * (i / 4f)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }

        // Entry / SL / TP dashed guide lines
        if (includeLevels) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            drawLine(
                color = BullionGold.copy(alpha = 0.85f),
                start = Offset(0f, yFor(entryPrice)),
                end = Offset(size.width, yFor(entryPrice)),
                strokeWidth = 2f,
                pathEffect = dash,
            )
            drawLine(
                color = EmeraldBright.copy(alpha = 0.85f),
                start = Offset(0f, yFor(takeProfit)),
                end = Offset(size.width, yFor(takeProfit)),
                strokeWidth = 2f,
                pathEffect = dash,
            )
            drawLine(
                color = CrimsonBright.copy(alpha = 0.85f),
                start = Offset(0f, yFor(stopLoss)),
                end = Offset(size.width, yFor(stopLoss)),
                strokeWidth = 2f,
                pathEffect = dash,
            )
        }

        // Draw crisp candlesticks
        val step = size.width / candles.size.coerceAtLeast(1)
        val bodyWidth = (step * 0.62f).coerceIn(3f, 16f)

        candles.forEachIndexed { idx, c ->
            val cx = idx * step + step / 2f
            val bull = c.close >= c.open
            val color = if (bull) EmeraldSignal else CrimsonSignal
            val yHigh = yFor(c.high)
            val yLow = yFor(c.low)
            val yOpen = yFor(c.open)
            val yClose = yFor(c.close)

            drawLine(
                color = color,
                start = Offset(cx, yHigh),
                end = Offset(cx, yLow),
                strokeWidth = 2f,
            )

            val top = minOf(yOpen, yClose)
            val height = kotlin.math.abs(yClose - yOpen).coerceAtLeast(2.5f)
            drawRect(
                color = color,
                topLeft = Offset(cx - bodyWidth / 2f, top),
                size = Size(bodyWidth, height),
            )
        }
    }
}
