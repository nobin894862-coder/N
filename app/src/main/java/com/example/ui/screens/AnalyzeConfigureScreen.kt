package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Broker
import com.example.core.TimeframeOption
import com.example.core.VisionAnalysisReport
import com.example.core.formatPrice
import com.example.ui.SignalPulseUiState
import com.example.ui.components.ChartScannerHeroCard
import com.example.ui.components.ChartVisionResultCard
import com.example.ui.components.PreTradeChecklistCard
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.ExnessAccent
import com.example.ui.theme.IqOptionAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.PocketOptionAccent
import com.example.ui.theme.QuotexAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private fun Broker.brandColor(): Color = when (this) {
    Broker.QUOTEX -> QuotexAccent
    Broker.IQ_OPTION -> IqOptionAccent
    Broker.POCKET_OPTION -> PocketOptionAccent
    Broker.EXNESS -> ExnessAccent
}

@Composable
fun AnalyzeConfigureScreen(
    state: SignalPulseUiState,
    onSelectBroker: (Broker) -> Unit,
    onShowToast: (String) -> Unit,
    onReturnWelcome: () -> Unit,
    onPickScreenshotUri: (Uri) -> Unit,
    onOpenCamera: () -> Unit,
    onClearScanImage: () -> Unit,
    onEditScanSymbol: (String) -> Unit,
    onEditScanPrice: (String) -> Unit,
    onEditScanTimeframe: (TimeframeOption) -> Unit,
    onRunVisionAnalysis: () -> Unit,
    onClearVisionReport: () -> Unit,
    onTrackVisionSignal: (VisionAnalysisReport) -> Unit,
    onToggleChecklist: (String) -> Unit,
    onResetChecklist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            // Clean Screenshot-First Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "চার্ট ভিশন স্টুডিও",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                    Text(
                        text = "স্ক্রিনশট OCR + Gemini Vision AI বিশ্লেষণ",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanAiBright,
                    )
                }
                IconButton(
                    onClick = onReturnWelcome,
                    modifier = Modifier.testTag("home_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = stringResource(R.string.cd_back_home),
                        tint = TextSecondary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Compact single-row Broker Selector
                item(key = "broker_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Broker.entries.forEach { broker ->
                            val selected = state.selectedBroker == broker
                            val accent = broker.brandColor()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.16f) else ObsidianSurface,
                                border = BorderStroke(
                                    width = if (selected) 1.4.dp else 1.dp,
                                    color = if (selected) accent else ObsidianOutline,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectBroker(broker) }
                                    .testTag("broker_${broker.name}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(if (selected) accent else TextMuted, CircleShape),
                                    )
                                    Text(
                                        text = broker.displayName,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) TextPrimary else TextSecondary,
                                        maxLines = 1,
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Primary Hero: Screenshot Upload & Live Camera Scanner (OCR + Gemini Vision)
                item(key = "chart_scanner_hero") {
                    ChartScannerHeroCard(
                        scan = state.chartScan,
                        onPickScreenshotUri = onPickScreenshotUri,
                        onOpenCamera = onOpenCamera,
                        onClearImage = onClearScanImage,
                        onEditSymbol = onEditScanSymbol,
                        onEditPrice = onEditScanPrice,
                        onEditTimeframe = onEditScanTimeframe,
                        onRunVisionAnalysis = onRunVisionAnalysis,
                        onPermissionDenied = onShowToast,
                    )
                }

                // Chart Vision Report (when analyzed)
                val visionReport = state.chartScan.visionReport
                if (visionReport != null) {
                    item(key = "chart_vision_result") {
                        ChartVisionResultCard(
                            report = visionReport,
                            previewBitmap = state.chartScan.previewBitmap,
                            isTracked = visionReport.id in state.chartScan.trackedVisionIds,
                            onTrackVision = { onTrackVisionSignal(visionReport) },
                            onClearResult = onClearVisionReport,
                        )
                    }

                    // Compact background 30-strategy cross-check pill when pair matched
                    val quant = visionReport.calibratedQuantReport
                    if (quant != null) {
                        item(key = "quant_cross_check") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ObsidianSurfaceHigh,
                                border = BorderStroke(1.dp, ObsidianOutline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Layers,
                                        contentDescription = null,
                                        tint = BullionGold,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "৩০ স্ট্র্যাটেজি ব্যাকগ্রাউন্ড ক্রস-চেক",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary,
                                        )
                                        Text(
                                            text = "BUY ${quant.buyCount} · SELL ${quant.sellCount} · HOLD ${quant.neutralCount} | " +
                                                "S: ${quant.technicals.supportLevel.formatPrice(visionReport.decimals)} · " +
                                                "R: ${quant.technicals.resistanceLevel.formatPrice(visionReport.decimals)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            color = BullionGold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Always-handy Anti-Emotional Pre-Trade Discipline Checklist
                item(key = "pre_trade_checklist") {
                    PreTradeChecklistCard(
                        items = state.checklist,
                        lossStreak = state.historyAnalytics.currentLossStreak,
                        onToggleItem = onToggleChecklist,
                        onResetChecklist = onResetChecklist,
                    )
                }

                // Quick 3-step visual onboarding when no screenshot is selected yet
                if (state.chartScan.previewBitmap == null) {
                    item(key = "quick_steps_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, ObsidianOutline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "কীভাবে কাজ করবে (মাত্র ৩ ধাপ)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                )
                                QuickStepRow(
                                    icon = Icons.Rounded.CameraAlt,
                                    tint = BullionGold,
                                    title = "১. চার্টের স্ক্রিনশট নিন বা ক্যামেরায় ধরুন",
                                    subtitle = "Quotex / OTC চার্ট ও ডানদিকের আসল প্রাইস পরিষ্কারভাবে যেন দেখা যায়।",
                                )
                                QuickStepRow(
                                    icon = Icons.Rounded.DocumentScanner,
                                    tint = CyanAiBright,
                                    title = "২. OCR অটো পেয়ার ও আসল প্রাইস পড়বে",
                                    subtitle = "দরকার হলে ১ সেকেন্ডে পেয়ার/প্রাইস/টাইমফ্রেম এডিট করে নিশ্চিত করুন।",
                                )
                                QuickStepRow(
                                    icon = Icons.Rounded.AutoAwesome,
                                    tint = EmeraldBright,
                                    title = "৩. AI সিগন্যাল ও চেকলিস্ট মিলিয়ে এন্ট্রি নিন",
                                    subtitle = "ক্যান্ডেল প্যাটার্ন, জোন ও রিস্ক সতর্কতা দেখে ট্র্যাক করুন (সময় শেষে অটো লাভ/লস)।",
                                )
                            }
                        }
                    }
                }

                // Subtle transparent footer
                item(key = "clean_disclaimer") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = TextMuted, modifier = Modifier.size(15.dp))
                        Text(
                            text = "কোনো ব্রাউজার স্ক্রিপ্ট, টোকেন বা পাসওয়ার্ড লাগে না — সব বিশ্লেষণ আপনার ছবি ও শিক্ষামূলক উদ্দেশ্যে।",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickStepRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = tint.copy(alpha = 0.14f),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(7.dp)
                    .size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
        }
    }
}
