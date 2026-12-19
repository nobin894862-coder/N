package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.adapters.LOCAL_BRIDGE_PORT
import com.example.adapters.LocalBridgeSnapshot
import com.example.adapters.UserscriptTemplate
import com.example.core.Broker
import com.example.core.MarketCategory
import com.example.core.MarketPair
import com.example.core.TimeframeOption
import com.example.core.VisionAnalysisReport
import com.example.ui.SignalPulseUiState
import com.example.ui.components.ChartScannerHeroCard
import com.example.ui.components.ChartVisionResultCard
import com.example.ui.components.PreTradeChecklistCard
import com.example.ui.theme.BullionGold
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
    onSelectUserBias: (com.example.core.UserBias) -> Unit,
    onSelectCategory: (MarketCategory?) -> Unit,
    onQueryChange: (String) -> Unit,
    onManualPriceChange: (String) -> Unit,
    onToggleMarket: (String) -> Unit,
    onRemoveMarket: (String) -> Unit,
    onKeepSingleMarket: (String) -> Unit,
    onStartAnalysis: () -> Unit,
    onTestBridge: (String, String) -> Unit,
    onClearBridgeTest: () -> Unit,
    onSaveBridge: (String, String) -> Unit,
    onToggleLocalBridge: (Boolean) -> Unit,
    onAutoSelectFromBridge: () -> Unit,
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
    var showBridgeDialog by remember { mutableStateOf(false) }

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
            // Top Header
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
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = "৩০টি স্ট্র্যাটেজি + Gemini AI ভেরিফিকেশন",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanAiBright,
                    )
                }
                Row {
                    IconButton(
                        onClick = { showBridgeDialog = true },
                        modifier = Modifier.testTag("bridge_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsEthernet,
                            contentDescription = stringResource(R.string.cd_bridge_settings),
                            tint = if (state.localBridge.running || state.bridgeUrl.isNotBlank()) EmeraldBright else TextSecondary,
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
            }

            // Scrollable configuration wizard
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Primary Pro Entry: Smart Screenshot & Camera Chart Scanner (OCR + Gemini Vision)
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

                // Chart Vision Report & Anti-Emotional Pre-Trade Checklist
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
                    item(key = "vision_pre_trade_checklist") {
                        PreTradeChecklistCard(
                            items = state.checklist,
                            lossStreak = state.historyAnalytics.currentLossStreak,
                            onToggleItem = onToggleChecklist,
                            onResetChecklist = onResetChecklist,
                        )
                    }
                }

                // Live In-Phone Bridge Status Banner
                if (state.localBridge.running || state.localBridge.lastError != null) {
                    item {
                        LocalBridgeStatusBanner(
                            snapshot = state.localBridge,
                            onAutoSelect = onAutoSelectFromBridge,
                            onOpenSettings = { showBridgeDialog = true },
                        )
                    }
                }

                // Step 1: Broker Name
                item {
                    SectionLabel(title = stringResource(R.string.analyze_step_broker))
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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

                    // Broker access transparency note
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianSurfaceHigh,
                        border = BorderStroke(1.dp, ObsidianOutline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = BullionGold,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = state.selectedBroker.styleNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }

                // Step 2: Timeframe Selection
                item {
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
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectTimeframe(tf) },
                                label = {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = tf.code,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                        Text(
                                            text = tf.labelBn,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianSurface,
                                    labelColor = TextSecondary,
                                    selectedContainerColor = BullionGold.copy(alpha = 0.22f),
                                    selectedLabelColor = BullionGold,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = ObsidianOutline,
                                    selectedBorderColor = BullionGold,
                                ),
                                modifier = Modifier.testTag("tf_${tf.code}"),
                            )
                        }
                    }
                }

                // Step 2.5: Trader's Own Signal Cross-Check (My Bias)
                item {
                    SectionLabel(title = "৩. আপনার নিজের সিগন্যাল যাচাই (ঐচ্ছিক)")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "আপনি নিজে চার্ট দেখে UP বা DOWN সিগন্যাল পেলে সেটি সিলেক্ট করুন — অ্যাপ ৩০ স্ট্র্যাটেজি ও ৪-এজেন্ট দিয়ে মিলিয়ে দেখবে!",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.example.core.UserBias.entries.forEach { bias ->
                            val selected = state.selectedUserBias == bias
                            val accent = when (bias) {
                                com.example.core.UserBias.UP_BUY -> EmeraldBright
                                com.example.core.UserBias.DOWN_SELL -> com.example.ui.theme.CrimsonBright
                                com.example.core.UserBias.NONE -> CyanAiBright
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
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                                    color = if (selected) accent else TextSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Step 4: Market Selection
                item {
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

                    // Selected markets bar (always visible across all category tabs!)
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

                    Spacer(Modifier.height(4.dp))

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

                    // Category filter pills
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

                // Market Cards (keyed LazyColumn items for smooth 37+ OTC scrolling & reliable taps)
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

                // Optional exact broker OTC price calibration field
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
                                    text = "OTC মার্কেটের প্রাইস ব্রোকারের নিজস্ব, তাই Yahoo/Binance থেকে আলাদা হয়। চার্টের আসল প্রাইস (যেমন 128.610 বা 159.746) দিলে Entry, SL, TP ও জোন হুবহু মিলবে।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                OutlinedTextField(
                                    value = state.manualBrokerPrice,
                                    onValueChange = onManualPriceChange,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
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

                // Error feedback inline if previous attempt failed
                if (state.errorMessage != null) {
                    item {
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
                        Text("Gemini Active", style = MaterialTheme.typography.labelSmall, color = CyanAiBright)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onStartAnalysis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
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
                    )
                }
            }
        }
    }

    if (showBridgeDialog) {
        QuotexBridgeDialog(
            initialUrl = state.bridgeUrl,
            initialToken = state.bridgeToken,
            localBridgeEnabled = state.localBridgeEnabled,
            localBridge = state.localBridge,
            isTesting = state.isTestingBridge,
            testResult = state.bridgeTestResult,
            onToggleLocalBridge = onToggleLocalBridge,
            onShowToast = onShowToast,
            onTest = onTestBridge,
            onDismiss = {
                onClearBridgeTest()
                showBridgeDialog = false
            },
            onSave = { u, t ->
                onSaveBridge(u, t)
                showBridgeDialog = false
            },
        )
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("broker_${broker.name}"),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else ObsidianSurface,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) accent else ObsidianOutline),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(accent.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = broker.displayName.take(1),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
            }
            Spacer(Modifier.width(10.dp))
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
        label = { Text(label, fontSize = 12.sp) },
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

