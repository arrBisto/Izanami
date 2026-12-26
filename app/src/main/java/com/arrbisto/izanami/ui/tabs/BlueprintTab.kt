package com.arrbisto.izanami.ui.tabs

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun BlueprintTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val page0 by NativeIzanamiBridge.page0Markdown.collectAsStateWithLifecycle()
    val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()
    val soul by NativeIzanamiBridge.soulVector.collectAsStateWithLifecycle()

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
            Text("Blueprint • Page 0", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Cyan)
            GlassPanel(tint = IzanamiPalette.Cyan, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("KV-Cache Prefix Reuse", style = MaterialTheme.typography.titleSmall)
                        Text("${"%.1f".format(telemetry.kvReusePct)}%", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Emerald)
                    }
                    LinearProgressIndicator(
                        progress = { (telemetry.kvReusePct / 100f).coerceIn(0f, 1f) },
                        color = IzanamiPalette.Emerald,
                        trackColor = IzanamiPalette.GlassSurface,
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Active: ${telemetry.activeModule}", style = MaterialTheme.typography.bodySmall)
                        Text("${"%.1f".format(telemetry.tokensPerSec)} tok/s", style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.Cyan)
                    }
                }
            }

            GlassPanel(tint = IzanamiPalette.Emerald, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("SLOT_2_BLUEPRINT (Live)", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(page0, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextPrimary)
                }
            }

            val nativeTint = if (NativeIzanamiBridge.nativeLibraryLoaded) IzanamiPalette.Emerald else IzanamiPalette.Crimson
            GlassPanel(tint = nativeTint, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Native Core Linker Status", style = MaterialTheme.typography.labelMedium, color = nativeTint)
                        Text(
                            if (NativeIzanamiBridge.nativeLibraryLoaded) "LINKED" else "UNLOADED",
                            style = MaterialTheme.typography.labelMedium,
                            color = nativeTint
                        )
                    }
                    Text(
                        NativeIzanamiBridge.getNativeLinkDiagnostics(),
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextPrimary
                    )
                }
            }

            GlassPanel(tint = IzanamiPalette.Magenta, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Active Soul Telemetry Line", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Magenta)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        soul.formatSlot2Telemetry(),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        PersistentHomeBackBar("Blueprint", IzanamiPalette.Cyan, onBack, onHome)
    }
}
