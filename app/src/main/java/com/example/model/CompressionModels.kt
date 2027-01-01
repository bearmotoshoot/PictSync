package com.example.model

import android.net.Uri

enum class ProcessingMode(val label: String) {
    SINGLE("Satuan"),
    BATCH("Batch Folder")
}

enum class CompressionPreset(val label: String, val maxWidth: Int, val maxHeight: Int, val quality: Int, val format: OutputFormat) {
    PRESET_1152_JPEG("JPEG 85% • Box 1152×768", 1152, 768, 85, OutputFormat.JPEG);

    val subfolderName: String
        get() = "1152x768"
}

enum class AppThemeChoice(val label: String) {
    MINIMAL_LIGHT("Daylight Paper"),
    SUNSET_AMBER("Warm Linen"),
    EMERALD_CYBERPUNK("Sage Pastel"),
    CARBON_BLUE("Midnight Cyan"),
    ROYAL_PURPLE("Obsidian Slate")
}

enum class StudioTab(val label: String) {
    COMPRESS("Kompresi"),
    WATERMARK("Watermark"),
    RESULTS("Hasil"),
    SETTINGS("Pengaturan")
}

enum class OutputFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    WEBP("WebP", "webp", "image/webp"),
    PNG("PNG", "png", "image/png")
}

enum class DimensionMode(val label: String) {
    MAX_BOUNDS("Sisi Terpanjang"),
    PERCENTAGE("Skala %"),
    ORIGINAL("Ukuran Asli"),
    BOUNDING_BOX("Box Standar")
}

enum class ExifDateSource(val label: String) {
    CAMERA_ORIGINAL("Bawaan Kamera"),
    CURRENT_TIME("Waktu Sekarang"),
    CUSTOM("Atur Manual")
}

enum class ExifDateFormat(val label: String, val pattern: String) {
    CLASSIC_SLASH("dd/MM/yyyy HH:mm", "dd/MM/yyyy HH:mm"),
    EDITORIAL("dd MMM yyyy • HH:mm", "dd MMM yyyy • HH:mm"),
    ISO_FULL("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm:ss"),
    DATE_ONLY("dd MM yyyy", "dd MM yyyy")
}

enum class WatermarkType(val label: String) {
    TEXT("Teks"),
    IMAGE("Logo"),
    TIMESTAMP("Tanggal EXIF")
}

enum class WatermarkPosition(val label: String, val row: Int, val col: Int) {
    TOP_LEFT("Kiri Atas", 0, 0),
    TOP_CENTER("Tengah Atas", 0, 1),
    TOP_RIGHT("Kanan Atas", 0, 2),
    CENTER_LEFT("Kiri Tengah", 1, 0),
    CENTER("Tengah", 1, 1),
    CENTER_RIGHT("Kanan Tengah", 1, 2),
    BOTTOM_LEFT("Kiri Bawah", 2, 0),
    BOTTOM_CENTER("Tengah Bawah", 2, 1),
    BOTTOM_RIGHT("Kanan Bawah", 2, 2)
}

enum class SaveDestination(val label: String) {
    GALLERY("Galeri Perangkat"),
    CUSTOM_FOLDER("Folder Pilihan (SAF)")
}

data class ExifMetadata(
    val dateTimeOriginal: String? = null,
    val subSecTimeOriginal: String? = null,
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val lensModel: String? = null,
    val fNumber: String? = null,
    val exposureTime: String? = null,
    val iso: String? = null,
    val focalLength: String? = null
) {
    val cameraSummary: String?
        get() = listOfNotNull(cameraMake?.trim(), cameraModel?.trim())
            .distinct()
            .joinToString(" ")
            .ifBlank { null }
}

data class CompressionConfig(
    val quality: Int = 85,
    val format: OutputFormat = OutputFormat.JPEG,
    val dimensionMode: DimensionMode = DimensionMode.MAX_BOUNDS,
    val scalePercent: Int = 75,
    val maxWidthPx: Int = 1920,
    val maxHeightPx: Int = 1920,
    val retryMode1280: Boolean = false,
    val targetSizeEnabled: Boolean = false,
    val targetSizeKb: Int = 200,
    val keepExifRotation: Boolean = true,
    val preserveCameraExif: Boolean = true,
    val stripGps: Boolean = true,
    val autoDeleteCacheAfterUpload: Boolean = true,
    val wifiOnlyUpload: Boolean = false,
    val preserveOriginalFileName: Boolean = true,
    val exifDateSource: ExifDateSource = ExifDateSource.CAMERA_ORIGINAL,
    val customExifEpochMs: Long = System.currentTimeMillis(),
    val customFolderName: String = "PictSync",
    val uploadToGoogleDrive: Boolean = false,
    val googleDriveFolderId: String? = null,
    val googleDriveFolderName: String = "PictSync Drive",
    val googleDriveAccountEmail: String? = null,
    val themeStyle: AppThemeChoice = AppThemeChoice.MINIMAL_LIGHT,
    val skipAlreadySmallFiles: Boolean = false
)

