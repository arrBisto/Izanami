package com.arrbisto.izanami.ui.tabs

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.service.IzanamiScreenCaptureService
import com.arrbisto.izanami.service.VirtualDisplayRunnerService
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import androidx.compose.material3.OutlinedTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
    val roiBoxes by NativeIzanamiBridge.hudRoiBoxes.collectAsStateWithLifecycle()
    val leftAction by NativeIzanamiBridge.leftTriggerAction.collectAsStateWithLifecycle()
    val rightAction by NativeIzanamiBridge.rightTriggerAction.collectAsStateWithLifecycle()
    val lastTriggerEvent by NativeIzanamiBridge.lastAirTriggerEvent.collectAsStateWithLifecycle()
    val vDisplayStatus by VirtualDisplayRunnerService.status.collectAsStateWithLifecycle()

    var captureActive by remember { mutableStateOf(IzanamiScreenCaptureService.isRunning) }
    var macroRev by remember { mutableIntStateOf(0) }
    val steps = remember(macroRev) { NativeIzanamiBridge.gamelabGetMacroSteps() }
    var ringPending by remember { mutableIntStateOf(NativeIzanamiBridge.ringPendingCount()) }
    var dispatchStatus by remember { mutableStateOf("") }
    var targetPkg by remember { mutableStateOf("com.android.settings") }
    var t by remember { mutableFloatStateOf(0f) }
    var socTempC by remember { mutableFloatStateOf(0f) }
    var uiFps by remember { mutableFloatStateOf(60f) }
    var draggedRoiId by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        var lastNs = System.nanoTime()
        var frameCount = 0
        while (true) {
            delay(16)
            t += 0.05f
            frameCount++
            val now = System.nanoTime()
            val dtSec = (now - lastNs) / 1_000_000_000f
            if (dtSec >= 0.5f) {
                uiFps = (frameCount / dtSec).coerceIn(1f, 144f)
                frameCount = 0
                lastNs = now
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            socTempC = withContext(Dispatchers.IO) { NativeIzanamiBridge.readSocThermalCelsius() }
            delay(1500)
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

            // Live SoC Thermal & FPS Telemetry Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0A0F14),
                border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("gamelab_thermal_fps_bar")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (socTempC > 0f) "SoC ${"%.1f".format(socTempC)}°C" else "SoC N/A (SELinux)",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = when {
                            socTempC >= 45f -> IzanamiPalette.Crimson
                            socTempC >= 38f -> IzanamiPalette.Gold
                            else -> IzanamiPalette.Emerald
                        }
                    )
                    Text(
                        text = "${"%.0f".format(uiFps)} FPS • ${roiBoxes.size} ROI",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = IzanamiPalette.Cyan
                    )
                }
            }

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

            // Interactive Macro Pad + Draggable 144Hz ROI HUD Watcher Canvas
            Text(
                "Tap to record waypoints (${steps.size}) • Drag colored ROI boxes to reposition:",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )
            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .testTag("gamelab_roi_canvas")
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                NativeIzanamiBridge.gamelabRecordMacroStep(offset.x / size.width, offset.y / size.height, 140)
                                macroRev++
                            }
                        }
                        .pointerInput(roiBoxes) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val nx = start.x / size.width.coerceAtLeast(1)
                                    val ny = start.y / size.height.coerceAtLeast(1)
                                    draggedRoiId = roiBoxes.lastOrNull { b ->
                                        nx in b.normX..(b.normX + b.normW) && ny in b.normY..(b.normY + b.normH)
                                    }?.id
                                },
                                onDragEnd = { draggedRoiId = null },
                                onDragCancel = { draggedRoiId = null },
                                onDrag = { change, dragAmount ->
                                    val id = draggedRoiId ?: return@detectDragGestures
                                    change.consume()
                                    val currentBox = NativeIzanamiBridge.hudRoiBoxes.value.firstOrNull { it.id == id }
                                        ?: return@detectDragGestures
                                    val dx = dragAmount.x / size.width.coerceAtLeast(1)
                                    val dy = dragAmount.y / size.height.coerceAtLeast(1)
                                    NativeIzanamiBridge.gamelabUpdateRoiBox(
                                        id = id,
                                        normX = currentBox.normX + dx,
                                        normY = currentBox.normY + dy
                                    )
                                }
                            )
                        }
                ) {
                    repeat(12) { i ->
                        val angle = t * (0.7f + i * 0.08f) + i * 0.52f
                        val x = size.width * 0.5f + cos(angle) * size.width * 0.34f
                        val y = size.height * 0.5f + sin(angle * 1.4f) * size.height * 0.34f
                        drawCircle(
                            color = if (i % 2 == 0) IzanamiPalette.Emerald.copy(alpha = 0.4f) else IzanamiPalette.Crimson.copy(alpha = 0.4f),
                            radius = 5.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }

                    roiBoxes.forEachIndexed { idx, box ->
                        val boxColor = when (idx % 3) {
                            0 -> IzanamiPalette.Crimson
                            1 -> IzanamiPalette.Cyan
                            else -> IzanamiPalette.Gold
                        }
                        val topLeft = Offset(box.normX * size.width, box.normY * size.height)
                        val boxSize = Size(box.normW * size.width, box.normH * size.height)
                        val active = draggedRoiId == box.id
                        drawRect(
                            color = boxColor.copy(alpha = if (active) 0.28f else 0.14f),
                            topLeft = topLeft,
                            size = boxSize
                        )
                        drawRect(
                            color = boxColor,
                            topLeft = topLeft,
                            size = boxSize,
                            style = Stroke(width = if (active) 2.5.dp.toPx() else 1.5.dp.toPx())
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

            // ROI box coordinate readout
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                roiBoxes.forEachIndexed { idx, box ->
                    val boxColor = when (idx % 3) {
                        0 -> IzanamiPalette.Crimson
                        1 -> IzanamiPalette.Cyan
                        else -> IzanamiPalette.Gold
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0A0F14),
                        border = BorderStroke(1.dp, boxColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "${box.label} (${"%.2f".format(box.normX)}, ${"%.2f".format(box.normY)})",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = boxColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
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

            // SPSC Gesture Ring & Multi-Stroke Vector Dispatcher
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val metrics = context.resources.displayMetrics
                        var pushed = 0
                        steps.forEach { (nx, ny, delayMs) ->
                            val ok = NativeIzanamiBridge.ringPushGesture(
                                actionType = 0,
                                x1 = (nx * metrics.widthPixels).coerceAtLeast(0f),
                                y1 = (ny * metrics.heightPixels).coerceAtLeast(0f),
                                durationMs = delayMs.coerceAtLeast(16)
                            )
                            if (ok) pushed++
                        }
                        ringPending = NativeIzanamiBridge.ringPendingCount()
                        dispatchStatus = if (steps.isEmpty()) {
                            "Record waypoints on the pad first."
                        } else {
                            "Queued $pushed/${steps.size} taps in SPSC ring (pending=$ringPending)."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("gamelab_ring_play_button")
                ) {
                    Text("Queue Ring Macro")
                }
                OutlinedButton(
                    onClick = {
                        val metrics = context.resources.displayMetrics
                        val sent = if (steps.size >= 2) {
                            NativeIzanamiBridge.vectorDispatchStrokes(
                                strokes = listOf(steps.map { it.first to it.second }),
                                widthPx = metrics.widthPixels.toFloat(),
                                heightPx = metrics.heightPixels.toFloat(),
                                durationMs = 280L
                            )
                        } else 0
                        ringPending = NativeIzanamiBridge.ringPendingCount()
                        dispatchStatus = when {
                            steps.size < 2 -> "Tap at least 2 waypoints to build a smooth vector stroke."
                            sent > 0 -> "Dispatched $sent smoothed stroke(s) via Accessibility."
                            else -> "Enable Izanami Accessibility Service to dispatch strokes."
                        }
                    },
                    border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.65f)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("gamelab_vector_dispatch_button")
                ) {
                    Text("Smooth Stroke", color = IzanamiPalette.Cyan)
                }
            }
            if (dispatchStatus.isNotBlank() || ringPending > 0) {
                Text(
                    text = "${dispatchStatus.ifBlank { "SPSC Ring ready" }} • Pending: $ringPending",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = IzanamiPalette.Cyan,
                    modifier = Modifier.testTag("gamelab_ring_status")
                )
            }

            // Virtual Display Background Runner (1080x2400)
            GlassPanel(tint = IzanamiPalette.Indigo, modifier = Modifier.fillMaxWidth().testTag("gamelab_vdisplay_card")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "VIRTUAL DISPLAY RUNNER (1080×2400)",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = IzanamiPalette.Indigo
                        )
                        Text(
                            text = if (vDisplayStatus.active) "ACTIVE #${vDisplayStatus.displayId}" else "STANDBY",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (vDisplayStatus.active) IzanamiPalette.Emerald else IzanamiPalette.TextSecondary
                        )
                    }
                    Text(
                        text = vDisplayStatus.detail + if (vDisplayStatus.lastPackage.isNotBlank()) " • last=${vDisplayStatus.lastPackage}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary,
                        modifier = Modifier.testTag("vdisplay_status_text")
                    )
                    OutlinedTextField(
                        value = targetPkg,
                        onValueChange = { targetPkg = it },
                        label = { Text("Target Package Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vdisplay_package_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val intent = Intent(context, VirtualDisplayRunnerService::class.java).apply {
                                    action = if (vDisplayStatus.active) VirtualDisplayRunnerService.ACTION_STOP else VirtualDisplayRunnerService.ACTION_START
                                }
                                if (vDisplayStatus.active) {
                                    context.startService(intent)
                                } else {
                                    ContextCompat.startForegroundService(context, intent)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (vDisplayStatus.active) IzanamiPalette.Crimson else IzanamiPalette.Indigo,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("vdisplay_toggle_button")
                        ) {
                            Text(if (vDisplayStatus.active) "Stop Display" else "Start Display")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(context, VirtualDisplayRunnerService::class.java).apply {
                                    action = VirtualDisplayRunnerService.ACTION_LAUNCH_APP
                                    putExtra(VirtualDisplayRunnerService.EXTRA_PACKAGE, targetPkg.trim())
                                }
                                ContextCompat.startForegroundService(context, intent)
                            },
                            border = BorderStroke(1.dp, IzanamiPalette.Emerald.copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("vdisplay_launch_button")
                        ) {
                            Text("Launch Hidden", color = IzanamiPalette.Emerald)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(context, VirtualDisplayRunnerService::class.java).apply {
                                action = VirtualDisplayRunnerService.ACTION_BRING_TO_MAIN
                                putExtra(VirtualDisplayRunnerService.EXTRA_PACKAGE, targetPkg.trim())
                            }
                            context.startService(intent)
                        },
                        border = BorderStroke(1.dp, IzanamiPalette.Indigo.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vdisplay_bring_main_button")
                    ) {
                        Text("Bring App to Main Display", color = IzanamiPalette.Indigo)
                    }
                }
            }

            // ROG AirTrigger L / R Hardware Mapper
            GlassPanel(tint = IzanamiPalette.Gold, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ROG AIRTRIGGER MAPPER (L1/L2 • R1/R2)",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = IzanamiPalette.Gold
                    )
                    Text("Left Trigger (L1/L2):", style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.TextSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NativeIzanamiBridge.AirTriggerAction.entries.forEach { action ->
                            FilterChip(
                                selected = leftAction == action,
                                onClick = { NativeIzanamiBridge.setAirTriggerMapping(0, action) },
                                label = { Text(action.label, fontSize = 11.sp) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    Text("Right Trigger (R1/R2):", style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.TextSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NativeIzanamiBridge.AirTriggerAction.entries.forEach { action ->
                            FilterChip(
                                selected = rightAction == action,
                                onClick = { NativeIzanamiBridge.setAirTriggerMapping(1, action) },
                                label = { Text(action.label, fontSize = 11.sp) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { NativeIzanamiBridge.onAirTriggerEvent(0, true) },
                            border = BorderStroke(1.dp, IzanamiPalette.Gold),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("airtrigger_test_left")
                        ) {
                            Text("Test Left", color = IzanamiPalette.Gold)
                        }
                        OutlinedButton(
                            onClick = { NativeIzanamiBridge.onAirTriggerEvent(1, true) },
                            border = BorderStroke(1.dp, IzanamiPalette.Gold),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("airtrigger_test_right")
                        ) {
                            Text("Test Right", color = IzanamiPalette.Gold)
                        }
                    }
                    Text(
                        text = "Last Event: $lastTriggerEvent",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = IzanamiPalette.Emerald,
                        modifier = Modifier.testTag("airtrigger_last_event")
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        PersistentHomeBackBar("Game Copilot", IzanamiPalette.Crimson, onBack, onHome)
    }
}
