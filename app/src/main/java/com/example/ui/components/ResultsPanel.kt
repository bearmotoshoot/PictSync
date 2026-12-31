package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.FileProvider
import com.example.engine.BurstFrameEntry
import com.example.engine.ExifBinaryHelper
import com.example.engine.FormatUtils
import com.example.model.BatchProgress
import com.example.model.CompressedResultItem
import com.example.model.DriveFileItem
import com.example.model.QueueSummaryState
import com.example.model.SessionHistoryEntry
import kotlinx.coroutines.launch

@Composable
fun ResultsPanel(
    results: List<CompressedResultItem>,
    customFolderLabel: String?,
    googleDriveFolderLink: String?,
    googleDriveAccountEmail: String?,
    googleDriveFolderName: String,
    driveSearchQuery: String,
    driveSearchResults: List<DriveFileItem>,
    isSearchingDriveFiles: Boolean,
    driveSearchError: String?,
    driveUploadError: String?,
    onDriveSearchQueryChange: (String) -> Unit,
    onRefreshDriveFiles: () -> Unit,
    onRetryDriveUpload: () -> Unit,
    onDismissDriveUploadError: () -> Unit,
    onConnectGoogleDrive: () -> Unit,
    onClearResults: () -> Unit,
    queueSummary: QueueSummaryState = QueueSummaryState(),
    sessionHistory: List<SessionHistoryEntry> = emptyList(),
    onSelectHistorySession: (String) -> Unit = {},
    onRetryFailedQueue: () -> Unit = {},
    onExportManifest: (asCsv: Boolean) -> Unit = {},
    onExportHistoryManifest: (sessionId: String, asCsv: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val totalOriginal = results.sumOf { it.originalBytes }
    val totalCompressed = results.sumOf { it.compressedBytes }
    val savedPct = if (totalOriginal > 0) FormatUtils.calculateSavingsPercent(totalOriginal, totalCompressed) else 0
    val rawDest = results.firstOrNull()?.savedLocationLabel ?: customFolderLabel ?: "Pictures/PictSync"
    val localFolderLabel = rawDest.removeSuffix(" + Google Drive").trim()
    val hasDriveUpload = results.any { it.driveUploaded }
    val strippedCount = results.count { it.thumbnailStripped }
    val burstSummaryText = remember(results) {
        val entries = results.filter { !it.burstContextText.isNullOrBlank() }.map { item ->
            BurstFrameEntry(
                outputName = item.outputName,
                frameIndex = item.frameIndex,
                frameTotal = item.frameTotal,
                captureEpochMs = item.captureEpochMs,
                deltaFromPreviousSec = item.deltaFromPreviousSec,
                burstContextText = item.burstContextText
            )
        }
        ExifBinaryHelper.buildBurstRequestSummary(entries)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Producer-Consumer Queue Summary Card (Room + WorkManager)
        if (queueSummary.totalCount > 0) {
            val donePlusFailed = queueSummary.doneCount + queueSummary.failedCount
            val fraction = (donePlusFailed.toFloat() / queueSummary.totalCount.toFloat()).coerceIn(0f, 1f)
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.testTag("queue_summary_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Antrean Latar (Room + WorkManager)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (queueSummary.isWorkerRunning) "Sedang berjalan (producer-consumer)..." else "Sesi: ${queueSummary.sessionId ?: "-"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "${(fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QueueMetricChip("Selesai", queueSummary.doneCount, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        QueueMetricChip("Proses", queueSummary.activeProcessingCount, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        QueueMetricChip("Gagal", queueSummary.failedCount, MaterialTheme.colorScheme.error, Modifier.weight(1f))
                        QueueMetricChip("Antre", queueSummary.pendingCount, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                    }

                    if (queueSummary.failedCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "Daftar Gagal (${queueSummary.failedCount})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                queueSummary.failedEntries.take(3).forEach { failed ->
                                    Text(
                                        text = "• ${failed.fileName}: ${failed.errorMessage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = onRetryFailedQueue,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("retry_failed_queue_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ulangi yang Gagal (${queueSummary.failedCount})")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onExportManifest(false) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_manifest_json_button")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("manifest.json", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onExportManifest(true) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_manifest_csv_button")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ekspor CSV", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Single Google Drive Link Card (shown once only when link exists)
        if (!googleDriveFolderLink.isNullOrBlank()) {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("drive_result_link_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Link Folder Google Drive",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = googleDriveFolderLink,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(googleDriveFolderLink))
                                Toast.makeText(context, "Link Drive disalin ke papan klip", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("copy_drive_link_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Salin Link", maxLines = 1)
                        }

                        Button(
                            onClick = {
                                val browseIntent = Intent(Intent.ACTION_VIEW, Uri.parse(googleDriveFolderLink))
                                val launched = runCatching { context.startActivity(browseIntent) }.isSuccess
                                if (!launched) {
                                    Toast.makeText(context, "Tidak ada aplikasi untuk membuka Google Drive", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_drive_link_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Telusuri Drive", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Network / Upload Error Card with Retry
        if (!driveUploadError.isNullOrBlank()) {
            val hasPendingUploads = results.any { !it.driveUploaded }
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("drive_upload_error_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.WifiOff,
                            contentDescription = "Gangguan koneksi internet",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = driveUploadError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissDriveUploadError
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Tutup peringatan",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (hasPendingUploads) {
                        Button(
                            onClick = onRetryDriveUpload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("retry_drive_upload_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Coba Lagi Upload Drive (${results.count { !it.driveUploaded }} foto)")
                        }
                    }
                }
            }
        }

        if (results.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text("Belum ada foto yang diproses", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Pilih foto atau folder di atas lalu tekan Kompres & Simpan untuk melihat folder hasil.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {

        // Single Output Folder Card (with photo count inside/beside the folder)
        Card(
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.testTag("single_output_folder_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Folder Icon with photo count badge inside/corner
                    Box(
                        modifier = Modifier.size(54.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = "Folder hasil (${results.size} foto)",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(11.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = results.size.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondary
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Folder Output Kompresi",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${results.size} Foto",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = localFolderLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = "Hemat $savedPct% (${FormatUtils.formatBytes(totalOriginal)} → ${FormatUtils.formatBytes(totalCompressed)})" +
                                if (hasDriveUpload) " • Sinkron Drive" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onClearResults,
                        modifier = Modifier.testTag("clear_results_button")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = "Bersihkan daftar hasil",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            results.firstOrNull()?.let { first ->
                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(first.outputUri, first.format.mimeType)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(viewIntent) }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_output_result_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buka Hasil", maxLines = 1)
                    }

                    if (results.size == 1) {
                        val single = results.first()
                        OutlinedButton(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = single.format.mimeType
                                    putExtra(Intent.EXTRA_STREAM, single.outputUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Bagikan ${single.outputName}"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("share_output_result_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Bagikan", maxLines = 1)
                        }
                    }
                }

                if (strippedCount > 0 || burstSummaryText.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val badgeText = if (strippedCount > 0) {
                                "Thumbnail internal dihapus ($strippedCount file) • Siap Base64 ringan"
                            } else {
                                "Teks urutan & jam jepret (burst) siap disalin"
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary
                            )

                            if (burstSummaryText.isNotBlank()) {
                                val previewLines = results
                                    .mapNotNull { it.burstContextText }
                                    .take(3)
                                    .joinToString("\n")
                                val extraCount = (results.count { !it.burstContextText.isNullOrBlank() } - 3).coerceAtLeast(0)
                                Text(
                                    text = if (extraCount > 0) "$previewLines\n... +$extraCount frame lainnya" else previewLines,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )

                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(burstSummaryText))
                                        Toast.makeText(context, "Teks waktu & urutan frame disalin", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("copy_burst_context_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Salin Teks Request (Waktu/Urutan)", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        } // end else (results.isNotEmpty())

        // Real-Time Google Drive File Search Card (Drive API v3, scope drive.file)
        Card(
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.testTag("drive_realtime_search_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cari File di Google Drive",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (!googleDriveAccountEmail.isNullOrBlank()) {
                                "Folder: $googleDriveFolderName • Scope drive.file"
                            } else {
                                "Hubungkan akun Google untuk menelusuri file aplikasi di Drive"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!googleDriveAccountEmail.isNullOrBlank()) {
                        IconButton(
                            onClick = onRefreshDriveFiles,
                            modifier = Modifier.testTag("refresh_drive_files_button")
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Muat ulang daftar file Google Drive",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (googleDriveAccountEmail.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onConnectGoogleDrive,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("results_connect_drive_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Hubungkan Google Drive")
                    }
                } else {
                    OutlinedTextField(
                        value = driveSearchQuery,
                        onValueChange = onDriveSearchQueryChange,
                        placeholder = { Text("Ketik nama file secara real-time...") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = "Cari file Drive")
                        },
                        trailingIcon = {
                            if (driveSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { onDriveSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus kata kunci")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_search_input")
                    )

                    if (isSearchingDriveFiles) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }

                    if (!driveSearchError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drive_search_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = driveSearchError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onRefreshDriveFiles,
                                    modifier = Modifier.testTag("retry_drive_search_button")
                                ) {
                                    Text("Coba Lagi")
                                }
                            }
                        }
                    } else if (!isSearchingDriveFiles && driveSearchResults.isEmpty()) {
                        Text(
                            text = if (driveSearchQuery.isBlank()) {
                                "Belum ada file di folder \"$googleDriveFolderName\"."
                            } else {
                                "Tidak ditemukan file dengan nama \"$driveSearchQuery\"."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (driveSearchResults.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            driveSearchResults.take(20).forEachIndexed { idx, file ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sizeStr = if (file.sizeBytes > 0L) FormatUtils.formatBytes(file.sizeBytes) else "-"
                                        val dateStr = FormatUtils.formatIsoDateForDisplay(file.modifiedTime)
                                        Text(
                                            text = "$sizeStr • $dateStr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!file.webViewLink.isNullOrBlank()) {
                                        IconButton(
                                            onClick = {
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(file.webViewLink))
                                                val opened = runCatching { context.startActivity(intent) }.isSuccess
                                                if (!opened) {
                                                    Toast.makeText(context, "Tidak dapat membuka file Drive", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = "Buka ${file.name} di Google Drive",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Riwayat Sesi (Room SQLite)
        if (sessionHistory.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.testTag("session_history_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Riwayat Sesi (${sessionHistory.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Ketuk sesi untuk melihat rincian atau mengekspor manifest.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    sessionHistory.take(8).forEachIndexed { idx, entry ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                        val isSelected = entry.sessionId == queueSummary.sessionId
                        val histSaved = if (entry.totalOriginalBytes > 0L) {
                            FormatUtils.calculateSavingsPercent(entry.totalOriginalBytes, entry.totalCompressedBytes)
                        } else 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectHistorySession(entry.sessionId) }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.sessionId,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!entry.driveFolderId.isNullOrBlank()) {
                                        Icon(
                                            Icons.Rounded.CloudDone,
                                            contentDescription = "Tersinkron Drive",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${entry.doneCount}/${entry.totalCount} selesai" +
                                        (if (entry.failedCount > 0) " • ${entry.failedCount} gagal" else "") +
                                        (if (entry.totalOriginalBytes > 0L) " • Hemat $histSaved%" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onExportHistoryManifest(entry.sessionId, false) }) {
                                Icon(
                                    Icons.Rounded.Description,
                                    contentDescription = "Ekspor manifest.json ${entry.sessionId}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BatchProgressDialog(
    progress: BatchProgress,
    onCancel: () -> Unit
) {
    if (!progress.isRunning) return

    val compressFraction = if (progress.totalCount > 0) {
        progress.currentIndex.toFloat() / progress.totalCount.toFloat()
    } else 0f

    val driveFraction = if (progress.driveTotalCount > 0) {
        progress.driveUploadedCount.toFloat() / progress.driveTotalCount.toFloat()
    } else 0f

    AlertDialog(
        onDismissRequest = {},
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (progress.isUploadingToDrive) "Mengunggah ke Google Drive" else "Memproses Foto",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = progress.currentPhase,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 1. Progres Kompresi & Simpan Lokal
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Kompresi (${progress.currentIndex}/${progress.totalCount})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${progress.compressPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("compress_progress_percent")
                        )
                    }
                    LinearProgressIndicator(
                        progress = { compressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    if (progress.completedOriginalBytes > 0L) {
                        val saved = FormatUtils.calculateSavingsPercent(
                            progress.completedOriginalBytes,
                            progress.completedCompressedBytes
                        )
                        Text(
                            text = "Hemat $saved% (${FormatUtils.formatBytes(progress.completedOriginalBytes)} → ${FormatUtils.formatBytes(progress.completedCompressedBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                // 2. Progres Upload Google Drive (tampil jika upload dipilih)
                if (progress.driveTotalCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val batchInfo = if (progress.driveTotalBatches > 1) {
                                " • Batch ${progress.driveCurrentBatch.coerceAtLeast(1)}/${progress.driveTotalBatches}"
                            } else ""
                            Text(
                                text = "Upload Drive (${progress.driveUploadedCount}/${progress.driveTotalCount}$batchInfo)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${progress.drivePercent}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.testTag("drive_progress_percent")
                            )
                        }
                        LinearProgressIndicator(
                            progress = { driveFraction.coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = progress.currentFileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_batch_button")
            ) {
                Text("Batalkan")
            }
        }
    )
}

@Composable
fun ProcessActionChoiceDialog(
    visible: Boolean,
    photoCount: Int,
    formatLabel: String,
    preserveOriginalFileName: Boolean,
    googleDriveAccountEmail: String?,
    googleDriveFolderName: String,
    googleDriveFolderId: String?,
    onGoogleDriveAccountEmailChange: (String) -> Unit,
    onGoogleDriveFolderNameChange: (String) -> Unit,
    onOpenDriveFolderPicker: () -> Unit,
    onConnectGoogleDriveClick: () -> Unit,
    onCompressOnly: () -> Unit,
    onCompressAndUpload: () -> Unit,
    onStartBackgroundQueue: (uploadToDrive: Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!visible) return

    var showDriveQuickConfig by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.CloudUpload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("Pilih Metode Penyimpanan", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "$photoCount foto ($formatLabel) • Nama file asli dipertahankan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Target Google Drive", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { showDriveQuickConfig = !showDriveQuickConfig }) {
                                Text(if (showDriveQuickConfig) "Tutup" else "Ubah")
                            }
                        }
                        Text(
                            text = if (!googleDriveAccountEmail.isNullOrBlank()) {
                                val folderSuffix = if (!googleDriveFolderId.isNullOrBlank()) " (Lokasi dipilih)" else ""
                                "Akun: $googleDriveAccountEmail\nFolder: $googleDriveFolderName$folderSuffix"
                            } else {
                                "Akun Google belum diatur (ketuk Ubah / Pilih Akun)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!googleDriveAccountEmail.isNullOrBlank()) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )

                        AnimatedVisibility(visible = showDriveQuickConfig || googleDriveAccountEmail.isNullOrBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                var emailInput by remember(googleDriveAccountEmail) {
                                    mutableStateOf(googleDriveAccountEmail ?: "")
                                }
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = {
                                        val cleaned = it.trim()
                                        emailInput = cleaned
                                        onGoogleDriveAccountEmailChange(cleaned)
                                    },
                                    label = { Text("Email Akun Google") },
                                    placeholder = { Text("nama@gmail.com") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                var folderInput by remember(googleDriveFolderName) {
                                    mutableStateOf(googleDriveFolderName)
                                }
                                OutlinedTextField(
                                    value = folderInput,
                                    onValueChange = {
                                        val cleaned = it.take(40)
                                        folderInput = cleaned
                                        onGoogleDriveFolderNameChange(cleaned)
                                    },
                                    label = { Text("Folder Google Drive") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = onOpenDriveFolderPicker,
                                    enabled = !googleDriveAccountEmail.isNullOrBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pilih Lokasi Folder Drive")
                                }
                                OutlinedButton(
                                    onClick = onConnectGoogleDriveClick,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Pilih Akun Google Sign-In")
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onCompressOnly()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("choice_compress_only_button")
                ) {
                    Text("Kompres & Simpan Saja")
                }

                Button(
                    onClick = {
                        onDismiss()
                        onCompressAndUpload()
                    },
                    enabled = !googleDriveAccountEmail.isNullOrBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("choice_compress_and_upload_button")
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Lanjut Upload ke Google Drive")
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onStartBackgroundQueue(!googleDriveAccountEmail.isNullOrBlank())
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("choice_background_queue_button")
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (!googleDriveAccountEmail.isNullOrBlank()) {
                            "Antrean Latar (WorkManager + Drive)"
                        } else {
                            "Antrean Latar (Lokal)"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun QueueMetricChip(
    label: String,
    count: Int,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
