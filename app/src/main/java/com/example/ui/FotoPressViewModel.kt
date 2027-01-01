package com.example.ui

import com.example.ui.components.LicenseManager
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.local.FotoPressDatabase
import com.example.data.local.QueueItemEntity
import com.example.data.local.QueueRepository
import com.example.engine.DriveApiResult
import com.example.engine.ExifBinaryHelper
import com.example.engine.FormatUtils
import com.example.engine.GoogleDriveUploader
import com.example.engine.ImageProcessor
import com.example.engine.ManifestEntry
import com.example.engine.ManifestExporter
import com.example.engine.MediaRepository
import com.example.engine.SettingsDataStore
import com.example.model.BatchProgress
import com.example.model.CompressedResultItem
import com.example.model.QueueSummaryState
import com.example.worker.BatteryOptimizationHelper
import com.example.worker.UploadQueueWorker
import com.example.model.AppThemeChoice
import com.example.model.CompressionConfig
import com.example.model.DimensionMode
import com.example.model.DriveFileItem
import com.example.model.DriveFolderOption
import com.example.model.DriveStorageQuota
import com.example.model.ExifDateFormat
import com.example.model.ExifDateSource
import com.example.model.OutputFolderInfo
import com.example.model.OutputFormat
import com.example.model.PreviewState
import com.example.model.ProcessingMode
import com.example.model.SaveDestination
import com.example.model.SavedStudioPreset
import com.example.model.SessionHistoryEntry
import com.example.model.SourcePhotoItem
import com.example.model.StudioTab
import com.example.model.WatermarkConfig
import com.example.model.LoopWatermarkAngle
import com.example.model.LoopWatermarkDensity
import com.example.model.WatermarkPosition
import com.example.model.WatermarkStylePreset
import com.example.model.WatermarkType
import com.example.model.WorkflowPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class StudioUiState(
    val mode: ProcessingMode = ProcessingMode.SINGLE,
    val activeTab: StudioTab = StudioTab.COMPRESS,
    val singlePhoto: SourcePhotoItem? = null,
    val batchPhotos: List<SourcePhotoItem> = emptyList(),
    val batchFolderName: String? = null,
    val batchSourceTreeUri: Uri? = null,
    val includeSubfolders: Boolean = false,
    val isScanningFolder: Boolean = false,
    val compressionConfig: CompressionConfig = CompressionConfig(),
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    val savedPresets: List<SavedStudioPreset> = emptyList(),
    val activePresetId: String? = null,
    val hasUnsavedChanges: Boolean = false,
    val saveDestination: SaveDestination = SaveDestination.GALLERY,
    val customOutputFolder: OutputFolderInfo? = null,
    val previewState: PreviewState = PreviewState(),
    val batchProgress: BatchProgress = BatchProgress(),
    val results: List<CompressedResultItem> = emptyList(),
    val googleDriveFolderLink: String? = null,
    val driveQuota: DriveStorageQuota? = null,
    val isLoadingDriveQuota: Boolean = false,
    val driveFolders: List<DriveFolderOption> = emptyList(),
    val isLoadingDriveFolders: Boolean = false,
    val driveSearchQuery: String = "",
    val driveSearchResults: List<DriveFileItem> = emptyList(),
    val isSearchingDriveFiles: Boolean = false,
    val driveSearchError: String? = null,
    val driveUploadError: String? = null,
    val isEnsuringDriveFolder: Boolean = false,
    val queueSummary: QueueSummaryState = QueueSummaryState(),
    val sessionHistory: List<SessionHistoryEntry> = emptyList(),
    val batchPreviewIndex: Int = 0,
    val tempCacheBytes: Long = 0L,
    val snackbarMessage: String? = null
) {
    val activePreviewPhoto: SourcePhotoItem?
        get() = when (mode) {
            ProcessingMode.SINGLE -> singlePhoto
            ProcessingMode.BATCH -> {
                if (batchPhotos.isEmpty()) null
                else batchPhotos[batchPreviewIndex.coerceIn(0, batchPhotos.lastIndex)]
            }
        }

    val totalBatchOriginalBytes: Long
        get() = batchPhotos.sumOf { it.sizeBytes }

    val canProcess: Boolean
        get() = !batchProgress.isRunning && when (mode) {
            ProcessingMode.SINGLE -> singlePhoto != null
            ProcessingMode.BATCH -> batchPhotos.isNotEmpty()
        }
}

class FotoPressViewModel(application: Application) : AndroidViewModel(application) {

    private val mediaRepository = MediaRepository(application)
    private val imageProcessor = ImageProcessor(application)
    private val settingsDataStore = SettingsDataStore(application)
    private val googleDriveUploader = GoogleDriveUploader(application)
    private val database = FotoPressDatabase.getInstance(application)
    private val queueRepository = QueueRepository(database.queueDao())

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var previewJob: Job? = null
    private var processJob: Job? = null
    private var driveSearchJob: Job? = null
    private var queueObserveJob: Job? = null
    private var cachedLogoUri: Uri? = null
    private var cachedLogoBitmap: Bitmap? = null

