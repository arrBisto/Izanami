package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun PluginsManagerTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rev by remember { mutableIntStateOf(0) }
    var pluginName by remember { mutableStateOf("orbit_helper") }
    var cppSource by remember {
        mutableStateOf(
            "extern \"C\" void izanami_plugin_register(void* ctx, void* out_tile) {\n" +
                "    // Custom Cordis plugin fiber\n" +
                "}\n"
        )
    }
    var log by remember { mutableStateOf("") }
    val fibers = remember(rev) { NativeIzanamiBridge.pluginsListFibers() }
    val tiles = remember(rev) { NativeIzanamiBridge.pluginsListTiles() }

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Cordis Fibers & Plugin Forge", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Indigo)
            Text("Plugin Forge runs Black Box checkpointing + ECC AgentShield scan before registering dynamic launcher tiles.", style = MaterialTheme.typography.bodySmall)

            OutlinedTextField(
                value = pluginName,
                onValueChange = { pluginName = it },
                label = { Text("Plugin Name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = cppSource,
                onValueChange = { cppSource = it },
                label = { Text("C++20 Plugin Source") },
                modifier = Modifier.fillMaxWidth().height(120.dp)
            )
            Button(
                onClick = {
                    val (ok, msg) = NativeIzanamiBridge.pluginsCompileAndLoad(pluginName, cppSource)
                    log = (if (ok) "OK: " else "BLOCKED: ") + msg
                    rev++
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Indigo, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("plugins_forge_button")
            ) {
                Text("Scan, Stage & Register Tile")
            }
            if (log.isNotBlank()) {
                Text(log, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.Emerald)
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Live Cordis Fiber Graph (${fibers.size})", style = MaterialTheme.typography.titleMedium)
            fibers.forEach { f ->
                GlassPanel(tint = if (f.status == "active" || f.status == "unlocked") IzanamiPalette.Emerald else IzanamiPalette.Indigo, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(f.id, style = MaterialTheme.typography.titleSmall)
                            Text("status: ${f.status}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (f.id.startsWith("plugin.")) {
                            OutlinedButton(
                                onClick = {
                                    NativeIzanamiBridge.pluginsUnload(f.id.removePrefix("plugin."))
                                    rev++
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Unload")
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text("Registered Dynamic Launcher Tiles (${tiles.size})", style = MaterialTheme.typography.titleMedium)
            if (tiles.isEmpty()) {
                Text("No dynamic plugin tiles registered yet. Forge a C++20 plugin above to add one.", style = MaterialTheme.typography.bodySmall)
            } else {
                tiles.forEach { tile ->
                    GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tile.title, style = MaterialTheme.typography.titleSmall)
                                Text("route: ${tile.route} • icon: ${tile.iconName}", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    NativeIzanamiBridge.pluginsUnload(tile.id.removePrefix("plugin_"))
                                    rev++
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }
        PersistentHomeBackBar("Plugins & Forge", IzanamiPalette.Indigo, onBack, onHome)
    }
}
