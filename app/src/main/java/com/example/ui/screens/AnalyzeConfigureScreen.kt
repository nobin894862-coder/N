package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Broker
import com.example.core.ChartCropMode
import com.example.core.MarketCategory
import com.example.core.MarketPair
import com.example.core.TimeframeOption
import com.example.core.UserBias
import com.example.core.VisionAnalysisReport
import com.example.core.formatPrice
import com.example.ui.SignalPulseUiState
import com.example.ui.components.ChartScannerHeroCard
import com.example.ui.components.ChartVisionResultCard
import com.example.ui.components.FloatingOverlayLauncherCard
import com.example.ui.components.MoneyManagementGuardCard
import com.example.ui.components.PreTradeChecklistCard
import com.example.ui.components.SessionAndNewsGuardBanner
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.ExnessAccent
import com.example.ui.theme.IqOptionAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnBullionGold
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
    onSelectTimeframe: (TimeframeOption) -> Unit,
    onSelectUserBias: (UserBias) -> Unit,
    onSelectCategory: (MarketCategory?) -> Unit,
    onQueryChange: (String) -> Unit,
    onManualPriceChange: (String) -> Unit,
    onToggleMarket: (String) -> Unit,
    onRemoveMarket: (String) -> Unit,
    onKeepSingleMarket: (String) -> Unit,
    onStartAnalysis: () -> Unit,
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
    onOpenFullVisionResult: () -> Unit = {},
    onPickM5ScreenshotUri: (Uri) -> Unit = {},
    onClearM5Image: () -> Unit = {},
    onEditScanCropMode: (ChartCropMode) -> Unit = {},
    onEditScanPayout: (String) -> Unit = {},
    onSaveRiskProfile: (Double, Double, Int) -> Unit = { _, _, _ -> },
    onStartCooldown: () -> Unit = {},
    onClearCooldown: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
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
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            // Clean Header (NO legacy Firefox bridge icon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.analyze_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                    Text(
                        text = "স্ক্রিনশট ভিশন + ৩০ স্ট্র্যাটেজি + Gemini AI",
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

            // Scrollable Pro Studio: Scanner + Full Searchable Market Wizard + Checklist
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 114.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live UTC/BDT Market Session, Macro News Guard & Feed Status
                item(key = "session_news_guard") {
                    SessionAndNewsGuardBanner(
                        session = state.currentSessionGuard,
                        twelveDataActive = state.twelveDataActive,
                    )
                }

                // Hero: Screenshot Upload (M1 + optional M5) & Live Camera Scanner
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
                        onPickM5ScreenshotUri = onPickM5ScreenshotUri,
                        onClearM5Image = onClearM5Image,
                        onEditCropMode = onEditScanCropMode,
                        onEditPayout = onEditScanPayout,
                    )
                }

                // One-Tap Floating Overlay Live Scanner (over Quotex/OTC charts)
                item(key = "floating_overlay_launcher") {
                    FloatingOverlayLauncherCard(onToast = onShowToast)
                }

                // Money Management, Payout Block & Loss-Streak Cooldown Guard
                item(key = "money_management_guard") {
                    MoneyManagementGuardCard(
                        guard = state.currentMoneyGuard,
                        lossStreak = state.historyAnalytics.currentLossStreak,
                        onSaveRiskProfile = onSaveRiskProfile,
                        onStartCooldown = onStartCooldown,
                        onClearCooldown = onClearCooldown,
                    )
                }

                // Chart Vision Result (when screenshot/camera analyzed)
                val visionReport = state.chartScan.visionReport
                if (visionReport != null) {
                    item(key = "chart_vision_result") {
                        ChartVisionResultCard(
                            report = visionReport,
                            previewBitmap = state.chartScan.previewBitmap,
                            isTracked = visionReport.id in state.chartScan.trackedVisionIds,
                            onTrackVision = { onTrackVisionSignal(visionReport) },
                            onClearResult = onClearVisionReport,
                            onOpenFullReport = onOpenFullVisionResult,
                        )
                    }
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

                // Divider between Screenshot Mode & Searchable Market Wizard
                item(key = "manual_mode_divider") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = ObsidianOutline)
                        Text(
                            text = "অথবা সার্চ করে নিজে মার্কেট সিলেক্ট করুন",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextSecondary,
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = ObsidianOutline)
                    }
                }

                // Step 1: Broker Selection (2x2 clean grid)
                item(key = "step_broker") {
                    SectionLabel(title = stringResource(R.string.analyze_step_broker))
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BrokerCard(
                                broker = Broker.QUOTEX,
                                selected = state.selectedBroker == Broker.QUOTEX,
                                onClick = { onSelectBroker(Broker.QUOTEX) },
                                modifier = Modifier.weight(1f),
                            )
                            BrokerCard(
                                broker = Broker.IQ_OPTION,
                                selected = state.selectedBroker == Broker.IQ_OPTION,
                                onClick = { onSelectBroker(Broker.IQ_OPTION) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BrokerCard(
                                broker = Broker.POCKET_OPTION,
                                selected = state.selectedBroker == Broker.POCKET_OPTION,
                                onClick = { onSelectBroker(Broker.POCKET_OPTION) },
                                modifier = Modifier.weight(1f),
                            )
                            BrokerCard(
                                broker = Broker.EXNESS,
                                selected = state.selectedBroker == Broker.EXNESS,
                                onClick = { onSelectBroker(Broker.EXNESS) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Step 2: Timeframe Selector
                item(key = "step_timeframe") {
                    SectionLabel(title = stringResource(R.string.analyze_step_time))
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TimeframeOption.entries.forEach { tf ->
                            val selected = state.selectedTimeframe == tf
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) BullionGold.copy(alpha = 0.18f) else ObsidianSurface,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) BullionGold else ObsidianOutline,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectTimeframe(tf) }
                                    .testTag("tf_${tf.code}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = tf.code,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (selected) BullionGold else TextPrimary,
                                    )
                                    Text(
                                        text = tf.labelBn,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (selected) BullionGold else TextMuted,
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional Trader's Own Bias Cross-Check
                item(key = "step_bias") {
                    Text(
                        text = "আপনার নিজস্ব সিগন্যাল ক্রস-চেক (ঐচ্ছিক)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UserBias.entries.forEach { bias ->
                            val selected = state.selectedUserBias == bias
                            val accent = when (bias) {
                                UserBias.UP_BUY -> EmeraldBright
                                UserBias.DOWN_SELL -> CrimsonBright
                                UserBias.NONE -> CyanAiBright
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectUserBias(bias) }
                                    .testTag("bias_${bias.name}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.18f) else ObsidianSurface,
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else ObsidianOutline),
                            ) {
                                Text(
                                    text = bias.labelShort,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (selected) accent else TextSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Step 3: Searchable Market Selection Header + Selected Chips + Categories
                item(key = "step_market_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SectionLabel(title = stringResource(R.string.analyze_step_market))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldSignal.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "${state.selectedMarketIds.size}/3 সিলেক্টেড",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = EmeraldBright,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Always-visible Selected Markets Chip Strip across all tabs
                    val selectedList = state.selectedMarkets
                    if (selectedList.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "সিলেক্টেড (${selectedList.size}/3) — নতুন ট্যাপে পুরনোটি বদলাবে",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                                if (selectedList.size > 1) {
                                    TextButton(
                                        onClick = { onKeepSingleMarket(selectedList.last().id) },
                                        modifier = Modifier.testTag("keep_last_market_button"),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "শুধু ${selectedList.last().symbol}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = BullionGold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                selectedList.forEach { m ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = BullionGold.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, BullionGold.copy(alpha = 0.75f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                if (selectedList.size > 1) onRemoveMarket(m.id)
                                                else onKeepSingleMarket(m.id)
                                            }
                                            .testTag("selected_chip_${m.id}"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = m.symbol,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = BullionGold,
                                                maxLines = 1,
                                            )
                                            if (selectedList.size > 1) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "${m.symbol} বাদ দিন",
                                                    tint = BullionGold,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    OutlinedTextField(
                        value = state.marketQuery,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.analyze_search_hint), fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                        },
                        trailingIcon = {
                            if (state.marketQuery.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_search),
                                        tint = TextSecondary,
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BullionGold,
                            unfocusedBorderColor = ObsidianOutline,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("market_search_input"),
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CategoryChip(
                            label = "সব মার্কেট",
                            selected = state.selectedCategory == null,
                            onClick = { onSelectCategory(null) },
                        )
                        MarketCategory.entries.forEach { cat ->
                            CategoryChip(
                                label = cat.labelBn,
                                selected = state.selectedCategory == cat,
                                onClick = { onSelectCategory(cat) },
                            )
                        }
                    }
                }

                // Market Cards (all 50 markets including 37 OTC pairs)
                if (state.filteredMarkets.isEmpty()) {
                    item(key = "empty_markets") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, ObsidianOutline),
                        ) {
                            Text(
                                text = "কোনো মার্কেট পাওয়া যায়নি। সার্চ টেক্সট বা ক্যাটাগরি পরিবর্তন করুন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(
                        items = state.filteredMarkets,
                        key = { it.id },
                    ) { market ->
                        MarketSelectRow(
                            market = market,
                            selected = market.id in state.selectedMarketIds,
                            onClick = { onToggleMarket(market.id) },
                        )
                    }
                }

                // Optional Manual Broker Price Calibration (targeted to single selected market or single OTC pair)
                val manualTarget = state.manualPriceTargetMarket
                val selectedOtcCount = state.selectedMarkets.count { it.isOtc }
                if (manualTarget != null) {
                    item(key = "manual_price_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, BullionGold.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${manualTarget.symbol} — ব্রোকারের বর্তমান প্রাইস (ঐচ্ছিক)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = BullionGold,
                                )
                                Text(
                                    text = "OTC চার্টের আসল প্রাইস (যেমন 128.610) দিলে Entry, SL, TP ও জোন হুবহু মিলবে।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                OutlinedTextField(
                                    value = state.manualBrokerPrice,
                                    onValueChange = onManualPriceChange,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    placeholder = { Text("যেমন: 128.610 (ফাঁকা রাখলে লাইভ ফিড নেবে)", fontSize = 12.sp) },
                                    trailingIcon = {
                                        if (state.manualBrokerPrice.isNotEmpty()) {
                                            IconButton(onClick = { onManualPriceChange("") }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "প্রাইস মুছুন",
                                                    tint = TextSecondary,
                                                )
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = BullionGold,
                                        unfocusedBorderColor = ObsidianOutline,
                                        focusedContainerColor = ObsidianBg,
                                        unfocusedContainerColor = ObsidianBg,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_broker_price_input"),
                                )
                            }
                        }
                    }
                } else if (selectedOtcCount > 1) {
                    item(key = "manual_price_multi_hint") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianSurfaceHigh,
                            border = BorderStroke(1.dp, ObsidianOutline),
                        ) {
                            Text(
                                text = "নির্দিষ্ট ব্রোকার OTC প্রাইস বসাতে উপরের চিপ থেকে ১টি OTC পেয়ার রাখুন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                            )
                        }
                    }
                }

                // Pre-Trade Anti-Emotional Discipline Checklist
                item(key = "pre_trade_checklist") {
                    PreTradeChecklistCard(
                        items = state.checklist,
                        lossStreak = state.historyAnalytics.currentLossStreak,
                        onToggleItem = onToggleChecklist,
                        onResetChecklist = onResetChecklist,
                    )
                }

                // Error feedback inline if previous attempt failed
                if (state.errorMessage != null) {
                    item(key = "inline_error") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }
        }

        // Sticky Bottom Start Analysis Bar
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            color = ObsidianSurface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, ObsidianOutline),
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${state.selectedBroker.displayName} · ${state.selectedTimeframe.code} · ${state.selectedMarkets.joinToString(", ") { it.symbol }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (hasCloudAi) "Gemini AI Ready" else "Vision + 30 Strat",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAiBright,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onStartAnalysis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_analysis_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BullionGold,
                        contentColor = OnBullionGold,
                    ),
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${stringResource(R.string.analyze_start_button)} (বিশ্লেষণ শুরু করুন)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = TextPrimary,
    )
}

@Composable
private fun BrokerCard(
    broker: Broker,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = broker.brandColor()
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("broker_${broker.name}"),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else ObsidianSurface,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) accent else ObsidianOutline),
    ) {
        Row(
            modifier = Modifier.padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(accent.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = broker.displayName.take(1),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = broker.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = broker.bengaliTag,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = if (selected) accent else TextMuted,
                    maxLines = 1,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = ObsidianSurface,
            labelColor = TextSecondary,
            selectedContainerColor = CyanAiBright.copy(alpha = 0.18f),
            selectedLabelColor = CyanAiBright,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = ObsidianOutline,
            selectedBorderColor = CyanAiBright,
        ),
    )
}

@Composable
private fun MarketSelectRow(
    market: MarketPair,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("market_${market.id}"),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) BullionGold.copy(alpha = 0.11f) else ObsidianSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) BullionGold else ObsidianOutline,
        ),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(id = market.bannerDrawable),
                contentDescription = market.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = market.symbol,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = TextPrimary,
                    )
                    if (market.isOtc) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = BullionGold.copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = "OTC",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = BullionGold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "${market.nameBn} · ${market.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) BullionGold else TextMuted,
                    modifier = Modifier.size(26.dp),
                )
                if (selected) {
                    Text(
                        text = "সিলেক্টেড",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = BullionGold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
