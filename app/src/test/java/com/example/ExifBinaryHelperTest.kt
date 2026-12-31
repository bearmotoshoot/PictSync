package com.example

import com.example.engine.BurstFrameEntry
import com.example.engine.ExifBinaryHelper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.TimeZone

class ExifBinaryHelperTest {

    @Test
    fun stripJpegExifThumbnail_removesIfd1AndApp13AndPreservesCameraTags() {
        val thumbnailBytes = ByteArray(512) { (it % 251).toByte() }
        val tiff = buildLittleEndianTiffWithThumbnail(
            make = "Sony",
            dateTimeOriginal = "2026:12:19 14:32:01",
            thumbnail = thumbnailBytes,
            thumbnailBeforeExifIfd = false
        )
        val jpeg = buildSyntheticJpeg(
            app1Tiff = tiff,
            includeApp13Photoshop = true
        )

        val stripped = ExifBinaryHelper.stripJpegExifThumbnail(jpeg)

        assertTrue("Output must start with SOI", stripped[0] == 0xFF.toByte() && stripped[1] == 0xD8.toByte())
        assertTrue("Output must end with EOI", stripped[stripped.size - 2] == 0xFF.toByte() && stripped[stripped.size - 1] == 0xD9.toByte())
        assertTrue("Output must be significantly smaller after stripping thumbnail + APP13", stripped.size < jpeg.size - 450)
        assertFalse("APP13 Photoshop segment should be removed", containsMarker(stripped, 0xED))

        val outTiff = ExifBinaryHelper.extractExifTiffFromJpeg(stripped)
        assertNotNull("APP1 EXIF TIFF must remain present", outTiff)
        outTiff!!

        val ifd0Offset = readUInt32LE(outTiff, 4).toInt()
        val ifd0Count = readUInt16LE(outTiff, ifd0Offset)
        val nextIfdOffset = readUInt32LE(outTiff, ifd0Offset + 2 + ifd0Count * 12)
        assertEquals("IFD1 next offset must be zeroed", 0L, nextIfdOffset)

        val makeValue = findAsciiTagInIfd(outTiff, ifd0Offset, 0x010F)
        assertEquals("Sony", makeValue)

        val exifIfdOffset = findLongTagInIfd(outTiff, ifd0Offset, 0x8769)
        assertNotNull("ExifIFD pointer must be preserved", exifIfdOffset)
        val dateVal = findAsciiTagInIfd(outTiff, exifIfdOffset!!.toInt(), 0x9003)
        assertEquals("2026:12:19 14:32:01", dateVal)
    }

    @Test
    fun stripTiffThumbnail_removesThumbnailEvenWhenPlacedBeforeExifIfd() {
        val thumbnailBytes = ByteArray(320) { 0xAB.toByte() }
        val tiff = buildLittleEndianTiffWithThumbnail(
            make = "Canon",
            dateTimeOriginal = "2026:12:19 08:15:44",
            thumbnail = thumbnailBytes,
            thumbnailBeforeExifIfd = true
        )

        val cleanTiff = ExifBinaryHelper.stripTiffThumbnail(tiff)
        assertTrue("Compact rebuild must remove embedded thumbnail placed before ExifIFD", cleanTiff.size < tiff.size - 280)

        val ifd0Offset = readUInt32LE(cleanTiff, 4).toInt()
        assertEquals("Canon", findAsciiTagInIfd(cleanTiff, ifd0Offset, 0x010F))
        val exifIfdOffset = findLongTagInIfd(cleanTiff, ifd0Offset, 0x8769)
        assertNotNull(exifIfdOffset)
        assertEquals("2026:12:19 08:15:44", findAsciiTagInIfd(cleanTiff, exifIfdOffset!!.toInt(), 0x9003))
    }

