package com.example.engine

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppThemeChoice
import com.example.model.CompressionConfig
import com.example.model.DimensionMode
import com.example.model.ExifDateFormat
import com.example.model.ExifDateSource
import com.example.model.LoopWatermarkAngle
import com.example.model.LoopWatermarkDensity
import com.example.model.OutputFolderInfo
import com.example.model.OutputFormat
import com.example.model.SaveDestination
import com.example.model.SavedStudioPreset
import com.example.model.WatermarkConfig
import com.example.model.WatermarkPosition
import com.example.model.WatermarkType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.studioDataStore by preferencesDataStore(name = "fotopress_presets")

data class StoredStudioPrefs(
    val compression: CompressionConfig,
    val watermark: WatermarkConfig,
    val savedPresets: List<SavedStudioPreset>,
    val saveDestination: SaveDestination = SaveDestination.GALLERY,
    val customOutputFolder: OutputFolderInfo? = null
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val QUALITY = intPreferencesKey("quality")
        val FORMAT = stringPreferencesKey("format")
        val DIMENSION_MODE = stringPreferencesKey("dimension_mode")
        val SCALE_PERCENT = intPreferencesKey("scale_percent")
        val MAX_WIDTH = intPreferencesKey("max_width")
        val MAX_HEIGHT = intPreferencesKey("max_height")
        val RETRY_MODE_1280 = booleanPreferencesKey("retry_mode_1280")
        val TARGET_KB_ENABLED = booleanPreferencesKey("target_kb_enabled")
        val TARGET_KB = intPreferencesKey("target_kb")
        val PRESERVE_CAMERA_EXIF = booleanPreferencesKey("preserve_camera_exif")
        val STRIP_GPS = booleanPreferencesKey("strip_gps")
        val AUTO_DELETE_CACHE = booleanPreferencesKey("auto_delete_cache")
        val WIFI_ONLY_UPLOAD = booleanPreferencesKey("wifi_only_upload")
        val PRESERVE_ORIGINAL_FILE_NAME = booleanPreferencesKey("preserve_original_file_name")
        val COMP_EXIF_DATE_SOURCE = stringPreferencesKey("comp_exif_date_source")
        val COMP_CUSTOM_EXIF_MS = longPreferencesKey("comp_custom_exif_ms")
        val CUSTOM_FOLDER_NAME = stringPreferencesKey("custom_folder_name")
        val UPLOAD_TO_GOOGLE_DRIVE = booleanPreferencesKey("upload_to_google_drive")
        val GOOGLE_DRIVE_FOLDER_ID = stringPreferencesKey("google_drive_folder_id")
        val GOOGLE_DRIVE_FOLDER_NAME = stringPreferencesKey("google_drive_folder_name")
        val GOOGLE_DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("google_drive_account_email")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val SKIP_ALREADY_SMALL = booleanPreferencesKey("skip_already_small")

        val WM_ENABLED = booleanPreferencesKey("wm_enabled")
        val WM_TYPE = stringPreferencesKey("wm_type")
        val WM_TEXT = stringPreferencesKey("wm_text")
        val WM_COLOR = intPreferencesKey("wm_color")
        val WM_BOLD = booleanPreferencesKey("wm_bold")
        val WM_SHADOW = booleanPreferencesKey("wm_shadow")
        val WM_ADAPTIVE_CONTRAST = booleanPreferencesKey("wm_adaptive_contrast")
        val WM_IMAGE_URI = stringPreferencesKey("wm_image_uri")
        val WM_IMAGE_NAME = stringPreferencesKey("wm_image_name")
        val WM_SIZE = floatPreferencesKey("wm_size")
        val WM_OPACITY = floatPreferencesKey("wm_opacity")
        val WM_POSITION = stringPreferencesKey("wm_position")
        val WM_POS_X = floatPreferencesKey("wm_pos_x")
        val WM_POS_Y = floatPreferencesKey("wm_pos_y")
        val WM_MARGIN = floatPreferencesKey("wm_margin")
        val WM_TILED = booleanPreferencesKey("wm_tiled")
        val WM_LOOP_DENSITY = stringPreferencesKey("wm_loop_density")
        val WM_LOOP_ANGLE = stringPreferencesKey("wm_loop_angle")
        val WM_LOOP_ANGLE_DEGREES = floatPreferencesKey("wm_loop_angle_degrees")
        val WM_LOOP_SPACING_X = floatPreferencesKey("wm_loop_spacing_x")
        val WM_LOOP_SPACING_Y = floatPreferencesKey("wm_loop_spacing_y")
        val WM_LOOP_STAGGER = booleanPreferencesKey("wm_loop_stagger")
        val WM_INCLUDE_EXIF_IN_TEXT = booleanPreferencesKey("wm_include_exif_in_text")
        val WM_EXIF_DATE_SOURCE = stringPreferencesKey("wm_exif_date_source")
        val WM_EXIF_DATE_FORMAT = stringPreferencesKey("wm_exif_date_format")
        val WM_CUSTOM_EXIF_MS = longPreferencesKey("wm_custom_exif_ms")
        val WM_INCLUDE_CAMERA_INFO = booleanPreferencesKey("wm_include_camera_info")

        val SAVE_DESTINATION = stringPreferencesKey("save_destination")
        val CUSTOM_OUTPUT_TREE_URI = stringPreferencesKey("custom_output_tree_uri")
        val CUSTOM_OUTPUT_FOLDER_NAME = stringPreferencesKey("custom_output_folder_name")

        val SAVED_PRESETS_JSON = stringPreferencesKey("saved_presets_json")
    }

    suspend fun loadPrefs(): StoredStudioPrefs {
        return context.studioDataStore.data.map { prefs ->
            val now = System.currentTimeMillis()
            val format = enumOrDefault(prefs[Keys.FORMAT], OutputFormat.JPEG)
            val dimMode = enumOrDefault(prefs[Keys.DIMENSION_MODE], DimensionMode.MAX_BOUNDS)
            val compExifSource = enumOrDefault(prefs[Keys.COMP_EXIF_DATE_SOURCE], ExifDateSource.CAMERA_ORIGINAL)
            val themeStyle = enumOrDefault(prefs[Keys.THEME_STYLE], AppThemeChoice.MINIMAL_LIGHT)

            val wmType = enumOrDefault(prefs[Keys.WM_TYPE], WatermarkType.TEXT)
            val wmPos = enumOrDefault(prefs[Keys.WM_POSITION], WatermarkPosition.BOTTOM_RIGHT)
            val wmExifSource = enumOrDefault(prefs[Keys.WM_EXIF_DATE_SOURCE], ExifDateSource.CAMERA_ORIGINAL)
            val wmExifFormat = enumOrDefault(prefs[Keys.WM_EXIF_DATE_FORMAT], ExifDateFormat.DATE_ONLY)

            val compression = CompressionConfig(
                quality = prefs[Keys.QUALITY] ?: 85,
                format = format,
                dimensionMode = dimMode,
                scalePercent = prefs[Keys.SCALE_PERCENT] ?: 75,
                maxWidthPx = prefs[Keys.MAX_WIDTH] ?: 1920,
                maxHeightPx = prefs[Keys.MAX_HEIGHT] ?: 1920,
                retryMode1280 = prefs[Keys.RETRY_MODE_1280] ?: false,
                targetSizeEnabled = prefs[Keys.TARGET_KB_ENABLED] ?: false,
                targetSizeKb = prefs[Keys.TARGET_KB] ?: 200,
                preserveCameraExif = prefs[Keys.PRESERVE_CAMERA_EXIF] ?: true,
                stripGps = prefs[Keys.STRIP_GPS] ?: true,
                autoDeleteCacheAfterUpload = prefs[Keys.AUTO_DELETE_CACHE] ?: true,
                wifiOnlyUpload = prefs[Keys.WIFI_ONLY_UPLOAD] ?: false,
                preserveOriginalFileName = true,
                exifDateSource = compExifSource,
                customExifEpochMs = prefs[Keys.COMP_CUSTOM_EXIF_MS] ?: now,
                customFolderName = prefs[Keys.CUSTOM_FOLDER_NAME] ?: "PictSync",
                uploadToGoogleDrive = prefs[Keys.UPLOAD_TO_GOOGLE_DRIVE] ?: false,
                googleDriveFolderId = prefs[Keys.GOOGLE_DRIVE_FOLDER_ID]?.takeIf { it.isNotBlank() },
                googleDriveFolderName = prefs[Keys.GOOGLE_DRIVE_FOLDER_NAME] ?: "PictSync Drive",
                googleDriveAccountEmail = prefs[Keys.GOOGLE_DRIVE_ACCOUNT_EMAIL],
                themeStyle = themeStyle,
                skipAlreadySmallFiles = prefs[Keys.SKIP_ALREADY_SMALL] ?: false
            )

            val wmLoopDensity = enumOrDefault(prefs[Keys.WM_LOOP_DENSITY], LoopWatermarkDensity.NORMAL)
            val wmLoopAngle = enumOrDefault(prefs[Keys.WM_LOOP_ANGLE], LoopWatermarkAngle.DIAGONAL)

            val watermark = WatermarkConfig(
                enabled = prefs[Keys.WM_ENABLED] ?: false,
                type = wmType,
                text = prefs[Keys.WM_TEXT] ?: "© PictSync",
                textColorArgb = prefs[Keys.WM_COLOR] ?: 0xFFFFFFFF.toInt(),
                textBold = prefs[Keys.WM_BOLD] ?: true,
                textShadow = prefs[Keys.WM_SHADOW] ?: true,
                adaptiveContrast = prefs[Keys.WM_ADAPTIVE_CONTRAST] ?: true,
                imageUri = prefs[Keys.WM_IMAGE_URI]?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
                imageName = prefs[Keys.WM_IMAGE_NAME],
                sizePercent = prefs[Keys.WM_SIZE] ?: 0.14f,
                opacity = prefs[Keys.WM_OPACITY] ?: 0.62f,
                position = wmPos,
                positionX = prefs[Keys.WM_POS_X] ?: (wmPos.col / 2f),
                positionY = prefs[Keys.WM_POS_Y] ?: (wmPos.row / 2f),
                marginPercent = prefs[Keys.WM_MARGIN] ?: 0.045f,
                tiled = prefs[Keys.WM_TILED] ?: false,
                loopDensity = wmLoopDensity,
                loopAngle = wmLoopAngle,
                loopAngleDegrees = prefs[Keys.WM_LOOP_ANGLE_DEGREES] ?: wmLoopAngle.degrees,
                loopSpacingX = prefs[Keys.WM_LOOP_SPACING_X] ?: wmLoopDensity.multiplier,
                loopSpacingY = prefs[Keys.WM_LOOP_SPACING_Y] ?: wmLoopDensity.multiplier,
                loopStagger = prefs[Keys.WM_LOOP_STAGGER] ?: true,
                includeExifDateInText = prefs[Keys.WM_INCLUDE_EXIF_IN_TEXT] ?: false,
                exifDateSource = wmExifSource,
                exifDateFormat = wmExifFormat,
                customExifEpochMs = prefs[Keys.WM_CUSTOM_EXIF_MS] ?: now,
                includeCameraInfo = prefs[Keys.WM_INCLUDE_CAMERA_INFO] ?: false
            )

            val presets = parsePresetsJson(prefs[Keys.SAVED_PRESETS_JSON])
            val saveDestination = enumOrDefault(prefs[Keys.SAVE_DESTINATION], SaveDestination.GALLERY)
            val savedTreeUri = prefs[Keys.CUSTOM_OUTPUT_TREE_URI]?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            val savedFolderName = prefs[Keys.CUSTOM_OUTPUT_FOLDER_NAME]?.takeIf { it.isNotBlank() } ?: "Folder Pilihan"
            val customOutputFolder = savedTreeUri?.let { OutputFolderInfo(treeUri = it, displayName = savedFolderName) }

            StoredStudioPrefs(
                compression = compression,
                watermark = watermark,
                savedPresets = presets,
                saveDestination = saveDestination,
                customOutputFolder = customOutputFolder
            )
        }.first()
    }

    suspend fun saveOutputDestination(
        destination: SaveDestination,
        customOutputFolder: OutputFolderInfo?
    ) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SAVE_DESTINATION] = destination.name
            if (customOutputFolder != null) {
                prefs[Keys.CUSTOM_OUTPUT_TREE_URI] = customOutputFolder.treeUri.toString()
                prefs[Keys.CUSTOM_OUTPUT_FOLDER_NAME] = customOutputFolder.displayName
            } else {
                prefs.remove(Keys.CUSTOM_OUTPUT_TREE_URI)
                prefs.remove(Keys.CUSTOM_OUTPUT_FOLDER_NAME)
            }
        }
    }

    suspend fun saveCompression(config: CompressionConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.QUALITY] = config.quality
            prefs[Keys.FORMAT] = config.format.name
            prefs[Keys.DIMENSION_MODE] = config.dimensionMode.name
            prefs[Keys.SCALE_PERCENT] = config.scalePercent
            prefs[Keys.MAX_WIDTH] = config.maxWidthPx
            prefs[Keys.MAX_HEIGHT] = config.maxHeightPx
            prefs[Keys.RETRY_MODE_1280] = config.retryMode1280
            prefs[Keys.TARGET_KB_ENABLED] = config.targetSizeEnabled
            prefs[Keys.TARGET_KB] = config.targetSizeKb
            prefs[Keys.PRESERVE_CAMERA_EXIF] = config.preserveCameraExif
            prefs[Keys.STRIP_GPS] = config.stripGps
            prefs[Keys.AUTO_DELETE_CACHE] = config.autoDeleteCacheAfterUpload
            prefs[Keys.WIFI_ONLY_UPLOAD] = config.wifiOnlyUpload
            prefs[Keys.PRESERVE_ORIGINAL_FILE_NAME] = true
            prefs[Keys.COMP_EXIF_DATE_SOURCE] = config.exifDateSource.name
            prefs[Keys.COMP_CUSTOM_EXIF_MS] = config.customExifEpochMs
            prefs[Keys.CUSTOM_FOLDER_NAME] = config.customFolderName
            prefs[Keys.UPLOAD_TO_GOOGLE_DRIVE] = config.uploadToGoogleDrive
            if (!config.googleDriveFolderId.isNullOrBlank()) {
                prefs[Keys.GOOGLE_DRIVE_FOLDER_ID] = config.googleDriveFolderId
            } else {
                prefs.remove(Keys.GOOGLE_DRIVE_FOLDER_ID)
            }
            prefs[Keys.GOOGLE_DRIVE_FOLDER_NAME] = config.googleDriveFolderName
            prefs[Keys.THEME_STYLE] = config.themeStyle.name
            prefs[Keys.SKIP_ALREADY_SMALL] = config.skipAlreadySmallFiles
            if (config.googleDriveAccountEmail != null) {
                prefs[Keys.GOOGLE_DRIVE_ACCOUNT_EMAIL] = config.googleDriveAccountEmail
            } else {
                prefs.remove(Keys.GOOGLE_DRIVE_ACCOUNT_EMAIL)
            }
        }
    }

    suspend fun saveWatermark(config: WatermarkConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.WM_ENABLED] = config.enabled
            prefs[Keys.WM_TYPE] = config.type.name
            prefs[Keys.WM_TEXT] = config.text
            prefs[Keys.WM_COLOR] = config.textColorArgb
            prefs[Keys.WM_BOLD] = config.textBold
            prefs[Keys.WM_SHADOW] = config.textShadow
            prefs[Keys.WM_ADAPTIVE_CONTRAST] = config.adaptiveContrast
            prefs[Keys.WM_IMAGE_URI] = config.imageUri?.toString() ?: ""
            if (config.imageName != null) {
                prefs[Keys.WM_IMAGE_NAME] = config.imageName
            } else {
                prefs.remove(Keys.WM_IMAGE_NAME)
            }
            prefs[Keys.WM_SIZE] = config.sizePercent
            prefs[Keys.WM_OPACITY] = config.opacity
            prefs[Keys.WM_POSITION] = config.position.name
            prefs[Keys.WM_POS_X] = config.positionX
            prefs[Keys.WM_POS_Y] = config.positionY
            prefs[Keys.WM_MARGIN] = config.marginPercent
            prefs[Keys.WM_TILED] = config.tiled
            prefs[Keys.WM_LOOP_DENSITY] = config.loopDensity.name
            prefs[Keys.WM_LOOP_ANGLE] = config.loopAngle.name
            prefs[Keys.WM_LOOP_ANGLE_DEGREES] = config.loopAngleDegrees
            prefs[Keys.WM_LOOP_SPACING_X] = config.loopSpacingX
            prefs[Keys.WM_LOOP_SPACING_Y] = config.loopSpacingY
            prefs[Keys.WM_LOOP_STAGGER] = config.loopStagger
            prefs[Keys.WM_INCLUDE_EXIF_IN_TEXT] = config.includeExifDateInText
            prefs[Keys.WM_EXIF_DATE_SOURCE] = config.exifDateSource.name
            prefs[Keys.WM_EXIF_DATE_FORMAT] = config.exifDateFormat.name
            prefs[Keys.WM_CUSTOM_EXIF_MS] = config.customExifEpochMs
            prefs[Keys.WM_INCLUDE_CAMERA_INFO] = config.includeCameraInfo
        }
    }

    suspend fun saveNamedPreset(
        name: String,
        compression: CompressionConfig,
        watermark: WatermarkConfig
    ): List<SavedStudioPreset> {
        val current = loadPrefs().savedPresets
        val newPreset = SavedStudioPreset(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Preset ${current.size + 1}" },
            compression = compression,
            watermark = watermark,
            savedAtMs = System.currentTimeMillis()
        )
        val updated = listOf(newPreset) + current.filterNot {
            it.name.equals(newPreset.name, ignoreCase = true)
        }
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SAVED_PRESETS_JSON] = serializePresetsJson(updated)
        }
        return updated
    }

    suspend fun deleteNamedPreset(presetId: String): List<SavedStudioPreset> {
        val updated = loadPrefs().savedPresets.filterNot { it.id == presetId }
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SAVED_PRESETS_JSON] = serializePresetsJson(updated)
        }
        return updated
    }

    private fun serializePresetsJson(presets: List<SavedStudioPreset>): String {
        val arr = JSONArray()
        presets.forEach { preset ->
            val obj = JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("savedAtMs", preset.savedAtMs)
                put("compression", JSONObject().apply {
                    put("quality", preset.compression.quality)
                    put("format", preset.compression.format.name)
                    put("dimensionMode", preset.compression.dimensionMode.name)
                    put("scalePercent", preset.compression.scalePercent)
                    put("maxWidthPx", preset.compression.maxWidthPx)
                    put("maxHeightPx", preset.compression.maxHeightPx)
                    put("retryMode1280", preset.compression.retryMode1280)
                    put("targetSizeEnabled", preset.compression.targetSizeEnabled)
                    put("targetSizeKb", preset.compression.targetSizeKb)
                    put("preserveCameraExif", preset.compression.preserveCameraExif)
                    put("stripGps", preset.compression.stripGps)
                    put("autoDeleteCacheAfterUpload", preset.compression.autoDeleteCacheAfterUpload)
                    put("wifiOnlyUpload", preset.compression.wifiOnlyUpload)
                    put("preserveOriginalFileName", true)
                    put("exifDateSource", preset.compression.exifDateSource.name)
                    put("customExifEpochMs", preset.compression.customExifEpochMs)
                    put("customFolderName", preset.compression.customFolderName)
                    put("uploadToGoogleDrive", preset.compression.uploadToGoogleDrive)
                    put("googleDriveFolderId", preset.compression.googleDriveFolderId ?: "")
                    put("googleDriveFolderName", preset.compression.googleDriveFolderName)
                    put("googleDriveAccountEmail", preset.compression.googleDriveAccountEmail ?: "")
                    put("themeStyle", preset.compression.themeStyle.name)
                })
                put("watermark", JSONObject().apply {
                    put("enabled", preset.watermark.enabled)
                    put("type", preset.watermark.type.name)
                    put("text", preset.watermark.text)
                    put("textColorArgb", preset.watermark.textColorArgb)
                    put("textBold", preset.watermark.textBold)
                    put("textShadow", preset.watermark.textShadow)
                    put("imageUri", preset.watermark.imageUri?.toString() ?: "")
                    put("imageName", preset.watermark.imageName ?: "")
                    put("sizePercent", preset.watermark.sizePercent.toDouble())
                    put("opacity", preset.watermark.opacity.toDouble())
                    put("position", preset.watermark.position.name)
                    put("positionX", preset.watermark.positionX.toDouble())
                    put("positionY", preset.watermark.positionY.toDouble())
                    put("marginPercent", preset.watermark.marginPercent.toDouble())
                    put("tiled", preset.watermark.tiled)
                    put("loopDensity", preset.watermark.loopDensity.name)
                    put("loopAngle", preset.watermark.loopAngle.name)
                    put("loopAngleDegrees", preset.watermark.loopAngleDegrees.toDouble())
                    put("loopSpacingX", preset.watermark.loopSpacingX.toDouble())
                    put("loopSpacingY", preset.watermark.loopSpacingY.toDouble())
                    put("loopStagger", preset.watermark.loopStagger)
                    put("includeExifDateInText", preset.watermark.includeExifDateInText)
                    put("exifDateSource", preset.watermark.exifDateSource.name)
                    put("exifDateFormat", preset.watermark.exifDateFormat.name)
                    put("customExifEpochMs", preset.watermark.customExifEpochMs)
                    put("includeCameraInfo", preset.watermark.includeCameraInfo)
                })
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parsePresetsJson(raw: String?): List<SavedStudioPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SavedStudioPreset>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val c = obj.getJSONObject("compression")
                val w = obj.getJSONObject("watermark")
                val compression = CompressionConfig(
                    quality = c.optInt("quality", 85),
                    format = enumOrDefault(c.optString("format"), OutputFormat.JPEG),
                    dimensionMode = enumOrDefault(c.optString("dimensionMode"), DimensionMode.BOUNDING_BOX),
                    scalePercent = c.optInt("scalePercent", 75),
                    maxWidthPx = c.optInt("maxWidthPx", 1152),
                    maxHeightPx = c.optInt("maxHeightPx", 768),
                    retryMode1280 = c.optBoolean("retryMode1280", false),
                    targetSizeEnabled = c.optBoolean("targetSizeEnabled", false),
                    targetSizeKb = c.optInt("targetSizeKb", 200),
                    preserveCameraExif = c.optBoolean("preserveCameraExif", true),
                    stripGps = c.optBoolean("stripGps", true),
                    autoDeleteCacheAfterUpload = c.optBoolean("autoDeleteCacheAfterUpload", true),
                    wifiOnlyUpload = c.optBoolean("wifiOnlyUpload", false),
                    preserveOriginalFileName = true,
                    exifDateSource = enumOrDefault(c.optString("exifDateSource"), ExifDateSource.CAMERA_ORIGINAL),
                    customExifEpochMs = c.optLong("customExifEpochMs", System.currentTimeMillis()),
                    customFolderName = c.optString("customFolderName", "PictSync"),
                    uploadToGoogleDrive = c.optBoolean("uploadToGoogleDrive", false),
                    googleDriveFolderId = c.optString("googleDriveFolderId", "").takeIf { it.isNotBlank() },
                    googleDriveFolderName = c.optString("googleDriveFolderName", "PictSync Drive"),
                    googleDriveAccountEmail = c.optString("googleDriveAccountEmail", "").takeIf { it.isNotBlank() },
                    themeStyle = enumOrDefault(c.optString("themeStyle"), AppThemeChoice.CARBON_BLUE)
                )
                val imgUriStr = w.optString("imageUri", "")
                val imgNameStr = w.optString("imageName", "")
                val wmPos = enumOrDefault(w.optString("position"), WatermarkPosition.BOTTOM_RIGHT)
                val watermark = WatermarkConfig(
                    enabled = w.optBoolean("enabled", false),
                    type = enumOrDefault(w.optString("type"), WatermarkType.TEXT),
                    text = w.optString("text", "© PictSync"),
                    textColorArgb = w.optInt("textColorArgb", 0xFFFFFFFF.toInt()),
                    textBold = w.optBoolean("textBold", true),
                    textShadow = w.optBoolean("textShadow", true),
                    imageUri = imgUriStr.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
                    imageName = imgNameStr.takeIf { it.isNotBlank() },
                    sizePercent = w.optDouble("sizePercent", 0.18).toFloat(),
                    opacity = w.optDouble("opacity", 0.75).toFloat(),
                    position = wmPos,
                    positionX = w.optDouble("positionX", (wmPos.col / 2f).toDouble()).toFloat(),
                    positionY = w.optDouble("positionY", (wmPos.row / 2f).toDouble()).toFloat(),
                    marginPercent = w.optDouble("marginPercent", 0.04).toFloat(),
                    tiled = w.optBoolean("tiled", false),
                    loopDensity = enumOrDefault(w.optString("loopDensity"), LoopWatermarkDensity.NORMAL),
                    loopAngle = enumOrDefault(w.optString("loopAngle"), LoopWatermarkAngle.DIAGONAL),
                    loopAngleDegrees = w.optDouble(
                        "loopAngleDegrees",
                        enumOrDefault(w.optString("loopAngle"), LoopWatermarkAngle.DIAGONAL).degrees.toDouble()
                    ).toFloat(),
                    loopSpacingX = w.optDouble(
                        "loopSpacingX",
                        enumOrDefault(w.optString("loopDensity"), LoopWatermarkDensity.NORMAL).multiplier.toDouble()
                    ).toFloat(),
                    loopSpacingY = w.optDouble(
                        "loopSpacingY",
                        enumOrDefault(w.optString("loopDensity"), LoopWatermarkDensity.NORMAL).multiplier.toDouble()
                    ).toFloat(),
                    loopStagger = w.optBoolean("loopStagger", true),
                    includeExifDateInText = w.optBoolean("includeExifDateInText", false),
                    exifDateSource = enumOrDefault(w.optString("exifDateSource"), ExifDateSource.CAMERA_ORIGINAL),
                    exifDateFormat = enumOrDefault(w.optString("exifDateFormat"), ExifDateFormat.DATE_ONLY),
                    customExifEpochMs = w.optLong("customExifEpochMs", System.currentTimeMillis()),
                    includeCameraInfo = w.optBoolean("includeCameraInfo", false)
                )
                list.add(
                    SavedStudioPreset(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        compression = compression,
                        watermark = watermark,
                        savedAtMs = obj.optLong("savedAtMs", System.currentTimeMillis())
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, defaultValue: T): T {
        if (raw.isNullOrBlank()) return defaultValue
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(defaultValue)
    }
}
