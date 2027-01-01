package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.engine.FormatUtils
import com.example.model.ExifDateFormat
import com.example.model.SourcePhotoItem
import com.example.model.WatermarkConfig
import com.example.model.WatermarkType
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun WatermarkLiveCanvas(
    config: WatermarkConfig,
    previewPhoto: SourcePhotoItem?,
    detectedCameraExifDate: String?,
    batchIndex: Int,
    batchCount: Int,
    onPrevBatchSample: () -> Unit,
    onNextBatchSample: () -> Unit,
    onPreviewPositionXY: (Float, Float) -> Unit,
    onCommitPositionXY: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val photoAspect = remember(previewPhoto) {
        if (previewPhoto != null && previewPhoto.width > 0 && previewPhoto.height > 0) {
            (previewPhoto.width.toFloat() / previewPhoto.height.toFloat()).coerceIn(0.8f, 1.75f)
        } else {
            4f / 3f
        }
    }

    val currentPosX by rememberUpdatedState(config.positionX)
    val currentPosY by rememberUpdatedState(config.positionY)
    val currentTiled by rememberUpdatedState(config.tiled)
    val currentMarginPercent by rememberUpdatedState(config.marginPercent)
    val onPreviewCb by rememberUpdatedState(onPreviewPositionXY)
    val onCommitCb by rememberUpdatedState(onCommitPositionXY)

    var isDragging by remember { mutableStateOf(false) }
    var snapCenterX by remember { mutableStateOf(false) }
    var snapCenterY by remember { mutableStateOf(false) }
    var dragPosX by remember { mutableFloatStateOf(config.positionX) }
    var dragPosY by remember { mutableFloatStateOf(config.positionY) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }

    val displayText = remember(
        config.type,
        config.text,
        config.includeExifDateInText,
        config.includeCameraInfo,
        config.exifDateSource,
        config.customExifEpochMs,
        detectedCameraExifDate,
        previewPhoto
    ) {
        val sampleDateMs = FormatUtils.resolveExifTimestampMs(
            source = config.exifDateSource,
            metadata = previewPhoto?.exifMetadata ?: com.example.model.ExifMetadata(dateTimeOriginal = detectedCameraExifDate),
            fallbackModifiedMs = previewPhoto?.lastModifiedMs,
            customEpochMs = config.customExifEpochMs
        )
        val dateLabel = FormatUtils.formatTimestampForDisplay(sampleDateMs, ExifDateFormat.DATE_ONLY)
        val camLabel = previewPhoto?.exifMetadata?.cameraSummary
        when (config.type) {
            WatermarkType.TIMESTAMP -> buildList {
                add(dateLabel)
                if (config.includeCameraInfo && !camLabel.isNullOrBlank()) add(camLabel)
            }.joinToString("\n")
            WatermarkType.TEXT -> buildList {
                add(config.text.ifBlank { "© PictSync" })
                if (config.includeExifDateInText) add(dateLabel)
                if (config.includeCameraInfo && !camLabel.isNullOrBlank()) add(camLabel)
            }.joinToString("\n")
            WatermarkType.IMAGE -> ""
        }
    }

    val textColor = remember(config.textColorArgb) { Color(config.textColorArgb) }
    val contrastColor = remember(textColor) {
        if (textColor.luminance() > 0.5f) Color.Black else Color.White
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .testTag("watermark_live_canvas")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 210.dp, max = 288.dp)
                .aspectRatio(photoAspect, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF1A2230))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            if (currentTiled) return@detectDragGestures
                            isDragging = true
                            dragPosX = currentPosX
                            dragPosY = currentPosY
                            snapCenterX = abs(dragPosX - 0.5f) < 0.035f
                            snapCenterY = abs(dragPosY - 0.5f) < 0.035f
                        },
                        onDrag = { change, dragAmount ->
                            if (currentTiled) return@detectDragGestures
                            change.consume()
                            val marginPx = min(size.width, size.height) * currentMarginPercent
                            val usableW = (size.width - overlaySize.width - marginPx * 2f).coerceAtLeast(1f)
                            val usableH = (size.height - overlaySize.height - marginPx * 2f).coerceAtLeast(1f)
                            val rawX = (dragPosX + dragAmount.x / usableW).coerceIn(0f, 1f)
                            val rawY = (dragPosY + dragAmount.y / usableH).coerceIn(0f, 1f)
                            dragPosX = rawX
                            dragPosY = rawY

                            val nearCenterX = abs(rawX - 0.5f) < 0.038f
                            val nearCenterY = abs(rawY - 0.5f) < 0.038f
                            if ((nearCenterX && !snapCenterX) || (nearCenterY && !snapCenterY)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            snapCenterX = nearCenterX
                            snapCenterY = nearCenterY

                            val outX = if (nearCenterX) 0.5f else rawX
                            val outY = if (nearCenterY) 0.5f else rawY
                            onPreviewCb(outX, outY)
                        },
                        onDragEnd = {
                            if (!isDragging) return@detectDragGestures
                            val finalX = if (snapCenterX) 0.5f else dragPosX
                            val finalY = if (snapCenterY) 0.5f else dragPosY
                            isDragging = false
                            snapCenterX = false
                            snapCenterY = false
                            onCommitCb(finalX, finalY)
                        },
                        onDragCancel = {
                            isDragging = false
                            snapCenterX = false
                            snapCenterY = false
                        }
                    )
                }
        ) {
            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val minSidePx = min(canvasW, canvasH)
            val marginPx = minSidePx * config.marginPercent

            // Background photo or crisp studio sample backdrop
            if (previewPhoto != null) {
                AsyncImage(
                    model = previewPhoto.uri,
                    contentDescription = "Latar pratinjau watermark ${previewPhoto.displayName}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                StudioSampleBackdrop(modifier = Modifier.fillMaxSize())
            }

            // Center guide lines while dragging near center
            AnimatedVisibility(
                visible = isDragging && (snapCenterX || snapCenterY),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    if (snapCenterX) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(size.width / 2f, 0f),
                            end = Offset(size.width / 2f, size.height),
                            strokeWidth = 2f,
                            pathEffect = dash
                        )
                    }
                    if (snapCenterY) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 2f,
                            pathEffect = dash
                        )
                    }
                }
            }

            // Instant 0ms Watermark Overlay
            if (config.enabled) {
                val baseFontSizeSp = with(density) {
                    (minSidePx * config.sizePercent * 0.34f).coerceIn(11f, 64f).toSp()
                }
                val isMono = config.type == WatermarkType.TIMESTAMP

                if (config.tiled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = -26f }
                            .alpha(config.opacity.coerceIn(0.1f, 1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val patternLine = if (config.type == WatermarkType.IMAGE) {
                            "LOGO"
                        } else {
                            displayText.replace("\n", " • ")
                        }
                        val repeated = "$patternLine    •    $patternLine    •    $patternLine"
                        Column(
                            verticalArrangement = Arrangement.spacedBy(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            repeat(5) {
                                Text(
                                    text = repeated,
                                    color = textColor,
                                    fontSize = (baseFontSizeSp.value * 0.78f).sp,
                                    fontWeight = if (config.textBold) FontWeight.Bold else FontWeight.Normal,
                                    fontFamily = if (isMono) FontFamily.Monospace else FontFamily.SansSerif,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                } else {
                    val activeX = if (isDragging) (if (snapCenterX) 0.5f else dragPosX) else config.positionX
                    val activeY = if (isDragging) (if (snapCenterY) 0.5f else dragPosY) else config.positionY
                    val posX = ((canvasW - overlaySize.width - marginPx * 2f).coerceAtLeast(0f) * activeX + marginPx).roundToInt()
                    val posY = ((canvasH - overlaySize.height - marginPx * 2f).coerceAtLeast(0f) * activeY + marginPx).roundToInt()

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(posX, posY) }
                            .onSizeChanged { overlaySize = it }
                            .alpha(config.opacity.coerceIn(0.1f, 1f))
                    ) {
                        if (config.type == WatermarkType.IMAGE) {
                            val logoSizeDp = with(density) {
                                (minSidePx * config.sizePercent.coerceIn(0.05f, 0.55f)).toDp()
                            }
                            Surface(
                                color = if (config.adaptiveContrast) Color.Black.copy(alpha = 0.28f) else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                if (config.imageUri != null) {
                                    AsyncImage(
                                        model = config.imageUri,
                                        contentDescription = "Logo watermark preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .size(logoSizeDp)
                                            .padding(if (config.adaptiveContrast) 4.dp else 0.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(logoSizeDp)
                                            .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "LOGO",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else {
                            val strokeStyle = TextStyle(
                                fontSize = baseFontSizeSp,
                                fontWeight = if (config.textBold) FontWeight.Bold else FontWeight.Normal,
                                fontFamily = if (isMono) FontFamily.Monospace else FontFamily.SansSerif,
                                drawStyle = Stroke(width = 3.5f, join = StrokeJoin.Round)
                            )
                            val fillStyle = TextStyle(
                                fontSize = baseFontSizeSp,
                                fontWeight = if (config.textBold) FontWeight.Bold else FontWeight.Normal,
                                fontFamily = if (isMono) FontFamily.Monospace else FontFamily.SansSerif,
                                shadow = if (config.textShadow && !config.adaptiveContrast) {
                                    Shadow(
                                        color = contrastColor.copy(alpha = 0.72f),
                                        offset = Offset(2f, 2f),
                                        blurRadius = 6f
                                    )
                                } else null
                            )
                            Box {
                                if (config.adaptiveContrast) {
                                    Text(
                                        text = displayText,
                                        color = contrastColor.copy(alpha = 0.85f),
                                        style = strokeStyle
                                    )
                                }
                                Text(
                                    text = displayText,
                                    color = textColor,
                                    style = fillStyle
                                )
                            }
                        }
                    }
                }
            }

            // Top overlay hint pill
            Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenWith,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = when {
                            !config.enabled -> "Watermark nonaktif"
                            config.tiled -> "LIVE • Pola Ubin Diagonal"
                            else -> "LIVE • Seret watermark"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            // Top-right batch sample switcher when folder mode has >1 photo
            if (batchCount > 1) {
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onPrevBatchSample,
                            modifier = Modifier.testTag("wm_canvas_prev_sample")
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = "Foto sampel sebelumnya",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "${batchIndex + 1}/$batchCount",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        IconButton(
                            onClick = onNextBatchSample,
                            modifier = Modifier.testTag("wm_canvas_next_sample")
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Foto sampel berikutnya",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Bottom-left caption when showing sample backdrop
            if (previewPhoto == null) {
                Surface(
                    color = Color.Black.copy(alpha = 0.56f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "Contoh kanvas • terang & gelap",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioSampleBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Soft bright daylight sky to test dark/white contrast
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF8AB6D6),
                    Color(0xFFD6E4F0),
                    Color(0xFFF6DEC9)
                ),
                startY = 0f,
                endY = h * 0.62f
            )
        )

        // Warm sun glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF4D6), Color(0x00FFF4D6)),
                center = Offset(w * 0.72f, h * 0.28f),
                radius = w * 0.28f
            ),
            center = Offset(w * 0.72f, h * 0.28f),
            radius = w * 0.28f
        )

        // Distant mountain layer (mid-tone)
        val backHill = Path().apply {
            moveTo(0f, h * 0.62f)
            lineTo(w * 0.22f, h * 0.42f)
            lineTo(w * 0.48f, h * 0.56f)
            lineTo(w * 0.76f, h * 0.38f)
            lineTo(w, h * 0.58f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(backHill, color = Color(0xFF4F6478))

        // Foreground dark ridge (dark tone to test light watermark contrast)
        val frontHill = Path().apply {
            moveTo(0f, h * 0.72f)
            cubicTo(w * 0.28f, h * 0.55f, w * 0.52f, h * 0.80f, w, h * 0.62f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = frontHill,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF283546), Color(0xFF141B26)),
                startY = h * 0.58f,
                endY = h
            )
        )
    }
}
