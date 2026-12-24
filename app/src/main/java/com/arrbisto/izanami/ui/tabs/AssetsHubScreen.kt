package com.arrbisto.izanami.ui.tabs

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.NativeIzanamiBridge.AssetCategory
import com.arrbisto.izanami.jni.NativeIzanamiBridge.AssetItem
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.GlassTileCard
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import java.io.File

private data class AssetCatCardSpec(
    val category: AssetCategory,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color
)

@Composable
fun AssetsHubScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = Color(0xFFFFC400)
    val allAssets by NativeIzanamiBridge.assetsList.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf<AssetCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (allAssets.isEmpty()) {
            NativeIzanamiBridge.assetsScanAndIndex()
        }
    }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "asset_${System.currentTimeMillis()}"
                val dstDir = File(NativeIzanamiBridge.getWorkspacePath(), "arenas/assets/imported").apply { mkdirs() }
                val dst = File(dstDir, fileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dst.outputStream().use { output -> input.copyTo(output) }
                }
                NativeIzanamiBridge.assetsRegisterGenerated(
                    category = selectedCategory ?: AssetCategory.ALL,
                    filePath = dst.absolutePath,
                    tagsCsv = dst.extension.lowercase(),
                    description = "Imported via zero-permission document picker",
                    origin = "Imported"
                )
                Toast.makeText(context, "Indexed ${dst.name}", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Failed to import asset", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val categorySpecs = remember {
        listOf(
            AssetCatCardSpec(AssetCategory.CHARACTERS_VRM, ".vrm / rigged skins", Icons.Filled.Person, Color(0xFF00E5FF)),
            AssetCatCardSpec(AssetCategory.WORLD_ENV, ".tscn / .blend / HDR", Icons.Filled.Landscape, Color(0xFF00E676)),
            AssetCatCardSpec(AssetCategory.SPRITES_2D_25D, ".png / .webp sheets", Icons.Filled.Image, Color(0xFFFF4081)),
            AssetCatCardSpec(AssetCategory.MODELS_3D, ".glb / .fbx / .obj", Icons.Filled.ViewInAr, Color(0xFFB388FF)),
            AssetCatCardSpec(AssetCategory.TEXTURES_MATS, "PBR albedo & normal", Icons.Filled.Texture, Color(0xFFFF9100)),
            AssetCatCardSpec(AssetCategory.VFX_SHADERS, ".glsl / .gdshader", Icons.Filled.AutoFixHigh, Color(0xFF29B6F6)),
            AssetCatCardSpec(AssetCategory.SFX_AUDIO, ".wav / .ogg / .mp3", Icons.Filled.AudioFile, Color(0xFFAEEA00)),
            AssetCatCardSpec(AssetCategory.ALL, "Browse full arena", Icons.Filled.GridView, Color(0xFFFFC400))
        )
    }

    val activeCat = selectedCategory
    val visibleItems = remember(allAssets, activeCat, searchQuery) {
        NativeIzanamiBridge.assetsQuery(activeCat ?: AssetCategory.ALL, searchQuery)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        // Header + Search + Import/Scan Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeCat == null) "ASSETS ARENA" else activeCat.label.uppercase(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = accent
                    )
                    Text(
                        text = "Zero-copy sparse mmap index • ${allAssets.size} indexed",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
                if (activeCat != null) {
                    OutlinedButton(
                        onClick = { selectedCategory = null },
                        modifier = Modifier.height(42.dp)
                    ) {
                        Text("Categories", fontSize = 11.sp, color = accent)
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Semantic asset search", tint = accent) },
                placeholder = { Text("Semantic SimHash search (e.g. cyber, render, shader)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = IzanamiPalette.BorderSpec
                ),
                modifier = Modifier.fillMaxWidth().testTag("assets_search_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val n = NativeIzanamiBridge.assetsScanAndIndex()
                        Toast.makeText(context, "Scanned & indexed $n assets", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("assets_scan_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Scan workspace", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Workspace", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { importPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("assets_import_btn")
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = "Import asset file", tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import File", color = accent, fontSize = 12.sp)
                }
            }
        }

        // Two-tier Mobile Sub-Hub: Category Cards or Filtered Asset Browser
        if (activeCat == null && searchQuery.isBlank()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                items(categorySpecs, key = { it.category.name }) { spec ->
                    val count = allAssets.count { spec.category == AssetCategory.ALL || it.category == spec.category }
                    GlassTileCard(
                        title = spec.category.label,
                        subtitle = spec.subtitle,
                        icon = spec.icon,
                        tint = spec.tint,
                        badge = "$count",
                        testTag = "asset_cat_${spec.category.name.lowercase()}",
                        onClick = { selectedCategory = spec.category },
                        modifier = Modifier.height(126.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleItems.isEmpty()) {
                    item {
                        GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("No indexed assets match yet.", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Generate renders in Image Gen / Blender Studio or tap Import File to index assets into arenas/assets.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IzanamiPalette.TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(visibleItems, key = { it.id }) { item ->
                        AssetPreviewCard(
                            item = item,
                            accent = accent,
                            onSendTo = { target ->
                                NativeIzanamiBridge.assetsSendToTarget(item, target)
                                Toast.makeText(context, "Sent ${item.name} → $target", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }

        PersistentHomeBackBar(
            currentTitle = if (activeCat == null) "Assets" else activeCat.label,
            accent = accent,
            onBack = {
                if (activeCat != null) selectedCategory = null else onBack()
            },
            onHome = onHome
        )
    }
}

@Composable
private fun AssetPreviewCard(
    item: AssetItem,
    accent: Color,
    onSendTo: (String) -> Unit
) {
    val isImage = item.name.endsWith(".png", true) || item.name.endsWith(".jpg", true) ||
        item.name.endsWith(".jpeg", true) || item.name.endsWith(".webp", true)
    val thumb = remember(item.path) {
        if (isImage && File(item.path).exists()) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(item.path, opts)?.asImageBitmap()
            }.getOrNull()
        } else null
    }

    GlassPanel(tint = accent, cornerRadius = 16, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0C1219)),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = item.category.badge,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = accent
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${item.origin} • ${formatBytes(item.sizeBytes)} • #${item.tagsCsv}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("godot" to "Godot", "blender" to "Blender", "vscodroid" to "IDE", "avatar_skin" to "Skin").forEach { (key, label) ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clickable { onSendTo(key) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = accent)
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> "${"%.1f".format(bytes / 1_048_576.0)} MB"
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}
