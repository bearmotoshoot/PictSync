package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.engine.FormatUtils
import com.example.model.ProcessingMode
import com.example.model.StudioTab
import com.example.ui.components.BatchProgressDialog
import com.example.ui.components.CompressionControlsPanel
import com.example.ui.components.GoogleDriveFolderPickerDialog
import com.example.ui.components.PremiumButton
import com.example.ui.components.ProcessActionChoiceDialog
import com.example.ui.components.ResultsPanel
import com.example.ui.components.SavePresetDialog
import com.example.ui.components.SavedPresetsBar
import com.example.ui.components.SettingsControlsPanel
import com.example.ui.components.StudioPreviewArea
import com.example.ui.components.WatermarkControlsPanel
import com.example.ui.components.WatermarkStylePresetsDialog
import com.example.ui.components.WorkflowPresetsDialog
import com.example.ui.theme.FotoPressTheme

@Composable
fun FotoPressScreen(
    viewModel: FotoPressViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showWorkflowPresetsDialog by remember { mutableStateOf(false) }
    var showWatermarkStylePresetsDialog by remember { mutableStateOf(false) }
    var showProcessChoiceDialog by remember { mutableStateOf(false) }
    var showDriveFolderPickerDialog by remember { mutableStateOf(false) }
    var pendingBgUploadFlag by remember { mutableStateOf<Boolean?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingBgUploadFlag?.let { flag ->
            pendingBgUploadFlag = null
            viewModel.startBackgroundQueue(flag)
        }
    }

    val startBgQueueWithNotifCheck: (Boolean) -> Unit = { uploadToDrive ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingBgUploadFlag = uploadToDrive
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startBackgroundQueue(uploadToDrive)
        }
    }

    val exportManifestAndShare: (String?, Boolean) -> Unit = { targetSessionId, asCsv ->
        scope.launch {
            val file = viewModel.getOrCreateManifestFile(asCsv = asCsv, sessionId = targetSessionId)
            if (file == null || !file.exists()) {
                Toast.makeText(context, "Belum ada sesi antrean untuk diekspor", Toast.LENGTH_SHORT).show()
            } else {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val mime = if (asCsv) "text/csv" else "application/json"
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Ekspor ${file.name}"))
            }
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (uiState.activeTab != StudioTab.COMPRESS) {
        BackHandler {
            viewModel.setActiveTab(StudioTab.COMPRESS)
        }
    }

    val singlePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.onSinglePhotoPicked(it) }
    }

    val sourceFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.onFolderPicked(it) }
    }

    val outputFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.onOutputFolderPicked(it) }
    }

    val watermarkLogoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.onWatermarkLogoPicked(it) }
    }

    val googleDriveSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.handleGoogleDriveSignInResult(result.data)
    }

    val launchSinglePicker = {
        singlePhotoLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }
    val launchLogoPicker = {
        watermarkLogoLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }
    val launchGoogleSignIn = {
        try {
            googleDriveSignInLauncher.launch(viewModel.getGoogleDriveSignInIntent())
        } catch (_: Exception) {
            viewModel.connectGoogleDrive()
        }
    }

    FotoPressTheme(themeChoice = uiState.compressionConfig.themeStyle) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                val activeOutputLabel = uiState.customOutputFolder?.displayName
                    ?: "Galeri/${uiState.compressionConfig.customFolderName.ifBlank { "PictSync" }}"
                StudioTopBar(
                    driveEmail = uiState.compressionConfig.googleDriveAccountEmail,
                    outputLabel = activeOutputLabel,
                    hasUnsavedChanges = uiState.hasUnsavedChanges,
                    onSavePresetClick = { showSavePresetDialog = true }
                )
            },
            bottomBar = {
                StudioBottomActionBar(
                    uiState = uiState,
                    onProcessClick = { showProcessChoiceDialog = true }
                )
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                val isWide = maxWidth >= 760.dp
                val pinPreview = !isWide && maxHeight >= 460.dp
                val compactPreviewHeight = (maxHeight * 0.22f).coerceIn(132.dp, 184.dp)

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.95f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StudioPreviewArea(
                                uiState = uiState,
                                onPickSinglePhoto = launchSinglePicker,
                                onPickFolder = { sourceFolderLauncher.launch(null) },
                                onToggleSubfolders = viewModel::toggleIncludeSubfolders,
                                onRemoveBatchPhoto = viewModel::removeBatchPhoto,
                                onClearSelection = viewModel::clearSelection,
                                onPrevBatchSample = viewModel::prevBatchSample,
                                onNextBatchSample = viewModel::nextBatchSample,
                                onSelectBatchSample = viewModel::selectBatchSample,
                                compact = false
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.05f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (uiState.savedPresets.isNotEmpty() || uiState.hasUnsavedChanges) {
                                SavedPresetsBar(
                                    presets = uiState.savedPresets,
                                    activePresetId = uiState.activePresetId,
                                    hasUnsavedChanges = uiState.hasUnsavedChanges,
                                    onSaveDefaultClick = viewModel::saveCurrentDefaultSettings,
                                    onSaveNamedPresetClick = { showSavePresetDialog = true },
                                    onApplyPreset = viewModel::applySavedPreset,
                                    onDeletePreset = viewModel::deleteSavedPreset
                                )
                            }
                            FloatingStudioTabBar(
                                activeTab = uiState.activeTab,
                                watermarkEnabled = uiState.watermarkConfig.enabled,
                                resultsCount = uiState.results.size,
                                onTabSelected = viewModel::setActiveTab
                            )
                            StudioTabContent(
                                uiState = uiState,
                                viewModel = viewModel,
                                onPickLogo = launchLogoPicker,
                                onPickOutputFolder = { outputFolderLauncher.launch(null) },
                                onConnectGoogleDrive = launchGoogleSignIn,
                                onOpenDriveFolderPicker = { showDriveFolderPickerDialog = true },
                                onOpenWorkflowPresets = { showWorkflowPresetsDialog = true },
                                onOpenWatermarkStylePresets = { showWatermarkStylePresetsDialog = true },
                                onExportManifest = exportManifestAndShare
                            )
                        }
                    }
                } else if (pinPreview) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val hideTopPreview = uiState.activeTab == StudioTab.WATERMARK && uiState.watermarkConfig.enabled
                        if (!hideTopPreview) {
                            StudioPreviewArea(
                                uiState = uiState,
                                onPickSinglePhoto = launchSinglePicker,
                                onPickFolder = { sourceFolderLauncher.launch(null) },
                                onToggleSubfolders = viewModel::toggleIncludeSubfolders,
                                onRemoveBatchPhoto = viewModel::removeBatchPhoto,
                                onClearSelection = viewModel::clearSelection,
                                onPrevBatchSample = viewModel::prevBatchSample,
                                onNextBatchSample = viewModel::nextBatchSample,
                                onSelectBatchSample = viewModel::selectBatchSample,
                                compact = true,
                                previewHeight = compactPreviewHeight
                            )
                        }

                        FloatingStudioTabBar(
                            activeTab = uiState.activeTab,
                            watermarkEnabled = uiState.watermarkConfig.enabled,
                            resultsCount = uiState.results.size,
                            onTabSelected = viewModel::setActiveTab
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (uiState.savedPresets.isNotEmpty() || uiState.hasUnsavedChanges) {
                                SavedPresetsBar(
                                    presets = uiState.savedPresets,
                                    activePresetId = uiState.activePresetId,
                                    hasUnsavedChanges = uiState.hasUnsavedChanges,
                                    onSaveDefaultClick = viewModel::saveCurrentDefaultSettings,
                                    onSaveNamedPresetClick = { showSavePresetDialog = true },
                                    onApplyPreset = viewModel::applySavedPreset,
                                    onDeletePreset = viewModel::deleteSavedPreset
                                )
                            }

                            StudioTabContent(
                                uiState = uiState,
                                viewModel = viewModel,
                                onPickLogo = launchLogoPicker,
                                onPickOutputFolder = { outputFolderLauncher.launch(null) },
                                onConnectGoogleDrive = launchGoogleSignIn,
                                onOpenDriveFolderPicker = { showDriveFolderPickerDialog = true },
                                onOpenWorkflowPresets = { showWorkflowPresetsDialog = true },
                                onOpenWatermarkStylePresets = { showWatermarkStylePresetsDialog = true },
                                onExportManifest = exportManifestAndShare
                            )

                            Spacer(Modifier.height(8.dp))
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!(uiState.activeTab == StudioTab.WATERMARK && uiState.watermarkConfig.enabled)) {
                            StudioPreviewArea(
                                uiState = uiState,
                                onPickSinglePhoto = launchSinglePicker,
                                onPickFolder = { sourceFolderLauncher.launch(null) },
                                onToggleSubfolders = viewModel::toggleIncludeSubfolders,
                                onRemoveBatchPhoto = viewModel::removeBatchPhoto,
                                onClearSelection = viewModel::clearSelection,
                                onPrevBatchSample = viewModel::prevBatchSample,
                                onNextBatchSample = viewModel::nextBatchSample,
                                onSelectBatchSample = viewModel::selectBatchSample,
                                compact = true,
                                previewHeight = 140.dp
                            )
                        }

                        if (uiState.savedPresets.isNotEmpty() || uiState.hasUnsavedChanges) {
                            SavedPresetsBar(
                                presets = uiState.savedPresets,
                                activePresetId = uiState.activePresetId,
                                hasUnsavedChanges = uiState.hasUnsavedChanges,
                                onSaveDefaultClick = viewModel::saveCurrentDefaultSettings,
                                onSaveNamedPresetClick = { showSavePresetDialog = true },
                                onApplyPreset = viewModel::applySavedPreset,
                                onDeletePreset = viewModel::deleteSavedPreset
                            )
                        }

                        FloatingStudioTabBar(
                            activeTab = uiState.activeTab,
                            watermarkEnabled = uiState.watermarkConfig.enabled,
                            resultsCount = uiState.results.size,
                            onTabSelected = viewModel::setActiveTab
                        )

                        StudioTabContent(
                            uiState = uiState,
                            viewModel = viewModel,
                            onPickLogo = launchLogoPicker,
                            onPickOutputFolder = { outputFolderLauncher.launch(null) },
                            onConnectGoogleDrive = launchGoogleSignIn,
                            onOpenDriveFolderPicker = { showDriveFolderPickerDialog = true },
                            onOpenWorkflowPresets = { showWorkflowPresetsDialog = true },
                            onOpenWatermarkStylePresets = { showWatermarkStylePresetsDialog = true },
                            onExportManifest = exportManifestAndShare
                        )

                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }

    SavePresetDialog(
        visible = showSavePresetDialog,
        onDismiss = { showSavePresetDialog = false },
        onSaveDefault = viewModel::saveCurrentDefaultSettings,
        onSaveNamed = viewModel::saveNamedPreset
    )

    WorkflowPresetsDialog(
        visible = showWorkflowPresetsDialog,
        onDismiss = { showWorkflowPresetsDialog = false },
        onSelectPreset = viewModel::applyWorkflowPreset
    )

    WatermarkStylePresetsDialog(
        visible = showWatermarkStylePresetsDialog,
        onDismiss = { showWatermarkStylePresetsDialog = false },
        onSelectPreset = viewModel::applyWatermarkStylePreset
    )

    val pendingCount = if (uiState.mode == ProcessingMode.BATCH) uiState.batchPhotos.size else if (uiState.singlePhoto != null) 1 else 0
    ProcessActionChoiceDialog(
        visible = showProcessChoiceDialog,
        photoCount = pendingCount,
        formatLabel = uiState.compressionConfig.format.label,
        preserveOriginalFileName = uiState.compressionConfig.preserveOriginalFileName,
        googleDriveAccountEmail = uiState.compressionConfig.googleDriveAccountEmail,
        googleDriveFolderName = uiState.compressionConfig.googleDriveFolderName,
        googleDriveFolderId = uiState.compressionConfig.googleDriveFolderId,
        onGoogleDriveAccountEmailChange = viewModel::updateGoogleDriveAccountEmail,
        onGoogleDriveFolderNameChange = viewModel::updateGoogleDriveFolderName,
        onOpenDriveFolderPicker = { showDriveFolderPickerDialog = true },
        onConnectGoogleDriveClick = launchGoogleSignIn,
        onCompressOnly = { viewModel.processAndSave(uploadToDrive = false) },
        onCompressAndUpload = { viewModel.processAndSave(uploadToDrive = true) },
        onStartBackgroundQueue = startBgQueueWithNotifCheck,
        onDismiss = { showProcessChoiceDialog = false }
    )

    GoogleDriveFolderPickerDialog(
        visible = showDriveFolderPickerDialog,
        currentFolderName = uiState.compressionConfig.googleDriveFolderName,
        currentFolderId = uiState.compressionConfig.googleDriveFolderId,
        folders = uiState.driveFolders,
        isLoading = uiState.isLoadingDriveFolders,
        onLoadFolders = viewModel::loadDriveFolders,
        onCreateFolder = viewModel::createDriveFolder,
        onSelectFolder = viewModel::selectDriveFolder,
        onApplyFolderInput = viewModel::applyDriveFolderFromInput,
        onDismiss = { showDriveFolderPickerDialog = false }
    )

    BatchProgressDialog(
        progress = uiState.batchProgress,
        onCancel = viewModel::cancelProcessing
    )
}

