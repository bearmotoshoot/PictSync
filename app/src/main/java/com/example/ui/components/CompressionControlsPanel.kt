package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CompressionConfig
import com.example.model.DimensionMode
import com.example.model.ExifDateSource
import com.example.model.OutputFormat
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompressionControlsPanel(
    config: CompressionConfig,
    detectedCameraExifDate: String?,
    onQualityChange: (Int) -> Unit,
    onFormatChange: (OutputFormat) -> Unit,
    onDimensionModeChange: (DimensionMode) -> Unit,
    onScalePercentChange: (Int) -> Unit,
    onMaxDimensionsChange: (Int, Int) -> Unit,
    onTargetSizeToggle: (Boolean) -> Unit,
    onTargetSizeKbChange: (Int) -> Unit,
    onPreserveCameraExifToggle: (Boolean) -> Unit,
    onCompressionExifSourceChange: (ExifDateSource) -> Unit,
    onCompressionCustomExifTimeChange: (Long) -> Unit,
    presetActive: Boolean,
    onPresetActiveChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val cardShape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Preset Konfigurasi Kompresi (WebP 85% 768px)
        Card(
            shape = cardShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Preset Konfigurasi Kompresi",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (presetActive) {
                                val boxLabel = if (config.retryMode1280) "1280×854 / 854×1280" else "1152×768 / 768×1152"
                                "Aktif: JPEG ${config.quality}% • Box $boxLabel • EXIF Inti"
                            } else {
                                "Preset nonaktif (Kustom Bebas)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Switch(
                        checked = presetActive,
                        onCheckedChange = onPresetActiveChange,
                        modifier = Modifier.testTag("preset_active_switch")
                    )
                }
            }
        }

        // 1. Target Ukuran (KB) & Kualitas (Disabled when presetActive is true)
        androidx.compose.material3.Surface(
            shape = cardShape,
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (presetActive) 0.5f else 1.0f),
            border = cardBorder
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (presetActive) 0.5f else 1f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Compress,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = if (presetActive) 0.4f else 1f),
                                modifier = Modifier.padding(7.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Target Ukuran (KB)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (presetActive) 0.5f else 1f)
                            )
                            Text(
                                text = if (presetActive) "Terkunci oleh Preset 1152×768" else "Otomatis cari kualitas terbaik di bawah batas KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (presetActive) 0.5f else 1f)
                            )
                        }
                    }
                    Switch(
                        checked = config.targetSizeEnabled && !presetActive,
                        onCheckedChange = { if (!presetActive) onTargetSizeToggle(it) },
                        enabled = !presetActive,
                        modifier = Modifier.testTag("target_kb_switch")
                    )
                }

                AnimatedVisibility(visible = config.targetSizeEnabled && !presetActive) {
                    var targetKbText by remember(config.targetSizeKb) {
                        mutableStateOf(config.targetSizeKb.toString())
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(50, 100, 200, 500, 1024).forEach { presetKb ->
                                val label = if (presetKb >= 1024) "1 MB" else "$presetKb KB"
                                FilterChip(
                                    selected = config.targetSizeKb == presetKb,
                                    onClick = {
                                        targetKbText = presetKb.toString()
                                        onTargetSizeKbChange(presetKb)
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.testTag("preset_kb_$presetKb")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = targetKbText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(5)
                                targetKbText = digits
                                digits.toIntOrNull()?.let { parsed ->
                                    if (parsed >= 10) onTargetSizeKbChange(parsed)
                                }
                            },
                            label = { Text("Target Maksimal (KB)") },
                            suffix = { Text("KB") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("target_kb_input")
                        )
                    }
                }

                if (!config.targetSizeEnabled && !presetActive) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Kualitas Foto", style = MaterialTheme.typography.titleSmall)
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${config.quality}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Slider(
                            value = config.quality.toFloat(),
                            onValueChange = { onQualityChange(it.roundToInt()) },
                            valueRange = 10f..100f,
                            steps = 17,
                            modifier = Modifier.testTag("quality_slider")
                        )
                    }
                } else if (presetActive) {
                    Text(
                        text = "Kualitas: ${config.quality}% • JPEG (4:2:0) • Terkunci Preset",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 2. Dimensi / Resolusi & Format Output (Disabled when presetActive is true)
        androidx.compose.material3.Surface(
            shape = cardShape,
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (presetActive) 0.5f else 1.0f),
            border = cardBorder
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.PhotoSizeSelectLarge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = if (presetActive) 0.4f else 1f)
                    )
                    Text(
                        text = if (presetActive) "Dimensi & Format (Box 1152×768 • Terkunci)" else "Dimensi & Format Output",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (presetActive) 0.5f else 1f)
                    )
                }

                if (!presetActive) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        DimensionMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = config.dimensionMode == mode,
                                onClick = { onDimensionModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = DimensionMode.entries.size
                                ),
                                modifier = Modifier.testTag("dim_mode_${mode.name.lowercase()}")
                            ) {
                                Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    AnimatedVisibility(visible = config.dimensionMode == DimensionMode.PERCENTAGE) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Skala Dimensi", style = MaterialTheme.typography.bodyMedium)
                                Text("${config.scalePercent}%", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = config.scalePercent.toFloat(),
                                onValueChange = { onScalePercentChange(it.roundToInt()) },
                                valueRange = 10f..100f,
                                steps = 17,
                                modifier = Modifier.testTag("scale_slider")
                            )
                        }
                    }

                    AnimatedVisibility(visible = config.dimensionMode == DimensionMode.MAX_BOUNDS) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            var wText by remember(config.maxWidthPx) { mutableStateOf(config.maxWidthPx.toString()) }
                            OutlinedTextField(
                                value = wText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(5)
                                    wText = digits
                                    digits.toIntOrNull()?.let { onMaxDimensionsChange(it, config.maxHeightPx) }
                                },
                                label = { Text("Lebar Maks (px)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("max_width_input")
                            )

                            var hText by remember(config.maxHeightPx) { mutableStateOf(config.maxHeightPx.toString()) }
                            OutlinedTextField(
                                value = hText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(5)
                                    hText = digits
                                    digits.toIntOrNull()?.let { onMaxDimensionsChange(config.maxWidthPx, it) }
                                },
                                label = { Text("Tinggi Maks (px)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("max_height_input")
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AspectRatio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Format File", style = MaterialTheme.typography.titleSmall)
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        OutputFormat.entries.forEachIndexed { index, fmt ->
                            SegmentedButton(
                                selected = config.format == fmt,
                                onClick = { onFormatChange(fmt) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = OutputFormat.entries.size
                                ),
                                modifier = Modifier.testTag("format_${fmt.name.lowercase()}")
                            ) {
                                Text(fmt.label)
                            }
                        }
                    }
                } else {
                    val boxText = if (config.retryMode1280) "1280×854 / 854×1280" else "1152×768 / 768×1152"
                    Text(
                        text = "Fit-inside: $boxText • Format wajib: JPEG (tanpa crop/upscale)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 3. Metadata EXIF Kamera Bawaan
        Card(
            shape = cardShape,
            border = cardBorder,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(7.dp)
                            )
                        }
                        Column {
                            Text("Metadata EXIF Kamera", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (config.preserveCameraExif) "EXIF dipertahankan (JPEG & WebP) • Tanpa thumbnail" else "Semua metadata EXIF dihapus • Tanpa thumbnail",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.preserveCameraExif,
                        onCheckedChange = onPreserveCameraExifToggle,
                        modifier = Modifier.testTag("preserve_camera_exif_switch")
                    )
                }

                AnimatedVisibility(visible = config.preserveCameraExif) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExifDateTimeSelectorSection(
                            selectedSource = config.exifDateSource,
                            customEpochMs = config.customExifEpochMs,
                            detectedCameraExifDate = detectedCameraExifDate,
                            testTagPrefix = "comp_exif",
                            onSourceChange = onCompressionExifSourceChange,
                            onCustomEpochChange = onCompressionCustomExifTimeChange
                        )

                        Text(
                            text = "• Whitelist EXIF inti: DateTimeOriginal, SubSecTimeOriginal, Make, Model, LensModel, FocalLength, ExposureTime, FNumber, ISO. Auto-rotate permanen (Orientation = 1), hash12 SHA-256 disimpan di UserComment, thumbnail internal dibuang." +
                                if (config.stripGps) " GPS dihapus." else " GPS dipertahankan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
