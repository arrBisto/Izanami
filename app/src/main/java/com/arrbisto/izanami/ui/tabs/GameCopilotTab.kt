package com.arrbisto.izanami.ui.tabs

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.service.IzanamiScreenCaptureService
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GameCopilotTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val delta by NativeIzanamiBridge.gameFrameDeltaPct.collectAsStateWithLifecycle()
    var captureActive by remember { mutableStateOf(IzanamiScreenCaptureService.isRunning) }
    var macroRev by remember { mutableIntStateOf(0) }
    val steps = remember(macroRev) { NativeIzanamiBridge.gamelabGetMacroSteps() }
    var t by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(16)
            t += 0.05f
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
            Text("Game Copilot & Macro Studio", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Crimson)

            GlassPanel(tint = IzanamiPalette.Crimson, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("448×448 NEON Frame Delta: ${"%.1f".format(delta)}% (Threshold 2.0%)", style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(
                        progress = { (delta / 100f).coerceIn(0f, 1f) },
                        color = if (delta >= 2f) IzanamiPalette.Crimson else IzanamiPalette.Emerald,
                        trackColor = Color(0xFF1A2029),
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Button(
                        onClick = {
                            val svc = Intent(context, IzanamiScreenCaptureService::class.java)
                            if (captureActive) {
                                context.stopService(svc)
                                captureActive = false
                            } else {
                                context.startService(svc)
                                captureActive = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Crimson, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gamelab_capture_toggle")
                    ) {
                        Text(if (captureActive) "Stop Screen Capture Guard" else "Arm Screen Capture Guard")
                    }
                }
            }

            // Interactive Macro Pad + 144Hz Particle Canvas
            Text("Tap canvas to record normalized macro waypoints (${steps.size} steps):", style = MaterialTheme.typography.bodySmall)
            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                NativeIzanamiBridge.gamelabRecordMacroStep(offset.x / size.width, offset.y / size.height, 140)
                                macroRev++
                            }
                        }
                ) {
                    repeat(12) { i ->
                        val angle = t * (0.7f + i * 0.08f) + i * 0.52f
                        val x = size.width * 0.5f + cos(angle) * size.width * 0.34f
                        val y = size.height * 0.5f + sin(angle * 1.4f) * size.height * 0.34f
                        drawCircle(
                            color = if (i % 2 == 0) IzanamiPalette.Emerald.copy(alpha = 0.5f) else IzanamiPalette.Crimson.copy(alpha = 0.5f),
                            radius = 5.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }
                    steps.forEachIndexed { idx, s ->
                        val p = Offset(s.first * size.width, s.second * size.height)
                        drawCircle(IzanamiPalette.Gold, 8.dp.toPx(), p)
                        if (idx > 0) {
                            val prev = steps[idx - 1]
                            drawLine(IzanamiPalette.Gold.copy(alpha = 0.5f), Offset(prev.first * size.width, prev.second * size.height), p, 2.dp.toPx())
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        NativeIzanamiBridge.gamelabClearMacro()
                        macroRev++
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Clear Macro")
                }
                Button(
                    onClick = {
                        val synthetic = IntArray(64 * 64) { ((it * 13) + (t * 90).toInt()) and 0xFFFFFF }
                        NativeIzanamiBridge.gamelabPushFrame(synthetic, 64, 64, false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("gamelab_diff_test_button")
                ) {
                    Text("Test Frame Diff")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        PersistentHomeBackBar("Game Copilot", IzanamiPalette.Crimson, onBack, onHome)
    }
}
