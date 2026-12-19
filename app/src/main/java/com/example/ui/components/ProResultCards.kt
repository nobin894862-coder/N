package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AgentVerdict
import com.example.core.LivePriceSourceQuote
import com.example.core.MarketAnalysisReport
import com.example.core.SignalDirection
import com.example.core.UserBias
import com.example.core.formatPrice
import com.example.ui.theme.AmberHold
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CyanAi
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.CyanAiContainer
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianOutlineVariant
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BiasCrossCheckCard(
    report: MarketAnalysisReport,
    modifier: Modifier = Modifier,
) {
    if (report.userBias == UserBias.NONE) return

    val accent = when {
        report.userBiasMatched -> EmeraldBright
        report.direction == SignalDirection.WAIT_HOLD -> AmberHold
        else -> CrimsonBright
    }
    val bg = when {
        report.userBiasMatched -> EmeraldContainer.copy(alpha = 0.85f)
        report.direction == SignalDirection.WAIT_HOLD -> Color(0xFF2F2107)
        else -> CrimsonContainer.copy(alpha = 0.85f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = bg,
        border = BorderStroke(1.8.dp, accent.copy(alpha = 0.75f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (report.userBiasMatched) Icons.Rounded.Verified else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = report.biasMatchTitleBn,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                    )
                }
                SmallPill(
                    text = "${report.biasCombinedAccuracyPct}%",
                    color = accent,
                )
            }
            Text(
                text = report.biasMatchDetailBn,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary.copy(alpha = 0.94f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallPill(text = report.userBias.labelShort, color = TextPrimary)
                SmallPill(text = "APP: ${report.direction.labelEn}", color = report.direction.accentColor())
                SmallPill(text = "${report.matchedStrategiesCount}/30 মিলছে", color = BullionGold)
            }
        }
    }
}

