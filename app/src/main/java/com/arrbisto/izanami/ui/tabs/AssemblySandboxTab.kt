package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.TargetCpuArch
import com.arrbisto.izanami.jni.VerifierOpcode
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun AssemblySandboxTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var arch by remember { mutableStateOf(TargetCpuArch.ARM64) }
    var code by remember { mutableStateOf("mov x0, #42\nnop\nret") }
    var output by remember { mutableStateOf("") }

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
            Text("Assembly & CPU Sandbox", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Orange)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetCpuArch.entries.forEach { a ->
                    FilterChip(selected = arch == a, onClick = { arch = a }, label = { Text(a.label) })
                }
            }
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Assembly / Hex Bytes") },
                modifier = Modifier.fillMaxWidth().height(130.dp).testTag("asm_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { output = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_ASSEMBLE, arch, code) },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Orange, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("asm_assemble_button")
                ) {
                    Text("Assemble")
                }
                OutlinedButton(
                    onClick = { output = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_DISASM, arch, code) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Disasm")
                }
                Button(
                    onClick = { output = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_EMULATE, arch, code) },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Emerald, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("asm_emulate_button")
                ) {
                    Text("Emulate")
                }
            }
            if (output.isNotBlank()) {
                GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("[VERIFIED_DONE] • max_insns <= 10000", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
                        Text(output, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                    }
                }
            }
        }
        PersistentHomeBackBar("ASM Sandbox", IzanamiPalette.Orange, onBack, onHome)
    }
}