enum class QueueStatus(val wireName: String) {
    PENDING("pending"),
    COMPRESSING("compressing"),
    READY("ready"),
    UPLOADING("uploading"),
    DONE("done"),
    FAILED("failed");

    companion object {
        fun fromWire(value: String?): QueueStatus =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: PENDING
    }
}

data class QueueFailedEntry(
    val hash12: String,
    val fileName: String,
    val errorMessage: String,
    val retryCount: Int
)

data class QueueSummaryState(
    val sessionId: String? = null,
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val compressingCount: Int = 0,
    val readyCount: Int = 0,
    val uploadingCount: Int = 0,
    val doneCount: Int = 0,
    val failedCount: Int = 0,
    val failedEntries: List<QueueFailedEntry> = emptyList(),
    val manifestJsonPath: String? = null,
    val manifestCsvPath: String? = null,
    val isWorkerRunning: Boolean = false
) {
    val activeProcessingCount: Int
        get() = compressingCount + readyCount + uploadingCount
}

data class SessionHistoryEntry(
    val sessionId: String,
    val totalCount: Int,
    val doneCount: Int,
    val failedCount: Int,
    val totalOriginalBytes: Long,
    val totalCompressedBytes: Long,
    val lastUpdatedMs: Long,
    val driveFolderId: String? = null
)

data class DriveFolderOption(
    val id: String,
    val name: String,
    val webViewLink: String? = null
)

data class DriveStorageQuota(
    val usageBytes: Long,
    val limitBytes: Long?,
    val email: String? = null
)

data class DriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val modifiedTime: String? = null,
    val webViewLink: String? = null
)

enum class LoopWatermarkDensity(val label: String, val multiplier: Float) {
    SPARSE("Renggang", 1.55f),
    NORMAL("Sedang", 1.0f),
    DENSE("Rapat", 0.72f)
}

enum class LoopWatermarkAngle(val label: String, val degrees: Float) {
    DIAGONAL("Miring (-28°)", -28f),
    HORIZONTAL("Datar (0°)", 0f)
}

data class WatermarkConfig(
    val enabled: Boolean = false,
    val type: WatermarkType = WatermarkType.TEXT,
    val text: String = "© PictSync",
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val textBold: Boolean = true,
    val textShadow: Boolean = true,
    val adaptiveContrast: Boolean = true,
    val imageUri: Uri? = null,
    val imageName: String? = null,
    val sizePercent: Float = 0.14f,
    val opacity: Float = 0.62f,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val positionX: Float = 1.0f,
    val positionY: Float = 1.0f,
    val marginPercent: Float = 0.045f,
    val tiled: Boolean = false,
    val loopDensity: LoopWatermarkDensity = LoopWatermarkDensity.NORMAL,
    val loopAngle: LoopWatermarkAngle = LoopWatermarkAngle.DIAGONAL,
    val loopAngleDegrees: Float = -28f,
    val loopSpacingX: Float = 1.0f,
    val loopSpacingY: Float = 1.0f,
    val loopStagger: Boolean = true,
    val includeExifDateInText: Boolean = false,
    val exifDateSource: ExifDateSource = ExifDateSource.CAMERA_ORIGINAL,
    val exifDateFormat: ExifDateFormat = ExifDateFormat.DATE_ONLY,
    val customExifEpochMs: Long = System.currentTimeMillis(),
    val includeCameraInfo: Boolean = false
)

data class WatermarkStylePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val type: WatermarkType,
    val sizePercent: Float,
    val opacity: Float,
    val marginPercent: Float,
    val positionX: Float,
    val positionY: Float,
    val tiled: Boolean = false,
    val loopDensity: LoopWatermarkDensity = LoopWatermarkDensity.NORMAL,
    val loopAngle: LoopWatermarkAngle = LoopWatermarkAngle.DIAGONAL,
    val textBold: Boolean = true,
    val readableAuto: Boolean = true,
    val includeExifDateInText: Boolean = false,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val customText: String? = null
)

