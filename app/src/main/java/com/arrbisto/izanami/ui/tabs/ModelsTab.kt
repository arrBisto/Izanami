package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.RemoteModelProfile
import com.arrbisto.izanami.jni.RemoteProviderType
import com.arrbisto.izanami.jni.ScannedModelItem
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun ModelsTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokenStats by NativeIzanamiBridge.tokenStats.collectAsStateWithLifecycle()
    val remoteProfiles by NativeIzanamiBridge.remoteProfiles.collectAsStateWithLifecycle()
    val activeRemoteId by NativeIzanamiBridge.activeRemoteProfileId.collectAsStateWithLifecycle()

    var folderPath by remember { mutableStateOf(NativeIzanamiBridge.getModelsFolder()) }
    var scanned by remember { mutableStateOf<List<ScannedModelItem>>(emptyList()) }
    var activeLocal by remember { mutableStateOf(NativeIzanamiBridge.getActiveLocalModel()) }

    var selectedProvider by remember { mutableStateOf(RemoteProviderType.GEMINI) }
    var modelName by remember { mutableStateOf(RemoteProviderType.GEMINI.defaultModel) }
    var vaultKey by remember { mutableStateOf("gemini_api_key") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        // Pinned Combined Online Token Counter Banner
        GlassPanel(
            tint = if (tokenStats.isOverBudget) IzanamiPalette.Crimson else IzanamiPalette.Gold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("COMBINED ONLINE TOKEN LEDGER", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold)
                    OutlinedButton(
                        onClick = { NativeIzanamiBridge.remoteResetSessionTokens() },
                        modifier = Modifier.height(48.dp).testTag("models_reset_tokens_button")
                    ) {
                        Text("Reset Session", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Session: ${tokenStats.sessionTotal}", style = MaterialTheme.typography.titleMedium)
                        Text("P ${tokenStats.sessionPromptTokens} / C ${tokenStats.sessionCompletionTokens}", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("All-Time: ${tokenStats.allTimeTotal}", style = MaterialTheme.typography.titleMedium)
                        Text("Budget ${tokenStats.budgetAlertThreshold}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Offline Models (Sticky Single-Slot)", style = MaterialTheme.typography.titleMedium, color = IzanamiPalette.Cyan)
            OutlinedTextField(
                value = folderPath,
                onValueChange = { folderPath = it },
                label = { Text("GGUF / ONNX Folder") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { scanned = NativeIzanamiBridge.scanModelFolder(folderPath) },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("models_scan_button")
                ) {
                    Text("Scan Folder")
                }
                OutlinedButton(
                    onClick = {
                        NativeIzanamiBridge.unloadActiveModel()
                        activeLocal = ""
                    },
                    modifier = Modifier.height(48.dp).testTag("models_unload_button")
                ) {
                    Text("Unload")
                }
            }

            if (scanned.isEmpty()) {
                Text("No models scanned yet. Active local: ${activeLocal.ifBlank { "none" }}", style = MaterialTheme.typography.bodySmall)
            } else {
                scanned.forEach { m ->
                    val isActive = activeLocal == m.path && activeRemoteId.isEmpty()
                    Surface(
                        onClick = {
                            NativeIzanamiBridge.selectActiveModel(m.path, m.mmproj)
                            activeLocal = m.path
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) IzanamiPalette.Emerald.copy(alpha = 0.16f) else Color(0xFF0E1218),
                        border = BorderStroke(1.dp, if (isActive) IzanamiPalette.Emerald else IzanamiPalette.BorderSpec),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(m.name, style = MaterialTheme.typography.titleSmall)
                            Text("role=${m.role} • mmproj=${m.mmproj.substringAfterLast('/').ifBlank { "none" }}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text("Online API Providers (Vault-Linked)", style = MaterialTheme.typography.titleMedium, color = IzanamiPalette.Gold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RemoteProviderType.entries.forEach { p ->
                    FilterChip(
                        selected = selectedProvider == p,
                        onClick = {
                            selectedProvider = p
                            modelName = p.defaultModel
                            vaultKey = "${p.name.lowercase()}_api_key"
                        },
                        label = { Text(p.displayName, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text("Model Name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = vaultKey,
                onValueChange = { vaultKey = it },
                label = { Text("Vault Key Handle ({{VAULT:name}})") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = {
                    val id = "${selectedProvider.name.lowercase()}_${modelName.take(12)}"
                    NativeIzanamiBridge.remoteRegisterProfile(
                        RemoteModelProfile(id, selectedProvider, selectedProvider.defaultUrl, modelName, vaultKey)
                    )
                    NativeIzanamiBridge.remoteActivateProfile(id)
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Gold, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("models_add_remote_button")
            ) {
                Text("Add & Activate Remote Profile")
            }

            remoteProfiles.forEach { rp ->
                val isAct = rp.profileId == activeRemoteId
                Surface(
                    onClick = { NativeIzanamiBridge.remoteActivateProfile(if (isAct) "" else rp.profileId) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isAct) IzanamiPalette.Gold.copy(alpha = 0.16f) else Color(0xFF0E1218),
                    border = BorderStroke(1.dp, if (isAct) IzanamiPalette.Gold else IzanamiPalette.BorderSpec),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rp.provider.displayName} • ${rp.modelName}", style = MaterialTheme.typography.titleSmall)
                            Text("Key handle: {{VAULT:${rp.vaultKeyName}}}", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isAct) "ACTIVE" else "USE", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        PersistentHomeBackBar("Models & Tokens", Color(0xFF40C4FF), onBack, onHome)
    }
}
