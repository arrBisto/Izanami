package com.arrbisto.izanami.ui.tabs

import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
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
    val context = LocalContext.current
    val accent = IzanamiPalette.Violet
    val scope = rememberCoroutineScope()
    val lastRenderPath by NativeIzanamiBridge.lastRenderedImagePath.collectAsStateWithLifecycle()

    var projects by remember { mutableStateOf(NativeIzanamiBridge.godotListProjects()) }
    var selectedProject by remember { mutableStateOf(projects.firstOrNull().orEmpty()) }
    var newProjectName by remember { mutableStateOf("") }
    var blenderScript by remember { mutableStateOf("bpy_scene_helper.py") }
    var consoleLog by remember { mutableStateOf("[tools.creative_cli] ARM64 Compilation & 3D Rendering Sandbox ready.") }
    var renderPreview by remember { mutableStateOf<ImageBitmap?>(null) }

    var apkPipelineType by remember { mutableStateOf("godot") }
    var outApkName by remember { mutableStateOf("izanami_game.apk") }
    var stagedApkFile by remember { mutableStateOf<File?>(null) }

    var selectedSfxPreset by remember { mutableStateOf(NativeIzanamiBridge.SfxPreset.LASER) }
    var sfxPitchHz by remember { mutableFloatStateOf(selectedSfxPreset.defaultPitchHz) }
    var sfxDurationSec by remember { mutableFloatStateOf(selectedSfxPreset.defaultDurationSec) }
    var sfxSeedText by remember { mutableStateOf("1337") }

    var pbrMaterialTag by remember { mutableStateOf("cyber_steel") }
    var pbrBumpStrength by remember { mutableFloatStateOf(2.4f) }
    var pbrNormalPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var pbrRoughPreview by remember { mutableStateOf<ImageBitmap?>(null) }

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

            // Offline APK Compiler & FileProvider Install
            GlassPanel(tint = IzanamiPalette.Gold, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "OFFLINE APK COMPILER & INSTALL",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.Gold,
                        fontFamily = JetBrainsMonoFamily
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("godot" to "Godot 4", "android_native" to "Android Native").forEach { (id, label) ->
                            FilterChip(
                                selected = apkPipelineType == id,
                                onClick = { apkPipelineType = id },
                                label = { Text(label) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = outApkName,
                        onValueChange = { outApkName = it },
                        label = { Text("Output APK filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("offline_apk_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val projectPath = if (selectedProject.isNotBlank()) {
                                        "/shared/workspace/projects/$selectedProject"
                                    } else {
                                        "/shared/workspace/projects/default_game"
                                    }
                                    val res = withContext(Dispatchers.IO) {
                                        NativeIzanamiBridge.apkCompileOffline(projectPath, apkPipelineType, outApkName)
                                    }
                                    res.onSuccess { (apkFile, log) ->
                                        stagedApkFile = apkFile
                                        consoleLog = log
                                    }.onFailure { err ->
                                        consoleLog = "[apk-offline] Error: ${err.message}"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Gold, contentColor = Color.Black),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("offline_apk_compile_button")
                        ) {
                            Text("Compile APK", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val apkFile = stagedApkFile
                                if (apkFile == null || !apkFile.isFile) {
                                    consoleLog = "[apk-offline] Script staged. Run last_apk_build.sh inside sandbox to emit the signed APK before installing."
                                    return@OutlinedButton
                                }
                                try {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        apkFile
                                    )
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/vnd.android.package-archive")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                } catch (e: ActivityNotFoundException) {
                                    consoleLog = "[apk-offline] No package installer activity available: ${e.message}"
                                } catch (e: Exception) {
                                    consoleLog = "[apk-offline] Install launch error: ${e.message}"
                                }
                            },
                            border = BorderStroke(1.dp, IzanamiPalette.Gold),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("offline_apk_install_button")
                        ) {
                            Text("Install APK", color = IzanamiPalette.Gold)
                        }
                    }
                }
            }

            // Procedural DSP SFX Synthesizer
            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "PROCEDURAL DSP SFX SYNTH (44.1 kHz WAV)",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.Emerald,
                        fontFamily = JetBrainsMonoFamily
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NativeIzanamiBridge.SfxPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedSfxPreset == preset,
                                onClick = {
                                    selectedSfxPreset = preset
                                    sfxPitchHz = preset.defaultPitchHz
                                    sfxDurationSec = preset.defaultDurationSec
                                },
                                label = { Text(preset.label) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    Text("Pitch: ${sfxPitchHz.toInt()} Hz", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = IzanamiPalette.TextSecondary)
                    Slider(
                        value = sfxPitchHz,
                        onValueChange = { sfxPitchHz = it },
                        valueRange = 40f..6000f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Emerald, activeTrackColor = IzanamiPalette.Emerald)
                    )
                    Text("Duration: ${"%.2f".format(sfxDurationSec)} s", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = IzanamiPalette.TextSecondary)
                    Slider(
                        value = sfxDurationSec,
                        onValueChange = { sfxDurationSec = it },
                        valueRange = 0.05f..4.0f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Emerald, activeTrackColor = IzanamiPalette.Emerald)
                    )
                    OutlinedTextField(
                        value = sfxSeedText,
                        onValueChange = { sfxSeedText = it.filter { ch -> ch.isDigit() }.take(9) },
                        label = { Text("RNG Seed") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("dsp_sfx_seed_input")
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val seed = sfxSeedText.toIntOrNull() ?: 1337
                                val res = withContext(Dispatchers.IO) {
                                    NativeIzanamiBridge.dspGenerateSfxWav(selectedSfxPreset, sfxPitchHz, sfxDurationSec, seed)
                                }
                                res.onSuccess { wav ->
                                    consoleLog = "[dsp-sfx] Generated ${wav.name} (${wav.length()} bytes) & registered in ASSETS."
                                }.onFailure { err ->
                                    consoleLog = "[dsp-sfx] Error: ${err.message}"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dsp_sfx_generate_button")
                    ) {
                        Text("Generate SFX WAV", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Procedural PBR Texture Generator
            GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "PROCEDURAL PBR MAPS (128×128 PNG)",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.Cyan,
                        fontFamily = JetBrainsMonoFamily
                    )
                    OutlinedTextField(
                        value = pbrMaterialTag,
                        onValueChange = { pbrMaterialTag = it },
                        label = { Text("Material tag") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pbr_material_tag_input")
                    )
                    Text("Bump Strength: ${"%.1f".format(pbrBumpStrength)}", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = IzanamiPalette.TextSecondary)
                    Slider(
                        value = pbrBumpStrength,
                        onValueChange = { pbrBumpStrength = it },
                        valueRange = 0.2f..6.0f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Cyan, activeTrackColor = IzanamiPalette.Cyan)
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    NativeIzanamiBridge.pbrGenerateMaps(pbrBumpStrength, pbrMaterialTag)
                                }
                                res.onSuccess { (normalFile, roughFile) ->
                                    val imgs = withContext(Dispatchers.IO) {
                                        val nBmp = BitmapFactory.decodeFile(normalFile.absolutePath)?.asImageBitmap()
                                        val rBmp = BitmapFactory.decodeFile(roughFile.absolutePath)?.asImageBitmap()
                                        nBmp to rBmp
                                    }
                                    pbrNormalPreview = imgs.first
                                    pbrRoughPreview = imgs.second
                                    consoleLog = "[dsp-pbr] Generated ${normalFile.name} & ${roughFile.name} -> ASSETS."
                                }.onFailure { err ->
                                    consoleLog = "[dsp-pbr] Error: ${err.message}"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pbr_generate_button")
                    ) {
                        Text("Generate Normal & Roughness", fontWeight = FontWeight.Bold)
                    }
                    if (pbrNormalPreview != null || pbrRoughPreview != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0A0E14),
                                border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.4f)),
                                modifier = Modifier.weight(1f).aspectRatio(1f)
                            ) {
                                pbrNormalPreview?.let {
                                    Image(
                                        bitmap = it,
                                        contentDescription = "Generated normal map",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0A0E14),
                                border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.4f)),
                                modifier = Modifier.weight(1f).aspectRatio(1f)
                            ) {
                                pbrRoughPreview?.let {
                                    Image(
                                        bitmap = it,
                                        contentDescription = "Generated roughness map",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                    )
                                }
                            }
                        }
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
