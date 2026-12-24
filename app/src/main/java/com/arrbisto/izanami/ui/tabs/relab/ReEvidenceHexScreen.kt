package com.arrbisto.izanami.ui.tabs.relab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import kotlin.math.min

private fun readMappedHexDump(path: String, offsetBytes: Long, windowBytes: Int = 256): Pair<String, Long> {
    val f = File(path)
    if (!f.exists() || !f.isFile) {
        return "Select a binary file target in RE Lab Hub to map a zero-copy hex slice." to 0L
    }
    val totalLen = f.length()
    if (totalLen <= 0L) return "File is empty (0 bytes)." to 0L
    val safeOffset = offsetBytes.coerceIn(0L, (totalLen - 1L).coerceAtLeast(0L))
    val readLen = min(windowBytes.toLong(), totalLen - safeOffset).toInt()

    return runCatching {
        val sb = StringBuilder()
        RandomAccessFile(f, "r").use { raf ->
            val mapped = raf.channel.map(FileChannel.MapMode.READ_ONLY, safeOffset, readLen.toLong())
            val buf = ByteArray(readLen)
            mapped.get(buf)
            var i = 0
            while (i < buf.size) {
                sb.append("%08X  ".format(safeOffset + i))
                val lineEnd = min(i + 8, buf.size)
                for (j in i until i + 8) {
                    if (j < lineEnd) sb.append("%02X ".format(buf[j])) else sb.append("   ")
                }
                sb.append(" ")
                for (j in i until lineEnd) {
                    val c = buf[j].toInt() and 0xFF
                    sb.append(if (c in 32..126) c.toChar() else '.')
                }
                sb.append('\n')
                i += 8
            }
        }
        sb.toString().trimEnd() to totalLen
    }.getOrElse {
        "Unable to mmap file: ${it.message}" to totalLen
    }
}

@Composable
fun ReEvidenceHexScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = IzanamiPalette.Emerald
    val targetPath by ReLabTargetStore.targetPath.collectAsStateWithLifecycle()
    val evidence by ReLabTargetStore.evidenceLedger.collectAsStateWithLifecycle()

    var offsetInput by remember { mutableStateOf("0x0") }
    var currentOffset by remember { mutableLongStateOf(0L) }

    val (hexSlice, totalBytes) = remember(targetPath, currentOffset) {
        readMappedHexDump(targetPath, currentOffset, 256)
    }

    fun jumpToOffset() {
        val clean = offsetInput.trim().removePrefix("0x").removePrefix("0X")
        val parsed = clean.toLongOrNull(16) ?: offsetInput.trim().toLongOrNull() ?: 0L
        currentOffset = parsed.coerceAtLeast(0L)
    }

    ReLabScreenChrome(
        title = "Evidence & Hex",
        subtitle = "Zero-copy mmap viewer • ${totalBytes} B",
        badge = "[MMAP]",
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
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ZERO-COPY HEX / ASCII SLICE", style = MaterialTheme.typography.titleSmall, color = accent)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = offsetInput,
                                onValueChange = { offsetInput = it },
                                label = { Text("Offset (hex)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("relab_hex_offset_input")
                            )
                            Button(
                                onClick = { jumpToOffset() },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                                modifier = Modifier.height(52.dp).testTag("relab_hex_jump_btn")
                            ) {
                                Text("Jump", fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    currentOffset = (currentOffset - 256L).coerceAtLeast(0L)
                                    offsetInput = "0x${currentOffset.toString(16)}"
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("← -256B", color = accent)
                            }
                            OutlinedButton(
                                onClick = {
                                    currentOffset = (currentOffset + 256L).coerceAtMost((totalBytes - 1L).coerceAtLeast(0L))
                                    offsetInput = "0x${currentOffset.toString(16)}"
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("+256B →", color = accent)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF04070B),
                            border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = hexSlice,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = accent,
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIVE EVIDENCE LEDGER (${evidence.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = IzanamiPalette.TextSecondary
                    )
                    if (evidence.isNotEmpty()) {
                        OutlinedButton(onClick = { ReLabTargetStore.clearEvidence() }, modifier = Modifier.height(40.dp)) {
                            Text("Clear", fontSize = 11.sp, color = IzanamiPalette.Crimson)
                        }
                    }
                }
            }

            if (evidence.isEmpty()) {
                item {
                    GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No evidence captured yet. Run inspections from APK & Binaries, Disasm & Slice, or Code Audit to populate this ledger.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(evidence, key = { it.id }) { item ->
                    GlassPanel(tint = accent, cornerRadius = 14, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.category, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = accent)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(item.target, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = IzanamiPalette.TextSecondary)
                            }
                            Text(
                                text = item.jsonPayload.take(600),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = IzanamiPalette.TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
