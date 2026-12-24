package com.arrbisto.izanami.ui.tabs.relab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.TargetCpuArch
import com.arrbisto.izanami.jni.VerifierOpcode
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily

@Composable
fun ReDisasmSliceScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = IzanamiPalette.Violet
    var arch by remember { mutableStateOf(TargetCpuArch.ARM64) }
    var asmInput by remember { mutableStateOf("mov x0, #42\nadd x0, x0, #0\nret") }
    var hexInput by remember { mutableStateOf("400580d2 c0035fd6") }
    var resultJson by remember { mutableStateOf("") }

    ReLabScreenChrome(
        title = "Disasm & Slice",
        subtitle = "Capstone / Keystone / Unicorn sandbox",
        badge = "[ASM]",
        accent = accent,
        onBack = onBack,
        onHome = onHome,
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("TARGET ARCHITECTURE", style = MaterialTheme.typography.labelMedium, color = accent)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TargetCpuArch.entries.forEach { a ->
                                FilterChip(
                                    selected = arch == a,
                                    onClick = { arch = a },
                                    label = { Text(a.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = asmInput,
                            onValueChange = { asmInput = it },
                            label = { Text("Assembly Input (Keystone)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("relab_disasm_asm_input")
                        )

                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { hexInput = it },
                            label = { Text("Hex Slice Input (Capstone)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("relab_disasm_hex_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val out = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_ASSEMBLE, arch, asmInput)
                                    resultJson = out
                                    ReLabTargetStore.recordEvidence("ASM_ASSEMBLE", arch.label, out)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_asm_btn")
                            ) {
                                Text("Assemble", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val out = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_DISASM, arch, hexInput)
                                    resultJson = out
                                    ReLabTargetStore.recordEvidence("CAPSTONE_DISASM", arch.label, out)
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_disasm_btn")
                            ) {
                                Text("Disasm", color = accent, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val out = NativeIzanamiBridge.verifierExec(VerifierOpcode.ASM_EMULATE, arch, hexInput)
                                    resultJson = out
                                    ReLabTargetStore.recordEvidence("UNICORN_STEP", arch.label, out)
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("relab_emulate_btn")
                            ) {
                                Text("Step", color = IzanamiPalette.Cyan, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (resultJson.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF06080E),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = resultJson,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = IzanamiPalette.Emerald,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