@Composable
private fun StudioTopBar(
    driveEmail: String?,
    outputLabel: String,
    hasUnsavedChanges: Boolean,
    onSavePresetClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_pictsync_fg_1798748598202),
                        contentDescription = "Ikon aplikasi PictSync",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        if (!driveEmail.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "Drive",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Output: $outputLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            PremiumButton()

            Spacer(Modifier.width(8.dp))

            Surface(
                color = if (hasUnsavedChanges) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shape = RoundedCornerShape(50),
                border = BorderStroke(
                    1.dp,
                    if (hasUnsavedChanges) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onSavePresetClick)
                    .testTag("topbar_save_settings_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (hasUnsavedChanges) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Icon(
                        Icons.Rounded.BookmarkAdd,
                        contentDescription = "Simpan pengaturan",
                        tint = if (hasUnsavedChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Simpan",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasUnsavedChanges) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingStudioTabBar(
    activeTab: StudioTab,
    watermarkEnabled: Boolean,
    resultsCount: Int,
    onTabSelected: (StudioTab) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudioTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val icon = when (tab) {
                    StudioTab.COMPRESS -> Icons.Rounded.Tune
                    StudioTab.WATERMARK -> Icons.AutoMirrored.Rounded.BrandingWatermark
                    StudioTab.RESULTS -> Icons.Rounded.CheckCircle
                    StudioTab.SETTINGS -> Icons.Rounded.Settings
                }
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onTabSelected(tab) }
                        .testTag("tab_${tab.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        BadgedBox(
                            badge = {
                                if (tab == StudioTab.WATERMARK && watermarkEnabled) {
                                    Badge(
                                        containerColor = if (selected) Color.White else MaterialTheme.colorScheme.secondary
                                    )
                                } else if (tab == StudioTab.RESULTS && resultsCount > 0) {
                                    Badge(
                                        containerColor = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                                        contentColor = if (selected) MaterialTheme.colorScheme.primary else Color.White
                                    ) {
                                        Text(resultsCount.toString(), fontSize = 9.sp)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTabContent(
    uiState: StudioUiState,
    viewModel: FotoPressViewModel,
    onPickLogo: () -> Unit,
    onPickOutputFolder: () -> Unit,
    onConnectGoogleDrive: () -> Unit,
    onOpenDriveFolderPicker: () -> Unit,
    onOpenWorkflowPresets: () -> Unit,
    onOpenWatermarkStylePresets: () -> Unit,
    onExportManifest: (sessionId: String?, asCsv: Boolean) -> Unit
) {
    val detectedExifDate = uiState.activePreviewPhoto?.exifMetadata?.dateTimeOriginal

    when (uiState.activeTab) {
        StudioTab.COMPRESS -> {
            CompressionControlsPanel(
                config = uiState.compressionConfig,
                detectedCameraExifDate = detectedExifDate,
                onQualityChange = viewModel::updateQuality,
                onFormatChange = viewModel::updateFormat,
                onDimensionModeChange = viewModel::updateDimensionMode,
                onScalePercentChange = viewModel::updateScalePercent,
                onMaxDimensionsChange = viewModel::updateMaxDimensions,
                onTargetSizeToggle = viewModel::toggleTargetSize,
                onTargetSizeKbChange = viewModel::updateTargetSizeKb,
                onPreserveCameraExifToggle = viewModel::togglePreserveCameraExif,
                onCompressionExifSourceChange = viewModel::updateCompressionExifDateSource,
                onCompressionCustomExifTimeChange = viewModel::updateCompressionCustomExifTime,
                onApplyQuickProfile = viewModel::applyQuickProfile,
                onOpenWorkflowPresets = onOpenWorkflowPresets,
                onToggleSkipAlreadySmallFiles = viewModel::toggleSkipAlreadySmallFiles
            )
        }
        StudioTab.WATERMARK -> {
            WatermarkControlsPanel(
                config = uiState.watermarkConfig,
                detectedCameraExifDate = detectedExifDate,
                previewPhoto = uiState.activePreviewPhoto,
                batchIndex = uiState.batchPreviewIndex,
                batchCount = if (uiState.mode == ProcessingMode.BATCH) uiState.batchPhotos.size else 0,
                onPrevBatchSample = viewModel::prevBatchSample,
                onNextBatchSample = viewModel::nextBatchSample,
                onToggleEnabled = viewModel::toggleWatermarkEnabled,
                onTypeChange = viewModel::updateWatermarkType,
                onTextChange = viewModel::updateWatermarkText,
                onTextColorChange = viewModel::updateWatermarkTextColor,
                onToggleBold = viewModel::toggleWatermarkBold,
                onToggleShadow = viewModel::toggleWatermarkShadow,
                onPickLogo = onPickLogo,
                onSizeChange = viewModel::updateWatermarkSize,
                onOpacityChange = viewModel::updateWatermarkOpacity,
                onPositionXChange = viewModel::updateWatermarkPositionX,
                onPositionYChange = viewModel::updateWatermarkPositionY,
                onPreviewPositionXY = viewModel::previewWatermarkPositionXY,
                onPositionPresetXY = viewModel::updateWatermarkPositionXY,
                onMarginChange = viewModel::updateWatermarkMargin,
                onToggleTiled = viewModel::toggleWatermarkTiled,
                onToggleIncludeExifDateInText = viewModel::toggleIncludeExifDateInText,
                onExifDateSourceChange = viewModel::updateWatermarkExifDateSource,
                onExifDateFormatChange = viewModel::updateWatermarkExifDateFormat,
                onCustomExifTimeChange = viewModel::updateWatermarkCustomExifTime,
                onToggleIncludeCameraInfo = viewModel::toggleIncludeCameraInfo,
                onToggleAdaptiveContrast = viewModel::toggleWatermarkAdaptiveContrast,
                onToggleReadableAuto = viewModel::toggleWatermarkReadableAuto,
                onUpdateLoopDensity = viewModel::updateWatermarkLoopDensity,
                onUpdateLoopAngle = viewModel::updateWatermarkLoopAngle,
                onUpdateLoopAngleDegrees = viewModel::updateWatermarkLoopAngleDegrees,
                onUpdateLoopSpacingX = viewModel::updateWatermarkLoopSpacingX,
                onUpdateLoopSpacingY = viewModel::updateWatermarkLoopSpacingY,
                onToggleLoopStagger = viewModel::toggleWatermarkLoopStagger,
                onResetLoopSettings = viewModel::resetWatermarkLoopSettings,
                onResetPosition = viewModel::resetWatermarkPosition,
                onOpenStylePresets = onOpenWatermarkStylePresets
            )
        }
        StudioTab.RESULTS -> {
            ResultsPanel(
                results = uiState.results,
                customFolderLabel = uiState.customOutputFolder?.displayName,
                googleDriveFolderLink = uiState.googleDriveFolderLink,
                googleDriveAccountEmail = uiState.compressionConfig.googleDriveAccountEmail,
                googleDriveFolderName = uiState.compressionConfig.googleDriveFolderName,
                driveSearchQuery = uiState.driveSearchQuery,
                driveSearchResults = uiState.driveSearchResults,
                isSearchingDriveFiles = uiState.isSearchingDriveFiles,
                driveSearchError = uiState.driveSearchError,
                driveUploadError = uiState.driveUploadError,
                onDriveSearchQueryChange = viewModel::onDriveSearchQueryChange,
                onRefreshDriveFiles = viewModel::refreshDriveFiles,
                onRetryDriveUpload = viewModel::retryPendingDriveUploads,
                onDismissDriveUploadError = viewModel::clearDriveUploadError,
                onConnectGoogleDrive = onConnectGoogleDrive,
                onClearResults = viewModel::clearResults,
                queueSummary = uiState.queueSummary,
                sessionHistory = uiState.sessionHistory,
                onSelectHistorySession = viewModel::selectHistorySession,
                onRetryFailedQueue = viewModel::retryFailedQueueItems,
                onExportManifest = { asCsv -> onExportManifest(null, asCsv) },
                onExportHistoryManifest = { sid, asCsv -> onExportManifest(sid, asCsv) }
            )
        }
        StudioTab.SETTINGS -> {
            SettingsControlsPanel(
                config = uiState.compressionConfig,
                saveDestination = uiState.saveDestination,
                customOutputFolder = uiState.customOutputFolder,
                driveQuota = uiState.driveQuota,
                isLoadingDriveQuota = uiState.isLoadingDriveQuota,
                tempCacheBytes = uiState.tempCacheBytes,
                onClearTempCache = viewModel::clearTempCache,
                onThemeChange = viewModel::updateThemeStyle,
                onStripGpsToggle = viewModel::toggleStripGps,
                onAutoDeleteCacheToggle = viewModel::toggleAutoDeleteCache,
                onWifiOnlyToggle = viewModel::toggleWifiOnlyUpload,
                onRequestBatteryOptimization = viewModel::requestBatteryOptimizationExemption,
                onCustomFolderNameChange = viewModel::updateCustomFolderName,
                onSaveDestinationChange = viewModel::setSaveDestination,
                onPickOutputFolder = onPickOutputFolder,
                onGoogleDriveAccountEmailChange = viewModel::updateGoogleDriveAccountEmail,
                onGoogleDriveFolderNameChange = viewModel::updateGoogleDriveFolderName,
                onConnectGoogleDriveClick = onConnectGoogleDrive,
                onDisconnectGoogleDrive = viewModel::disconnectGoogleDrive,
                onOpenDriveFolderPicker = onOpenDriveFolderPicker,
                onRefreshDriveQuota = { viewModel.refreshDriveQuota() }
            )
        }
    }
}

@Composable
private fun StudioBottomActionBar(
    uiState: StudioUiState,
    onProcessClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val summaryTitle = when {
                    uiState.compressionConfig.targetSizeEnabled ->
                        "Target ≤ ${uiState.compressionConfig.targetSizeKb} KB"
                    else ->
                        "Kualitas ${uiState.compressionConfig.quality}% • ${uiState.compressionConfig.format.label}"
                }
                val summarySub = when {
                    uiState.mode == ProcessingMode.SINGLE && uiState.previewState.estimatedSizeBytes > 0L ->
                        "Estimasi ${FormatUtils.formatBytes(uiState.previewState.estimatedSizeBytes)}" +
                            if (uiState.watermarkConfig.enabled) " + Watermark" else ""
                    uiState.mode == ProcessingMode.BATCH && uiState.batchPhotos.isNotEmpty() ->
                        "${uiState.batchPhotos.size} foto siap" +
                            if (uiState.watermarkConfig.enabled) " + Watermark" else ""
                    else ->
                        if (uiState.watermarkConfig.enabled) "Watermark aktif" else "Pilih foto atau folder"
                }

                Text(
                    text = summaryTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summarySub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onProcessClick,
                enabled = uiState.canProcess,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(46.dp)
                    .testTag("process_and_save_button")
            ) {
                Icon(Icons.Rounded.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                val ctaLabel = if (uiState.mode == ProcessingMode.BATCH && uiState.batchPhotos.isNotEmpty()) {
                    stringResource(R.string.compress_batch_action, uiState.batchPhotos.size)
                } else {
                    stringResource(R.string.compress_and_save)
                }
                Text(ctaLabel, maxLines = 1)
            }
        }
    }
}
