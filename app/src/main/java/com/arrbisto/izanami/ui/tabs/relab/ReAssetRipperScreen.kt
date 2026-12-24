package com.arrbisto.izanami.ui.tabs.relab

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.NativeIzanamiBridge.AssetCategory
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.util.zip.ZipFile

private val SUPPORTED_ASSET_EXTS = setOf(
    "png", "webp", "jpg", "jpeg", "glsl", "gdshader", "shader",
    "wav", "ogg", "mp3", "glb", "gltf", "fbx", "obj", "vrm", "tscn"
)

private fun categoryForExtension(ext: String): AssetCategory = when (ext.lowercase()) {
    "vrm" -> AssetCategory.CHARACTERS_VRM
    "tscn" -> AssetCategory.WORLD_ENV
    "png", "webp", "jpg", "jpeg" -> AssetCategory.SPRITES_2D_25D
    "glb", "gltf", "fbx", "obj" -> AssetCategory.MODELS_3D
    "glsl", "gdshader", "shader" -> AssetCategory.VFX_SHADERS
    "wav", "ogg", "mp3" -> AssetCategory.SFX_AUDIO
    else -> AssetCategory.ALL
}

@Composable
fun ReAssetRipperScreen(
    onOpenAssets: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = IzanamiPalette.Gold
    val targetPath by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()
    var packedList by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var statusMsg by remember { mutableStateOf("Ready to scan unencrypted media assets from workspace or archive target.") }

    fun scanAndExtract(extractNow: Boolean) {
        val src = File(targetPath)
        val outDir = File(NativeIzanamiBridge.getWorkspacePath(), "arenas/assets/ripped").apply { mkdirs() }
        val outCanonical = outDir.canonicalPath + File.separator
        val found = mutableListOf<Pair<String, Long>>()
        var extracted = 0

        if (src.exists() && src.isFile && src.extension.lowercase() in listOf("apk", "zip", "jar", "aab")) {
            runCatching {
                ZipFile(src).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements() && found.size < 80) {
                        val e = entries.nextElement()
                        if (e.isDirectory) continue
                        val baseName = File(e.name).name
                        val ext = baseName.substringAfterLast('.', "").lowercase()
                        if (ext !in SUPPORTED_ASSET_EXTS) continue
                        found.add(e.name to e.size)

                        if (extractNow && extracted < 24) {
                            val safeName = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            val dst = File(outDir, safeName)
                            // Zip-slip protection via canonical directory boundary check
                            if (!dst.canonicalPath.startsWith(outCanonical)) continue
                            zip.getInputStream(e).use { input ->
                                dst.outputStream().use { output -> input.copyTo(output) }
                            }
                            NativeIzanamiBridge.assetsRegisterGenerated(
                                category = categoryForExtension(ext),
                                filePath = dst.absolutePath,
                                tagsCsv = "packed,$ext",
                                description = "Extracted from ${src.name}",
                                origin = "Imported"
                            )
                            extracted++
                        }
                    }
                }
            }
        } else if (src.exists() && src.isDirectory) {
            src.walkTopDown().maxDepth(4).filter {
                it.isFile && it.extension.lowercase() in SUPPORTED_ASSET_EXTS
            }.take(80).forEach { f ->
                found.add(f.name to f.length())
                if (extractNow) {
                    NativeIzanamiBridge.assetsRegisterGenerated(
                        category = categoryForExtension(f.extension),
                        filePath = f.absolutePath,
                        tagsCsv = f.extension.lowercase(),
                        description = "Indexed from ${src.name}",
                        origin = "Imported"
                    )
                    extracted++
                }
            }
        }

        packedList = found
        statusMsg = if (extractNow) {
            "Indexed $extracted / ${found.size} assets straight into ASSETS Arena."
        } else {
            "Discovered ${found.size} compatible assets (PNG, WebP, GLSL, WAV, OGG, GLB, VRM)."
        }
        if (extractNow) {
            ReLabTargetStore.recordEvidence("ASSET_PACK", src.name, "{\"found\":${found.size},\"indexed\":$extracted}")
            Toast.makeText(context, "Indexed $extracted assets", Toast.LENGTH_SHORT).show()
        }
    }

    ReLabScreenChrome(
        title = "Asset Ripper",
        subtitle = "Index textures, sprites, shaders & audio → ASSETS",
        badge = "[PACK]",
        accent = accent,
        onBack = onBack,
        onHome = onHome,
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { scanAndExtract(extractNow = false) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_ripper_scan_btn")
                            ) {
                                Text("Scan Entries", color = accent)
                            }
                            Button(
                                onClick = { scanAndExtract(extractNow = true) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_ripper_extract_btn")
                            ) {
                                Icon(Icons.Filled.Inventory, contentDescription = "Send to Assets", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Index → Assets", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenAssets,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Open ASSETS Arena", color = accent)
                        }
                    }
                }
            }

            items(packedList, key = { it.first }) { (name, bytes) ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0C1016),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = IzanamiPalette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${bytes / 1024} KB", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = accent)
                    }
                }
            }
        }
    }
}
