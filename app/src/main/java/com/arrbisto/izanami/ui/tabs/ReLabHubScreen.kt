package com.arrbisto.izanami.ui.tabs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Hexagon
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.tabs.relab.ReLabScreenChrome
import com.arrbisto.izanami.ui.tabs.relab.ReLabTargetStore
import com.arrbisto.izanami.ui.theme.GlassTileCard
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import java.io.File

private data class ReLabTileSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val tint: Color,
    val route: String
)

private data class InstalledTargetOption(
    val label: String,
    val packageName: String,
    val apkPath: String
)

@Composable
fun ReLabHubScreen(
    onOpenSubRoute: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = IzanamiPalette.Violet
    val targetPath by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()
    val targetLabel by ReLabTargetStore.targetLabel.collectAsStateWithLifecycle()
    val evidenceCount by ReLabTargetStore.evidenceLedger.collectAsStateWithLifecycle()

    var showTargetDialog by remember { mutableStateOf(false) }
    var manualTargetInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (targetPath.isBlank()) {
            val defaultPath = NativeIzanamiBridge.getWorkspacePath()
            ReLabTargetStore.setTarget(defaultPath, "workspace")
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val fileName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "target.bin" } ?: "target.bin"
                val dstDir = File(NativeIzanamiBridge.getWorkspacePath(), "re_targets").apply { mkdirs() }
                val dst = File(dstDir, fileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dst.outputStream().use { output -> input.copyTo(output) }
                }
                ReLabTargetStore.setTarget(dst.absolutePath, dst.name)
            }
        }
    }

    val installedOptions = remember {
        val pm = context.packageManager
        val list = mutableListOf<InstalledTargetOption>()
        // Always include the app's own APK and workspace folder cleanly
        list.add(
            InstalledTargetOption(
                label = "Izanami Workspace",
                packageName = "workspace",
                apkPath = NativeIzanamiBridge.getWorkspacePath()
            )
        )
        runCatching {
            val selfInfo = context.applicationInfo
            list.add(
                InstalledTargetOption(
                    label = pm.getApplicationLabel(selfInfo).toString() + " (Self APK)",
                    packageName = selfInfo.packageName,
                    apkPath = selfInfo.sourceDir
                )
            )
        }
        list
    }

    val tiles = remember(evidenceCount.size) {
        listOf(
            ReLabTileSpec("apk", "APK & BINARIES", "APK, .so, IL2CPP, .pck", "[REA]", Icons.Filled.Android, Color(0xFF00E5FF), ReLabTargetStore.ROUTE_APK),
            ReLabTileSpec("evidence_hex", "EVIDENCE & HEX", "${evidenceCount.size} records • mmap hex", "[MMAP]", Icons.Filled.Hexagon, Color(0xFF00E676), ReLabTargetStore.ROUTE_EVIDENCE_HEX),
            ReLabTileSpec("disasm", "DISASM & SLICE", "Capstone & Unicorn", "[ASM]", Icons.Filled.Memory, Color(0xFFAA00FF), ReLabTargetStore.ROUTE_DISASM),
            ReLabTileSpec("craft", "CRAFT REBUILD", "Study→Build→Check→Ready", "[BUILD]", Icons.Filled.BuildCircle, Color(0xFFFFB300), ReLabTargetStore.ROUTE_CRAFT),
            ReLabTileSpec("audit", "CODE AUDIT", "clang, semgrep, detekt", "[GATE]", Icons.Filled.Security, Color(0xFFFF1744), ReLabTargetStore.ROUTE_AUDIT),
            ReLabTileSpec("ripper", "ASSET RIPPER", "Pack → ASSETS Arena", "[PACK]", Icons.Filled.Inventory, Color(0xFFFFD600), ReLabTargetStore.ROUTE_RIPPER),
            ReLabTileSpec("cli_gen", "TURN INTO CLI", "CLI-Anything 7-phase", "[CLI]", Icons.Filled.Terminal, Color(0xFFAEEA00), ReLabTargetStore.ROUTE_CLI_GEN),
            ReLabTileSpec("github_ci", "GITHUB CI", "YAML trigger & APKs", "[YAML]", Icons.Filled.CloudUpload, Color(0xFF2979FF), ReLabTargetStore.ROUTE_GITHUB_CI),
            ReLabTileSpec("bin_diff", "BINARY DIFF & PATCH", "ELF/APK hunks & symbols", "[DIFF]", Icons.Filled.CompareArrows, Color(0xFF00E5FF), ReLabTargetStore.ROUTE_BINARY_DIFF_TRACE),
            ReLabTileSpec("call_tracer", "DYNAMIC CALL TRACER", "strace, ltrace & objdump", "[TRACE]", Icons.Filled.Timeline, Color(0xFFAA00FF), ReLabTargetStore.ROUTE_BINARY_DIFF_TRACE),
            ReLabTileSpec("pcap_struct", "PACKET STRUCT GEN", "PCAP → packed C++20", "[PCAP]", Icons.Filled.NetworkCheck, Color(0xFFFFD600), ReLabTargetStore.ROUTE_BINARY_DIFF_TRACE)
        )
    }

    ReLabScreenChrome(
        title = "RE LAB",
        subtitle = "Two-tier sub-hub • 11 full-screen workbenches",
        badge = "[SUB-HUB]",
        accent = accent,
        onBack = onBack,
        onHome = onHome,
        modifier = modifier
    ) {
        // Compact Top Target Selector Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0D1118),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.50f)),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable {
                        manualTargetInput = targetPath
                        showTargetDialog = true
                    }
                    .testTag("relab_target_selector_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Apps, contentDescription = "Select target", tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TARGET: $targetLabel",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = targetPath.ifBlank { NativeIzanamiBridge.getWorkspacePath() },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            color = IzanamiPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0D1118),
                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.45f)),
                modifier = Modifier
                    .height(48.dp)
                    .clickable { filePicker.launch(arrayOf("*/*")) }
                    .testTag("relab_pick_file_btn")
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = "Pick target file", tint = Color(0xFF00E5FF), modifier = Modifier.size(20.dp))
                }
            }
        }

        // 2-column frosted-glass grid of 8 specialized capability tiles
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(tiles, key = { it.id }) { tile ->
                GlassTileCard(
                    title = tile.title,
                    subtitle = tile.subtitle,
                    icon = tile.icon,
                    tint = tile.tint,
                    badge = tile.badge,
                    testTag = "relab_tile_${tile.id}",
                    onClick = { onOpenSubRoute(tile.route) },
                    modifier = Modifier.height(132.dp)
                )
            }
        }
    }

    if (showTargetDialog) {
        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            containerColor = Color(0xFF0B0E14),
            title = { Text("Select RE Lab Target", color = accent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = manualTargetInput,
                        onValueChange = { manualTargetInput = it },
                        label = { Text("Workspace / File Path") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = IzanamiPalette.BorderSpec
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Quick Targets", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.TextSecondary)
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(installedOptions, key = { it.apkPath }) { opt ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF121822),
                                border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        ReLabTargetStore.setTarget(opt.apkPath, opt.label)
                                        showTargetDialog = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(opt.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(opt.packageName, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = IzanamiPalette.TextSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (manualTargetInput.isNotBlank()) {
                        ReLabTargetStore.setTarget(manualTargetInput)
                    }
                    showTargetDialog = false
                }) {
                    Text("Set Target", color = accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTargetDialog = false }) {
                    Text("Cancel", color = IzanamiPalette.TextSecondary)
                }
            }
        )
    }
}
