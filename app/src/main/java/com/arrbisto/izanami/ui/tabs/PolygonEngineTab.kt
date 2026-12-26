package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.NativeIzanamiBridge.PolygonConversionReport
import com.arrbisto.izanami.jni.NativeIzanamiBridge.PolygonJobRequest
import com.arrbisto.izanami.jni.NativeIzanamiBridge.PolygonLang
import com.arrbisto.izanami.jni.NativeIzanamiBridge.PolygonProjectAnalysis
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PolygonEngineTab(
    onOpenVscodroid: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFF7C4DFF)
    val accentCyan = IzanamiPalette.Cyan
    val scope = rememberCoroutineScope()

    var sourcePath by remember { mutableStateOf("projects") }
    var outputDir by remember { mutableStateOf("projects/polygon_out") }
    var sourceLang by remember { mutableStateOf(PolygonLang.PYTHON) }
    var targetLang by remember { mutableStateOf(PolygonLang.CPP20) }
    var preserveZeroCopy by remember { mutableStateOf(true) }
    var fuseMathAndRe by remember { mutableStateOf(true) }
    var runBuildAndAudit by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }

    var analysis by remember { mutableStateOf<PolygonProjectAnalysis?>(null) }
    var report by remember { mutableStateOf<PolygonConversionReport?>(null) }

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("POLYGON ENGINE", style = MaterialTheme.typography.headlineSmall, color = accent)
                    Text(
                        "Cross-language AST transpiler • Qwen2.5-Coder-7B + 0.5B speculative hot-swap",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentCyan.copy(alpha = 0.55f))
                ) {
                    Text(
                        "[POLY]",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Paths
            GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = sourcePath,
                        onValueChange = { sourcePath = it },
                        label = { Text("Source File or Project Dir (workspace-relative)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("polygon_source_input")
                    )
                    OutlinedTextField(
                        value = outputDir,
                        onValueChange = { outputDir = it },
                        label = { Text("Output Directory") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("polygon_output_input")
                    )
                }
            }

            // Source / Target language rows
            Text("Source Language", style = MaterialTheme.typography.labelLarge, color = IzanamiPalette.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PolygonLang.entries.forEach { lang ->
                    FilterChip(
                        selected = sourceLang == lang,
                        onClick = { sourceLang = lang },
                        label = { Text(lang.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.24f),
                            selectedLabelColor = accentCyan
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("polygon_src_${lang.name.lowercase()}")
                    )
                }
            }

            Text("Target Language", style = MaterialTheme.typography.labelLarge, color = IzanamiPalette.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PolygonLang.entries.forEach { lang ->
                    FilterChip(
                        selected = targetLang == lang,
                        onClick = {
                            targetLang = lang
                            outputDir = "projects/polygon_${lang.name.lowercase()}"
                        },
                        label = { Text(lang.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentCyan.copy(alpha = 0.20f),
                            selectedLabelColor = accentCyan
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("polygon_dst_${lang.name.lowercase()}")
                    )
                }
            }

            // Pipeline options
            GlassPanel(tint = accentCyan, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Preserve Zero-Copy Patterns", style = MaterialTheme.typography.titleSmall)
                            Text("Emit std::span / mmap idioms (C++20) or borrowed slices (Rust)", style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                        }
                        Switch(
                            checked = preserveZeroCopy,
                            onCheckedChange = { preserveZeroCopy = it },
                            modifier = Modifier.testTag("polygon_zerocopy_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Incorporate Maths & RE Hooks", style = MaterialTheme.typography.titleSmall)
                            Text("Route math loops to SymEngine/Eigen & lift ASM slices", style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                        }
                        Switch(
                            checked = fuseMathAndRe,
                            onCheckedChange = { fuseMathAndRe = it },
                            modifier = Modifier.testTag("polygon_math_re_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Build & Code Audit Gate", style = MaterialTheme.typography.titleSmall)
                            Text("Require clang-tidy/contract audit pass before [VERIFIED_DONE]", style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                        }
                        Switch(
                            checked = runBuildAndAudit,
                            onCheckedChange = { runBuildAndAudit = it },
                            modifier = Modifier.testTag("polygon_audit_switch")
                        )
                    }
                }
            }

            // Action row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = {
                        isBusy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                NativeIzanamiBridge.polygonAnalyzeProject(sourcePath)
                            }
                            analysis = res
                            isBusy = false
                        }
                    },
                    border = BorderStroke(1.dp, accent),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("polygon_analyze_button")
                ) {
                    Icon(Icons.Filled.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp), tint = accent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AST Graph", color = accent)
                }
                Button(
                    enabled = !isBusy,
                    onClick = {
                        isBusy = true
                        scope.launch {
                            val job = PolygonJobRequest(
                                sourcePath = sourcePath,
                                outputDir = outputDir,
                                sourceLang = sourceLang,
                                targetLang = targetLang,
                                preserveZeroCopyPatterns = preserveZeroCopy,
                                incorporateMathAndRe = fuseMathAndRe,
                                runBuildAndAuditVerify = runBuildAndAudit
                            )
                            val res = withContext(Dispatchers.IO) {
                                NativeIzanamiBridge.polygonConvert(job)
                            }
                            analysis = withContext(Dispatchers.IO) {
                                NativeIzanamiBridge.polygonAnalyzeProject(sourcePath)
                            }
                            report = res
                            isBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("polygon_convert_button")
                ) {
                    Icon(if (isBusy) Icons.Filled.Transform else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBusy) "Working..." else "Convert")
                }
            }

            // Topological AST Dependency Graph Card
            analysis?.let { ast ->
                GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Topological Dependency Graph (${ast.nodes.size} files • ${ast.totalLoc} LOC)",
                            style = MaterialTheme.typography.titleSmall,
                            color = accentCyan
                        )
                        Text(
                            "Cycle=${if (ast.hasCycle) "YES" else "NO"} • Math files=${ast.mathFiles} • Binary/ASM=${ast.binaryOrAsmFiles}",
                            style = MaterialTheme.typography.labelSmall,
                            color = IzanamiPalette.TextSecondary
                        )
                        if (ast.nodes.isEmpty()) {
                            Text(
                                "No source files found yet in '${ast.rootPath}'. Add code in VSCodroid or Projects Hub first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.TextSecondary
                            )
                        } else {
                            ast.nodes.take(18).forEach { node ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF0E121B),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "#${node.topoOrder} ${node.relPath}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = IzanamiPalette.TextPrimary,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                node.detectedLang.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accentCyan
                                            )
                                        }
                                        val tags = buildList {
                                            add("${node.loc}L")
                                            add("${node.symbols.size} sym")
                                            if (node.imports.isNotEmpty()) add("${node.imports.size} dep")
                                            if (node.hasMath) add("MATH")
                                            if (node.isBinaryOrAsm) add("RE/ASM")
                                        }.joinToString(" • ")
                                        Text(tags, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Conversion Report & VSCodroid handoff
            report?.let { rep ->
                val tint = if (rep.verified) IzanamiPalette.Emerald else IzanamiPalette.Gold
                GlassPanel(tint = tint, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(rep.badge, style = MaterialTheme.typography.labelLarge, color = tint)
                        Text(rep.buildNote, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                        Text(
                            rep.coderModelSwapLog,
                            style = MaterialTheme.typography.labelSmall,
                            color = IzanamiPalette.TextSecondary
                        )
                        rep.files.take(16).forEach { f ->
                            Text(
                                "• ${f.sourceRel} → ${f.outputRel} (${f.symbolsMapped} sym${if (f.zeroCopyApplied) ", 0-copy" else ""}${if (f.mathOptimized) ", math" else ""}${if (f.reHookUsed) ", lifted" else ""}) [${if (f.verified) "OK" else "CHK"}]",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (f.verified) IzanamiPalette.Emerald else IzanamiPalette.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onOpenVscodroid,
                            colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("polygon_open_vscodroid")
                        ) {
                            Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Output in VSCodroid")
                        }
                    }
                }
            }
        }
        PersistentHomeBackBar("Polygon Engine", accent, onBack, onHome)
    }
}
