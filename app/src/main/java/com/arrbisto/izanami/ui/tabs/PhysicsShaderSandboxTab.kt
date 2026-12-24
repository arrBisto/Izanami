package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private data class OrbitBody(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val radius: Float,
    val color: Color
)

@Composable
fun PhysicsShaderSandboxTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = IzanamiPalette.Emerald
    var mode by remember { mutableIntStateOf(0) } // 0=Orbital Physics, 1=Plasma Field, 2=Vector Grid
    var gravity by remember { mutableFloatStateOf(0.85f) }
    var paused by remember { mutableStateOf(false) }
    var frameTick by remember { mutableIntStateOf(0) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    val bodies = remember {
        mutableListOf(
            OrbitBody(0.28f, 0.42f, 0.0f, 0.24f, 10f, IzanamiPalette.Emerald),
            OrbitBody(0.72f, 0.54f, 0.0f, -0.22f, 13f, IzanamiPalette.Cyan),
            OrbitBody(0.50f, 0.22f, 0.26f, 0.0f, 8f, IzanamiPalette.Crimson),
            OrbitBody(0.48f, 0.78f, -0.24f, 0.02f, 11f, IzanamiPalette.Gold)
        )
    }

    LaunchedEffect(paused) {
        var lastNs = 0L
        while (!paused) {
            withFrameNanos { ns ->
                if (lastNs == 0L) lastNs = ns
                val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                lastNs = ns
                elapsedSec += dt

                // Central gravity symplectic Euler integrator matching Eigen3 orbital solver
                val mu = 0.038f * gravity
                for (b in bodies) {
                    val dx = 0.5f - b.x
                    val dy = 0.5f - b.y
                    val dist2 = max(0.008f, dx * dx + dy * dy)
                    val invDist = 1f / sqrt(dist2)
                    val acc = mu / dist2
                    b.vx += dx * invDist * acc * dt
                    b.vy += dy * invDist * acc * dt
                    b.x = (b.x + b.vx * dt).coerceIn(0.04f, 0.96f)
                    b.y = (b.y + b.vy * dt).coerceIn(0.04f, 0.96f)
                }
                frameTick++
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        text = "Physics & Shader Sandbox",
                        style = MaterialTheme.typography.headlineSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "AMOLED 144Hz interactive integrator • Tap canvas to spawn body",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Orbital") })
                FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Neon Field") })
                FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("Wave Grid") })
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF030508),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val nx = (offset.x / size.width).coerceIn(0.08f, 0.92f)
                            val ny = (offset.y / size.height).coerceIn(0.08f, 0.92f)
                            val palette = listOf(IzanamiPalette.Emerald, IzanamiPalette.Cyan, IzanamiPalette.Crimson, IzanamiPalette.Gold, IzanamiPalette.Violet)
                            bodies.add(
                                OrbitBody(
                                    x = nx,
                                    y = ny,
                                    vx = -(ny - 0.5f) * 0.7f,
                                    vy = (nx - 0.5f) * 0.7f,
                                    radius = 8f + (bodies.size % 5) * 2f,
                                    color = palette[bodies.size % palette.size]
                                )
                            )
                            if (bodies.size > 24) bodies.removeAt(0)
                        }
                    }
                    .testTag("physics_sandbox_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Force recomposition with frameTick
                    val tick = frameTick
                    val t = elapsedSec
                    val w = size.width
                    val h = size.height
                    val center = Offset(w * 0.5f, h * 0.5f)

                    if (mode == 1) {
                        for (ring in 1..10) {
                            val r = (ring / 10f) * (size.minDimension * 0.52f) + sin(t * 2.4f + ring) * 10f
                            val col = if (ring % 2 == 0) IzanamiPalette.Cyan else IzanamiPalette.Emerald
                            drawCircle(
                                color = col.copy(alpha = 0.22f + 0.14f * sin(t * 3f + ring)),
                                radius = r.coerceAtLeast(4f),
                                center = center,
                                style = Stroke(width = 2.5f)
                            )
                        }
                    } else if (mode == 2) {
                        val cols = 14
                        val rows = 14
                        for (iy in 0..rows) {
                            for (ix in 0..cols) {
                                val nx = ix.toFloat() / cols
                                val ny = iy.toFloat() / rows
                                val px = nx * w
                                val py = ny * h + sin(nx * 8f + t * 2.8f) * cos(ny * 8f + t * 1.9f) * 14f * gravity
                                drawCircle(
                                    color = IzanamiPalette.Cyan.copy(alpha = 0.65f),
                                    radius = 3f,
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }

                    // Gravity attractor core
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(IzanamiPalette.Emerald.copy(alpha = 0.65f), Color.Transparent),
                            center = center,
                            radius = 64f
                        ),
                        radius = 64f,
                        center = center
                    )
                    drawCircle(color = Color.White, radius = 6f, center = center)

                    // Orbiting rigid bodies
                    bodies.forEach { b ->
                        val pos = Offset(b.x * w, b.y * h)
                        drawLine(
                            color = b.color.copy(alpha = 0.20f),
                            start = center,
                            end = pos,
                            strokeWidth = 1.5f
                        )
                        drawCircle(
                            color = b.color.copy(alpha = 0.28f),
                            radius = b.radius * 2.1f,
                            center = pos
                        )
                        drawCircle(color = b.color, radius = b.radius, center = pos)
                    }
                    if (tick < 0) drawCircle(Color.Transparent, 1f, center)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("GRAVITY WELL (${"%.2f".format(gravity)}g)", style = MaterialTheme.typography.labelMedium, color = accent, fontFamily = JetBrainsMonoFamily)
                Text("${bodies.size} bodies", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.TextSecondary, fontFamily = JetBrainsMonoFamily)
            }
            Slider(
                value = gravity,
                onValueChange = { gravity = it },
                valueRange = 0.1f..2.5f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { paused = !paused },
                    border = BorderStroke(1.dp, accent),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("physics_pause_button")
                ) {
                    Text(if (paused) "Resume" else "Pause", color = accent, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        bodies.clear()
                        bodies.addAll(
                            listOf(
                                OrbitBody(0.28f, 0.42f, 0.0f, 0.24f, 10f, IzanamiPalette.Emerald),
                                OrbitBody(0.72f, 0.54f, 0.0f, -0.22f, 13f, IzanamiPalette.Cyan),
                                OrbitBody(0.50f, 0.22f, 0.26f, 0.0f, 8f, IzanamiPalette.Crimson)
                            )
                        )
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("physics_reset_button")
                ) {
                    Text("Reset Bodies")
                }
            }
        }

        PersistentHomeBackBar("Physics & Shaders", accent, onBack, onHome)
    }
}