@Composable
fun MultiSourceLivePriceCard(
    quotes: List<LivePriceSourceQuote>,
    medianPrice: Double,
    decimals: Int,
    modifier: Modifier = Modifier,
) {
    if (quotes.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("মাল্টি-সোর্স লাইভ প্রাইস ফিড", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            "কনসেনসাস মিডিয়ান: ${medianPrice.formatPrice(decimals)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullionGold,
                        )
                    }
                }
                SmallPill(text = "${quotes.size} সোর্স লাইভ", color = EmeraldBright)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                quotes.forEach { q ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = if (q.isBridge) EmeraldContainer.copy(alpha = 0.5f) else ObsidianSurfaceHigh,
                        border = if (q.isBridge) BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.5f)) else null,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = q.sourceName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (q.isBridge) EmeraldBright else TextPrimary,
                                )
                                Text(
                                    text = "${q.latencyMs}ms · ${if (q.isBridge) "ডিরেক্ট ব্রিজ" else if (q.isOtcProxy) "OTC প্রোক্সি" else "স্পট লাইভ"}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = TextMuted,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = q.price.formatPrice(decimals),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "%s%.3f%%".format(if (q.deltaFromMedianPct >= 0) "+" else "", q.deltaFromMedianPct),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProPlaybookCard(
    report: MarketAnalysisReport,
    modifier: Modifier = Modifier,
) {
    val pb = report.playbook
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.2.dp, BullionGold.copy(alpha = 0.45f)),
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = BullionGold, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("1m + 5m প্রো এন্ট্রি প্লেবুক", style = MaterialTheme.typography.titleMedium, color = BullionGold)
                        Text("মার্কেট কোয়ালিটি · ট্রেন্ড · ZigZag ৫০% · ৫ জোন", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextMuted)
                    }
                }
                SmallPill(text = "${pb.matchedZonesCount}/5 জোন ✓", color = if (pb.matchedZonesCount >= 2) EmeraldBright else AmberHold)
            }

            // 1. Cleanliness
            CheckStrip(
                title = "১. মার্কেট কোয়ালিটি (ডোজি/উইক ফিল্টার)",
                detail = pb.cleanlinessNoteBn,
                passed = pb.marketClean,
            )

            // 2. 1m & 5m Trend Alignment
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TrendMiniPill("1m ট্রেন্ড", pb.trend1m, Modifier.weight(1f))
                TrendMiniPill("5m ট্রেন্ড", pb.trend5m, Modifier.weight(1f))
                Surface(
                    modifier = Modifier.weight(1.1f),
                    shape = RoundedCornerShape(12.dp),
                    color = if (pb.trendsAligned) EmeraldContainer else ObsidianSurfaceHigh,
                    border = BorderStroke(1.dp, if (pb.trendsAligned) EmeraldBright.copy(alpha = 0.6f) else ObsidianOutline),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("MTF ম্যাচ", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextMuted)
                        Text(
                            text = if (pb.trendsAligned) "একই দিকে ✓" else "মিশ্র ⚠",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = if (pb.trendsAligned) EmeraldBright else AmberHold,
                        )
                    }
                }
            }

            // 3. MACD Momentum & Divergence
            CheckStrip(
                title = "২. 1m MACD মোমেন্টাম ও ডাইভারজেন্স",
                detail = "${pb.macdStateBn}\n${pb.macdDivergenceBn}",
                passed = pb.macdDirection != SignalDirection.WAIT_HOLD,
            )

            // 4. ZigZag 50% Premium / Discount Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = ObsidianSurfaceHigh,
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("৩. ZigZag ৫০% রুল (Premium / Discount)", style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp), color = TextPrimary)
                        Text("${pb.zigzagPosPct}%", style = MaterialTheme.typography.labelMedium, color = pb.zigzagFavorsDir.accentColor())
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ObsidianOutlineVariant),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                            Box(Modifier.weight(0.5f).fillMaxHeight().background(EmeraldSignal.copy(alpha = 0.25f)))
                            Box(Modifier.weight(0.5f).fillMaxHeight().background(CrimsonBright.copy(alpha = 0.25f)))
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(pb.zigzagPosPct.coerceIn(4, 100) / 100f)
                                .fillMaxHeight()
                                .background(Color.Transparent),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(BullionGold, CircleShape),
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Discount (BUY)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = EmeraldBright)
                        Text("৫০%", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextMuted)
                        Text("Premium (SELL)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = CrimsonBright)
                    }
                    Text(pb.zigzagZoneBn, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = TextSecondary)
                }
            }

            // 5. All 5 Confluence Zones (min 2 must pass)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "৪. ৫-জোন কনফ্লুয়েন্স (ন্যূনতম ২টি মিলতে হবে)",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp),
                    color = TextPrimary,
                )
                pb.zones.forEach { z ->
                    CheckStrip(
                        title = "${z.code} · ${z.titleBn}",
                        detail = z.detailBn,
                        passed = z.passed,
                    )
                }
            }

            // 6. 5s/1m Confirmation Candle + Risk Plan
            CheckStrip(
                title = "৫. কনফার্মেশন ক্যান্ডেল ও ১মিনিট এন্ট্রি প্ল্যান",
                detail = "${pb.confirmationCandleBn}\n${pb.entryRiskPlanBn}",
                passed = pb.confirmationPassed,
            )

            if (!pb.has5sLiveFeed) {
                Text(
                    text = "নোট: 1m ও 5m লাইভ ক্যান্ডেল সরাসরি যাচাই হয়েছে। 5-সেকেন্ড (5s) ক্যান্ডেল দেখতে ব্রোকার চার্ট বা Quotex Bridge যুক্ত করুন।",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
fun FourAgentCouncilCard(
    report: MarketAnalysisReport,
    modifier: Modifier = Modifier,
) {
    val g = report.gemini
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CyanAiContainer.copy(alpha = 0.62f),
        border = BorderStroke(1.2.dp, CyanAi.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("৪-এজেন্ট Gemini AI কাউন্সিল", style = MaterialTheme.typography.titleMedium, color = CyanAiBright)
                        Text(
                            if (g.modelUsed.isNotBlank()) "মডেল: ${g.modelUsed}" else "Firebase AI Logic ডুয়াল ভেরিফিকেশন",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextMuted,
                        )
                    }
                }
                if (g.ok) {
                    SmallPill(
                        text = g.councilAgreementBn.ifBlank { "AI: ${g.stance.labelEn}" },
                        color = g.stance.accentColor(),
                    )
                }
            }

            if (g.ok) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallPill(text = "VERDICT: ${g.stance.labelEn}", color = g.stance.accentColor())
                    SmallPill(text = "Conf: ${g.confidencePct}%", color = CyanAiBright)
                    SmallPill(
                        text = "Risk: ${g.riskLevel}",
                        color = when (g.riskLevel) {
                            "LOW" -> EmeraldBright
                            "HIGH" -> CrimsonBright
                            else -> AmberHold
                        },
                    )
                }

                Text(g.summaryBn, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)

                if (g.agents.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        g.agents.forEach { agent ->
                            AgentMiniCard(agent)
                        }
                    }
                }

                if (g.entryAdviceBn.isNotBlank()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BullionGold, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("এন্ট্রি পরামর্শ: ${g.entryAdviceBn}", style = MaterialTheme.typography.bodySmall, color = BullionGold)
                    }
                }
                if (g.webContextNoteBn.isNotBlank()) {
                    Text("কনটেক্সট: ${g.webContextNoteBn}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = AmberHold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = g.errorMessage ?: "Gemini 4-এজেন্ট কাউন্সিল এই মুহূর্তে সংযুক্ত হতে পারেনি।",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberHold,
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentMiniCard(agent: AgentVerdict) {
    val accent = agent.stance.accentColor()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${agent.agentNumber}. ${agent.nameBn}",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                SmallPill(text = "${agent.stance.labelEn.substringBefore(" ")} ${agent.confidencePct}%", color = accent)
            }
            Text(agent.reasonBn, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = TextSecondary)
        }
    }
}

@Composable
private fun TrendMiniPill(label: String, dir: SignalDirection, modifier: Modifier = Modifier) {
    val accent = dir.accentColor()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurfaceHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextMuted)
            Text(
                text = when (dir) {
                    SignalDirection.CALL_BUY -> "BULLISH ↗"
                    SignalDirection.PUT_SELL -> "BEARISH ↘"
                    SignalDirection.WAIT_HOLD -> "SIDEWAY"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
        }
    }
}

@Composable
private fun CheckStrip(
    title: String,
    detail: String,
    passed: Boolean,
) {
    val accent = if (passed) EmeraldBright else TextMuted
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurfaceHigh,
        border = BorderStroke(1.dp, if (passed) EmeraldBright.copy(alpha = 0.35f) else ObsidianOutline),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp),
                    color = if (passed) TextPrimary else TextSecondary,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = if (passed) TextSecondary else TextMuted,
                )
            }
        }
    }
}