    init {
        LicenseManager.load(application)
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { settingsDataStore.loadPrefs() }
            val initialLink = saved.compression.googleDriveFolderId?.takeIf { it.isNotBlank() }
                ?.let { "https://drive.google.com/drive/folders/$it" }

            val restoredCustomFolder = saved.customOutputFolder?.takeIf { folder ->
                runCatching {
                    getApplication<Application>().contentResolver.persistedUriPermissions.any { perm ->
                        perm.uri == folder.treeUri && perm.isWritePermission
                    }
                }.getOrDefault(false)
            }
            val restoredSaveDest = if (saved.saveDestination == SaveDestination.CUSTOM_FOLDER && restoredCustomFolder != null) {
                SaveDestination.CUSTOM_FOLDER
            } else {
                SaveDestination.GALLERY
            }

            _uiState.update {
                it.copy(
                    compressionConfig = saved.compression,
                    watermarkConfig = saved.watermark,
                    savedPresets = saved.savedPresets,
                    saveDestination = restoredSaveDest,
                    customOutputFolder = restoredCustomFolder,
                    googleDriveFolderLink = initialLink,
                    hasUnsavedChanges = false
                )
            }
            if (!saved.compression.googleDriveAccountEmail.isNullOrBlank()) {
                ensureDedicatedDriveFolder(saved.compression.googleDriveAccountEmail, notifyUser = false)
                refreshDriveQuota(saved.compression.googleDriveAccountEmail)
                searchDriveFilesNow(saved.compression.googleDriveAccountEmail, "")
            }
            observeLatestQueueSession()
            refreshTempCacheSize()
        }
    }

    private fun observeLatestQueueSession() {
        viewModelScope.launch {
            queueRepository.observeLatestSessionId().collect { sessionId ->
                if (!sessionId.isNullOrBlank() && _uiState.value.queueSummary.sessionId.isNullOrBlank()) {
                    observeQueueSession(sessionId)
                }
            }
        }
        viewModelScope.launch {
            queueRepository.observeSessionHistory().collect { history ->
                _uiState.update { it.copy(sessionHistory = history) }
            }
        }
        viewModelScope.launch {
            var wasRunning = false
            runCatching {
                WorkManager.getInstance(getApplication())
                    .getWorkInfosForUniqueWorkFlow(UploadQueueWorker.UNIQUE_WORK_NAME)
                    .collect { infos ->
                        val running = infos.any {
                            it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                        }
                        _uiState.update { state ->
                            state.copy(queueSummary = state.queueSummary.copy(isWorkerRunning = running))
                        }
                        if (wasRunning && !running) {
                            refreshTempCacheSize()
                        }
                        wasRunning = running
                    }
            }
        }
    }

    private fun observeQueueSession(sessionId: String) {
        queueObserveJob?.cancel()
        queueObserveJob = viewModelScope.launch {
            queueRepository.observeSessionSummary(sessionId, getApplication<Application>().cacheDir)
                .collect { summary ->
                    _uiState.update { state ->
                        state.copy(
                            queueSummary = summary.copy(isWorkerRunning = state.queueSummary.isWorkerRunning)
                        )
                    }
                }
        }
    }

    fun setMode(mode: ProcessingMode) {
        _uiState.update { it.copy(mode = mode) }
        scheduleLivePreview()
    }

    fun setActiveTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == StudioTab.RESULTS && !_uiState.value.compressionConfig.googleDriveAccountEmail.isNullOrBlank()) {
            val state = _uiState.value
            if (state.driveSearchResults.isEmpty() && !state.isSearchingDriveFiles) {
                searchDriveFilesNow(state.compressionConfig.googleDriveAccountEmail, state.driveSearchQuery)
            }
        }
        if (tab == StudioTab.SETTINGS) {
            refreshTempCacheSize()
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearDriveUploadError() {
        _uiState.update { it.copy(driveUploadError = null) }
    }

    fun onSinglePhotoPicked(uri: Uri) {
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) { mediaRepository.inspectPhotoUri(uri) }
            if (inspected == null) {
                _uiState.update { it.copy(snackbarMessage = "Gagal membaca file foto yang dipilih.") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    mode = ProcessingMode.SINGLE,
                    singlePhoto = inspected,
                    activeTab = if (it.activeTab == StudioTab.RESULTS) StudioTab.COMPRESS else it.activeTab
                )
            }
            scheduleLivePreview()
        }
    }

    fun onMultiplePhotosPicked(uris: List<Uri>) {
        if (uris.size == 1) return onSinglePhotoPicked(uris.first())
        viewModelScope.launch {
            val photos = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    // Agar antrean latar tetap bisa membaca foto
                    runCatching {
                        getApplication<Application>().contentResolver.takePersistableUriPermission(
                            uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    mediaRepository.inspectPhotoUri(uri)
                }
            }
            if (photos.isEmpty()) {
                _uiState.update { it.copy(snackbarMessage = "Gagal membaca foto yang dipilih.") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    mode = ProcessingMode.BATCH,
                    batchPhotos = photos,
                    batchFolderName = "Foto dipilih",
                    batchSourceTreeUri = null,
                    batchPreviewIndex = 0,
                    activeTab = if (it.activeTab == StudioTab.RESULTS) StudioTab.COMPRESS else it.activeTab,
                    snackbarMessage = "${photos.size} foto dipilih."
                )
            }
            scheduleLivePreview()
        }
    }

    fun onFolderPicked(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    mode = ProcessingMode.BATCH,
                    isScanningFolder = true,
                    batchSourceTreeUri = treeUri
                )
            }
            val includeSub = _uiState.value.includeSubfolders
            val scanResult = withContext(Dispatchers.IO) {
                mediaRepository.scanFolderTree(treeUri, includeSub)
            }
            _uiState.update {
                it.copy(
                    isScanningFolder = false,
                    batchFolderName = scanResult.folderName,
                    batchPhotos = scanResult.photos,
                    batchPreviewIndex = 0,
                    activeTab = if (it.activeTab == StudioTab.RESULTS) StudioTab.COMPRESS else it.activeTab,
                    snackbarMessage = if (scanResult.photos.isEmpty()) {
                        "Tidak ditemukan foto di folder \"${scanResult.folderName}\"."
                    } else {
                        "${scanResult.photos.size} foto ditemukan di \"${scanResult.folderName}\"."
                    }
                )
            }
            scheduleLivePreview()
        }
    }

    fun prevBatchSample() {
        val total = _uiState.value.batchPhotos.size
        if (total <= 1) return
        _uiState.update { state ->
            val current = state.batchPreviewIndex.coerceIn(0, total - 1)
            val prev = if (current == 0) total - 1 else current - 1
            state.copy(batchPreviewIndex = prev)
        }
        scheduleLivePreview()
    }

    fun nextBatchSample() {
        val total = _uiState.value.batchPhotos.size
        if (total <= 1) return
        _uiState.update { state ->
            val current = state.batchPreviewIndex.coerceIn(0, total - 1)
            val next = (current + 1) % total
            state.copy(batchPreviewIndex = next)
        }
        scheduleLivePreview()
    }

    fun selectBatchSample(index: Int) {
        val total = _uiState.value.batchPhotos.size
        if (total == 0) return
        val clamped = index.coerceIn(0, total - 1)
        if (_uiState.value.batchPreviewIndex == clamped) return
        _uiState.update { it.copy(batchPreviewIndex = clamped) }
        scheduleLivePreview()
    }

    fun toggleIncludeSubfolders(include: Boolean) {
        val treeUri = _uiState.value.batchSourceTreeUri
        _uiState.update { it.copy(includeSubfolders = include) }
        if (treeUri != null) {
            onFolderPicked(treeUri)
        }
    }

    fun removeBatchPhoto(id: String) {
        _uiState.update { state ->
            val updated = state.batchPhotos.filterNot { it.id == id }
            val nextIndex = if (updated.isEmpty()) 0 else state.batchPreviewIndex.coerceIn(0, updated.lastIndex)
            state.copy(batchPhotos = updated, batchPreviewIndex = nextIndex)
        }
        scheduleLivePreview()
    }

    fun clearSelection() {
        if (_uiState.value.mode == ProcessingMode.SINGLE) {
            _uiState.update { it.copy(singlePhoto = null, previewState = PreviewState()) }
        } else {
            _uiState.update {
                it.copy(
                    batchPhotos = emptyList(),
                    batchFolderName = null,
                    batchSourceTreeUri = null,
                    batchPreviewIndex = 0,
                    previewState = PreviewState()
                )
            }
        }
    }

    fun onWatermarkLogoPicked(uri: Uri) {
        viewModelScope.launch {
            try {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val name = withContext(Dispatchers.IO) {
                mediaRepository.getDisplayName(uri) ?: "Logo Terpilih"
            }
            cachedLogoUri = null
            cachedLogoBitmap?.recycle()
            cachedLogoBitmap = null

            updateWatermark {
                it.copy(
                    enabled = true,
                    type = WatermarkType.IMAGE,
                    imageUri = uri,
                    imageName = name
                )
            }
        }
    }

    fun onOutputFolderPicked(treeUri: Uri) {
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.takePersistableUriPermission(
                        treeUri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
                mediaRepository.getTreeDisplayName(treeUri)
            }
            val folderInfo = OutputFolderInfo(treeUri, name)
            withContext(Dispatchers.IO) {
                settingsDataStore.saveOutputDestination(SaveDestination.CUSTOM_FOLDER, folderInfo)
            }
            _uiState.update {
                it.copy(
                    saveDestination = SaveDestination.CUSTOM_FOLDER,
                    customOutputFolder = folderInfo,
                    snackbarMessage = "Folder output tetap diatur ke \"$name\"."
                )
            }
        }
    }

    fun setSaveDestination(destination: SaveDestination) {
        val currentFolder = _uiState.value.customOutputFolder
        _uiState.update { it.copy(saveDestination = destination) }
        viewModelScope.launch(Dispatchers.IO) {
            settingsDataStore.saveOutputDestination(destination, currentFolder)
        }
    }

    // Compression controls
    fun updateQuality(quality: Int) = updateCompression { it.copy(quality = quality.coerceIn(10, 100)) }
    fun updateFormat(format: OutputFormat) = updateCompression { it.copy(format = format) }
    fun updateDimensionMode(mode: DimensionMode) = updateCompression { it.copy(dimensionMode = mode) }
    fun updateScalePercent(percent: Int) = updateCompression { it.copy(scalePercent = percent.coerceIn(10, 100)) }
    fun updateMaxDimensions(width: Int, height: Int) = updateCompression {
        it.copy(
            maxWidthPx = width.coerceIn(100, 8000),
            maxHeightPx = height.coerceIn(100, 8000)
        )
    }
    fun toggleTargetSize(enabled: Boolean) = updateCompression { it.copy(targetSizeEnabled = enabled) }
    fun updateTargetSizeKb(kb: Int) = updateCompression { it.copy(targetSizeKb = kb.coerceIn(10, 20000)) }

    // Custom folder & Google Drive
    fun updateCustomFolderName(name: String) = updateCompression { it.copy(customFolderName = name) }
    fun toggleUploadToGoogleDrive(enabled: Boolean) {
        updateCompression { it.copy(uploadToGoogleDrive = enabled) }
        if (enabled && _uiState.value.compressionConfig.googleDriveAccountEmail == null) {
            connectGoogleDrive()
        }
    }
    fun updateGoogleDriveFolderName(name: String) = updateCompression {
        it.copy(googleDriveFolderName = name, googleDriveFolderId = null)
    }
    fun selectDriveFolder(folderId: String?, folderName: String) {
        val cleanId = folderId?.takeIf { id -> id.isNotBlank() }
        updateCompression {
            it.copy(
                googleDriveFolderId = cleanId,
                googleDriveFolderName = folderName.ifBlank { "PictSync Drive" }
            )
        }
        val link = cleanId?.let { "https://drive.google.com/drive/folders/$it" }
        _uiState.update { it.copy(googleDriveFolderLink = link ?: it.googleDriveFolderLink) }
        refreshDriveFiles()
    }

    fun updateGoogleDriveAccountEmail(email: String) {
        val cleaned = email.trim().ifBlank { null }
        updateCompression { it.copy(googleDriveAccountEmail = cleaned) }
        if (cleaned == null) {
            _uiState.update {
                it.copy(
                    driveQuota = null,
                    driveFolders = emptyList(),
                    driveSearchResults = emptyList(),
                    driveSearchError = null,
                    googleDriveFolderLink = null
                )
            }
        }
    }

    fun disconnectGoogleDrive() {
        val updated = _uiState.value.compressionConfig.copy(
            googleDriveAccountEmail = null,
            googleDriveFolderId = null,
            uploadToGoogleDrive = false
        )
        _uiState.update {
            it.copy(
                compressionConfig = updated,
                driveQuota = null,
                driveFolders = emptyList(),
                driveSearchResults = emptyList(),
                driveSearchError = null,
                driveUploadError = null,
                googleDriveFolderLink = null,
                snackbarMessage = "Koneksi akun Google Drive diputuskan."
            )
        }
        viewModelScope.launch(Dispatchers.IO) { settingsDataStore.saveCompression(updated) }
    }

    fun refreshTempCacheSize() {
        viewModelScope.launch {
            val total = withContext(Dispatchers.IO) {
                computeTempSessionCacheBytes(getApplication<Application>().cacheDir)
            }
            _uiState.update { it.copy(tempCacheBytes = total) }
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                val cacheDir = getApplication<Application>().cacheDir
                val before = computeTempSessionCacheBytes(cacheDir)
                cacheDir.listFiles()
                    ?.filter { it.isDirectory && it.name.startsWith("session_") }
                    ?.forEach { it.deleteRecursively() }
                before
            }
            _uiState.update {
                it.copy(
                    tempCacheBytes = 0L,
                    snackbarMessage = if (freed > 0L) {
                        "Cache sementara dibersihkan (${FormatUtils.formatBytes(freed)}). Riwayat sesi & Galeri tetap aman."
                    } else {
                        "Cache sementara sudah bersih."
                    }
                )
            }
        }
    }

    private fun computeTempSessionCacheBytes(cacheDir: File): Long {
        fun dirSize(file: File): Long {
            if (!file.exists()) return 0L
            if (file.isFile) return file.length()
            return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
        }
        return cacheDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("session_") }
            ?.sumOf { dirSize(it) }
            ?: 0L
    }

    fun updateThemeStyle(style: AppThemeChoice) = updateCompression { it.copy(themeStyle = style) }

    fun refreshDriveQuota(preferredEmail: String? = null) {
        val emailToUse = preferredEmail ?: _uiState.value.compressionConfig.googleDriveAccountEmail
        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) {
                googleDriveUploader.getConnectedAccount(emailToUse)
            } ?: return@launch
            _uiState.update { it.copy(isLoadingDriveQuota = true) }
            val quota = withContext(Dispatchers.IO) {
                googleDriveUploader.getDriveStorageQuota(account)
            }
            _uiState.update {
                it.copy(
                    isLoadingDriveQuota = false,
                    driveQuota = quota
                )
            }
        }
    }

    fun loadDriveFolders(parentFolderId: String? = null) {
        val emailToUse = _uiState.value.compressionConfig.googleDriveAccountEmail
        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) {
                googleDriveUploader.getConnectedAccount(emailToUse)
            }
            if (account == null) {
                _uiState.update { it.copy(snackbarMessage = "Hubungkan akun Google terlebih dahulu.") }
                return@launch
            }
            _uiState.update { it.copy(isLoadingDriveFolders = true) }
            val folders = withContext(Dispatchers.IO) {
                googleDriveUploader.listFolders(account, parentFolderId)
            }
            _uiState.update {
                it.copy(
                    isLoadingDriveFolders = false,
                    driveFolders = folders
                )
            }
        }
    }

    fun createDriveFolder(folderName: String, parentFolderId: String? = null) {
        val emailToUse = _uiState.value.compressionConfig.googleDriveAccountEmail
        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) {
                googleDriveUploader.getConnectedAccount(emailToUse)
            }
            if (account == null) {
                _uiState.update { it.copy(snackbarMessage = "Hubungkan akun Google terlebih dahulu.") }
                return@launch
            }
            _uiState.update { it.copy(isLoadingDriveFolders = true) }
            val created = withContext(Dispatchers.IO) {
                googleDriveUploader.createFolder(account, folderName, parentFolderId)
            }
            val refreshed = withContext(Dispatchers.IO) {
                googleDriveUploader.listFolders(account, parentFolderId)
            }
            if (created != null) {
                selectDriveFolder(created.id, created.name)
                _uiState.update {
                    it.copy(
                        isLoadingDriveFolders = false,
                        driveFolders = refreshed,
                        snackbarMessage = "Folder Drive \"${created.name}\" dibuat & dipilih."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingDriveFolders = false,
                        driveFolders = refreshed,
                        snackbarMessage = "Gagal membuat folder di Google Drive."
                    )
                }
            }
        }
    }

    fun applyDriveFolderFromInput(rawInput: String) {
        val parsedId = GoogleDriveUploader.extractFolderIdFromInput(rawInput)
        if (parsedId != null) {
            selectDriveFolder(parsedId, "Folder Drive (${parsedId.take(8)}…)")
            _uiState.update { it.copy(snackbarMessage = "Lokasi folder Drive diterapkan.") }
        } else {
            val cleanName = rawInput.trim().ifBlank { "PictSync Drive" }
            selectDriveFolder(null, cleanName)
            _uiState.update { it.copy(snackbarMessage = "Nama folder Drive diatur ke \"$cleanName\".") }
        }
    }

    fun connectGoogleDrive(preferredEmail: String? = null) {
        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) {
                googleDriveUploader.getConnectedAccount(preferredEmail ?: _uiState.value.compressionConfig.googleDriveAccountEmail)
            }
            if (account != null) {
                updateCompression { it.copy(googleDriveAccountEmail = account.name, uploadToGoogleDrive = true) }
                _uiState.update { it.copy(snackbarMessage = "Terhubung ke Google Drive: ${account.name}") }
                ensureDedicatedDriveFolder(account.name, notifyUser = true)
                refreshDriveQuota(account.name)
                searchDriveFilesNow(account.name, _uiState.value.driveSearchQuery)
            } else {
                _uiState.update { it.copy(snackbarMessage = "Pilih akun Google Anda untuk menghubungkan Google Drive.") }
            }
        }
    }

    fun getGoogleDriveSignInIntent(): android.content.Intent {
        return googleDriveUploader.getSignInIntent()
    }

    fun handleGoogleDriveSignInResult(data: android.content.Intent?) {
        val email = googleDriveUploader.handleSignInResult(data)
        if (email != null) {
            updateCompression { it.copy(googleDriveAccountEmail = email, uploadToGoogleDrive = true) }
            _uiState.update { it.copy(snackbarMessage = "Terhubung ke Google Drive: $email") }
            ensureDedicatedDriveFolder(email, notifyUser = true)
            refreshDriveQuota(email)
            searchDriveFilesNow(email, _uiState.value.driveSearchQuery)
        } else {
            val account = googleDriveUploader.getConnectedAccount(_uiState.value.compressionConfig.googleDriveAccountEmail)
            if (account != null) {
                updateCompression { it.copy(googleDriveAccountEmail = account.name, uploadToGoogleDrive = true) }
                _uiState.update { it.copy(snackbarMessage = "Terhubung ke Google Drive: ${account.name}") }
                ensureDedicatedDriveFolder(account.name, notifyUser = true)
                refreshDriveQuota(account.name)
                searchDriveFilesNow(account.name, _uiState.value.driveSearchQuery)
            } else {
                _uiState.update { it.copy(snackbarMessage = "Silakan masukkan email akun Google Anda secara langsung.") }
            }
        }
    }

    fun ensureDedicatedDriveFolder(preferredEmail: String? = null, notifyUser: Boolean = true) {
        val emailToUse = preferredEmail ?: _uiState.value.compressionConfig.googleDriveAccountEmail ?: return
        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) {
                googleDriveUploader.getConnectedAccount(emailToUse)
            } ?: return@launch

            _uiState.update { it.copy(isEnsuringDriveFolder = true) }
            val currentConfig = _uiState.value.compressionConfig
            val result = withContext(Dispatchers.IO) {
                googleDriveUploader.ensureDedicatedFolder(
                    account = account,
                    folderName = currentConfig.googleDriveFolderName,
                    preferredFolderId = currentConfig.googleDriveFolderId
                )
            }
            when (result) {
                is DriveApiResult.Success -> {
                    val folder = result.data
                    val updated = _uiState.value.compressionConfig.copy(
                        googleDriveFolderId = folder.id,
                        googleDriveFolderName = folder.name
                    )
                    withContext(Dispatchers.IO) { settingsDataStore.saveCompression(updated) }
                    _uiState.update {
                        it.copy(
                            isEnsuringDriveFolder = false,
                            compressionConfig = updated,
                            googleDriveFolderLink = folder.webViewLink ?: "https://drive.google.com/drive/folders/${folder.id}",
                            driveSearchError = null,
                            snackbarMessage = if (notifyUser) {
                                "Folder Drive \"${folder.name}\" siap digunakan."
                            } else it.snackbarMessage
                        )
                    }
                }
                is DriveApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isEnsuringDriveFolder = false,
                            driveSearchError = result.message,
                            snackbarMessage = if (notifyUser) result.message else it.snackbarMessage
                        )
                    }
                }
                is DriveApiResult.AuthError, is DriveApiResult.ApiError -> {
                    val msg = when (result) {
                        is DriveApiResult.AuthError -> result.message
                        is DriveApiResult.ApiError -> result.message
                    }
                    _uiState.update {
                        it.copy(
                            isEnsuringDriveFolder = false,
                            snackbarMessage = if (notifyUser) msg else it.snackbarMessage
                        )
                    }
                }
            }
        }
    }

    fun onDriveSearchQueryChange(query: String) {
        _uiState.update { it.copy(driveSearchQuery = query) }
        driveSearchJob?.cancel()
        driveSearchJob = viewModelScope.launch {
            delay(300L)
            searchDriveFilesNow(_uiState.value.compressionConfig.googleDriveAccountEmail, query)
        }
    }

    fun refreshDriveFiles() {
        searchDriveFilesNow(
            _uiState.value.compressionConfig.googleDriveAccountEmail,
            _uiState.value.driveSearchQuery
        )
    }

    private fun searchDriveFilesNow(preferredEmail: String?, query: String) {
        val emailToUse = preferredEmail ?: _uiState.value.compressionConfig.googleDriveAccountEmail
        if (emailToUse.isNullOrBlank()) return

        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) {
                googleDriveUploader.getConnectedAccount(emailToUse)
            }
            if (account == null) {
                _uiState.update {
                    it.copy(
                        isSearchingDriveFiles = false,
                        driveSearchError = "Akun Google Drive belum terhubung."
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(isSearchingDriveFiles = true, driveSearchError = null) }
            val folderId = _uiState.value.compressionConfig.googleDriveFolderId
            val result = withContext(Dispatchers.IO) {
                googleDriveUploader.searchFiles(account, query, folderId)
            }

            when (result) {
                is DriveApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSearchingDriveFiles = false,
                            driveSearchResults = result.data,
                            driveSearchError = null
                        )
                    }
                }
                is DriveApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSearchingDriveFiles = false,
                            driveSearchError = result.message
                        )
                    }
                }
                is DriveApiResult.AuthError -> {
                    _uiState.update {
                        it.copy(
                            isSearchingDriveFiles = false,
                            driveSearchError = result.message
                        )
                    }
                }
                is DriveApiResult.ApiError -> {
                    _uiState.update {
                        it.copy(
                            isSearchingDriveFiles = false,
                            driveSearchError = result.message
                        )
                    }
                }
            }
        }
    }

    fun applyQuickProfile(
        quality: Int,
        targetSizeEnabled: Boolean,
        targetSizeKb: Int,
        dimensionMode: DimensionMode,
        maxWidthPx: Int,
        maxHeightPx: Int,
        format: OutputFormat
    ) = updateCompression {
        it.copy(
            quality = quality.coerceIn(10, 100),
            targetSizeEnabled = targetSizeEnabled,
            targetSizeKb = targetSizeKb.coerceIn(10, 20000),
            dimensionMode = dimensionMode,
            maxWidthPx = maxWidthPx.coerceIn(100, 8000),
            maxHeightPx = maxHeightPx.coerceIn(100, 8000),
            format = format
        )
    }

    // Compression EXIF & Naming controls
    fun togglePreserveCameraExif(preserve: Boolean) = updateCompression { it.copy(preserveCameraExif = preserve) }
    fun toggleRetryMode1280(enabled: Boolean) = updateCompression { it.copy(retryMode1280 = enabled) }
    fun toggleStripGps(strip: Boolean) = updateCompression { it.copy(stripGps = strip) }
    fun toggleAutoDeleteCache(autoDelete: Boolean) = updateCompression { it.copy(autoDeleteCacheAfterUpload = autoDelete) }
    fun toggleWifiOnlyUpload(wifiOnly: Boolean) = updateCompression { it.copy(wifiOnlyUpload = wifiOnly) }
    fun togglePreserveOriginalFileName(preserve: Boolean) = updateCompression { it.copy(preserveOriginalFileName = true) }
    fun updateCompressionExifDateSource(source: ExifDateSource) = updateCompression { it.copy(exifDateSource = source) }
    fun updateCompressionCustomExifTime(epochMs: Long) = updateCompression {
        it.copy(exifDateSource = ExifDateSource.CUSTOM, customExifEpochMs = epochMs)
    }

    fun requestBatteryOptimizationExemption() {
        val launched = BatteryOptimizationHelper.requestIgnoreBatteryOptimizations(getApplication())
        if (!launched) {
            _uiState.update { it.copy(snackbarMessage = "Tidak dapat membuka pengaturan baterai.") }
        }
    }

    fun startBackgroundQueue(uploadToDrive: Boolean) {
        val state = _uiState.value
        val queue = when (state.mode) {
            ProcessingMode.SINGLE -> listOfNotNull(state.singlePhoto)
            ProcessingMode.BATCH -> state.batchPhotos
        }
        if (queue.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Pilih foto atau folder terlebih dahulu.") }
            return
        }
        LicenseManager.blockReason(queue.size, state.watermarkConfig, background = true)?.let { reason ->
            _uiState.update { it.copy(snackbarMessage = reason) }
            return
        }
        if (uploadToDrive && state.compressionConfig.googleDriveAccountEmail.isNullOrBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Hubungkan akun Google Drive terlebih dahulu.") }
            return
        }

        viewModelScope.launch {
            val effectiveComp = state.compressionConfig
            withContext(Dispatchers.IO) {
                settingsDataStore.saveCompression(effectiveComp)
                settingsDataStore.saveWatermark(state.watermarkConfig)
            }

            // Sort deterministically by (DateTimeOriginal, SubSecTimeOriginal) so burst seq stays in order
            val sortedQueue = queue.sortedWith(
                compareBy<SourcePhotoItem>(
                    { FormatUtils.buildBurstSortKey(it.exifMetadata.dateTimeOriginal, it.exifMetadata.subSecTimeOriginal, it.lastModifiedMs).first },
                    { FormatUtils.buildBurstSortKey(it.exifMetadata.dateTimeOriginal, it.exifMetadata.subSecTimeOriginal, it.lastModifiedMs).second },
                    { it.displayName }
                )
            )

            val sessionId = FormatUtils.buildSessionId()
            val preparedEntities = withContext(Dispatchers.IO) {
                val seenHashes = mutableSetOf<String>()
                val list = mutableListOf<QueueItemEntity>()
                sortedQueue.forEachIndexed { idx, item ->
                    val hash12 = imageProcessor.computeSourceHash12(item.uri)
                    // Dedup strictly by hash12 (never by filename alone)
                    if (!seenHashes.add(hash12)) return@forEachIndexed
                    val alreadyDone = queueRepository.findDoneDuplicate(sessionId, hash12, driveFileId = null)
                    if (alreadyDone != null) return@forEachIndexed
                    list.add(
                        QueueItemEntity(
                            sessionId = sessionId,
                            hash12 = hash12,
                            sequenceIndex = idx + 1,
                            sourceUri = item.uri.toString(),
                            origName = item.displayName,
                            outputFileName = FormatUtils.buildOutputFileName(
                                sourceName = item.displayName,
                                extension = effectiveComp.format.extension
                            ),
                            originalBytes = item.sizeBytes,
                            width = item.width,
                            height = item.height,
                            dateTimeOriginal = item.exifMetadata.dateTimeOriginal,
                            subSecTimeOriginal = item.exifMetadata.subSecTimeOriginal,
                            lastModifiedMs = item.lastModifiedMs,
                            status = "pending"
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    queueRepository.enqueueItems(list)
                }
                list
            }
            observeQueueSession(sessionId)

            if (preparedEntities.isEmpty()) {
                _uiState.update {
                    it.copy(
                        activeTab = StudioTab.RESULTS,
                        snackbarMessage = "Semua foto sudah berstatus done pada sesi $sessionId (duplikat hash12 dilewati)."
                    )
                }
                return@launch
            }

            UploadQueueWorker.enqueueSession(
                context = getApplication(),
                sessionId = sessionId,
                uploadEnabled = uploadToDrive,
                wifiOnly = effectiveComp.wifiOnlyUpload,
                autoDeleteCache = effectiveComp.autoDeleteCacheAfterUpload,
                retryFailedOnly = false
            )
            _uiState.update {
                it.copy(
                    activeTab = StudioTab.RESULTS,
                    snackbarMessage = "${preparedEntities.size} foto dimasukkan ke antrean sesi $sessionId."
                )
            }
        }
    }

    fun retryFailedQueueItems() {
        val state = _uiState.value
        val sessionId = state.queueSummary.sessionId ?: return
        if (state.queueSummary.failedCount <= 0) return
        UploadQueueWorker.enqueueSession(
            context = getApplication(),
            sessionId = sessionId,
            uploadEnabled = !state.compressionConfig.googleDriveAccountEmail.isNullOrBlank(),
            wifiOnly = state.compressionConfig.wifiOnlyUpload,
            autoDeleteCache = state.compressionConfig.autoDeleteCacheAfterUpload,
            retryFailedOnly = true
        )
        _uiState.update { it.copy(snackbarMessage = "Mengulangi ${state.queueSummary.failedCount} item yang gagal...") }
    }

    fun selectHistorySession(sessionId: String) {
        observeQueueSession(sessionId)
    }

    suspend fun getOrCreateManifestFile(
        asCsv: Boolean,
        sessionId: String? = null
    ): File? = withContext(Dispatchers.IO) {
        val targetSessionId = sessionId ?: _uiState.value.queueSummary.sessionId ?: return@withContext null
        val (jsonFile, csvFile) = queueRepository.exportManifestFiles(targetSessionId, getApplication<Application>().cacheDir)
        if (asCsv) csvFile else jsonFile
    }

    // Watermark controls
    fun toggleWatermarkEnabled(enabled: Boolean) = updateWatermark { it.copy(enabled = enabled) }
    fun updateWatermarkType(type: WatermarkType) = updateWatermark { it.copy(type = type) }
    fun updateWatermarkText(text: String) = updateWatermark { it.copy(text = text) }
    fun updateWatermarkTextColor(argb: Int) = updateWatermark { it.copy(textColorArgb = argb) }
    fun toggleWatermarkBold(bold: Boolean) = updateWatermark { it.copy(textBold = bold) }
    fun toggleWatermarkShadow(shadow: Boolean) = updateWatermark { it.copy(textShadow = shadow) }
    fun toggleWatermarkAdaptiveContrast(enabled: Boolean) = updateWatermark { it.copy(adaptiveContrast = enabled) }
    fun toggleSkipAlreadySmallFiles(enabled: Boolean) = updateCompression { it.copy(skipAlreadySmallFiles = enabled) }

    fun applyWorkflowPreset(preset: WorkflowPreset) {
        _uiState.update { state ->
            val comp = state.compressionConfig.copy(
                targetSizeEnabled = preset.targetKb != null,
                targetSizeKb = preset.targetKb ?: state.compressionConfig.targetSizeKb,
                dimensionMode = DimensionMode.MAX_BOUNDS,
                maxWidthPx = preset.longestEdgePx,
                maxHeightPx = preset.longestEdgePx,
                quality = preset.quality,
                format = preset.format,
                stripGps = preset.stripGps
            )
            val wm = if (preset.enableWatermark || preset.enableExifDateWatermark) {
                state.watermarkConfig.copy(
                    enabled = true,
                    includeExifDateInText = preset.enableExifDateWatermark,
                    adaptiveContrast = true
                )
            } else {
                state.watermarkConfig
            }
            state.copy(
                compressionConfig = comp,
                watermarkConfig = wm,
                hasUnsavedChanges = true,
                snackbarMessage = "Preset diterapkan: ${preset.title}"
            )
        }
        scheduleLivePreview()
    }
    fun updateWatermarkSize(sizePercent: Float) = updateWatermark {
        it.copy(sizePercent = sizePercent.coerceIn(0.05f, 0.55f))
    }
    fun updateWatermarkOpacity(opacity: Float) = updateWatermark {
        it.copy(opacity = opacity.coerceIn(0.10f, 1.0f))
    }
    fun updateWatermarkPosition(position: WatermarkPosition) = updateWatermark {
        it.copy(
            position = position,
            positionX = position.col / 2f,
            positionY = position.row / 2f
        )
    }
    fun updateWatermarkPositionX(x: Float) = updateWatermark {
        it.copy(positionX = x.coerceIn(0f, 1f))
    }
    fun updateWatermarkPositionY(y: Float) = updateWatermark {
        it.copy(positionY = y.coerceIn(0f, 1f))
    }
    fun updateWatermarkPositionXY(x: Float, y: Float) = updateWatermark {
        it.copy(positionX = x.coerceIn(0f, 1f), positionY = y.coerceIn(0f, 1f))
    }
    /** Updates drag position at 0ms without hitting DataStore or re-encoding JPEG mid-gesture. */
    fun previewWatermarkPositionXY(x: Float, y: Float) {
        _uiState.update { state ->
            state.copy(
                watermarkConfig = state.watermarkConfig.copy(
                    positionX = x.coerceIn(0f, 1f),
                    positionY = y.coerceIn(0f, 1f)
                ),
                hasUnsavedChanges = true
            )
        }
    }
    fun toggleWatermarkReadableAuto(enabled: Boolean) = updateWatermark {
        it.copy(textShadow = enabled, adaptiveContrast = enabled)
    }
    fun applyWatermarkStylePreset(preset: WatermarkStylePreset) = updateWatermark { current ->
        current.copy(
            enabled = true,
            type = preset.type,
            sizePercent = preset.sizePercent,
            opacity = preset.opacity,
            marginPercent = preset.marginPercent,
            positionX = preset.positionX,
            positionY = preset.positionY,
            tiled = preset.tiled,
            loopDensity = preset.loopDensity,
            loopAngle = preset.loopAngle,
            loopAngleDegrees = preset.loopAngle.degrees,
            loopSpacingX = preset.loopDensity.multiplier,
            loopSpacingY = preset.loopDensity.multiplier,
            loopStagger = true,
            textBold = preset.textBold,
            textShadow = preset.readableAuto,
            adaptiveContrast = preset.readableAuto,
            includeExifDateInText = preset.includeExifDateInText,
            textColorArgb = preset.textColorArgb,
            text = preset.customText ?: current.text
        )
    }
    fun updateWatermarkMargin(marginPercent: Float) = updateWatermark {
        it.copy(marginPercent = marginPercent.coerceIn(0.01f, 0.15f))
    }
    fun toggleWatermarkTiled(tiled: Boolean) = updateWatermark { it.copy(tiled = tiled) }
    fun updateWatermarkLoopDensity(density: LoopWatermarkDensity) = updateWatermark {
        it.copy(
            loopDensity = density,
            loopSpacingX = density.multiplier,
            loopSpacingY = density.multiplier
        )
    }
    fun updateWatermarkLoopAngle(angle: LoopWatermarkAngle) = updateWatermark {
        it.copy(
            loopAngle = angle,
            loopAngleDegrees = angle.degrees
        )
    }
    fun updateWatermarkLoopAngleDegrees(degrees: Float) = updateWatermark {
        val clamped = degrees.coerceIn(-90f, 90f)
        val matched = when {
            kotlin.math.abs(clamped - LoopWatermarkAngle.DIAGONAL.degrees) < 1f -> LoopWatermarkAngle.DIAGONAL
            kotlin.math.abs(clamped - LoopWatermarkAngle.HORIZONTAL.degrees) < 1f -> LoopWatermarkAngle.HORIZONTAL
            else -> it.loopAngle
        }
        it.copy(loopAngle = matched, loopAngleDegrees = clamped)
    }
    fun updateWatermarkLoopSpacingX(spacingX: Float) = updateWatermark {
        it.copy(loopSpacingX = spacingX.coerceIn(0.45f, 2.2f))
    }
    fun updateWatermarkLoopSpacingY(spacingY: Float) = updateWatermark {
        it.copy(loopSpacingY = spacingY.coerceIn(0.45f, 2.2f))
    }
    fun toggleWatermarkLoopStagger(stagger: Boolean) = updateWatermark {
        it.copy(loopStagger = stagger)
    }
    fun resetWatermarkLoopSettings() = updateWatermark {
        it.copy(
            loopDensity = LoopWatermarkDensity.NORMAL,
            loopAngle = LoopWatermarkAngle.DIAGONAL,
            loopAngleDegrees = LoopWatermarkAngle.DIAGONAL.degrees,
            loopSpacingX = LoopWatermarkDensity.NORMAL.multiplier,
            loopSpacingY = LoopWatermarkDensity.NORMAL.multiplier,
            loopStagger = true
        )
    }
    fun resetWatermarkPosition() = updateWatermark {
        it.copy(
            positionX = 1.0f,
            positionY = 1.0f,
            marginPercent = 0.045f,
            position = WatermarkPosition.BOTTOM_RIGHT
        )
    }

    // Watermark EXIF date & time controls
    fun toggleIncludeExifDateInText(include: Boolean) = updateWatermark { it.copy(includeExifDateInText = include) }
    fun updateWatermarkExifDateSource(source: ExifDateSource) = updateWatermark { it.copy(exifDateSource = source) }
    fun updateWatermarkExifDateFormat(format: ExifDateFormat) = updateWatermark { it.copy(exifDateFormat = format) }
    fun updateWatermarkCustomExifTime(epochMs: Long) = updateWatermark {
        it.copy(exifDateSource = ExifDateSource.CUSTOM, customExifEpochMs = epochMs)
    }
    fun toggleIncludeCameraInfo(include: Boolean) = updateWatermark { it.copy(includeCameraInfo = include) }

    // Save Settings & Named Presets
    fun saveCurrentDefaultSettings() {
        val state = _uiState.value
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                settingsDataStore.saveCompression(state.compressionConfig)
                settingsDataStore.saveWatermark(state.watermarkConfig)
            }
            _uiState.update {
                it.copy(
                    hasUnsavedChanges = false,
                    snackbarMessage = "Pengaturan saat ini berhasil disimpan."
                )
            }
        }
    }

    fun saveNamedPreset(name: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                settingsDataStore.saveCompression(state.compressionConfig)
                settingsDataStore.saveWatermark(state.watermarkConfig)
                settingsDataStore.saveNamedPreset(
                    name = name,
                    compression = state.compressionConfig,
                    watermark = state.watermarkConfig
                )
            }
            val createdId = updated.firstOrNull()?.id
            _uiState.update {
                it.copy(
                    savedPresets = updated,
                    activePresetId = createdId,
                    hasUnsavedChanges = false,
                    snackbarMessage = "Preset \"${name.trim().ifBlank { "Baru" }}\" berhasil disimpan."
                )
            }
        }
    }

    fun applySavedPreset(preset: SavedStudioPreset) {
        cachedLogoUri = null
        cachedLogoBitmap?.recycle()
        cachedLogoBitmap = null

        _uiState.update {
            it.copy(
                compressionConfig = preset.compression,
                watermarkConfig = preset.watermark,
                activePresetId = preset.id,
                hasUnsavedChanges = false,
                snackbarMessage = "Preset \"${preset.name}\" diterapkan."
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            settingsDataStore.saveCompression(preset.compression)
            settingsDataStore.saveWatermark(preset.watermark)
        }
        scheduleLivePreview()
    }

    fun deleteSavedPreset(presetId: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                settingsDataStore.deleteNamedPreset(presetId)
            }
            _uiState.update {
                it.copy(
                    savedPresets = updated,
                    activePresetId = if (it.activePresetId == presetId) null else it.activePresetId,
                    snackbarMessage = "Preset dihapus."
                )
            }
        }
    }

    private inline fun updateCompression(transform: (CompressionConfig) -> CompressionConfig) {
        val updated = transform(_uiState.value.compressionConfig)
        _uiState.update {
            it.copy(
                compressionConfig = updated,
                activePresetId = null,
                hasUnsavedChanges = true
            )
        }
        viewModelScope.launch(Dispatchers.IO) { settingsDataStore.saveCompression(updated) }
        scheduleLivePreview()
    }

    private inline fun updateWatermark(transform: (WatermarkConfig) -> WatermarkConfig) {
        val updated = transform(_uiState.value.watermarkConfig)
        // Tolak sejak dipilih, bukan hanya saat diproses
        if (!LicenseManager.isPremium && (updated.type == WatermarkType.IMAGE || updated.tiled)) {
            _uiState.update { it.copy(snackbarMessage = "Watermark logo dan full layar khusus Premium") }
            return
        }
        _uiState.update {
            it.copy(
                watermarkConfig = updated,
                activePresetId = null,
                hasUnsavedChanges = true
            )
        }
        viewModelScope.launch(Dispatchers.IO) { settingsDataStore.saveWatermark(updated) }
        scheduleLivePreview()
    }

    private fun scheduleLivePreview() {
        previewJob?.cancel()
        val photo = _uiState.value.activePreviewPhoto
        if (photo == null) {
            _uiState.update { it.copy(previewState = PreviewState()) }
            return
        }

        previewJob = viewModelScope.launch {
            _uiState.update { it.copy(previewState = it.previewState.copy(isGenerating = true, errorMessage = null)) }
            delay(200)
            val state = _uiState.value
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val logo = resolveLogoBitmap(state.watermarkConfig)
                    imageProcessor.processPhoto(
                        sourceItem = photo,
                        compression = state.compressionConfig,
                        watermark = state.watermarkConfig,
                        logoBitmap = logo
                    )
                }
            }
            result.onSuccess { processed ->
                _uiState.update {
                    it.copy(
                        previewState = PreviewState(
                            isGenerating = false,
                            previewBytes = processed.bytes,
                            estimatedSizeBytes = processed.bytes.size.toLong(),
                            outputWidth = processed.width,
                            outputHeight = processed.height,
                            effectiveQuality = processed.qualityUsed,
                            effectiveFormat = processed.formatUsed,
                            resolvedExifTimestampLabel = processed.resolvedExifTimestampLabel
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        previewState = PreviewState(
                            isGenerating = false,
                            errorMessage = err.localizedMessage ?: "Gagal membuat pratinjau"
                        )
                    )
                }
            }
        }
    }

    fun processAndSave(uploadToDrive: Boolean = _uiState.value.compressionConfig.uploadToGoogleDrive) {
        val state = _uiState.value
        if (state.batchProgress.isRunning) return

        val rawQueue = when (state.mode) {
            ProcessingMode.SINGLE -> listOfNotNull(state.singlePhoto)
            ProcessingMode.BATCH -> state.batchPhotos
        }
        if (rawQueue.isEmpty()) return
        LicenseManager.blockReason(rawQueue.size, state.watermarkConfig, background = false)?.let { reason ->
            _uiState.update { it.copy(snackbarMessage = reason) }
            return
        }
        val queue = rawQueue.sortedWith(
            compareBy<SourcePhotoItem>(
                { FormatUtils.buildBurstSortKey(it.exifMetadata.dateTimeOriginal, it.exifMetadata.subSecTimeOriginal, it.lastModifiedMs).first },
                { FormatUtils.buildBurstSortKey(it.exifMetadata.dateTimeOriginal, it.exifMetadata.subSecTimeOriginal, it.lastModifiedMs).second },
                { it.displayName }
            )
        )

        if (state.saveDestination == SaveDestination.CUSTOM_FOLDER && state.customOutputFolder == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih folder output terlebih dahulu atau gunakan Galeri.") }
            return
        }

        if (state.compressionConfig.uploadToGoogleDrive != uploadToDrive) {
            updateCompression { it.copy(uploadToGoogleDrive = uploadToDrive) }
        }

        processJob = viewModelScope.launch {
            data class ProcessJobConfig(
                val compression: CompressionConfig,
                val subfolderLabel: String?
            )

            val jobsToProcess = listOf(
                ProcessJobConfig(
                    compression = state.compressionConfig,
                    subfolderLabel = null
                )
            )

            val totalOpsCount = queue.size * jobsToProcess.size
            val uploadBatchesCount = if (uploadToDrive) ((totalOpsCount + 199) / 200).coerceAtLeast(1) else 0

            _uiState.update {
                it.copy(
                    driveUploadError = null,
                    batchProgress = BatchProgress(
                        isRunning = true,
                        currentPhase = "Tahap 1: Mengompresi & menyimpan foto...",
                        currentIndex = 0,
                        totalCount = totalOpsCount,
                        currentFileName = queue.first().displayName,
                        isUploadingToDrive = false,
                        driveUploadedCount = 0,
                        driveTotalCount = if (uploadToDrive) totalOpsCount else 0,
                        driveCurrentBatch = if (uploadToDrive) 1 else 0,
                        driveTotalBatches = uploadBatchesCount
                    )
                )
            }

            val sessionId = FormatUtils.buildSessionId()
            val newResults = mutableListOf<CompressedResultItem>()
            val manifestMetaByResultId = mutableMapOf<String, ManifestEntry>()
            var totalOriginal = 0L
            var totalCompressed = 0L
            var failures = 0
            var skippedSmallCount = 0
            var driveFolderLink: String? = null
            var driveUploadedSuccess = 0
            var driveUploadFailures = 0
            var driveErrorDetail: String? = null
            var overallCompletedOps = 0

            try {
                val logo = withContext(Dispatchers.IO) { resolveLogoBitmap(state.watermarkConfig) }

                // TAHAP 1: Kompresi & simpan (mode preset ke subfolder, mode kustom langsung ke folder utama)
                jobsToProcess.forEach { job ->
                    val activeCompConfig = job.compression
                    val subFolderLabel = job.subfolderLabel
                    var prevCaptureEpochMs: Long? = null

                    queue.forEachIndexed { queueIdx, item ->
                        overallCompletedOps++
                        val frameNumber = queueIdx + 1
                        val targetLimitBytes = activeCompConfig.targetSizeKb * 1024L
                        if (!state.watermarkConfig.enabled &&
                            activeCompConfig.targetSizeEnabled &&
                            activeCompConfig.skipAlreadySmallFiles &&
                            item.sizeBytes in 1L..targetLimitBytes
                        ) {
                            skippedSmallCount++
                            return@forEachIndexed
                        }
                        val phaseLabel = if (subFolderLabel != null) {
                            "Kompresi [$subFolderLabel] (${overallCompletedOps}/${totalOpsCount})"
                        } else {
                            "Kompresi (${overallCompletedOps}/${totalOpsCount})"
                        }
                        _uiState.update {
                            it.copy(
                                batchProgress = it.batchProgress.copy(
                                    isUploadingToDrive = false,
                                    currentPhase = phaseLabel,
                                    currentIndex = overallCompletedOps,
                                    currentFileName = item.displayName,
                                    completedOriginalBytes = totalOriginal,
                                    completedCompressedBytes = totalCompressed,
                                    failedCount = failures
                                )
                            )
                        }

                        val estimatedCaptureMs = FormatUtils.resolveExifTimestampMs(
                            source = activeCompConfig.exifDateSource,
                            metadata = item.exifMetadata,
                            fallbackModifiedMs = item.lastModifiedMs,
                            customEpochMs = activeCompConfig.customExifEpochMs
                        )
                        val estimatedDeltaSec = prevCaptureEpochMs?.let { (estimatedCaptureMs - it) / 1000L }
                        val compactBurstComment = if (activeCompConfig.preserveCameraExif) {
                            ExifBinaryHelper.buildCompactUserComment(
                                frameIndex = frameNumber,
                                frameTotal = queue.size,
                                captureEpochMs = estimatedCaptureMs,
                                deltaFromPreviousSec = estimatedDeltaSec
                            ).ifBlank { null }
                        } else {
                            null
                        }

                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                val processed = imageProcessor.processPhoto(
                                    sourceItem = item,
                                    compression = activeCompConfig,
                                    watermark = state.watermarkConfig,
                                    logoBitmap = logo,
                                    burstUserComment = compactBurstComment
                                )
                                val effectiveFolderName = if (state.saveDestination == SaveDestination.GALLERY && subFolderLabel != null) {
                                    "${state.compressionConfig.customFolderName}/$subFolderLabel"
                                } else {
                                    state.compressionConfig.customFolderName
                                }

                                val saved = mediaRepository.saveCompressedImage(
                                    bytes = processed.bytes,
                                    sourceName = item.displayName,
                                    format = processed.formatUsed,
                                    destination = state.saveDestination,
                                    customTreeUri = state.customOutputFolder?.treeUri,
                                    customFolderName = effectiveFolderName,
                                    preserveOriginalFileName = state.compressionConfig.preserveOriginalFileName
                                )
                                processed to saved
                            }
                        }

                        outcome.onSuccess { (processed, saved) ->
                            val origBytes = if (item.sizeBytes > 0L) item.sizeBytes else processed.bytes.size.toLong()
                            val compBytes = processed.bytes.size.toLong()
                            totalOriginal += origBytes
                            totalCompressed += compBytes

                            val finalCaptureMs = processed.captureEpochMs.takeIf { it > 0L } ?: estimatedCaptureMs
                            val finalDeltaSec = prevCaptureEpochMs?.let { (finalCaptureMs - it) / 1000L }
                            prevCaptureEpochMs = finalCaptureMs

                            val burstContext = ExifBinaryHelper.buildBurstContextText(
                                frameIndex = frameNumber,
                                frameTotal = queue.size,
                                fileName = saved.fileName,
                                captureEpochMs = finalCaptureMs,
                                deltaFromPreviousSec = finalDeltaSec
                            )

                            val resultId = UUID.randomUUID().toString()
                            newResults.add(
                                CompressedResultItem(
                                    id = resultId,
                                    sourceName = if (subFolderLabel != null) "[$subFolderLabel] ${item.displayName}" else item.displayName,
                                    outputName = saved.fileName,
                                    outputUri = saved.uri,
                                    originalBytes = origBytes,
                                    compressedBytes = compBytes,
                                    outputWidth = processed.width,
                                    outputHeight = processed.height,
                                    qualityUsed = processed.qualityUsed,
                                    format = processed.formatUsed,
                                    savedLocationLabel = saved.locationLabel,
                                    driveUploaded = false,
                                    exifTimestampLabel = processed.resolvedExifTimestampLabel,
                                    captureEpochMs = finalCaptureMs,
                                    deltaFromPreviousSec = finalDeltaSec,
                                    frameIndex = frameNumber,
                                    frameTotal = queue.size,
                                    burstContextText = burstContext,
                                    thumbnailStripped = processed.thumbnailStripped,
                                    hash12 = processed.hash12,
                                    timestampMs = System.currentTimeMillis()
                                )
                            )
                            manifestMetaByResultId[resultId] = ManifestEntry(
                                origFileName = saved.fileName,
                                driveFileId = null,
                                hash12 = processed.hash12,
                                dateTimeOriginal = processed.dateTimeOriginal ?: item.exifMetadata.dateTimeOriginal,
                                subSecTimeOriginal = processed.subSecTimeOriginal ?: item.exifMetadata.subSecTimeOriginal,
                                status = "ready"
                            )
                        }.onFailure {
                            failures++
                        }
                    }
                }

                // TAHAP 2: Lanjut upload ke Google Drive dengan subfolder otomatis jika preset aktif
                if (uploadToDrive && newResults.isNotEmpty()) {
                    val driveAccount = withContext(Dispatchers.IO) {
                        googleDriveUploader.getConnectedAccount(state.compressionConfig.googleDriveAccountEmail)
                    }
                    if (driveAccount == null) {
                        driveErrorDetail = "Akun Google Drive belum terhubung. Foto tersimpan di perangkat."
                        driveUploadFailures = newResults.size
                    } else if (!googleDriveUploader.isNetworkAvailable()) {
                        driveErrorDetail = "Koneksi internet terputus. Foto tersimpan di perangkat — ketuk Coba Lagi saat internet aktif."
                        driveUploadFailures = newResults.size
                    } else {
                        // Pastikan folder utama Google Drive
                        val mainFolderOutcome = withContext(Dispatchers.IO) {
                            googleDriveUploader.ensureDedicatedFolder(
                                account = driveAccount,
                                folderName = state.compressionConfig.googleDriveFolderName,
                                preferredFolderId = state.compressionConfig.googleDriveFolderId
                            )
                        }
                        val mainDriveFolderId = when (mainFolderOutcome) {
                            is DriveApiResult.Success -> {
                                driveFolderLink = mainFolderOutcome.data.webViewLink
                                updateCompression { it.copy(googleDriveFolderId = mainFolderOutcome.data.id) }
                                mainFolderOutcome.data.id
                            }
                            else -> null
                        }

                        if (mainDriveFolderId == null) {
                            driveErrorDetail = "Gagal menyiapkan folder utama di Google Drive."
                            driveUploadFailures = newResults.size
                        } else {
                            // Buat / gunakan subfolder sesi: session_{YYYYMMDD_HHmm} di dalam folder utama Drive
                            val sessionDriveFolder = withContext(Dispatchers.IO) {
                                googleDriveUploader.findOrCreateSubfolder(
                                    account = driveAccount,
                                    folderName = sessionId,
                                    parentFolderId = mainDriveFolderId
                                )
                            }
                            val targetSessionFolderId = sessionDriveFolder?.id ?: mainDriveFolderId
                            if (sessionDriveFolder?.webViewLink != null) {
                                driveFolderLink = sessionDriveFolder.webViewLink
                            }
                            val subfolderIdMap = mapOf(sessionId to targetSessionFolderId)

                            val uploadBatches = newResults.chunked(200)
                            var overallUploaded = 0

                            _uiState.update {
                                it.copy(
                                    batchProgress = it.batchProgress.copy(
                                        driveTotalCount = newResults.size,
                                        driveTotalBatches = uploadBatches.size
                                    )
                                )
                            }

                            uploadBatches.forEachIndexed { batchIdx, batchItems ->
                                if (batchIdx > 0) {
                                    _uiState.update {
                                        it.copy(
                                            batchProgress = it.batchProgress.copy(
                                                isUploadingToDrive = true,
                                                currentPhase = "Jeda 1 detik sebelum Batch ${batchIdx + 1}/${uploadBatches.size}...",
                                                driveCurrentBatch = batchIdx + 1
                                            )
                                        )
                                    }
                                    delay(1000L)
                                }

                                batchItems.forEachIndexed { itemInBatchIdx, resultItem ->
                                    val targetSubId = targetSessionFolderId

                                    _uiState.update {
                                        it.copy(
                                            batchProgress = it.batchProgress.copy(
                                                isUploadingToDrive = true,
                                                currentPhase = "Upload Drive: Batch ${batchIdx + 1}/${uploadBatches.size} (${itemInBatchIdx + 1}/${batchItems.size})",
                                                currentFileName = resultItem.outputName,
                                                driveUploadedCount = overallUploaded,
                                                driveCurrentBatch = batchIdx + 1,
                                                driveTotalBatches = uploadBatches.size
                                            )
                                        )
                                    }

                                    val uploadAttempt = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val bytes = getApplication<Application>().contentResolver
                                                .openInputStream(resultItem.outputUri)?.use { it.readBytes() }
                                                ?: throw IllegalStateException("File hasil tidak dapat dibaca")

                                            googleDriveUploader.uploadFileToDrive(
                                                account = driveAccount,
                                                bytes = bytes,
                                                fileName = resultItem.outputName,
                                                mimeType = resultItem.format.mimeType,
                                                targetFolderName = state.compressionConfig.googleDriveFolderName,
                                                targetFolderId = targetSubId,
                                                description = resultItem.burstContextText
                                            )
                                        }
                                    }

                                    overallUploaded++
                                    uploadAttempt.onSuccess { uploadedFileId ->
                                        driveUploadedSuccess++
                                        val idxInList = newResults.indexOfFirst { it.id == resultItem.id }
                                        if (idxInList >= 0) {
                                            newResults[idxInList] = newResults[idxInList].copy(
                                                savedLocationLabel = "${newResults[idxInList].savedLocationLabel} + Google Drive",
                                                driveUploaded = true
                                            )
                                        }
                                        manifestMetaByResultId[resultItem.id]?.let { existing ->
                                            manifestMetaByResultId[resultItem.id] = existing.copy(
                                                driveFileId = uploadedFileId,
                                                status = "done"
                                            )
                                        }
                                    }.onFailure { err ->
                                        driveUploadFailures++
                                        manifestMetaByResultId[resultItem.id]?.let { existing ->
                                            manifestMetaByResultId[resultItem.id] = existing.copy(status = "failed")
                                        }
                                        if (driveErrorDetail == null) {
                                            driveErrorDetail = if (GoogleDriveUploader.isLikelyNetworkException(err)) {
                                                "Koneksi internet terputus saat mengunggah ke Google Drive."
                                            } else {
                                                err.localizedMessage ?: "Sebagian file gagal diunggah ke Google Drive."
                                            }
                                        }
                                    }

                                    _uiState.update {
                                        it.copy(
                                            batchProgress = it.batchProgress.copy(
                                                driveUploadedCount = overallUploaded
                                            )
                                        )
                                    }
                                }
                            }

                            // Simpan & unggah manifest.json ke subfolder sesi Google Drive yang sama
                            withContext(Dispatchers.IO) {
                                val sessionDir = File(getApplication<Application>().cacheDir, sessionId).apply { mkdirs() }
                                val (manifestJsonFile, _) = ManifestExporter.writeSessionManifestFiles(
                                    sessionDir = sessionDir,
                                    entries = manifestMetaByResultId.values.toList(),
                                    sessionId = sessionId
                                )
                                runCatching {
                                    googleDriveUploader.uploadFileToDrive(
                                        account = driveAccount,
                                        bytes = manifestJsonFile.readBytes(),
                                        fileName = "manifest.json",
                                        mimeType = "application/json",
                                        targetFolderName = sessionId,
                                        targetFolderId = targetSessionFolderId,
                                        description = "Manifest sesi $sessionId"
                                    )
                                }
                            }
                        }
                    }
                }

                val savedPercent = FormatUtils.calculateSavingsPercent(totalOriginal, totalCompressed)
                val driveInfo = when {
                    uploadToDrive && driveUploadedSuccess > 0 && driveUploadFailures == 0 ->
                        " • $driveUploadedSuccess diunggah ke Drive"
                    uploadToDrive && driveUploadedSuccess > 0 && driveUploadFailures > 0 ->
                        " • $driveUploadedSuccess Drive OK, $driveUploadFailures gagal"
                    uploadToDrive && driveUploadFailures > 0 ->
                        " • Upload Drive gagal ($driveUploadFailures)"
                    else -> ""
                }
                val skippedInfo = if (skippedSmallCount > 0) " • $skippedSmallCount dilewati (sudah kecil)" else ""
                val summaryMsg = when {
                    newResults.isNotEmpty() ->
                        "${newResults.size} file disimpan$driveInfo$skippedInfo • Hemat $savedPercent%"
                    skippedSmallCount > 0 ->
                        "Semua foto ($skippedSmallCount) sudah ≤ ${state.compressionConfig.targetSizeKb} KB, tidak dikompres ulang."
                    else ->
                        "Gagal memproses foto."
                }

                // Catat sesi ke Riwayat Sesi Room (termasuk mode proses langsung)
                if (newResults.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        val fgEntities = newResults.mapIndexed { idx, res ->
                            val manifest = manifestMetaByResultId[res.id]
                            val hashKey = res.hash12?.takeIf { it.isNotBlank() } ?: res.id.take(12)
                            QueueItemEntity(
                                sessionId = sessionId,
                                hash12 = hashKey,
                                sequenceIndex = idx + 1,
                                sourceUri = res.outputUri.toString(),
                                origName = res.sourceName,
                                outputFileName = res.outputName,
                                mimeType = res.format.mimeType,
                                originalBytes = res.originalBytes,
                                compressedBytes = res.compressedBytes,
                                width = res.outputWidth,
                                height = res.outputHeight,
                                sizeKB = res.compressedBytes / 1024.0,
                                dateTimeOriginal = manifest?.dateTimeOriginal,
                                subSecTimeOriginal = manifest?.subSecTimeOriginal,
                                driveFileId = manifest?.driveFileId,
                                driveFolderId = driveFolderLink?.substringAfterLast("/")?.takeIf { it.isNotBlank() },
                                status = manifest?.status ?: "done",
                                burstContextText = res.burstContextText
                            )
                        }
                        queueRepository.enqueueItems(fgEntities)
                        queueRepository.exportManifestFiles(sessionId, getApplication<Application>().cacheDir)
                    }
                    observeQueueSession(sessionId)
                }

                _uiState.update {
                    it.copy(
                        batchProgress = BatchProgress(isRunning = false),
                        results = newResults + it.results,
                        googleDriveFolderLink = driveFolderLink ?: it.googleDriveFolderLink,
                        driveUploadError = driveErrorDetail,
                        activeTab = if (newResults.isNotEmpty()) StudioTab.RESULTS else it.activeTab,
                        snackbarMessage = summaryMsg
                    )
                }

                if (uploadToDrive && driveUploadedSuccess > 0) {
                    refreshDriveQuota(state.compressionConfig.googleDriveAccountEmail)
                    refreshDriveFiles()
                }
                refreshTempCacheSize()
            } catch (_: CancellationException) {
                if (newResults.isEmpty()) {
                    runCatching {
                        File(getApplication<Application>().cacheDir, sessionId).deleteRecursively()
                    }
                }
                _uiState.update {
                    it.copy(
                        batchProgress = BatchProgress(isRunning = false),
                        results = newResults + it.results,
                        googleDriveFolderLink = driveFolderLink ?: it.googleDriveFolderLink,
                        driveUploadError = driveErrorDetail,
                        snackbarMessage = "Proses dibatalkan (${newResults.size} file tersimpan, $driveUploadedSuccess diunggah ke Drive)."
                    )
                }
            }
        }
    }

    fun retryPendingDriveUploads() {
        val state = _uiState.value
        if (state.batchProgress.isRunning) return
        val pendingItems = state.results.filter { !it.driveUploaded }
        if (pendingItems.isEmpty()) {
            _uiState.update { it.copy(driveUploadError = null) }
            return
        }

        processJob = viewModelScope.launch {
            val driveAccount = withContext(Dispatchers.IO) {
                googleDriveUploader.getConnectedAccount(state.compressionConfig.googleDriveAccountEmail)
            }
            if (driveAccount == null) {
                _uiState.update {
                    it.copy(
                        driveUploadError = "Akun Google Drive belum terhubung.",
                        snackbarMessage = "Hubungkan akun Google Drive terlebih dahulu."
                    )
                }
                return@launch
            }
            if (!googleDriveUploader.isNetworkAvailable()) {
                val msg = "Koneksi internet masih terputus. Periksa Wi-Fi atau data seluler lalu coba lagi."
                _uiState.update { it.copy(driveUploadError = msg, snackbarMessage = msg) }
                return@launch
            }

            val uploadBatches = pendingItems.chunked(200)
            _uiState.update {
                it.copy(
                    driveUploadError = null,
                    batchProgress = BatchProgress(
                        isRunning = true,
                        currentPhase = "Mengunggah ulang ${pendingItems.size} foto ke Google Drive...",
                        currentIndex = pendingItems.size,
                        totalCount = pendingItems.size,
                        currentFileName = pendingItems.first().outputName,
                        isUploadingToDrive = true,
                        driveUploadedCount = 0,
                        driveTotalCount = pendingItems.size,
                        driveCurrentBatch = 1,
                        driveTotalBatches = uploadBatches.size
                    )
                )
            }

            var uploadedSuccess = 0
            var uploadFailures = 0
            var overallCount = 0
            var errorDetail: String? = null
            var folderLink: String? = state.googleDriveFolderLink
            val updatedMap = mutableMapOf<String, CompressedResultItem>()

            try {
                val folderOutcome = withContext(Dispatchers.IO) {
                    googleDriveUploader.ensureDedicatedFolder(
                        account = driveAccount,
                        folderName = state.compressionConfig.googleDriveFolderName,
                        preferredFolderId = state.compressionConfig.googleDriveFolderId
                    )
                }
                val resolvedFolderId = when (folderOutcome) {
                    is DriveApiResult.Success -> {
                        folderLink = folderOutcome.data.webViewLink
                        folderOutcome.data.id
                    }
                    is DriveApiResult.NetworkError -> {
                        errorDetail = folderOutcome.message
                        null
                    }
                    is DriveApiResult.AuthError -> {
                        errorDetail = folderOutcome.message
                        null
                    }
                    is DriveApiResult.ApiError -> {
                        errorDetail = folderOutcome.message
                        null
                    }
                }

                val sessionFolderId = if (resolvedFolderId != null) {
                    val sessionName = state.queueSummary.sessionId?.takeIf { it.startsWith("session_") }
                        ?: FormatUtils.buildSessionId()
                    val sub = withContext(Dispatchers.IO) {
                        googleDriveUploader.findOrCreateSubfolder(
                            account = driveAccount,
                            folderName = sessionName,
                            parentFolderId = resolvedFolderId
                        )
                    }
                    if (sub?.webViewLink != null) {
                        folderLink = sub.webViewLink
                    }
                    sub?.id ?: resolvedFolderId
                } else {
                    state.compressionConfig.googleDriveFolderId
                }

                if (errorDetail == null) {
                    uploadBatches.forEachIndexed { batchIdx, batchItems ->
                        if (batchIdx > 0) {
                            _uiState.update {
                                it.copy(
                                    batchProgress = it.batchProgress.copy(
                                        currentPhase = "Jeda 1 detik sebelum Batch ${batchIdx + 1}/${uploadBatches.size}...",
                                        driveCurrentBatch = batchIdx + 1
                                    )
                                )
                            }
                            delay(1000L)
                        }

                        batchItems.forEachIndexed { itemIdx, item ->
                            _uiState.update {
                                it.copy(
                                    batchProgress = it.batchProgress.copy(
                                        currentPhase = "Upload Ulang Drive: Batch ${batchIdx + 1}/${uploadBatches.size} (${itemIdx + 1}/${batchItems.size})",
                                        currentFileName = item.outputName,
                                        driveUploadedCount = overallCount,
                                        driveCurrentBatch = batchIdx + 1
                                    )
                                )
                            }

                            val attempt = withContext(Dispatchers.IO) {
                                runCatching {
                                    val bytes = getApplication<Application>().contentResolver
                                        .openInputStream(item.outputUri)?.use { it.readBytes() }
                                        ?: throw IllegalStateException("File hasil tidak dapat dibaca")

                                    googleDriveUploader.uploadFileToDrive(
                                        account = driveAccount,
                                        bytes = bytes,
                                        fileName = item.outputName,
                                        mimeType = item.format.mimeType,
                                        targetFolderName = state.compressionConfig.googleDriveFolderName,
                                        targetFolderId = sessionFolderId,
                                        description = item.burstContextText
                                    )
                                }
                            }

                            overallCount++
                            attempt.onSuccess {
                                uploadedSuccess++
                                updatedMap[item.id] = item.copy(
                                    savedLocationLabel = if (item.savedLocationLabel.endsWith("Google Drive")) {
                                        item.savedLocationLabel
                                    } else {
                                        "${item.savedLocationLabel} + Google Drive"
                                    },
                                    driveUploaded = true
                                )
                            }.onFailure { err ->
                                uploadFailures++
                                if (errorDetail == null) {
                                    errorDetail = if (GoogleDriveUploader.isLikelyNetworkException(err)) {
                                        "Koneksi internet terputus saat mengunggah ke Google Drive."
                                    } else {
                                        err.localizedMessage ?: "Gagal mengunggah beberapa file ke Google Drive."
                                    }
                                }
                            }

                            _uiState.update {
                                it.copy(
                                    batchProgress = it.batchProgress.copy(
                                        driveUploadedCount = overallCount
                                    )
                                )
                            }
                        }
                    }
                } else {
                    uploadFailures = pendingItems.size
                }

                _uiState.update { current ->
                    current.copy(
                        batchProgress = BatchProgress(isRunning = false),
                        results = current.results.map { updatedMap[it.id] ?: it },
                        googleDriveFolderLink = folderLink ?: current.googleDriveFolderLink,
                        driveUploadError = errorDetail,
                        snackbarMessage = if (uploadedSuccess > 0 && uploadFailures == 0) {
                            "$uploadedSuccess foto berhasil diunggah ke Google Drive."
                        } else {
                            errorDetail ?: "Upload Drive: $uploadedSuccess berhasil, $uploadFailures gagal."
                        }
                    )
                }

                if (uploadedSuccess > 0) {
                    refreshDriveQuota(state.compressionConfig.googleDriveAccountEmail)
                    refreshDriveFiles()
                }
            } catch (_: CancellationException) {
                _uiState.update { current ->
                    current.copy(
                        batchProgress = BatchProgress(isRunning = false),
                        results = current.results.map { updatedMap[it.id] ?: it },
                        snackbarMessage = "Upload ulang dibatalkan ($uploadedSuccess berhasil)."
                    )
                }
            }
        }
    }

    fun cancelProcessing() {
        processJob?.cancel()
    }

    fun clearResults() {
        _uiState.update { it.copy(results = emptyList()) }
    }

    private fun resolveLogoBitmap(config: WatermarkConfig): Bitmap? {
        if (!config.enabled || config.type != WatermarkType.IMAGE || config.imageUri == null) {
            return null
        }
        val uri = config.imageUri
        val existing = cachedLogoBitmap
        if (cachedLogoUri == uri && existing != null && !existing.isRecycled) {
            return existing
        }
        val decoded = imageProcessor.decodeLogoBitmap(uri)
        cachedLogoUri = uri
        cachedLogoBitmap = decoded
        return decoded
    }

    override fun onCleared() {
        super.onCleared()
        cachedLogoBitmap?.recycle()
        cachedLogoBitmap = null
    }
}