object StandardWatermarkStylePresets {
    val presets = listOf(
        WatermarkStylePreset(
            id = "klasik_pojok",
            title = "Klasik Pojok Halus",
            subtitle = "Proporsional di kanan bawah, elegan & tidak menutupi subjek foto.",
            badge = "Pojok • 14%",
            type = WatermarkType.TEXT,
            sizePercent = 0.14f,
            opacity = 0.60f,
            marginPercent = 0.045f,
            positionX = 1.0f,
            positionY = 1.0f,
            tiled = false,
            textBold = true,
            readableAuto = true,
            textColorArgb = 0xFFFFFFFF.toInt()
        ),
        WatermarkStylePreset(
            id = "draf_proyek",
            title = "Draf Review Proyek",
            subtitle = "Status proyek besar di tengah foto untuk draf awal persetujuan klien.",
            badge = "Proyek • 36%",
            type = WatermarkType.TEXT,
            sizePercent = 0.20f,
            opacity = 0.38f,
            marginPercent = 0.045f,
            positionX = 0.5f,
            positionY = 0.5f,
            tiled = false,
            textBold = true,
            readableAuto = true,
            customText = "[DRAF PROYEK - RAHASIA]",
            textColorArgb = 0xFFFFFFFF.toInt()
        ),
        WatermarkStylePreset(
            id = "anti_maling_diagonal",
            title = "Loop Watermark Tipis",
            subtitle = "Pola loop berulang transparan di seluruh foto untuk proteksi karya & portofolio.",
            badge = "Loop • 28%",
            type = WatermarkType.TEXT,
            sizePercent = 0.16f,
            opacity = 0.28f,
            marginPercent = 0.04f,
            positionX = 0.5f,
            positionY = 0.5f,
            tiled = true,
            loopDensity = LoopWatermarkDensity.NORMAL,
            loopAngle = LoopWatermarkAngle.DIAGONAL,
            textBold = true,
            readableAuto = false,
            customText = "{Proyek} • PREVIEW ONLY",
            textColorArgb = 0xFFFFFFFF.toInt()
        ),
        WatermarkStylePreset(
            id = "stempel_tanggal",
            title = "Stempel Tanggal Kamera",
            subtitle = "Tanggal pemotretan EXIF di kiri bawah dengan kontras otomatis tajam.",
            badge = "EXIF • 80%",
            type = WatermarkType.TIMESTAMP,
            sizePercent = 0.15f,
            opacity = 0.80f,
            marginPercent = 0.045f,
            positionX = 0.0f,
            positionY = 1.0f,
            tiled = false,
            textBold = true,
            readableAuto = true,
            includeExifDateInText = true,
            textColorArgb = 0xFFFFFFFF.toInt()
        ),
        WatermarkStylePreset(
            id = "tengah_elegan",
            title = "Tengah Elegan Transparan",
            subtitle = "Tepat di tengah foto dengan opasitas lembut sebagai identitas hak cipta.",
            badge = "Tengah • 42%",
            type = WatermarkType.TEXT,
            sizePercent = 0.22f,
            opacity = 0.42f,
            marginPercent = 0.045f,
            positionX = 0.5f,
            positionY = 0.5f,
            tiled = false,
            textBold = true,
            readableAuto = true,
            textColorArgb = 0xFFFFFFFF.toInt()
        )
    )
}

data class WorkflowPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val targetKb: Int?,
    val longestEdgePx: Int,
    val quality: Int,
    val format: OutputFormat = OutputFormat.JPEG,
    val stripGps: Boolean = true,
    val enableExifDateWatermark: Boolean = false,
    val enableWatermark: Boolean = false
)

