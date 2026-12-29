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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily

@Composable
fun ReCodeAuditScreen(
    onOpenChat: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = IzanamiPalette.Crimson
    val targetPath by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()
    val lastReport by NativeIzanamiBridge.lastAuditReport.collectAsStateWithLifecycle()
    var langHint by remember { mutableStateOf("auto") }

    ReLabScreenChrome(
        title = "Code Audit",
        subtitle = "clang-tidy • cppcheck • Semgrep • detekt • AgentShield",
        badge = "[GATE]",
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
                        Text("LANGUAGE PROFILE", style = MaterialTheme.typography.labelMedium, color = accent)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("auto", "cpp", "kotlin", "python").forEach { lang ->
                                FilterChip(
                                    selected = langHint == lang,
                                    onClick = { langHint = lang },
                                    label = { Text(lang.uppercase(), fontSize = 11.sp) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val path = targetPath.ifBlank { NativeIzanamiBridge.getWorkspacePath() }
                                    val report = NativeIzanamiBridge.auditRun(path, langHint)
                                    ReLabTargetStore.recordEvidence(
                                        "CODE_AUDIT",
                                        path.substringAfterLast('/'),
                                        "{\"critical\":${report.criticalCount},\"total\":${report.totalCount},\"lang\":\"$langHint\"}"
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_audit_run_btn")
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = "Run audit", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Run Audit", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val rep = lastReport
                                    val prompt = if (rep != null && rep.diagnostics.isNotEmpty()) {
                                        "Auto-fix these ${rep.totalCount} audit findings (${rep.criticalCount} critical) in ${rep.target}:\n" +
                                            rep.diagnostics.take(5).joinToString("\n") { "- [${it.tool}] ${it.file}:${it.line} ${it.ruleId}: ${it.message}" }
                                    } else {
                                        "Review and harden ${targetPath.ifBlank { "workspace" }} against C++20 -fno-exceptions -fno-rtti and AgentShield rules."
                                    }
                                    NativeIzanamiBridge.submitUserPrompt(prompt, agentUiMode = false)
                                    onOpenChat()
                                },
                                modifier = Modifier.height(48.dp).testTag("relab_audit_autofix_btn")
                            ) {
                                Icon(Icons.Filled.AutoFixHigh, contentDescription = "Auto-fix", tint = IzanamiPalette.Emerald, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Auto-Fix", color = IzanamiPalette.Emerald)
                            }
                        }
                    }
                }
            }

            lastReport?.let { rep ->
                item {
                    val statusColor = if (rep.criticalCount == 0) IzanamiPalette.Emerald else accent
                    GlassPanel(tint = statusColor, cornerRadius = 14, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (rep.criticalCount == 0) "GATE PASS (0 CRITICAL)" else "GATE BLOCKED (${rep.criticalCount} CRITICAL)",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = statusColor
                                )
                                Text(
                                    text = "${rep.totalCount} diagnostics • reporter=reviewdog",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IzanamiPalette.TextSecondary
                                )
                            }
                        }
                    }
                }

                items(rep.diagnostics, key = { "${it.file}_${it.line}_${it.ruleId}" }) { diag ->
                    val sevColor = if (diag.severity == "ERROR") accent else IzanamiPalette.Gold
                    Surface(
                        onClick = { NativeIzanamiBridge.vscodeOpenFile(diag.file, diag.line) },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0C0F14),
                        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth().testTag("audit_diag_${diag.line}_${diag.ruleId}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("[${diag.tool}] ${diag.ruleId}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = sevColor)
                                Text("${diag.file}:${diag.line}", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = IzanamiPalette.TextSecondary)
                            }
                            Text(diag.message, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                            Text("Tap to open in VSCodroid IDE", fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, color = IzanamiPalette.Cyan)
                        }
                    }
                }
            }
        }
    }
}
