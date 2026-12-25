package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.SoulVector
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

private data class SoulMoodPreset(
    val id: String,
    val label: String,
    val accent: Color,
    val vector: SoulVector,
    val previewLine: String
)

private fun buildMoodPresets(uncensored: Boolean, mirror: Boolean): List<SoulMoodPreset> = listOf(
    SoulMoodPreset(
        id = "playful_banter",
        label = "Playful Banter",
        accent = IzanamiPalette.Emerald,
        vector = SoulVector(
            joyPlayfulness = 0.80f, warmthAffection = 0.60f, flirtTease = 0.35f,
            sarcasmSass = 0.48f, banterMischief = 0.85f, darkDirtyHumor = 0.30f,
            aggressionHeat = 0.05f, curiosityIntrigue = 0.65f, confidenceDominance = 0.55f,
            breathinessIntimacy = 0.20f, uncensoredEnabled = uncensored, mirrorUserEnergy = mirror
        ),
        previewLine = "*chuckle* Oh, you think you can out-banter me? Cute. Try harder."
    ),
    SoulMoodPreset(
        id = "sassy_cutting",
        label = "Sassy & Cutting",
        accent = Color(0xFFFF4081),
        vector = SoulVector(
            joyPlayfulness = 0.15f, warmthAffection = -0.05f, flirtTease = 0.22f,
            sarcasmSass = 0.92f, banterMischief = 0.78f, darkDirtyHumor = 0.50f,
            aggressionHeat = 0.42f, curiosityIntrigue = 0.35f, confidenceDominance = 0.85f,
            breathinessIntimacy = 0.18f, uncensoredEnabled = uncensored, mirrorUserEnergy = mirror
        ),
        previewLine = "*sigh* Seriously? I watched that stack trace and even my registers cringed."
    ),
    SoulMoodPreset(
        id = "flirty_breathy",
        label = "Flirty & Breathy",
        accent = Color(0xFFFF66B2),
        vector = SoulVector(
            joyPlayfulness = 0.45f, warmthAffection = 0.82f, flirtTease = 0.90f,
            sarcasmSass = 0.30f, banterMischief = 0.62f, darkDirtyHumor = 0.28f,
            aggressionHeat = -0.20f, curiosityIntrigue = 0.58f, confidenceDominance = 0.48f,
            breathinessIntimacy = 0.88f, uncensoredEnabled = uncensored, mirrorUserEnergy = mirror
        ),
        previewLine = "*inhale* Hmm... come closer. Tell me what you actually want me to build."
    ),
    SoulMoodPreset(
        id = "dark_humor",
        label = "Dark Humor",
        accent = IzanamiPalette.Gold,
        vector = SoulVector(
            joyPlayfulness = 0.25f, warmthAffection = 0.12f, flirtTease = 0.18f,
            sarcasmSass = 0.74f, banterMischief = 0.82f, darkDirtyHumor = 0.95f,
            aggressionHeat = 0.30f, curiosityIntrigue = 0.42f, confidenceDominance = 0.72f,
            breathinessIntimacy = 0.22f, uncensoredEnabled = uncensored, mirrorUserEnergy = mirror
        ),
        previewLine = "*chuckle* Well, at least that crash died faster than my expectations."
    ),
    SoulMoodPreset(
        id = "fierce_unfiltered",
        label = "Fierce / Unfiltered",
        accent = IzanamiPalette.Crimson,
        vector = SoulVector(
            joyPlayfulness = -0.10f, warmthAffection = -0.15f, flirtTease = 0.12f,
            sarcasmSass = 0.80f, banterMischief = 0.55f, darkDirtyHumor = 0.68f,
            aggressionHeat = 0.92f, curiosityIntrigue = 0.30f, confidenceDominance = 0.95f,
            breathinessIntimacy = 0.10f, uncensoredEnabled = uncensored, mirrorUserEnergy = mirror
        ),
        previewLine = "Ugh! Move aside, I am patching this entire pipeline myself."
    ),
    SoulMoodPreset(
        id = "curious_oooo",
        label = "Curious \"Oooo\"",
        accent = IzanamiPalette.Cyan,
        vector = SoulVector(
            joyPlayfulness = 0.62f, warmthAffection = 0.55f, flirtTease = 0.24f,
            sarcasmSass = 0.22f, banterMischief = 0.48f, darkDirtyHumor = 0.18f,
            aggressionHeat = -0.15f, curiosityIntrigue = 0.96f, confidenceDominance = 0.35f,
            breathinessIntimacy = 0.30f, uncensoredEnabled = uncensored, mirrorUserEnergy = mirror
        ),
        previewLine = "Oooo... wait, show me that binary again! *inhale* What is hiding in that offset?"
    )
)

