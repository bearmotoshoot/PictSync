package com.example

import com.example.engine.FormatUtils
import com.example.engine.GoogleDriveUploader
import com.example.engine.ManifestEntry
import com.example.engine.ManifestExporter
import com.example.model.DimensionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.TimeZone

class PipelineUtilsTest {

    @Test
    fun boundingBox_3by2_and_2by3_fitInside1152x768() {
        assertEquals(
            1152 to 768,
            FormatUtils.calculateBoundingBoxDimensions(6000, 4000, longSideMax = 1152, shortSideMax = 768)
        )
        assertEquals(
            768 to 1152,
            FormatUtils.calculateBoundingBoxDimensions(4000, 6000, longSideMax = 1152, shortSideMax = 768)
        )
    }

    @Test
    fun boundingBox_cropRatios_shortSideNeverExceeds768() {
        assertEquals(1024 to 768, FormatUtils.calculateBoundingBoxDimensions(4000, 3000))
        assertEquals(768 to 1024, FormatUtils.calculateBoundingBoxDimensions(3000, 4000))
        assertEquals(768 to 960, FormatUtils.calculateBoundingBoxDimensions(4000, 5000))
        assertEquals(960 to 768, FormatUtils.calculateBoundingBoxDimensions(5000, 4000))
        assertEquals(768 to 768, FormatUtils.calculateBoundingBoxDimensions(2000, 2000))
    }

    @Test
    fun boundingBox_smallerImage_doesNotUpscale() {
        assertEquals(600 to 400, FormatUtils.calculateBoundingBoxDimensions(600, 400))
        assertEquals(400 to 600, FormatUtils.calculateBoundingBoxDimensions(400, 600))
    }

    @Test
    fun targetDimensions_retryMode1280_scalesTo1280x853() {
        assertEquals(
            1280 to 853,
            FormatUtils.calculateTargetDimensions(
                sourceWidth = 6000,
                sourceHeight = 4000,
                mode = DimensionMode.BOUNDING_BOX,
                scalePercent = 100,
                maxWidthPx = 1152,
                maxHeightPx = 768,
                retryMode1280 = true
            )
        )
        assertEquals(
            853 to 1280,
            FormatUtils.calculateTargetDimensions(
                sourceWidth = 4000,
                sourceHeight = 6000,
                mode = DimensionMode.BOUNDING_BOX,
                scalePercent = 100,
                maxWidthPx = 1152,
                maxHeightPx = 768,
                retryMode1280 = true
            )
        )
    }

    @Test
    fun originalBaseNameAndSessionId_followNewContract() {
        assertEquals("DSC01234", FormatUtils.normalizeOriginalBaseName("DSC01234.JPG"))
        assertEquals("motor burst", FormatUtils.normalizeOriginalBaseName("  motor:/*?\"<>|   burst.JPEG "))
        assertEquals("DSC01234.jpg", FormatUtils.buildOutputFileName("DSC01234.JPG"))

        val utc = TimeZone.getTimeZone("UTC")
        // 2026-01-15 10:20:30 UTC
        val epochMs = 1768472430000L
        assertEquals("session_15-01-2026_1020", FormatUtils.buildSessionId(epochMs, utc))
    }

    @Test
    fun burstSortKey_ordersBySubSecond() {
        val a = FormatUtils.buildBurstSortKey("2026:01:15 10:20:30", "08", null)
        val b = FormatUtils.buildBurstSortKey("2026:01:15 10:20:30", "125", null)
        val c = FormatUtils.buildBurstSortKey("2026:01:15 10:20:30", "5", null)
        assertTrue(a.first == b.first && b.first == c.first)
        assertTrue(a.second < b.second)
        assertTrue(b.second < c.second)
    }

    @Test
    fun computeSha256Hash12_isDeterministicAnd12HexChars() {
        val bytes = "fotopress-sample-payload".toByteArray(Charsets.UTF_8)
        val h1 = FormatUtils.computeSha256Hash12(ByteArrayInputStream(bytes))
        val h2 = FormatUtils.computeSha256Hash12(ByteArrayInputStream(bytes))
        assertEquals(h1, h2)
        assertEquals(12, h1.length)
        assertTrue(h1.matches(Regex("^[0-9a-f]{12}$")))
    }

    @Test
    fun driveRetryLogic_classifiesHttpCodesAndBackoffDelays() {
        assertTrue(GoogleDriveUploader.isRetryableHttpCode(429))
        assertTrue(GoogleDriveUploader.isRetryableHttpCode(500))
        assertTrue(GoogleDriveUploader.isRetryableHttpCode(503))
        assertFalse(GoogleDriveUploader.isRetryableHttpCode(400))
        assertFalse(GoogleDriveUploader.isRetryableHttpCode(401))
        assertFalse(GoogleDriveUploader.isRetryableHttpCode(403))
        assertFalse(GoogleDriveUploader.isRetryableHttpCode(404))

        assertEquals(2_000L, GoogleDriveUploader.retryDelayForAttempt(1))
        assertEquals(5_000L, GoogleDriveUploader.retryDelayForAttempt(2))
        assertEquals(15_000L, GoogleDriveUploader.retryDelayForAttempt(3))
        assertEquals(15_000L, GoogleDriveUploader.retryDelayForAttempt(4))
        assertEquals(15_000L, GoogleDriveUploader.retryDelayForAttempt(5))
    }

    @Test
    fun manifest_detectsNameCollisionAndSortsByCaptureTimeNotFilename() {
        val entries = listOf(
            ManifestEntry(
                origFileName = "DSC00001.jpg",
                driveFileId = "drv_late",
                hash12 = "222222222222",
                dateTimeOriginal = "2026:01:15 10:20:31",
                subSecTimeOriginal = "05",
                status = "done"
            ),
            ManifestEntry(
                origFileName = "DSC09999.jpg",
                driveFileId = "drv_first",
                hash12 = "111111111111",
                dateTimeOriginal = "2026:01:15 10:20:30",
                subSecTimeOriginal = "12",
                status = "done"
            ),
            ManifestEntry(
                origFileName = "DSC00001.jpg",
                driveFileId = "drv_mid",
                hash12 = "333333333333",
                dateTimeOriginal = "2026:01:15 10:20:30",
                subSecTimeOriginal = "85",
                status = "done"
            )
        )

        val ordered = ManifestExporter.sortAndMarkCollisions(entries)
        assertEquals(listOf("111111111111", "333333333333", "222222222222"), ordered.map { it.hash12 })
        assertFalse(ordered[0].nameCollision)
        assertTrue(ordered[1].nameCollision)
        assertTrue(ordered[2].nameCollision)
    }

    @Test
    fun manifestCsv_writesNewHeaderAndFields() {
        val csv = ManifestExporter.toCsvString(
            listOf(
                ManifestEntry(
                    origFileName = "DSC01234.jpg",
                    driveFileId = "drv123",
                    hash12 = "abcdef012345",
                    dateTimeOriginal = "2026:01:15 10:20:30",
                    subSecTimeOriginal = "45",
                    status = "done"
                )
            )
        )
        val lines = csv.trim().lines()
        assertEquals(
            "origFileName,driveFileId,hash12,dateTimeOriginal,subSecTimeOriginal,nameCollision,status",
            lines[0]
        )
        assertEquals(
            "DSC01234.jpg,drv123,abcdef012345,2026:01:15 10:20:30,45,false,done",
            lines[1]
        )
    }
}
