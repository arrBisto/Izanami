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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
fun BlackBoxTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rev by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    val checkpoints = remember(rev) { NativeIzanamiBridge.blackboxListCheckpoints() }
    val crashJson = remember(rev) { NativeIzanamiBridge.blackboxGetLastCrashReport() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Black Box Flight Recorder", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Ruby)
            GlassPanel(tint = if (crashJson.contains("true")) IzanamiPalette.Crimson else IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("LAST BOOT SELF-HEAL REPORT", style = MaterialTheme.typography.labelMedium)
                    Text(crashJson, style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(
                onClick = {
                    val id = NativeIzanamiBridge.blackboxCreateCheckpoint("manual_snapshot")
                    status = "Created COW checkpoint #$id"
                    rev++
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Ruby, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("blackbox_checkpoint_button")
            ) {
                Text("Create Manual Checkpoint")
            }
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(checkpoints, key = { it.checkpointId }) { cp ->
                GlassPanel(tint = IzanamiPalette.Ruby, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("#${cp.checkpointId} • ${cp.triggerReason}", style = MaterialTheme.typography.titleSmall)
                            Text("fiber=${cp.activeFiberId}", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                val ok = NativeIzanamiBridge.blackboxRollback(cp.checkpointId)
                                status = if (ok) "Rolled back to #${cp.checkpointId}" else "Rollback failed"
                                rev++
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Rollback")
                        }
                    }
                }
            }
        }

        PersistentHomeBackBar("Black Box", IzanamiPalette.Ruby, onBack, onHome)
    }
}
