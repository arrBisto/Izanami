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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.service.GitHubAuthManager
import com.arrbisto.izanami.service.VscodroidServerManager
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun VscodroidIdeTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    initialFile: String? = null,
    initialLine: Int = 1,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val workspace = remember { NativeIzanamiBridge.getWorkspacePath() }
    var activeFile by remember { mutableStateOf(initialFile?.takeIf { it.isNotBlank() } ?: "plugins/hello_izanami.cpp") }
    var editorText by remember {
        mutableStateOf(VscodroidServerManager.readFile(workspace, activeFile))
    }
    var status by remember { mutableStateOf("Workspace bound: $workspace") }
    LaunchedEffect(initialFile, initialLine) {
        if (!initialFile.isNullOrBlank()) {
            activeFile = initialFile
            editorText = VscodroidServerManager.readFile(workspace, initialFile)
            status = "Opened $initialFile:$initialLine"
        }
    }
    val ghLinked = remember(status) { GitHubAuthManager.isTokenLinked() }
    val keys = listOf("TAB", "{", "}", "(", ")", ";", "->", "std::", "//")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("VSCodroid Mobile IDE", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Cobalt)
                Text(
                    if (ghLinked) "GH SEALED" else "GH UNLINKED",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (ghLinked) IzanamiPalette.Emerald else IzanamiPalette.Gold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { GitHubAuthManager.openDeviceAuthPage(context) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("GitHub OAuth")
                }
                Button(
                    onClick = {
                        val ok = VscodroidServerManager.writeFile(workspace, activeFile, editorText)
                        status = if (ok) "Saved $activeFile" else "Save failed"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cobalt, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("vscodroid_save_button")
                ) {
                    Text("Save File")
                }
            }
            OutlinedTextField(
                value = activeFile,
                onValueChange = { activeFile = it },
                label = { Text("Relative File Path") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Text(status, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
        }

        GlassPanel(
            tint = IzanamiPalette.Cobalt,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = editorText,
                onValueChange = { editorText = it },
                modifier = Modifier.fillMaxSize().padding(6.dp).testTag("vscodroid_editor_input")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        // Mobile coding accessory bar
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(keys) { k ->
                Surface(
                    onClick = { editorText += if (k == "TAB") "    " else k },
                    color = Color(0xFF131822),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = k,
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.Cyan,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        PersistentHomeBackBar("VSCodroid", IzanamiPalette.Cobalt, onBack, onHome)
    }
}
