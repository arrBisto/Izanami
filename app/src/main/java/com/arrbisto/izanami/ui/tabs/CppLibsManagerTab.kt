package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

private val ElectricBlue = Color(0xFF0091EA)

@Composable
fun CppLibsManagerTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val installedLibs by NativeIzanamiBridge.installedCppLibs.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    var targetAndroidArm64 by remember { mutableStateOf(true) }
    var customId by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("https://github.com/") }
    var customTag by remember { mutableStateOf("main") }
    var customFlags by remember { mutableStateOf("-DBUILD_TESTING=OFF -DBUILD_SHARED_LIBS=OFF") }
    var buildLog by remember { mutableStateOf("[cpplib] Toolchain ready: CMake + Ninja -j8 + lld + ccache (2 GB cache).") }
    var logIsError by remember { mutableStateOf(false) }

    val catalog = remember(searchQuery) { NativeIzanamiBridge.cppLibListCatalog(searchQuery) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Build,
                    contentDescription = "C++ Libs Manager",
                    tint = ElectricBlue,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("C++ LIBS MANAGER", style = MaterialTheme.typography.titleMedium, color = ElectricBlue)
                    Text(
                        "Ninja -j8 • lld • ccache • ${installedLibs.size} installed",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.TextSecondary
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ElectricBlue.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Speed, null, tint = ElectricBlue, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ABI v${NativeIzanamiBridge.getAbiVersion()}", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Target ABI toggle & KV-Cache snapshot controls
            item {
                GlassPanel(tint = ElectricBlue, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Build Target ABI", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (targetAndroidArm64) "Android arm64-v8a (-DANDROID_ABI=arm64-v8a)"
                                    else "Sandbox proot aarch64 (/shared/workspace/libs)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Switch(
                                checked = targetAndroidArm64,
                                onCheckedChange = { targetAndroidArm64 = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = ElectricBlue),
                                modifier = Modifier.testTag("cpplib_target_switch")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val ok = NativeIzanamiBridge.saveKernelKvSnapshot()
                                    logIsError = !ok
                                    buildLog = if (ok) "[kv] Saved SLOT_1_KERNEL snapshot for instant cold-start warmup."
                                    else "[kv] Failed to save kernel KV snapshot."
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF102433), contentColor = IzanamiPalette.Cyan),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("cpplib_save_kv_btn")
                            ) {
                                Text("Save KV", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val ok = NativeIzanamiBridge.loadKernelKvSnapshot()
                                    logIsError = !ok
                                    buildLog = if (ok) "[kv] Restored SLOT_1_KERNEL snapshot (100% KV reuse)."
                                    else "[kv] No snapshot found yet — tap Save KV first."
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E2920), contentColor = IzanamiPalette.Emerald),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("cpplib_load_kv_btn")
                            ) {
                                Text("Load KV", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Build console output
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF05080D),
                    border = BorderStroke(1.dp, if (logIsError) IzanamiPalette.Crimson else ElectricBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildLog,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = if (logIsError) IzanamiPalette.Crimson else Color(0xFFB5E6FF),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Custom Git Importer
            item {
                GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Custom Git / CMake Importer", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Cyan)
                        OutlinedTextField(
                            value = customId,
                            onValueChange = { customId = it },
                            label = { Text("Library ID (e.g. my_dsp)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cpplib_custom_id_input")
                        )
                        OutlinedTextField(
                            value = customUrl,
                            onValueChange = { customUrl = it },
                            label = { Text("HTTPS Git URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cpplib_custom_url_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = customTag,
                                onValueChange = { customTag = it },
                                label = { Text("Tag / Branch") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("cpplib_custom_tag_input")
                            )
                        }
                        OutlinedTextField(
                            value = customFlags,
                            onValueChange = { customFlags = it },
                            label = { Text("CMake Flags") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cpplib_custom_flags_input")
                        )
                        Button(
                            onClick = {
                                val res = NativeIzanamiBridge.cppLibInstallFromGit(
                                    libId = customId,
                                    gitUrl = customUrl,
                                    gitTag = customTag,
                                    cmakeFlags = customFlags,
                                    targetAndroidArm64 = targetAndroidArm64
                                )
                                res.onSuccess {
                                    logIsError = false
                                    buildLog = it
                                }.onFailure {
                                    logIsError = true
                                    buildLog = "[cpplib] REJECTED: ${it.message}"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("cpplib_custom_install_btn")
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clone & Stage Build (Ninja -j8)")
                        }
                    }
                }
            }

            // Installed Registry
            if (installedLibs.isNotEmpty()) {
                item {
                    Text(
                        "Installed Registry (${installedLibs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = IzanamiPalette.Emerald
                    )
                }
                items(installedLibs, key = { "inst_${it.id}" }) { lib ->
                    GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.CheckCircle, "Installed", tint = IzanamiPalette.Emerald, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${lib.id} @ ${lib.gitTag}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${if (lib.targetAndroidArm64) "arm64-v8a" else "sandbox"} • ${lib.gitUrl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    NativeIzanamiBridge.cppLibRemove(lib.id)
                                    logIsError = false
                                    buildLog = "[cpplib] Removed ${lib.id} and cleaned build artifacts."
                                },
                                modifier = Modifier.testTag("cpplib_remove_${lib.id}")
                            ) {
                                Icon(Icons.Filled.Delete, "Remove ${lib.id}", tint = IzanamiPalette.Crimson)
                            }
                        }
                    }
                }
            }

            // Searchable Curated Catalog
            item {
                Text("Curated C++20 Catalog (${catalog.size})", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Filled.Search, "Search catalog", tint = ElectricBlue) },
                    label = { Text("Search OpenCV, Boost, fmt, Box2D, GLM...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cpplib_search_input")
                )
            }

            items(catalog, key = { it.id }) { item ->
                val isInstalled = installedLibs.any { it.id == item.id }
                GlassPanel(
                    tint = if (isInstalled) IzanamiPalette.Emerald else ElectricBlue,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${item.category} • ${item.defaultTag}", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isInstalled) IzanamiPalette.Emerald.copy(alpha = 0.16f) else ElectricBlue.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (isInstalled) "STAGED" else "READY",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isInstalled) IzanamiPalette.Emerald else ElectricBlue,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(item.description, style = MaterialTheme.typography.bodySmall)
                        Text(
                            item.cmakeFlags,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = IzanamiPalette.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val res = NativeIzanamiBridge.cppLibInstallFromGit(
                                        libId = item.id,
                                        gitUrl = item.gitUrl,
                                        gitTag = item.defaultTag,
                                        cmakeFlags = item.cmakeFlags,
                                        targetAndroidArm64 = targetAndroidArm64
                                    )
                                    res.onSuccess {
                                        logIsError = false
                                        buildLog = it
                                    }.onFailure {
                                        logIsError = true
                                        buildLog = "[cpplib] ERROR: ${it.message}"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isInstalled) IzanamiPalette.Emerald else ElectricBlue,
                                    contentColor = if (isInstalled) Color.Black else Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cpplib_install_${item.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(if (isInstalled) "Rebuild (${item.defaultTag})" else "Install (${item.defaultTag})")
                                }
                            }
                        }
                    }
                }
            }
        }

        PersistentHomeBackBar(
            currentTitle = "C++ Libs",
            accent = ElectricBlue,
            onBack = onBack,
            onHome = onHome
        )
    }
}
