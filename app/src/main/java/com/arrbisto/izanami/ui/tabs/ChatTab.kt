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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun ChatTab(
    onToggleDuplexService: (Boolean) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val messages by NativeIzanamiBridge.chatMessages.collectAsStateWithLifecycle()
    val streaming by NativeIzanamiBridge.streamingSpeech.collectAsStateWithLifecycle()
    val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()
    val voiceCfg by NativeIzanamiBridge.voiceConfig.collectAsStateWithLifecycle()
    val tokenStats by NativeIzanamiBridge.tokenStats.collectAsStateWithLifecycle()
    val remoteId by NativeIzanamiBridge.activeRemoteProfileId.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var agentUiMode by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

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
        // Slim full-screen chat header bar (avatar stage moved out to the dedicated Orb Skin tab)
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
                        if (remoteId.isNotEmpty()) {
                            Text(
                                text = "${tokenStats.sessionTotal} tok • ${telemetry.state.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (tokenStats.isOverBudget) IzanamiPalette.Crimson else IzanamiPalette.TextSecondary
                            )
                        } else {
                            Text(
                                text = telemetry.state.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = IzanamiPalette.TextSecondary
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
                        text = "Ask Izanami anything, run d/dx 3*x^4, or tap Orb Skin on the main menu to change your bot skin.",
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

        // Input row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                        if (prompt.isNotBlank()) {
                            NativeIzanamiBridge.submitUserPrompt(prompt, agentUiMode)
                            prompt = ""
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
