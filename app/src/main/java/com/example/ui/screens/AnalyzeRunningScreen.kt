package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.AnalysisStepUi
import com.example.ui.SignalPulseUiState
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianOutlineVariant
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AnalyzeRunningScreen(
    state: SignalPulseUiState,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "scanner")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )
    val smoothProgress by animateFloatAsState(
        targetValue = state.progressFloat.coerceIn(0.05f, 1f),
        animationSpec = tween(420),
        label = "progress",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Animated Scanner Ring
            Box(
                modifier = Modifier.size(168.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(168.dp)) {
                    drawCircle(
                        color = ObsidianOutlineVariant,
                        style = Stroke(width = 8.dp.toPx()),
                    )
                    rotate(spinAngle) {
                        drawArc(
                            color = BullionGold,
                            startAngle = 0f,
                            sweepAngle = 110f,
                            useCenter = false,
                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = CyanAiBright,
                            startAngle = 180f,
                            sweepAngle = 90f,
                            useCenter = false,
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = BullionGold,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${(smoothProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = TextPrimary,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.analyze_running_title),
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${state.selectedBroker.displayName} · ${state.selectedTimeframe.code} · ${state.activeMarketLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = BullionGold,
            )

            Spacer(Modifier.height(18.dp))

            LinearProgressIndicator(
                progress = { smoothProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp)),
                color = EmeraldBright,
                trackColor = ObsidianOutlineVariant,
            )

            Spacer(Modifier.height(24.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.progressSteps.forEach { step ->
                    StepRow(step)
                }
            }
        }
    }
}

@Composable
private fun StepRow(step: AnalysisStepUi) {
    val border = when {
        step.active -> CyanAiBright.copy(alpha = 0.7f)
        step.done -> EmeraldBright.copy(alpha = 0.4f)
        else -> ObsidianOutline
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (step.active) ObsidianSurface else ObsidianSurface.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(
                        color = when {
                            step.done -> EmeraldBright.copy(alpha = 0.16f)
                            step.active -> CyanAiBright.copy(alpha = 0.16f)
                            else -> ObsidianOutlineVariant
                        },
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    step.done -> Icon(Icons.Rounded.CheckCircle, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                    step.active -> CircularProgressIndicator(color = CyanAiBright, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    else -> Icon(Icons.Rounded.RadioButtonUnchecked, null, tint = TextMuted, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.titleBn,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                    color = if (step.done || step.active) TextPrimary else TextSecondary,
                )
                Text(
                    text = step.subtitleBn,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
    }
}