    @Test
    fun injectExifIntoWebp_upgradesVp8ToVp8xWithOddExifPadding() {
        val vp8Payload = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val simpleWebp = buildWebp(listOf("VP8 " to vp8Payload))
        assertFalse(ExifBinaryHelper.hasWebpExifChunk(simpleWebp))

        // Construct odd-length raw TIFF (header + empty IFD + 1 trailing byte ignored/preserved)
        val rawTiff = byteArrayOf(
            'I'.code.toByte(), 'I'.code.toByte(), 42, 0,
            8, 0, 0, 0,
            0, 0, 0, 0, 0, 0
        )

        val withExif = ExifBinaryHelper.injectExifIntoWebp(simpleWebp, rawTiff, width = 768, height = 512)
        assertTrue(ExifBinaryHelper.isValidWebp(withExif))
        assertEquals((withExif.size - 8).toLong(), readUInt32LE(withExif, 4))

        // First chunk must be VP8X with EXIF bit (0x08) and canvas (767, 511)
        assertEquals("VP8X", String(withExif, 12, 4))
        val vp8xFlags = withExif[20].toInt() and 0xFF
        assertTrue("VP8X EXIF flag must be set", (vp8xFlags and 0x08) != 0)
        val wMinus1 = (withExif[24].toInt() and 0xFF) or ((withExif[25].toInt() and 0xFF) shl 8) or ((withExif[26].toInt() and 0xFF) shl 16)
        val hMinus1 = (withExif[27].toInt() and 0xFF) or ((withExif[28].toInt() and 0xFF) shl 8) or ((withExif[29].toInt() and 0xFF) shl 16)
        assertEquals(767, wMinus1)
        assertEquals(511, hMinus1)

        val extracted = ExifBinaryHelper.extractExifFromWebp(withExif)
        assertNotNull(extracted)
        assertArrayEquals(rawTiff, extracted)
    }

    @Test
    fun injectExifIntoWebp_existingVp8xPreservesFlagsAndReplacesOldExif() {
        val vp8xPayload = ByteArray(10).apply {
            this[0] = (0x20 or 0x08 or 0x04).toByte() // ICCP + EXIF + XMP
            this[4] = (767 and 0xFF).toByte()
            this[5] = ((767 shr 8) and 0xFF).toByte()
            this[7] = (767 and 0xFF).toByte()
            this[8] = ((767 shr 8) and 0xFF).toByte()
        }
        val oldExif = byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0, 42, 0, 0, 0, 8, 0, 0, 0, 0, 0, 0)
        val newExif = buildLittleEndianTiffWithThumbnail("Nikon", "2026:12:19 10:00:00", ByteArray(0), false)
        val webp = buildWebp(
            listOf(
                "VP8X" to vp8xPayload,
                "ICCP" to byteArrayOf(11, 22, 33, 44),
                "VP8 " to byteArrayOf(5, 6, 7, 8),
                "EXIF" to oldExif,
                "XMP " to byteArrayOf('<'.code.toByte(), 'x'.code.toByte(), '>'.code.toByte())
            )
        )

        val updated = ExifBinaryHelper.injectExifIntoWebp(webp, newExif, width = 768, height = 768)
        assertEquals((updated.size - 8).toLong(), readUInt32LE(updated, 4))

        val flags = updated[20].toInt() and 0xFF
        assertTrue("ICCP flag preserved", (flags and 0x20) != 0)
        assertTrue("EXIF flag set", (flags and 0x08) != 0)
        assertTrue("XMP flag preserved", (flags and 0x04) != 0)
        assertEquals("Only one EXIF chunk allowed", 1, countChunks(updated, "EXIF"))

