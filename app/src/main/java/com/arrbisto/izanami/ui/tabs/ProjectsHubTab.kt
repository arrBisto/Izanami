package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.ProjectEntryType
import com.arrbisto.izanami.jni.UserProjectItem
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import java.util.UUID

@Composable
fun ProjectsHubTab(
    onOpenIde: () -> Unit,
    onOpenReLab: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val projects by NativeIzanamiBridge.userProjects.collectAsStateWithLifecycle()
    val accent = Color(0xFF5E9BFF)

    var filterType by remember { mutableStateOf<ProjectEntryType?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var locationInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ProjectEntryType.GITHUB_REPO) }

    val filtered = remember(projects, filterType) {
        if (filterType == null) projects else projects.filter { it.type == filterType }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = Color(0xFF0C1018),
            title = { Text("Add Project or Repo", color = accent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProjectEntryType.entries.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Name") },
                        placeholder = { Text("e.g. izanami-core") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("project_name_input")
                    )
                    OutlinedTextField(
                        value = locationInput,
                        onValueChange = { locationInput = it },
                        label = { Text(if (selectedType == ProjectEntryType.GITHUB_REPO) "GitHub URL / owner/repo" else "Path / URI") },
                        placeholder = { Text(if (selectedType == ProjectEntryType.GITHUB_REPO) "https://github.com/user/repo" else "/shared/workspace/...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("project_location_input")
                    )
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Notes (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank()) {
                            NativeIzanamiBridge.addUserProject(
                                UserProjectItem(
                                    id = UUID.randomUUID().toString().take(8),
                                    name = nameInput.trim(),
                                    type = selectedType,
                                    location = locationInput.trim(),
                                    notes = notesInput.trim()
                                )
                            )
                            nameInput = ""
                            locationInput = ""
                            notesInput = ""
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    modifier = Modifier.testTag("project_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = IzanamiPalette.TextSecondary)
                }
            }
        )
    }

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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PROJECTS & REPOS", style = MaterialTheme.typography.headlineSmall, color = accent)
                    Text(
                        "Save your GitHub repos, apps, scripts & docs",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    modifier = Modifier.height(48.dp).testTag("projects_add_button")
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add", fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text("All (${projects.size})") }
                )
                ProjectEntryType.entries.forEach { t ->
                    val count = projects.count { it.type == t }
                    FilterChip(
                        selected = filterType == t,
                        onClick = { filterType = t },
                        label = { Text("${t.label} ($count)") }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0A0E16),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.FolderOpen, null, tint = accent.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No projects saved yet", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Tap Add to save your GitHub repos, local app folders, scripts, or notes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                filtered.forEach { item ->
                    val icon = when (item.type) {
                        ProjectEntryType.GITHUB_REPO -> Icons.Filled.Code
                        ProjectEntryType.LOCAL_APP -> Icons.Filled.FolderOpen
                        ProjectEntryType.SCRIPT -> Icons.Filled.Terminal
                        ProjectEntryType.DOCS -> Icons.Filled.Description
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0B1018),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(
                                        text = "${item.type.label} • ${item.location.ifBlank { "no path set" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IzanamiPalette.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { NativeIzanamiBridge.deleteUserProject(item.id) },
                                    modifier = Modifier.testTag("project_delete_${item.id}")
                                ) {
                                    Icon(Icons.Filled.Delete, "Delete ${item.name}", tint = IzanamiPalette.Crimson.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                }
                            }
                            if (item.notes.isNotBlank()) {
                                Text(item.notes, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onOpenIde,
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("Open IDE", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onOpenReLab,
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("RE Lab", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        PersistentHomeBackBar("Projects", accent, onBack, onHome)
    }
}
