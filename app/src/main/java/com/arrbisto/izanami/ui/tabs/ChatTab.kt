package com.arrbisto.izanami.ui.tabs

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

private data class ChatAttachment(
    val uri: Uri,
    val label: String,
    val isPhoto: Boolean
)

@Composable
fun ChatTab(
    onToggleDuplexService: (Boolean) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val messages by NativeIzanamiBridge.chatMessages.collectAsStateWithLifecycle()
    val streaming by NativeIzanamiBridge.streamingSpeech.collectAsStateWithLifecycle()
    val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()
    val voiceCfg by NativeIzanamiBridge.voiceConfig.collectAsStateWithLifecycle()
    val tokenStats by NativeIzanamiBridge.tokenStats.collectAsStateWithLifecycle()
    val remoteId by NativeIzanamiBridge.activeRemoteProfileId.collectAsStateWithLifecycle()
    val totalHistoryTurns by NativeIzanamiBridge.totalHistoryTurnCount.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var agentUiMode by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    val attachments = remember { mutableStateListOf<ChatAttachment>() }
    val listState = rememberLazyListState()

    fun resolveDisplayName(uri: Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else fallback
            } ?: fallback
        }.getOrDefault(fallback)
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            attachments.add(ChatAttachment(uri, resolveDisplayName(uri, "photo.jpg"), true))
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            attachments.add(ChatAttachment(uri, resolveDisplayName(uri, "file"), false))
        }
    }

    val isActive = streaming.isNotBlank() ||
        telemetry.state == AgentVisualState.THINKING ||
        telemetry.state == AgentVisualState.ACTING

    LaunchedEffect(messages.size, streaming) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        // Slim full-screen chat header bar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF07110D),
            border = BorderStroke(1.dp, IzanamiPalette.Emerald.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isActive) IzanamiPalette.Emerald else IzanamiPalette.Crimson)
                    )
                    Column {
                        Text(
                            text = "IZANAMI CHAT",
                            style = MaterialTheme.typography.titleSmall,
                            color = IzanamiPalette.Emerald
                        )
                        val historySuffix = if (totalHistoryTurns > messages.size) {
                            " • ${messages.size}/$totalHistoryTurns mmap"
                        } else if (totalHistoryTurns > 0) {
                            " • $totalHistoryTurns mmap"
                        } else ""
                        if (remoteId.isNotEmpty()) {
                            val speedText = if (telemetry.tokensPerSec > 0f) {
                                " • ${"%.1f".format(telemetry.tokensPerSec)} tok/s"
                            } else ""
                            Text(
                                text = "${tokenStats.sessionTotal} tok$speedText$historySuffix",
                                style = MaterialTheme.typography.labelMedium,
                                color = IzanamiPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            val kvText = "KV ${"%.0f".format(telemetry.kvReusePct)}%"
                            val speedText = "${"%.1f".format(telemetry.tokensPerSec)} tok/s"
                            Text(
                                text = "$kvText • $speedText$historySuffix",
                                style = MaterialTheme.typography.labelMedium,
                                color = IzanamiPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = agentUiMode,
                        onClick = { agentUiMode = !agentUiMode },
                        leadingIcon = { Icon(Icons.Filled.TouchApp, null, modifier = Modifier.size(16.dp)) },
                        label = { Text("UI", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("chat_ui_agent_chip")
                    )
                    FilterChip(
                        selected = voiceCfg.duplexEnabled,
                        onClick = {
                            val next = !voiceCfg.duplexEnabled
                            NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(duplexEnabled = next))
                            onToggleDuplexService(next)
                        },
                        leadingIcon = {
                            Icon(
                                if (voiceCfg.duplexEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                                null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                if (voiceCfg.duplexEnabled) "Mic" else "Off",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("chat_duplex_chip")
                    )
                }
            }
        }

        // Full-screen chat transcript
        if (messages.isEmpty() && streaming.isBlank()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.Forum,
                        contentDescription = null,
                        tint = IzanamiPalette.Emerald.copy(alpha = 0.55f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Chat is clear and ready",
                        style = MaterialTheme.typography.titleMedium,
                        color = IzanamiPalette.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap + to attach photos or any file, or type a message below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (totalHistoryTurns > messages.size) {
                    item(key = "load_older_history") {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                onClick = { NativeIzanamiBridge.loadOlderHistoryWindow() },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0D141C),
                                border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
                                modifier = Modifier.testTag("chat_load_older_button")
                            ) {
                                Text(
                                    text = "Load older (${totalHistoryTurns - messages.size} in mmap)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IzanamiPalette.Cyan,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (msg.isUser) IzanamiPalette.Emerald.copy(alpha = 0.16f) else Color(0xFF0E1218),
                            border = BorderStroke(
                                1.dp,
                                if (msg.isUser) IzanamiPalette.Emerald.copy(alpha = 0.45f) else IzanamiPalette.BorderSpec
                            ),
                            modifier = Modifier.fillMaxWidth(0.86f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(msg.routeTag, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.TextSecondary)
                            }
                        }
                    }
                }
                if (streaming.isNotBlank()) {
                    item(key = "streaming_bubble") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF10161D),
                            border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.50f)),
                            modifier = Modifier.fillMaxWidth(0.88f)
                        ) {
                            Text(
                                text = streaming,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IzanamiPalette.Cyan,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // Pending photo/file attachment chips
        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attachments.forEach { att ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0F161E),
                        border = BorderStroke(1.dp, (if (att.isPhoto) IzanamiPalette.Cyan else IzanamiPalette.Gold).copy(alpha = 0.55f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 10.dp, end = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (att.isPhoto) Icons.Filled.Image else Icons.Filled.AttachFile,
                                contentDescription = null,
                                tint = if (att.isPhoto) IzanamiPalette.Cyan else IzanamiPalette.Gold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = att.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { attachments.remove(att) },
                                modifier = Modifier.testTag("chat_remove_att")
                            ) {
                                Icon(Icons.Filled.Close, "Remove attachment", tint = IzanamiPalette.TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Input row with zero-permission + photo/file picker menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                IconButton(
                    onClick = { showAttachMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10161D))
                        .testTag("chat_attach_button")
                ) {
                    Icon(Icons.Filled.Add, "Attach photo or file", tint = IzanamiPalette.Emerald)
                }
                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = { showAttachMenu = false },
                    modifier = Modifier.background(Color(0xFF0E131B))
                ) {
                    DropdownMenuItem(
                        text = { Text("Photo from Gallery", color = Color.White) },
                        leadingIcon = { Icon(Icons.Filled.Image, null, tint = IzanamiPalette.Cyan) },
                        onClick = {
                            showAttachMenu = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Any File / Document", color = Color.White) },
                        leadingIcon = { Icon(Icons.Filled.AttachFile, null, tint = IzanamiPalette.Gold) },
                        onClick = {
                            showAttachMenu = false
                            filePicker.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text("Ask Izanami or run d/dx 3*x^4...") },
                modifier = Modifier.weight(1f).testTag("chat_prompt_input"),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(6.dp))
            if (streaming.isNotBlank()) {
                Surface(
                    onClick = { NativeIzanamiBridge.interruptCurrentTask() },
                    shape = CircleShape,
                    color = IzanamiPalette.Crimson.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, IzanamiPalette.Crimson),
                    modifier = Modifier.size(48.dp).testTag("chat_stop_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Stop, "Stop", tint = IzanamiPalette.Crimson)
                    }
                }
            } else {
                IconButton(
                    onClick = {
                        if (prompt.isNotBlank() || attachments.isNotEmpty()) {
                            val prefix = if (attachments.isNotEmpty()) {
                                "[Attached: ${attachments.joinToString(", ") { it.label }}] "
                            } else ""
                            NativeIzanamiBridge.submitUserPrompt(prefix + prompt.ifBlank { "Inspect attached file(s)." }, agentUiMode)
                            prompt = ""
                            attachments.clear()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(IzanamiPalette.Emerald)
                        .testTag("chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.Black)
                }
            }
        }

        PersistentHomeBackBar("Chat", IzanamiPalette.Emerald, onBack, onHome)
    }
}
