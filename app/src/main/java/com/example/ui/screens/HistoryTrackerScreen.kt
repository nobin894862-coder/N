package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.TrackedSignalRecord
import com.example.core.TradeStatus
import com.example.core.formatPrice
import com.example.ui.SignalPulseUiState
import com.example.ui.components.CloudJournalBackupCard
import com.example.ui.components.SmallPill
import com.example.ui.components.accentColor
import com.example.ui.theme.AmberHold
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
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun HistoryTrackerScreen(
    state: SignalPulseUiState,
    onCheckLive: (TrackedSignalRecord) -> Unit,
    onMarkOutcome: (TrackedSignalRecord, TradeStatus) -> Unit,
    onDelete: (String) -> Unit,
    onRestoreFromCloud: (List<TrackedSignalRecord>) -> Unit = {},
    onShowToast: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val wins = state.history.count { it.status == TradeStatus.WIN }
    val losses = state.history.count { it.status == TradeStatus.LOSS }
    val settled = wins + losses
    val winRate = if (settled > 0) ((wins.toFloat() / settled) * 100).toInt() else 0

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "লাইভ প্রাইস চেক বা ম্যানুয়ালি প্রতিটি সিগন্যালের লাভ / লস হিসাব রাখুন",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            // Win/Loss Summary Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryStatCard("মোট", "${state.history.size}", TextPrimary, Modifier.weight(1f))
                SummaryStatCard("লাভ (WIN)", "$wins", EmeraldBright, Modifier.weight(1f))
                SummaryStatCard("লস (LOSS)", "$losses", CrimsonBright, Modifier.weight(1f))
                SummaryStatCard("উইন রেট", "$winRate%", BullionGold, Modifier.weight(1f))
            }

            Spacer(Modifier.height(8.dp))

            // Cloud Trade Journal Backup (Firestore + Google Sign-In)
            CloudJournalBackupCard(
                localRecords = state.history,
                onRestoreFromCloud = onRestoreFromCloud,
                onShowToast = onShowToast,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Spacer(Modifier.height(6.dp))

            // Analytics Segmented Tabs (only when history exists)
            val analytics = state.historyAnalytics
            var analyticsTab by rememberSaveable { mutableIntStateOf(0) }
            if (state.history.isNotEmpty()) {
                if (analytics.currentLossStreak >= 2) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonBright.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, CrimsonBright.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "সতর্কতা: টানা ${analytics.currentLossStreak} টি লস হয়েছে — নতুন এন্ট্রি নেওয়ার আগে বিরতি নিন ও চার্ট কোয়ালিটি যাচাই করুন।",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = CrimsonBright,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("সব রেকর্ড", "পেয়ার Win Rate", "টাইমফ্রেম").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = analyticsTab == idx,
                            onClick = { analyticsTab = idx },
                            label = { Text(label, fontSize = 11.5.sp, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ObsidianSurface,
                                labelColor = TextSecondary,
                                selectedContainerColor = BullionGold.copy(alpha = 0.2f),
                                selectedLabelColor = BullionGold,
                            ),
                            modifier = Modifier.testTag("history_tab_$idx"),
                        )
                    }
                }
            }

            if (state.history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.history_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.history_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                when (analyticsTab) {
                    1 -> LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (analytics.bestPairSymbol != null || analytics.riskiestPairSymbol != null) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    analytics.bestPairSymbol?.let { best ->
                                        SummaryStatCard("সেরা পেয়ার", best, EmeraldBright, Modifier.weight(1f))
                                    }
                                    analytics.riskiestPairSymbol?.let { risky ->
                                        SummaryStatCard("ঝুঁকিপূর্ণ পেয়ার", risky, CrimsonBright, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        items(analytics.byPair, key = { it.symbol }) { stat ->
                            WinRateBreakdownRow(
                                title = stat.symbol,
                                wins = stat.wins,
                                losses = stat.losses,
                                pending = stat.pending,
                                winRatePct = stat.winRatePct,
                            )
                        }
                    }
                    2 -> LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(analytics.byTimeframe, key = { it.timeframeCode }) { stat ->
                            WinRateBreakdownRow(
                                title = "${stat.timeframeCode} টাইমফ্রেম",
                                wins = stat.wins,
                                losses = stat.losses,
                                pending = stat.pending,
                                winRatePct = stat.winRatePct,
                            )
                        }
                    }
                    else -> LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.history, key = { it.id }) { record ->
                            HistoryRecordCard(
                                record = record,
                                nowMs = state.nowMs,
                                isChecking = state.isCheckingLiveId == record.id,
                                onCheckLive = { onCheckLive(record) },
                                onMarkWin = { onMarkOutcome(record, TradeStatus.WIN) },
                                onMarkLoss = { onMarkOutcome(record, TradeStatus.LOSS) },
                                onDelete = { onDelete(record.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WinRateBreakdownRow(
    title: String,
    wins: Int,
    losses: Int,
    pending: Int,
    winRatePct: Int,
) {
    val settled = wins + losses
    val color = when {
        settled == 0 -> TextMuted
        winRatePct >= 65 -> EmeraldBright
        winRatePct >= 50 -> BullionGold
        else -> CrimsonBright
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = TextPrimary,
                )
                Text(
                    text = if (settled > 0) "$winRatePct%" else "চলমান",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = color,
                )
            }
            LinearProgressIndicator(
                progress = { if (settled > 0) (winRatePct / 100f).coerceIn(0f, 1f) else 0f },
                color = color,
                trackColor = ObsidianSurfaceHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
            Text(
                text = "WIN: $wins · LOSS: $losses · অপেক্ষমাণ: $pending",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = color,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = TextMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HistoryRecordCard(
    record: TrackedSignalRecord,
    nowMs: Long,
    isChecking: Boolean,
    onCheckLive: () -> Unit,
    onMarkWin: () -> Unit,
    onMarkLoss: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusColor = when (record.status) {
        TradeStatus.WIN -> EmeraldBright
        TradeStatus.LOSS -> CrimsonBright
        TradeStatus.DRAW -> AmberHold
        TradeStatus.PENDING -> CyanAiBright
    }
    val remainingSec = ((record.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
    val countdownText = "%02d:%02d".format(remainingSec / 60, remainingSec % 60)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = record.marketSymbol,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = TextPrimary,
                        )
                        SmallPill(text = record.direction.labelEn, color = record.direction.accentColor())
                        if (record.geminiAligned) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = "Gemini aligned", tint = CyanAiBright, modifier = Modifier.size(14.dp))
                        }
                    }
                    Text(
                        text = "${record.brokerName} · ${record.timeframeCode} · এক্যুরেসি ${record.accuracyPct}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_history),
                        tint = TextMuted,
                    )
                }
            }

            // Entry / SL / TP / Exit Prices
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurfaceHigh,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MiniPrice("এন্ট্রি", record.entryPrice.formatPrice(record.decimals), BullionGold)
                    MiniPrice("SL", record.stopLoss.formatPrice(record.decimals), CrimsonBright)
                    MiniPrice("TP", record.takeProfit.formatPrice(record.decimals), EmeraldBright)
                    if (record.exitPrice != null) {
                        MiniPrice("এক্সিট", record.exitPrice.formatPrice(record.decimals), statusColor)
                    } else if (record.status == TradeStatus.PENDING) {
                        MiniPrice("সময় বাকি", if (remainingSec > 0) countdownText else "শেষ!", CyanAiBright)
                    }
                }
            }

            // Status Badge & Note
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (record.status) {
                            TradeStatus.WIN -> Icons.Rounded.CheckCircle
                            TradeStatus.LOSS -> Icons.Rounded.Cancel
                            else -> Icons.Rounded.Schedule
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = record.status.labelBn,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = statusColor,
                    )
                }
                Text(
                    text = record.noteBn,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    textAlign = TextAlign.End,
                )
            }

            // Action Buttons: Auto Live Check + Manual Win / Loss
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onCheckLive,
                    enabled = !isChecking,
                    modifier = Modifier
                        .weight(1.35f)
                        .height(48.dp)
                        .testTag("check_live_${record.id}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(color = CyanAiBright, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "লাইভ চেক",
                            color = CyanAiBright,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Button(
                    onClick = onMarkWin,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSignal.copy(alpha = if (record.status == TradeStatus.WIN) 1f else 0.22f),
                        contentColor = if (record.status == TradeStatus.WIN) OnEmerald else EmeraldBright,
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Text("লাভ", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Button(
                    onClick = onMarkLoss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonSignal.copy(alpha = if (record.status == TradeStatus.LOSS) 1f else 0.22f),
                        contentColor = if (record.status == TradeStatus.LOSS) Color.White else CrimsonBright,
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Text("লস", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun MiniPrice(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = color,
        )
    }
}
