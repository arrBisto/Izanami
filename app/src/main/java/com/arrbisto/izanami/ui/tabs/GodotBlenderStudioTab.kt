package com.arrbisto.izanami.ui.tabs

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun GodotBlenderStudioTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = IzanamiPalette.Violet
    val scope = rememberCoroutineScope()
    val lastRenderPath by NativeIzanamiBridge.lastRenderedImagePath.collectAsStateWithLifecycle()

    var projects by remember { mutableStateOf(NativeIzanamiBridge.godotListProjects()) }
    var selectedProject by remember { mutableStateOf(projects.firstOrNull().orEmpty()) }
    var newProjectName by remember { mutableStateOf("") }
    var blenderScript by remember { mutableStateOf("bpy_scene_helper.py") }
    var consoleLog by remember { mutableStateOf("[tools.creative_cli] ARM64 Compilation & 3D Rendering Sandbox ready.") }
    var renderPreview by remember { mutableStateOf<ImageBitmap?>(null) }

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
                text = "Godot & Blender Studio",
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Headless ARM64 proot compilation, scene checks & Cycles rendering",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )

            // Godot section
            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("GODOT 4 HEADLESS PROJECTS", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald, fontFamily = JetBrainsMonoFamily)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        projects.forEach { name ->
                            FilterChip(
                                selected = selectedProject == name,
                                onClick = { selectedProject = name },
                                label = { Text(name) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it },
                            label = { Text("New project name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("godot_new_project_input")
                        )
                        OutlinedButton(
                            onClick = {
                                if (newProjectName.isNotBlank()) {
                                    val dir = NativeIzanamiBridge.godotScaffoldProject(newProjectName)
                                    projects = NativeIzanamiBridge.godotListProjects()
                                    selectedProject = dir?.name ?: selectedProject
                                    consoleLog = "[godot] Scaffolded ${dir?.absolutePath}"
                                    newProjectName = ""
                                }
                            },
                            modifier = Modifier.height(48.dp).testTag("godot_scaffold_button")
                        ) {
                            Text("Create")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                consoleLog = NativeIzanamiBridge.godotCliExec(
                                    "/shared/workspace/projects/$selectedProject",
                                    "--headless --check-only"
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("godot_check_button")
                        ) {
                            Text("Check Scene", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                consoleLog = NativeIzanamiBridge.godotCliExec(
                                    "/shared/workspace/projects/$selectedProject",
                                    "--headless --export-release \"Linux ARM64\""
                                )
                            },
                            border = BorderStroke(1.dp, IzanamiPalette.Emerald),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("godot_export_button")
                        ) {
                            Text("Export Build", color = IzanamiPalette.Emerald)
                        }
                    }
                }
            }

            // Blender section
            GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BLENDER PYTHON CLI (CYCLES)", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan, fontFamily = JetBrainsMonoFamily)
                    OutlinedTextField(
                        value = blenderScript,
                        onValueChange = { blenderScript = it },
                        label = { Text("Script or .blend path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("blender_script_input")
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val log = withContext(Dispatchers.Default) {
                                    NativeIzanamiBridge.blenderCliExec(
                                        "/shared/workspace/projects/$blenderScript",
                                        "-b --python-exit-code 1 -f 1"
                                    )
                                }
                                consoleLog = log
                                val path = NativeIzanamiBridge.lastRenderedImagePath.value
                                if (path.isNotBlank() && File(path).exists()) {
                                    renderPreview = withContext(Dispatchers.IO) {
                                        BitmapFactory.decodeFile(path)?.asImageBitmap()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("blender_render_button")
                    ) {
                        Text("Render 3D Frame", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Rendered frame previewer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0A0E14),
                border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)
            ) {
                if (renderPreview != null) {
                    Image(
                        bitmap = renderPreview!!,
                        contentDescription = "Rendered 3D scene preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (lastRenderPath.isNotBlank()) "Tap Render 3D Frame to preview" else "No rendered PNG yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary
                        )
                    }
                }
            }

            // Console stdout log
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF05080D),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = consoleLog,
                    style = MaterialTheme.typography.bodySmall,
                    color = IzanamiPalette.Emerald,
                    fontFamily = JetBrainsMonoFamily,
                    modifier = Modifier.padding(12.dp).testTag("creative_cli_console")
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        PersistentHomeBackBar("Godot & Blender", accent, onBack, onHome)
    }
}
