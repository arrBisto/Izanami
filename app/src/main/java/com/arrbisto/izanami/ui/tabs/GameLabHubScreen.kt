package com.arrbisto.izanami.ui.tabs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.runtime.Composable
import com.arrbisto.izanami.ui.launcher.SubHubCardItem
import com.arrbisto.izanami.ui.launcher.SubHubScreen
import com.arrbisto.izanami.ui.theme.IzanamiPalette

@Composable
fun GameLabHubScreen(
    onOpenSubRoute: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit
) {
    SubHubScreen(
        hubTitle = "Game Lab",
        hubSubtitle = "448×448 NEON Frame-Differ • VLM Copilot • Bezier Macros",
        accent = IzanamiPalette.Crimson,
        items = listOf(
            SubHubCardItem("copilot", "Overlay Copilot", "MediaProjection HUD", Icons.Filled.SportsEsports, IzanamiPalette.Crimson, "LIVE") {
                onOpenSubRoute("game_copilot")
            },
            SubHubCardItem("vision", "Vision Analyzer", "NEON Frame-Diff", Icons.Filled.RemoveRedEye, IzanamiPalette.Cyan) {
                onOpenSubRoute("game_copilot")
            },
            SubHubCardItem("macros", "Macro Studio", "Gaussian Jitter", Icons.Filled.Gesture, IzanamiPalette.Gold) {
                onOpenSubRoute("game_copilot")
            },
            SubHubCardItem("shaders", "Particle Sandbox", "144Hz Physics", Icons.Filled.RocketLaunch, IzanamiPalette.Emerald) {
                onOpenSubRoute("game_copilot")
            }
        ),
        onBack = onBack,
        onHome = onHome
    )
}
