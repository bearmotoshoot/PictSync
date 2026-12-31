package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.model.ExifMetadata
import com.example.model.OutputFormat
import com.example.model.SaveDestination
import com.example.model.SourcePhotoItem
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class FolderScanResult(
    val folderName: String,
    val photos: List<SourcePhotoItem>
)

data class SavedOutputInfo(
    val uri: Uri,
    val fileName: String,
    val locationLabel: String
)

class MediaRepository(private val context: Context) {

    fun inspectPhotoUri(uri: Uri): SourcePhotoItem? {
        val resolver = context.contentResolver
        var displayName = "foto_${System.currentTimeMillis()}.jpg"
        var sizeBytes = 0L
        var lastModifiedMs: Long? = null

        try {
            resolver.query(
                uri,
                arrayOf(
                    OpenableColumns.DISPLAY_NAME,
                    OpenableColumns.SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                    if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                        lastModifiedMs = cursor.getLong(modIdx)
                    }
                }
            }
        } catch (_: Exception) {
            try {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        if (sizeBytes <= 0L) {
            try {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) sizeBytes = afd.length
                }
            } catch (_: Exception) {
            }
        }

        val mimeType = resolver.getType(uri) ?: "image/jpeg"
        val (dims, exifMeta) = readDimensionsAndExif(uri)
        val (width, height) = dims
        if (width <= 0 || height <= 0) return null

        return SourcePhotoItem(
            id = uri.toString(),
            uri = uri,
            displayName = displayName,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            mimeType = mimeType,
            exifMetadata = exifMeta,
            lastModifiedMs = lastModifiedMs
        )
    }

    fun scanFolderTree(
        treeUri: Uri,
        includeSubfolders: Boolean
    ): FolderScanResult {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
        }

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val folderName = queryDocumentDisplayName(rootDocUri) ?: "Folder Terpilih"

        val collected = mutableListOf<SourcePhotoItem>()
        val queue = ArrayDeque<String>()
        queue.add(rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        while (queue.isNotEmpty()) {
            val currentDocId = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)

            try {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val docId = if (idCol >= 0) cursor.getString(idCol) else continue
                        val name = if (nameCol >= 0 && !cursor.isNull(nameCol)) cursor.getString(nameCol) else "image.jpg"
                        val mime = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) cursor.getString(mimeCol) else ""
                        val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                        val lastMod = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else null

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (includeSubfolders && !name.startsWith(".")) {
                                queue.add(docId)
                            }
                        } else if (isSupportedImage(mime, name)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val (dims, exifMeta) = readDimensionsAndExif(docUri)
                            val (w, h) = dims
                            if (w > 0 && h > 0) {
                                collected.add(
                                    SourcePhotoItem(
                                        id = docId,
                                        uri = docUri,
                                        displayName = name,
                                        sizeBytes = size,
                                        width = w,
                                        height = h,
                                        mimeType = if (mime.startsWith("image/")) mime else "image/jpeg",
                                        exifMetadata = exifMeta,
                                        lastModifiedMs = lastMod
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Skip unreadable subfolder
            }
        }

        collected.sortBy { it.displayName.lowercase() }
        return FolderScanResult(folderName = folderName, photos = collected)
    }

    fun getDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getTreeDisplayName(treeUri: Uri): String {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        return queryDocumentDisplayName(rootDocUri) ?: "Folder Output"
    }

    fun saveCompressedImage(
        bytes: ByteArray,
        sourceName: String,
        format: OutputFormat,
        destination: SaveDestination,
        customTreeUri: Uri?,
        customFolderName: String?,
        preserveOriginalFileName: Boolean = true
    ): SavedOutputInfo {
        val outputFileName = FormatUtils.buildOutputFileName(
            sourceName = sourceName,
            extension = format.extension,
            preserveOriginalName = preserveOriginalFileName
        )
        val folderName = customFolderName?.trim()?.ifBlank { "PictSync" } ?: "PictSync"

        if (destination == SaveDestination.CUSTOM_FOLDER && customTreeUri != null) {
            val savedUri = saveToCustomTree(bytes, outputFileName, format, customTreeUri)
            return SavedOutputInfo(
                uri = savedUri,
                fileName = outputFileName,
                locationLabel = customFolderName ?: "Folder Pilihan"
            )
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, outputFileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$folderName")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Gagal membuat file di Galeri")

            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Gagal menulis data gambar ke Galeri")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                SavedOutputInfo(
                    uri = itemUri,
                    fileName = outputFileName,
                    locationLabel = "Galeri (Pictures/$folderName)"
                )
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                folderName
            ).apply { mkdirs() }
            val targetFile = uniqueFile(dir, outputFileName)
            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
            SavedOutputInfo(
                uri = contentUri,
                fileName = targetFile.name,
                locationLabel = "Pictures/$folderName"
            )
        }
    }

    private fun saveToCustomTree(
        bytes: ByteArray,
        fileName: String,
        format: OutputFormat,
        treeUri: Uri
    ): Uri {
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)

        val createdUri = DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            format.mimeType,
            fileName
        ) ?: throw IllegalStateException("Tidak dapat membuat file di folder tujuan")

        context.contentResolver.openOutputStream(createdUri)?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: throw IllegalStateException("Gagal menulis ke folder tujuan")

        return createdUri
    }

    private fun uniqueFile(dir: File, desiredName: String): File {
        var candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val base = desiredName.substringBeforeLast('.')
        val ext = desiredName.substringAfterLast('.', "jpg")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$counter.$ext")
            counter++
        }
        return candidate
    }

    private fun queryDocumentDisplayName(docUri: Uri): String? {
        return try {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (col >= 0 && !cursor.isNull(col)) cursor.getString(col) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readDimensionsAndExif(uri: Uri): Pair<Pair<Int, Int>, ExifMetadata> {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            val w = opts.outWidth
            val h = opts.outHeight
            if (w <= 0 || h <= 0) return (0 to 0) to ExifMetadata()

            var orientation = ExifInterface.ORIENTATION_NORMAL
            var meta = ExifMetadata()

            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                    val dateRaw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                    meta = ExifMetadata(
                        dateTimeOriginal = dateRaw,
                        subSecTimeOriginal = exif.getAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL),
                        cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE),
                        cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL),
                        lensModel = exif.getAttribute(ExifInterface.TAG_LENS_MODEL),
                        fNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER),
                        exposureTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME),
                        iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY),
                        focalLength = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)
                    )
                }
            } catch (_: Exception) {
            }

            val swap = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                orientation == ExifInterface.ORIENTATION_TRANSVERSE

            val finalDims = if (swap) h to w else w to h
            finalDims to meta
        } catch (_: Exception) {
            (0 to 0) to ExifMetadata()
        }
    }

    private fun isSupportedImage(mimeType: String, fileName: String): Boolean {
        val lowerMime = mimeType.lowercase()
        if (lowerMime == "image/jpeg" || lowerMime == "image/png" || lowerMime == "image/webp" || lowerMime == "image/heic") {
            return true
        }
        val lowerName = fileName.lowercase()
        return lowerName.endsWith(".jpg") ||
            lowerName.endsWith(".jpeg") ||
            lowerName.endsWith(".png") ||
            lowerName.endsWith(".webp") ||
            lowerName.endsWith(".heic")
    }
}
