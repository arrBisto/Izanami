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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun SkillsTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rev by remember { mutableIntStateOf(0) }
    var lastStatus by remember { mutableStateOf("") }
    val skills = remember(rev) { NativeIzanamiBridge.skillsList() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Hippocampus Skills & ECC", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Teal)
            Text("Instincts reaching ≥ 75% confidence promote to Tier-0 Skill Replay in longterm.mmap.", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    val promoted = NativeIzanamiBridge.hippocampusConsolidateNow()
                    lastStatus = "Consolidated memory • $promoted newly promoted"
                    rev++
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Teal, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("skills_consolidate_button")
            ) {
                Text("Consolidate Memory Now")
            }
            if (lastStatus.isNotBlank()) {
                Text(lastStatus, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(skills, key = { it.entryId }) { item ->
                GlassPanel(
                    tint = if (item.promoted) IzanamiPalette.Emerald else IzanamiPalette.Teal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(item.triggerSignature, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (item.promoted) "SKILL ${(item.confidenceScore * 100).toInt()}%" else "INSTINCT ${(item.confidenceScore * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (item.promoted) IzanamiPalette.Emerald else IzanamiPalette.Gold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { item.confidenceScore.coerceIn(0f, 1f) },
                            color = if (item.promoted) IzanamiPalette.Emerald else IzanamiPalette.Teal,
                            trackColor = Color(0xFF1A2029),
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(item.lessonPayload, style = MaterialTheme.typography.bodySmall)
                        Text("Runs observed: ${item.hits}", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.TextSecondary)
                    }
                }
            }
        }

        PersistentHomeBackBar("Skills", IzanamiPalette.Teal, onBack, onHome)
    }
}
