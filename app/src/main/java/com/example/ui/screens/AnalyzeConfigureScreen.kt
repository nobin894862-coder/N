package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.Broker
import com.example.core.ChartCropMode
import com.example.core.MarketCategory
import com.example.core.SignalDirection
import com.example.core.TimeframeOption
import com.example.core.UserBias
import com.example.core.VisionAnalysisReport
import com.example.overlay.CandlePushState
import com.example.overlay.ChartRoiStore
import com.example.overlay.LiveScanSnapshot
import com.example.overlay.LiveTimeframeSlot
import com.example.overlay.MultiPairHeatmapStore
import com.example.overlay.ScreenScanOverlayService
import com.example.overlay.TimerUrgency
import com.example.ui.SignalPulseUiState
import com.example.ui.components.ChartAreaCalibrationBar
import com.example.ui.components.FloatingOverlayLauncherCard
import com.example.ui.components.MoneyManagementGuardCard
import com.example.ui.components.MultiPairHeatmapCard
import com.example.ui.components.SessionAndNewsGuardBanner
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

/**
 * Scanner-First Home Command Center:
 * Search bar, manual pair list, and screenshot/camera upload buttons have been
 * removed so the trader uses the full-display floating live scanner directly over
 * Quotex/OTC/Forex charts with 1H + 5M + 1M + 5S multi-timeframe fusion and Gemini AI.
 */
