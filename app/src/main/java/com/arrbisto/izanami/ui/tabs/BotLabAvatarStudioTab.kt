package com.arrbisto.izanami.ui.tabs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.AvatarBitmapCache
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.launch

@Composable
fun BotLabAvatarStudioTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mode by NativeIzanamiBridge.avatarMode.collectAsStateWithLifecycle()
    val morph by NativeIzanamiBridge.avatarMorph.collectAsStateWithLifecycle()
    val voiceCfg by NativeIzanamiBridge.voiceConfig.collectAsStateWithLifecycle()

    var anchors by remember(mode) { mutableStateOf(NativeIzanamiBridge.avatarGetAnchors(mode)) }
    var activePoint by remember { mutableIntStateOf(2) } // 0=L eye, 1=R eye, 2=Mouth
    var customBmp by remember(mode) { mutableStateOf<ImageBitmap?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                customBmp = AvatarBitmapCache.setCustomFromUri(context, mode, uri)
            }
        }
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Bot Skin & Lip-Sync Studio", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Magenta)
            Text(
                "Orb is your default bot. Switch its skin to Bust or Full Body anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AvatarDisplayMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { NativeIzanamiBridge.avatarSetMode(m) },
                        label = { Text(m.label) }
                    )
                }
            }

            GlassPanel(tint = IzanamiPalette.Magenta, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .pointerInput(mode, activePoint) {
                            detectTapGestures { offset ->
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                val updated = when (activePoint) {
                                    0 -> anchors.copy(leftEyeX = nx, leftEyeY = ny)
                                    1 -> anchors.copy(rightEyeX = nx, rightEyeY = ny)
                                    else -> anchors.copy(mouthCenterX = nx, mouthCenterY = ny)
                                }
                                anchors = updated
                                NativeIzanamiBridge.avatarSetAnchors(mode, updated)
                            }
                        }
                ) {
                    IzanamiAvatarCanvas(
                        mode = mode,
                        morph = morph,
                        anchors = anchors,
                        overrideBitmap = customBmp,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (mode != AvatarDisplayMode.ORB) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(IzanamiPalette.Cyan, 6.dp.toPx(), Offset(anchors.leftEyeX * size.width, anchors.leftEyeY * size.height))
                            drawCircle(IzanamiPalette.Emerald, 6.dp.toPx(), Offset(anchors.rightEyeX * size.width, anchors.rightEyeY * size.height))
                            drawCircle(IzanamiPalette.Crimson, 7.dp.toPx(), Offset(anchors.mouthCenterX * size.width, anchors.mouthCenterY * size.height))
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = activePoint == 0, onClick = { activePoint = 0 }, label = { Text("L Eye") })
                FilterChip(selected = activePoint == 1, onClick = { activePoint = 1 }, label = { Text("R Eye") })
                FilterChip(selected = activePoint == 2, onClick = { activePoint = 2 }, label = { Text("Mouth") })
            }
            Text("Tap the preview above to calibrate the selected anchor (auto-saved).", style = MaterialTheme.typography.bodySmall)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("avatar_import_skin_button")
                ) {
                    Text("Import Skin")
                }
                Button(
                    onClick = {
                        NativeIzanamiBridge.voiceSpeakText("Izanami online. Emerald eyes locked, checkerboard keyed out cleanly.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Magenta, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("avatar_test_lipsync_button")
                ) {
                    Text("Test Lip-Sync")
                }
            }

            GlassPanel(tint = IzanamiPalette.Magenta, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Voice Rate: ${"%.2f".format(voiceCfg.speechRate)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = voiceCfg.speechRate,
                        onValueChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(speechRate = it)) },
                        valueRange = 0.75f..1.50f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Magenta, activeTrackColor = IzanamiPalette.Magenta)
                    )
                    Text("Pitch Shift: ${"%.2f".format(voiceCfg.pitchShift)}", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = voiceCfg.pitchShift,
                        onValueChange = { NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(pitchShift = it)) },
                        valueRange = -0.20f..0.20f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Emerald, activeTrackColor = IzanamiPalette.Emerald)
                    )
                }
            }
        }

        PersistentHomeBackBar("Bot Lab Studio", IzanamiPalette.Magenta, onBack, onHome)
    }
}
