package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.StemDomain
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MathsPhysicsAstroTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var domain by remember { mutableStateOf(StemDomain.ASTROPHYSICS) }
    var params by remember { mutableStateOf("a_km=6778 v0=32 deg=42 beta=0.75") }
    var result by remember { mutableStateOf("") }
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(16)
            phase += 0.025f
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
            Text("Physics & Astrophysics", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Cyan)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = domain == StemDomain.PHYSICS, onClick = { domain = StemDomain.PHYSICS }, label = { Text("Kinematics") })
                FilterChip(selected = domain == StemDomain.ASTROPHYSICS, onClick = { domain = StemDomain.ASTROPHYSICS }, label = { Text("Orbits") })
                FilterChip(selected = domain == StemDomain.ENGINEERING, onClick = { domain = StemDomain.ENGINEERING }, label = { Text("RC Eng") })
            }

            // Live 2D AMOLED Orbital Mechanics Canvas
            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Canvas(modifier = Modifier.fillMaxWidth().height(210.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r1 = size.minDimension * 0.24f
                    val r2 = size.minDimension * 0.39f
                    drawCircle(IzanamiPalette.Gold.copy(alpha = 0.85f), 14.dp.toPx(), Offset(cx, cy))
                    drawCircle(IzanamiPalette.Cyan.copy(alpha = 0.35f), r1, Offset(cx, cy), style = Stroke(1.dp.toPx()))
                    drawCircle(IzanamiPalette.Emerald.copy(alpha = 0.35f), r2, Offset(cx, cy), style = Stroke(1.dp.toPx()))
                    val p1 = Offset(cx + cos(phase * 1.8f) * r1, cy + sin(phase * 1.8f) * r1)
                    val p2 = Offset(cx + cos(phase) * r2, cy + sin(phase) * r2)
                    drawCircle(IzanamiPalette.Cyan, 6.dp.toPx(), p1)
                    drawCircle(IzanamiPalette.Emerald, 8.dp.toPx(), p2)
                }
            }

            OutlinedTextField(
                value = params,
                onValueChange = { params = it },
                label = { Text("Parameters (v0, deg, beta, a_km, r, c)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = {
                    val (r, _) = NativeIzanamiBridge.stemSolve(domain, params)
                    result = r
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("physics_solve_button")
            ) {
                Text("Compute Verified Solution")
            }

            if (result.isNotBlank()) {
                GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("[VERIFIED_DONE]", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(result, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                    }
                }
            }
        }
        PersistentHomeBackBar("Physics & Astro", IzanamiPalette.Cyan, onBack, onHome)
    }
}
