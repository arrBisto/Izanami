package com.arrbisto.izanami.ui.tabs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val ArchiveTeal = Color(0xFF00ACC1)

@Composable
fun ArchiveManagerTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workspacePath = remember { NativeIzanamiBridge.getWorkspacePath() }

    var archivePath by remember { mutableStateOf("$workspacePath/archives/sample.zip") }
    var extractDir by remember { mutableStateOf("$workspacePath/archives/extracted") }
    var compressSource by remember { mutableStateOf("$workspacePath/projects") }
    var compressOutput by remember { mutableStateOf("$workspacePath/exports/bundle.zip") }
    var compressionLevel by remember { mutableFloatStateOf(6f) }

    var entries by remember { mutableStateOf<List<NativeIzanamiBridge.ArchiveEntryInfo>>(emptyList()) }
    var statusLog by remember {
        mutableStateOf("[archive] Zero-copy ZIP/APK/JAR engine ready (zip-slip blocked, 512 MB cap).")
    }
    var isBusy by remember { mutableStateOf(false) }

    val archivePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                val copied = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawName = uri.lastPathSegment?.substringAfterLast('/')
                            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                            ?.ifBlank { "picked.zip" } ?: "picked.zip"
                        val dstDir = File(workspacePath, "archives").apply { mkdirs() }
                        val dst = File(dstDir, rawName)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            dst.outputStream().use { output -> input.copyTo(output, 32 * 1024) }
                        } ?: throw IllegalStateException("Unable to read selected archive.")
                        dst
                    }
                }
                copied.onSuccess { file ->
                    archivePath = file.absolutePath
                    statusLog = "[archive] Loaded ${file.name} (${formatBytes(file.length())})."
                    val listed = withContext(Dispatchers.IO) {
                        NativeIzanamiBridge.archiveList(file.absolutePath)
                    }
                    listed.onSuccess {
                        entries = it
                        statusLog += "\n[archive] Indexed ${it.size} entries."
                    }.onFailure { err ->
                        statusLog += "\n[archive] List error: ${err.message}"
                    }
                }.onFailure { err ->
                    statusLog = "[archive] Import error: ${err.message}"
                }
                isBusy = false
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ArchiveTeal,
        unfocusedBorderColor = IzanamiPalette.BorderSpec,
        focusedLabelColor = ArchiveTeal,
        cursorColor = ArchiveTeal
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderZip,
                    contentDescription = "Archive Manager",
                    tint = ArchiveTeal,
                    modifier = Modifier.size(28.dp)
                )
                Column {
                    Text(
                        text = "Archive Manager",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ArchiveTeal,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Inspect, safely extract & compress ZIP, APK, and JAR archives",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
            }

            // Inspect & Extract Panel
            GlassPanel(tint = ArchiveTeal, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "INSPECT & SAFE EXTRACT",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = ArchiveTeal
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = archivePath,
                            onValueChange = { archivePath = it },
                            label = { Text("Archive path (.zip/.apk/.jar)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("archive_path_input")
                        )
                        OutlinedButton(
                            onClick = { archivePicker.launch(arrayOf("*/*")) },
                            border = BorderStroke(1.dp, ArchiveTeal),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("archive_pick_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = "Pick archive",
                                tint = ArchiveTeal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = extractDir,
                        onValueChange = { extractDir = it },
                        label = { Text("Extract destination folder") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("archive_extract_dir_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isBusy) return@OutlinedButton
                                scope.launch {
                                    isBusy = true
                                    val res = withContext(Dispatchers.IO) {
                                        NativeIzanamiBridge.archiveList(archivePath)
                                    }
                                    res.onSuccess {
                                        entries = it
                                        statusLog = "[archive] Listed ${it.size} entries from ${File(archivePath).name}."
                                    }.onFailure { err ->
                                        statusLog = "[archive] List failed: ${err.message}"
                                    }
                                    isBusy = false
                                }
                            },
                            border = BorderStroke(1.dp, ArchiveTeal),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("archive_list_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ListAlt,
                                contentDescription = null,
                                tint = ArchiveTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("List Entries", color = ArchiveTeal, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                if (isBusy) return@Button
                                scope.launch {
                                    isBusy = true
                                    val res = withContext(Dispatchers.IO) {
                                        NativeIzanamiBridge.archiveExtract(archivePath, extractDir)
                                    }
                                    res.onSuccess { count ->
                                        statusLog = "[archive] Safely extracted $count files -> $extractDir"
                                    }.onFailure { err ->
                                        statusLog = "[archive] Extract blocked/failed: ${err.message}"
                                    }
                                    isBusy = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ArchiveTeal,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("archive_extract_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Unarchive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Extract Safely", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            // Compress Panel
            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "COMPRESS FOLDER / FILE",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = IzanamiPalette.Emerald
                    )
                    OutlinedTextField(
                        value = compressSource,
                        onValueChange = { compressSource = it },
                        label = { Text("Source path") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("archive_compress_source_input")
                    )
                    OutlinedTextField(
                        value = compressOutput,
                        onValueChange = { compressOutput = it },
                        label = { Text("Output ZIP path") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("archive_compress_output_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Compression Level: ${compressionLevel.roundToInt()}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = IzanamiPalette.TextSecondary
                        )
                        Text(
                            text = when (compressionLevel.roundToInt()) {
                                0 -> "STORE"
                                in 1..3 -> "FAST"
                                in 4..6 -> "BALANCED"
                                else -> "MAX"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = IzanamiPalette.Emerald
                        )
                    }
                    Slider(
                        value = compressionLevel,
                        onValueChange = { compressionLevel = it },
                        valueRange = 0f..9f,
                        steps = 8,
                        colors = SliderDefaults.colors(
                            thumbColor = IzanamiPalette.Emerald,
                            activeTrackColor = IzanamiPalette.Emerald
                        ),
                        modifier = Modifier.testTag("archive_compression_slider")
                    )
                    Button(
                        onClick = {
                            if (isBusy) return@Button
                            scope.launch {
                                isBusy = true
                                val level = compressionLevel.roundToInt()
                                val res = withContext(Dispatchers.IO) {
                                    NativeIzanamiBridge.archiveCompress(compressSource, compressOutput, level)
                                }
                                res.onSuccess { outFile ->
                                    archivePath = outFile.absolutePath
                                    statusLog = "[archive] Compressed -> ${outFile.name} (${formatBytes(outFile.length())}, L$level)."
                                }.onFailure { err ->
                                    statusLog = "[archive] Compress failed: ${err.message}"
                                }
                                isBusy = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = IzanamiPalette.Emerald,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("archive_compress_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Compress Folder", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Entry Listing
            if (entries.isNotEmpty()) {
                GlassPanel(tint = ArchiveTeal, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ENTRIES (${entries.size})",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = ArchiveTeal
                        )
                        entries.take(80).forEach { entry ->
                            val ratio = if (entry.sizeBytes > 0L) {
                                val pct = (100.0 * (1.0 - entry.compressedBytes.toDouble() / entry.sizeBytes.toDouble()))
                                    .coerceIn(0.0, 99.9)
                                "${"%.0f".format(pct)}%"
                            } else {
                                "—"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF0A1116),
                                border = BorderStroke(1.dp, ArchiveTeal.copy(alpha = 0.22f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (entry.isDirectory) "${entry.name}/" else entry.name,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = IzanamiPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (entry.isDirectory) "DIR" else "${formatBytes(entry.sizeBytes)} • -$ratio",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = ArchiveTeal
                                    )
                                }
                            }
                        }
                        if (entries.size > 80) {
                            Text(
                                text = "Showing first 80 of ${entries.size} entries.",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = IzanamiPalette.TextSecondary
                            )
                        }
                    }
                }
            }

            // Status / Log Console
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF05080D),
                border = BorderStroke(1.dp, ArchiveTeal.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusLog,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = IzanamiPalette.Emerald,
                    modifier = Modifier
                        .padding(12.dp)
                        .testTag("archive_status_console")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        PersistentHomeBackBar("Archive", ArchiveTeal, onBack, onHome)
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "${"%.2f".format(bytes / (1024.0 * 1024.0))} MB"
    bytes >= 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "$bytes B"
}
