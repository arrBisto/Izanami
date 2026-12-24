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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun SoulTunerTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soul by NativeIzanamiBridge.soulVector.collectAsStateWithLifecycle()
    val accent = Color(0xFFFF4081)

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
            Text("Soul Matrix Tuner", style = MaterialTheme.typography.headlineSmall, color = accent)
            Text(
                "SLOT_1_KERNEL stays immutable. Compact telemetry is injected safely into SLOT_2_BLUEPRINT.",
                style = MaterialTheme.typography.bodySmall
            )

            SoulSliderCard("Valence", "Melancholic ↔ Playful", soul.valence, IzanamiPalette.Emerald) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(valence = it))
            }
            SoulSliderCard("Edge", "Warm/Flirty ↔ Sarcastic/Sassy", soul.edge, accent) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(edge = it))
            }
            SoulSliderCard("Humor", "Dry Wit ↔ Dark/Dirty Banter", soul.humor, IzanamiPalette.Gold) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(humor = it))
            }
            SoulSliderCard("Intensity", "Calm/Analytical ↔ Aggressive", soul.intensity, IzanamiPalette.Crimson) {
                NativeIzanamiBridge.soulSetBaseline(soul.copy(intensity = it))
            }

            GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Uncensored Personal Mode", style = MaterialTheme.typography.titleSmall)
                            Text("Keep Izanami unfiltered in local persona slot", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = soul.uncensoredEnabled,
                            onCheckedChange = { NativeIzanamiBridge.soulSetBaseline(soul.copy(uncensoredEnabled = it)) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mirror User Energy", style = MaterialTheme.typography.titleSmall)
                            Text("Reciprocate cadence, teasing, and intensity live", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = soul.mirrorUserEnergy,
                            onCheckedChange = { NativeIzanamiBridge.soulSetBaseline(soul.copy(mirrorUserEnergy = it)) }
                        )
                    }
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
    color: Color,
    onValueChange: (Float) -> Unit
) {
    GlassPanel(tint = color, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text("${"%.2f".format(value)}", style = MaterialTheme.typography.labelMedium, color = color)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(4.dp))
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color)
            )
        }
    }
}
