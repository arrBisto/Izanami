package com.arrbisto.izanami.ui.wizard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.AvatarMorph
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.ScannedModelItem
import com.arrbisto.izanami.service.IzanamiAccessibilityService
import com.arrbisto.izanami.service.ProotBootstrapManager
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.IzanamiPalette

@Composable
fun SetupWizardScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var selectedDistro by remember { mutableStateOf(NativeIzanamiBridge.getSelectedDistro()) }
    var modelFolder by remember { mutableStateOf(NativeIzanamiBridge.getModelsFolder()) }
    var scannedModels by remember { mutableStateOf<List<ScannedModelItem>>(emptyList()) }
    var selectedModelPath by remember { mutableStateOf(NativeIzanamiBridge.getActiveLocalModel()) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        micGranted = it
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IzanamiAvatarCanvas(
                    mode = AvatarDisplayMode.ORB,
                    morph = AvatarMorph(eyeGlow = 0.78f),
                    anchors = NativeIzanamiBridge.avatarGetAnchors(AvatarDisplayMode.ORB),
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("IZANAMI OS SETUP", style = MaterialTheme.typography.titleMedium, color = IzanamiPalette.Emerald)
                    Text("Step ${step + 1} of 3 • ABI v${NativeIzanamiBridge.getAbiVersion()}", style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(
                onClick = {
                    NativeIzanamiBridge.setSetupComplete(true)
                    onComplete()
                },
                modifier = Modifier.testTag("wizard_skip_button")
            ) {
                Text("Skip", color = IzanamiPalette.TextSecondary)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(3) { i ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(
                            if (i <= step) IzanamiPalette.Emerald else Color(0xFF1E242E),
                            RoundedCornerShape(2.dp)
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step) {
                0 -> {
                    Text("System Permissions", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Grant permissions as needed. You can also skip and enable them later.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val storageOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
                    val overlayOk = Settings.canDrawOverlays(context)
                    val a11yOk = IzanamiAccessibilityService.isEnabled()

                    PermissionStepCard(
                        title = "All Files Storage",
                        subtitle = "Scan offline GGUF models & local RAG folders",
                        icon = Icons.Filled.FolderOpen,
                        granted = storageOk,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            }
                        }
                    )
                    PermissionStepCard(
                        title = "Accessibility Reflex",
                        subtitle = "Tier-1 pruned UI observation & gestures",
                        icon = Icons.Filled.AccessibilityNew,
                        granted = a11yOk,
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        }
                    )
                    PermissionStepCard(
                        title = "Floating Overlay",
                        subtitle = "Draggable Izanami orb, bust & speech bubble",
                        icon = Icons.Filled.Layers,
                        granted = overlayOk,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                )
                            }
                        }
                    )
                    PermissionStepCard(
                        title = "Full-Duplex Microphone",
                        subtitle = "Hardware-AEC voice loop & instant barge-in",
                        icon = Icons.Filled.Mic,
                        granted = micGranted,
                        onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    )
                }

                1 -> {
                    Text("Sandboxed Linux proot", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Pick an isolated arm64 rootfs for Clang, SymEngine, Capstone, Unicorn, Radare2 & VSCodroid.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    ProotBootstrapManager.supportedDistros.forEach { distro ->
                        val active = selectedDistro == distro.id
                        GlassPanel(
                            tint = if (active) IzanamiPalette.Emerald else IzanamiPalette.Slate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedDistro = distro.id
                                    NativeIzanamiBridge.setSelectedDistro(distro.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Terminal, null, tint = if (active) IzanamiPalette.Emerald else IzanamiPalette.Slate)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${distro.name} (${distro.estSize})", style = MaterialTheme.typography.titleSmall)
                                    Text(distro.tag, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan)
                                    Text(distro.description, style = MaterialTheme.typography.bodySmall)
                                }
                                if (active) {
                                    Icon(Icons.Filled.CheckCircle, "Selected", tint = IzanamiPalette.Emerald)
                                }
                            }
                        }
                    }
                }

                else -> {
                    Text("Offline Model Folder", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Default: /storage/emulated/0/Download/Ai offline models",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = modelFolder,
                        onValueChange = { modelFolder = it },
                        label = { Text("GGUF / ONNX Folder Path") },
                        modifier = Modifier.fillMaxWidth().testTag("wizard_model_folder_input"),
                        singleLine = true
                    )
                    Button(
                        onClick = { scannedModels = NativeIzanamiBridge.scanModelFolder(modelFolder) },
                        colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wizard_scan_models_button")
                    ) {
                        Icon(Icons.Filled.Memory, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan Offline Models")
                    }
                    if (scannedModels.isEmpty()) {
                        GlassPanel(tint = IzanamiPalette.Slate, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No local .gguf files detected in this folder yet. You can still enter the OS and add models or API keys anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        scannedModels.forEach { m ->
                            val active = selectedModelPath == m.path
                            Surface(
                                onClick = {
                                    selectedModelPath = m.path
                                    NativeIzanamiBridge.selectActiveModel(m.path, m.mmproj)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (active) IzanamiPalette.Emerald.copy(alpha = 0.16f) else Color(0xFF0E1218),
                                border = BorderStroke(1.dp, if (active) IzanamiPalette.Emerald else IzanamiPalette.BorderSpec),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(m.name, style = MaterialTheme.typography.titleSmall)
                                    Text("role=${m.role} • ${m.sizeBytes / (1024 * 1024)} MB", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 0) {
                Surface(
                    onClick = { step-- },
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF141820),
                    border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
                    modifier = Modifier.height(50.dp).weight(1f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Back", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Button(
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        NativeIzanamiBridge.setSetupComplete(true)
                        onComplete()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                modifier = Modifier.height(50.dp).weight(1.4f).testTag("wizard_next_button")
            ) {
                Text(if (step < 2) "Continue" else "Launch Izanami OS", style = MaterialTheme.typography.titleSmall, color = Color.Black)
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    granted: Boolean,
    onClick: () -> Unit
) {
    GlassPanel(
        tint = if (granted) IzanamiPalette.Emerald else IzanamiPalette.Cyan,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, title, tint = if (granted) IzanamiPalette.Emerald else IzanamiPalette.Cyan)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = if (granted) "ACTIVE" else "GRANT",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) IzanamiPalette.Emerald else IzanamiPalette.Gold
            )
        }
    }
}
