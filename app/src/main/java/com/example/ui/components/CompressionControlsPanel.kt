package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
    onApplyQuickProfile: (quality: Int, targetKbEnabled: Boolean, targetKb: Int, dimMode: DimensionMode, maxW: Int, maxH: Int, format: OutputFormat) -> Unit = { _, _, _, _, _, _, _ -> },
    onOpenWorkflowPresets: () -> Unit = {},
    onToggleSkipAlreadySmallFiles: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val cardShape = RoundedCornerShape(20.dp)
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Preset Alur Kerja (Tersembunyi dalam dialog pilihan agar UI tetap bersih & tidak menumpuk)
        Card(
            shape = cardShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onOpenWorkflowPresets)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("open_workflow_presets_button"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(7.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Preset Alur Kerja",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pilih profil siap pakai (Marketplace, CPNS, Proyek, HD)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Pilih",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Buka daftar preset",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 1. Target Ukuran (KB) & Kualitas (Selalu terbuka & fleksibel)
        androidx.compose.material3.Surface(
            shape = cardShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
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
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Compress,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(7.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Target Ukuran (KB)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Otomatis cari kualitas terbaik di bawah batas KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.targetSizeEnabled,
                        onCheckedChange = onTargetSizeToggle,
                        modifier = Modifier.testTag("target_kb_switch")
                    )
                }

                AnimatedVisibility(visible = config.targetSizeEnabled) {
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

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onToggleSkipAlreadySmallFiles(!config.skipAlreadySmallFiles) }
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lewati foto yang sudah kecil",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Jika ukuran asli sudah ≤ ${config.targetSizeKb} KB, file tidak dikompres ulang",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = config.skipAlreadySmallFiles,
                                onCheckedChange = onToggleSkipAlreadySmallFiles,
                                modifier = Modifier.testTag("skip_already_small_switch")
                            )
                        }
                    }
                }

                if (!config.targetSizeEnabled) {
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
                        val keyQualities = remember { setOf(75, 80, 85, 90, 95, 100) }
                        Slider(
                            value = config.quality.toFloat(),
                            onValueChange = { raw ->
                                val next = raw.roundToInt()
                                if (next != config.quality && next in keyQualities) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onQualityChange(next)
                            },
                            valueRange = 10f..100f,
                            steps = 17,
                            modifier = Modifier.testTag("quality_slider")
                        )
                    }
                }
            }
        }

        // 2. Dimensi / Resolusi & Format Output (Selalu terbuka & fleksibel)
        androidx.compose.material3.Surface(
            shape = cardShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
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
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Dimensi & Format Output",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                    val activeDimensionModes = listOf(
                        DimensionMode.MAX_BOUNDS,
                        DimensionMode.PERCENTAGE,
                        DimensionMode.ORIGINAL
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        activeDimensionModes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = config.dimensionMode == mode,
                                onClick = { onDimensionModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = activeDimensionModes.size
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
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Title + Live Value Pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Batas Sisi Terpanjang",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Kunci dimensi maksimum orientasi foto",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${config.maxWidthPx} px",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Preset chips for popular longest edge resolutions
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val edgePresets = listOf(
                                    1080 to "1080p Sosmed",
                                    1280 to "1280p Standar",
                                    1600 to "1600p Blog",
                                    1920 to "1920p Full HD",
                                    2048 to "2K Web",
                                    2560 to "2.5K QHD",
                                    3840 to "4K UHD"
                                )
                                edgePresets.forEach { (px, label) ->
                                    FilterChip(
                                        selected = config.maxWidthPx == px && config.maxHeightPx == px,
                                        onClick = { onMaxDimensionsChange(px, px) },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("edge_preset_$px")
                                    )
                                }
                            }

                            // Slider (480px to 3840px)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val keyEdges = remember { setOf(1080, 1280, 1600, 1920, 2048, 2560, 3840) }
                                Slider(
                                    value = config.maxWidthPx.toFloat().coerceIn(480f, 3840f),
                                    onValueChange = { raw ->
                                        val rounded = (raw / 20f).roundToInt() * 20
                                        if (rounded != config.maxWidthPx && rounded in keyEdges) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onMaxDimensionsChange(rounded, rounded)
                                    },
                                    valueRange = 480f..3840f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("longest_edge_slider")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "480 px",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "1920 px (FHD)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "3840 px (4K)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Manual exact number input
                            var edgeText by remember(config.maxWidthPx) {
                                mutableStateOf(config.maxWidthPx.toString())
                            }
                            OutlinedTextField(
                                value = edgeText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(5)
                                    edgeText = digits
                                    digits.toIntOrNull()?.let { parsed ->
                                        if (parsed >= 100) onMaxDimensionsChange(parsed, parsed)
                                    }
                                },
                                label = { Text("Atur Angka Tepat (px)") },
                                suffix = { Text("px") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("longest_edge_input")
                            )

                            // Smart explanation badge explaining auto-orientation lock
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Terkunci ke orientasi terpanjang: Foto landscape menjadi (${config.maxWidthPx} × ...) atau portrait (... × ${config.maxWidthPx}) tanpa distorsi rasio.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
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