        val extracted = ExifBinaryHelper.extractExifFromWebp(updated)
        assertNotNull(extracted)
        assertEquals("Nikon", findAsciiTagInIfd(extracted!!, 8, 0x010F))
    }

    @Test
    fun extractExifFromWebp_returnsNullForInvalidBytes() {
        assertNull(ExifBinaryHelper.extractExifFromWebp(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun buildBurstContextText_andSummary_formatsSequenceAndIntervals() {
        val utc = TimeZone.getTimeZone("UTC")
        val baseMs = 1_766_154_721_000L // arbitrary epoch
        val line1 = ExifBinaryHelper.buildBurstContextText(1, 3, "motor_01.webp", baseMs, null, utc)
        val line2 = ExifBinaryHelper.buildBurstContextText(2, 3, "motor_02.webp", baseMs + 2000L, 2L, utc)
        val line3 = ExifBinaryHelper.buildBurstContextText(3, 3, "motor_03.webp", baseMs + 3000L, 1L, utc)

        assertTrue(line1.startsWith("Frame 1/3 | motor_01.webp | "))
        assertFalse(line1.contains("dtk"))
        assertTrue(line2.endsWith("(+2 dtk)"))
        assertTrue(line3.endsWith("(+1 dtk)"))

        val comment = ExifBinaryHelper.buildCompactUserComment(2, 3, baseMs + 2000L, 2L, "Burst", utc)
        assertTrue(comment.startsWith("F2/3 "))
        assertTrue(comment.contains("+2s"))
        assertTrue(comment.endsWith("| Burst"))

        val summary = ExifBinaryHelper.buildBurstRequestSummary(
            listOf(
                BurstFrameEntry("motor_01.webp", 1, 3, baseMs, null, line1),
                BurstFrameEntry("motor_02.webp", 2, 3, baseMs + 2000L, 2L, line2),
                BurstFrameEntry("motor_03.webp", 3, 3, baseMs + 3000L, 1L, line3)
            )
        )
        assertTrue(summary.contains("1. $line1"))
        assertTrue(summary.contains("2. $line2"))
        assertTrue(summary.contains("3. $line3"))
    }

    // --- Helpers for constructing binary fixtures ---

    private fun buildSyntheticJpeg(app1Tiff: ByteArray, includeApp13Photoshop: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF)
        out.write(0xD8)

        // APP1 Exif
        val app1Payload = byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0) + app1Tiff
        out.write(0xFF)
        out.write(0xE1)
        writeUInt16BE(out, app1Payload.size + 2)
        out.write(app1Payload)

        if (includeApp13Photoshop) {
            val irb = ByteArray(100) { 0x33 }
            out.write(0xFF)
            out.write(0xED)
            writeUInt16BE(out, irb.size + 2)
            out.write(irb)
        }

        // SOS + dummy scan + EOI
        out.write(0xFF)
        out.write(0xDA)
        out.write(byteArrayOf(0x00, 0x04, 0x00, 0x00))
        out.write(byteArrayOf(0x12, 0x34, 0x56))
        out.write(0xFF)
        out.write(0xD9)
        return out.toByteArray()
    }

    private fun buildLittleEndianTiffWithThumbnail(
        make: String,
        dateTimeOriginal: String,
        thumbnail: ByteArray,
        thumbnailBeforeExifIfd: Boolean
    ): ByteArray {
        val makeBytes = (make + "\u0000").toByteArray(Charsets.US_ASCII)
        val dateBytes = (dateTimeOriginal + "\u0000").toByteArray(Charsets.US_ASCII)

        val headerSize = 8
        val ifd0Offset = headerSize
        val ifd0Size = 2 + 2 * 12 + 4 // Make + ExifIFD pointer
        val afterIfd0 = ifd0Offset + ifd0Size

        val makeOffset = afterIfd0
        val afterMake = makeOffset + makeBytes.size + (makeBytes.size and 1)

        val thumbOffset: Int
        val exifIfdOffset: Int
        val dateOffset: Int
        val ifd1Offset: Int

        val hasThumb = thumbnail.isNotEmpty()
        val ifd1Size = if (hasThumb) 2 + 2 * 12 + 4 else 0
        val exifIfdSize = 2 + 1 * 12 + 4

        if (thumbnailBeforeExifIfd && hasThumb) {
            thumbOffset = afterMake
            exifIfdOffset = thumbOffset + thumbnail.size + (thumbnail.size and 1)
            dateOffset = exifIfdOffset + exifIfdSize
            ifd1Offset = dateOffset + dateBytes.size + (dateBytes.size and 1)
        } else {
            exifIfdOffset = afterMake
            dateOffset = exifIfdOffset + exifIfdSize
            val afterDate = dateOffset + dateBytes.size + (dateBytes.size and 1)
            ifd1Offset = if (hasThumb) afterDate else 0
            thumbOffset = if (hasThumb) afterDate + ifd1Size else 0
        }

        val totalSize = maxOf(
            dateOffset + dateBytes.size,
            if (hasThumb) thumbOffset + thumbnail.size else 0,
            if (hasThumb) ifd1Offset + ifd1Size else 0
        ) + 2
        val buf = ByteArray(totalSize)

        // Header
        buf[0] = 'I'.code.toByte()
        buf[1] = 'I'.code.toByte()
        putUInt16LE(buf, 2, 42)
        putUInt32LE(buf, 4, ifd0Offset.toLong())

        // IFD0: 2 entries (Make=0x010F, ExifIFD=0x8769)
        putUInt16LE(buf, ifd0Offset, 2)
        var p = ifd0Offset + 2
        putUInt16LE(buf, p, 0x010F); putUInt16LE(buf, p + 2, 2); putUInt32LE(buf, p + 4, makeBytes.size.toLong()); putUInt32LE(buf, p + 8, makeOffset.toLong())
        p += 12
        putUInt16LE(buf, p, 0x8769); putUInt16LE(buf, p + 2, 4); putUInt32LE(buf, p + 4, 1L); putUInt32LE(buf, p + 8, exifIfdOffset.toLong())
        p += 12
        putUInt32LE(buf, p, if (hasThumb) ifd1Offset.toLong() else 0L)

        // Make bytes
        makeBytes.copyInto(buf, makeOffset)

        // ExifIFD: 1 entry (DateTimeOriginal=0x9003)
        putUInt16LE(buf, exifIfdOffset, 1)
        val ep = exifIfdOffset + 2
        putUInt16LE(buf, ep, 0x9003); putUInt16LE(buf, ep + 2, 2); putUInt32LE(buf, ep + 4, dateBytes.size.toLong()); putUInt32LE(buf, ep + 8, dateOffset.toLong())
        putUInt32LE(buf, ep + 12, 0L)
        dateBytes.copyInto(buf, dateOffset)

        // IFD1: JPEGInterchangeFormat=0x0201, JPEGInterchangeFormatLength=0x0202
        if (hasThumb) {
            putUInt16LE(buf, ifd1Offset, 2)
            var t = ifd1Offset + 2
            putUInt16LE(buf, t, 0x0201); putUInt16LE(buf, t + 2, 4); putUInt32LE(buf, t + 4, 1L); putUInt32LE(buf, t + 8, thumbOffset.toLong())
            t += 12
            putUInt16LE(buf, t, 0x0202); putUInt16LE(buf, t + 2, 4); putUInt32LE(buf, t + 4, 1L); putUInt32LE(buf, t + 8, thumbnail.size.toLong())
            t += 12
            putUInt32LE(buf, t, 0L)
            thumbnail.copyInto(buf, thumbOffset)
        }

        return buf
    }

    private fun buildWebp(chunks: List<Pair<String, ByteArray>>): ByteArray {
        val body = ByteArrayOutputStream()
        chunks.forEach { (cc, payload) ->
            body.write(cc.toByteArray(Charsets.US_ASCII))
            writeUInt32LE(body, payload.size.toLong())
            body.write(payload)
            if ((payload.size and 1) != 0) body.write(0)
        }
        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeUInt32LE(out, (4 + bodyBytes.size).toLong())
        out.write("WEBP".toByteArray(Charsets.US_ASCII))
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun countChunks(webp: ByteArray, targetFourCc: String): Int {
        var count = 0
        var pos = 12
        while (pos + 8 <= webp.size) {
            val cc = String(webp, pos, 4)
            val size = readUInt32LE(webp, pos + 4).toInt()
            if (cc == targetFourCc) count++
            pos += 8 + size + (size and 1)
        }
        return count
    }

    private fun containsMarker(jpeg: ByteArray, targetMarker: Int): Boolean {
        var pos = 2
        while (pos + 1 < jpeg.size) {
            if (jpeg[pos] != 0xFF.toByte()) break
            val marker = jpeg[pos + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) break
            if (marker == targetMarker) return true
            val len = ((jpeg[pos + 2].toInt() and 0xFF) shl 8) or (jpeg[pos + 3].toInt() and 0xFF)
            pos += 2 + len
        }
        return false
    }

    private fun findAsciiTagInIfd(tiff: ByteArray, ifdOffset: Int, tagId: Int): String? {
        val count = readUInt16LE(tiff, ifdOffset)
        var p = ifdOffset + 2
        repeat(count) {
            val tag = readUInt16LE(tiff, p)
            val len = readUInt32LE(tiff, p + 4).toInt()
            if (tag == tagId) {
                val dataOffset = if (len <= 4) p + 8 else readUInt32LE(tiff, p + 8).toInt()
                return String(tiff, dataOffset, len, Charsets.US_ASCII).trimEnd('\u0000')
            }
            p += 12
        }
        return null
    }

    private fun findLongTagInIfd(tiff: ByteArray, ifdOffset: Int, tagId: Int): Long? {
        val count = readUInt16LE(tiff, ifdOffset)
        var p = ifdOffset + 2
        repeat(count) {
            val tag = readUInt16LE(tiff, p)
            if (tag == tagId) return readUInt32LE(tiff, p + 8)
            p += 12
        }
        return null
    }

    private fun readUInt16LE(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

    private fun readUInt32LE(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFFL) or
            ((data[offset + 1].toLong() and 0xFFL) shl 8) or
            ((data[offset + 2].toLong() and 0xFFL) shl 16) or
            ((data[offset + 3].toLong() and 0xFFL) shl 24)

    private fun putUInt16LE(data: ByteArray, offset: Int, value: Int) {
        data[offset] = (value and 0xFF).toByte()
        data[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun putUInt32LE(data: ByteArray, offset: Int, value: Long) {
        data[offset] = (value and 0xFFL).toByte()
        data[offset + 1] = ((value shr 8) and 0xFFL).toByte()
        data[offset + 2] = ((value shr 16) and 0xFFL).toByte()
        data[offset + 3] = ((value shr 24) and 0xFFL).toByte()
    }

    private fun writeUInt16BE(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeUInt32LE(out: ByteArrayOutputStream, value: Long) {
        out.write((value and 0xFFL).toInt())
        out.write(((value shr 8) and 0xFFL).toInt())
        out.write(((value shr 16) and 0xFFL).toInt())
        out.write(((value shr 24) and 0xFFL).toInt())
    }
}
