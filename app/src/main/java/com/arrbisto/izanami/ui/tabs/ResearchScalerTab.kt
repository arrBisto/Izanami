package com.arrbisto.izanami.ui.tabs

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun ResearchScalerTab(
    onOpenBrowser: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = IzanamiPalette.Emerald
    val missions by NativeIzanamiBridge.researchMissions.collectAsStateWithLifecycle()
    val catalog by NativeIzanamiBridge.cliAnythingCatalog.collectAsStateWithLifecycle()
    val lastAudit by NativeIzanamiBridge.lastAuditReport.collectAsStateWithLifecycle()

    var topicInput by remember { mutableStateOf("") }
    var maxPagesSlider by remember { mutableFloatStateOf(4f) }
    var autoSynthesizeCli by remember { mutableStateOf(true) }

    var cliSearchQuery by remember { mutableStateOf("") }
    var harnessRepoInput by remember { mutableStateOf("") }
    var harnessNameInput by remember { mutableStateOf("") }
    var cliLogOutput by remember { mutableStateOf("") }

    val filteredTools = remember(catalog, cliSearchQuery) {
        NativeIzanamiBridge.cliAnythingSearch(cliSearchQuery)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "RESEARCH LAB // DEEP SCALER",
                        style = MaterialTheme.typography.headlineSmall,
                        color = accent
                    )
                    Text(
                        text = "A55 autonomous Search → Read → Verify → Distill → Self-Upgrade + HKUDS/CLI-Anything Hub",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
            }

            // Autonomous Research Mission Launcher
            item {
                GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("AUTONOMOUS MISSION", style = MaterialTheme.typography.titleMedium, color = accent)
                            OutlinedButton(
                                onClick = onOpenBrowser,
                                modifier = Modifier.height(40.dp).testTag("research_open_browser_btn")
                            ) {
                                Text("Open Browser", fontSize = 11.sp, color = Color(0xFF00B0FF))
                            }
                        }

                        OutlinedTextField(
                            value = topicInput,
                            onValueChange = { topicInput = it },
                            label = { Text("Topic, repo, or engineering goal") },
                            placeholder = { Text("e.g. Vulkan compute shaders on Adreno 660") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent,
                                unfocusedBorderColor = IzanamiPalette.BorderSpec
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("research_topic_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Crawl Depth: ${maxPagesSlider.toInt()} pages",
                                style = MaterialTheme.typography.labelMedium,
                                color = IzanamiPalette.TextPrimary
                            )
                            Text(
                                text = "A55 Cluster",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = accent
                            )
                        }
                        Slider(
                            value = maxPagesSlider,
                            onValueChange = { maxPagesSlider = it },
                            valueRange = 1f..12f,
                            steps = 10,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Auto-Generate CLI / Skill from Findings",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = autoSynthesizeCli,
                                onCheckedChange = { autoSynthesizeCli = it },
                                modifier = Modifier.testTag("research_auto_cli_switch")
                            )
                        }

                        Button(
                            onClick = {
                                if (topicInput.isBlank()) {
                                    Toast.makeText(context, "Enter a research goal first", Toast.LENGTH_SHORT).show()
                                } else {
                                    NativeIzanamiBridge.researchStartMission(
                                        topic = topicInput,
                                        maxPages = maxPagesSlider.toInt(),
                                        synthesizeTool = autoSynthesizeCli
                                    )
                                    topicInput = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("research_launch_btn")
                        ) {
                            Icon(Icons.Filled.RocketLaunch, contentDescription = "Launch research mission", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Launch Autonomous Mission", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Active & Recent Missions
            if (missions.isNotEmpty()) {
                item {
                    Text(
                        text = "LIVE & COMPLETED MISSIONS",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.TextSecondary
                    )
                }
                items(missions, key = { it.missionId }) { m ->
                    GlassPanel(
                        tint = if (m.active) accent else IzanamiPalette.Cyan,
                        cornerRadius = 16,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = m.topic,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "[${m.phase}]",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = if (m.completed) accent else IzanamiPalette.Gold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (m.pagesVisited.toFloat() / m.maxPages.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                color = accent,
                                trackColor = Color(0xFF141B22),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pages ${m.pagesVisited}/${m.maxPages} • RAG chunks=${m.ragChunksAdded}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IzanamiPalette.TextSecondary
                                )
                                if (m.active) {
                                    OutlinedButton(
                                        onClick = { NativeIzanamiBridge.researchStopMission(m.missionId) },
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = IzanamiPalette.Crimson, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Stop", fontSize = 10.sp, color = IzanamiPalette.Crimson)
                                    }
                                }
                            }
                            if (m.visitedUrls.isNotEmpty()) {
                                Text(
                                    text = m.visitedUrls.last(),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = Color(0xFF00B0FF),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Built-In CLI-Anything Hub Explorer
            item {
                GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("CLI-ANYTHING HUB (PROOT SANDBOX)", style = MaterialTheme.typography.titleMedium, color = IzanamiPalette.Cyan)
                        OutlinedTextField(
                            value = cliSearchQuery,
                            onValueChange = { cliSearchQuery = it },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search CLI Hub", tint = IzanamiPalette.Cyan) },
                            placeholder = { Text("Search blender, godot, ffmpeg, gimp...") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = IzanamiPalette.Cyan,
                                unfocusedBorderColor = IzanamiPalette.BorderSpec
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("clihub_search_input")
                        )

                        filteredTools.forEach { tool ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0C1219),
                                border = BorderStroke(1.dp, if (tool.installed) accent.copy(alpha = 0.55f) else IzanamiPalette.BorderSpec),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tool.binary, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = IzanamiPalette.TextPrimary)
                                        Text(tool.description, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (tool.installed) {
                                        OutlinedButton(
                                            onClick = {
                                                cliLogOutput = NativeIzanamiBridge.cliAnythingRunJson(tool.binary, "{\"status\":true}")
                                            },
                                            modifier = Modifier.height(40.dp)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = "Run JSON", tint = accent, modifier = Modifier.size(16.dp))
                                            Text("Run", fontSize = 11.sp, color = accent)
                                        }
                                    } else {
                                        Button(
                                            onClick = { cliLogOutput = NativeIzanamiBridge.cliAnythingInstall(tool.name) },
                                            colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                                            modifier = Modifier.height(40.dp)
                                        ) {
                                            Text("Install", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text("7-PHASE HARNESS GENERATOR", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold)
                        OutlinedTextField(
                            value = harnessRepoInput,
                            onValueChange = { harnessRepoInput = it },
                            placeholder = { Text("GitHub repo URL or API endpoint") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("clihub_repo_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = harnessNameInput,
                                onValueChange = { harnessNameInput = it },
                                placeholder = { Text("cli name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("clihub_name_input")
                            )
                            Button(
                                onClick = {
                                    cliLogOutput = NativeIzanamiBridge.cliAnythingGenerateHarness(harnessRepoInput, harnessNameInput)
                                    harnessRepoInput = ""
                                    harnessNameInput = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Gold, contentColor = Color.Black),
                                modifier = Modifier.height(52.dp).testTag("clihub_generate_btn")
                            ) {
                                Icon(Icons.Filled.Build, contentDescription = "Generate CLI harness", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Generate", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (cliLogOutput.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF05080D),
                                border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = cliLogOutput,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.5.sp,
                                    color = accent,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Deterministic Code Audit Gate Card
            item {
                GlassPanel(tint = IzanamiPalette.Violet, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Security, contentDescription = "Code auditor", tint = IzanamiPalette.Violet)
                                Text("CODE AUDIT GATE", style = MaterialTheme.typography.titleMedium, color = IzanamiPalette.Violet)
                            }
                            Button(
                                onClick = {
                                    val report = NativeIzanamiBridge.auditRun(NativeIzanamiBridge.getWorkspacePath() + "/plugins", "cpp")
                                    Toast.makeText(context, "Audit done: ${report.criticalCount} critical", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Violet, contentColor = Color.White),
                                modifier = Modifier.height(40.dp).testTag("research_run_audit_btn")
                            ) {
                                Text("Run Audit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            text = "Unified clang-tidy, cppcheck, Semgrep, detekt & ECC AgentShield (reviewdog JSON).",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary
                        )
                        lastAudit?.let { rep ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Audit status",
                                    tint = if (rep.criticalCount == 0) accent else IzanamiPalette.Crimson,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Critical: ${rep.criticalCount} • Total: ${rep.totalCount} • ${rep.target.substringAfterLast('/')}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = if (rep.criticalCount == 0) accent else IzanamiPalette.Crimson
                                )
                            }
                        }
                    }
                }
            }
        }

        PersistentHomeBackBar(
            currentTitle = "Research",
            accent = accent,
            onBack = onBack,
            onHome = onHome
        )
    }
}
