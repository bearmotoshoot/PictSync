package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.example.model.CompressionConfig
import com.example.model.ExifDateFormat
import com.example.model.ExifDateSource
import com.example.model.ExifMetadata
import com.example.model.OutputFormat
import com.example.model.SourcePhotoItem
import com.example.model.WatermarkConfig
import com.example.model.WatermarkType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ProcessedImageResult(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val qualityUsed: Int,
    val formatUsed: OutputFormat,
    val resolvedExifTimestampLabel: String?,
    val captureEpochMs: Long = 0L,
    val thumbnailStripped: Boolean = false,
    val hash12: String = "",
    val dateTimeOriginal: String? = null,
    val subSecTimeOriginal: String? = null
)

class ImageProcessor(private val context: Context) {

    fun decodeLogoBitmap(uri: Uri, maxSidePx: Int = 1024): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            val sampleSize = FormatUtils.calculateInSampleSize(
                boundsOpts.outWidth,
                boundsOpts.outHeight,
                maxSidePx,
                maxSidePx
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Volatile
    private var cachedCarrierJpegBytes: ByteArray? = null

    fun computeSourceHash12(uri: Uri): String {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                FormatUtils.computeSha256Hash12(stream)
            } ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun readOrientationAndExif(uri: Uri, stripGps: Boolean = true): Pair<Int, ExifMetadata> {
        val snap = readSourceExifSnapshot(uri, stripGps)
        return snap.orientation to snap.metadata
    }

    fun processPhoto(
        sourceItem: SourcePhotoItem,
        compression: CompressionConfig,
        watermark: WatermarkConfig,
        logoBitmap: Bitmap?,
        burstUserComment: String? = null,
        precomputedHash12: String? = null
    ): ProcessedImageResult {
        val hash12 = precomputedHash12?.takeIf { it.isNotBlank() } ?: computeSourceHash12(sourceItem.uri)
        val sourceExifSnapshot = readSourceExifSnapshot(sourceItem.uri, stripGps = compression.stripGps)
        val orientation = sourceExifSnapshot.orientation

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(sourceItem.uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) {
            throw IllegalStateException("Gagal membaca dimensi gambar")
        }

        val rotated90or270 = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        val orientedW = if (rotated90or270) rawH else rawW
        val orientedH = if (rotated90or270) rawW else rawH

        val (targetW, targetH) = FormatUtils.calculateTargetDimensions(
            sourceWidth = orientedW,
            sourceHeight = orientedH,
            mode = compression.dimensionMode,
            scalePercent = compression.scalePercent,
            maxWidthPx = compression.maxWidthPx,
            maxHeightPx = compression.maxHeightPx,
            retryMode1280 = compression.retryMode1280
        )

        val decodeReqW = if (rotated90or270) targetH.coerceAtMost(4096) else targetW.coerceAtMost(4096)
        val decodeReqH = if (rotated90or270) targetW.coerceAtMost(4096) else targetH.coerceAtMost(4096)

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = FormatUtils.calculateInSampleSize(rawW, rawH, decodeReqW, decodeReqH)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        var workingBitmap = context.contentResolver.openInputStream(sourceItem.uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("Gagal membuka file gambar")

        val compressed: ProcessedImageResult
        val effectiveMetadata: ExifMetadata
        val wmTimestampFormatted: String
        val compTimestampMs: Long
        val compTimestampLabel: String

        try {
            // STEP 1: Auto-rotate pixels permanently to upright position before resize
            if (orientation != ExifInterface.ORIENTATION_NORMAL &&
                orientation != ExifInterface.ORIENTATION_UNDEFINED
            ) {
                val rotated = applyExifMatrix(workingBitmap, orientation)
                if (rotated !== workingBitmap) {
                    workingBitmap.recycle()
                    workingBitmap = rotated
                }
            }

            // STEP 2: Resize according to dual-sided bounding box / target dimensions (fit-inside, no upscale)
            if (workingBitmap.width != targetW || workingBitmap.height != targetH) {
                val scaled = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
                if (scaled !== workingBitmap) {
                    workingBitmap.recycle()
                    workingBitmap = scaled
                }
            }

            effectiveMetadata = if (sourceExifSnapshot.metadata.dateTimeOriginal != null ||
                sourceExifSnapshot.metadata.cameraModel != null
            ) {
                sourceExifSnapshot.metadata
            } else {
                sourceItem.exifMetadata
            }

            val wmTimestampMs = FormatUtils.resolveExifTimestampMs(
                source = watermark.exifDateSource,
                metadata = effectiveMetadata,
                fallbackModifiedMs = sourceItem.lastModifiedMs,
                customEpochMs = watermark.customExifEpochMs
            )
            wmTimestampFormatted = FormatUtils.formatTimestampForDisplay(
                wmTimestampMs,
                watermark.exifDateFormat
            )

            // STEP 3: Apply watermark at final resolution so text/logo edges stay sharp
            if (watermark.enabled) {
                val watermarked = applyWatermark(
                    source = workingBitmap,
                    config = watermark,
                    logoBitmap = logoBitmap,
                    exifTimestampFormatted = wmTimestampFormatted,
                    metadata = effectiveMetadata,
                    projectName = compression.customFolderName
                )
                if (watermarked !== workingBitmap) {
                    workingBitmap.recycle()
                    workingBitmap = watermarked
                }
            }

            compTimestampMs = FormatUtils.resolveExifTimestampMs(
                source = compression.exifDateSource,
                metadata = effectiveMetadata,
                fallbackModifiedMs = sourceItem.lastModifiedMs,
                customEpochMs = compression.customExifEpochMs
            )
            compTimestampLabel = FormatUtils.formatTimestampForDisplay(
                compTimestampMs,
                ExifDateFormat.DATE_ONLY
            )

            // STEP 4: Encode as JPEG 85% (or configured format/quality)
            compressed = compressWithConfig(workingBitmap, compression)
        } finally {
            if (!workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }

        // STEP 5: Write whitelisted core EXIF tags + Orientation=1 + hash12 UserComment + strip thumbnail
        val combinedComment = buildList {
            if (hash12.isNotBlank()) add("sha256:$hash12")
            if (!burstUserComment.isNullOrBlank()) add(burstUserComment.trim())
        }.joinToString(" | ").ifBlank { null }

        val finalBytes = if (compression.preserveCameraExif) {
            writeExifToBytes(
                encodedBytes = compressed.bytes,
                format = compressed.formatUsed,
                width = compressed.width,
                height = compressed.height,
                sourceTags = sourceExifSnapshot.preservedTags,
                offsetTimeOriginal = null,
                exifDateTagValue = FormatUtils.formatExifDateTag(compTimestampMs),
                burstUserComment = combinedComment
            )
        } else {
            when (compressed.formatUsed) {
                OutputFormat.JPEG -> ExifBinaryHelper.stripJpegExifThumbnail(compressed.bytes)
                else -> compressed.bytes
            }
        }

        val thumbnailStripped = compressed.formatUsed == OutputFormat.JPEG ||
            compressed.formatUsed == OutputFormat.WEBP

        return compressed.copy(
            bytes = finalBytes,
            resolvedExifTimestampLabel = if (watermark.enabled && (watermark.type == WatermarkType.TIMESTAMP || watermark.includeExifDateInText)) {
                wmTimestampFormatted
            } else if (compression.preserveCameraExif) {
                compTimestampLabel
            } else {
                null
            },
            captureEpochMs = compTimestampMs,
            thumbnailStripped = thumbnailStripped,
            hash12 = hash12,
            dateTimeOriginal = effectiveMetadata.dateTimeOriginal ?: FormatUtils.formatExifDateTag(compTimestampMs),
            subSecTimeOriginal = effectiveMetadata.subSecTimeOriginal
        )
    }

    private data class SourceExifSnapshot(
        val orientation: Int,
        val metadata: ExifMetadata,
        val preservedTags: Map<String, String>
    )

    private fun readSourceExifSnapshot(uri: Uri, stripGps: Boolean = true): SourceExifSnapshot {
        val tagKeys = if (stripGps) {
            CORE_EXIF_WHITELIST
        } else {
            CORE_EXIF_WHITELIST + OPTIONAL_GPS_TAGS
        }

        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                val tags = mutableMapOf<String, String>()
                tagKeys.forEach { key ->
                    val value = exif.getAttribute(key)
                    if (!value.isNullOrBlank()) {
                        tags[key] = value
                    }
                }
                val dateRaw = tags[ExifInterface.TAG_DATETIME_ORIGINAL]
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)

                SourceExifSnapshot(
                    orientation = orientation,
                    metadata = ExifMetadata(
                        dateTimeOriginal = dateRaw,
                        subSecTimeOriginal = tags[ExifInterface.TAG_SUBSEC_TIME_ORIGINAL],
                        cameraMake = tags[ExifInterface.TAG_MAKE],
                        cameraModel = tags[ExifInterface.TAG_MODEL],
                        lensModel = tags[ExifInterface.TAG_LENS_MODEL],
                        fNumber = tags[ExifInterface.TAG_F_NUMBER],
                        exposureTime = tags[ExifInterface.TAG_EXPOSURE_TIME],
                        iso = tags[ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY],
                        focalLength = tags[ExifInterface.TAG_FOCAL_LENGTH]
                    ),
                    preservedTags = tags
                )
            } ?: SourceExifSnapshot(ExifInterface.ORIENTATION_NORMAL, ExifMetadata(), emptyMap())
        } catch (_: Exception) {
            SourceExifSnapshot(ExifInterface.ORIENTATION_NORMAL, ExifMetadata(), emptyMap())
        }
    }

