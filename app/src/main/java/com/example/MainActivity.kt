package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.AnalyzeStage
import com.example.ui.SignalPulseViewModel
import com.example.ui.screens.AnalysisResultScreen
import com.example.ui.screens.AnalyzeConfigureScreen
import com.example.ui.screens.AnalyzeRunningScreen
import com.example.ui.screens.ChartCameraScannerScreen
import com.example.ui.screens.ChartVisionResultScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.HistoryTrackerScreen
import com.example.ui.screens.StrategiesLibraryScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.BullionGold
import com.example.ui.theme.BullionGoldContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SignalPulseTheme
import com.example.ui.theme.TextSecondary

private enum class SignalTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    ANALYZE(R.string.nav_analyze, Icons.Rounded.AutoGraph, Icons.Outlined.AutoGraph, "tab_analyze"),
    STRATEGIES(R.string.nav_strategies, Icons.Rounded.Layers, Icons.Outlined.Layers, "tab_strategies"),
    HISTORY(R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "tab_history"),
    GUIDE(R.string.nav_guide, Icons.Rounded.MenuBook, Icons.Outlined.MenuBook, "tab_guide"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or Firebase ops
        configureAppCheck(this, intent)

        // STEP 2: Full edge-to-edge obsidian chrome
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianBg.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianSurface.toArgb()),
        )

        setContent {
            SignalPulseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SignalPulseApp()
                }
            }
        }
    }
}

@Composable
private fun SignalPulseApp(
    viewModel: SignalPulseViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(SignalTab.ANALYZE) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    if (state.showWelcome) {
        WelcomeScreen(
            onStartClick = viewModel::enterAppFromWelcome,
        )
        return
    }

    if (state.chartScan.showCameraScanner) {
        ChartCameraScannerScreen(
            onCaptured = viewModel::onCameraBitmapCaptured,
            onClose = viewModel::closeCameraScanner,
            onError = { msg ->
                viewModel.closeCameraScanner()
                viewModel.showToast(msg)
            },
        )
        return
    }

    val visionReport = state.chartScan.visionReport
    if (state.chartScan.showFullVisionResult && visionReport != null) {
        ChartVisionResultScreen(
            report = visionReport,
            previewBitmap = state.chartScan.previewBitmap,
            isTracked = visionReport.id in state.chartScan.trackedVisionIds,
            checklist = state.checklist,
            lossStreak = state.historyAnalytics.currentLossStreak,
            onTrackVision = { viewModel.trackVisionSignal(visionReport) },
            onOpenHistory = {
                viewModel.closeFullVisionResult()
                currentTab = SignalTab.HISTORY
            },
            onAnalyzeAnother = {
                viewModel.clearScanImage()
            },
            onBack = viewModel::closeFullVisionResult,
            onToggleChecklist = viewModel::toggleChecklistItem,
            onResetChecklist = viewModel::resetChecklist,
        )
        return
    }

    BackHandler(
        enabled = currentTab != SignalTab.ANALYZE || state.analyzeStage == AnalyzeStage.RESULTS,
    ) {
        when {
            currentTab != SignalTab.ANALYZE -> currentTab = SignalTab.ANALYZE
            state.analyzeStage == AnalyzeStage.RESULTS -> viewModel.resetToConfigure()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp,
                    ) {
                        SignalTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = BullionGold,
                                    selectedTextColor = BullionGold,
                                    indicatorColor = BullionGoldContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ObsidianSurface) {
                        SignalTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                when (currentTab) {
                    SignalTab.ANALYZE -> {
                        Crossfade(
                            targetState = state.analyzeStage,
                            label = "analyze_stage",
                            modifier = Modifier.weight(1f),
                        ) { stage ->
                            when (stage) {
                                AnalyzeStage.CONFIGURE, AnalyzeStage.ERROR -> AnalyzeConfigureScreen(
                                    state = state,
                                    onSelectBroker = viewModel::selectBroker,
                                    onSelectTimeframe = viewModel::selectTimeframe,
                                    onSelectUserBias = viewModel::selectUserBias,
                                    onSelectCategory = viewModel::selectCategory,
                                    onQueryChange = viewModel::updateMarketQuery,
                                    onManualPriceChange = viewModel::updateManualBrokerPrice,
                                    onToggleMarket = viewModel::toggleMarketSelection,
                                    onRemoveMarket = viewModel::removeMarketSelection,
                                    onKeepSingleMarket = viewModel::keepSingleMarket,
                                    onStartAnalysis = viewModel::startAnalysis,
                                    onShowToast = viewModel::showToast,
                                    onReturnWelcome = viewModel::returnToWelcome,
                                    onPickScreenshotUri = viewModel::onScreenshotSelected,
                                    onOpenCamera = viewModel::openCameraScanner,
                                    onClearScanImage = viewModel::clearScanImage,
                                    onEditScanSymbol = viewModel::updateScanSymbol,
                                    onEditScanPrice = viewModel::updateScanPrice,
                                    onEditScanTimeframe = viewModel::updateScanTimeframe,
                                    onRunVisionAnalysis = viewModel::runChartVisionAnalysis,
                                    onClearVisionReport = viewModel::clearVisionReport,
                                    onTrackVisionSignal = viewModel::trackVisionSignal,
                                    onToggleChecklist = viewModel::toggleChecklistItem,
                                    onResetChecklist = viewModel::resetChecklist,
                                    onOpenFullVisionResult = viewModel::openFullVisionResult,
                                    onPickM5ScreenshotUri = viewModel::onSecondaryM5ScreenshotSelected,
                                    onClearM5Image = viewModel::clearSecondaryM5Image,
                                    onEditScanCropMode = viewModel::updateScanCropMode,
                                    onEditScanPayout = viewModel::updateScanPayout,
                                    onSaveRiskProfile = viewModel::saveRiskProfile,
                                    onStartCooldown = { viewModel.startCooldown(15) },
                                    onClearCooldown = viewModel::clearCooldown,
                                    onTrackLiveSnapshot = viewModel::trackLiveSnapshot,
                                    onResetChartRoi = viewModel::resetChartRoi,
                                )
                                AnalyzeStage.RUNNING -> AnalyzeRunningScreen(state = state)
                                AnalyzeStage.RESULTS -> AnalysisResultScreen(
                                    state = state,
                                    onSelectReportTab = viewModel::selectReportTab,
                                    onNewAnalysis = viewModel::resetToConfigure,
                                    onRerunAnalysis = viewModel::startAnalysis,
                                    onTrackSignal = viewModel::trackSignal,
                                    onOpenHistory = { currentTab = SignalTab.HISTORY },
                                    onToggleChecklist = viewModel::toggleChecklistItem,
                                    onResetChecklist = viewModel::resetChecklist,
                                )
                            }
                        }
                    }
                    SignalTab.STRATEGIES -> StrategiesLibraryScreen(modifier = Modifier.weight(1f))
                    SignalTab.HISTORY -> HistoryTrackerScreen(
                        state = state,
                        onCheckLive = viewModel::checkLiveOutcome,
                        onMarkOutcome = viewModel::markManualOutcome,
                        onDelete = viewModel::deleteHistoryRecord,
                        onRestoreFromCloud = viewModel::restoreFromCloud,
                        onShowToast = viewModel::showToast,
                        modifier = Modifier.weight(1f),
                    )
                    SignalTab.GUIDE -> GuideScreen(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
