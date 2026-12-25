package com.arrbisto.izanami.ui.tabs.relab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private val DiffAccent = Color(0xFF00E5FF)

@Composable
fun ReBinaryDiffTraceScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sharedTarget by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()
    val workspacePath = remember { NativeIzanamiBridge.getWorkspacePath() }

    var activeMode by remember { mutableIntStateOf(0) }
    var binAPath by remember { mutableStateOf(sharedTarget) }
    var binBPath by remember { mutableStateOf(sharedTarget) }
    var diffJson by remember { mutableStateOf("") }
    var showRawJson by remember { mutableStateOf(false) }

    var traceTarget by remember { mutableStateOf(sharedTarget.ifBlank { "/shared/workspace/target_bin" }) }
    var traceArgs by remember { mutableStateOf("--help") }
    var tracePlanJson by remember { mutableStateOf("") }

    var pcapPath by remember { mutableStateOf("$workspacePath/re_targets/capture.pcap") }
    var generatedHeader by remember { mutableStateOf("") }
    var statusNotice by remember { mutableStateOf("") }

    fun importPickedFile(uri: android.net.Uri, fallbackName: String, onCopied: (String) -> Unit) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val safeName = uri.lastPathSegment?.substringAfterLast('/')
                        ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        ?.ifBlank { fallbackName } ?: fallbackName
                    val dstDir = File(workspacePath, "re_targets").apply { mkdirs() }
                    val dst = File(dstDir, safeName)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dst.outputStream().use { output -> input.copyTo(output, 32 * 1024) }
                    } ?: throw IllegalStateException("Could not open selected file.")
                    dst.absolutePath
                }
            }
            result.onSuccess(onCopied).onFailure { err ->
                statusNotice = "File import failed: ${err.message}"
            }
        }
    }

    val pickA = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importPickedFile(uri, "bin_v1.bin") { binAPath = it }
    }
    val pickB = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importPickedFile(uri, "bin_v2.bin") { binBPath = it }
    }
    val pickPcap = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importPickedFile(uri, "capture.pcap") { pcapPath = it }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = DiffAccent,
        unfocusedBorderColor = IzanamiPalette.BorderSpec,
        focusedLabelColor = DiffAccent,
        cursorColor = DiffAccent
    )

    ReLabScreenChrome(
        title = "Diff, Trace & PCAP",
        subtitle = "Binary diff • sandboxed tracer • packet C++20 structs",
        badge = "[V0.9]",
        accent = DiffAccent,
        onBack = onBack,
        onHome = onHome,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = activeMode == 0,
                    onClick = { activeMode = 0 },
                    leadingIcon = { Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("ELF/APK Diff") },
                    modifier = Modifier.height(48.dp).testTag("relab_mode_diff")
                )
                FilterChip(
                    selected = activeMode == 1,
                    onClick = { activeMode = 1 },
                    leadingIcon = { Icon(Icons.Filled.Timeline, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Call Tracer") },
                    modifier = Modifier.height(48.dp).testTag("relab_mode_trace")
                )
                FilterChip(
                    selected = activeMode == 2,
                    onClick = { activeMode = 2 },
                    leadingIcon = { Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("PCAP → C++20") },
                    modifier = Modifier.height(48.dp).testTag("relab_mode_pcap")
                )
            }

            if (statusNotice.isNotBlank()) {
                Text(
                    text = statusNotice,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = IzanamiPalette.Emerald
                )
            }

            when (activeMode) {
                0 -> {
                    GlassPanel(tint = DiffAccent, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "BINARY / APK DIFF (256 KB WINDOW)",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = DiffAccent
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = binAPath,
                                    onValueChange = { binAPath = it },
                                    label = { Text("Binary A (v1)") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).testTag("diff_bin_a_input")
                                )
                                OutlinedButton(
                                    onClick = { pickA.launch(arrayOf("*/*")) },
                                    border = BorderStroke(1.dp, DiffAccent),
                                    modifier = Modifier.height(48.dp).testTag("diff_pick_a_btn")
                                ) {
                                    Icon(Icons.Filled.FolderOpen, contentDescription = "Pick Binary A", tint = DiffAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = binBPath,
                                    onValueChange = { binBPath = it },
                                    label = { Text("Binary B (v2)") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).testTag("diff_bin_b_input")
                                )
                                OutlinedButton(
                                    onClick = { pickB.launch(arrayOf("*/*")) },
                                    border = BorderStroke(1.dp, DiffAccent),
                                    modifier = Modifier.height(48.dp).testTag("diff_pick_b_btn")
                                ) {
                                    Icon(Icons.Filled.FolderOpen, contentDescription = "Pick Binary B", tint = DiffAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                NativeIzanamiBridge.binDiffAndSymbols(binAPath, binBPath)
                                            }
                                            diffJson = result
                                            ReLabTargetStore.recordEvidence("BIN_DIFF", "${File(binAPath).name} vs ${File(binBPath).name}", result)
                                            statusNotice = "Binary diff complete and logged to Evidence Ledger."
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DiffAccent, contentColor = Color.Black),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("diff_compare_button")
                                ) {
                                    Text("Compare Binaries", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { showRawJson = !showRawJson },
                                    border = BorderStroke(1.dp, DiffAccent),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(if (showRawJson) "Table" else "JSON", color = DiffAccent)
                                }
                            }
                        }
                    }

                    if (diffJson.isNotBlank()) {
                        val parsed = remember(diffJson) { runCatching { JSONObject(diffJson) }.getOrNull() }
                        GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (showRawJson || parsed == null) {
                                    Text(
                                        text = diffJson,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = IzanamiPalette.Emerald
                                    )
                                } else if (!parsed.optBoolean("ok", false)) {
                                    Text(
                                        text = parsed.optString("error", "Diff failed"),
                                        color = IzanamiPalette.Crimson,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp
                                    )
                                } else {
                                    Text(
                                        text = "FORMAT: ${parsed.optString("format_a")} → ${parsed.optString("format_b")} • DIFF BYTES: ${parsed.optInt("diff_bytes")}",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = IzanamiPalette.Emerald
                                    )
                                    Text(
                                        text = "Size A: ${parsed.optLong("size_a")} B | Size B: ${parsed.optLong("size_b")} B | Delta: ${parsed.optLong("size_delta")} B | First diff: ${parsed.optString("first_diff")}",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = IzanamiPalette.TextSecondary
                                    )
                                    val hunks = parsed.optJSONArray("hunks")
                                    if (hunks != null && hunks.length() > 0) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("OFFSET", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = DiffAccent, fontWeight = FontWeight.Bold)
                                            Text("BYTE A", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = DiffAccent, fontWeight = FontWeight.Bold)
                                            Text("BYTE B", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = DiffAccent, fontWeight = FontWeight.Bold)
                                        }
                                        for (i in 0 until hunks.length()) {
                                            val h = hunks.getJSONObject(i)
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF0A1016),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(h.optString("offset"), fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = IzanamiPalette.TextPrimary)
                                                    Text(h.optString("a"), fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = IzanamiPalette.Gold)
                                                    Text(h.optString("b"), fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = IzanamiPalette.Emerald)
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "No differing bytes found in sampled window.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = IzanamiPalette.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    GlassPanel(tint = IzanamiPalette.Violet, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "SANDBOXED DYNAMIC CALL TRACER PLANNER",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = IzanamiPalette.Violet
                            )
                            OutlinedTextField(
                                value = traceTarget,
                                onValueChange = { traceTarget = it },
                                label = { Text("Target binary path (user-owned sandbox)") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth().testTag("trace_target_input")
                            )
                            OutlinedTextField(
                                value = traceArgs,
                                onValueChange = { traceArgs = it },
                                label = { Text("Arguments") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth().testTag("trace_args_input")
                            )
                            Button(
                                onClick = {
                                    tracePlanJson = NativeIzanamiBridge.binTraceExecutionPlan(traceTarget, traceArgs)
                                    ReLabTargetStore.recordEvidence("TRACE_PLAN", traceTarget, tracePlanJson)
                                    statusNotice = "Staged isolated strace / ltrace / llvm-objdump plan."
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Violet, contentColor = Color.White),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("trace_generate_button")
                            ) {
                                Text("Generate Trace Plan", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (tracePlanJson.isNotBlank()) {
                        val parsed = remember(tracePlanJson) { runCatching { JSONObject(tracePlanJson) }.getOrNull() }
                        val commands = parsed?.optJSONArray("commands")
                        GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "SANDBOX: ${parsed?.optString("sandbox") ?: "isolated"} • ${parsed?.optString("tracer") ?: "strace/ltrace"}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IzanamiPalette.Emerald
                                )
                                if (commands != null) {
                                    for (i in 0 until commands.length()) {
                                        val cmd = commands.optString(i)
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF060A0F),
                                            border = BorderStroke(1.dp, IzanamiPalette.Violet.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = cmd,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontSize = 10.sp,
                                                    color = IzanamiPalette.TextPrimary,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboard.setText(AnnotatedString(cmd))
                                                        statusNotice = "Copied command to clipboard."
                                                    },
                                                    modifier = Modifier.height(48.dp)
                                                ) {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy command", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    GlassPanel(tint = IzanamiPalette.Gold, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "PCAP → PACKED C++20 STRUCT GENERATOR",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = IzanamiPalette.Gold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = pcapPath,
                                    onValueChange = { pcapPath = it },
                                    label = { Text("Capture file (.pcap)") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).testTag("pcap_path_input")
                                )
                                OutlinedButton(
                                    onClick = { pickPcap.launch(arrayOf("*/*")) },
                                    border = BorderStroke(1.dp, IzanamiPalette.Gold),
                                    modifier = Modifier.height(48.dp).testTag("pcap_pick_btn")
                                ) {
                                    Icon(Icons.Filled.FolderOpen, contentDescription = "Pick PCAP file", tint = IzanamiPalette.Gold, modifier = Modifier.size(18.dp))
                                }
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val hdr = withContext(Dispatchers.IO) {
                                            NativeIzanamiBridge.pcapToCppStruct(pcapPath)
                                        }
                                        generatedHeader = hdr
                                        ReLabTargetStore.recordEvidence("PCAP_STRUCT", File(pcapPath).name, hdr)
                                        statusNotice = "Generated packed C++20 struct header."
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Gold, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pcap_generate_button")
                            ) {
                                Text("Parse & Generate Struct", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (generatedHeader.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF05080D),
                            border = BorderStroke(1.dp, IzanamiPalette.Gold.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = generatedHeader,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = IzanamiPalette.Emerald,
                                modifier = Modifier.padding(12.dp).testTag("pcap_header_preview")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(generatedHeader))
                                    statusNotice = "Header copied to clipboard."
                                },
                                border = BorderStroke(1.dp, IzanamiPalette.Gold),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = IzanamiPalette.Gold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy", color = IzanamiPalette.Gold)
                            }
                            Button(
                                onClick = {
                                    val projectsDir = File(workspacePath, "projects").apply { mkdirs() }
                                    val outFile = File(projectsDir, "captured_packet_header.hpp")
                                    runCatching {
                                        outFile.writeText(generatedHeader)
                                        statusNotice = "Saved to ${outFile.absolutePath}"
                                    }.onFailure { err ->
                                        statusNotice = "Save failed: ${err.message}"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("pcap_save_button")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Header", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