@Composable
fun AnalyzeConfigureScreen(
    state: SignalPulseUiState,
    onSelectBroker: (Broker) -> Unit = {},
    onSelectTimeframe: (TimeframeOption) -> Unit = {},
    onSelectUserBias: (UserBias) -> Unit = {},
    onSelectCategory: (MarketCategory?) -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onManualPriceChange: (String) -> Unit = {},
    onToggleMarket: (String) -> Unit = {},
    onRemoveMarket: (String) -> Unit = {},
    onKeepSingleMarket: (String) -> Unit = {},
    onStartAnalysis: () -> Unit = {},
    onShowToast: (String) -> Unit,
    onReturnWelcome: () -> Unit,
    onPickScreenshotUri: (Uri) -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onClearScanImage: () -> Unit = {},
    onEditScanSymbol: (String) -> Unit = {},
    onEditScanPrice: (String) -> Unit = {},
    onEditScanTimeframe: (TimeframeOption) -> Unit = {},
    onRunVisionAnalysis: () -> Unit = {},
    onClearVisionReport: () -> Unit = {},
    onTrackVisionSignal: (VisionAnalysisReport) -> Unit = {},
    onToggleChecklist: (String) -> Unit = {},
    onResetChecklist: () -> Unit = {},
    onOpenFullVisionResult: () -> Unit = {},
    onPickM5ScreenshotUri: (Uri) -> Unit = {},
    onClearM5Image: () -> Unit = {},
    onEditScanCropMode: (ChartCropMode) -> Unit = {},
    onEditScanPayout: (String) -> Unit = {},
    onSaveRiskProfile: (Double, Double, Int) -> Unit = { _, _, _ -> },
    onStartCooldown: () -> Unit = {},
    onClearCooldown: () -> Unit = {},
    onTrackLiveSnapshot: (LiveScanSnapshot) -> Unit = {},
    onResetChartRoi: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val liveSnap by ScreenScanOverlayService.liveSnapshot.collectAsStateWithLifecycle()
    val roiBounds by ChartRoiStore.bounds.collectAsStateWithLifecycle()
    val heatmapEntries by MultiPairHeatmapStore.entries.collectAsStateWithLifecycle()
    val historyByPair = remember(state.historyAnalytics.byPair) {
        state.historyAnalytics.byPair.associateBy { it.symbol.trim().uppercase() }
    }
    val hasCloudAi = remember(context) {
        try {
            com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0E1628), ObsidianBg, ObsidianBg),
                ),
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            // Minimal, High-Craft Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SignalPulse Live AI",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                    Row(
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
                            text = if (hasCloudAi) {
                                "লাইভ স্ক্যানার + 1H/5M/5S + Gemini AI"
                            } else {
                                "লাইভ স্ক্যানার + 1H/5M/5S + ৩০ স্ট্র্যাটেজি"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanAiBright,
                        )
                    }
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Live Session & News Guard
                item(key = "session_news_guard") {
                    SessionAndNewsGuardBanner(
                        session = state.currentSessionGuard,
                        twelveDataActive = state.twelveDataActive,
                    )
                }

                // Hero Floating Live Full-Display Scanner Launcher
                item(key = "floating_overlay_hero") {
                    FloatingOverlayLauncherCard(onToast = onShowToast)
                }

                // Draggable Chart Area Calibration Bar (Phones / Tablets / Foldables)
                item(key = "chart_roi_calibrator_bar") {
                    ChartAreaCalibrationBar(
                        bounds = roiBounds,
                        overlayRunning = liveSnap.isRunning,
                        onCalibrateClick = {
                            if (liveSnap.isRunning) {
                                ScreenScanOverlayService.requestRoiCalibration()
                                onShowToast("চার্ট এরিয়া ক্যালিব্রেশন চালু হয়েছে — ব্রোকার অ্যাপে গিয়ে ৪ কোণা টানুন।")
                            } else {
                                onShowToast("আগে উপরের 'লাইভ অটো-স্ক্যান' চালু করুন, তারপর ক্যালিব্রেট করুন।")
                            }
                        },
                        onResetClick = onResetChartRoi,
                    )
                }

                // Live Synced Multi-Timeframe Signal Dashboard
                item(key = "live_mtf_dashboard") {
                    LiveMultiTimeframeDashboardCard(
                        snap = liveSnap,
                        onTrackClick = { onTrackLiveSnapshot(liveSnap) },
                    )
                }

                // Real-Time Multi-Pair Heatmap Scanner
                item(key = "multi_pair_heatmap") {
                    MultiPairHeatmapCard(
                        entries = heatmapEntries,
                        historyByPair = historyByPair,
                        onClearHeatmap = {
                            MultiPairHeatmapStore.clear()
                            onShowToast("হিটম্যাপ তালিকা পরিষ্কার হয়েছে।")
                        },
                    )
                }

                // Simple 3-Step Full-Display Usage Guide
                item(key = "scanner_how_it_works") {
                    ScannerHowItWorksCard()
                }

                // Money Management, Payout Block & Loss-Streak Guard
                item(key = "money_management_guard") {
                    MoneyManagementGuardCard(
                        guard = state.currentMoneyGuard,
                        lossStreak = state.historyAnalytics.currentLossStreak,
                        onSaveRiskProfile = onSaveRiskProfile,
                        onStartCooldown = onStartCooldown,
                        onClearCooldown = onClearCooldown,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveMultiTimeframeDashboardCard(
    snap: LiveScanSnapshot,
    onTrackClick: () -> Unit,
) {
    val accent = when (snap.direction) {
        SignalDirection.CALL_BUY -> EmeraldBright
        SignalDirection.PUT_SELL -> CrimsonBright
        SignalDirection.WAIT_HOLD -> BullionGold
    }
    val dirIcon = when (snap.direction) {
        SignalDirection.CALL_BUY -> Icons.Rounded.TrendingUp
        SignalDirection.PUT_SELL -> Icons.Rounded.TrendingDown
        SignalDirection.WAIT_HOLD -> Icons.Rounded.TrendingFlat
    }
    val now = System.currentTimeMillis()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            width = if (snap.isRunning) 1.6.dp else 1.dp,
            color = if (snap.isRunning) accent.copy(alpha = 0.72f) else ObsidianOutline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_mtf_dashboard_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(if (snap.isRunning) EmeraldBright else TextMuted, CircleShape),
                    )
                Text(
                    text = if (snap.isRunning) snap.pairSymbol.ifBlank { "লাইভ চার্ট" } else "লাইভ ব্রেন v6.0 ড্যাশবোর্ড",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                )
                if (snap.payoutPct != null) {
                    Text(
                        text = "${snap.payoutPct}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                        color = if (snap.payoutPct >= 80) EmeraldBright else CrimsonBright,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(
                    onClick = { ScreenScanOverlayService.setZonesOverlayVisible(!snap.zonesOverlayVisible) },
                    modifier = Modifier.testTag("toggle_chart_lines_button"),
                ) {
                    Icon(
                        imageVector = if (snap.zonesOverlayVisible) Icons.Rounded.ShowChart else Icons.Rounded.LayersClear,
                        contentDescription = if (snap.zonesOverlayVisible) "চার্ট জোন লাইন চালু" else "চার্ট জোন লাইন বন্ধ",
                        tint = if (snap.zonesOverlayVisible) CyanAiBright else TextMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = { ScreenScanOverlayService.setAlertsEnabled(!snap.alertsEnabled) },
                    modifier = Modifier.testTag("toggle_live_alerts_button"),
                ) {
                    Icon(
                        imageVector = if (snap.alertsEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        contentDescription = if (snap.alertsEnabled) "অ্যালার্ট চালু" else "অ্যালার্ট বন্ধ",
                        tint = if (snap.alertsEnabled) BullionGold else TextMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CyanAiBright.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = snap.engineBadgeBn,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = CyanAiBright,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            }

            // Hero Next 1-Minute Verdict + Win Rate + Entry Price
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.18f),
                    ) {
                        Icon(
                            imageVector = dirIcon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.padding(8.dp).size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snap.next1mLabelBn,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when (snap.direction) {
                                SignalDirection.CALL_BUY -> "BUY Entry প্রাইস: ${snap.entryPriceText.ifBlank { "অপেক্ষা করুন" }}"
                                SignalDirection.PUT_SELL -> "SELL Entry প্রাইস: ${snap.entryPriceText.ifBlank { "অপেক্ষা করুন" }}"
                                SignalDirection.WAIT_HOLD -> "বর্তমান প্রাইস: ${snap.entryPriceText.ifBlank { "স্ক্যান হয়নি" }}"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = BullionGold,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (snap.winRatePct > 0) "${snap.winRatePct}%" else "—%",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = accent,
                        )
                        Text(
                            text = "উইন রেট",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextSecondary,
                        )
                    }
                }
            }

            // 1H / 5M / 1M / 5S Multi-Timeframe Memory Matrix
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LiveTimeframeSlot.entries.forEach { slot ->
                    val entry = snap.slots[slot]?.takeIf { it.isFresh(now) }
                    val c = when {
                        entry == null -> TextMuted
                        entry.direction == SignalDirection.CALL_BUY -> EmeraldBright
                        entry.direction == SignalDirection.PUT_SELL -> CrimsonBright
                        else -> AmberHold
                    }
                    val arrow = when (entry?.direction) {
                        SignalDirection.CALL_BUY -> "▲ UP"
                        SignalDirection.PUT_SELL -> "▼ DN"
                        SignalDirection.WAIT_HOLD -> "● WAIT"
                        null -> "অপেক্ষা"
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianSurfaceHigh,
                        border = BorderStroke(
                            width = if (snap.isRunning && snap.activeSlot == slot) 1.5.dp else 1.dp,
                            color = if (snap.isRunning && snap.activeSlot == slot) CyanAiBright else c.copy(alpha = 0.45f),
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = slot.code,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = TextPrimary,
                            )
                            Text(
                                text = arrow,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = c,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Sniper Timer Pill (when OCR detects broker countdown)
            if (snap.timerLabelBn.isNotBlank()) {
                val tColor = when (snap.timerUrgency) {
                    TimerUrgency.ENTER_NOW -> EmeraldBright
                    TimerUrgency.PREPARE -> BullionGold
                    TimerUrgency.LATE_ENTRY -> CrimsonBright
                    else -> CyanAiBright
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, tColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "⏱ স্নাইপার টাইমার: ${snap.timerLabelBn}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = tColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                    )
                }
            }

            // Anti-Martingale / Loss-Streak Discipline Guard Alert
            if (snap.disciplineAlertBn.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CrimsonBright.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CrimsonBright.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "🛑 ${snap.disciplineAlertBn}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = CrimsonBright,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }

            // Market Condition, SMC Structure, Forming Push, Key Zones, 1M Pro Strategies & Devil's Advocate
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (snap.smcStructureCode.isNotBlank() || snap.confidenceBreakdownBn.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyanAiBright.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val headerParts = buildList {
                                if (snap.smcStructureCode.isNotBlank()) add("SMC: ${snap.smcStructureCode}")
                                if (snap.confidenceBreakdownBn.isNotBlank()) add(snap.confidenceBreakdownBn)
                            }.joinToString("  ·  ")
                            Text(
                                text = headerParts,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = CyanAiBright,
                            )
                            if (snap.smcStructureDetailBn.isNotBlank()) {
                                Text(
                                    text = snap.smcStructureDetailBn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                if (snap.pushLabelBn.isNotBlank()) {
                    val pushAccent = when (snap.pushState) {
                        CandlePushState.BUYER_PUSH_UP -> EmeraldBright
                        CandlePushState.SELLER_PUSH_DOWN -> CrimsonBright
                        CandlePushState.EXHAUSTION_TRAP -> AmberHold
                        CandlePushState.NEUTRAL_FLOW -> TextSecondary
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianSurfaceHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text(
                                text = "লাইভ ক্যান্ডেল পুশ: ${snap.pushLabelBn}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = pushAccent,
                            )
                            if (snap.pushDetailBn.isNotBlank()) {
                                Text(
                                    text = snap.pushDetailBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                if (snap.keyLevelsBn.isNotBlank() || snap.buyerZoneNoteBn.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianSurfaceHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Key Level ও জোন: ${snap.keyLevelsBn}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = BullionGold,
                            )
                            if (snap.buyerZoneNoteBn.isNotBlank()) {
                                Text(text = "🟢 ${snap.buyerZoneNoteBn}", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                            }
                            if (snap.sellerZoneNoteBn.isNotBlank()) {
                                Text(text = "🔴 ${snap.sellerZoneNoteBn}", style = MaterialTheme.typography.labelSmall, color = CrimsonBright)
                            }
                            if (snap.roundNumberNoteBn.isNotBlank()) {
                                Text(text = "◎ ${snap.roundNumberNoteBn}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }

                if (snap.proStrategiesBn.isNotBlank()) {
                    Text(
                        text = "⚡ ${snap.proStrategiesBn}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = EmeraldBright,
                    )
                }

                if (snap.devilsAdvocateBn.isNotBlank()) {
                    val dColor = if (snap.devilsVetoed) CrimsonBright else AmberHold
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = dColor.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, dColor.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "কেন লস হতে পারে? — ${snap.devilsAdvocateBn}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = dColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }

                if (snap.pairCoachNoteBn.isNotBlank()) {
                    Text(
                        text = snap.pairCoachNoteBn,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (snap.pairCoachRisky) CrimsonBright else CyanAiBright,
                    )
                }

                Text(
                    text = "কন্ডিশন: ${snap.marketConditionBn}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = CyanAiBright,
                )
                Text(
                    text = snap.marketIntentBn,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                if (snap.reasonBn.isNotBlank()) {
                    Text(
                        text = snap.reasonBn,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
            }

            if (snap.isRunning && snap.winRatePct > 0) {
                Button(
                    onClick = onTrackClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BullionGold,
                        contentColor = OnBullionGold,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("track_live_signal_button"),
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "এই সিগন্যাল হিস্ট্রিতে ট্র্যাক করুন",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
private fun ScannerHowItWorksCard() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "হাই-এক্যুরেসি লাইভ স্ক্যানিং গাইড",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
            )
            GuideStepRow(
                icon = Icons.Rounded.Radar,
                color = BullionGold,
                title = "১. উপরে '● লাইভ অটো-স্ক্যান' চালু করুন",
                desc = "স্ক্রিনে একটি ভাসমান UP/DOWN লোগো চালু হবে। তারপর আপনার ব্রোকার অ্যাপ (Quotex/OTC) খুলুন।",
            )
            GuideStepRow(
                icon = Icons.Rounded.Layers,
                color = CyanAiBright,
                title = "২. একে একে 1H, 5M ও 5S চার্ট দেখান",
                desc = "অ্যাপ প্রতিটি টাইমফ্রেমের স্ট্রাকচার মনে রাখবে এবং কোন প্রাইস থেকে এন্ট্রি নিতে হবে ও মার্কেট কী চাচ্ছে তা হিসাব করবে।",
            )
            GuideStepRow(
                icon = Icons.Rounded.TouchApp,
                color = EmeraldBright,
                title = "৩. ভাসমান UP/DOWN লোগোতে ট্যাপ করুন",
                desc = "লোগোতেই UP/DOWN সিগন্যাল ও % ভাসবে। ট্যাপ করলে নেক্সট ১ মিনিট এক্যুরেসি, Entry প্রাইস ও Gemini AI রিপোর্ট খুলে যাবে।",
            )
        }
    }
}

@Composable
private fun GuideStepRow(
    icon: ImageVector,
    color: Color,
    title: String,
    desc: String,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = color.copy(alpha = 0.14f),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.padding(7.dp).size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}
