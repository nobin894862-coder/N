package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.PairWinRateStat
import com.example.core.SignalDirection
import com.example.overlay.ChartRoiBounds
import com.example.overlay.MultiPairHeatmapEntry
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MultiPairHeatmapCard(
    entries: List<MultiPairHeatmapEntry>,
    historyByPair: Map<String, PairWinRateStat>,
    onClearHeatmap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("multi_pair_heatmap_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = BullionGold,
                        modifier = Modifier.size(19.dp),
                    )
                    Column {
                        Text(
                            text = "মাল্টি-পেয়ার হিটম্যাপ স্ক্যানার",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                        )
                        Text(
                            text = "লাইভ স্ক্যান করা পেয়ারগুলো A+ মান অনুযায়ী র‍্যাঙ্ক করা",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextSecondary,
                        )
                    }
                }
                if (entries.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHeatmap,
                        modifier = Modifier.testTag("clear_heatmap_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "হিটম্যাপ পরিষ্কার করুন",
                            tint = TextMuted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurfaceHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "ভাসমান স্ক্যানার চালু করে একে একে EUR/USD, GBP/USD, BTC বা যেকোনো OTC চার্টে যান — সেরা পেয়ারগুলো এখানে অটো হিটম্যাপ হিসেবে সাজবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    entries.take(8).forEach { item ->
                        val hist = historyByPair[item.pairSymbol]
                        HeatmapPairRow(entry = item, historyStat = hist)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapPairRow(
    entry: MultiPairHeatmapEntry,
    historyStat: PairWinRateStat?,
) {
    val accent = when {
        entry.devilsVetoed -> CrimsonBright
        entry.direction == SignalDirection.CALL_BUY -> EmeraldBright
        entry.direction == SignalDirection.PUT_SELL -> CrimsonBright
        else -> BullionGold
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurfaceHigh,
        border = BorderStroke(
            width = if (entry.heatScore >= 72 && !entry.devilsVetoed) 1.3.dp else 1.dp,
            color = accent.copy(alpha = if (entry.heatScore >= 72 && !entry.devilsVetoed) 0.58f else 0.25f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = entry.pairSymbol,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (entry.payoutPct != null) {
                        Text(
                            text = "${entry.payoutPct}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (entry.payoutPct >= 80) EmeraldBright else CrimsonBright,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "${entry.gradeLabelBn} · ${entry.heatScore}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = MonoFontFamily,
                        ),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (entry.heatScore / 100f).coerceIn(0f, 1f) },
                color = accent,
                trackColor = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val meta = buildString {
                    append("Win: ${entry.winRatePct}%")
                    if (entry.smcStructureCode.isNotBlank()) append(" · ${entry.smcStructureCode}")
                    append(" · MTF ${entry.freshSlotCount}/4")
                    if (historyStat != null && (historyStat.wins + historyStat.losses) >= 1) {
                        append(" · জার্নাল ${historyStat.winRatePct}%")
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = entry.ageLabelBn(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
fun ChartAreaCalibrationBar(
    bounds: ChartRoiBounds,
    overlayRunning: Boolean,
    onCalibrateClick: () -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_roi_calibration_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CropFree,
                    contentDescription = null,
                    tint = CyanAiBright,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = "চার্ট এরিয়া ক্যালিব্রেশন (ROI)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                    Text(
                        text = "বক্স সাইজ: ${bounds.widthPct}% × ${bounds.heightPct}% · ${if (overlayRunning) "ড্র্যাগ করতে ট্যাপ করুন" else "আগে স্ক্যানার চালু করুন"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFamily = MonoFontFamily),
                        color = TextSecondary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onResetClick,
                    modifier = Modifier.testTag("reset_roi_button"),
                ) {
                    Text("রিসেট", color = TextMuted, fontSize = 11.sp)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (overlayRunning) CyanAiBright.copy(alpha = 0.18f) else ObsidianSurfaceHigh,
                    border = BorderStroke(1.dp, if (overlayRunning) CyanAiBright else ObsidianOutline),
                    onClick = onCalibrateClick,
                    modifier = Modifier.testTag("open_roi_calibrator_button"),
                ) {
                    Text(
                        text = "ক্যালিব্রেট",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (overlayRunning) CyanAiBright else TextMuted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}
