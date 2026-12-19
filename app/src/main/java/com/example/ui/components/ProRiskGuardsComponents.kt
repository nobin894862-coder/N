package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DynamicBacktestReport
import com.example.core.MarketSessionRiskReport
import com.example.core.MarketSessionStatus
import com.example.core.MoneyManagementGuardReport
import com.example.overlay.ScreenScanOverlayService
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
fun SessionAndNewsGuardBanner(
    session: MarketSessionRiskReport,
    twelveDataActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        session.isNewsRiskWindow -> CrimsonBright
        session.status == MarketSessionStatus.PRIME_OVERLAP -> EmeraldBright
        session.status == MarketSessionStatus.ACTIVE_GOOD -> CyanAiBright
        else -> AmberHold
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("session_news_guard_banner"),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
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
                    Icon(
                        imageVector = if (session.isNewsRiskWindow) Icons.Rounded.WarningAmber else Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = session.sessionNameBn,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = session.bdtTimeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = TextSecondary,
                )
            }
            Text(
                text = session.newsWarningBn ?: session.noteBn,
                style = MaterialTheme.typography.bodySmall,
                color = if (session.isNewsRiskWindow) CrimsonBright else TextSecondary,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (twelveDataActive) EmeraldBright.copy(alpha = 0.16f) else ObsidianSurfaceHigh,
                ) {
                    Text(
                        text = if (twelveDataActive) "Twelve Data রিয়েল-টাইম ফিড সক্রিয়" else "ফ্রি মাল্টি-সোর্স ফিড (Coinbase/Binance/Yahoo)",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = if (twelveDataActive) EmeraldBright else TextMuted,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun FloatingOverlayLauncherCard(
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val overlayRunning by ScreenScanOverlayService.isRunning.collectAsStateWithLifecycle()
    val autoLiveOn by ScreenScanOverlayService.isAutoLive.collectAsStateWithLifecycle()
    var pendingAutoLive by remember { mutableStateOf(true) }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        val data = res.data
        if (res.resultCode == Activity.RESULT_OK && data != null) {
            ScreenScanOverlayService.start(context, res.resultCode, data, startAutoLive = pendingAutoLive)
            onToast(
                if (pendingAutoLive) "● LIVE স্ক্যানার চালু! ব্রোকার চার্টে গিয়ে ভাসমান UP/DOWN লোগোতে ট্যাপ করুন।"
                else "ভাসমান UP/DOWN লোগো চালু হয়েছে! চার্ট খুলে লোগোতে ট্যাপ করুন।",
            )
        } else {
            onToast("স্ক্রিন ক্যাপচার অনুমতি দেওয়া হয়নি।")
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        launchOverlayFlow(context, onToast) { intent -> projectionLauncher.launch(intent) }
    }

    fun triggerStart(autoLive: Boolean) {
        pendingAutoLive = autoLive
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchOverlayFlow(context, onToast) { intent -> projectionLauncher.launch(intent) }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_overlay_card"),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.5.dp, if (overlayRunning) EmeraldBright.copy(alpha = 0.78f) else BullionGold.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (overlayRunning) EmeraldBright else BullionGold).copy(alpha = 0.16f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = null,
                        tint = if (overlayRunning) EmeraldBright else BullionGold,
                        modifier = Modifier.padding(9.dp).size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (overlayRunning && autoLiveOn) "● LIVE ফুল-ডিসপ্লে স্ক্যানার চলছে" else "ফুল-ডিসপ্লে লাইভ স্ক্যানার (UP/DOWN লোগো)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (overlayRunning && autoLiveOn) EmeraldBright else TextPrimary,
                    )
                    Text(
                        text = if (overlayRunning) {
                            "ভাসমান UP/DOWN লোগোতে ট্যাপ করে Entry প্রাইস, 1H/5M/5S স্ট্রাকচার ও Gemini AI রিপোর্ট দেখুন।"
                        } else {
                            "ব্রোকার চার্টে 1H, 5M ও 5S দেখালেই লোগোতে UP/DOWN + উইন রেট ভাসবে ও ট্যাপে সম্পূর্ণ বিশ্লেষণ খুলবে।"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            if (overlayRunning) {
                OutlinedButton(
                    onClick = {
                        ScreenScanOverlayService.stop(context)
                        onToast("লাইভ স্ক্রিন স্ক্যানার বন্ধ করা হয়েছে।")
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonBright),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("stop_overlay_button"),
                ) {
                    Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("লাইভ স্ক্যানার বন্ধ করুন", color = CrimsonBright, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { triggerStart(autoLive = true) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BullionGold,
                            contentColor = OnBullionGold,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.35f).height(48.dp).testTag("start_auto_live_overlay_button"),
                    ) {
                        Text(
                            text = "● লাইভ অটো-স্ক্যান",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = { triggerStart(autoLive = false) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanAiBright),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("start_overlay_button"),
                    ) {
                        Text(
                            text = "একবার স্ক্যান",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = CyanAiBright,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun launchOverlayFlow(
    context: Context,
    onToast: (String) -> Unit,
    onLaunchCapture: (Intent) -> Unit,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
        val permIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(permIntent) }
        onToast("অনুগ্রহ করে 'Display over other apps' অনুমতি চালু করে আবার 'চালু করুন' চাপুন।")
        return
    }
    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    onLaunchCapture(mpm.createScreenCaptureIntent())
}

@Composable
fun MoneyManagementGuardCard(
    guard: MoneyManagementGuardReport,
    lossStreak: Int,
    onSaveRiskProfile: (balance: Double, riskPct: Double, minPayoutPct: Int) -> Unit,
    onStartCooldown: () -> Unit,
    onClearCooldown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var balanceText by remember(guard.accountBalance) {
        mutableStateOf(if (guard.accountBalance % 1.0 == 0.0) guard.accountBalance.toInt().toString() else guard.accountBalance.toString())
    }
    val borderAccent = when {
        guard.cooldownActive || guard.payoutBlocked -> CrimsonBright
        lossStreak >= 3 -> AmberHold
        else -> BullionGold.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("money_management_guard_card"),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, borderAccent),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = BullionGold, modifier = Modifier.size(19.dp))
                Text(
                    text = "মানি ম্যানেজমেন্ট ও পেআউট গার্ড",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BullionGold.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "ন্যূনতম ${guard.minPayoutPct}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = BullionGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it == '.' }
                        balanceText = cleaned
                        cleaned.toDoubleOrNull()?.takeIf { it >= 1.0 }?.let { b ->
                            onSaveRiskProfile(b, guard.riskPct, guard.minPayoutPct)
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("ব্যালেন্স ($)", fontSize = 11.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BullionGold,
                        unfocusedBorderColor = ObsidianOutline,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                    modifier = Modifier.weight(1f).testTag("balance_input"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("রিস্ক %", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1.0, 2.0, 3.0).forEach { r ->
                            val sel = kotlin.math.abs(guard.riskPct - r) < 0.2
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) BullionGold.copy(alpha = 0.22f) else ObsidianSurfaceHigh,
                                border = BorderStroke(1.dp, if (sel) BullionGold else ObsidianOutline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSaveRiskProfile(guard.accountBalance, r, guard.minPayoutPct) },
                            ) {
                                Text(
                                    text = "${r.toInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                    color = if (sel) BullionGold else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Min Payout Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("পেআউট ব্লক সীমা:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(75, 80, 85).forEach { mp ->
                        val sel = guard.minPayoutPct == mp
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) CyanAiBright.copy(alpha = 0.2f) else ObsidianSurfaceHigh,
                            border = BorderStroke(1.dp, if (sel) CyanAiBright else ObsidianOutline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSaveRiskProfile(guard.accountBalance, guard.riskPct, mp) },
                        ) {
                            Text(
                                text = "$mp%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                color = if (sel) CyanAiBright else TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Text(
                text = guard.summaryBn,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = EmeraldBright,
            )

            if (guard.warningBn != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CrimsonBright.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CrimsonBright.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.PauseCircle, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(18.dp))
                        Text(guard.warningBn, style = MaterialTheme.typography.bodySmall, color = CrimsonBright, modifier = Modifier.weight(1f))
                    }
                }
            }

            if (guard.cooldownActive) {
                OutlinedButton(
                    onClick = onClearCooldown,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("কুল-ডাউন শেষ করুন (শুধু মাথা ঠান্ডা থাকলে)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }
            } else if (lossStreak >= 2) {
                Button(
                    onClick = onStartCooldown,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBright.copy(alpha = 0.2f), contentColor = CrimsonBright),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_cooldown_button"),
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("১৫ মিনিট কুল-ডাউন চালু করুন (টানা $lossStreak লস)", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

@Composable
fun DynamicBacktestCard(
    backtest: DynamicBacktestReport,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dynamic_backtest_card"),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.42f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ডাইনামিক ব্যাকটেস্ট ও অটো-ওয়েট (${backtest.sampleBars} ক্যান্ডেল)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                    Text(
                        text = backtest.summaryBn,
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanAiBright,
                    )
                }
            }

            backtest.categoryStats.forEach { st ->
                val accent = when {
                    st.hitRatePct >= 60 -> EmeraldBright
                    st.hitRatePct < 45 -> CrimsonBright
                    else -> AmberHold
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = st.category.labelBn,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${st.hitRatePct}% (${st.wins}/${st.total}) · ${st.weight}x",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                            color = accent,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianBg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((st.hitRatePct.coerceIn(5, 100) / 100f))
                                .fillMaxHeight()
                                .background(accent),
                        )
                    }
                }
            }
        }
    }
}
