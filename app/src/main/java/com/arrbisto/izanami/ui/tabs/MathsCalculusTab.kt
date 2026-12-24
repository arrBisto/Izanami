package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import com.arrbisto.izanami.jni.StemDomain
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@Composable
fun MathsCalculusTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expr by remember { mutableStateOf("3*x^4") }
    var result by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Calculus & Symbolic Engine", style = MaterialTheme.typography.headlineSmall, color = IzanamiPalette.Violet)
            Text("Runs SymEngine IPC with native recursive-descent derivative/integral fallback.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = expr,
                onValueChange = { expr = it },
                label = { Text("Expression (e.g. 3*x^4, sin(x), e^x)") },
                modifier = Modifier.fillMaxWidth().testTag("calculus_input"),
                singleLine = true
            )
            Button(
                onClick = {
                    val (r, ok) = NativeIzanamiBridge.stemSolve(StemDomain.CALCULUS, expr)
                    result = r
                    verified = ok
                },
                colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Violet, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("calculus_solve_button")
            ) {
                Text("Solve & Verify")
            }

            if (result.isNotBlank()) {
                GlassPanel(tint = if (verified) IzanamiPalette.Emerald else IzanamiPalette.Crimson, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            if (verified) "[VERIFIED_DONE]" else "[UNVERIFIED]",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (verified) IzanamiPalette.Emerald else IzanamiPalette.Crimson
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(result, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        PersistentHomeBackBar("Calculus", IzanamiPalette.Violet, onBack, onHome)
    }
}
