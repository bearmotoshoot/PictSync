package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.engine.FormatUtils
import com.example.model.ExifDateFormat
import com.example.model.ProcessingMode
import com.example.model.SourcePhotoItem
import com.example.ui.StudioUiState

@Composable
fun StudioPreviewArea(
    uiState: StudioUiState,
    onPickSinglePhoto: () -> Unit,
    onPickFolder: () -> Unit,
    onToggleSubfolders: (Boolean) -> Unit,
    onRemoveBatchPhoto: (String) -> Unit,
    onClearSelection: () -> Unit,
    onPrevBatchSample: () -> Unit = {},
    onNextBatchSample: () -> Unit = {},
    onSelectBatchSample: (Int) -> Unit = {},
    compact: Boolean = false,
    previewHeight: Dp = if (compact) 152.dp else 236.dp,
    modifier: Modifier = Modifier
) {
    when {
        uiState.mode == ProcessingMode.SINGLE && uiState.singlePhoto == null -> {
            EmptyStudioCard(
                compact = compact,
                onPickSinglePhoto = onPickSinglePhoto,
                onPickFolder = onPickFolder,
                modifier = modifier
            )
        }
        uiState.mode == ProcessingMode.BATCH && uiState.batchPhotos.isEmpty() && !uiState.isScanningFolder -> {
            EmptyStudioCard(
                compact = compact,
                onPickSinglePhoto = onPickSinglePhoto,
                onPickFolder = onPickFolder,
                modifier = modifier
            )
        }
        uiState.mode == ProcessingMode.SINGLE && uiState.singlePhoto != null -> {
            SinglePhotoPreviewCard(
                photo = uiState.singlePhoto,
                uiState = uiState,
                previewHeight = previewHeight,
                compact = compact,
                onPickSinglePhoto = onPickSinglePhoto,
                onPickFolder = onPickFolder,
                onClearSelection = onClearSelection,
                modifier = modifier
            )
        }
        else -> {
            BatchQueuePreviewCard(
                uiState = uiState,
                compact = compact,
                onPickSinglePhoto = onPickSinglePhoto,
                onPickFolder = onPickFolder,
                onToggleSubfolders = onToggleSubfolders,
                onRemoveBatchPhoto = onRemoveBatchPhoto,
                onClearSelection = onClearSelection,
                onPrevBatchSample = onPrevBatchSample,
                onNextBatchSample = onNextBatchSample,
                onSelectBatchSample = onSelectBatchSample,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun EmptyStudioCard(
    compact: Boolean,
    onPickSinglePhoto: () -> Unit,
    onPickFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column {
            if (!compact) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_empty_1796498627455),
                        contentDescription = "Ilustrasi studio kompresi foto",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = if (compact) 12.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.empty_title),
                    style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!compact) {
                    Text(
                        text = stringResource(R.string.empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickSinglePhoto,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("pick_single_photo_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.pick_single_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onPickFolder,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("pick_folder_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.pick_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SinglePhotoPreviewCard(
    photo: SourcePhotoItem,
    uiState: StudioUiState,
    previewHeight: Dp,
    compact: Boolean,
    onPickSinglePhoto: () -> Unit,
    onPickFolder: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showOriginal by remember { mutableStateOf(false) }
    var zoomScale by remember(photo.id) { mutableFloatStateOf(1f) }
    var zoomOffset by remember(photo.id) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (zoomScale * zoomChange).coerceIn(1f, 3f)
        zoomScale = nextScale
        zoomOffset = if (nextScale > 1.01f) {
            Offset(
                x = (zoomOffset.x + panChange.x).coerceIn(-450f * (nextScale - 1f), 450f * (nextScale - 1f)),
                y = (zoomOffset.y + panChange.y).coerceIn(-350f * (nextScale - 1f), 350f * (nextScale - 1f))
            )
        } else {
            Offset.Zero
        }
    }
    val preview = uiState.previewState
    val previewBitmap = remember(preview.previewBytes) {
        preview.previewBytes?.let { bytes ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(previewHeight)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .transformable(
                        state = transformState,
                        canPan = { zoomScale > 1.01f }
                    )
                    .pointerInput(photo.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoomScale > 1.05f) {
                                    zoomScale = 1f
                                    zoomOffset = Offset.Zero
                                } else {
                                    zoomScale = 2.5f
                                }
                            },
                            onPress = {
                                showOriginal = true
                                tryAwaitRelease()
                                showOriginal = false
                            }
                        )
                    }
            ) {
                val imageModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoomScale,
                        scaleY = zoomScale,
                        translationX = zoomOffset.x,
                        translationY = zoomOffset.y
                    )
                if (showOriginal || previewBitmap == null) {
                    AsyncImage(
                        model = photo.uri,
                        contentDescription = "Foto asli ${photo.displayName}",
                        contentScale = ContentScale.Fit,
                        modifier = imageModifier
                    )
                } else {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Pratinjau hasil kompresi ${photo.displayName}",
                        contentScale = ContentScale.Fit,
                        modifier = imageModifier
                    )
                }

                if (zoomScale > 1.05f) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                zoomScale = 1f
                                zoomOffset = Offset.Zero
                            }
                            .testTag("preview_reset_zoom_chip")
                    ) {
                        Text(
                            text = "${"%.1f".format(zoomScale)}x • Reset",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                // Top Overlay Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { showOriginal = !showOriginal }
                            .testTag("compare_toggle_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Compare,
                                contentDescription = null,
                                tint = if (showOriginal) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (showOriginal) "FOTO ASLI" else "LIVE • Tahan: Asli",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            IconButton(
                                onClick = onPickSinglePhoto,
                                modifier = Modifier.testTag("change_single_photo_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Ganti foto",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            IconButton(
                                onClick = onPickFolder,
                                modifier = Modifier.testTag("switch_to_folder_button")
                            ) {
                                Icon(
                                    Icons.Rounded.CreateNewFolder,
                                    contentDescription = "Pilih folder",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            IconButton(
                                onClick = onClearSelection,
                                modifier = Modifier.testTag("clear_single_photo_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Hapus pilihan foto",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom-left EXIF detection pill
                val exifText = buildExifBannerText(photo)
                if (exifText != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = exifText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = preview.isGenerating,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Memperbarui...",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = photo.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Asli: ${FormatUtils.formatBytes(photo.sizeBytes)} • ${photo.width}×${photo.height}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.width(8.dp))

                if (preview.estimatedSizeBytes > 0L) {
                    val savings = FormatUtils.calculateSavingsPercent(photo.sizeBytes, preview.estimatedSizeBytes)
                    val savingsColor = if (savings > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(
                            1.dp,
                            savingsColor.copy(alpha = 0.5f),
                            RoundedCornerShape(10.dp)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "${FormatUtils.formatBytes(preview.estimatedSizeBytes)} (${if (savings >= 0) "-$savings%" else "+${-savings}%"})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = savingsColor
                            )
                            Text(
                                text = "${preview.outputWidth}×${preview.outputHeight} • Q${preview.effectiveQuality} ${preview.effectiveFormat.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildExifBannerText(photo: SourcePhotoItem): String? {
    val parts = mutableListOf<String>()
    photo.exifMetadata.cameraSummary?.let { parts.add(it) }
    val parsedDate = FormatUtils.parseExifDateTime(photo.exifMetadata.dateTimeOriginal)
    if (parsedDate != null) {
        parts.add(FormatUtils.formatTimestampForDisplay(parsedDate, ExifDateFormat.CLASSIC_SLASH))
    }
    return if (parts.isEmpty()) null else parts.joinToString(" • ")
}

@Composable
private fun BatchQueuePreviewCard(
    uiState: StudioUiState,
    compact: Boolean,
    onPickSinglePhoto: () -> Unit,
    onPickFolder: () -> Unit,
    onToggleSubfolders: (Boolean) -> Unit,
    onRemoveBatchPhoto: (String) -> Unit,
    onClearSelection: () -> Unit,
    onPrevBatchSample: () -> Unit,
    onNextBatchSample: () -> Unit,
    onSelectBatchSample: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showOriginalSample by remember { mutableStateOf(false) }
    val totalCount = uiState.batchPhotos.size
    val activeIdx = if (totalCount > 0) uiState.batchPreviewIndex.coerceIn(0, totalCount - 1) else 0
    val activeSamplePhoto = uiState.batchPhotos.getOrNull(activeIdx)
    val preview = uiState.previewState
    val sampleBitmap = remember(preview.previewBytes) {
        preview.previewBytes?.let { bytes ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.isScanningFolder) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Memindai foto dalam folder...", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 76.dp else 92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        showOriginalSample = true
                                        tryAwaitRelease()
                                        showOriginalSample = false
                                    },
                                    onTap = { showOriginalSample = !showOriginalSample }
                                )
                            }
                    ) {
                        if (!showOriginalSample && sampleBitmap != null) {
                            Image(
                                bitmap = sampleBitmap,
                                contentDescription = "Pratinjau sampel folder #${activeIdx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (activeSamplePhoto != null) {
                            AsyncImage(
                                model = activeSamplePhoto.uri,
                                contentDescription = "Sampel foto asli #${activeIdx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = if (showOriginalSample) "ASLI #${activeIdx + 1}" else "LIVE #${activeIdx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = uiState.batchFolderName ?: "Folder Terpilih",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "$totalCount foto • ${FormatUtils.formatBytes(uiState.totalBatchOriginalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (preview.estimatedSizeBytes > 0L && activeSamplePhoto != null) {
                            val savings = FormatUtils.calculateSavingsPercent(activeSamplePhoto.sizeBytes, preview.estimatedSizeBytes)
                            Text(
                                text = "Sampel #${activeIdx + 1} → ${FormatUtils.formatBytes(preview.estimatedSizeBytes)} (${if (savings >= 0) "-$savings%" else "+${-savings}%"})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier
                            .align(Alignment.Top)
                            .testTag("clear_batch_button")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Bersihkan pilihan folder",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Full-width action row so Folder, Foto, and Subfolder never squish or wrap vertically
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPickFolder,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .testTag("batch_repick_folder_button")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Folder",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onPickSinglePhoto,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .testTag("batch_switch_photo_button")
                    ) {
                        Icon(Icons.Rounded.Photo, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Foto",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (uiState.batchSourceTreeUri != null) {
                        FilterChip(
                            selected = uiState.includeSubfolders,
                            onClick = { onToggleSubfolders(!uiState.includeSubfolders) },
                            label = {
                                Text(
                                    text = "Subfolder",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("include_subfolders_chip")
                        )
                    }
                }

                // Sample switcher bar for batch mode (works cleanly on both compact phones and tablets)
                if (totalCount > 1 && activeSamplePhoto != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = onPrevBatchSample,
                                modifier = Modifier.testTag("batch_prev_sample_button")
                            ) {
                                Icon(
                                    Icons.Rounded.ChevronLeft,
                                    contentDescription = "Sampel foto sebelumnya",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "#${activeIdx + 1}/$totalCount • ${activeSamplePhoto.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Tahan foto untuk lihat Asli",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = onNextBatchSample,
                                modifier = Modifier.testTag("batch_next_sample_button")
                            ) {
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = "Sampel foto berikutnya",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (!compact) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(uiState.batchPhotos, key = { _, it -> it.id }) { idx, item ->
                            val isSelectedSample = idx == activeIdx
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelectedSample) 2.dp else 0.dp,
                                        color = if (isSelectedSample) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .background(MaterialTheme.colorScheme.background)
                                    .clickable { onSelectBatchSample(idx) }
                            ) {
                                AsyncImage(
                                    model = item.uri,
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = Color.Black.copy(alpha = 0.7f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .minimumInteractiveComponentSize()
                                        .padding(3.dp)
                                        .size(20.dp)
                                        .clickable { onRemoveBatchPhoto(item.id) }
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Hapus ${item.displayName}",
                                        tint = Color.White,
                                        modifier = Modifier.padding(3.dp)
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
