package com.arrbisto.izanami.ui.tabs.relab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ReEvidenceRecord(
    val id: Long,
    val timestampMs: Long,
    val category: String,
    val target: String,
    val jsonPayload: String
)

object ReLabTargetStore {
    const val ROUTE_APK = "relab/apk"
    const val ROUTE_EVIDENCE_HEX = "relab/evidence_hex"
    const val ROUTE_DISASM = "relab/disasm"
    const val ROUTE_CRAFT = "relab/craft"
    const val ROUTE_AUDIT = "relab/audit"
    const val ROUTE_RIPPER = "relab/ripper"
    const val ROUTE_CLI_GEN = "relab/cli_gen"
    const val ROUTE_GITHUB_CI = "relab/github_ci"
    const val ROUTE_BINARY_DIFF_TRACE = "relab/binary_diff_trace"

    val allSubRoutes = listOf(
        ROUTE_APK,
        ROUTE_EVIDENCE_HEX,
        ROUTE_DISASM,
        ROUTE_CRAFT,
        ROUTE_AUDIT,
        ROUTE_RIPPER,
        ROUTE_CLI_GEN,
        ROUTE_GITHUB_CI,
        ROUTE_BINARY_DIFF_TRACE
    )

    private val _targetPath = MutableStateFlow("")
    val targetPath: StateFlow<String> = _targetPath.asStateFlow()

    private val _targetLabel = MutableStateFlow("workspace")
    val targetLabel: StateFlow<String> = _targetLabel.asStateFlow()

    private val _evidenceLedger = MutableStateFlow<List<ReEvidenceRecord>>(emptyList())
    val evidenceLedger: StateFlow<List<ReEvidenceRecord>> = _evidenceLedger.asStateFlow()

    private var seq = 1L

    fun setTarget(path: String, label: String = path.substringAfterLast('/').ifBlank { "target" }) {
        _targetPath.value = path.trim()
        _targetLabel.value = label
    }

    fun recordEvidence(category: String, target: String, jsonPayload: String) {
        val entry = ReEvidenceRecord(
            id = seq++,
            timestampMs = System.currentTimeMillis(),
            category = category,
            target = target,
            jsonPayload = jsonPayload
        )
        _evidenceLedger.value = listOf(entry) + _evidenceLedger.value.take(63)
        NativeIzanamiBridge.scratchpadPost("proot", "tools.reverse_craft", "Evidence [$category] $target")
    }

    fun clearEvidence() {
        _evidenceLedger.value = emptyList()
    }
}

@Composable
fun ReLabScreenChrome(
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = badge,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = accent,
                        modifier = Modifier
                            .background(accent.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = IzanamiPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = IzanamiPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0A0F14),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
            ) {
                Text(
                    text = "${"%.1f".format(telemetry.tokensPerSec)} t/s • ${telemetry.state.label}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            content = content
        )

        PersistentHomeBackBar(
            currentTitle = title,
            accent = accent,
            onBack = onBack,
            onHome = onHome
        )
    }
}
