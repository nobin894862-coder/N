package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Strategies30
import com.example.core.StrategyCatalogItem
import com.example.core.StrategyCategory
import com.example.ui.components.SmallPill
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PocketOptionAccent
import com.example.ui.theme.QuotexAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private fun StrategyCategory.accent(): Color = when (this) {
    StrategyCategory.TREND -> BullionGold
    StrategyCategory.MOMENTUM -> CyanAiBright
    StrategyCategory.PRICE_ACTION -> EmeraldBright
    StrategyCategory.SMART_MONEY -> PocketOptionAccent
    StrategyCategory.VOLATILITY -> QuotexAccent
    StrategyCategory.ADVANCED -> Color(0xFFFB923C)
}

@Composable
fun StrategiesLibraryScreen(
    modifier: Modifier = Modifier,
) {
    var selectedCat by remember { mutableStateOf<StrategyCategory?>(null) }
    val filtered = remember(selectedCat) {
        if (selectedCat == null) Strategies30.catalog else Strategies30.catalog.filter { it.category == selectedCat }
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
                .widthIn(max = 760.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.strategies_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                    )
                    SmallPill(text = "30 LIVE", color = EmeraldBright)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.strategies_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            // Category filter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedCat == null,
                    onClick = { selectedCat = null },
                    label = { Text("সব (৩০)", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BullionGold.copy(alpha = 0.2f),
                        selectedLabelColor = BullionGold,
                    ),
                )
                StrategyCategory.entries.forEach { cat ->
                    val accent = cat.accent()
                    FilterChip(
                        selected = selectedCat == cat,
                        onClick = { selectedCat = cat },
                        label = { Text(cat.labelBn, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.2f),
                            selectedLabelColor = accent,
                        ),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { item ->
                    StrategyLibraryCard(item)
                }
            }
        }
    }
}

@Composable
private fun StrategyLibraryCard(item: StrategyCatalogItem) {
    val accent = item.category.accent()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "%02d".format(item.id),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = item.nameBn,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                        )
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }
                }
                SmallPill(text = item.bestTimeframes, color = accent)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.descriptionBn,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ক্যাটাগরি: ${item.category.labelBn}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = accent.copy(alpha = 0.9f),
                )
                Text("·", color = TextMuted)
                Text(
                    text = item.winProfile,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = EmeraldBright,
                )
            }
        }
    }
}
