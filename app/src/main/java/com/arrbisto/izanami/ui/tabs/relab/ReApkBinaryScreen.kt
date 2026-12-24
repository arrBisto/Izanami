package com.arrbisto.izanami.ui.tabs.relab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipFile

private data class InspectedArtifactRow(
    val name: String,
    val kind: String,
    val detail: String
)

private fun inspectElfHeader(file: File): String? {
    if (!file.exists() || !file.isFile || file.length() < 20) return null
    return runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val hdr = ByteArray(20)
            raf.readFully(hdr)
            if (hdr[0] != 0x7F.toByte() || hdr[1] != 'E'.code.toByte() || hdr[2] != 'L'.code.toByte() || hdr[3] != 'F'.code.toByte()) {
                return@use null
            }
            val bits = if (hdr[4].toInt() == 2) "64-bit" else "32-bit"
            val endian = if (hdr[5].toInt() == 1) "LE" else "BE"
            val machine = (hdr[18].toInt() and 0xFF) or ((hdr[19].toInt() and 0xFF) shl 8)
            val arch = when (machine) {
                183 -> "ARM64 (AArch64)"
                62 -> "x86_64"
                40 -> "ARM32"
                else -> "e_machine=$machine"
            }
            "ELF $bits $endian • $arch"
        }
    }.getOrNull()
}

@Composable
fun ReApkBinaryScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFF00E5FF)
    val targetPath by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf("APK") }
    var summaryJson by remember { mutableStateOf("") }
    var findings by remember { mutableStateOf<List<InspectedArtifactRow>>(emptyList()) }

    fun runInspection() {
        val file = File(targetPath)
        val rows = mutableListOf<InspectedArtifactRow>()
        val itemsArr = JSONArray()

        if (file.exists() && file.isFile && (file.extension.lowercase() in listOf("apk", "zip", "jar", "aab"))) {
            runCatching {
                ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    var count = 0
                    while (entries.hasMoreElements() && count < 120) {
                        val e = entries.nextElement()
                        val n = e.name
                        val kind = when {
                            n == "AndroidManifest.xml" -> "MANIFEST"
                            n.endsWith(".so") -> "ELF .SO"
                            n.endsWith("global-metadata.dat") -> "IL2CPP"
                            n.endsWith(".pck") -> "GODOT .PCK"
                            n.endsWith(".dex") -> "DEX"
                            else -> continue
                        }
                        rows.add(InspectedArtifactRow(n, kind, "${e.size / 1024} KB"))
                        itemsArr.put(JSONObject().put("name", n).put("kind", kind).put("bytes", e.size))
                        count++
                    }
                }
            }
        } else if (file.exists() && file.isFile) {
            val elf = inspectElfHeader(file)
            if (elf != null) {
                rows.add(InspectedArtifactRow(file.name, "ELF .SO", elf))
                itemsArr.put(JSONObject().put("name", file.name).put("kind", "ELF").put("header", elf))
            } else {
                rows.add(InspectedArtifactRow(file.name, file.extension.uppercase().ifBlank { "BIN" }, "${file.length()} bytes"))
            }
        } else if (file.exists() && file.isDirectory) {
            file.walkTopDown().maxDepth(3).filter { it.isFile }.take(60).forEach { f ->
                val ext = f.extension.lowercase()
                val kind = when {
                    ext == "so" -> "ELF .SO"
                    ext == "apk" -> "APK"
                    ext == "pck" -> "GODOT .PCK"
                    f.name == "global-metadata.dat" -> "IL2CPP"
                    f.name == "AndroidManifest.xml" -> "MANIFEST"
                    ext == "cpp" || ext == "hpp" || ext == "kt" -> "SOURCE"
                    else -> return@forEach
                }
                val detail = if (ext == "so") inspectElfHeader(f) ?: "${f.length()} B" else "${f.length()} B"
                rows.add(InspectedArtifactRow(f.relativeTo(file).path, kind, detail))
                itemsArr.put(JSONObject().put("name", f.name).put("kind", kind).put("bytes", f.length()))
            }
        }

        val nativeMeta = NativeIzanamiBridge.reaInspectTarget(targetPath, mode.lowercase())
        val wrapped = JSONObject().apply {
            put("mode", mode)
            put("target", targetPath)
            put("artifact_count", rows.size)
            put("artifacts", itemsArr)
            put("rea_bridge", runCatching { JSONObject(nativeMeta) }.getOrDefault(nativeMeta))
        }.toString(2)
        findings = rows
        summaryJson = wrapped
        ReLabTargetStore.recordEvidence("APK_BINARY_$mode", targetPath.substringAfterLast('/'), wrapped)
    }

    ReLabScreenChrome(
        title = "APK & Binaries",
        subtitle = targetPath.ifBlank { "No target selected" },
        badge = "[REA]",
        accent = accent,
        onBack = onBack,
        onHome = onHome,
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("INSPECTION PROFILE", style = MaterialTheme.typography.labelMedium, color = accent)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("APK", "ELF .SO", "IL2CPP", "GODOT").forEach { m ->
                                FilterChip(
                                    selected = mode == m,
                                    onClick = { mode = m },
                                    label = { Text(m, fontSize = 11.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { runInspection() },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_apk_inspect_btn")
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = "Inspect target", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Inspect Target", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { findings = emptyList(); summaryJson = "" },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Clear", color = accent)
                            }
                        }
                    }
                }
            }

            if (findings.isNotEmpty()) {
                item {
                    Text(
                        text = "DETECTED ARTIFACTS (${findings.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.TextSecondary
                    )
                }
                items(findings, key = { "${it.kind}_${it.name}" }) { row ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0A0F16),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.name, fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp, color = IzanamiPalette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(row.detail, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(row.kind, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = accent)
                        }
                    }
                }
            }

            if (summaryJson.isNotBlank()) {
                item {
                    GlassPanel(tint = accent, cornerRadius = 14, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = summaryJson,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            color = IzanamiPalette.TextPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
