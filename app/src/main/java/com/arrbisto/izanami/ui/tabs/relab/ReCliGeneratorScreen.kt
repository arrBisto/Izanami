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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
fun ReCliGeneratorScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = IzanamiPalette.Lime
    val targetPath by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()

    var sourceInput by remember { mutableStateOf("") }
    var outputCliName by remember { mutableStateOf("target_cli") }
    var testArgsJson by remember { mutableStateOf("{\"--help\":true}") }
    var outputLog by remember { mutableStateOf("") }

    LaunchedEffect(targetPath) {
        if (sourceInput.isBlank() && targetPath.isNotBlank()) {
            sourceInput = targetPath
            outputCliName = targetPath.substringAfterLast('/').substringBefore('.')
                .lowercase().replace(Regex("[^a-z0-9_]+"), "_").take(18).ifBlank { "target_cli" }
        }
    }

    ReLabScreenChrome(
        title = "Turn Into CLI",
        subtitle = "HKUDS/CLI-Anything 7-phase harness builder",
        badge = "[CLI]",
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
                            value = sourceInput,
                            onValueChange = { sourceInput = it },
                            label = { Text("Repo URL, Binary, or API Target") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("relab_cli_source_input")
                        )
                        OutlinedTextField(
                            value = outputCliName,
                            onValueChange = { outputCliName = it },
                            label = { Text("Generated CLI Name (cli-anything-*)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("relab_cli_name_input")
                        )
                        OutlinedTextField(
                            value = testArgsJson,
                            onValueChange = { testArgsJson = it },
                            label = { Text("Smoke Test --json Args") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val log = NativeIzanamiBridge.cliAnythingGenerateHarness(sourceInput, outputCliName)
                                    outputLog = log
                                    ReLabTargetStore.recordEvidence("CLI_HARNESS", outputCliName, "{\"source\":\"$sourceInput\",\"bin\":\"cli-anything-$outputCliName\"}")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_cli_generate_btn")
                            ) {
                                Icon(Icons.Filled.Build, contentDescription = "Build CLI harness", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Build Harness", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    outputLog = NativeIzanamiBridge.cliAnythingRunJson("cli-anything-$outputCliName", testArgsJson)
                                },
                                modifier = Modifier.height(48.dp).testTag("relab_cli_run_btn")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Test run CLI", tint = accent, modifier = Modifier.size(16.dp))
                                Text("Run JSON", color = accent)
                            }
                        }
                    }
                }
            }

            if (outputLog.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF060A05),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = outputLog,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = accent,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
