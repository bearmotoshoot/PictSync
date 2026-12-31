package com.example.engine

import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class BurstFrameEntry(
    val outputName: String,
    val frameIndex: Int,
    val frameTotal: Int,
    val captureEpochMs: Long?,
    val deltaFromPreviousSec: Long?,
    val burstContextText: String?
)

object ExifBinaryHelper {

    private val EXIF_HEADER = byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0)
    private val RIFF_MAGIC = byteArrayOf('R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte())
    private val WEBP_MAGIC = byteArrayOf('W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte())
    private val CHUNK_VP8X = byteArrayOf('V'.code.toByte(), 'P'.code.toByte(), '8'.code.toByte(), 'X'.code.toByte())
    private val CHUNK_EXIF = byteArrayOf('E'.code.toByte(), 'X'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte())
    private val CHUNK_ICCP = byteArrayOf('I'.code.toByte(), 'C'.code.toByte(), 'C'.code.toByte(), 'P'.code.toByte())
    private val CHUNK_ALPH = byteArrayOf('A'.code.toByte(), 'L'.code.toByte(), 'P'.code.toByte(), 'H'.code.toByte())
    private val CHUNK_ANIM = byteArrayOf('A'.code.toByte(), 'N'.code.toByte(), 'I'.code.toByte(), 'M'.code.toByte())
    private val CHUNK_XMP = byteArrayOf('X'.code.toByte(), 'M'.code.toByte(), 'P'.code.toByte(), ' '.code.toByte())

    private const val TAG_NEW_SUBFILE_TYPE = 0x00FE
    private const val TAG_SUBFILE_TYPE = 0x00FF
    private const val TAG_STRIP_OFFSETS = 0x0111
    private const val TAG_STRIP_BYTE_COUNTS = 0x0117
    private const val TAG_JPEG_INTERCHANGE_FORMAT = 0x0201
    private const val TAG_JPEG_INTERCHANGE_FORMAT_LENGTH = 0x0202
    private const val TAG_EXIF_IFD_POINTER = 0x8769
    private const val TAG_GPS_IFD_POINTER = 0x8825
    private const val TAG_INTEROP_IFD_POINTER = 0xA005

    private val THUMBNAIL_TAG_IDS = setOf(
        TAG_NEW_SUBFILE_TYPE,
        TAG_SUBFILE_TYPE,
        TAG_STRIP_OFFSETS,
        TAG_STRIP_BYTE_COUNTS,
        TAG_JPEG_INTERCHANGE_FORMAT,
        TAG_JPEG_INTERCHANGE_FORMAT_LENGTH
    )

    private val SUB_IFD_POINTER_TAGS = setOf(
        TAG_EXIF_IFD_POINTER,
        TAG_GPS_IFD_POINTER,
        TAG_INTEROP_IFD_POINTER
    )

    private const val VP8X_FLAG_ICCP = 0x20
    private const val VP8X_FLAG_ALPHA = 0x10
    private const val VP8X_FLAG_EXIF = 0x08
    private const val VP8X_FLAG_XMP = 0x04
    private const val VP8X_FLAG_ANIM = 0x02

    /**
     * Removes APP13 (Photoshop thumbnail) and rebuilds any APP1 Exif TIFF block without IFD1/thumbnail data.
     * Leaves the JPEG compressed image stream completely untouched.
     */
    fun stripJpegExifThumbnail(jpegBytes: ByteArray): ByteArray {
        if (jpegBytes.size < 4 || jpegBytes[0] != 0xFF.toByte() || jpegBytes[1] != 0xD8.toByte()) {
            return jpegBytes
        }

        val out = ByteArrayOutputStream(jpegBytes.size)
        out.write(0xFF)
        out.write(0xD8)

        var pos = 2
        while (pos < jpegBytes.size) {
            // Find marker prefix 0xFF
            if (jpegBytes[pos] != 0xFF.toByte()) {
                out.write(jpegBytes, pos, jpegBytes.size - pos)
                break
            }
            while (pos < jpegBytes.size && jpegBytes[pos] == 0xFF.toByte()) {
                pos++
            }
            if (pos >= jpegBytes.size) break

            val marker = jpegBytes[pos].toInt() and 0xFF
            pos++

            // SOS (Start of Scan) or EOI: copy rest of stream verbatim
            if (marker == 0xDA || marker == 0xD9) {
                out.write(0xFF)
                out.write(marker)
                if (pos < jpegBytes.size) {
                    out.write(jpegBytes, pos, jpegBytes.size - pos)
                }
                break
            }

            // Standalone markers without length field (TEM, RST0..RST7)
            if (marker == 0x01 || marker in 0xD0..0xD7) {
                out.write(0xFF)
                out.write(marker)
                continue
            }

            if (pos + 2 > jpegBytes.size) {
                // Truncated segment; abort and return original to avoid corruption
                return jpegBytes
            }
            val segLen = readUInt16BE(jpegBytes, pos)
            if (segLen < 2 || pos + segLen > jpegBytes.size) {
                return jpegBytes
            }
            val payloadStart = pos + 2
            val payloadLen = segLen - 2

            // Drop APP13 (Photoshop IRB / thumbnail container)
            if (marker == 0xED) {
                pos += segLen
                continue
            }

            // Rebuild APP1 Exif TIFF without thumbnail/IFD1
            if (marker == 0xE1 && startsWithAt(jpegBytes, payloadStart, payloadLen, EXIF_HEADER)) {
                val tiffStart = payloadStart + EXIF_HEADER.size
                val tiffLen = payloadLen - EXIF_HEADER.size
                if (tiffLen >= 8) {
                    val rawTiff = jpegBytes.copyOfRange(tiffStart, tiffStart + tiffLen)
                    val cleanTiff = stripTiffThumbnail(rawTiff)
                    val newSegLen = 2 + EXIF_HEADER.size + cleanTiff.size
                    if (newSegLen <= 0xFFFF) {
                        out.write(0xFF)
                        out.write(0xE1)
                        writeUInt16BE(out, newSegLen)
                        out.write(EXIF_HEADER)
                        out.write(cleanTiff)
                    } else {
                        out.write(0xFF)
                        out.write(marker)
                        out.write(jpegBytes, pos, segLen)
                    }
                } else {
                    out.write(0xFF)
                    out.write(marker)
                    out.write(jpegBytes, pos, segLen)
                }
            } else {
                out.write(0xFF)
                out.write(marker)
                out.write(jpegBytes, pos, segLen)
            }

            pos += segLen
        }

        return out.toByteArray()
    }

    /**
     * Extracts the raw TIFF EXIF payload (without the 6-byte "Exif\0\0" prefix) from a JPEG's APP1 segment,
     * with any embedded IFD1 thumbnail cleanly stripped.
     */
    fun extractExifTiffFromJpeg(jpegBytes: ByteArray): ByteArray? {
        if (jpegBytes.size < 4 || jpegBytes[0] != 0xFF.toByte() || jpegBytes[1] != 0xD8.toByte()) {
            return null
        }
        var pos = 2
        while (pos < jpegBytes.size) {
            if (jpegBytes[pos] != 0xFF.toByte()) break
            while (pos < jpegBytes.size && jpegBytes[pos] == 0xFF.toByte()) {
                pos++
            }
            if (pos >= jpegBytes.size) break
            val marker = jpegBytes[pos].toInt() and 0xFF
            pos++
            if (marker == 0xDA || marker == 0xD9) break
            if (marker == 0x01 || marker in 0xD0..0xD7) continue
            if (pos + 2 > jpegBytes.size) break
            val segLen = readUInt16BE(jpegBytes, pos)
            if (segLen < 2 || pos + segLen > jpegBytes.size) break

            val payloadStart = pos + 2
            val payloadLen = segLen - 2
            if (marker == 0xE1 && startsWithAt(jpegBytes, payloadStart, payloadLen, EXIF_HEADER)) {
                val tiffStart = payloadStart + EXIF_HEADER.size
                val tiffLen = payloadLen - EXIF_HEADER.size
                if (tiffLen >= 8) {
                    val rawTiff = jpegBytes.copyOfRange(tiffStart, tiffStart + tiffLen)
                    return stripTiffThumbnail(rawTiff)
                }
            }
            pos += segLen
        }
        return null
    }

    /**
     * Compactly rebuilds a TIFF EXIF block keeping IFD0 and its SubIFDs (ExifIFD, GPSInfo, InteropIFD),
     * while removing IFD1 and all thumbnail-only tags/bytes regardless of where the thumbnail sits in the file.
     */
    fun stripTiffThumbnail(tiffBytes: ByteArray): ByteArray {
        if (tiffBytes.size < 8) return tiffBytes
        val littleEndian = when {
            tiffBytes[0] == 'I'.code.toByte() && tiffBytes[1] == 'I'.code.toByte() -> true
            tiffBytes[0] == 'M'.code.toByte() && tiffBytes[1] == 'M'.code.toByte() -> false
            else -> return tiffBytes
        }
        val magic = readUInt16(tiffBytes, 2, littleEndian)
        if (magic != 42) return tiffBytes
        val ifd0Offset = readUInt32(tiffBytes, 4, littleEndian).toInt()
        if (ifd0Offset < 8 || ifd0Offset + 2 > tiffBytes.size) return tiffBytes

        return try {
            val out = ByteArrayOutputStream(minOf(tiffBytes.size, 4096))
            // TIFF header (8 bytes): byte order, magic 42, IFD0 offset = 8
            out.write(tiffBytes, 0, 2)
            writeUInt16(out, 42, littleEndian)
            writeUInt32(out, 8L, littleEndian)

            val visited = mutableSetOf<Int>()
            val builder = TiffRebuilder(tiffBytes, littleEndian, visited)
            val serializedIfd0 = builder.serializeIfd(ifd0Offset, startOffset = 8, isIfd0 = true, depth = 0)
            out.write(serializedIfd0)
            out.toByteArray()
        } catch (_: Exception) {
            tiffBytes
        }
    }

    private class TiffRebuilder(
        private val src: ByteArray,
        private val littleEndian: Boolean,
        private val visited: MutableSet<Int>
    ) {
        private data class ParsedEntry(
            val tag: Int,
            val type: Int,
            val count: Long,
            val rawValueOrOffset: ByteArray,
            val valueOffset: Long
        )

        fun serializeIfd(offset: Int, startOffset: Int, isIfd0: Boolean, depth: Int): ByteArray {
            if (depth > 4 || !visited.add(offset) || offset < 8 || offset + 2 > src.size) {
                return ByteArray(6) // Empty IFD: count=0, nextIFD=0
            }
            val rawCount = readUInt16(src, offset, littleEndian)
            val entries = mutableListOf<ParsedEntry>()
            var entryPos = offset + 2
            for (i in 0 until rawCount) {
                if (entryPos + 12 > src.size) break
                val tag = readUInt16(src, entryPos, littleEndian)
                val type = readUInt16(src, entryPos + 2, littleEndian)
                val count = readUInt32(src, entryPos + 4, littleEndian)
                val rawVal = src.copyOfRange(entryPos + 8, entryPos + 12)
                val valOffset = readUInt32(src, entryPos + 8, littleEndian)
                entryPos += 12

                if (isIfd0 && tag in THUMBNAIL_TAG_IDS) continue
                val typeSize = tiffTypeByteSize(type)
                if (typeSize == 0 || count < 0) continue

                val totalLen = count * typeSize
                if (totalLen > 4L) {
                    if (valOffset < 0L || valOffset + totalLen > src.size.toLong()) continue
                }

                entries.add(ParsedEntry(tag, type, count, rawVal, valOffset))
            }

            // Compute fixed header area size for this IFD
            val ifdHeaderSize = 2 + entries.size * 12 + 4
            val extraOut = ByteArrayOutputStream()
            val headerOut = ByteArrayOutputStream(ifdHeaderSize)
            writeUInt16(headerOut, entries.size, littleEndian)

            for (entry in entries) {
                writeUInt16(headerOut, entry.tag, littleEndian)
                writeUInt16(headerOut, entry.type, littleEndian)
                writeUInt32(headerOut, entry.count, littleEndian)

                val typeSize = tiffTypeByteSize(entry.type)
                val totalLen = entry.count * typeSize

                if (entry.tag in SUB_IFD_POINTER_TAGS && entry.type == 4 && entry.count == 1L) {
                    val subOffset = entry.valueOffset.toInt()
                    if (subOffset >= 8 && subOffset + 2 <= src.size && subOffset !in visited) {
                        alignEven(extraOut, startOffset + ifdHeaderSize)
                        val newSubOffset = startOffset + ifdHeaderSize + extraOut.size()
                        val subBytes = serializeIfd(subOffset, newSubOffset, isIfd0 = false, depth = depth + 1)
                        extraOut.write(subBytes)
                        writeUInt32(headerOut, newSubOffset.toLong(), littleEndian)
                    } else {
                        headerOut.write(entry.rawValueOrOffset)
                    }
                } else if (totalLen <= 4L) {
                    headerOut.write(entry.rawValueOrOffset)
                } else {
                    alignEven(extraOut, startOffset + ifdHeaderSize)
                    val newDataOffset = startOffset + ifdHeaderSize + extraOut.size()
                    extraOut.write(src, entry.valueOffset.toInt(), totalLen.toInt())
                    writeUInt32(headerOut, newDataOffset.toLong(), littleEndian)
                }
            }

            // nextIFDOffset = 0 (unlinks IFD1 / thumbnail IFD)
            writeUInt32(headerOut, 0L, littleEndian)

            val result = ByteArrayOutputStream(headerOut.size() + extraOut.size())
            headerOut.writeTo(result)
            extraOut.writeTo(result)
            return result.toByteArray()
        }

        private fun alignEven(out: ByteArrayOutputStream, baseOffset: Int) {
            if (((baseOffset + out.size()) and 1) != 0) {
                out.write(0)
            }
        }
    }

    /**
     * Injects a raw TIFF EXIF payload (starting with "II" or "MM", NO "Exif\0\0" prefix)
     * into a WebP RIFF container per RFC 9649, upgrading simple VP8/VP8L to VP8X if needed.
     */
    fun injectExifIntoWebp(
        webpBytes: ByteArray,
        rawTiffExif: ByteArray,
        width: Int,
        height: Int
    ): ByteArray {
        if (!isValidWebp(webpBytes) || rawTiffExif.size < 8) return webpBytes
        val cleanExif = stripTiffThumbnail(rawTiffExif)
        if (cleanExif.size < 8) return webpBytes

        var flags = 0
        var canvasWidthMinus1 = (width.coerceAtLeast(1) - 1).coerceIn(0, 0xFFFFFF)
        var canvasHeightMinus1 = (height.coerceAtLeast(1) - 1).coerceIn(0, 0xFFFFFF)

        var iccpChunk: ByteArray? = null
        var animChunk: ByteArray? = null
        var xmpChunk: ByteArray? = null
        val otherChunks = mutableListOf<Pair<ByteArray, ByteArray>>()

        var pos = 12
        while (pos + 8 <= webpBytes.size) {
            val fourCc = webpBytes.copyOfRange(pos, pos + 4)
            val chunkSize = readUInt32LE(webpBytes, pos + 4).toInt()
            if (chunkSize < 0 || pos + 8 + chunkSize > webpBytes.size) {
                return webpBytes
            }
            val payload = webpBytes.copyOfRange(pos + 8, pos + 8 + chunkSize)
            val paddedNext = pos + 8 + chunkSize + (chunkSize and 1)

            when {
                fourCc.contentEquals(CHUNK_VP8X) && payload.size >= 10 -> {
                    flags = payload[0].toInt() and 0xFF
                    val wM1 = (payload[4].toInt() and 0xFF) or
                        ((payload[5].toInt() and 0xFF) shl 8) or
                        ((payload[6].toInt() and 0xFF) shl 16)
                    val hM1 = (payload[7].toInt() and 0xFF) or
                        ((payload[8].toInt() and 0xFF) shl 8) or
                        ((payload[9].toInt() and 0xFF) shl 16)
                    if (wM1 > 0 || width <= 0) canvasWidthMinus1 = wM1
                    if (hM1 > 0 || height <= 0) canvasHeightMinus1 = hM1
                }
                fourCc.contentEquals(CHUNK_EXIF) -> {
                    // Replaced with the newly provided clean EXIF chunk
                }
                fourCc.contentEquals(CHUNK_ICCP) -> {
                    iccpChunk = payload
                    flags = flags or VP8X_FLAG_ICCP
                }
                fourCc.contentEquals(CHUNK_ANIM) -> {
                    animChunk = payload
                    flags = flags or VP8X_FLAG_ANIM
                }
                fourCc.contentEquals(CHUNK_XMP) -> {
                    xmpChunk = payload
                    flags = flags or VP8X_FLAG_XMP
                }
                else -> {
                    if (fourCc.contentEquals(CHUNK_ALPH)) {
                        flags = flags or VP8X_FLAG_ALPHA
                    }
                    otherChunks.add(fourCc to payload)
                }
            }

            pos = paddedNext
        }

        flags = flags or VP8X_FLAG_EXIF

        val body = ByteArrayOutputStream(webpBytes.size + cleanExif.size + 40)
        // 1. VP8X header chunk
        val vp8xPayload = ByteArray(10)
        vp8xPayload[0] = (flags and 0xFF).toByte()
        vp8xPayload[4] = (canvasWidthMinus1 and 0xFF).toByte()
        vp8xPayload[5] = ((canvasWidthMinus1 shr 8) and 0xFF).toByte()
        vp8xPayload[6] = ((canvasWidthMinus1 shr 16) and 0xFF).toByte()
        vp8xPayload[7] = (canvasHeightMinus1 and 0xFF).toByte()
        vp8xPayload[8] = ((canvasHeightMinus1 shr 8) and 0xFF).toByte()
        vp8xPayload[9] = ((canvasHeightMinus1 shr 16) and 0xFF).toByte()
        writeWebpChunk(body, CHUNK_VP8X, vp8xPayload)

        // 2. ICCP
        iccpChunk?.let { writeWebpChunk(body, CHUNK_ICCP, it) }
        // 3. ANIM
        animChunk?.let { writeWebpChunk(body, CHUNK_ANIM, it) }
        // 4. Image/other chunks
        otherChunks.forEach { (cc, payload) -> writeWebpChunk(body, cc, payload) }
        // 5. EXIF (clean, raw TIFF, thumbnail-free)
        writeWebpChunk(body, CHUNK_EXIF, cleanExif)
        // 6. XMP
        xmpChunk?.let { writeWebpChunk(body, CHUNK_XMP, it) }

        val bodyBytes = body.toByteArray()
        val riffSize = 4 + bodyBytes.size // "WEBP" + all chunks
        val out = ByteArrayOutputStream(8 + riffSize)
        out.write(RIFF_MAGIC)
        writeUInt32LE(out, riffSize.toLong())
        out.write(WEBP_MAGIC)
        out.write(bodyBytes)
        return out.toByteArray()
    }

    fun hasWebpExifChunk(webpBytes: ByteArray): Boolean = extractExifFromWebp(webpBytes) != null

    fun extractExifFromWebp(webpBytes: ByteArray): ByteArray? {
        if (!isValidWebp(webpBytes)) return null
        var pos = 12
        while (pos + 8 <= webpBytes.size) {
            val fourCc = webpBytes.copyOfRange(pos, pos + 4)
            val chunkSize = readUInt32LE(webpBytes, pos + 4).toInt()
            if (chunkSize < 0 || pos + 8 + chunkSize > webpBytes.size) return null
            if (fourCc.contentEquals(CHUNK_EXIF)) {
                return webpBytes.copyOfRange(pos + 8, pos + 8 + chunkSize)
            }
            pos += 8 + chunkSize + (chunkSize and 1)
        }
        return null
    }

    fun isValidWebp(bytes: ByteArray): Boolean {
        return bytes.size >= 12 &&
            bytes[0] == RIFF_MAGIC[0] && bytes[1] == RIFF_MAGIC[1] &&
            bytes[2] == RIFF_MAGIC[2] && bytes[3] == RIFF_MAGIC[3] &&
            bytes[8] == WEBP_MAGIC[0] && bytes[9] == WEBP_MAGIC[1] &&
            bytes[10] == WEBP_MAGIC[2] && bytes[11] == WEBP_MAGIC[3]
    }

    fun buildBurstContextText(
        frameIndex: Int,
        frameTotal: Int,
        fileName: String,
        captureEpochMs: Long?,
        deltaFromPreviousSec: Long?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val frameLabel = if (frameTotal > 0 && frameIndex > 0) {
            "Frame $frameIndex/$frameTotal"
        } else {
            "Frame"
        }
        val parts = mutableListOf(frameLabel, fileName)
        if (captureEpochMs != null && captureEpochMs > 0L) {
            val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { this.timeZone = timeZone }
            val timeStr = timeFmt.format(Date(captureEpochMs))
            val deltaStr = when {
                deltaFromPreviousSec == null -> ""
                deltaFromPreviousSec == 0L -> " (burst <1 dtk)"
                deltaFromPreviousSec > 0L -> " (+${deltaFromPreviousSec} dtk)"
                else -> " (${deltaFromPreviousSec} dtk)"
            }
            parts.add("$timeStr$deltaStr")
        }
        return parts.joinToString(" | ")
    }

    fun buildCompactUserComment(
        frameIndex: Int,
        frameTotal: Int,
        captureEpochMs: Long?,
        deltaFromPreviousSec: Long?,
        existingComment: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val segments = mutableListOf<String>()
        if (frameTotal > 0 && frameIndex > 0) {
            segments.add("F$frameIndex/$frameTotal")
        }
        if (captureEpochMs != null && captureEpochMs > 0L) {
            val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { this.timeZone = timeZone }
            segments.add(timeFmt.format(Date(captureEpochMs)))
        }
        if (deltaFromPreviousSec != null) {
            val d = if (deltaFromPreviousSec >= 0L) "+${deltaFromPreviousSec}s" else "${deltaFromPreviousSec}s"
            segments.add(d)
        }
        val burstTag = segments.joinToString(" ").trim()
        val cleanExisting = existingComment?.trim()?.takeIf { it.isNotBlank() }
        return when {
            burstTag.isBlank() -> cleanExisting.orEmpty()
            cleanExisting == null || cleanExisting.contains(burstTag) -> burstTag
            else -> "$burstTag | $cleanExisting"
        }
    }

    fun buildBurstRequestSummary(entries: List<BurstFrameEntry>): String {
        if (entries.isEmpty()) return ""
        return buildString {
            append("Urutan waktu/frame (burst) untuk konsistensi warna & tipe kendaraan antar-frame:")
            entries.forEachIndexed { idx, entry ->
                append('\n')
                val line = entry.burstContextText?.takeIf { it.isNotBlank() }
                    ?: buildBurstContextText(
                        frameIndex = if (entry.frameIndex > 0) entry.frameIndex else idx + 1,
                        frameTotal = if (entry.frameTotal > 0) entry.frameTotal else entries.size,
                        fileName = entry.outputName,
                        captureEpochMs = entry.captureEpochMs,
                        deltaFromPreviousSec = entry.deltaFromPreviousSec
                    )
                append("${idx + 1}. $line")
            }
        }
    }

    private fun writeWebpChunk(out: ByteArrayOutputStream, fourCc: ByteArray, payload: ByteArray) {
        out.write(fourCc)
        writeUInt32LE(out, payload.size.toLong())
        out.write(payload)
        if ((payload.size and 1) != 0) {
            out.write(0)
        }
    }

    private fun startsWithAt(data: ByteArray, offset: Int, availableLen: Int, prefix: ByteArray): Boolean {
        if (availableLen < prefix.size || offset + prefix.size > data.size) return false
        for (i in prefix.indices) {
            if (data[offset + i] != prefix[i]) return false
        }
        return true
    }

    private fun tiffTypeByteSize(type: Int): Int = when (type) {
        1, 2, 6, 7 -> 1 // BYTE, ASCII, SBYTE, UNDEFINED
        3, 8 -> 2       // SHORT, SSHORT
        4, 9, 11 -> 4   // LONG, SLONG, FLOAT
        5, 10, 12 -> 8  // RATIONAL, SRATIONAL, DOUBLE
        else -> 0
    }

    private fun readUInt16BE(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun writeUInt16BE(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun readUInt16(data: ByteArray, offset: Int, littleEndian: Boolean): Int {
        return if (littleEndian) {
            (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
        } else {
            readUInt16BE(data, offset)
        }
    }

    private fun writeUInt16(out: ByteArrayOutputStream, value: Int, littleEndian: Boolean) {
        if (littleEndian) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
        } else {
            writeUInt16BE(out, value)
        }
    }

    private fun readUInt32LE(data: ByteArray, offset: Int): Long {
        return (data[offset].toLong() and 0xFFL) or
            ((data[offset + 1].toLong() and 0xFFL) shl 8) or
            ((data[offset + 2].toLong() and 0xFFL) shl 16) or
            ((data[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun readUInt32BE(data: ByteArray, offset: Int): Long {
        return ((data[offset].toLong() and 0xFFL) shl 24) or
            ((data[offset + 1].toLong() and 0xFFL) shl 16) or
            ((data[offset + 2].toLong() and 0xFFL) shl 8) or
            (data[offset + 3].toLong() and 0xFFL)
    }

    private fun readUInt32(data: ByteArray, offset: Int, littleEndian: Boolean): Long {
        return if (littleEndian) readUInt32LE(data, offset) else readUInt32BE(data, offset)
    }

    private fun writeUInt32LE(out: ByteArrayOutputStream, value: Long) {
        out.write((value and 0xFFL).toInt())
        out.write(((value shr 8) and 0xFFL).toInt())
        out.write(((value shr 16) and 0xFFL).toInt())
        out.write(((value shr 24) and 0xFFL).toInt())
    }

    private fun writeUInt32BE(out: ByteArrayOutputStream, value: Long) {
        out.write(((value shr 24) and 0xFFL).toInt())
        out.write(((value shr 16) and 0xFFL).toInt())
        out.write(((value shr 8) and 0xFFL).toInt())
        out.write((value and 0xFFL).toInt())
    }

    private fun writeUInt32(out: ByteArrayOutputStream, value: Long, littleEndian: Boolean) {
        if (littleEndian) writeUInt32LE(out, value) else writeUInt32BE(out, value)
    }
}
