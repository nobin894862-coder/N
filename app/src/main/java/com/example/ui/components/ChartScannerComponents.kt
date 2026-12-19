package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.core.ChartCropMode
import com.example.core.ChartScanUiState
import com.example.core.OcrStatus
import com.example.core.PreTradeChecklistItem
import com.example.core.SignalDirection
import com.example.core.TimeframeOption
import com.example.core.VisionAnalysisReport
import com.example.core.formatPrice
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
fun ChartScannerHeroCard(
    scan: ChartScanUiState,
    onPickScreenshotUri: (Uri) -> Unit,
    onOpenCamera: () -> Unit,
    onClearImage: () -> Unit,
    onEditSymbol: (String) -> Unit,
    onEditPrice: (String) -> Unit,
    onEditTimeframe: (TimeframeOption) -> Unit,
    onRunVisionAnalysis: () -> Unit,
    onPermissionDenied: (String) -> Unit,
    onPickM5ScreenshotUri: (Uri) -> Unit = {},
    onClearM5Image: () -> Unit = {},
    onEditCropMode: (ChartCropMode) -> Unit = {},
    onEditPayout: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // Zero-permission Android Photo Picker (Google Play Policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onPickScreenshotUri(uri)
    }

    val m5PhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onPickM5ScreenshotUri(uri)
    }

    // Least-privilege runtime CAMERA permission for scanning another screen
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) onOpenCamera()
        else onPermissionDenied("ক্যামেরা পারমিশন দেওয়া হয়নি। গ্যালারি থেকে স্ক্রিনশট আপলোড করতে পারেন।")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_scanner_hero_card"),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.5.dp, BullionGold.copy(alpha = 0.65f)),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            BullionGold.copy(alpha = 0.14f),
                            CyanAiBright.copy(alpha = 0.05f),
                            ObsidianSurface,
                        ),
                    ),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BullionGold.copy(alpha = 0.2f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = BullionGold,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "স্মার্ট চার্ট স্ক্যানার (সবচেয়ে নির্ভুল)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = BullionGold,
                    )
                    Text(
                        text = "Quotex / OTC স্ক্রিনশট বা অন্য ফোনের চার্ট স্ক্যান করে আসল প্রাইস ও ক্যান্ডেল বিশ্লেষণ",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            // Dual Capture Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BullionGold,
                        contentColor = OnBullionGold,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("upload_screenshot_button"),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "স্ক্রিনশট আপলোড",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }

                OutlinedButton(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) onOpenCamera()
                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, CyanAiBright),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAiBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("open_camera_scan_button"),
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ক্যামেরা স্ক্যান",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }

            // Loaded Screenshot Preview + OCR Fields + Analyze CTA
            AnimatedVisibility(visible = scan.previewBitmap != null) {
                val bmp = scan.previewBitmap
                if (bmp != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(164.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianBg),
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "আপলোডকৃত চার্ট স্ক্রিনশট",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(164.dp),
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ObsidianBg.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp),
                            ) {
                                Text(
                                    text = scan.sourceLabel.ifBlank { "চার্ট ছবি প্রস্তুত" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAiBright,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ObsidianBg.copy(alpha = 0.82f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp),
                            ) {
                                IconButton(
                                    onClick = onClearImage,
                                    modifier = Modifier.testTag("clear_scan_image_button"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "ছবি সরান",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        // OCR Status Line
                        when (scan.ocrStatus) {
                            OcrStatus.PARSING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = CyanAiBright,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "অন-ডিভাইস OCR দিয়ে পেয়ার ও আসল প্রাইস পড়া হচ্ছে…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyanAiBright,
                                    )
                                }
                            }
                            OcrStatus.READY -> {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = EmeraldBright.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.4f)),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldBright,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = scan.ocrData.summaryHintBn.ifBlank { "OCR স্ক্যান সম্পন্ন হয়েছে" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmeraldBright,
                                        )
                                    }
                                }
                            }
                            OcrStatus.ERROR -> {
                                Text(
                                    text = scan.ocrErrorBn ?: "OCR পড়তে পারেনি — নিচে পেয়ার ও প্রাইস লিখে বিশ্লেষণ করুন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberHold,
                                )
                            }
                            OcrStatus.IDLE -> Unit
                        }

                        // Editable OCR-detected fields for quick confirmation
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = scan.editedSymbol,
                                onValueChange = onEditSymbol,
                                singleLine = true,
                                label = { Text("পেয়ার", fontSize = 11.sp) },
                                placeholder = { Text("USD/BDT (OTC)", fontSize = 11.sp) },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BullionGold,
                                    unfocusedBorderColor = ObsidianOutline,
                                    focusedContainerColor = ObsidianBg,
                                    unfocusedContainerColor = ObsidianBg,
                                ),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("scan_symbol_input"),
                            )
                            OutlinedTextField(
                                value = scan.editedPrice,
                                onValueChange = onEditPrice,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                label = { Text("আসল প্রাইস", fontSize = 11.sp) },
                                placeholder = { Text("128.610", fontSize = 11.sp) },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BullionGold,
                                    unfocusedBorderColor = ObsidianOutline,
                                    focusedContainerColor = ObsidianBg,
                                    unfocusedContainerColor = ObsidianBg,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_price_input"),
                            )
                            OutlinedTextField(
                                value = scan.editedPayoutText,
                                onValueChange = onEditPayout,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text("পেআউট%", fontSize = 11.sp) },
                                placeholder = { Text("87", fontSize = 11.sp) },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyanAiBright,
                                    unfocusedBorderColor = ObsidianOutline,
                                    focusedContainerColor = ObsidianBg,
                                    unfocusedContainerColor = ObsidianBg,
                                ),
                                modifier = Modifier
                                    .weight(0.75f)
                                    .testTag("scan_payout_input"),
                            )
                        }

                        // Crop ROI Mode Selector (helps fit mobile app vs tight chart vs desktop)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ChartCropMode.entries.forEach { mode ->
                                val sel = scan.cropMode == mode
                                FilterChip(
                                    selected = sel,
                                    onClick = { onEditCropMode(mode) },
                                    label = {
                                        Text(
                                            text = mode.labelBn,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = ObsidianBg,
                                        labelColor = TextSecondary,
                                        selectedContainerColor = BullionGold.copy(alpha = 0.2f),
                                        selectedLabelColor = BullionGold,
                                    ),
                                )
                            }
                        }

                        // Optional M5/M15 Dual-Timeframe Screenshot Slot
                        val higherTfLabel = if (scan.editedTimeframe.minutes >= 5) "M15" else "M5"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (scan.secondaryM5Bitmap != null) EmeraldBright.copy(alpha = 0.10f) else ObsidianBg,
                            border = BorderStroke(
                                1.dp,
                                if (scan.secondaryM5Bitmap != null) EmeraldBright.copy(alpha = 0.55f) else ObsidianOutline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (scan.secondaryM5Bitmap != null) Icons.Rounded.CheckCircle else Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = if (scan.secondaryM5Bitmap != null) EmeraldBright else CyanAiBright,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (scan.secondaryM5Bitmap != null) {
                                            "${scan.secondaryM5Label.ifBlank { "$higherTfLabel ছবি যুক্ত আছে" }} ✓"
                                        } else {
                                            "$higherTfLabel স্ক্রিনশট যোগ করুন (ঐচ্ছিক)"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (scan.secondaryM5Bitmap != null) EmeraldBright else TextPrimary,
                                    )
                                    Text(
                                        text = "বড় টাইমফ্রেম দিলে ফেকআউট ও বিপরীত ট্রেন্ড ধরা যাবে।",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                }
                                if (scan.secondaryM5Bitmap != null) {
                                    IconButton(
                                        onClick = onClearM5Image,
                                        modifier = Modifier.testTag("clear_m5_image_button"),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "M5 ছবি সরান", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            m5PhotoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.7f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.height(48.dp).testTag("upload_m5_screenshot_button"),
                                    ) {
                                        Text(
                                            text = "+ $higherTfLabel",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = CyanAiBright,
                                        )
                                    }
                                }
                            }
                        }

                        // Timeframe quick selector chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                TimeframeOption.M1,
                                TimeframeOption.M2,
                                TimeframeOption.M3,
                                TimeframeOption.M5,
                                TimeframeOption.M15,
                            ).forEach { tf ->
                                val sel = scan.editedTimeframe == tf
                                FilterChip(
                                    selected = sel,
                                    onClick = { onEditTimeframe(tf) },
                                    label = {
                                        Text(
                                            text = tf.code,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = ObsidianBg,
                                        labelColor = TextSecondary,
                                        selectedContainerColor = CyanAiBright.copy(alpha = 0.2f),
                                        selectedLabelColor = CyanAiBright,
                                    ),
                                )
                            }
                        }

                        // Primary Start Analysis Trigger (Bold Bullion Gold)
                        Button(
                            onClick = onRunVisionAnalysis,
                            enabled = !scan.isAnalyzing,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BullionGold,
                                contentColor = OnBullionGold,
                                disabledContainerColor = BullionGold.copy(alpha = 0.72f),
                                disabledContentColor = OnBullionGold,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("run_vision_analysis_button"),
                        ) {
                            if (scan.isAnalyzing) {
                                CircularProgressIndicator(
                                    color = OnBullionGold,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = scan.analyzeProgressBn.ifBlank { "বিশ্লেষণ চলছে…" },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Start Analysis (বিশ্লেষণ শুরু করুন)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                )
                            }
                        }

                        if (scan.isAnalyzing) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { scan.analyzeProgressFloat.coerceIn(0.08f, 1f) },
                                    color = BullionGold,
                                    trackColor = ObsidianBg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                )
                                Text(
                                    text = "${(scan.analyzeProgressFloat * 100).toInt().coerceIn(5, 99)}% · ${scan.analyzeProgressBn.ifBlank { "ক্যান্ডেল ও স্ট্র্যাটেজি যাচাই হচ্ছে…" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAiBright,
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
fun PreTradeChecklistCard(
    items: List<PreTradeChecklistItem>,
    lossStreak: Int,
    onToggleItem: (String) -> Unit,
    onResetChecklist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val checkedCount = items.count { it.checked }
    val ready = checkedCount >= 4 && lossStreak < 3
    val badgeColor = when {
        lossStreak >= 3 -> CrimsonBright
        checkedCount == items.size -> EmeraldBright
        checkedCount >= 4 -> CyanAiBright
        else -> AmberHold
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pre_trade_checklist_card"),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "প্রি-ট্রেড ডিসিপ্লিন চেকলিস্ট",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = if (ready) "$checkedCount/${items.size} প্রস্তুত ✓" else "$checkedCount/${items.size} যাচাই করুন",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1,
                    )
                }
            }

            // Consecutive-loss emotional protection alert
            if (lossStreak >= 2) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CrimsonBright.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CrimsonBright.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "সতর্কতা: টানা $lossStreak টি লস রেকর্ড আছে! রিকভারির তাড়াহুড়ো না করে ১৫–৩০ মিনিট বিরতি নিন।",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = CrimsonBright,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (item.checked) EmeraldBright.copy(alpha = 0.10f) else ObsidianSurfaceHigh,
                        border = BorderStroke(
                            1.dp,
                            if (item.checked) EmeraldBright.copy(alpha = 0.4f) else ObsidianOutline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleItem(item.id) }
                            .testTag("checklist_${item.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (item.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (item.checked) EmeraldBright else TextMuted,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.titleBn,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (item.checked) TextPrimary else TextSecondary,
                                )
                                Text(
                                    text = item.subtitleBn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        lossStreak >= 3 -> "আজকের জন্য বিরতি নেওয়া সবচেয়ে নিরাপদ।"
                        checkedCount == items.size -> "চমৎকার! ডিসিপ্লিন মেনে এন্ট্রি নিতে প্রস্তুত।"
                        checkedCount >= 4 -> "প্রায় প্রস্তুত — বাকি ১টি পয়েন্ট দেখে নিন।"
                        else -> "এন্ট্রি নেওয়ার আগে কমপক্ষে ৪টি শর্ত পূরণ করুন।"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.weight(1f),
                )
                if (checkedCount > 0) {
                    Text(
                        text = "রিসেট",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetChecklist)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ChartVisionResultCard(
    report: VisionAnalysisReport,
    previewBitmap: Bitmap?,
    isTracked: Boolean,
    onTrackVision: () -> Unit,
    onClearResult: () -> Unit,
    onOpenFullReport: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = report.direction.accentColor()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_vision_result_card"),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.8.dp, accent.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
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
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CyanAiBright.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = report.modelUsed,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = CyanAiBright,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("${report.broker.displayName} · ${report.timeframe.code}")
                            if (report.exactPrice > 0.0) append(" · প্রাইস: ${report.exactPrice.formatPrice(report.decimals)}")
                            if (report.payoutPct != null) append(" · পেআউট: ${report.payoutPct}%")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = BullionGold,
                    )
                }
                IconButton(onClick = onClearResult) {
                    Icon(Icons.Rounded.Close, contentDescription = "রিপোর্ট বন্ধ করুন", tint = TextSecondary)
                }
            }

            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "বিশ্লেষিত চার্ট স্ক্রিনশট",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }

            // Direction & Confidence hero row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SignalDirectionBadge(direction = report.direction)
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${report.confidencePct}%",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = accent,
                    )
                    Text(
                        text = "ঝুঁকি: ${report.riskLevel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (report.riskLevel) {
                            "LOW" -> EmeraldBright
                            "HIGH" -> CrimsonBright
                            else -> AmberHold
                        },
                    )
                }
            }

            if (report.visualStatsBn.isNotBlank()) {
                Text(
                    text = report.visualStatsBn,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = TextSecondary,
                )
            }

            if (report.whyDecisionTitleBn.isNotBlank() || report.whyDecisionBodyBn.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = report.whyDecisionTitleBn.ifBlank { "বিশ্লেষণের মূল কারণ" },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                        )
                        Text(
                            text = report.whyDecisionBodyBn.ifBlank { report.summaryBn },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (report.usedOcrOnlyFallback && !report.errorNoteBn.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CyanAiBright.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.32f)),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = CyanAiBright,
                            modifier = Modifier.size(16.dp).padding(top = 1.dp),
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

            VisionInfoRow(Icons.Rounded.TrendingUp, "ক্যান্ডেল প্যাটার্ন", report.candlePatternBn)
            VisionInfoRow(Icons.Rounded.RocketLaunch, "ট্রেন্ড ও স্ট্রাকচার", report.trendBn)
            VisionInfoRow(Icons.Rounded.Shield, "মূল জোন (S/R · SMC)", report.keyZonesBn)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenFullReport,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("open_full_vision_report_button"),
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "সম্পূর্ণ রিপোর্ট",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = CyanAiBright,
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
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("track_vision_signal_button"),
                ) {
                    Icon(
                        imageVector = if (isTracked) Icons.Rounded.CheckCircle else Icons.Rounded.TrackChanges,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isTracked) "ট্র্যাকড ✓" else "ট্র্যাক করুন",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun VisionInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            Icon(icon, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(16.dp).padding(top = 2.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(value, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        }
    }
}
