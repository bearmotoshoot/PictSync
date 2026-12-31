package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.FormatUtils
import com.example.worker.BatteryOptimizationHelper
import com.example.model.AppThemeChoice
import com.example.model.CompressionConfig
import com.example.model.DriveStorageQuota
import com.example.model.OutputFolderInfo
import com.example.model.SaveDestination
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.PurplePrimary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsControlsPanel(
    config: CompressionConfig,
    saveDestination: SaveDestination,
    customOutputFolder: OutputFolderInfo?,
    driveQuota: DriveStorageQuota?,
    isLoadingDriveQuota: Boolean,
    onThemeChange: (AppThemeChoice) -> Unit,
    onQualityPresetChange: (Int) -> Unit = {},
    onRetryMode1280Toggle: (Boolean) -> Unit = {},
    onStripGpsToggle: (Boolean) -> Unit = {},
    onAutoDeleteCacheToggle: (Boolean) -> Unit = {},
    onWifiOnlyToggle: (Boolean) -> Unit = {},
    onRequestBatteryOptimization: () -> Unit = {},
    onPreserveOriginalFileNameToggle: (Boolean) -> Unit,
    onCustomFolderNameChange: (String) -> Unit,
    onSaveDestinationChange: (SaveDestination) -> Unit,
    onPickOutputFolder: () -> Unit,
    onGoogleDriveAccountEmailChange: (String) -> Unit,
    onGoogleDriveFolderNameChange: (String) -> Unit,
    onConnectGoogleDriveClick: () -> Unit,
    onOpenDriveFolderPicker: () -> Unit,
    onRefreshDriveQuota: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isBatteryExempt = remember(config.wifiOnlyUpload) {
        BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
    }
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val cardShape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Pengaturan Ringkas Kompresi, Privasi GPS & Antrean Latar
        Card(
            shape = cardShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.testTag("pipeline_settings_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Kompresi & Antrean Ringkas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "JPEG 4:2:0 • Fit-inside • Producer-Consumer (200/batch)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Kualitas JPEG cepat: 85% / 90%
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text("Kualitas JPEG", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    SingleChoiceSegmentedButtonRow {
                        listOf(85, 90).forEachIndexed { idx, q ->
                            SegmentedButton(
                                selected = config.quality == q,
                                onClick = { onQualityPresetChange(q) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                modifier = Modifier.testTag("quick_quality_$q")
                            ) {
                                Text("$q%")
                            }
                        }
                    }
                }

                // Mode Retry 1280 px
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mode Retry (1280 px)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (config.retryMode1280) "Aktif: 1280×854 / 854×1280 px" else "Standar: 1152×768 / 768×1152 px",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.retryMode1280,
                        onCheckedChange = onRetryMode1280Toggle,
                        modifier = Modifier.testTag("retry_mode_1280_switch")
                    )
                }

                // Hapus GPS (default ON)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.GpsOff, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Hapus GPS", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Koordinat lokasi tidak ikut tersimpan di foto publik",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.stripGps,
                        onCheckedChange = onStripGpsToggle,
                        modifier = Modifier.testTag("strip_gps_switch")
                    )
                }

                // Hapus Cache Otomatis
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Hapus Cache Otomatis", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Hapus file sementara setelah upload Drive terkonfirmasi",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.autoDeleteCacheAfterUpload,
                        onCheckedChange = onAutoDeleteCacheToggle,
                        modifier = Modifier.testTag("auto_delete_cache_switch")
                    )
                }

                // Khusus Wi-Fi
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Khusus Wi-Fi", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Tunda unggah Google Drive saat memakai data seluler",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.wifiOnlyUpload,
                        onCheckedChange = onWifiOnlyToggle,
                        modifier = Modifier.testTag("wifi_only_switch")
                    )
                }

                // Battery Optimization exemption
                OutlinedButton(
                    onClick = onRequestBatteryOptimization,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("battery_optimization_button")
                ) {
                    Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isBatteryExempt) "Pengecualian Baterai Aktif" else "Izinkan Berjalan di Latar (Baterai)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 1. Pemilihan Tema Aplikasi
        Card(
            shape = cardShape,
            border = cardBorder,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("Tema Tampilan Aplikasi", style = MaterialTheme.typography.titleMedium)
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppThemeChoice.entries.forEach { theme ->
                        val swatch = when (theme) {
                            AppThemeChoice.CARBON_BLUE -> ElectricBlueBright
                            AppThemeChoice.EMERALD_CYBERPUNK -> EmeraldPrimary
                            AppThemeChoice.SUNSET_AMBER -> AmberPrimary
                            AppThemeChoice.ROYAL_PURPLE -> PurplePrimary
                            AppThemeChoice.MINIMAL_LIGHT -> ElectricBlue
                        }
                        FilterChip(
                            selected = config.themeStyle == theme,
                            onClick = { onThemeChange(theme) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                )
                            },
                            label = { Text(theme.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("theme_chip_${theme.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 2. Penamaan File & Penyimpanan Lokal
        Card(
            shape = cardShape,
            border = cardBorder,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Badge,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Column {
                            Text("Pertahankan Nama File Asli", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Contoh: DSC01234.JPG → DSC01234.jpg (tanpa prefix/nomor urut)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = true,
                        onCheckedChange = { onPreserveOriginalFileNameToggle(true) },
                        enabled = false,
                        modifier = Modifier.testTag("preserve_original_name_switch")
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Save,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text("Lokasi Penyimpanan Lokal", style = MaterialTheme.typography.titleSmall)
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SaveDestination.entries.forEachIndexed { index, dest ->
                        SegmentedButton(
                            selected = saveDestination == dest,
                            onClick = { onSaveDestinationChange(dest) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = SaveDestination.entries.size
                            ),
                            modifier = Modifier.testTag("save_dest_${dest.name.lowercase()}")
                        ) {
                            Text(
                                text = if (dest == SaveDestination.GALLERY) "Galeri Perangkat" else "Folder Pilihan",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (saveDestination == SaveDestination.GALLERY) {
                    var folderNameText by remember(config.customFolderName) { mutableStateOf(config.customFolderName) }
                    OutlinedTextField(
                        value = folderNameText,
                        onValueChange = { raw ->
                            val cleaned = raw.replace(Regex("[^a-zA-Z0-9._+-]"), "_").take(32)
                            folderNameText = cleaned
                            onCustomFolderNameChange(cleaned)
                        },
                        label = { Text("Nama Album/Folder di Galeri") },
                        placeholder = { Text("compress+wm+upload") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_folder_name_input")
                    )
                } else {
                    OutlinedButton(
                        onClick = onPickOutputFolder,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_output_folder_button")
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = customOutputFolder?.let { "Folder Pilihan: ${it.displayName}" } ?: "Pilih Folder Penyimpanan",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. Pengaturan Akun & Folder Google Drive
        Card(
            shape = cardShape,
            border = cardBorder,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Column {
                        Text("Akun & Folder Google Drive", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (!config.googleDriveAccountEmail.isNullOrBlank()) {
                                "Terhubung: ${config.googleDriveAccountEmail}"
                            } else {
                                "Digunakan saat memilih opsi upload ke Google Drive"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!config.googleDriveAccountEmail.isNullOrBlank()) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Storage Quota Panel when connected
                if (!config.googleDriveAccountEmail.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_quota_card")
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Kapasitas Google Drive",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(
                                    onClick = onRefreshDriveQuota,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Muat ulang kapasitas Drive",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            if (isLoadingDriveQuota) {
                                Text(
                                    text = "Memuat informasi kapasitas Drive...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            } else if (driveQuota != null) {
                                val usedStr = FormatUtils.formatBytes(driveQuota.usageBytes)
                                val limitBytes = driveQuota.limitBytes
                                if (limitBytes != null && limitBytes > 0L) {
                                    val totalStr = FormatUtils.formatBytes(limitBytes)
                                    val freeStr = FormatUtils.formatBytes((limitBytes - driveQuota.usageBytes).coerceAtLeast(0L))
                                    val fraction = (driveQuota.usageBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f)
                                    Text(
                                        text = "Terpakai $usedStr dari $totalStr • Sisa $freeStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        color = if (fraction > 0.9f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                    )
                                } else {
                                    Text(
                                        text = "Terpakai $usedStr (Penyimpanan Tak Terbatas)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                Text(
                                    text = "Ketuk muat ulang atau Hubungkan Sign-In untuk menampilkan sisa kuota Drive.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                var emailText by remember(config.googleDriveAccountEmail) { mutableStateOf(config.googleDriveAccountEmail ?: "") }
                OutlinedTextField(
                    value = emailText,
                    onValueChange = { raw ->
                        val cleaned = raw.trim()
                        emailText = cleaned
                        onGoogleDriveAccountEmailChange(cleaned)
                    },
                    label = { Text("Email Akun Google") },
                    placeholder = { Text("Contoh: nama@gmail.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_drive_email_input")
                )

                var driveFolderText by remember(config.googleDriveFolderName) { mutableStateOf(config.googleDriveFolderName) }
                OutlinedTextField(
                    value = driveFolderText,
                    onValueChange = { raw ->
                        val cleaned = raw.take(40)
                        driveFolderText = cleaned
                        onGoogleDriveFolderNameChange(cleaned)
                    },
                    label = { Text("Nama Folder Google Drive") },
                    supportingText = if (!config.googleDriveFolderId.isNullOrBlank()) {
                        { Text("Lokasi folder Drive terpilih langsung") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_drive_folder_input")
                )

                OutlinedButton(
                    onClick = onOpenDriveFolderPicker,
                    enabled = !config.googleDriveAccountEmail.isNullOrBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("settings_pick_drive_folder_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (!config.googleDriveFolderId.isNullOrBlank()) {
                            "Folder Drive: ${config.googleDriveFolderName}"
                        } else {
                            "Pilih / Telusuri Lokasi Folder Drive"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onConnectGoogleDriveClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("settings_connect_drive_button")
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pilih Akun / Hubungkan Google Sign-In")
                }
            }
        }
    }
}
