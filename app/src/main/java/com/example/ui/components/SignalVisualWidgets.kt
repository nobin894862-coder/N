package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.SignalDirection
import com.example.ui.theme.AmberHold
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonSignal
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianOutlineVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

fun SignalDirection.accentColor(): Color = when (this) {
    SignalDirection.CALL_BUY -> EmeraldBright
    SignalDirection.PUT_SELL -> CrimsonBright
    SignalDirection.WAIT_HOLD -> AmberHold
}

fun SignalDirection.containerColor(): Color = when (this) {
    SignalDirection.CALL_BUY -> EmeraldContainer
    SignalDirection.PUT_SELL -> CrimsonContainer
    SignalDirection.WAIT_HOLD -> Color(0xFF2F2107)
}

@Composable
fun SmallPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.42f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun SignalDirectionBadge(
    direction: SignalDirection,
    modifier: Modifier = Modifier,
) {
    val accent = direction.accentColor()
    val bg = direction.containerColor()
    val icon = when (direction) {
        SignalDirection.CALL_BUY -> Icons.AutoMirrored.Rounded.TrendingUp
        SignalDirection.PUT_SELL -> Icons.AutoMirrored.Rounded.TrendingDown
        SignalDirection.WAIT_HOLD -> Icons.Rounded.PauseCircle
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = direction.labelEn,
                tint = accent,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = direction.labelEn,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accent,
                )
                Text(
                    text = direction.labelBn,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
fun AccuracyArcGauge(
    accuracyPct: Int,
    accentColor: Color,
    size: Dp = 84.dp,
    modifier: Modifier = Modifier,
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (accuracyPct.coerceIn(0, 100) / 100f) * 260f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "accuracy_arc",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = ObsidianOutlineVariant,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = accentColor,
                startAngle = 140f,
                sweepAngle = animatedSweep,
                useCenter = false,
                style = stroke,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$accuracyPct%",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                ),
                color = accentColor,
            )
            Text(
                text = "এক্যুরেসি",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                color = TextMuted,
            )
        }
    }
}

@Composable
fun StrategyVoteBar(
    buyCount: Int,
    neutralCount: Int,
    sellCount: Int,
    modifier: Modifier = Modifier,
) {
    val total = (buyCount + neutralCount + sellCount).coerceAtLeast(1).toFloat()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("BUY: $buyCount", style = MaterialTheme.typography.labelMedium, color = EmeraldBright)
            Text("HOLD: $neutralCount", style = MaterialTheme.typography.labelMedium, color = AmberHold)
            Text("SELL: $sellCount", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ObsidianOutlineVariant),
        ) {
            if (buyCount > 0) {
                Box(
                    Modifier
                        .weight(buyCount / total)
                        .fillMaxHeight()
                        .background(EmeraldSignal),
                )
            }
            if (neutralCount > 0) {
                Box(
                    Modifier
                        .weight(neutralCount / total)
                        .fillMaxHeight()
                        .background(AmberHold.copy(alpha = 0.7f)),
                )
            }
            if (sellCount > 0) {
                Box(
                    Modifier
                        .weight(sellCount / total)
                        .fillMaxHeight()
                        .background(CrimsonSignal),
                )
            }
        }
    }
}
