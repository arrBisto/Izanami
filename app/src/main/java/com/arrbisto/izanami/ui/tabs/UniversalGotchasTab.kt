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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.MemoryEntryItem
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

private data class GotchaPreset(
    val label: String,
    val signature: String,
    val rule: String
)

private val UNIVERSAL_PRESETS = listOf(
    GotchaPreset(
        label = "rm -rf",
        signature = "rm -rf /",
        rule = "Block destructive recursive deletes on root or critical directories without explicit snapshot."
    ),
    GotchaPreset(
        label = "force push",
        signature = "git push --force",
        rule = "Require --force-with-lease or a branch backup before overwriting remote history."
    ),
    GotchaPreset(
        label = "plaintext key",
        signature = "api_key=",
        rule = "Never embed plaintext API keys in prompts or source files; route credentials via {{VAULT:name}}."
    ),
    GotchaPreset(
        label = "chmod 777",
        signature = "chmod 777",
        rule = "Avoid world-writable permissions; grant least-privilege execute/read modes only."
    ),
    GotchaPreset(
        label = "slot1 kernel",
        signature = "SLOT_1_KERNEL",
        rule = "Never mutate SLOT_1_KERNEL mid-session; inject dynamic context into SLOT_2_BLUEPRINT."
    )
)

@Composable
fun UniversalGotchasTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFFFF9100)
    val version by NativeIzanamiBridge.gotchasVersion.collectAsStateWithLifecycle()
    val gotchas = remember(version) { NativeIzanamiBridge.gotchaList() }
    val activeCount = remember(gotchas) { gotchas.count { it.promoted } }

    var probeInput by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<Pair<Boolean, MemoryEntryItem?>?>(null) }

    var sigInput by remember { mutableStateOf("") }
    var ruleInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = "Universal Gotchas Shield",
                        tint = accent,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Universal Gotchas",
                            style = MaterialTheme.typography.headlineSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$activeCount active of ${gotchas.size} guard rules",
                            style = MaterialTheme.typography.labelMedium,
                            color = IzanamiPalette.TextSecondary,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                }
            }

            // Live preflight tester
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0C1018),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "PREFLIGHT CHECK",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontFamily = JetBrainsMonoFamily
                        )
                        OutlinedTextField(
                            value = probeInput,
                            onValueChange = {
                                probeInput = it
                                testResult = null
                            },
                            label = { Text("Command or prompt to test") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gotcha_probe_input"),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                if (probeInput.isNotBlank()) {
                                    val hit = NativeIzanamiBridge.gotchaTestPreflight(probeInput)
                                    testResult = Pair(hit != null, hit)
                                }
                            },
                            enabled = probeInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gotcha_test_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Test Preflight Guard", fontWeight = FontWeight.Bold)
                        }

                        testResult?.let { (blocked, hit) ->
                            val statusColor = if (blocked) Color(0xFFFF3B47) else Color(0xFF00E676)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = statusColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gotcha_test_result")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (blocked) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                                        contentDescription = if (blocked) "Blocked" else "Allowed",
                                        tint = statusColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = if (blocked) "[BLOCKED BY GOTCHA]" else "[ALLOWED]",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFamily
                                        )
                                        Text(
                                            text = hit?.let { "${it.triggerSignature}: ${it.lessonPayload}" }
                                                ?: "No active universal gotcha matched this input.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // One-tap universal guard presets
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "QUICK GUARD PRESETS",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.TextSecondary,
                        fontFamily = JetBrainsMonoFamily
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UNIVERSAL_PRESETS.forEach { preset ->
                            val alreadyAdded = gotchas.any {
                                it.triggerSignature.equals(preset.signature, ignoreCase = true)
                            }
                            FilterChip(
                                selected = alreadyAdded,
                                onClick = {
                                    if (!alreadyAdded) {
                                        NativeIzanamiBridge.gotchaAddManual(preset.signature, preset.rule)
                                    }
                                },
                                label = { Text(if (alreadyAdded) "${preset.label} ✓" else "+ ${preset.label}") },
                                modifier = Modifier.testTag("gotcha_preset_${preset.label.replace(" ", "_")}")
                            )
                        }
                    }
                }
            }

            // Add new Universal Gotcha form
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0C1018),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ADD UNIVERSAL GOTCHA",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontFamily = JetBrainsMonoFamily
                        )
                        OutlinedTextField(
                            value = sigInput,
                            onValueChange = { sigInput = it },
                            label = { Text("Trigger Signature") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gotcha_signature_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = ruleInput,
                            onValueChange = { ruleInput = it },
                            label = { Text("Avoidance Rule") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gotcha_rule_input"),
                            maxLines = 3
                        )
                        OutlinedButton(
                            onClick = {
                                if (sigInput.isNotBlank() && ruleInput.isNotBlank()) {
                                    NativeIzanamiBridge.gotchaAddManual(sigInput, ruleInput)
                                    sigInput = ""
                                    ruleInput = ""
                                }
                            },
                            enabled = sigInput.isNotBlank() && ruleInput.isNotBlank(),
                            border = BorderStroke(1.dp, accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("universal_gotcha_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Save Gotcha Rule", color = accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Text(
                    text = "ACTIVE RULES (${gotchas.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = IzanamiPalette.TextSecondary,
                    fontFamily = JetBrainsMonoFamily
                )
            }

            if (gotchas.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0A0E14),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = IzanamiPalette.TextSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "No universal gotchas configured yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Tap a quick preset above or save a custom rule.",
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(gotchas, key = { it.entryId }) { g ->
                    val enabled = g.promoted
                    val cardAccent = if (enabled) accent else IzanamiPalette.TextSecondary
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0C1018),
                        border = BorderStroke(1.dp, cardAccent.copy(alpha = if (enabled) 0.4f else 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gotcha_card_${g.entryId}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = g.triggerSignature,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (enabled) accent else IzanamiPalette.TextSecondary,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = g.lessonPayload,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (enabled) Color.White else IzanamiPalette.TextSecondary
                                )
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { NativeIzanamiBridge.gotchaToggleEnabled(g.entryId) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = accent
                                ),
                                modifier = Modifier.testTag("gotcha_toggle_${g.entryId}")
                            )
                            IconButton(
                                onClick = { NativeIzanamiBridge.gotchaDelete(g.entryId) },
                                modifier = Modifier.testTag("gotcha_delete_${g.entryId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete gotcha ${g.triggerSignature}",
                                    tint = Color(0xFFFF5252),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        PersistentHomeBackBar(
            currentTitle = "Gotchas",
            accent = accent,
            onBack = onBack,
            onHome = onHome
        )
    }
}
