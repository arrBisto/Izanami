package com.arrbisto.izanami.ui.tabs.relab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReCraftRebuildScreen(
    onOpenVscodroid: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFFFFB300)
    val scope = rememberCoroutineScope()
    val targetPath by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()

    var specPrompt by remember { mutableStateOf("Clean-room rebuild preserving architecture and deterministic tests") }
    var deepMode by remember { mutableStateOf(false) }
    var stageIndex by remember { mutableIntStateOf(0) } // 0=Idle, 1=Study, 2=Build, 3=Check, 4=Ready
    var activeJobId by remember { mutableStateOf("") }
    var logText by remember { mutableStateOf("") }

    val stages = listOf("Study", "Build", "Check", "Ready")

    fun startPipeline() {
        val job = NativeIzanamiBridge.craftStartRebuild(targetPath, specPrompt, deepMode)
        activeJobId = job
        stageIndex = 1
        logText = "[$job] Stage 1/4 Study — mapping target into SLOT_3_SWAP_FRAME..."
        scope.launch {
            delay(380)
            stageIndex = 2
            logText += "\n[$job] Stage 2/4 Build — scaffolding ${if (deepMode) "Deep Mode" else "Clean-Room"} project..."
            delay(380)
            stageIndex = 3
            val report = NativeIzanamiBridge.auditRun(NativeIzanamiBridge.getWorkspacePath() + "/projects", "auto")
            logText += "\n[$job] Stage 3/4 Check — audit critical=${report.criticalCount} total=${report.totalCount}"
            delay(320)
            stageIndex = 4
            logText += "\n[$job] Stage 4/4 Ready — open in VSCodroid to inspect & compile."
            ReLabTargetStore.recordEvidence("CRAFT_REBUILD", job, "{\"job\":\"$job\",\"deep\":$deepMode,\"critical\":${report.criticalCount}}")
        }
    }

    ReLabScreenChrome(
        title = "Craft Rebuild",
        subtitle = "Study → Build → Check → Ready pipeline",
        badge = "[BUILD]",
        accent = accent,
        onBack = onBack,
        onHome = onHome,
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = specPrompt,
                            onValueChange = { specPrompt = it },
                            label = { Text("Rebuild Specification") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("relab_craft_spec_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (deepMode) "Deep Mode" else "Clean-Room Mode", style = MaterialTheme.typography.titleSmall, color = accent)
                                Text(
                                    text = if (deepMode) "Includes full structural trace & verification notes" else "Independent specification-driven implementation",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IzanamiPalette.TextSecondary
                                )
                            }
                            Switch(checked = deepMode, onCheckedChange = { deepMode = it })
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { startPipeline() },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_craft_start_btn")
                            ) {
                                Text("Run Pipeline", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenVscodroid,
                                modifier = Modifier.height(48.dp).testTag("relab_craft_ide_btn")
                            ) {
                                Text("VSCodroid", color = accent)
                            }
                        }
                    }
                }
            }

            item {
                GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("PIPELINE STAGE", style = MaterialTheme.typography.labelMedium, color = accent)
                            if (activeJobId.isNotBlank()) {
                                Text(activeJobId, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = IzanamiPalette.TextSecondary)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (stageIndex / 4f).coerceIn(0f, 1f) },
                            color = accent,
                            trackColor = Color(0xFF171B22),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            stages.forEachIndexed { idx, label ->
                                val done = stageIndex > idx
                                val current = stageIndex == idx + 1
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        done -> accent.copy(alpha = 0.22f)
                                        current -> accent.copy(alpha = 0.12f)
                                        else -> Color(0xFF0C1016)
                                    },
                                    border = BorderStroke(1.dp, if (done || current) accent else IzanamiPalette.BorderSpec)
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (done || current) accent else IzanamiPalette.TextSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        if (logText.isNotBlank()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = logText,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                color = IzanamiPalette.TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