    private fun writeExifToBytes(
        encodedBytes: ByteArray,
        format: OutputFormat,
        width: Int,
        height: Int,
        sourceTags: Map<String, String>,
        offsetTimeOriginal: String?,
        exifDateTagValue: String,
        burstUserComment: String?
    ): ByteArray {
        val mergedTags = buildMap<String, String> {
            sourceTags.forEach { (key, value) ->
                if (key !in EXCLUDED_EXIF_WRITE_TAGS && value.isNotBlank()) {
                    put(key, value)
                }
            }
            if (!burstUserComment.isNullOrBlank()) {
                val existing = get(ExifInterface.TAG_USER_COMMENT)?.trim()?.takeIf { it.isNotBlank() }
                val merged = if (existing == null || existing.contains(burstUserComment)) {
                    burstUserComment
                } else {
                    "$burstUserComment | $existing"
                }
                put(ExifInterface.TAG_USER_COMMENT, merged)
            }
        }

        return when (format) {
            OutputFormat.WEBP -> {
                val rawTiff = buildCleanExifTiffBytes(
                    width = width,
                    height = height,
                    tags = mergedTags,
                    offsetTimeOriginal = offsetTimeOriginal,
                    exifDateTagValue = exifDateTagValue
                )
                if (rawTiff != null) {
                    ExifBinaryHelper.injectExifIntoWebp(
                        webpBytes = encodedBytes,
                        rawTiffExif = rawTiff,
                        width = width,
                        height = height
                    )
                } else {
                    encodedBytes
                }
            }
            OutputFormat.JPEG -> {
                val withExif = writeExifViaTempFile(
                    carrierBytes = encodedBytes,
                    extension = format.extension,
                    width = width,
                    height = height,
                    tags = mergedTags,
                    offsetTimeOriginal = offsetTimeOriginal,
                    exifDateTagValue = exifDateTagValue
                )
                ExifBinaryHelper.stripJpegExifThumbnail(withExif)
            }
            OutputFormat.PNG -> {
                writeExifViaTempFile(
                    carrierBytes = encodedBytes,
                    extension = format.extension,
                    width = width,
                    height = height,
                    tags = mergedTags,
                    offsetTimeOriginal = offsetTimeOriginal,
                    exifDateTagValue = exifDateTagValue
                )
            }
        }
    }

