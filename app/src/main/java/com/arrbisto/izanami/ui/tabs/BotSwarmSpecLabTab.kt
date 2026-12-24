package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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

private val BASE_MODELS = listOf(
    "Qwen2.5-Coder-7B-Instruct-Q4_K_M.gguf",
    "Qwen2.5-Coder-14B-Instruct-Q4_K_M.gguf",
    "Qwen3.5-VL-7B-Q4_K_M.gguf"
)

private val DRAFT_MODELS = listOf(
    "qwen2.5-0.5b-Q8_0.gguf",
    "qwen2.5-coder-0.5b-Q8_0.gguf",
    "None"
)

@Composable
fun BotSwarmSpecLabTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cfg by NativeIzanamiBridge.speculativeConfig.collectAsStateWithLifecycle()
    var baseModel by remember(cfg.baseModel) { mutableStateOf(cfg.baseModel) }
    var draftModel by remember(cfg.draftModel) { mutableStateOf(cfg.draftModel) }
    var nDraft by remember(cfg.nDraftTokens) { mutableFloatStateOf(cfg.nDraftTokens.toFloat()) }
    var status by remember { mutableStateOf("Pair a lightweight 0.5B draft predictor to accelerate decode.") }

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
                text = "Swarm & Speculative Lab",
                style = MaterialTheme.typography.headlineSmall,
                color = IzanamiPalette.Emerald,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Speculative draft pairing & tok/s acceptance telemetry",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )

            // Live telemetry cards
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox("ACCEPT RATE", "${"%.1f".format(cfg.acceptanceRatePct)}%", IzanamiPalette.Emerald, Modifier.weight(1f))
                MetricBox("SPEEDUP", "${"%.2f".format(cfg.speedupFactor)}x", IzanamiPalette.Cyan, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox("BASELINE", "${"%.1f".format(cfg.baselineTokPerSec)} tok/s", IzanamiPalette.TextSecondary, Modifier.weight(1f))
                MetricBox("SPECULATIVE", "${"%.1f".format(cfg.speculativeTokPerSec)} tok/s", IzanamiPalette.Gold, Modifier.weight(1f))
            }

            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("TARGET BASE MODEL", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald, fontFamily = JetBrainsMonoFamily)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BASE_MODELS.forEach { m ->
                            FilterChip(
                                selected = baseModel == m,
                                onClick = { baseModel = m },
                                label = { Text(m.substringBefore("-Instruct").substringBefore(".gguf")) }
                            )
                        }
                    }

                    Text("SPECULATIVE DRAFT PREDICTOR", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan, fontFamily = JetBrainsMonoFamily)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DRAFT_MODELS.forEach { d ->
                            FilterChip(
                                selected = draftModel == d,
                                onClick = { draftModel = d },
                                label = { Text(d.substringBefore(".gguf")) }
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("LOOKAHEAD DRAFT TOKENS (N)", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold, fontFamily = JetBrainsMonoFamily)
                        Text("${nDraft.roundToInt()} tok", style = MaterialTheme.typography.titleSmall, color = Color.White, fontFamily = JetBrainsMonoFamily)
                    }
                    Slider(
                        value = nDraft,
                        onValueChange = { nDraft = it },
                        valueRange = 1f..12f,
                        steps = 10,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Gold, activeTrackColor = IzanamiPalette.Gold)
                    )
                }
            }

            Button(
                onClick = {
                    NativeIzanamiBridge.setDraftModel(baseModel, draftModel, nDraft.roundToInt())
                    val res = NativeIzanamiBridge.runSpeculativeBenchmark()
                    status = "Paired $draftModel (N=${res.nDraftTokens}) → ${"%.1f".format(res.speculativeTokPerSec)} tok/s (${"%.2f".format(res.speedupFactor)}x)."
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("spec_lab_benchmark_button")
            ) {
                Text("Pair Draft & Run Benchmark", fontWeight = FontWeight.Bold)
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0C1018),
                border = BorderStroke(1.dp, IzanamiPalette.Emerald.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    fontFamily = JetBrainsMonoFamily,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        PersistentHomeBackBar("Swarm & Spec Lab", IzanamiPalette.Emerald, onBack, onHome)
    }
}

@Composable
private fun MetricBox(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0C1018),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.TextSecondary, fontFamily = JetBrainsMonoFamily)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}
