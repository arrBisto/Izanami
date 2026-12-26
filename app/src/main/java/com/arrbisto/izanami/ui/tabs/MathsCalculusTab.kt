package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.NativeIzanamiBridge.AdvancedMathMode
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun MathsCalculusTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(AdvancedMathMode.TENSOR_RELATIVITY) }
    var precisionBits by remember { mutableIntStateOf(256) }
    var expr by remember { mutableStateOf(mode.sampleInput) }
    var result by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf(false) }

    val precOptions = remember { listOf(64, 128, 256, 512, 1024, 4096) }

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
            Text("Theoretical Maths & Tensor GR", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Violet)
            Text(
                "SymEngine + GiNaC + GNU MPFR (64..4096-bit) • Tensor Relativity, PDE/FFT, Quantum/Cosmology & Proof Verifier.",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )

            // Advanced solver mode selector
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdvancedMathMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = {
                            mode = m
                            expr = m.sampleInput
                            result = ""
                        },
                        label = { Text(m.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IzanamiPalette.Violet.copy(alpha = 0.28f),
                            selectedLabelColor = IzanamiPalette.Cyan
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("math_mode_${m.name.lowercase()}")
                    )
                }
            }

            // MPFR arbitrary precision bit selector
            Text("MPFR Precision (bits)", style = MaterialTheme.typography.labelLarge, color = IzanamiPalette.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                precOptions.forEach { bits ->
                    FilterChip(
                        selected = precisionBits == bits,
                        onClick = { precisionBits = bits },
                        label = { Text("${bits}b") },
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = precisionBits == bits,
                            selectedBorderColor = IzanamiPalette.Cyan,
                            borderColor = IzanamiPalette.Violet.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("math_prec_$bits")
                    )
                }
            }

            // Contextual quick presets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val presets = when (mode) {
                    AdvancedMathMode.TENSOR_RELATIVITY -> listOf(
                        "Schwarzschild" to "metric=schwarzschild M=1.0 r=6.0 theta=1.5708",
                        "Kerr (Spin)" to "metric=kerr M=1.0 r=5.0 theta=1.2",
                        "FLRW Cosmo" to "metric=flrw H0=0.15 r=4.0 theta=1.5708"
                    )
                    AdvancedMathMode.PDE_TRANSFORMS -> listOf(
                        "Heat + FFT" to "alpha=0.25 t=0.5 s=2.0",
                        "Fast Decay" to "alpha=0.8 t=1.2 s=4.0"
                    )
                    AdvancedMathMode.QUANTUM_ASTRO -> listOf(
                        "Mercury GR" to "n=2 l_nm=1.0 omega=1.0 z=1.5 h0=67.4 a_km=5.7909e7 e=0.2056",
                        "High-z ΛCDM" to "n=3 l_nm=0.5 omega=2.0 z=6.0 h0=67.4 a_km=1.496e8 e=0.0167"
                    )
                    AdvancedMathMode.THEOREM_EQUIV_PROOF -> listOf(
                        "Valid Poly" to "2*x^2 + 4*x^2 - 3*x => 6*x^2 - 3*x => 3*2*x^2 - 3*x",
                        "Check Mismatch" to "x^2 + 2*x => x^2 + 3*x"
                    )
                    AdvancedMathMode.SYMBOLIC_CALCULUS -> listOf(
                        "3*x^4" to "3*x^4 - 2*x^2 + 5*x",
                        "sin(x)" to "sin(x)",
                        "exp(x)" to "exp(x)"
                    )
                }
                presets.forEach { (label, valStr) ->
                    FilterChip(
                        selected = expr == valStr,
                        onClick = { expr = valStr },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            OutlinedTextField(
                value = expr,
                onValueChange = { expr = it },
                label = { Text("Expression / Metric / Derivation Steps (=>)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("calculus_input"),
                maxLines = 5
            )

            Button(
                onClick = {
                    val (r, ok) = NativeIzanamiBridge.stemSolveAdvanced(mode, precisionBits, expr)
                    result = r
                    verified = ok
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Violet, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("calculus_solve_button")
            ) {
                Text("Compute & Verify (${precisionBits}-bit)")
            }

            if (result.isNotBlank()) {
                GlassPanel(tint = if (verified) IzanamiPalette.Emerald else IzanamiPalette.Crimson, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            if (verified) "[VERIFIED_DONE] • ${mode.label} • ${precisionBits}-bit" else "[UNVERIFIED]",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (verified) IzanamiPalette.Emerald else IzanamiPalette.Crimson
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            result,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = IzanamiPalette.TextPrimary
                        )
                    }
                }
            }
        }
        PersistentHomeBackBar("Maths & Tensor GR", IzanamiPalette.Violet, onBack, onHome)
    }
}