    private fun buildCleanExifTiffBytes(
        width: Int,
        height: Int,
        tags: Map<String, String>,
        offsetTimeOriginal: String?,
        exifDateTagValue: String
    ): ByteArray? {
        val carrier = getOrCreateCarrierJpegBytes()
        val jpegWithExif = writeExifViaTempFile(
            carrierBytes = carrier,
            extension = "jpg",
            width = width,
            height = height,
            tags = tags,
            offsetTimeOriginal = offsetTimeOriginal,
            exifDateTagValue = exifDateTagValue
        )
        return ExifBinaryHelper.extractExifTiffFromJpeg(jpegWithExif)
    }

    private fun getOrCreateCarrierJpegBytes(): ByteArray {
        cachedCarrierJpegBytes?.let { return it }
        val tinyBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val baos = ByteArrayOutputStream()
        try {
            tinyBitmap.compress(Bitmap.CompressFormat.JPEG, 50, baos)
        } finally {
            tinyBitmap.recycle()
        }
        val bytes = baos.toByteArray()
        cachedCarrierJpegBytes = bytes
        return bytes
    }

    private fun writeExifViaTempFile(
        carrierBytes: ByteArray,
        extension: String,
        width: Int,
        height: Int,
        tags: Map<String, String>,
        offsetTimeOriginal: String?,
        exifDateTagValue: String
    ): ByteArray {
        val tempFile = File.createTempFile("fp_exif_", ".$extension", context.cacheDir)
        return try {
            FileOutputStream(tempFile).use { out ->
                out.write(carrierBytes)
                out.flush()
            }
            val exif = ExifInterface(tempFile.absolutePath)

            tags.forEach { (key, value) ->
                exif.setAttribute(key, value)
            }

            exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            exif.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
            exif.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
            exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
            exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDateTagValue)
            if (!offsetTimeOriginal.isNullOrBlank()) {
                exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offsetTimeOriginal)
            }
            exif.saveAttributes()
            tempFile.readBytes()
        } catch (_: Exception) {
            carrierBytes
        } finally {
            tempFile.delete()
        }
    }

    companion object {
        /**
         * Strict core EXIF whitelist requested:
         * DateTimeOriginal, SubSecTimeOriginal, Make, Model, LensModel,
         * FocalLength, ExposureTime, FNumber, ISOSpeedRatings.
         */
        val CORE_EXIF_WHITELIST: List<String> = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY
        )

        val OPTIONAL_GPS_TAGS: List<String> = listOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF
        )

        private val EXCLUDED_EXIF_WRITE_TAGS = setOf(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_PIXEL_X_DIMENSION,
            ExifInterface.TAG_PIXEL_Y_DIMENSION,
            ExifInterface.TAG_IMAGE_WIDTH,
            ExifInterface.TAG_IMAGE_LENGTH,
            ExifInterface.TAG_THUMBNAIL_IMAGE_WIDTH,
            ExifInterface.TAG_THUMBNAIL_IMAGE_LENGTH,
            ExifInterface.TAG_THUMBNAIL_ORIENTATION,
            ExifInterface.TAG_JPEG_INTERCHANGE_FORMAT,
            ExifInterface.TAG_JPEG_INTERCHANGE_FORMAT_LENGTH,
            ExifInterface.TAG_STRIP_OFFSETS,
            ExifInterface.TAG_STRIP_BYTE_COUNTS,
            ExifInterface.TAG_NEW_SUBFILE_TYPE,
            ExifInterface.TAG_SUBFILE_TYPE
        )
    }

    private fun applyExifMatrix(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun applyWatermark(
        source: Bitmap,
        config: WatermarkConfig,
        logoBitmap: Bitmap?,
        exifTimestampFormatted: String,
        metadata: ExifMetadata,
        projectName: String? = null
    ): Bitmap {
        val mutable = if (source.isMutable && source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val canvas = Canvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()
        val minSide = min(w, h)
        val margin = minSide * config.marginPercent.coerceIn(0.005f, 0.20f)
        val alpha = (config.opacity.coerceIn(0.05f, 1f) * 255f).roundToInt().coerceIn(10, 255)

        when (config.type) {
            WatermarkType.TEXT -> {
                val resolvedText = FormatUtils.resolveWatermarkTokens(
                    templateText = config.text.trim(),
                    metadata = metadata,
                    exifDateFormatted = exifTimestampFormatted,
                    projectName = projectName
                )
                val lines = buildList {
                    if (resolvedText.isNotEmpty()) add(resolvedText)
                    // Anti-tumpuk: Only add separate date line if includeExifDateInText is on and not already included
                    if (config.includeExifDateInText && !resolvedText.contains(exifTimestampFormatted, ignoreCase = true)) {
                        add(exifTimestampFormatted)
                    }
                    if (config.includeCameraInfo) {
                        val camLine = FormatUtils.formatWatermarkCameraLine(metadata)
                        if (camLine != null && !resolvedText.contains(camLine, ignoreCase = true)) {
                            add(camLine)
                        }
                    }
                }
                if (lines.isNotEmpty()) {
                    drawMultilineTextWatermark(
                        canvas = canvas,
                        w = w,
                        h = h,
                        minSide = minSide,
                        margin = margin,
                        alpha = alpha,
                        lines = lines,
                        config = config,
                        useMonospace = false
                    )
                }
            }
            WatermarkType.TIMESTAMP -> {
                val lines = buildList {
                    add(exifTimestampFormatted)
                    if (config.includeCameraInfo) {
                        FormatUtils.formatWatermarkCameraLine(metadata)?.let { add(it) }
                    }
                }
                drawMultilineTextWatermark(
                    canvas = canvas,
                    w = w,
                    h = h,
                    minSide = minSide,
                    margin = margin,
                    alpha = alpha,
                    lines = lines,
                    config = config,
                    useMonospace = true
                )
            }
            WatermarkType.IMAGE -> {
                if (logoBitmap != null && !logoBitmap.isRecycled) {
                    drawImageWatermark(canvas, w, h, minSide, margin, alpha, logoBitmap, config)
                }
                if (config.includeExifDateInText) {
                    val subLines = buildList {
                        add(exifTimestampFormatted)
                        if (config.includeCameraInfo) {
                            FormatUtils.formatWatermarkCameraLine(metadata)?.let { add(it) }
                        }
                    }
                    // Draw EXIF timestamp on opposite bottom edge if logo is elsewhere, or below margin
                    val stampConfig = config.copy(
                        sizePercent = (config.sizePercent * 0.72f).coerceAtLeast(0.08f)
                    )
                    drawMultilineTextWatermark(
                        canvas = canvas,
                        w = w,
                        h = h,
                        minSide = minSide,
                        margin = margin,
                        alpha = alpha,
                        lines = subLines,
                        config = stampConfig,
                        useMonospace = true,
                        forceBottomOpposite = !config.tiled && logoBitmap != null
                    )
                }
            }
        }
        return mutable
    }

    private fun drawMultilineTextWatermark(
        canvas: Canvas,
        w: Float,
        h: Float,
        minSide: Float,
        margin: Float,
        alpha: Int,
        lines: List<String>,
        config: WatermarkConfig,
        useMonospace: Boolean,
        forceBottomOpposite: Boolean = false
    ) {
        val baseFamily = if (useMonospace) Typeface.MONOSPACE else Typeface.SANS_SERIF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(
                alpha,
                Color.red(config.textColorArgb),
                Color.green(config.textColorArgb),
                Color.blue(config.textColorArgb)
            )
            typeface = Typeface.create(
                baseFamily,
                if (config.textBold) Typeface.BOLD else Typeface.NORMAL
            )
            textSize = max(14f, minSide * config.sizePercent * 0.34f)
            if (config.textShadow) {
                val shadowAlpha = (alpha * 0.72f).roundToInt()
                val luminance = Color.red(config.textColorArgb) * 0.299 +
                    Color.green(config.textColorArgb) * 0.587 +
                    Color.blue(config.textColorArgb) * 0.114
                val shadowBase = if (luminance > 128) Color.BLACK else Color.WHITE
                setShadowLayer(
                    max(2f, textSize * 0.09f),
                    max(1f, textSize * 0.04f),
                    max(1f, textSize * 0.04f),
                    Color.argb(shadowAlpha, Color.red(shadowBase), Color.green(shadowBase), Color.blue(shadowBase))
                )
            }
        }

        val outlinePaint = if (config.adaptiveContrast) {
            val luminance = Color.red(config.textColorArgb) * 0.299 +
                Color.green(config.textColorArgb) * 0.587 +
                Color.blue(config.textColorArgb) * 0.114
            val contrastOutlineColor = if (luminance > 128) Color.BLACK else Color.WHITE
            Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2.5f, paint.textSize * 0.09f)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = Color.argb((alpha * 0.85f).roundToInt(), Color.red(contrastOutlineColor), Color.green(contrastOutlineColor), Color.blue(contrastOutlineColor))
                clearShadowLayer()
            }
        } else null

        if (config.tiled) {
            val joined = lines.joinToString("  •  ")
            val textWidth = paint.measureText(joined).coerceAtLeast(16f)
            val fm = paint.fontMetrics
            val textHeight = (fm.descent - fm.ascent).coerceAtLeast(14f)
            val spacingX = config.loopSpacingX.coerceIn(0.45f, 2.2f)
            val spacingY = config.loopSpacingY.coerceIn(0.45f, 2.2f)
            val stepX = ((textWidth + max(paint.textSize * 1.4f, minSide * 0.08f)) * spacingX)
                .coerceAtLeast(max(textWidth * 0.6f, 24f))
            val stepY = (max(textHeight * 1.9f, minSide * 0.14f) * spacingY)
                .coerceAtLeast(max(textHeight * 1.05f, 20f))
            val diag = kotlin.math.hypot(w.toDouble(), h.toDouble()).toFloat()
            val halfSpan = diag * 0.5f
            val startY = h / 2f - halfSpan - textHeight
            val endY = h / 2f + halfSpan + textHeight
            val startXBase = w / 2f - halfSpan - textWidth
            val endX = w / 2f + halfSpan + textWidth

            canvas.save()
            canvas.rotate(config.loopAngleDegrees.coerceIn(-90f, 90f), w / 2f, h / 2f)
            var y = startY
            var rowIdx = 0
            var drawn = 0
            val maxTiles = 2500
            while (y <= endY && drawn < maxTiles) {
                val staggerOffset = if (config.loopStagger && rowIdx % 2 == 1) stepX * 0.5f - stepX else 0f
                var x = startXBase + staggerOffset
                while (x <= endX && drawn < maxTiles) {
                    outlinePaint?.let { canvas.drawText(joined, x, y, it) }
                    canvas.drawText(joined, x, y, paint)
                    x += stepX
                    drawn++
                }
                y += stepY
                rowIdx++
            }
            canvas.restore()
            return
        }

        val maxLineW = lines.maxOf { paint.measureText(it) }
        val maxAllowedW = (w - margin * 2f).coerceAtLeast(32f)
        if (maxLineW > maxAllowedW) {
            paint.textSize = paint.textSize * (maxAllowedW / maxLineW)
            outlinePaint?.textSize = paint.textSize
            outlinePaint?.strokeWidth = max(2.5f, paint.textSize * 0.09f)
        }

        val fm = paint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) * 1.15f
        val totalBlockHeight = lineHeight * lines.size

        val posX = if (forceBottomOpposite) {
            if (config.positionY > 0.66f && config.positionX < 0.33f) 1.0f else 0.0f
        } else {
            config.positionX.coerceIn(0f, 1f)
        }
        val posY = if (forceBottomOpposite) 1.0f else config.positionY.coerceIn(0f, 1f)

        val minBaselineY = margin - fm.ascent
        val maxBaselineY = (h - margin - totalBlockHeight - fm.ascent + (lineHeight - (fm.descent - fm.ascent)))
            .coerceAtLeast(minBaselineY)
        val firstBaselineY = minBaselineY + (maxBaselineY - minBaselineY) * posY

        lines.forEachIndexed { idx, line ->
            val lineW = paint.measureText(line)
            val minX = margin
            val maxX = (w - lineW - margin).coerceAtLeast(minX)
            val x = minX + (maxX - minX) * posX
            val y = firstBaselineY + idx * lineHeight
            outlinePaint?.let { canvas.drawText(line, x, y, it) }
            canvas.drawText(line, x, y, paint)
        }
    }

    private fun drawImageWatermark(
        canvas: Canvas,
        w: Float,
        h: Float,
        minSide: Float,
        margin: Float,
        alpha: Int,
        logo: Bitmap,
        config: WatermarkConfig
    ) {
        val targetMaxLogoSide = max(24f, minSide * config.sizePercent.coerceIn(0.05f, 0.60f))
        val logoAspect = logo.width.toFloat() / logo.height.toFloat().coerceAtLeast(1f)
        val drawW: Float
        val drawH: Float
        if (logoAspect >= 1f) {
            drawW = targetMaxLogoSide
            drawH = targetMaxLogoSide / logoAspect
        } else {
            drawH = targetMaxLogoSide
            drawW = targetMaxLogoSide * logoAspect
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha
        }

        if (config.tiled) {
            val spacingX = config.loopSpacingX.coerceIn(0.45f, 2.2f)
            val spacingY = config.loopSpacingY.coerceIn(0.45f, 2.2f)
            val stepX = ((drawW + max(drawW * 0.45f, minSide * 0.08f)) * spacingX)
                .coerceAtLeast(max(drawW * 0.65f, 24f))
            val stepY = ((drawH + max(drawH * 0.45f, minSide * 0.08f)) * spacingY)
                .coerceAtLeast(max(drawH * 0.65f, 24f))
            val diag = kotlin.math.hypot(w.toDouble(), h.toDouble()).toFloat()
            val halfSpan = diag * 0.5f
            val startY = h / 2f - halfSpan - drawH
            val endY = h / 2f + halfSpan + drawH
            val startXBase = w / 2f - halfSpan - drawW
            val endX = w / 2f + halfSpan + drawW

            canvas.save()
            canvas.rotate(config.loopAngleDegrees.coerceIn(-90f, 90f), w / 2f, h / 2f)
            var y = startY
            var rowIdx = 0
            var drawn = 0
            val maxTiles = 2500
            while (y <= endY && drawn < maxTiles) {
                val staggerOffset = if (config.loopStagger && rowIdx % 2 == 1) stepX * 0.5f - stepX else 0f
                var x = startXBase + staggerOffset
                while (x <= endX && drawn < maxTiles) {
                    val dst = Rect(
                        x.roundToInt(),
                        y.roundToInt(),
                        (x + drawW).roundToInt(),
                        (y + drawH).roundToInt()
                    )
                    canvas.drawBitmap(logo, null, dst, paint)
                    x += stepX
                    drawn++
                }
                y += stepY
                rowIdx++
            }
            canvas.restore()
            return
        }

        val posX = config.positionX.coerceIn(0f, 1f)
        val posY = config.positionY.coerceIn(0f, 1f)
        val minLeft = margin
        val maxLeft = (w - drawW - margin).coerceAtLeast(minLeft)
        val left = minLeft + (maxLeft - minLeft) * posX

        val minTop = margin
        val maxTop = (h - drawH - margin).coerceAtLeast(minTop)
        val top = minTop + (maxTop - minTop) * posY

        if (config.adaptiveContrast) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.argb((alpha * 0.35f).roundToInt(), 0, 0, 0)
            }
            val shadowRect = android.graphics.RectF(
                left - 2f,
                top - 2f,
                left + drawW + 2f,
                top + drawH + 2f
            )
            canvas.drawRoundRect(shadowRect, 6f, 6f, shadowPaint)
        }

        val dst = Rect(
            left.roundToInt(),
            top.roundToInt(),
            (left + drawW).roundToInt(),
            (top + drawH).roundToInt()
        )
        canvas.drawBitmap(logo, null, dst, paint)
    }

    private fun compressWithConfig(
        bitmap: Bitmap,
        config: CompressionConfig
    ): ProcessedImageResult {
        if (!config.targetSizeEnabled) {
            val bytes = encodeBitmap(bitmap, config.format, config.quality.coerceIn(5, 100))
            return ProcessedImageResult(
                bytes = bytes,
                width = bitmap.width,
                height = bitmap.height,
                qualityUsed = if (config.format == OutputFormat.PNG) 100 else config.quality,
                formatUsed = config.format,
                resolvedExifTimestampLabel = null
            )
        }

        val effectiveFormat = if (config.format == OutputFormat.PNG) OutputFormat.JPEG else config.format
        val exifHeadroom = if (config.preserveCameraExif && config.targetSizeKb >= 20) 4096L else 0L
        val targetBytes = (config.targetSizeKb.coerceAtLeast(10) * 1024L - exifHeadroom).coerceAtLeast(6144L)

        var currentBitmap = bitmap
        var ownsCurrentBitmap = false

        try {
            for (scaleStep in 0..6) {
                val searchResult = binarySearchQuality(currentBitmap, effectiveFormat, targetBytes)
                if (searchResult.bytes.size <= targetBytes) {
                    return ProcessedImageResult(
                        bytes = searchResult.bytes,
                        width = currentBitmap.width,
                        height = currentBitmap.height,
                        qualityUsed = searchResult.quality,
                        formatUsed = effectiveFormat,
                        resolvedExifTimestampLabel = null
                    )
                }

                if (currentBitmap.width <= 160 || currentBitmap.height <= 160 || scaleStep == 6) {
                    return ProcessedImageResult(
                        bytes = searchResult.bytes,
                        width = currentBitmap.width,
                        height = currentBitmap.height,
                        qualityUsed = searchResult.quality,
                        formatUsed = effectiveFormat,
                        resolvedExifTimestampLabel = null
                    )
                }

                val nextW = (currentBitmap.width * 0.80f).roundToInt().coerceAtLeast(120)
                val nextH = (currentBitmap.height * 0.80f).roundToInt().coerceAtLeast(120)
                val scaled = Bitmap.createScaledBitmap(currentBitmap, nextW, nextH, true)
                if (ownsCurrentBitmap && currentBitmap !== scaled) {
                    currentBitmap.recycle()
                }
                currentBitmap = scaled
                ownsCurrentBitmap = true
            }

            val fallbackBytes = encodeBitmap(currentBitmap, effectiveFormat, 12)
            return ProcessedImageResult(
                bytes = fallbackBytes,
                width = currentBitmap.width,
                height = currentBitmap.height,
                qualityUsed = 12,
                formatUsed = effectiveFormat,
                resolvedExifTimestampLabel = null
            )
        } finally {
            if (ownsCurrentBitmap && !currentBitmap.isRecycled) {
                currentBitmap.recycle()
            }
        }
    }

    private data class SearchResult(val bytes: ByteArray, val quality: Int)

    private fun binarySearchQuality(
        bitmap: Bitmap,
        format: OutputFormat,
        targetBytes: Long
    ): SearchResult {
        var low = 8
        var high = 96
        var bestBytes: ByteArray? = null
        var bestQuality = low

        while (low <= high) {
            val mid = (low + high) / 2
            val candidate = encodeBitmap(bitmap, format, mid)
            if (candidate.size <= targetBytes) {
                bestBytes = candidate
                bestQuality = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        return if (bestBytes != null) {
            SearchResult(bestBytes, bestQuality)
        } else {
            val minCandidate = encodeBitmap(bitmap, format, 8)
            SearchResult(minCandidate, 8)
        }
    }

    private fun encodeBitmap(
        bitmap: Bitmap,
        format: OutputFormat,
        quality: Int
    ): ByteArray {
        val compressFormat = when (format) {
            OutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
            OutputFormat.PNG -> Bitmap.CompressFormat.PNG
            OutputFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
        }
        val baos = ByteArrayOutputStream()
        bitmap.compress(compressFormat, quality.coerceIn(1, 100), baos)
        return baos.toByteArray()
    }
}
