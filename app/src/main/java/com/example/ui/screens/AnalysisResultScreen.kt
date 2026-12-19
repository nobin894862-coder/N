package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.MarketAnalysisReport
import com.example.core.SignalDirection
import com.example.core.StrategyVoteItem
import com.example.core.UserBias
import com.example.core.formatPrice
import com.example.ui.SignalPulseUiState
import com.example.ui.components.AccuracyArcGauge
import com.example.ui.components.BiasCrossCheckCard
import com.example.ui.components.DynamicBacktestCard
import com.example.ui.components.FourAgentCouncilCard
import com.example.ui.components.MarketChartOverlayCard
import com.example.ui.components.MultiSourceLivePriceCard
import com.example.ui.components.PreTradeChecklistCard
import com.example.ui.components.ProPlaybookCard
import com.example.ui.components.SessionAndNewsGuardBanner
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.components.SmallPill
import com.example.ui.components.StrategyVoteBar
import com.example.ui.components.accentColor
import com.example.ui.theme.AmberHold
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CrimsonBright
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
fun AnalysisResultScreen(
    state: SignalPulseUiState,
    onSelectReportTab: (Int) -> Unit,
    onNewAnalysis: () -> Unit,
    onRerunAnalysis: () -> Unit,
    onTrackSignal: (MarketAnalysisReport) -> Unit,
    onOpenHistory: () -> Unit,
    onToggleChecklist: (String) -> Unit,
    onResetChecklist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val report = state.activeReport ?: return
    val isTracked = report.id in state.trackedIdsFromReports ||
        state.history.any { it.id == report.id }
    var expandAllStrategies by remember(report.id) { mutableStateOf(false) }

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
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNewAnalysis) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Column {
                        Text("প্রো অ্যানালাইসিস রেজাল্ট", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text(
                            "${report.broker.displayName} · ${report.timeframe.code} (${report.timeframe.labelBn})",
                            style = MaterialTheme.typography.bodySmall,
                            color = BullionGold,
                        )
                    }
                }
                IconButton(
                    onClick = onRerunAnalysis,
                    modifier = Modifier.testTag("rerun_analysis_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Re-analyze", tint = CyanAiBright)
                }
            }

            if (state.reports.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.reports.forEachIndexed { idx, r ->
                        val selected = idx == state.activeReportIndex
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectReportTab(idx) },
                            label = {
                                Text(
                                    text = "${r.market.symbol} · ${r.accuracyPct}%",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = r.direction.accentColor().copy(alpha = 0.2f),
                                selectedLabelColor = r.direction.accentColor(),
                            ),
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. HERO MARKET PHOTO + LIVE CANDLESTICK CHART
                item {
                    MarketChartOverlayCard(report = report)
                }

                // 2. TRADER BIAS CROSS-CHECK CARD (if user picked UP or DOWN)
                if (report.userBias != UserBias.NONE) {
                    item {
                        BiasCrossCheckCard(report = report)
                    }
                }

                // 3. PRIMARY SIGNAL CARD + EXACT X/30 CONFLUENCE COUNTER
                item {
                    val accent = report.direction.accentColor()
                    val displayAcc = if (report.userBias != UserBias.NONE) report.biasCombinedAccuracyPct else report.accuracyPct
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                SignalDirectionBadge(direction = report.direction, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(12.dp))
                                AccuracyArcGauge(accuracyPct = displayAcc, accentColor = accent, size = 86.dp)
                            }

                            // Highlight Strip: How many of 30 strategies matched!
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "একসাথে মিলেছে: ${report.matchedStrategiesCount} / ৩০ স্ট্র্যাটেজি",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = accent,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    SmallPill(text = "${report.matchedStrategiesPct}% ঐকমত্য", color = BullionGold)
                                }
                            }

                            // Entry / SL / TP / Timeframe / R:R Grid
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MetricTile(stringResource(R.string.result_entry), report.entryPrice.formatPrice(report.market.decimals), BullionGold, Modifier.weight(1f))
                                    MetricTile(stringResource(R.string.result_timeframe), "${report.timeframe.code} (${report.timeframe.minutes}m)", CyanAiBright, Modifier.weight(1f))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MetricTile(stringResource(R.string.result_stop_loss), report.stopLoss.formatPrice(report.market.decimals), CrimsonBright, Modifier.weight(1f))
                                    MetricTile(stringResource(R.string.result_take_profit), report.takeProfit.formatPrice(report.market.decimals), EmeraldBright, Modifier.weight(1f))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MetricTile(stringResource(R.string.result_rr), report.riskRewardRatio, TextPrimary, Modifier.weight(1f))
                                    MetricTile("মার্কেট মোড", report.technicals.regimeBn.take(18), AmberHold, Modifier.weight(1f), mono = false)
                                }
                            }

                            // Later Entry Plan Box
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = ObsidianSurfaceHigh,
                                border = BorderStroke(1.dp, ObsidianOutline),
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = BullionGold, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(stringResource(R.string.result_later_entry_title), style = MaterialTheme.typography.titleSmall, color = BullionGold)
                                        Spacer(Modifier.height(2.dp))
                                        Text(report.entryPlanBn, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                            }

                            // Track Win/Loss Buttons
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!isTracked) {
                                    Button(
                                        onClick = { onTrackSignal(report) },
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("track_signal_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSignal, contentColor = OnEmerald),
                                    ) {
                                        Icon(Icons.Rounded.TrackChanges, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("ট্র্যাক করুন (Win/Loss)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                } else {
                                    Button(
                                        onClick = onOpenHistory,
                                        modifier = Modifier.weight(1f).height(50.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSignal.copy(alpha = 0.2f), contentColor = EmeraldBright),
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("ফলাফল ট্যাবে দেখুন", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onNewAnalysis,
                                    modifier = Modifier.height(50.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ObsidianOutline),
                                ) {
                                    Text("নতুন", color = TextPrimary)
                                }
                            }
                        }
                    }
                }

                // 4. MULTI-SOURCE LIVE PRICE FEED
                item {
                    MultiSourceLivePriceCard(
                        quotes = report.liveQuotes,
                        medianPrice = report.medianLivePrice,
                        decimals = report.market.decimals,
                    )
                }

                // 5. 1m + 5m PRO ENTRY PLAYBOOK (Cleanliness, MTF, MACD Div, ZigZag 50%, 5 Zones!)
                item {
                    ProPlaybookCard(report = report)
                }

                // 6. 4-AGENT GEMINI AI COUNCIL
                item {
                    FourAgentCouncilCard(report = report)
                }

                // 6B. SESSION / NEWS RISK & DYNAMIC BACKTEST AUTO-WEIGHTING
                item {
                    SessionAndNewsGuardBanner(
                        session = state.currentSessionGuard,
                        twelveDataActive = state.twelveDataActive,
                    )
                }
                val bt = report.backtest
                if (bt != null) {
                    item {
                        DynamicBacktestCard(backtest = bt)
                    }
                }

                // 7. TECHNICAL SNAPSHOT
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianOutline),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("প্রো টেকনিক্যাল স্ন্যাপশট", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricTile("RSI (14)", "%.1f".format(report.technicals.rsi14), CyanAiBright, Modifier.weight(1f))
                                MetricTile("ADX শক্তি", "%.1f".format(report.technicals.adx14), BullionGold, Modifier.weight(1f))
                                MetricTile("Stoch %K", "%.0f".format(report.technicals.stochK), EmeraldBright, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricTile("সাপোর্ট (S)", report.technicals.supportLevel.formatPrice(report.market.decimals), EmeraldBright, Modifier.weight(1f))
                                MetricTile("রেজিস্ট্যান্স (R)", report.technicals.resistanceLevel.formatPrice(report.market.decimals), CrimsonBright, Modifier.weight(1f))
                            }
                        }
                    }
                }

                // 8. ALL 30 STRATEGIES BREAKDOWN
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianOutline),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandAllStrategies = !expandAllStrategies }
                                    .testTag("toggle_30_strategies"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(stringResource(R.string.result_strategies_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("মিলছে: ${report.matchedStrategiesCount}/৩০ টি (${report.matchedStrategiesPct}%)", style = MaterialTheme.typography.bodySmall, color = BullionGold)
                                }
                                Icon(
                                    imageVector = if (expandAllStrategies) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Expand strategies",
                                    tint = BullionGold,
                                )
                            }

                            StrategyVoteBar(report.buyCount, report.neutralCount, report.sellCount)

                            val preview = if (expandAllStrategies) report.strategyVotes else report.strategyVotes.take(6)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                preview.forEach { v -> StrategyVoteRow(v) }
                            }

                            OutlinedButton(
                                onClick = { expandAllStrategies = !expandAllStrategies },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BullionGold.copy(alpha = 0.4f)),
                            ) {
                                Text(
                                    text = if (expandAllStrategies) "সংক্ষিপ্ত করুন" else "সব ৩০টি স্ট্র্যাটেজির ভোট দেখুন (${report.strategyVotes.size})",
                                    color = BullionGold,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }

                // 8.5 Pre-Trade Discipline Checklist (anti-emotional gate)
                item {
                    PreTradeChecklistCard(
                        items = state.checklist,
                        lossStreak = state.historyAnalytics.currentLossStreak,
                        onToggleItem = onToggleChecklist,
                        onResetChecklist = onResetChecklist,
                    )
                }

                // 9. Disclaimer
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "শুধুমাত্র বিশ্লেষণ ও শিক্ষামূলক উদ্দেশ্যে। সর্বদা ১%–৫% রিস্ক ম্যানেজমেন্ট মেনে ট্রেড করুন — মার্কেটে ঝুঁকি থাকে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    mono: Boolean = true,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurfaceHigh,
        border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.7f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextMuted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = if (mono) MonoFontFamily else MaterialTheme.typography.titleSmall.fontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = color,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StrategyVoteRow(vote: StrategyVoteItem) {
    val accent = vote.direction.accentColor()
    val shortLabel = when (vote.direction) {
        SignalDirection.CALL_BUY -> "BUY"
        SignalDirection.PUT_SELL -> "SELL"
        SignalDirection.WAIT_HOLD -> "HOLD"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurfaceHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("#${vote.id}", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.width(26.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(vote.nameBn, style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp), color = TextPrimary)
                Text(vote.reasonBn, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = TextSecondary)
            }
            Spacer(Modifier.width(8.dp))
            SmallPill(text = "$shortLabel ${(vote.confidence * 100).toInt()}%", color = accent)
        }
    }
}
