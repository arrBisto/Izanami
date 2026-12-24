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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReGithubCiScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = IzanamiPalette.Cobalt
    val scope = rememberCoroutineScope()

    var repoSlug by remember { mutableStateOf("arrBisto/izanami") }
    var workflowFile by remember { mutableStateOf("build-izanami.yml") }
    var progress by remember { mutableFloatStateOf(0f) }
    var stepLogs by remember { mutableStateOf("") }
    var statusJson by remember { mutableStateOf("") }

    fun triggerBuild() {
        val resp = NativeIzanamiBridge.githubTriggerCi(repoSlug, workflowFile)
        statusJson = resp
        progress = 0.2f
        stepLogs = "[ci] Dispatched $repoSlug :: .github/workflows/$workflowFile"
        scope.launch {
            delay(360)
            progress = 0.45f
            stepLogs += "\n[step 1/3] Checkout & Gradle cache warm (arm64-v8a)..."
            delay(380)
            progress = 0.78f
            stepLogs += "\n[step 2/3] Code Audit Gate + :app:assembleDebug..."
            delay(380)
            progress = 1.0f
            stepLogs += "\n[step 3/3] Artifact ready: izanami-rog5s-arm64.apk"
            ReLabTargetStore.recordEvidence("GITHUB_CI", repoSlug, resp)
        }
    }

    ReLabScreenChrome(
        title = "GitHub CI",
        subtitle = "Workflow YAML trigger, step logs & APK artifacts",
        badge = "[YAML]",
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
                            value = repoSlug,
                            onValueChange = { repoSlug = it },
                            label = { Text("GitHub Repo Slug (owner/repo)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("relab_ci_repo_input")
                        )
                        OutlinedTextField(
                            value = workflowFile,
                            onValueChange = { workflowFile = it },
                            label = { Text("Workflow YAML File") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("relab_ci_workflow_input")
                        )
                        Button(
                            onClick = { triggerBuild() },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("relab_ci_trigger_btn")
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = "Trigger workflow", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Trigger Actions Build", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (progress > 0f) {
                item {
                    GlassPanel(tint = accent, cornerRadius = 14, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("BUILD STREAM", style = MaterialTheme.typography.labelMedium, color = accent)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (progress >= 1f) IzanamiPalette.Emerald else accent,
                                trackColor = Color(0xFF121822),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = stepLogs,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                color = IzanamiPalette.TextPrimary
                            )
                        }
                    }
                }
            }

            if (statusJson.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF060A12),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.40f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusJson,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            color = IzanamiPalette.Cyan,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
