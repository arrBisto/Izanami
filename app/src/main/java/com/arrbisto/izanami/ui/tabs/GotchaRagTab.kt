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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.RagSearchHit
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun GotchaRagTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var mode by remember { mutableIntStateOf(0) } // 0 = Gotchas, 1 = RAG
    var rev by remember { mutableIntStateOf(0) }
    var sigInput by remember { mutableStateOf("") }
    var ruleInput by remember { mutableStateOf("") }
    var ragFolder by remember { mutableStateOf(context.filesDir.absolutePath) }
    var ragQuery by remember { mutableStateOf("") }
    var ragHits by remember { mutableStateOf<List<RagSearchHit>>(emptyList()) }
    var ragStatus by remember { mutableStateOf("Chunks indexed: ${NativeIzanamiBridge.ragChunkCount()}") }

    val gotchasVersion by NativeIzanamiBridge.gotchasVersion.collectAsStateWithLifecycle()
    val gotchas = remember(rev, gotchasVersion) { NativeIzanamiBridge.gotchaList() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Gotcha Guard & RAG", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Orange)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Gotchas (${gotchas.size})") })
                FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Local RAG") })
            }
        }

        if (mode == 0) {
            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = sigInput,
                    onValueChange = { sigInput = it },
                    label = { Text("Failure Signature") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = ruleInput,
                    onValueChange = { ruleInput = it },
                    label = { Text("Avoidance Rule") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (sigInput.isNotBlank() && ruleInput.isNotBlank()) {
                            NativeIzanamiBridge.gotchaAddManual(sigInput, ruleInput)
                            sigInput = ""
                            ruleInput = ""
                            rev++
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Orange, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gotcha_add_button")
                ) {
                    Text("Add Manual Gotcha")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(gotchas, key = { it.entryId }) { g ->
                    GlassPanel(tint = IzanamiPalette.Orange, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(g.triggerSignature, style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Orange)
                                Text(g.lessonPayload, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(
                                onClick = {
                                    NativeIzanamiBridge.gotchaDelete(g.entryId)
                                    rev++
                                }
                            ) {
                                Icon(Icons.Filled.Delete, "Delete Gotcha", tint = IzanamiPalette.Crimson)
                            }
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = ragFolder,
                    onValueChange = { ragFolder = it },
                    label = { Text("Corpus Folder") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = {
                        val added = NativeIzanamiBridge.ragIndexFolder(ragFolder)
                        ragStatus = "Indexed +$added chunks (total ${NativeIzanamiBridge.ragChunkCount()})"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Orange, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("rag_index_button")
                ) {
                    Text("Index Folder")
                }
                Text(ragStatus, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
                OutlinedTextField(
                    value = ragQuery,
                    onValueChange = { ragQuery = it },
                    label = { Text("Semantic Query (256-bit SimHash)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = { ragHits = NativeIzanamiBridge.ragQuery(ragQuery, 5) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("rag_query_button")
                ) {
                    Text("Search Corpus")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ragHits, key = { it.chunkId }) { hit ->
                    GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${hit.filePath.substringAfterLast('/')} • score=${"%.2f".format(hit.score)}", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan)
                            Text(hit.snippet, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        PersistentHomeBackBar("Gotcha & RAG", IzanamiPalette.Orange, onBack, onHome)
    }
}
