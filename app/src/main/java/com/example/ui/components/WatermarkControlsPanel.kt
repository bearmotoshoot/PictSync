package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.TextButton
import com.example.model.LoopWatermarkAngle
import com.example.model.LoopWatermarkDensity
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ExifDateFormat
import com.example.model.ExifDateSource
import com.example.model.SourcePhotoItem
import com.example.model.WatermarkConfig
import com.example.model.WatermarkType
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class WatermarkSubTab(val label: String, val tag: String) {
    CONTENT("Isi", "content"),
    STYLE("Gaya", "style"),
    POSITION("Posisi", "position")
}

// Neutral-first color palette so watermarks look refined & tasteful on any photo
private val WatermarkColorSwatches = listOf(
    0xFFFFFFFF.toInt() to "Putih",
    0xFF14171C.toInt() to "Hitam",
    0xFFCBD5E1.toInt() to "Perak",
    0xFFF5E6C8.toInt() to "Krem",
    0xFFFF9F1C.toInt() to "Oranye",
    0xFF14B8A6.toInt() to "Teal"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatermarkControlsPanel(
    config: WatermarkConfig,
    detectedCameraExifDate: String?,
    previewPhoto: SourcePhotoItem? = null,
    batchIndex: Int = 0,
    batchCount: Int = 0,
    onPrevBatchSample: () -> Unit = {},
    onNextBatchSample: () -> Unit = {},
    onToggleEnabled: (Boolean) -> Unit,
    onTypeChange: (WatermarkType) -> Unit,
    onTextChange: (String) -> Unit,
    onTextColorChange: (Int) -> Unit,
    onToggleBold: (Boolean) -> Unit,
    onToggleShadow: (Boolean) -> Unit,
    onPickLogo: () -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onPositionXChange: (Float) -> Unit,
    onPositionYChange: (Float) -> Unit,
    onPreviewPositionXY: (Float, Float) -> Unit = onPositionXChange.let { px -> { x, y -> px(x); onPositionYChange(y) } },
    onPositionPresetXY: (Float, Float) -> Unit,
    onMarginChange: (Float) -> Unit,
    onToggleTiled: (Boolean) -> Unit,
    onToggleIncludeExifDateInText: (Boolean) -> Unit,
    onExifDateSourceChange: (ExifDateSource) -> Unit,
    onExifDateFormatChange: (ExifDateFormat) -> Unit,
    onCustomExifTimeChange: (Long) -> Unit,
    onToggleIncludeCameraInfo: (Boolean) -> Unit,
    onToggleAdaptiveContrast: (Boolean) -> Unit = {},
    onToggleReadableAuto: (Boolean) -> Unit = { enabled ->
        onToggleShadow(enabled)
        onToggleAdaptiveContrast(enabled)
    },
    onUpdateLoopDensity: (LoopWatermarkDensity) -> Unit = {},
    onUpdateLoopAngle: (LoopWatermarkAngle) -> Unit = {},
    onUpdateLoopAngleDegrees: (Float) -> Unit = {},
    onUpdateLoopSpacingX: (Float) -> Unit = {},
    onUpdateLoopSpacingY: (Float) -> Unit = {},
    onToggleLoopStagger: (Boolean) -> Unit = {},
    onResetLoopSettings: () -> Unit = {},
    onResetPosition: () -> Unit = { onPositionPresetXY(1.0f, 1.0f) },
    onOpenStylePresets: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val cardShape = RoundedCornerShape(20.dp)
    val haptic = LocalHapticFeedback.current
    var activeSubTab by remember { mutableStateOf(WatermarkSubTab.CONTENT) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Compact Master Toggle + Style Preset Button
        Card(
            shape = cardShape,
            border = cardBorder,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.BrandingWatermark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(7.dp)
                        )
                    }
                    Column {
                        Text("Watermark", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (config.enabled) "Aktif • Geser langsung di kanvas" else "Nonaktif",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenStylePresets)
                            .testTag("wm_open_style_presets_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Gaya",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("watermark_enabled_switch")
                    )
                }
            }
        }

        // 2. Always-available Interactive 0ms Live Canvas (even when no photo picked yet!)
        AnimatedVisibility(visible = config.enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WatermarkLiveCanvas(
                    config = config,
                    previewPhoto = previewPhoto,
                    detectedCameraExifDate = detectedCameraExifDate,
                    batchIndex = batchIndex,
                    batchCount = batchCount,
                    onPrevBatchSample = onPrevBatchSample,
                    onNextBatchSample = onNextBatchSample,
                    onPreviewPositionXY = onPreviewPositionXY,
                    onCommitPositionXY = onPositionPresetXY,
                    onResetPosition = onResetPosition
                )

                // 3. Compact 3 Sub-Tabs: Isi • Gaya • Posisi
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = cardBorder
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WatermarkSubTab.entries.forEach { tab ->
                            val selected = activeSubTab == tab
                            val icon = when (tab) {
                                WatermarkSubTab.CONTENT -> Icons.Rounded.TextFields
                                WatermarkSubTab.STYLE -> Icons.Rounded.Tune
                                WatermarkSubTab.POSITION -> Icons.Rounded.OpenWith
                            }
                            Surface(
                                onClick = { activeSubTab = tab },
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("wm_subtab_${tab.tag}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Focused Sub-Tab Content Card (compact, minimal scroll!)
                Card(
                    shape = cardShape,
                    border = cardBorder,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (activeSubTab) {
                            WatermarkSubTab.CONTENT -> WatermarkContentSection(
                                config = config,
                                detectedCameraExifDate = detectedCameraExifDate,
                                onTypeChange = onTypeChange,
                                onTextChange = onTextChange,
                                onTextColorChange = onTextColorChange,
                                onPickLogo = onPickLogo,
                                onToggleIncludeExifDateInText = onToggleIncludeExifDateInText,
                                onExifDateSourceChange = onExifDateSourceChange,
                                onCustomExifTimeChange = onCustomExifTimeChange,
                                onToggleIncludeCameraInfo = onToggleIncludeCameraInfo
                            )
                            WatermarkSubTab.STYLE -> WatermarkStyleSection(
                                config = config,
                                onSizeChange = { next ->
                                    val pct = (next * 100).roundToInt()
                                    if (pct != (config.sizePercent * 100).roundToInt() && pct in setOf(12, 14, 15, 20)) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSizeChange(next)
                                },
                                onOpacityChange = { next ->
                                    val pct = (next * 100).roundToInt()
                                    if (pct != (config.opacity * 100).roundToInt() && pct in setOf(30, 50, 60, 65, 80)) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onOpacityChange(next)
                                },
                                onToggleBold = onToggleBold,
                                onToggleReadableAuto = onToggleReadableAuto
                            )
                            WatermarkSubTab.POSITION -> WatermarkPositionSection(
                                config = config,
                                onPositionPresetXY = { x, y ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPositionPresetXY(x, y)
                                },
                                onMarginChange = onMarginChange,
                                onToggleTiled = onToggleTiled,
                                onSizeChange = onSizeChange,
                                onUpdateLoopDensity = onUpdateLoopDensity,
                                onUpdateLoopAngle = onUpdateLoopAngle,
                                onUpdateLoopAngleDegrees = onUpdateLoopAngleDegrees,
                                onUpdateLoopSpacingX = onUpdateLoopSpacingX,
                                onUpdateLoopSpacingY = onUpdateLoopSpacingY,
                                onToggleLoopStagger = onToggleLoopStagger,
                                onResetLoopSettings = onResetLoopSettings,
                                onResetPosition = onResetPosition
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatermarkContentSection(
    config: WatermarkConfig,
    detectedCameraExifDate: String?,
    onTypeChange: (WatermarkType) -> Unit,
    onTextChange: (String) -> Unit,
    onTextColorChange: (Int) -> Unit,
    onPickLogo: () -> Unit,
    onToggleIncludeExifDateInText: (Boolean) -> Unit,
    onExifDateSourceChange: (ExifDateSource) -> Unit,
    onCustomExifTimeChange: (Long) -> Unit,
    onToggleIncludeCameraInfo: (Boolean) -> Unit
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        WatermarkType.entries.forEachIndexed { index, type ->
            SegmentedButton(
                selected = config.type == type,
                onClick = { onTypeChange(type) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = WatermarkType.entries.size
                ),
                icon = {
                    Icon(
                        imageVector = when (type) {
                            WatermarkType.TEXT -> Icons.Rounded.TextFields
                            WatermarkType.IMAGE -> Icons.Rounded.Image
                            WatermarkType.TIMESTAMP -> Icons.Rounded.Schedule
                        },
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                modifier = Modifier.testTag("watermark_type_${type.name.lowercase()}")
            ) {
                Text(
                    text = type.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }

    if (config.type == WatermarkType.TEXT) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = config.text,
                onValueChange = onTextChange,
                label = { Text("Teks Watermark") },
                placeholder = { Text("Contoh: © Studio Kita") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("watermark_text_input")
            )

            // Template Proyek Siap Pakai
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Template Teks Proyek",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Draf Proyek" to "[DRAF PROYEK - RAHASIA]",
                        "Review Klien" to "REVIEW KLIEN • {Proyek}",
                        "Hak Cipta" to "© {Proyek} • All Rights Reserved",
                        "Portofolio" to "SAMPLE PORTFOLIO - NOT FOR SALE",
                        "Format Proyek" to "PROYEK: {Proyek} • {#Urut}"
                    ).forEach { (label, templateText) ->
                        SuggestionChip(
                            onClick = { onTextChange(templateText) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("wm_project_template_${label.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }

            // Smart Variable Tokens
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sisipkan Tag Cerdas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "{Proyek}" to "Nama Folder/Proyek",
                        "{Tanggal}" to "Tanggal EXIF",
                        "{Kamera}" to "Model Kamera",
                        "{#Urut}" to "Nomor Urut Foto"
                    ).forEach { (token, _) ->
                        AssistChip(
                            onClick = {
                                val newText = if (config.text.isBlank()) token else "${config.text} • $token"
                                onTextChange(newText)
                            },
                            label = { Text("+ $token", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("wm_token_${token.removePrefix("{").removeSuffix("}").removePrefix("#").lowercase()}")
                        )
                    }
                }
            }
        }
    }

    if (config.type == WatermarkType.IMAGE) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center
            ) {
                if (config.imageUri != null) {
                    AsyncImage(
                        model = config.imageUri,
                        contentDescription = "Logo watermark",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(48.dp).padding(4.dp)
                    )
                } else {
                    Icon(
                        Icons.Rounded.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedButton(
                onClick = onPickLogo,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("pick_watermark_logo_button")
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = config.imageName ?: stringResource(R.string.pick_logo),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (config.type != WatermarkType.IMAGE) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Warna", style = MaterialTheme.typography.titleSmall)
                if (config.type != WatermarkType.TIMESTAMP) {
                    FilterChip(
                        selected = config.includeExifDateInText,
                        onClick = { onToggleIncludeExifDateInText(!config.includeExifDateInText) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = { Text("+ Tanggal EXIF", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("watermark_include_exif_chip")
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WatermarkColorSwatches.forEach { (argb, label) ->
                    val isSelected = config.textColorArgb == argb
                    val swatchColor = Color(argb)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (isSelected) 3.dp else 1.5.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable { onTextColorChange(argb) }
                            .testTag("watermark_color_$label"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = label,
                                tint = if (swatchColor.luminance() > 0.5f) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    AnimatedVisibility(visible = config.type == WatermarkType.TIMESTAMP || config.includeExifDateInText) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ExifDateTimeSelectorSection(
                selectedSource = config.exifDateSource,
                customEpochMs = config.customExifEpochMs,
                detectedCameraExifDate = detectedCameraExifDate,
                testTagPrefix = "wm_exif",
                onSourceChange = onExifDateSourceChange,
                onCustomEpochChange = onCustomExifTimeChange
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Sertakan Info Kamera", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Tambahkan model kamera dari EXIF",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = config.includeCameraInfo,
                    onCheckedChange = onToggleIncludeCameraInfo,
                    modifier = Modifier.testTag("wm_include_camera_info_switch")
                )
            }
        }
    }
}

@Composable
private fun WatermarkStyleSection(
    config: WatermarkConfig,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onToggleBold: (Boolean) -> Unit,
    onToggleReadableAuto: (Boolean) -> Unit
) {
    val readableAuto = config.adaptiveContrast || config.textShadow

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Ukuran Watermark", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Ideal: 12–15% agar tetap elegan",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${(config.sizePercent * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = config.sizePercent,
            onValueChange = onSizeChange,
            valueRange = 0.05f..0.45f,
            modifier = Modifier.testTag("watermark_size_slider")
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Opacity, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                Column {
                    Text("Transparansi (Opasitas)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Ideal: 55–65% agar tidak menutupi foto",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "${(config.opacity * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = config.opacity,
            onValueChange = onOpacityChange,
            valueRange = 0.15f..1.0f,
            modifier = Modifier.testTag("watermark_opacity_slider")
        )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

    // Unified readability switch (replaces separate Shadow & Contrast confusion)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onToggleReadableAuto(!readableAuto) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Column {
                Text("Otomatis Terbaca", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = "Kontras adaptif + bayangan halus di latar terang/gelap",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = readableAuto,
            onCheckedChange = onToggleReadableAuto,
            modifier = Modifier.testTag("watermark_readable_auto_switch")
        )
    }

    if (config.type != WatermarkType.IMAGE) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start
        ) {
            FilterChip(
                selected = config.textBold,
                onClick = { onToggleBold(!config.textBold) },
                leadingIcon = {
                    Icon(Icons.Rounded.FormatBold, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("Teks Tebal") },
                modifier = Modifier.testTag("watermark_bold_chip")
            )
        }
    }
}

@Composable
private fun WatermarkPositionSection(
    config: WatermarkConfig,
    onPositionPresetXY: (Float, Float) -> Unit,
    onMarginChange: (Float) -> Unit,
    onToggleTiled: (Boolean) -> Unit,
    onSizeChange: (Float) -> Unit = {},
    onUpdateLoopDensity: (LoopWatermarkDensity) -> Unit = {},
    onUpdateLoopAngle: (LoopWatermarkAngle) -> Unit = {},
    onUpdateLoopAngleDegrees: (Float) -> Unit = {},
    onUpdateLoopSpacingX: (Float) -> Unit = {},
    onUpdateLoopSpacingY: (Float) -> Unit = {},
    onToggleLoopStagger: (Boolean) -> Unit = {},
    onResetLoopSettings: () -> Unit = {},
    onResetPosition: () -> Unit = { onPositionPresetXY(1.0f, 1.0f) }
) {
    val xPct = (config.positionX * 100).roundToInt()
    val yPct = (config.positionY * 100).roundToInt()

    // Loop Watermark switch (default off, freely switchable)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onToggleTiled(!config.tiled) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.GridOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Column {
                Text("Loop Watermark", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = "Tutup penuh 1 layar dari ujung ke ujung dengan pola custom",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = config.tiled,
            onCheckedChange = onToggleTiled,
            modifier = Modifier.testTag("watermark_tiled_switch")
        )
    }

    AnimatedVisibility(visible = config.tiled) {
        val spacingXPct = (config.loopSpacingX * 100).roundToInt()
        val spacingYPct = (config.loopSpacingY * 100).roundToInt()
        val angleDegInt = config.loopAngleDegrees.roundToInt()
        val sizePct = (config.sizePercent * 100).roundToInt()

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pengaturan Pola Full Layar",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = onResetLoopSettings,
                    modifier = Modifier.testTag("wm_loop_reset_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset Pola", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }

            // Preset cepat Kerapatan Loop
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Kerapatan Cepat", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LoopWatermarkDensity.entries.forEachIndexed { index, density ->
                        val isDensityMatched = abs(config.loopSpacingX - density.multiplier) < 0.04f &&
                            abs(config.loopSpacingY - density.multiplier) < 0.04f
                        SegmentedButton(
                            selected = isDensityMatched,
                            onClick = { onUpdateLoopDensity(density) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = LoopWatermarkDensity.entries.size),
                            modifier = Modifier.testTag("wm_loop_density_${density.name.lowercase()}")
                        ) {
                            Text(
                                text = density.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Preset cepat Sudut Loop
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Arah Sudut Cepat", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LoopWatermarkAngle.entries.forEachIndexed { index, angle ->
                        val isAngleMatched = abs(config.loopAngleDegrees - angle.degrees) < 1f
                        SegmentedButton(
                            selected = isAngleMatched,
                            onClick = { onUpdateLoopAngle(angle) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = LoopWatermarkAngle.entries.size),
                            modifier = Modifier.testTag("wm_loop_angle_${angle.name.lowercase()}")
                        ) {
                            Text(
                                text = angle.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Slider Sudut Kemiringan Custom (-90° .. +90°)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sudut Kemiringan Custom", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        text = "${angleDegInt}°",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = config.loopAngleDegrees.coerceIn(-90f, 90f),
                    onValueChange = { onUpdateLoopAngleDegrees(it.roundToInt().toFloat()) },
                    valueRange = -90f..90f,
                    modifier = Modifier.testTag("wm_loop_angle_slider")
                )
            }

            // Slider Ukuran Pola (sinkron dengan sizePercent)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ukuran Pola Loop", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        text = "$sizePct%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = config.sizePercent.coerceIn(0.05f, 0.45f),
                    onValueChange = onSizeChange,
                    valueRange = 0.05f..0.45f,
                    modifier = Modifier.testTag("wm_loop_size_slider")
                )
            }

            // Slider Jarak Samping (Horizontal)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Jarak Samping (Horizontal)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        text = "$spacingXPct%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Slider(
                    value = config.loopSpacingX.coerceIn(0.45f, 2.2f),
                    onValueChange = { raw ->
                        val snapped = (raw * 20f).roundToInt() / 20f
                        onUpdateLoopSpacingX(snapped)
                    },
                    valueRange = 0.45f..2.2f,
                    modifier = Modifier.testTag("wm_loop_spacing_x_slider")
                )
            }

            // Slider Jarak Baris (Vertikal)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Jarak Baris (Vertikal)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        text = "$spacingYPct%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Slider(
                    value = config.loopSpacingY.coerceIn(0.45f, 2.2f),
                    onValueChange = { raw ->
                        val snapped = (raw * 20f).roundToInt() / 20f
                        onUpdateLoopSpacingY(snapped)
                    },
                    valueRange = 0.45f..2.2f,
                    modifier = Modifier.testTag("wm_loop_spacing_y_slider")
                )
            }

            // Toggle Pola Selang-Seling (Bata)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onToggleLoopStagger(!config.loopStagger) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pola Selang-Seling (Bata)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        text = "Geser baris genap agar sebaran lebih rapat & merata",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.loopStagger,
                    onCheckedChange = onToggleLoopStagger,
                    modifier = Modifier.testTag("wm_loop_stagger_switch")
                )
            }
        }
    }

    AnimatedVisibility(visible = !config.tiled) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Grid 9 Titik Cepat", style = MaterialTheme.typography.titleSmall)
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "X $xPct% • Y $yPct%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                TextButton(
                    onClick = onResetPosition,
                    modifier = Modifier.testTag("wm_reset_position_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }

            // 3x3 visual placement grid (replaces cluttered X/Y sliders)
            val labels = listOf(
                listOf("Kiri Atas", "Tengah Atas", "Kanan Atas"),
                listOf("Kiri", "Tengah", "Kanan"),
                listOf("Kiri Bawah", "Tengah Bawah", "Kanan Bawah")
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in 0..2) {
                    val targetY = row / 2f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (col in 0..2) {
                            val targetX = col / 2f
                            val isSelected = abs(config.positionX - targetX) < 0.08f &&
                                abs(config.positionY - targetY) < 0.08f
                            Surface(
                                onClick = { onPositionPresetXY(targetX, targetY) },
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("wm_grid_${row}_$col")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = labels[row][col],
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Jarak dari Tepi (Margin Aman)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${(config.marginPercent * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Slider(
                    value = config.marginPercent,
                    onValueChange = onMarginChange,
                    valueRange = 0.01f..0.12f,
                    modifier = Modifier.testTag("watermark_margin_slider")
                )
            }
        }
    }
}
