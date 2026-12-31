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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ExifDateFormat
import com.example.model.ExifDateSource
import com.example.model.WatermarkConfig
import com.example.model.WatermarkPosition
import com.example.model.WatermarkType
import kotlin.math.roundToInt

private val WatermarkColorSwatches = listOf(
    0xFFFFFFFF.toInt() to "Putih",
    0xFF14171C.toInt() to "Hitam",
    0xFFFF9F1C.toInt() to "Oranye Kamera",
    0xFFFF6B35.toInt() to "Koral",
    0xFF00BFA5.toInt() to "Teal",
    0xFF4C9AFF.toInt() to "Biru"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatermarkControlsPanel(
    config: WatermarkConfig,
    detectedCameraExifDate: String?,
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
    onPositionPresetXY: (Float, Float) -> Unit,
    onMarginChange: (Float) -> Unit,
    onToggleTiled: (Boolean) -> Unit,
    onToggleIncludeExifDateInText: (Boolean) -> Unit,
    onExifDateSourceChange: (ExifDateSource) -> Unit,
    onExifDateFormatChange: (ExifDateFormat) -> Unit,
    onCustomExifTimeChange: (Long) -> Unit,
    onToggleIncludeCameraInfo: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val cardShape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Master Toggle + Type
        Card(
            shape = cardShape,
            border = cardBorder,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.BrandingWatermark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Column {
                            Text("Sisipkan Watermark", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Teks, logo transparan, atau tanggal & waktu EXIF",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("watermark_enabled_switch")
                    )
                }

                AnimatedVisibility(visible = config.enabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        }

                        if (config.type == WatermarkType.IMAGE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline,
                                            MaterialTheme.shapes.medium
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (config.imageUri != null) {
                                        AsyncImage(
                                            model = config.imageUri,
                                            contentDescription = "Logo watermark",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .padding(4.dp)
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    OutlinedButton(
                                        onClick = onPickLogo,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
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
                                    Text(
                                        text = "Mendukung PNG transparan atau JPG",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }

                        // Color & Style controls (for TEXT, TIMESTAMP, or IMAGE+EXIF stamp)
                        if (config.type != WatermarkType.IMAGE || config.includeExifDateInText) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Warna Teks / Stamp", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    WatermarkColorSwatches.forEach { (argb, label) ->
                                        val swatchColor = Color(argb)
                                        val selected = config.textColorArgb == argb
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .border(
                                                    width = if (selected) 3.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                    shape = CircleShape
                                                )
                                                .clickable { onTextColorChange(argb) }
                                                .testTag("watermark_color_$label"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "Warna $label dipilih",
                                                    tint = if (swatchColor.luminance() > 0.5f) Color.Black else Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = config.textBold,
                                    onClick = { onToggleBold(!config.textBold) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.FormatBold, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text("Tebal") },
                                    modifier = Modifier.testTag("watermark_bold_chip")
                                )
                                FilterChip(
                                    selected = config.textShadow,
                                    onClick = { onToggleShadow(!config.textShadow) },
                                    label = { Text("Bayangan") },
                                    modifier = Modifier.testTag("watermark_shadow_chip")
                                )
                                if (config.type != WatermarkType.TIMESTAMP) {
                                    FilterChip(
                                        selected = config.includeExifDateInText,
                                        onClick = { onToggleIncludeExifDateInText(!config.includeExifDateInText) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("+ Tanggal EXIF") },
                                        modifier = Modifier.testTag("watermark_include_exif_chip")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. EXIF Date & Time Stamp Settings (shown when TIMESTAMP mode OR + Tanggal EXIF is enabled)
        AnimatedVisibility(
            visible = config.enabled && (config.type == WatermarkType.TIMESTAMP || config.includeExifDateInText)
        ) {
            Card(
                shape = cardShape,
                border = cardBorder,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Column {
                            Text("Tanggal & Waktu EXIF Watermark", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Format default dd mm yyyy • centang untuk bawaan kamera",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ExifDateTimeSelectorSection(
                        selectedSource = config.exifDateSource,
                        customEpochMs = config.customExifEpochMs,
                        detectedCameraExifDate = detectedCameraExifDate,
                        testTagPrefix = "wm_exif",
                        onSourceChange = onExifDateSourceChange,
                        onCustomEpochChange = onCustomExifTimeChange
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text("Sertakan Info Kamera", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Tambahkan model kamera, f-stop & ISO dari EXIF",
                                    style = MaterialTheme.typography.bodySmall,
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

        // 3. Size, Opacity & Location Controls
        AnimatedVisibility(visible = config.enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    shape = cardShape,
                    border = cardBorder,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Ukuran & Opasitas", style = MaterialTheme.typography.titleMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Ukuran Watermark", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${(config.sizePercent * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = config.sizePercent,
                            onValueChange = onSizeChange,
                            valueRange = 0.05f..0.55f,
                            modifier = Modifier.testTag("watermark_size_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Opacity,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Opasitas (Transparansi)", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "${(config.opacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = config.opacity,
                            onValueChange = onOpacityChange,
                            valueRange = 0.10f..1.0f,
                            modifier = Modifier.testTag("watermark_opacity_slider")
                        )

                        AnimatedVisibility(visible = !config.tiled) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Jarak dari Tepi", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${(config.marginPercent * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Slider(
                                    value = config.marginPercent,
                                    onValueChange = onMarginChange,
                                    valueRange = 0.01f..0.15f,
                                    modifier = Modifier.testTag("watermark_margin_slider")
                                )
                            }
                        }
                    }
                }

                Card(
                    shape = cardShape,
                    border = cardBorder,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val xPct = (config.positionX * 100).roundToInt()
                        val yPct = (config.positionY * 100).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Lokasi Watermark", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (config.tiled) {
                                        "Pola diagonal berulang di seluruh foto"
                                    } else {
                                        "Posisi: X $xPct% • Y $yPct%"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            FilterChip(
                                selected = config.tiled,
                                onClick = { onToggleTiled(!config.tiled) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.GridOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Ubin") },
                                modifier = Modifier.testTag("watermark_tiled_chip")
                            )
                        }

                        AnimatedVisibility(visible = !config.tiled) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Horizontal (X) Slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Geser Horizontal (Kiri ↔ Kanan)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "$xPct%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = config.positionX,
                                    onValueChange = onPositionXChange,
                                    valueRange = 0f..1f,
                                    modifier = Modifier.testTag("watermark_pos_x_slider")
                                )

                                // Vertical (Y) Slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Geser Vertikal (Atas ↕ Bawah)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "$yPct%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Slider(
                                    value = config.positionY,
                                    onValueChange = onPositionYChange,
                                    valueRange = 0f..1f,
                                    modifier = Modifier.testTag("watermark_pos_y_slider")
                                )

                                // Quick snap buttons for fast positioning
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = xPct <= 5 && yPct >= 95,
                                        onClick = { onPositionPresetXY(0f, 1f) },
                                        label = { Text("Kiri Bawah", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f).testTag("wm_pos_bottom_left")
                                    )
                                    FilterChip(
                                        selected = xPct in 45..55 && yPct in 45..55,
                                        onClick = { onPositionPresetXY(0.5f, 0.5f) },
                                        label = { Text("Tengah", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f).testTag("wm_pos_center")
                                    )
                                    FilterChip(
                                        selected = xPct >= 95 && yPct >= 95,
                                        onClick = { onPositionPresetXY(1f, 1f) },
                                        label = { Text("Kanan Bawah", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f).testTag("wm_pos_bottom_right")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
