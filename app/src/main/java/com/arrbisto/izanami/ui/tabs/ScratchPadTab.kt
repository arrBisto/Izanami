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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
fun ScratchPadTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val channels = listOf("user_notes", "vision", "math", "proot", "swarm_handoff")
    var selectedChannel by remember { mutableStateOf("user_notes") }
    var noteInput by remember { mutableStateOf("") }
    var rev by remember { mutableIntStateOf(0) }
    val entries = remember(selectedChannel, rev) { NativeIzanamiBridge.scratchpadRead(selectedChannel) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Swarm Scratch Pad", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Lime)
                OutlinedButton(
                    onClick = {
                        NativeIzanamiBridge.scratchpadClearChannel(selectedChannel)
                        rev++
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Clear")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(channels) { ch ->
                    FilterChip(
                        selected = selectedChannel == ch,
                        onClick = { selectedChannel = ch },
                        label = { Text("#$ch", style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (entries.isEmpty()) {
                item {
                    Text("No entries in #$selectedChannel yet.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                items(entries, key = { it.id }) { e ->
                    GlassPanel(tint = IzanamiPalette.Lime, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${e.authorFiber} • #${e.channel}", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Lime)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(e.note, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text("Pin note to #$selectedChannel") },
                modifier = Modifier.weight(1f).testTag("scratchpad_note_input"),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    if (noteInput.isNotBlank()) {
                        NativeIzanamiBridge.scratchpadPost(selectedChannel, "user", noteInput)
                        noteInput = ""
                        rev++
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Lime, contentColor = Color.Black),
                modifier = Modifier.height(48.dp).testTag("scratchpad_post_button")
            ) {
                Text("Pin")
            }
        }

        PersistentHomeBackBar("Scratch Pad", IzanamiPalette.Lime, onBack, onHome)
    }
}
