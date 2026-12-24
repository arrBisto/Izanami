package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun ProjectsReposTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var targetPath by remember { mutableStateOf("/shared/workspace/projects/demo-app") }
    var specPrompt by remember { mutableStateOf("Study -> Build -> Check -> Ready clean-room rebuild") }
    var repoSlug by remember { mutableStateOf("arrBisto/izanami") }
    var output by remember { mutableStateOf("") }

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Projects, Craft & CI", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Slate)
            OutlinedTextField(
                value = targetPath,
                onValueChange = { targetPath = it },
                label = { Text("Target Path / URI") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = specPrompt,
                onValueChange = { specPrompt = it },
                label = { Text("Craft Anything Spec") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { output = NativeIzanamiBridge.reaInspectTarget(targetPath, "static") },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("REA Inspect")
                }
                Button(
                    onClick = {
                        val job = NativeIzanamiBridge.craftStartRebuild(targetPath, specPrompt, false)
                        output = "Queued Craft Anything job: $job (isolated proot sandbox)"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Slate, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("projects_craft_button")
                ) {
                    Text("Craft Rebuild")
                }
            }

            OutlinedTextField(
                value = repoSlug,
                onValueChange = { repoSlug = it },
                label = { Text("GitHub Repo Slug") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = { output = NativeIzanamiBridge.githubTriggerCi(repoSlug, "build-izanami.yml") },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("projects_ci_button")
            ) {
                Text("Trigger GitHub Actions YAML Build")
            }

            if (output.isNotBlank()) {
                GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                    Text(output, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary, modifier = Modifier.padding(14.dp))
                }
            }
        }
        PersistentHomeBackBar("Projects & CI", IzanamiPalette.Slate, onBack, onHome)
    }
}
