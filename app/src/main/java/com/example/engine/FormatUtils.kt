package com.example.engine

import com.example.model.DimensionMode
import com.example.model.ExifDateFormat
import com.example.model.ExifDateSource
import com.example.model.ExifMetadata
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object FormatUtils {

    private const val EXIF_PATTERN = "yyyy:MM:dd HH:mm:ss"

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun calculateSavingsPercent(originalBytes: Long, compressedBytes: Long): Int {
        if (originalBytes <= 0L) return 0
        val diff = originalBytes - compressedBytes
        return ((diff.toDouble() / originalBytes.toDouble()) * 100.0).roundToInt()
    }

    /**
     * Fit-inside dual-sided bounding box preserving aspect ratio without cropping or upscaling.
     * - Horizontal (width >= height): fits inside longSideMax x shortSideMax (default 1152 x 768)
     * - Vertical (height > width): fits inside shortSideMax x longSideMax (default 768 x 1152)
     */
    fun calculateBoundingBoxDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        longSideMax: Int = 1152,
        shortSideMax: Int = 768
    ): Pair<Int, Int> {
        val safeW = sourceWidth.coerceAtLeast(1)
        val safeH = sourceHeight.coerceAtLeast(1)
        val isHorizontal = safeW >= safeH
        val boxW = if (isHorizontal) longSideMax.coerceAtLeast(64) else shortSideMax.coerceAtLeast(64)
        val boxH = if (isHorizontal) shortSideMax.coerceAtLeast(64) else longSideMax.coerceAtLeast(64)
        val scale = min(boxW.toDouble() / safeW.toDouble(), boxH.toDouble() / safeH.toDouble())
        if (scale >= 1.0) {
            return safeW to safeH
        }
        val targetW = (safeW * scale).roundToInt().coerceIn(1, boxW)
        val targetH = (safeH * scale).roundToInt().coerceIn(1, boxH)
        return targetW to targetH
    }

    fun calculateTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        mode: DimensionMode,
        scalePercent: Int,
        maxWidthPx: Int,
        maxHeightPx: Int,
        retryMode1280: Boolean = false
    ): Pair<Int, Int> {
        val safeW = sourceWidth.coerceAtLeast(1)
        val safeH = sourceHeight.coerceAtLeast(1)
        return when (mode) {
            DimensionMode.BOUNDING_BOX -> {
                if (retryMode1280) {
                    calculateBoundingBoxDimensions(safeW, safeH, longSideMax = 1280, shortSideMax = 854)
                } else {
                    calculateBoundingBoxDimensions(safeW, safeH, longSideMax = 1152, shortSideMax = 768)
                }
            }
            DimensionMode.ORIGINAL -> safeW to safeH
            DimensionMode.PERCENTAGE -> {
                val factor = scalePercent.coerceIn(5, 100) / 100f
                val targetW = (safeW * factor).roundToInt().coerceAtLeast(1)
                val targetH = (safeH * factor).roundToInt().coerceAtLeast(1)
                targetW to targetH
            }
            DimensionMode.MAX_BOUNDS -> {
                val boundW = maxWidthPx.coerceAtLeast(64)
                val boundH = maxHeightPx.coerceAtLeast(64)
                val ratio = min(boundW.toFloat() / safeW.toFloat(), boundH.toFloat() / safeH.toFloat())
                if (ratio >= 1f) {
                    safeW to safeH
                } else {
                    val targetW = (safeW * ratio).roundToInt().coerceAtLeast(1)
                    val targetH = (safeH * ratio).roundToInt().coerceAtLeast(1)
                    targetW to targetH
                }
            }
        }
    }

    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        val targetW = reqWidth.coerceAtLeast(1)
        val targetH = reqHeight.coerceAtLeast(1)
        if (rawHeight > targetH || rawWidth > targetW) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while ((halfHeight / inSampleSize) >= targetH && (halfWidth / inSampleSize) >= targetW) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }

    /**
     * Extracts original base name without extension, strips illegal filesystem characters,
     * collapses excessive whitespace, and trims edges.
     */
    fun normalizeOriginalBaseName(sourceName: String): String {
        val rawBase = sourceName.substringBeforeLast('.')
        return rawBase
            .replace(Regex("[/\\\\:*?\"<>|\\x00]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "foto" }
    }

    /**
     * Keeps normalized original base filename with lowercase output extension only.
     * No date prefix, sequence number, or custom suffix is added.
     */
    fun buildOutputFileName(
        sourceName: String,
        extension: String = "jpg",
        preserveOriginalName: Boolean = true
    ): String {
        val cleanBase = normalizeOriginalBaseName(sourceName)
        val cleanExt = extension.lowercase().trimStart('.').ifBlank { "jpg" }
        return "$cleanBase.$cleanExt"
    }

    /**
     * Builds session folder/ID in Indonesian format: session_{dd-MM-yyyy_HHmm}
     */
    fun buildSessionId(
        epochMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("dd-MM-yyyy_HHmm", Locale.US).apply {
            this.timeZone = timeZone
        }
        return "session_${fmt.format(Date(epochMs))}"
    }

    fun buildBurstSortKey(
        dateTimeOriginal: String?,
        subSecTimeOriginal: String?,
        fallbackEpochMs: Long?
    ): Pair<Long, Int> {
        val epoch = parseExifDateTime(dateTimeOriginal) ?: fallbackEpochMs ?: 0L
        val subMs = subSecTimeOriginal
            ?.filter { it.isDigit() }
            ?.take(3)
            ?.padEnd(3, '0')
            ?.toIntOrNull() ?: 0
        return epoch to subMs
    }

    fun computeSha256Hash12(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = inputStream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        val hashBytes = digest.digest()
        val sb = StringBuilder(12)
        for (i in 0 until 6) {
            val b = hashBytes[i].toInt() and 0xFF
            sb.append(HEX_CHARS[b ushr 4])
            sb.append(HEX_CHARS[b and 0x0F])
        }
        return sb.toString()
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun parseExifDateTime(rawExifDate: String?): Long? {
        if (rawExifDate.isNullOrBlank()) return null
        val cleaned = rawExifDate.trim()
        val patterns = listOf(EXIF_PATTERN, "yyyy-MM-dd HH:mm:ss", "yyyy:MM:dd HH:mm")
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun formatExifDateTag(epochMs: Long): String {
        val sdf = SimpleDateFormat(EXIF_PATTERN, Locale.US)
        return sdf.format(Date(epochMs))
    }

    fun resolveExifTimestampMs(
        source: ExifDateSource,
        metadata: ExifMetadata,
        fallbackModifiedMs: Long?,
        customEpochMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        return when (source) {
            ExifDateSource.CAMERA_ORIGINAL -> {
                parseExifDateTime(metadata.dateTimeOriginal)
                    ?: fallbackModifiedMs?.takeIf { it > 0L }
                    ?: nowMs
            }
            ExifDateSource.CURRENT_TIME -> nowMs
            ExifDateSource.CUSTOM -> customEpochMs
        }
    }

    fun formatTimestampForDisplay(epochMs: Long, format: ExifDateFormat): String {
        val locale = Locale.forLanguageTag("id-ID")
        val sdf = SimpleDateFormat(format.pattern, locale)
        return sdf.format(Date(epochMs))
    }

    fun formatWatermarkCameraLine(metadata: ExifMetadata): String? {
        val parts = mutableListOf<String>()
        metadata.cameraSummary?.let { parts.add(it) }
        metadata.fNumber?.takeIf { it.isNotBlank() }?.let { raw ->
            val cleaned = if (raw.startsWith("f/", ignoreCase = true)) raw else "f/$raw"
            parts.add(cleaned)
        }
        metadata.iso?.takeIf { it.isNotBlank() }?.let { raw ->
            val cleaned = if (raw.startsWith("ISO", ignoreCase = true)) raw else "ISO $raw"
            parts.add(cleaned)
        }
        return if (parts.isEmpty()) null else parts.joinToString(" • ")
    }

    fun formatIsoDateForDisplay(rawIso: String?): String {
        if (rawIso.isNullOrBlank()) return "-"
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US)
                val parsed = parser.parse(rawIso.trim())
                if (parsed != null) {
                    val out = SimpleDateFormat("dd-MM-yyyy • HH:mm", Locale.forLanguageTag("id-ID"))
                    return out.format(parsed)
                }
            } catch (_: Exception) {
            }
        }
        return rawIso.take(10)
    }

    fun resolveWatermarkTokens(
        templateText: String,
        metadata: ExifMetadata?,
        exifDateFormatted: String?,
        projectName: String? = null,
        itemIndex: Int? = null,
        itemTotal: Int? = null
    ): String {
        if (templateText.isBlank()) return ""
        var resolved = templateText

        val effectiveProject = projectName?.trim()?.ifBlank { "PictSync" } ?: "PictSync"
        resolved = resolved.replace("{Proyek}", effectiveProject, ignoreCase = true)
        resolved = resolved.replace("{Project}", effectiveProject, ignoreCase = true)

        val effectiveDate = exifDateFormatted?.trim()?.ifBlank { "-" } ?: "-"
        resolved = resolved.replace("{Tanggal}", effectiveDate, ignoreCase = true)
        resolved = resolved.replace("{Date}", effectiveDate, ignoreCase = true)

        val cameraLine = metadata?.let { formatWatermarkCameraLine(it) } ?: metadata?.cameraSummary ?: "Kamera"
        resolved = resolved.replace("{Kamera}", cameraLine, ignoreCase = true)
        resolved = resolved.replace("{Camera}", cameraLine, ignoreCase = true)

        val seq = if (itemIndex != null) {
            val idxStr = String.format(Locale.US, "%02d", itemIndex + 1)
            if (itemTotal != null && itemTotal > 1) {
                val totalStr = String.format(Locale.US, "%02d", itemTotal)
                "#$idxStr/$totalStr"
            } else {
                "#$idxStr"
            }
        } else {
            "#01"
        }
        resolved = resolved.replace("{#Urut}", seq, ignoreCase = true)
        resolved = resolved.replace("{Urut}", seq, ignoreCase = true)
        resolved = resolved.replace("{No}", seq, ignoreCase = true)

        return resolved
    }
}
