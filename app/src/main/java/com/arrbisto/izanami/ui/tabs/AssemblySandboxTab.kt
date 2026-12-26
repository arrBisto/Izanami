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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.NativeIzanamiBridge.AsmNeonEmulationResult
import com.arrbisto.izanami.jni.TargetCpuArch
import com.arrbisto.izanami.jni.VerifierOpcode
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

private enum class AsmPane(val label: String) {
    NEON("Q0..Q31 SIMD"),
    CFG("CFG Blocks"),
    STACK("Stack Δ"),
    LIFT("C++20 Lift"),
    RAW("Raw JSON")
}

private enum class NeonLaneView(val label: String) {
    F32("4×f32"),
    F64("2×f64"),
    I32("4×i32"),
    U8("16×u8")
}

@Composable
fun AssemblySandboxTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var arch by remember { mutableStateOf(TargetCpuArch.ARM64) }
    var code by remember {
        mutableStateOf(
            "mov x0, #4\n" +
                "dup v1, #2.0\n" +
                "dup v2, #3.0\n" +
                "fmla v0, v1, v2\n" +
                "str x0, [sp, #-16]!\n" +
                "cbz x0, exit_lbl\n" +
                "ret"
        )
    }
    var output by remember { mutableStateOf("") }
    var neonResult by remember { mutableStateOf<AsmNeonEmulationResult?>(null) }
    var liftedCpp by remember { mutableStateOf("") }
    var activePane by remember { mutableStateOf(AsmPane.NEON) }
    var laneView by remember { mutableStateOf(NeonLaneView.F32) }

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Assembly & ARM64 NEON Lab", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Orange)
            Text(
                "Keystone • Capstone • Unicorn Q0..Q31 SIMD lanes • CFG basic blocks • ASM → C++20 Lifter",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )

            // Arch chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetCpuArch.entries.forEach { a ->
                    FilterChip(
                        selected = arch == a,
                        onClick = { arch = a },
                        label = { Text(a.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Preset snippets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        arch = TargetCpuArch.ARM64
                        code = "mov x0, #4\ndup v1, #2.0\ndup v2, #3.0\nfmla v0, v1, v2\nstr x0, [sp, #-16]!\ncbz x0, done\nret"
                    },
                    label = { Text("NEON FMA 4×f32") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        arch = TargetCpuArch.ARM64
                        code = "mov x0, #42\nmov x1, #8\nadd x0, x0, x1\nstr x0, [sp, #-16]!\nb.eq target_bb\nbl helper_fn\nret"
                    },
                    label = { Text("CFG + Stack Δ") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }

            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Assembly / Hex Bytes") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().height(150.dp).testTag("asm_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        output = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_ASSEMBLE, arch, code)
                        activePane = AsmPane.RAW
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Orange, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("asm_assemble_button")
                ) {
                    Text("Asm")
                }
                OutlinedButton(
                    onClick = {
                        output = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_DISASM, arch, code)
                        activePane = AsmPane.RAW
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Disasm")
                }
                Button(
                    onClick = {
                        val res = NativeIzanamiBridge.asmEmulateWithNeon(arch, code)
                        neonResult = res
                        output = res.rawJson
                        activePane = AsmPane.NEON
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("asm_emulate_button")
                ) {
                    Text("NEON")
                }
                Button(
                    onClick = {
                        liftedCpp = NativeIzanamiBridge.asmLiftToCpp20(arch, code)
                        activePane = AsmPane.LIFT
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF), contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("asm_lift_button")
                ) {
                    Text("Lift")
                }
            }

            // View tabs
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AsmPane.entries.forEach { pane ->
                    FilterChip(
                        selected = activePane == pane,
                        onClick = { activePane = pane },
                        label = { Text(pane.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IzanamiPalette.Orange.copy(alpha = 0.24f),
                            selectedLabelColor = IzanamiPalette.Orange
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("asm_pane_${pane.name.lowercase()}")
                    )
                }
            }

            when (activePane) {
                AsmPane.NEON -> {
                    val res = neonResult
                    if (res == null) {
                        GlassPanel(tint = IzanamiPalette.Orange, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Tap NEON to execute and inspect GP registers + all 32 128-bit vector registers (Q0..Q31).",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        // GP Register summary
                        GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "[VERIFIED_DONE] • ${res.stepsExecuted} insns • GP Registers",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IzanamiPalette.Emerald
                                )
                                Text(
                                    res.gpRegs.entries.joinToString("  |  ") { (k, v) -> "$k=0x${v.toString(16)}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        // Lane view chips
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NeonLaneView.entries.forEach { lv ->
                                FilterChip(
                                    selected = laneView == lv,
                                    onClick = { laneView = lv },
                                    label = { Text(lv.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        // Q0..Q31 Vector Register Grid (highlights non-zero lanes in emerald)
                        res.neonRegs.forEach { reg ->
                            val isActive = reg.u8Hex.any { it != '0' }
                            val formatted = when (laneView) {
                                NeonLaneView.F32 -> reg.f32.joinToString(", ") { "%.2f".format(it) }
                                NeonLaneView.F64 -> reg.f64.joinToString(", ") { "%.4g".format(it) }
                                NeonLaneView.I32 -> reg.i32.joinToString(", ")
                                NeonLaneView.U8 -> reg.u8Hex.chunked(2).joinToString(" ")
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isActive) IzanamiPalette.Emerald.copy(alpha = 0.12f) else Color(0xFF0A0E14),
                                border = BorderStroke(1.dp, if (isActive) IzanamiPalette.Emerald else Color(0xFF232B36)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Q${reg.index}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isActive) IzanamiPalette.Emerald else IzanamiPalette.TextSecondary,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        formatted,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isActive) IzanamiPalette.TextPrimary else IzanamiPalette.TextSecondary,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
                AsmPane.CFG -> {
                    val blocks = neonResult?.cfgBlocks.orEmpty()
                    if (blocks.isEmpty()) {
                        Text("Run NEON emulation first to populate CFG basic blocks.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        blocks.forEach { bb ->
                            GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${bb.label} @ ${bb.startAddr}", style = MaterialTheme.typography.labelLarge, color = IzanamiPalette.Cyan)
                                        Text("→ ${bb.targetBranch}", style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.Emerald)
                                    }
                                    bb.instructions.forEach { insn ->
                                        Text(insn, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }
                    }
                }
                AsmPane.STACK -> {
                    val deltas = neonResult?.stackDeltas.orEmpty()
                    GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Modified Stack Bytes (Neon Emerald Watch)", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
                            if (deltas.isEmpty()) {
                                Text("No stack writes observed yet (try `str x0, [sp, #-16]!`).", style = MaterialTheme.typography.bodySmall)
                            } else {
                                deltas.forEach { d ->
                                    Text(
                                        "SP${if (d.offsetFromSp >= 0) "+" else ""}${d.offsetFromSp}: 0x%02x → 0x%02x".format(d.oldVal, d.newVal),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IzanamiPalette.Emerald,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
                AsmPane.LIFT -> {
                    GlassPanel(tint = Color(0xFF7C4DFF), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Lifted C++20 (-fno-exceptions -fno-rtti)", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                liftedCpp.ifBlank { "Tap Lift to reconstruct readable C++20 / NEON intrinsics from assembly." },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
                AsmPane.RAW -> {
                    if (output.isNotBlank()) {
                        GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("[VERIFIED_DONE] • max_insns <= 10000", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
                                Text(output, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
        PersistentHomeBackBar("ASM & NEON", IzanamiPalette.Orange, onBack, onHome)
    }
}