@Composable
private fun LocalBridgeStatusBanner(
    snapshot: LocalBridgeSnapshot,
    onAutoSelect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val hasError = !snapshot.lastError.isNullOrBlank()
    val hasLiveTick = snapshot.running && snapshot.activePrice > 0.0
    val accent = when {
        hasError -> com.example.ui.theme.CrimsonBright
        hasLiveTick -> EmeraldBright
        else -> CyanAiBright
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenSettings)
            .testTag("local_bridge_banner"),
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(accent, CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            hasError -> "ইন-ফোন ব্রিজ ত্রুটি"
                            hasLiveTick -> "লাইভ ব্রিজ ● ${snapshot.activeSymbol}"
                            else -> "ইন-ফোন ব্রিজ চালু (127.0.0.1:${snapshot.port})"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasLiveTick) {
                    val formatted = if (snapshot.activePrice >= 100.0) {
                        "%.2f".format(snapshot.activePrice)
                    } else {
                        "%.5f".format(snapshot.activePrice)
                    }
                    Text(
                        text = formatted,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = TextPrimary,
                    )
                }
            }

            when {
                hasError -> {
                    Text(
                        text = snapshot.lastError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                hasLiveTick -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${snapshot.totalTicks} টিক · 1m:${snapshot.candles1mCount} · 5m:${snapshot.candles5mCount}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = TextSecondary,
                        )
                        Button(
                            onClick = onAutoSelect,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSignal,
                                contentColor = Color(0xFF052E22),
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("auto_select_bridge_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "এই চার্ট সিলেক্ট",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = "Firefox Nightly থেকে সিগন্যাল অপেক্ষমাণ — স্ক্রিপ্ট কপি বা নিয়ম দেখতে ট্যাপ করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuotexBridgeDialog(
    initialUrl: String,
    initialToken: String,
    localBridgeEnabled: Boolean,
    localBridge: LocalBridgeSnapshot,
    isTesting: Boolean,
    testResult: String?,
    onToggleLocalBridge: (Boolean) -> Unit,
    onShowToast: (String) -> Unit,
    onTest: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }
    var copyStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showRawScript by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val effectiveToken = token.ifBlank { initialToken }
    val generatedScript = remember(effectiveToken) { UserscriptTemplate.generate(effectiveToken) }
    val installUrl = remember(effectiveToken) {
        val encoded = java.net.URLEncoder.encode(effectiveToken, "UTF-8")
        "http://127.0.0.1:$LOCAL_BRIDGE_PORT/signalpulse.user.js?token=$encoded"
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/javascript"),
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(generatedScript.toByteArray(Charsets.UTF_8))
                }
                val msg = "signalpulse.user.js সেভ হয়েছে ✓ — Violentmonkey/Tampermonkey থেকে Import করুন।"
                copyStatus = true to msg
                onShowToast(msg)
            } catch (e: Exception) {
                copyStatus = false to "ফাইল সেভ হয়নি: ${e.localizedMessage ?: "Permission error"}"
            }
        }
    }

    fun copyTextVerified(label: String, text: String, successLabel: String) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (cm == null) {
                copyStatus = false to "ক্লিপবোর্ড পাওয়া যায়নি — নিচের 'শেয়ার' বা '.user.js সেভ' ব্যবহার করুন।"
                return
            }
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            val stored = cm.primaryClip?.getItemAt(0)?.text?.toString()
            if (!stored.isNullOrEmpty()) {
                val msg = "$successLabel (${stored.length} অক্ষর)"
                copyStatus = true to msg
                onShowToast(msg)
            } else {
                copyStatus = false to "ক্লিপবোর্ডে লেখা যায়নি — 'শেয়ার' বা 'কোড দেখুন' দিয়ে ম্যানুয়ালি কপি করুন।"
            }
        } catch (e: Exception) {
            copyStatus = false to "কপি ব্যর্থ: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = "Quotex Bridge ও মোবাইল অটো-সিঙ্ক",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Section 1: In-Phone Local Bridge (PC-free Firefox Nightly flow)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurfaceHigh,
                    border = BorderStroke(
                        1.dp,
                        if (localBridge.running) EmeraldBright.copy(alpha = 0.5f) else ObsidianOutline,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Smartphone,
                                    contentDescription = null,
                                    tint = if (localBridge.running) EmeraldBright else BullionGold,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "ইন-ফোন ব্রিজ (PC ছাড়াই!)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "127.0.0.1:$LOCAL_BRIDGE_PORT (শুধু এই ফোনে)",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
                                        color = if (localBridge.running) EmeraldBright else TextMuted,
                                    )
                                }
                            }
                            Switch(
                                checked = localBridgeEnabled,
                                onCheckedChange = onToggleLocalBridge,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF052E22),
                                    checkedTrackColor = EmeraldBright,
                                ),
                                modifier = Modifier.testTag("local_bridge_switch"),
                            )
                        }

                        // Auto-generated Token display + quick copy
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, ObsidianOutline),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ব্রিজ টোকেন",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                    Text(
                                        text = effectiveToken,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = CyanAiBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { copyTextVerified("SignalPulse Token", effectiveToken, "টোকেন কপি হয়েছে ✓") },
                                    modifier = Modifier.testTag("copy_token_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "টোকেন কপি করুন",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                copyTextVerified(
                                    label = "SignalPulse Userscript",
                                    text = generatedScript,
                                    successLabel = "স্ক্রিপ্ট কপি নিশ্চিত হয়েছে ✓",
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("copy_userscript_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSignal,
                                contentColor = Color(0xFF052E22),
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "স্ক্রিপ্ট কপি করুন",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        // Backup methods when clipboard paste fails
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { saveFileLauncher.launch("signalpulse.user.js") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_userscript_file_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BullionGold.copy(alpha = 0.6f)),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = BullionGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(".user.js সেভ", color = BullionGold, fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "SignalPulse AI Auto Bridge")
                                        putExtra(Intent.EXTRA_TEXT, generatedScript)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "স্ক্রিপ্ট শেয়ার বা নোটসে পাঠান"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_userscript_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.6f)),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("শেয়ার করুন", color = CyanAiBright, fontSize = 12.sp, maxLines = 1)
                            }
                        }

                        // Auto-install URL & raw selectable code toggles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    copyTextVerified(
                                        label = "SignalPulse Install Link",
                                        text = installUrl,
                                        successLabel = "ইনস্টল লিংক কপি হয়েছে ✓ — Firefox Nightly-তে পেস্ট করুন",
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("copy_install_url_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianOutline),
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("লিংক কপি", color = TextSecondary, fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showRawScript = !showRawScript },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("toggle_raw_script_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianOutline),
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (showRawScript) "কোড লুকান" else "কোড দেখুন",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Inline confirmation status visible directly inside the dialog
                        copyStatus?.let { (ok, msg) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (ok) EmeraldSignal.copy(alpha = 0.16f) else com.example.ui.theme.CrimsonBright.copy(alpha = 0.16f),
                                border = BorderStroke(
                                    1.dp,
                                    if (ok) EmeraldBright.copy(alpha = 0.55f) else com.example.ui.theme.CrimsonBright.copy(alpha = 0.55f),
                                ),
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (ok) EmeraldBright else com.example.ui.theme.CrimsonBright,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        }

                        // Expandable selectable raw script for manual Select All -> Copy
                        AnimatedVisibility(visible = showRawScript) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ObsidianBg,
                                border = BorderStroke(1.dp, ObsidianOutline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = generatedScript,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            lineHeight = 14.sp,
                                        ),
                                        color = TextSecondary,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            text = "১. কপি-পেস্ট না হলে '.user.js সেভ' দিয়ে Violentmonkey থেকে Import করুন, অথবা ব্রিজ ON রেখে 'লিংক কপি' করে Firefox Nightly-এর অ্যাড্রেস বারে খুলে Install চাপুন।\n" +
                                "২. চার্ট খুলে ডানদিকের ভাসমান 'Pulse: সেট' বাটনে ট্যাপ করে প্রাইসে ১ বার ট্যাপ করুন।\n" +
                                "নিরাপত্তা: স্ক্রিপ্টটি শুধু আপনার ট্যাপ করা স্ক্রিনের প্রাইস পড়ে; পাসওয়ার্ড বা কুকি নেয় না।",
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = TextSecondary,
                        )
                    }
                }

                HorizontalDivider(color = ObsidianOutline)

                // Section 2: Optional External Bridge URL (PC / Server)
                Text(
                    text = "এক্সটার্নাল Bridge URL (ঐচ্ছিক — PC/সার্ভার)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                )
                Text(
                    text = "এক্সটার্নাল ব্রিজ না থাকলে অ্যাপ একসাথে Coinbase, Binance, Yahoo Finance, Gold-API ও Frankfurter থেকে লাইভ প্রাইস নেয়।",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Bridge URL (JSON: {\"price\": ...})") },
                    placeholder = { Text("https://your-bridge.example/tick") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Auth Token (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { onTest(url, token) },
                    enabled = !isTesting && url.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("test_bridge_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = if (isTesting) "টেস্ট চলছে…" else "ব্রিজ কানেকশন টেস্ট করুন",
                        color = CyanAiBright,
                    )
                }
                if (!testResult.isNullOrBlank()) {
                    Text(
                        text = testResult,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testResult.contains("সফল")) EmeraldBright else com.example.ui.theme.CrimsonBright,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(url, token) },
                colors = ButtonDefaults.buttonColors(containerColor = BullionGold, contentColor = OnBullionGold),
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন", color = TextSecondary) }
        },
    )
}
