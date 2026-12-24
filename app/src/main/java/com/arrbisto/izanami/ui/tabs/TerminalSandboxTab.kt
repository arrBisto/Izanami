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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.service.ProotBootstrapManager
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TerminalSandboxTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var distro by remember { mutableStateOf(NativeIzanamiBridge.getSelectedDistro()) }
    var cmd by remember { mutableStateOf("uname -a") }
    val lines = remember {
        mutableStateListOf(
            "[izanami-sandbox] Isolated proot rootfs: ${NativeIzanamiBridge.getSelectedDistro()}_re",
            "[mount] /shared/workspace & /shared/ipc (no personal /sdcard mount)",
            "Type 'help', 'toolchain', or any shell command."
        )
    }
    val accent = Color(0xFF69F0AE)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Terminal Sandbox", style = MaterialTheme.typography.headlineSmall, color = accent)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("kali", "ubuntu", "debian", "arch", "alpine").forEach { d ->
                    FilterChip(
                        selected = distro == d,
                        onClick = {
                            distro = d
                            NativeIzanamiBridge.setSelectedDistro(d)
                        },
                        label = { Text(d, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }

        GlassPanel(
            tint = accent,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(lines) { line ->
                    Text(line, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = cmd,
                onValueChange = { cmd = it },
                label = { Text("$distro$") },
                modifier = Modifier.weight(1f).testTag("terminal_input"),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    val toRun = cmd.trim()
                    if (toRun == "clear") {
                        lines.clear()
                        cmd = ""
                    } else if (toRun.isNotEmpty()) {
                        lines.add("$ $toRun")
                        cmd = ""
                        scope.launch {
                            val out = withContext(Dispatchers.IO) {
                                ProotBootstrapManager.runLocalShellCommand(context, distro, toRun)
                            }
                            lines.add(out)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                modifier = Modifier.height(48.dp).testTag("terminal_run_button")
            ) {
                Text("Run")
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        PersistentHomeBackBar("Sandbox", accent, onBack, onHome)
    }
}
