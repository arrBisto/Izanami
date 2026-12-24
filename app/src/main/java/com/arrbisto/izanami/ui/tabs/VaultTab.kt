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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun VaultTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rev by remember { mutableIntStateOf(0) }
    var unlocked by remember(rev) { mutableStateOf(NativeIzanamiBridge.isVaultUnlocked()) }
    var keyName by remember { mutableStateOf("gemini_api_key") }
    var secretVal by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val keys = remember(rev) { NativeIzanamiBridge.vaultListKeys() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Zero-Knowledge Vault", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Gold)
            Text(
                "Secrets are encrypted with Android Keystore TEE (AES-256-GCM / libsodium XSalsa20-Poly1305 in native builds). The LLM only ever sees {{VAULT:key_name}}.",
                style = MaterialTheme.typography.bodySmall
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val ok = NativeIzanamiBridge.vaultUnlockWithTee()
                        status = if (ok) "Vault unlocked via hardware-backed Keystore." else "Unlock failed."
                        rev++
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Gold, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("vault_unlock_button")
                ) {
                    Icon(if (unlocked) Icons.Filled.LockOpen else Icons.Filled.Lock, null)
                    Text(if (unlocked) " Unlocked" else " Unlock TEE")
                }
                if (unlocked) {
                    OutlinedButton(
                        onClick = {
                            NativeIzanamiBridge.vaultLock()
                            status = "Vault locked & memory wiped."
                            rev++
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Lock")
                    }
                }
            }

            if (unlocked) {
                OutlinedTextField(
                    value = keyName,
                    onValueChange = { keyName = it },
                    label = { Text("Handle Name (e.g. openai_api_key)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = secretVal,
                    onValueChange = { secretVal = it },
                    label = { Text("Secret Value (masked)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (NativeIzanamiBridge.vaultStore(keyName, secretVal)) {
                            secretVal = ""
                            status = "Sealed {{VAULT:$keyName}} securely."
                            rev++
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vault_store_button")
                ) {
                    Text("Seal Secret in Vault")
                }
            }
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(keys, key = { it }) { k ->
                GlassPanel(tint = IzanamiPalette.Gold, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("{{VAULT:$k}}", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Gold)
                            Text("•••••••••••••• (SEALED)", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = {
                            NativeIzanamiBridge.vaultDelete(k)
                            rev++
                        }) {
                            Icon(Icons.Filled.Delete, "Delete Secret", tint = IzanamiPalette.Crimson)
                        }
                    }
                }
            }
            if (keys.isEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("No sealed keys stored yet.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        PersistentHomeBackBar("Vault", IzanamiPalette.Gold, onBack, onHome)
    }
}