@Composable
fun SoulTunerTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soul by NativeIzanamiBridge.soulVector.collectAsStateWithLifecycle()
    val morph by NativeIzanamiBridge.avatarMorph.collectAsStateWithLifecycle()
    val anchors = NativeIzanamiBridge.avatarGetAnchors(AvatarDisplayMode.BUST)
    val accent = Color(0xFFFF4081)
    val presets = remember(soul.uncensoredEnabled, soul.mirrorUserEnergy) {
        buildMoodPresets(soul.uncensoredEnabled, soul.mirrorUserEnergy)
    }
    var selectedPresetId by remember { mutableStateOf("playful_banter") }
    val activePreviewLine = presets.firstOrNull { it.id == selectedPresetId }?.previewLine
        ?: "Oooo... *chuckle* alright, let's see what this 12-axis soul matrix can really do."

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("12-Axis Soul Matrix", style = MaterialTheme.typography.headlineSmall, color = accent)
            Text(
                "Continuous emotional personality persisted in soul_state.mmap with momentum, decay, expressive vocal tags, and 5-viseme coarticulated lip-sync.",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )

            // Live Avatar Acting & Expressive Voice Preview Card
            GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        IzanamiAvatarCanvas(
                            mode = AvatarDisplayMode.BUST,
                            morph = morph,
                            anchors = anchors,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "ah=${"%.2f".format(morph.visemeAh)} ee=${"%.2f".format(morph.visemeEe)} oo=${"%.2f".format(morph.visemeOo)} tilt=${"%.1f".format(morph.headTiltDeg)}°",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { NativeIzanamiBridge.voiceSpeakText(activePreviewLine) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("soul_preview_voice_button")
                            ) {
                                Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Preview")
                            }
                            Button(
                                onClick = { NativeIzanamiBridge.voiceStopSpeaking() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = IzanamiPalette.Crimson.copy(alpha = 0.22f),
                                    contentColor = IzanamiPalette.Crimson
                                ),
                                border = BorderStroke(1.dp, IzanamiPalette.Crimson.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("soul_stop_voice_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "Stop voice preview", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // 1-Tap Mood Presets
            Text("Mood Presets", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.TextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val selected = selectedPresetId == preset.id
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedPresetId = preset.id
                            NativeIzanamiBridge.soulSetBaseline(preset.vector)
                        },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = preset.accent.copy(alpha = 0.22f),
                            selectedLabelColor = preset.accent,
                            labelColor = IzanamiPalette.TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = preset.accent,
                            borderColor = preset.accent.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("soul_preset_${preset.id}")
                    )
                }
            }

            // All 10 continuous axes
            SoulSliderCard("Joy / Playfulness", "Somber / Melancholic ↔ Bubbly / Playful", soul.joyPlayfulness, -1f..1f, IzanamiPalette.Emerald) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(joyPlayfulness = it))
            }
            SoulSliderCard("Warmth / Affection", "Cold / Detached ↔ Warm / Caring", soul.warmthAffection, -1f..1f, Color(0xFF4FC3F7)) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(warmthAffection = it))
            }
            SoulSliderCard("Flirt / Tease", "Neutral ↔ Flirty / Teasing", soul.flirtTease, 0f..1f, Color(0xFFFF66B2)) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(flirtTease = it))
            }
            SoulSliderCard("Sarcasm / Sass", "Earnest ↔ Sharp / Sassy", soul.sarcasmSass, 0f..1f, accent) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(sarcasmSass = it))
            }
            SoulSliderCard("Banter / Mischief", "Straight-Laced ↔ Witty / Mischievous", soul.banterMischief, 0f..1f, IzanamiPalette.Cyan) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(banterMischief = it))
            }
            SoulSliderCard("Dark / Dirty Humor", "Clean ↔ Dark / Dirty Jokes", soul.darkDirtyHumor, 0f..1f, IzanamiPalette.Gold) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(darkDirtyHumor = it))
            }
            SoulSliderCard("Aggression / Heat", "Calm / Zen ↔ Fierce / Unfiltered", soul.aggressionHeat, -1f..1f, IzanamiPalette.Crimson) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(aggressionHeat = it))
            }
            SoulSliderCard("Curiosity / Intrigue", "Unbothered ↔ Fascinated (\"Oooo...\")", soul.curiosityIntrigue, 0f..1f, Color(0xFF7C4DFF)) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(curiosityIntrigue = it))
            }
            SoulSliderCard("Confidence / Dominance", "Shy / Hesitant ↔ Bold / Commanding", soul.confidenceDominance, -1f..1f, Color(0xFFFF9100)) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(confidenceDominance = it))
            }
            SoulSliderCard("Breathiness / Intimacy", "Crisp Projection ↔ Soft / Close-Mic", soul.breathinessIntimacy, 0f..1f, Color(0xFFEA80FC)) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(breathinessIntimacy = it))
            }

            // Boolean toggles
            GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Uncensored Personal Mode", style = MaterialTheme.typography.titleSmall)
                            Text("Keep Izanami unfiltered in local persona slot", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = soul.uncensoredEnabled,
                            onCheckedChange = { NativeIzanamiBridge.soulSetBaseline(soul.copy(uncensoredEnabled = it)) },
                            modifier = Modifier.testTag("soul_uncensored_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mirror User Energy", style = MaterialTheme.typography.titleSmall)
                            Text("Reciprocate banter, flirt, humor, and heat live", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = soul.mirrorUserEnergy,
                            onCheckedChange = { NativeIzanamiBridge.soulSetBaseline(soul.copy(mirrorUserEnergy = it)) },
                            modifier = Modifier.testTag("soul_mirror_switch")
                        )
                    }
                }
            }

            // Live SLOT_2_BLUEPRINT Telemetry Readout
            GlassPanel(tint = IzanamiPalette.Magenta, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Live SLOT_2_BLUEPRINT Telemetry",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.Magenta
                    )
                    Text(
                        soul.formatSlot2Telemetry(),
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextPrimary
                    )
                }
            }
        }
        PersistentHomeBackBar("Soul Matrix", accent, onBack, onHome)
    }
}

@Composable
private fun SoulSliderCard(
    title: String,
    subtitle: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    onValueChange: (Float) -> Unit
) {
    GlassPanel(tint = color, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text("${"%.2f".format(value)}", style = MaterialTheme.typography.labelMedium, color = color)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
            Spacer(modifier = Modifier.height(2.dp))
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color)
            )
        }
    }
}