object StandardWorkflowPresets {
    val presets = listOf(
        WorkflowPreset(
            id = "marketplace",
            title = "Marketplace (Shopee / Tokopedia)",
            subtitle = "Sisi terpanjang 1080px, batas ketat ≤ 300 KB, privasi toko tanpa koordinat GPS.",
            badge = "1080p • ≤ 300 KB",
            targetKb = 300,
            longestEdgePx = 1080,
            quality = 85,
            format = OutputFormat.JPEG,
            stripGps = true
        ),
        WorkflowPreset(
            id = "instansi_dokumen",
            title = "Syarat Dokumen & Instansi (CPNS / BUMN)",
            subtitle = "Ukuran berkas di bawah 200 KB ketat, standar upload portal pendaftaran nasional.",
            badge = "1280p • ≤ 200 KB",
            targetKb = 200,
            longestEdgePx = 1280,
            quality = 80,
            format = OutputFormat.JPEG,
            stripGps = true
        ),
        WorkflowPreset(
            id = "lapangan_proyek",
            title = "Dokumentasi Lapangan & Proyek",
            subtitle = "Resolusi 1600px jernih dengan cetak stempel tanggal & waktu pemotretan asli.",
            badge = "1600p • Stempel EXIF",
            targetKb = null,
            longestEdgePx = 1600,
            quality = 85,
            format = OutputFormat.JPEG,
            enableExifDateWatermark = true,
            enableWatermark = true
        ),
        WorkflowPreset(
            id = "portofolio_hd",
            title = "Portofolio & Sosmed HD",
            subtitle = "Full HD 1920px tajam, kompresi visual lossless 90% dengan hak cipta watermark.",
            badge = "Full HD • 90%",
            targetKb = null,
            longestEdgePx = 1920,
            quality = 90,
            format = OutputFormat.JPEG,
            enableWatermark = true
        ),
        WorkflowPreset(
            id = "web_hemat",
            title = "Hemat Web / Email / Chat",
            subtitle = "Kompresi maksimal ≤ 150 KB, sangat cepat dikirim via email atau chat.",
            badge = "1280p • ≤ 150 KB",
            targetKb = 150,
            longestEdgePx = 1280,
            quality = 75,
            format = OutputFormat.JPEG
        )
    )
}

data class SavedStudioPreset(
    val id: String,
    val name: String,
    val compression: CompressionConfig,
    val watermark: WatermarkConfig,
    val savedAtMs: Long
)

data class SourcePhotoItem(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val exifMetadata: ExifMetadata = ExifMetadata(),
    val lastModifiedMs: Long? = null
)

data class PreviewState(
    val isGenerating: Boolean = false,
    val previewBytes: ByteArray? = null,
    val estimatedSizeBytes: Long = 0L,
    val outputWidth: Int = 0,
    val outputHeight: Int = 0,
    val effectiveQuality: Int = 80,
    val effectiveFormat: OutputFormat = OutputFormat.JPEG,
    val resolvedExifTimestampLabel: String? = null,
    val errorMessage: String? = null
)

data class CompressedResultItem(
    val id: String,
    val sourceName: String,
    val outputName: String,
    val outputUri: Uri,
    val originalBytes: Long,
    val compressedBytes: Long,
    val outputWidth: Int,
    val outputHeight: Int,
    val qualityUsed: Int,
    val format: OutputFormat,
    val savedLocationLabel: String,
    val driveUploaded: Boolean = false,
    val exifTimestampLabel: String? = null,
    val captureEpochMs: Long? = null,
    val deltaFromPreviousSec: Long? = null,
    val frameIndex: Int = 0,
    val frameTotal: Int = 0,
    val burstContextText: String? = null,
    val thumbnailStripped: Boolean = false,
    val hash12: String? = null,
    val timestampMs: Long
)

data class BatchProgress(
    val isRunning: Boolean = false,
    val currentPhase: String = "Mengompresi foto...",
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentFileName: String = "",
    val completedOriginalBytes: Long = 0L,
    val completedCompressedBytes: Long = 0L,
    val failedCount: Int = 0,
    val isUploadingToDrive: Boolean = false,
    val driveUploadedCount: Int = 0,
    val driveTotalCount: Int = 0,
    val driveCurrentBatch: Int = 0,
    val driveTotalBatches: Int = 0
) {
    val compressPercent: Int
        get() = if (totalCount > 0) ((currentIndex * 100f) / totalCount).roundToIntClamped() else 0

    val drivePercent: Int
        get() = if (driveTotalCount > 0) ((driveUploadedCount * 100f) / driveTotalCount).roundToIntClamped() else 0

    private fun Float.roundToIntClamped(): Int = kotlin.math.round(this).toInt().coerceIn(0, 100)
}

data class OutputFolderInfo(
    val treeUri: Uri,
    val displayName: String
)
