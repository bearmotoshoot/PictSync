package com.example

import com.example.engine.FormatUtils
import com.example.model.DimensionMode
import com.example.model.ExifDateFormat
import com.example.model.ExifDateSource
import com.example.model.ExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FormatUtilsTest {

    @Test
    fun `calculateTargetDimensions preserves original`() {
        val result = FormatUtils.calculateTargetDimensions(
            sourceWidth = 4000,
            sourceHeight = 3000,
            mode = DimensionMode.ORIGINAL,
            scalePercent = 50,
            maxWidthPx = 1280,
            maxHeightPx = 720
        )
        assertEquals(4000 to 3000, result)
    }

    @Test
    fun `calculateTargetDimensions scales by percentage`() {
        val result = FormatUtils.calculateTargetDimensions(
            sourceWidth = 2000,
            sourceHeight = 1000,
            mode = DimensionMode.PERCENTAGE,
            scalePercent = 50,
            maxWidthPx = 1920,
            maxHeightPx = 1080
        )
        assertEquals(1000 to 500, result)
    }

    @Test
    fun `calculateTargetDimensions fits within max bounds preserving aspect ratio`() {
        val result = FormatUtils.calculateTargetDimensions(
            sourceWidth = 4000,
            sourceHeight = 3000,
            mode = DimensionMode.MAX_BOUNDS,
            scalePercent = 100,
            maxWidthPx = 1920,
            maxHeightPx = 1080
        )
        assertEquals(1440 to 1080, result)
    }

    @Test
    fun `calculateTargetDimensions does not upscale smaller image`() {
        val result = FormatUtils.calculateTargetDimensions(
            sourceWidth = 800,
            sourceHeight = 600,
            mode = DimensionMode.MAX_BOUNDS,
            scalePercent = 100,
            maxWidthPx = 1920,
            maxHeightPx = 1080
        )
        assertEquals(800 to 600, result)
    }

    @Test
    fun `calculateSavingsPercent computes accurate reduction`() {
        assertEquals(90, FormatUtils.calculateSavingsPercent(1_000_000L, 100_000L))
        assertEquals(0, FormatUtils.calculateSavingsPercent(0L, 100_000L))
    }

    @Test
    fun `buildOutputFileName keeps normalized original name with lowercase jpg`() {
        assertEquals("DSC01234.jpg", FormatUtils.buildOutputFileName("DSC01234.JPG"))
        assertEquals("liburan bali.jpg", FormatUtils.buildOutputFileName("liburan   bali.png"))
        assertEquals("ab c.jpg", FormatUtils.buildOutputFileName("a/b\\:*?\"<>| c.HEIC"))
    }

    @Test
    fun `buildOutputFileName ignores legacy false flag and keeps original name`() {
        assertEquals(
            "IMG 2026_Original.jpg",
            FormatUtils.buildOutputFileName("IMG 2026_Original.heic", "jpg", preserveOriginalName = false)
        )
    }

    @Test
    fun `parseExifDateTime parses standard camera EXIF format`() {
        val parsed = FormatUtils.parseExifDateTime("2026:12:05 14:35:10")
        assertNotNull(parsed)
        val roundTrip = FormatUtils.formatExifDateTag(parsed!!)
        assertEquals("2026:12:05 14:35:10", roundTrip)
    }

    @Test
    fun `parseExifDateTime returns null on invalid string`() {
        assertNull(FormatUtils.parseExifDateTime("not-a-date"))
        assertNull(FormatUtils.parseExifDateTime(""))
    }

    @Test
    fun `resolveExifTimestampMs prefers camera original then fallback`() {
        val cameraTime = FormatUtils.parseExifDateTime("2025:08:17 09:30:00")!!
        val metaWithExif = ExifMetadata(dateTimeOriginal = "2025:08:17 09:30:00")
        val resolved = FormatUtils.resolveExifTimestampMs(
            source = ExifDateSource.CAMERA_ORIGINAL,
            metadata = metaWithExif,
            fallbackModifiedMs = 1_700_000_000_000L,
            customEpochMs = 1_600_000_000_000L,
            nowMs = 1_800_000_000_000L
        )
        assertEquals(cameraTime, resolved)

        val resolvedFallback = FormatUtils.resolveExifTimestampMs(
            source = ExifDateSource.CAMERA_ORIGINAL,
            metadata = ExifMetadata(),
            fallbackModifiedMs = 1_700_000_000_000L,
            customEpochMs = 1_600_000_000_000L,
            nowMs = 1_800_000_000_000L
        )
        assertEquals(1_700_000_000_000L, resolvedFallback)

        val resolvedCustom = FormatUtils.resolveExifTimestampMs(
            source = ExifDateSource.CUSTOM,
            metadata = metaWithExif,
            fallbackModifiedMs = 1_700_000_000_000L,
            customEpochMs = 1_600_000_000_000L,
            nowMs = 1_800_000_000_000L
        )
        assertEquals(1_600_000_000_000L, resolvedCustom)
    }

    @Test
    fun `formatWatermarkCameraLine formats camera model aperture and iso`() {
        val meta = ExifMetadata(
            cameraMake = "Sony",
            cameraModel = "ILCE-7C",
            fNumber = "2.8",
            iso = "400"
        )
        assertEquals("Sony ILCE-7C • f/2.8 • ISO 400", FormatUtils.formatWatermarkCameraLine(meta))
    }

    @Test
    fun `formatTimestampForDisplay formats according to pattern`() {
        val epoch = FormatUtils.parseExifDateTime("2026:12:05 14:35:00")!!
        val formatted = FormatUtils.formatTimestampForDisplay(epoch, ExifDateFormat.CLASSIC_SLASH)
        assertEquals("05/12/2026 14:35", formatted)
        assertEquals("05 12 2026", FormatUtils.formatTimestampForDisplay(epoch, ExifDateFormat.DATE_ONLY))
    }

    @Test
    fun `extractFolderIdFromInput parses drive links and folder ids`() {
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            com.example.engine.GoogleDriveUploader.extractFolderIdFromInput(
                "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz?usp=sharing"
            )
        )
        assertEquals(
            "1XyZ9876543210AbCd",
            com.example.engine.GoogleDriveUploader.extractFolderIdFromInput("1XyZ9876543210AbCd")
        )
        assertNull(com.example.engine.GoogleDriveUploader.extractFolderIdFromInput("Foto Liburan"))
    }

    @Test
    fun `formatIsoDateForDisplay formats RFC3339 timestamps`() {
        val formatted = FormatUtils.formatIsoDateForDisplay("2026-12-09T14:25:00Z")
        assertEquals("09 12 2026 • 14:25", formatted)
        assertEquals("-", FormatUtils.formatIsoDateForDisplay(null))
    }

    @Test
    fun `isLikelyNetworkException detects offline and timeout exceptions`() {
        org.junit.Assert.assertTrue(
            com.example.engine.GoogleDriveUploader.isLikelyNetworkException(
                java.net.UnknownHostException("Unable to resolve host")
            )
        )
        org.junit.Assert.assertTrue(
            com.example.engine.GoogleDriveUploader.isLikelyNetworkException(
                java.net.SocketTimeoutException("timeout")
            )
        )
        org.junit.Assert.assertTrue(
            com.example.engine.GoogleDriveUploader.isLikelyNetworkException(
                java.io.IOException("Koneksi internet terputus")
            )
        )
        org.junit.Assert.assertFalse(
            com.example.engine.GoogleDriveUploader.isLikelyNetworkException(
                IllegalStateException("File corrupt")
            )
        )
    }
}
