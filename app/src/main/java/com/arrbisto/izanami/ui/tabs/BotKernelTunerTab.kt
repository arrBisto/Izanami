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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlin.math.roundToInt

@Composable
fun BotKernelTunerTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val saved by NativeIzanamiBridge.slotBudgets.collectAsStateWithLifecycle()
    var slot1 by remember(saved) { mutableFloatStateOf(saved.slot1Kernel.toFloat()) }
    var slot2 by remember(saved) { mutableFloatStateOf(saved.slot2Blueprint.toFloat()) }
    var slot3 by remember(saved) { mutableFloatStateOf(saved.slot3Swap.toFloat()) }
    var slot4 by remember(saved) { mutableFloatStateOf(saved.slot4Tail.toFloat()) }
    var directive by remember(saved) { mutableStateOf(saved.kernelDirective) }
    var statusText by remember { mutableStateOf("") }

    val totalBudget = (slot1 + slot2 + slot3 + slot4).roundToInt()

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
            Text(
                text = "Kernel & Prompt Tuner",
                style = MaterialTheme.typography.headlineSmall,
                color = IzanamiPalette.Gold,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "SlotComposer KV-prefix budget allocation across Slots 1–4",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )

            GlassPanel(tint = IzanamiPalette.Gold, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TOTAL CONTEXT WINDOW", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold, fontFamily = JetBrainsMonoFamily)
                        Text("$totalBudget tok", style = MaterialTheme.typography.titleMedium, color = Color.White, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { (totalBudget / 8192f).coerceIn(0f, 1f) },
                        color = if (totalBudget > 8192) IzanamiPalette.Crimson else IzanamiPalette.Emerald,
                        trackColor = Color(0xFF1A222E),
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Text(
                        text = "KV prefix lock protects SLOT_1_KERNEL from mid-session mutation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
            }

            SlotSliderCard("SLOT_1_KERNEL", "Immutable system identity & guardrails", slot1, 128f..2048f, IzanamiPalette.Emerald) { slot1 = it }
            SlotSliderCard("SLOT_2_BLUEPRINT", "Live page state & soul telemetry", slot2, 128f..2048f, IzanamiPalette.Cyan) { slot2 = it }
            SlotSliderCard("SLOT_3_SWAP_FRAME", "Ephemeral RAG, nodes & scratchpad", slot3, 128f..4096f, IzanamiPalette.Gold) { slot3 = it }
            SlotSliderCard("SLOT_4_ROLLING_TAIL", "Active conversation history", slot4, 256f..8192f, IzanamiPalette.Violet) { slot4 = it }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0C1018),
                border = BorderStroke(1.dp, IzanamiPalette.Gold.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BASELINE KERNEL DIRECTIVE", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold, fontFamily = JetBrainsMonoFamily)
                    OutlinedTextField(
                        value = directive,
                        onValueChange = { directive = it },
                        modifier = Modifier.fillMaxWidth().testTag("kernel_directive_input"),
                        minLines = 3,
                        maxLines = 6
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        NativeIzanamiBridge.setSlotBudgets(
                            NativeIzanamiBridge.SlotBudgetConfig(
                                slot1Kernel = slot1.roundToInt(),
                                slot2Blueprint = slot2.roundToInt(),
                                slot3Swap = slot3.roundToInt(),
                                slot4Tail = slot4.roundToInt(),
                                kernelDirective = directive
                            )
                        )
                        statusText = "Saved SlotComposer budgets ($totalBudget tokens total)."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Gold, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("kernel_save_button")
                ) {
                    Text("Apply Budgets", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        slot1 = 512f; slot2 = 768f; slot3 = 1024f; slot4 = 1792f
                        directive = "You are Izanami: sharp, honest, technically exact, zero fluff."
                        statusText = "Reset to recommended 4096-token split."
                    },
                    modifier = Modifier.height(48.dp).testTag("kernel_reset_button")
                ) {
                    Text("Defaults")
                }
            }

            if (statusText.isNotBlank()) {
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.Emerald, fontFamily = JetBrainsMonoFamily)
            }
            Spacer(Modifier.height(12.dp))
        }

        PersistentHomeBackBar("Kernel Tuner", IzanamiPalette.Gold, onBack, onHome)
    }
}

@Composable
private fun SlotSliderCard(
    title: String,
    subtitle: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0C1018),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelMedium, color = accent, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                }
                Text("${value.roundToInt()} tok", style = MaterialTheme.typography.titleSmall, color = Color.White, fontFamily = JetBrainsMonoFamily)
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
        }
    }
}
