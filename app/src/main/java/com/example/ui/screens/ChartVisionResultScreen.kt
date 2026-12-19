package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.MarketAnalysisReport
import com.example.core.PreTradeChecklistItem
import com.example.core.SignalDirection
import com.example.core.VisionAnalysisReport
import com.example.core.formatPrice
import com.example.ui.components.AccuracyArcGauge
import com.example.ui.components.DynamicBacktestCard
import com.example.ui.components.PreTradeChecklistCard
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.components.StrategyVoteBar
import com.example.ui.components.accentColor
import com.example.ui.theme.AmberHold
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnBullionGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ChartVisionResultScreen(
    report: VisionAnalysisReport,
    previewBitmap: Bitmap?,
    isTracked: Boolean,
    checklist: List<PreTradeChecklistItem>,
    lossStreak: Int,
    onTrackVision: () -> Unit,
    onOpenHistory: () -> Unit,
    onAnalyzeAnother: () -> Unit,
    onBack: () -> Unit,
    onToggleChecklist: (String) -> Unit,
    onResetChecklist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val accent = report.direction.accentColor()
    val riskColor = when (report.riskLevel.uppercase()) {
        "LOW" -> EmeraldBright
        "HIGH" -> CrimsonBright
        else -> AmberHold
    }
    var strategiesExpanded by remember { mutableStateOf(report.calibratedQuantReport != null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            // Top Bar
            Surface(
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianOutline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("vision_result_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "ফিরে যান",
                            tint = TextPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = report.symbol,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CyanAiBright.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = report.timeframe.code,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                    ),
                                    color = CyanAiBright,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                append(report.broker.displayName)
                                if (report.exactPrice > 0.0) append(" · প্রাইস: ${report.exactPrice.formatPrice(report.decimals)}")
                                if (report.payoutPct != null) append(" · পেআউট ${report.payoutPct}%")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = BullionGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.testTag("vision_result_history_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = "ফলাফল হিস্ট্রি",
                            tint = TextSecondary,
                        )
                    }
                }
            }

            // Main scrollable transparent report
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Engine Badge + Analyzed Screenshot Preview
                item(key = "vision_preview") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (previewBitmap != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(172.dp)
                                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                                        .background(ObsidianBg),
                                ) {
                                    Image(
                                        bitmap = previewBitmap.asImageBitmap(),
                                        contentDescription = "বিশ্লেষিত চার্ট স্ক্রিনশট",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = ObsidianBg.copy(alpha = 0.84f),
                                        border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = CyanAiBright,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = report.modelUsed,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = CyanAiBright,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = report.modelUsed,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = CyanAiBright,
                                    )
                                }
                            }

                            if (report.visualStatsBn.isNotBlank() || report.wickSummaryBn.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    if (report.visualStatsBn.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .background(BullionGold, CircleShape),
                                            )
                                            Text(
                                                text = report.visualStatsBn,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = TextSecondary,
                                            )
                                        }
                                    }
                                    if (report.wickSummaryBn.isNotBlank()) {
                                        Text(
                                            text = "উইক ও Doji স্ক্যান: ${report.wickSummaryBn}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = CyanAiBright,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Hero Verdict Card
                item(key = "vision_verdict_hero") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.8.dp, accent.copy(alpha = 0.72f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vision_verdict_hero"),
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    Brush.verticalGradient(
                                        listOf(accent.copy(alpha = 0.14f), ObsidianSurface),
                                    ),
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SignalDirectionBadge(direction = report.direction)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = riskColor.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, riskColor.copy(alpha = 0.45f)),
                                        ) {
                                            Text(
                                                text = "ঝুঁকি: ${report.riskLevel}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = riskColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                maxLines = 1,
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = ObsidianSurfaceHigh,
                                        ) {
                                            Text(
                                                text = "${report.matchedReasonsBn.size}টি মিলেছে",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = EmeraldBright,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                AccuracyArcGauge(
                                    accuracyPct = report.confidencePct,
                                    accentColor = accent,
                                    size = 86.dp,
                                )
                            }

                            Text(
                                text = report.summaryBn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                        }
                    }
                }

                // Prominent Transparent Decision Explanation Card
                item(key = "vision_why_decision") {
                    val titleText = report.whyDecisionTitleBn.ifBlank {
                        when (report.direction) {
                            SignalDirection.CALL_BUY -> "কেন UP / BUY এন্ট্রি নেব?"
                            SignalDirection.PUT_SELL -> "কেন DOWN / SELL এন্ট্রি নেব?"
                            SignalDirection.WAIT_HOLD -> "কেন এখন এন্ট্রি নেব না (NO TRADE)?"
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = accent.copy(alpha = 0.10f),
                        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vision_why_decision_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = when (report.direction) {
                                        SignalDirection.WAIT_HOLD -> Icons.Rounded.Shield
                                        else -> Icons.Rounded.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = titleText,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                )
                            }
                            Text(
                                text = report.whyDecisionBodyBn.ifBlank { report.entryAdviceBn },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                lineHeight = 22.sp,
                            )
                        }
                    }
                }

                // Dual-Timeframe Alignment Card (when M5/M15 screenshot was provided)
                if (report.mtfAlignmentTitleBn.isNotBlank()) {
                    item(key = "vision_mtf_align") {
                        val mtfColor = if (report.mtfAligned) EmeraldBright else AmberHold
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = mtfColor.copy(alpha = 0.10f),
                            border = BorderStroke(1.2.dp, mtfColor.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().testTag("vision_mtf_align_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = report.mtfAlignmentTitleBn,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = mtfColor,
                                )
                                Text(
                                    text = report.mtfAlignmentDetailBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                )
                            }
                        }
                    }
                }

                // Session, News & Money-Management Guard Summary
                val sg = report.sessionGuard
                val mg = report.moneyGuard
                if (sg != null || mg != null) {
                    item(key = "vision_guards_summary") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, ObsidianOutline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (sg != null) {
                                    Text(
                                        text = "সেশন: ${sg.sessionNameBn} (${sg.bdtTimeLabel})",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (sg.isNewsRiskWindow) CrimsonBright else CyanAiBright,
                                    )
                                    Text(
                                        text = sg.newsWarningBn ?: sg.noteBn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (sg.isNewsRiskWindow) CrimsonBright else TextSecondary,
                                    )
                                }
                                if (mg != null) {
                                    if (sg != null) HorizontalDivider(color = ObsidianOutline)
                                    Text(
                                        text = mg.summaryBn,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = EmeraldBright,
                                    )
                                    if (mg.warningBn != null) {
                                        Text(
                                            text = mg.warningBn,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CrimsonBright,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Matched Confirmations Card (✓ Emerald)
                if (report.matchedReasonsBn.isNotEmpty()) {
                    item(key = "vision_matched_reasons") {
                        ReasonBulletCard(
                            title = "কী কী কনফার্মেশন মিলেছে (${report.matchedReasonsBn.size}টি)",
                            icon = Icons.Rounded.CheckCircle,
                            accent = EmeraldBright,
                            reasons = report.matchedReasonsBn,
                            bulletPrefix = "✓",
                            testTag = "vision_matched_card",
                        )
                    }
                }

                // Risks / Conflicts Card (⚠ Amber / Crimson)
                if (report.riskReasonsBn.isNotEmpty() || report.entryAdviceBn.isNotBlank()) {
                    item(key = "vision_risk_reasons") {
                        val riskCardAccent = if (report.direction == SignalDirection.WAIT_HOLD) CrimsonBright else AmberHold
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, riskCardAccent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vision_risks_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = riskCardAccent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = if (report.direction == SignalDirection.WAIT_HOLD) {
                                            "কোন কোন কারণে NO TRADE দেওয়া হয়েছে"
                                        } else {
                                            "সতর্কতা ও ঝুঁকির বিষয়গুলো"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = riskCardAccent,
                                    )
                                }
                                report.riskReasonsBn.forEach { line ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = "⚠",
                                            color = riskCardAccent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                        )
                                        Text(
                                            text = line,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                if (report.entryAdviceBn.isNotBlank()) {
                                    HorizontalDivider(color = ObsidianOutline)
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = BullionGold,
                                            modifier = Modifier.size(16.dp).padding(top = 2.dp),
                                        )
                                        Text(
                                            text = "এন্ট্রি ও রিস্ক গাইড: ${report.entryAdviceBn}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = BullionGold,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Technical Snapshot Details
                item(key = "vision_tech_details") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "চার্ট টেকনিক্যাল বিবরণ",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                            )
                            DetailRow(Icons.Rounded.TrendingUp, "ক্যান্ডেল প্যাটার্ন", report.candlePatternBn)
                            DetailRow(Icons.Rounded.RocketLaunch, "ট্রেন্ড ও স্ট্রাকচার", report.trendBn)
                            DetailRow(Icons.Rounded.Shield, "মূল জোন (S/R · SMC)", report.keyZonesBn)
                        }
                    }
                }

                // Calm Optional Cloud Info Note (only when offline fallback ran)
                if (report.usedOcrOnlyFallback && !report.errorNoteBn.isNullOrBlank()) {
                    item(key = "vision_cloud_info") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CyanAiBright.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.32f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = CyanAiBright,
                                    modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                )
                                Text(
                                    text = report.errorNoteBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Dynamic Backtest & Expandable 30-Strategy Breakdown
                val quant = report.calibratedQuantReport
                if (quant != null) {
                    val bt = quant.backtest
                    if (bt != null) {
                        item(key = "vision_dynamic_backtest") {
                            DynamicBacktestCard(backtest = bt)
                        }
                    }
                    item(key = "vision_quant_breakdown") {
                        ExpandableQuantBreakdownCard(
                            quant = quant,
                            decimals = report.decimals,
                            expanded = strategiesExpanded,
                            onToggle = { strategiesExpanded = !strategiesExpanded },
                        )
                    }
                }

                // Pre-Trade Discipline Checklist
                item(key = "vision_checklist") {
                    PreTradeChecklistCard(
                        items = checklist,
                        lossStreak = lossStreak,
                        onToggleItem = onToggleChecklist,
                        onResetChecklist = onResetChecklist,
                    )
                }
            }
        }

        // Sticky Bottom Action Bar
        Surface(
            color = ObsidianSurface.copy(alpha = 0.97f),
            border = BorderStroke(1.dp, ObsidianOutline),
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 720.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onAnalyzeAnother,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianOutline),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("vision_new_scan_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "নতুন ছবি",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                    )
                }

                Button(
                    onClick = onTrackVision,
                    enabled = !isTracked,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isTracked) ObsidianSurfaceHigh else BullionGold,
                        contentColor = if (isTracked) EmeraldBright else OnBullionGold,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("vision_result_track_button"),
                ) {
                    Icon(
                        imageVector = if (isTracked) Icons.Rounded.CheckCircle else Icons.Rounded.TrackChanges,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isTracked) "ট্র্যাকিংয়ে যুক্ত আছে ✓" else "সিগন্যাল ট্র্যাক করুন (Win/Loss)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReasonBulletCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    reasons: List<String>,
    bulletPrefix: String,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
            }
            reasons.forEach { reason ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = bulletPrefix,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurfaceHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CyanAiBright,
                modifier = Modifier.size(16.dp).padding(top = 2.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(value, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun ExpandableQuantBreakdownCard(
    quant: MarketAnalysisReport,
    decimals: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val sortedVotes = remember(quant.strategyVotes, quant.direction) {
        val aligned = quant.strategyVotes.filter { it.direction == quant.direction && quant.direction != SignalDirection.WAIT_HOLD }
            .sortedByDescending { it.confidence }
        val others = quant.strategyVotes.filterNot { it in aligned }
            .sortedByDescending { it.confidence }
        (aligned + others).take(12)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, BullionGold.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vision_quant_breakdown_card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = null, tint = BullionGold, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "৩০ স্ট্র্যাটেজি ভোট বিশ্লেষণ",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                    Text(
                        text = "S: ${quant.technicals.supportLevel.formatPrice(decimals)} · R: ${quant.technicals.resistanceLevel.formatPrice(decimals)} · জোন ${quant.playbook.matchedZonesCount}/৫",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = BullionGold,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "সংকুচিত করুন" else "বিস্তারিত দেখুন",
                    tint = TextSecondary,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StrategyVoteBar(
                        buyCount = quant.buyCount,
                        neutralCount = quant.neutralCount,
                        sellCount = quant.sellCount,
                    )
                    sortedVotes.forEach { vote ->
                        val vColor = vote.direction.accentColor()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ObsidianSurfaceHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = vColor.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = when (vote.direction) {
                                            SignalDirection.CALL_BUY -> "BUY"
                                            SignalDirection.PUT_SELL -> "SELL"
                                            SignalDirection.WAIT_HOLD -> "HOLD"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                        ),
                                        color = vColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = vote.nameBn,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = vote.reasonBn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (quant.strategyVotes.size > sortedVotes.size) {
                        Text(
                            text = "মোট ${quant.strategyVotes.size}টির মধ্যে শীর্ষ ${sortedVotes.size}টি দেখানো হয়েছে।",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }
                }
            }
        }
    }
}
