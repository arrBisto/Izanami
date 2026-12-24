package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.OrbGestureMode
import com.arrbisto.izanami.jni.VoiceGender
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun VoiceSettingsTab(
    onToggleDuplexService: (Boolean) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val voiceCfg by NativeIzanamiBridge.voiceConfig.collectAsStateWithLifecycle()
    val accent = Color(0xFF00E5A3)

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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text("VOICE & TALKING", style = MaterialTheme.typography.headlineSmall, color = accent)
                Text(
                    "Voice profile, hands-free Open Chat & Orb press-to-talk",
                    style = MaterialTheme.typography.bodySmall,
                    color = IzanamiPalette.TextSecondary
                )
            }

            // Open Chat (Back-and-forth full-duplex talking)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (voiceCfg.duplexEnabled) accent.copy(alpha = 0.20f) else Color(0xFF0C1018),
                border = BorderStroke(
                    width = if (voiceCfg.duplexEnabled) 2.dp else 1.dp,
                    color = if (voiceCfg.duplexEnabled) accent else accent.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = !voiceCfg.duplexEnabled
                        NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(duplexEnabled = next))
                        onToggleDuplexService(next)
                    }
                    .testTag("voice_open_chat_button")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (voiceCfg.duplexEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                            contentDescription = "Open Chat voice",
                            tint = if (voiceCfg.duplexEnabled) accent else IzanamiPalette.TextSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = if (voiceCfg.duplexEnabled) "OPEN CHAT: LIVE" else "START OPEN CHAT",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (voiceCfg.duplexEnabled) accent else Color.White
                            )
                            Text(
                                text = "Back-and-forth hands-free talking with barge-in",
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = voiceCfg.duplexEnabled,
                        onCheckedChange = { next ->
                            NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(duplexEnabled = next))
                            onToggleDuplexService(next)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = accent)
                    )
                }
            }

            // Voice Gender selector: Female / Male
            Text("Voice Profile", style = MaterialTheme.typography.titleSmall, color = accent)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VoiceGender.entries.forEach { g ->
                    val selected = voiceCfg.gender == g
                    val tint = if (g == VoiceGender.FEMALE) IzanamiPalette.Magenta else IzanamiPalette.Cyan
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tint.copy(alpha = if (selected) 0.22f else 0.08f),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, tint.copy(alpha = if (selected) 1f else 0.42f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .clickable { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(gender = g)) }
                            .testTag("voice_gender_${g.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Filled.CheckCircle, null, tint = tint, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = g.label.uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Voice Output + Sliders
            GlassPanel(tint = accent, cornerRadius = 16, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.VolumeUp, null, tint = accent, modifier = Modifier.size(20.dp))
                            Text("Voice Output", style = MaterialTheme.typography.titleSmall)
                        }
                        Switch(
                            checked = voiceCfg.voiceOutputEnabled,
                            onCheckedChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(voiceOutputEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = accent)
                        )
                    }

                    Text("Speech Rate: ${"%.2f".format(voiceCfg.speechRate)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = voiceCfg.speechRate,
                        onValueChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(speechRate = it)) },
                        valueRange = 0.75f..1.50f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )

                    Text("Pitch Offset: ${if (voiceCfg.pitchShift >= 0) "+" else ""}${"%.2f".format(voiceCfg.pitchShift)}", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = voiceCfg.pitchShift,
                        onValueChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(pitchShift = it)) },
                        valueRange = -0.25f..0.25f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Cyan, activeTrackColor = IzanamiPalette.Cyan)
                    )

                    Text("Silence Cutoff (VAD): ${voiceCfg.vadSilenceMs} ms", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = voiceCfg.vadSilenceMs.toFloat(),
                        onValueChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(vadSilenceMs = it.toInt())) },
                        valueRange = 200f..1200f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Gold, activeTrackColor = IzanamiPalette.Gold)
                    )

                    Button(
                        onClick = {
                            NativeIzanamiBridge.voiceSpeakText("Izanami ${voiceCfg.gender.label.lowercase()} voice ready for open chat.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("voice_test_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test ${voiceCfg.gender.label} Voice", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Orb Press-to-Talk vs Drag Detection Settings
            Text("Orb Press-to-Talk Settings", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Cyan)
            GlassPanel(tint = IzanamiPalette.Cyan, cornerRadius = 16, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.TouchApp, null, tint = IzanamiPalette.Cyan, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Enable Orb Press-to-Talk", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Dragging past touch threshold moves the orb instead",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IzanamiPalette.TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = voiceCfg.pressToTalkEnabled,
                            onCheckedChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(pressToTalkEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = IzanamiPalette.Cyan)
                        )
                    }

                    OrbGestureMode.entries.forEach { gm ->
                        val selected = voiceCfg.orbGestureMode == gm
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) IzanamiPalette.Cyan.copy(alpha = 0.18f) else Color(0xFF0B0F17),
                            border = BorderStroke(
                                if (selected) 1.6.dp else 1.dp,
                                if (selected) IzanamiPalette.Cyan else IzanamiPalette.BorderSpec
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(orbGestureMode = gm)) }
                                .testTag("orb_gesture_${gm.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.Forum,
                                    contentDescription = null,
                                    tint = if (selected) IzanamiPalette.Cyan else IzanamiPalette.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(gm.label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(gm.description, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                                }
                            }
                        }
                    }

                    if (voiceCfg.orbGestureMode == OrbGestureMode.HOLD_TO_TALK) {
                        Text(
                            text = "Hold-to-Talk Delay: ${voiceCfg.holdToTalkDelayMs} ms (higher avoids accidental talks when moving)",
                            style = MaterialTheme.typography.labelMedium,
                            color = IzanamiPalette.TextSecondary
                        )
                        Slider(
                            value = voiceCfg.holdToTalkDelayMs.toFloat(),
                            onValueChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(holdToTalkDelayMs = it.toInt())) },
                            valueRange = 220f..750f,
                            colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Cyan, activeTrackColor = IzanamiPalette.Cyan)
                        )
                    }
                }
            }
        }

        PersistentHomeBackBar("Voice", accent, onBack, onHome)
    }
}
